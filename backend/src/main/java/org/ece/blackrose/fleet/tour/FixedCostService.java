package org.ece.blackrose.fleet.tour;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.ListFilters;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.tour.TourDtos.FixedCostRequest;
import org.ece.blackrose.fleet.tour.TourDtos.FixedCostResponse;
import org.ece.blackrose.fleet.tour.TourDtos.VehiclePurchaseRequest;
import org.ece.blackrose.fleet.tour.TourDtos.VehiclePurchaseResponse;
import org.ece.blackrose.fleet.tour.TourRepositories.FixedCostDefinitionRepository;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostKind;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostPeriod;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostScope;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostSource;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sabit gider tanımı (14 §5.6) ve araç alış bilgisi (07 9.6). Araç/sürücü tanımı aracın/sürücünün
 * iş yeri kapsamındadır; kiracı geneli tanımı yalnız tüm iş yerlerini gören kullanıcı yazar,
 * LIMITED kullanıcı okur. Silme {@code deleted}; geçmiş tur hesapları tanımı tarih aralığıyla
 * seçer.
 */
@Service
public class FixedCostService {

  private final FixedCostDefinitionRepository definitions;
  private final VehicleRepository vehicles;
  private final DriverRepository drivers;
  private final BranchScopeService scope;

  @PersistenceContext private EntityManager entityManager;

  public FixedCostService(
      FixedCostDefinitionRepository definitions,
      VehicleRepository vehicles,
      DriverRepository drivers,
      BranchScopeService scope) {
    this.definitions = definitions;
    this.vehicles = vehicles;
    this.drivers = drivers;
    this.scope = scope;
  }

  @Transactional(readOnly = true)
  public List<FixedCostResponse> list(
      List<FixedCostScope> scopes, List<UUID> vehicleIds, List<UUID> driverIds, String search) {
    List<FixedCostDefinition> rows =
        definitions.search(
            ListFilters.all(scopes),
            ListFilters.orPlaceholder(scopes, FixedCostScope.TENANT),
            ListFilters.all(vehicleIds),
            ListFilters.orPlaceholder(vehicleIds, BranchFilter.NONE),
            ListFilters.all(driverIds),
            ListFilters.orPlaceholder(driverIds, BranchFilter.NONE),
            ListFilters.likeTerm(search));
    Map<UUID, Vehicle> vehicleById = new HashMap<>();
    Map<UUID, Driver> driverById = new HashMap<>();
    load(rows, vehicleById, driverById);
    Set<UUID> allowed = scope.allowedOrNull();
    return rows.stream()
        .filter(d -> allowed == null || visibleTo(d, allowed, vehicleById, driverById))
        .map(d -> toResponse(d, vehicleById, driverById))
        .toList();
  }

  @Transactional
  public FixedCostResponse create(FixedCostRequest request) {
    FixedCostDefinition.Fields fields = validate(request);
    requireNoPolicyOverlap(fields);
    FixedCostDefinition definition = new FixedCostDefinition(fields);
    definitions.save(definition);
    return response(definition);
  }

  @Transactional
  public FixedCostResponse update(UUID id, FixedCostRequest request) {
    FixedCostDefinition definition = editable(id);
    FixedCostDefinition.Fields fields = validate(request);
    requireNoPolicyOverlap(fields);
    definition.apply(fields);
    definitions.save(definition);
    return response(definition);
  }

  @Transactional
  public void delete(UUID id) {
    FixedCostDefinition definition = editable(id);
    if (definition.getScope() == FixedCostScope.TENANT) {
      scope.requireAll("fixed-cost");
    }
    definition.markDeleted();
    definitions.save(definition);
  }

  @Transactional(readOnly = true)
  public VehiclePurchaseResponse purchase(UUID vehicleId) {
    vehicle(vehicleId);
    Object[] r =
        (Object[])
            entityManager
                .createNativeQuery(
                    "select purchase_price, purchase_price_currency, purchase_date from vehicle"
                        + " where id = :id")
                .setParameter("id", vehicleId)
                .getSingleResult();
    BigDecimal price = (BigDecimal) r[0];
    return new VehiclePurchaseResponse(
        vehicleId,
        price,
        r[1] == null ? null : r[1].toString().trim(),
        r[2] == null ? null : TourSheetService.date(r[2]),
        price == null ? null : TourSheetCalculator.monthlyDepreciation(price));
  }

  /** Alış bedeli ve tarihi; bedel boşsa üçü birlikte temizlenir. */
  @Transactional
  public VehiclePurchaseResponse updatePurchase(UUID vehicleId, VehiclePurchaseRequest request) {
    vehicle(vehicleId);
    BigDecimal price = request.price() == null ? null : request.price().amount();
    if (price != null && price.signum() <= 0) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "AMOUNT_INVALID", "Tutar sıfırdan büyük olmalıdır.");
    }
    if (price == null) {
      entityManager
          .createNativeQuery(
              "update vehicle set purchase_price = null, purchase_price_currency = null,"
                  + " purchase_date = null, updated_at = now() where id = :id")
          .setParameter("id", vehicleId)
          .executeUpdate();
    } else {
      // Tarih boşsa: amortisman süresiz (alış tarihi bilinmiyor) sayılır.
      entityManager
          .createNativeQuery(
              "update vehicle set purchase_price = :price, purchase_price_currency = :currency,"
                  + " purchase_date = cast(:date as date), updated_at = now() where id = :id")
          .setParameter("price", price)
          .setParameter("currency", request.price().currency())
          .setParameter(
              "date", request.purchaseDate() == null ? null : request.purchaseDate().toString())
          .setParameter("id", vehicleId)
          .executeUpdate();
    }
    return purchase(vehicleId);
  }

  // --- iç

  // --- poliçe senkronu (DA-20b P1): poliçe tek kaynaktır

  /** Poliçe girilince araç kapsamlı yıllık tanım üretilir (yıllık karşılık = tutar × 365 ÷ gün). */
  @Transactional
  public void syncPolicyCreated(
      UUID policyId,
      UUID vehicleId,
      UUID companyId,
      String typeKey,
      String label,
      Money money,
      LocalDate start,
      LocalDate end) {
    if (definitions.findByVehiclePolicyId(policyId).isPresent()) {
      return;
    }
    long days = ChronoUnit.DAYS.between(start, end) + 1;
    BigDecimal yearly =
        money
            .amount()
            .multiply(BigDecimal.valueOf(365))
            .divide(BigDecimal.valueOf(days), 4, RoundingMode.HALF_UP);
    FixedCostKind kind =
        "MTV".equals(typeKey) || "INSPECTION".equals(typeKey)
            ? FixedCostKind.TOLL_TAX_INSPECTION
            : FixedCostKind.INSURANCE_KASKO;
    definitions.save(
        FixedCostDefinition.fromPolicy(
            new FixedCostDefinition.Fields(
                FixedCostScope.VEHICLE,
                vehicleId,
                null,
                companyId,
                kind,
                label,
                yearly,
                money.currency(),
                FixedCostPeriod.YEAR,
                start,
                end),
            policyId));
  }

  /** Poliçe feshi: tanım fesih gününde biter. */
  @Transactional
  public void syncPolicyTerminated(UUID policyId, LocalDate on) {
    definitions
        .findByVehiclePolicyId(policyId)
        .ifPresent(
            definition -> {
              definition.endOn(on);
              definitions.save(definition);
            });
  }

  /** Poliçe iptali: tanım silinir. */
  @Transactional
  public void syncPolicyReversed(UUID policyId) {
    definitions
        .findByVehiclePolicyId(policyId)
        .ifPresent(
            definition -> {
              definition.markDeleted();
              definitions.save(definition);
            });
  }

  /** Poliçeden gelen tanım yalnız poliçeden değişir (409 FIXED_COST_FROM_POLICY). */
  private FixedCostDefinition editable(UUID id) {
    FixedCostDefinition definition = visible(id);
    if (definition.fromPolicy()) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "FIXED_COST_FROM_POLICY",
          "Bu tanım aracın poliçe kaydından gelir; poliçeyi araç kartından düzenleyin.");
    }
    return definition;
  }

  /**
   * Aracın aynı türde, kesişen dönemli poliçe kaynaklı tanımı varken elle tanım girilmez (çift
   * sayım; 409 FIXED_COST_POLICY_OVERLAP).
   */
  private void requireNoPolicyOverlap(FixedCostDefinition.Fields fields) {
    if (fields.scope() != FixedCostScope.VEHICLE) {
      return;
    }
    LocalDate to = fields.validTo() == null ? LocalDate.MAX : fields.validTo();
    boolean overlap =
        definitions
            .findByVehicleIdAndKindAndSource(
                fields.vehicleId(), fields.kind(), FixedCostSource.POLICY)
            .stream()
            .filter(definition -> !definition.isDeleted())
            .anyMatch(definition -> definition.overlaps(fields.validFrom(), to));
    if (overlap) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "FIXED_COST_POLICY_OVERLAP",
          "Bu araçta aynı türde poliçe kaydı var; sabit gider poliçeden gelir (tek kaynak).");
    }
  }

  private FixedCostDefinition visible(UUID id) {
    FixedCostDefinition definition =
        definitions
            .findById(id)
            .filter(d -> !d.isDeleted())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "FIXED_COST_NOT_FOUND",
                        "Sabit gider tanımı bulunamadı."));
    if (definition.getVehicleId() != null) {
      vehicle(definition.getVehicleId());
    }
    if (definition.getDriverId() != null) {
      driver(definition.getDriverId());
    }
    return definition;
  }

  private FixedCostDefinition.Fields validate(FixedCostRequest r) {
    switch (r.scope()) {
      case VEHICLE -> {
        if (r.vehicleId() == null) {
          throw invalidScope("Araç tanımında araç seçilmelidir.");
        }
        vehicle(r.vehicleId());
      }
      case DRIVER -> {
        if (r.driverId() == null) {
          throw invalidScope("Sürücü tanımında sürücü seçilmelidir.");
        }
        driver(r.driverId());
      }
      case TENANT -> scope.requireAll("fixed-cost");
    }
    if (r.money().amount().signum() <= 0) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "AMOUNT_INVALID", "Tutar sıfırdan büyük olmalıdır.");
    }
    if (r.validTo() != null && r.validTo().isBefore(r.validFrom())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "FIXED_COST_DATES_INVALID",
          "Bitiş tarihi başlangıçtan önce olamaz.");
    }
    if (r.companyId() != null) {
      scope.requireCompanyVisible(r.companyId());
    }
    LocalDate to = r.validTo();
    return new FixedCostDefinition.Fields(
        r.scope(),
        r.vehicleId(),
        r.driverId(),
        r.companyId(),
        r.kind(),
        r.label().trim(),
        r.money().amount(),
        r.money().currency(),
        r.period(),
        r.validFrom(),
        to);
  }

  private Vehicle vehicle(UUID id) {
    Vehicle vehicle =
        vehicles
            .findById(id)
            .filter(v -> !v.isDeleted())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "VEHICLE_NOT_FOUND", "Araç bulunamadı."));
    scope.requireVisible(vehicle.getBranchId());
    return vehicle;
  }

  private Driver driver(UUID id) {
    Driver driver =
        drivers
            .findById(id)
            .filter(d -> !d.isDeleted())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Sürücü bulunamadı."));
    scope.requireVisible(driver.getBranchId());
    return driver;
  }

  private void load(
      List<FixedCostDefinition> rows,
      Map<UUID, Vehicle> vehicleById,
      Map<UUID, Driver> driverById) {
    Set<UUID> vehicleIds = new HashSet<>();
    Set<UUID> driverIds = new HashSet<>();
    for (FixedCostDefinition d : rows) {
      if (d.getVehicleId() != null) {
        vehicleIds.add(d.getVehicleId());
      }
      if (d.getDriverId() != null) {
        driverIds.add(d.getDriverId());
      }
    }
    vehicles.findAllById(vehicleIds).forEach(v -> vehicleById.put(v.getId(), v));
    drivers.findAllById(driverIds).forEach(d -> driverById.put(d.getId(), d));
  }

  private static boolean visibleTo(
      FixedCostDefinition d,
      Set<UUID> allowed,
      Map<UUID, Vehicle> vehicleById,
      Map<UUID, Driver> driverById) {
    UUID branch = null;
    if (d.getVehicleId() != null) {
      Vehicle v = vehicleById.get(d.getVehicleId());
      if (v == null) {
        return false;
      }
      branch = v.getBranchId();
    } else if (d.getDriverId() != null) {
      Driver dr = driverById.get(d.getDriverId());
      if (dr == null) {
        return false;
      }
      branch = dr.getBranchId();
    }
    return branch == null || allowed.contains(branch);
  }

  private FixedCostResponse response(FixedCostDefinition d) {
    Map<UUID, Vehicle> vehicleById = new HashMap<>();
    Map<UUID, Driver> driverById = new HashMap<>();
    load(List.of(d), vehicleById, driverById);
    return toResponse(d, vehicleById, driverById);
  }

  private static FixedCostResponse toResponse(
      FixedCostDefinition d, Map<UUID, Vehicle> vehicleById, Map<UUID, Driver> driverById) {
    Vehicle v = d.getVehicleId() == null ? null : vehicleById.get(d.getVehicleId());
    Driver dr = d.getDriverId() == null ? null : driverById.get(d.getDriverId());
    return new FixedCostResponse(
        d.getId(),
        d.getScope(),
        d.getVehicleId(),
        v == null ? null : v.getPlate(),
        d.getDriverId(),
        dr == null ? null : dr.getFullName(),
        d.getCompanyId(),
        d.getKind(),
        d.getLabel(),
        d.getAmount(),
        d.getCurrency(),
        d.getPeriod(),
        d.getValidFrom(),
        d.getValidTo(),
        d.getUpdatedBy(),
        d.getUpdatedAt(),
        d.getSource(),
        d.getVehiclePolicyId());
  }

  private static BusinessException invalidScope(String message) {
    return new BusinessException(HttpStatus.BAD_REQUEST, "FIXED_COST_SCOPE_INVALID", message);
  }
}
