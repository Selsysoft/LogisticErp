package org.ece.blackrose.fleet.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.domain.FleetTypes.OdometerSource;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.domain.VehicleExpense;
import org.ece.blackrose.fleet.domain.VehicleOdometerReading;
import org.ece.blackrose.fleet.fuel.FuelRepositories.OdometerHistoryRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleExpenseRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleOdometerReadingRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.web.FleetDtos.LegOdometerRequest;
import org.ece.blackrose.fleet.web.FleetDtos.LegOdometerResponse;
import org.ece.blackrose.fleet.web.FleetDtos.OdometerReadingRequest;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.shipment.domain.ShipmentLeg;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentLegRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Km kaydı (DA-2 2.2): araç kartından sayaç girişi, geçmişi ve etap başı/sonu sayacı.
 *
 * <p>Km geriye gidemez: bir kayıt, aynı ya da önceki tarihli en yüksek kayıttan küçük ve sonraki
 * tarihli en düşük kayıttan büyük olamaz (422 {@code ODOMETER_BACKWARDS}). Aracın hiç kaydı yoksa
 * bugün tarihli ilk elle kayıt, araç kartındaki güncel km'den (giderlerden gelen) küçük olamaz;
 * etap kaydı bu tabana bakmaz (yeniden girişte taban etabın kendi eski değeri olabilir).
 *
 * <p>Hatalı kayıt düzeltilebilir: elle/içe aktarma kaydı iptal edilir, etap kaydı yeniden girilir
 * ya da etabın aracı değişince düşer. Bu durumlarda aracın güncel km'si kalan kayıtlar ve
 * giderlerdeki km'nin en büyüğünden yeniden kurulur.
 *
 * <p>P7-B1: gider km'si geçmişe {@code EXPENSE} kaynağıyla düşer (geriye giden km gideri
 * engellemez, uyarı döner ve geçmişe yazılmaz); gider ters çevrilince kaydı da düşer. Aynı gündeki
 * etap kayıtları etabın planlanan saatine göre sıralanır: saatli iki kayıttan sonraki saattekinin
 * km'si büyük ya da eşit olmalıdır. Saatsiz (elle/gider) kayıt aynı günün sonu sayılır.
 */
@Service
public class OdometerService {

  private static final Pageable FIRST = PageRequest.of(0, 1);

  private final VehicleOdometerReadingRepository readings;
  private final VehicleRepository vehicles;
  private final ShipmentLegRepository legs;
  private final ShipmentRepository shipments;
  private final BranchScopeService scope;
  private final TenantClock clock;
  private final VehicleExpenseRepository expenses;
  private final AuditService audit;
  private final OdometerHistoryRepository history;

  @SuppressWarnings("java:S107")
  public OdometerService(
      VehicleOdometerReadingRepository readings,
      VehicleRepository vehicles,
      ShipmentLegRepository legs,
      ShipmentRepository shipments,
      BranchScopeService scope,
      TenantClock clock,
      VehicleExpenseRepository expenses,
      AuditService audit,
      OdometerHistoryRepository history) {
    this.history = history;
    this.expenses = expenses;
    this.audit = audit;
    this.readings = readings;
    this.vehicles = vehicles;
    this.legs = legs;
    this.shipments = shipments;
    this.scope = scope;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public Page<VehicleOdometerReading> list(UUID vehicleId, Pageable pageable) {
    Vehicle vehicle = vehicles.findById(vehicleId).orElseThrow(OdometerService::vehicleNotFound);
    scope.requireVisible(vehicle.getBranchId());
    return readings.findByVehicleIdOrderByReadingDateDescCreatedAtDesc(vehicleId, pageable);
  }

  @Transactional
  public VehicleOdometerReading add(UUID vehicleId, OdometerReadingRequest request) {
    Vehicle vehicle = lockVehicle(vehicleId);
    scope.requireVisible(vehicle.getBranchId());
    if (request.readingDate().isAfter(clock.today())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "ODOMETER_DATE_FUTURE",
          "İleri tarihli km kaydı girilemez.");
    }
    return save(
        vehicle,
        request.readingDate(),
        request.odometerKm(),
        OdometerSource.MANUAL,
        null,
        request.note());
  }

  /**
   * Elle ya da içe aktarmayla girilmiş hatalı km kaydını iptal eder (silinmiş işaretlenir, denetim
   * olayı yazılır). Etap kaydı etaptan düzeltilir (422 {@code ODOMETER_READING_FROM_LEG}).
   */
  @Transactional
  public void cancel(UUID vehicleId, UUID readingId) {
    Vehicle vehicle = lockVehicle(vehicleId);
    scope.requireVisible(vehicle.getBranchId());
    VehicleOdometerReading reading =
        readings
            .findByIdAndVehicleId(readingId, vehicleId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "ODOMETER_READING_NOT_FOUND",
                        "Km kaydı bulunamadı."));
    if (reading.getShipmentLegId() != null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "ODOMETER_READING_FROM_LEG",
          "Etap km kaydı etabın km girişinden düzeltilir.");
    }
    reading.markDeleted();
    readings.flush();
    recompute(vehicle);
    audit.record(
        AuditEvent.ODOMETER_READING_CANCELLED,
        "VEHICLE:" + vehicleId,
        vehicle.getPlate()
            + " "
            + reading.getReadingDate()
            + " "
            + reading.getOdometerKm().toPlainString()
            + " km");
  }

  /**
   * Gider km'si (P7-B1): km geçmişine {@code EXPENSE} kaynağıyla yazılır. Geriye giden km gideri
   * engellemez; uyarı metni döner ve geçmişe yazılmaz. {@code vehicle} çağıranda kilitli olmalıdır.
   */
  @Transactional
  public Optional<String> recordExpense(
      Vehicle vehicle, UUID expenseId, LocalDate date, BigDecimal km) {
    if (km == null) {
      return Optional.empty();
    }
    try {
      ensureForward(vehicle, date, km, OdometerSource.EXPENSE, null);
    } catch (BusinessException backwards) {
      return Optional.of(backwards.getMessage() + " Km geçmişine yazılmadı.");
    }
    readings.saveAndFlush(
        new VehicleOdometerReading(vehicle.getId(), date, km, OdometerSource.EXPENSE, null, null)
            .at(null, expenseId));
    vehicle.recordOdometer(km);
    return Optional.empty();
  }

  /** Ters çevrilen giderin km kaydı düşer; aracın güncel km'si kalanlardan yeniden kurulur. */
  @Transactional
  public void dropExpense(UUID vehicleId, UUID expenseId) {
    List<VehicleOdometerReading> old = history.findByVehicleExpenseId(expenseId);
    if (old.isEmpty()) {
      return;
    }
    Vehicle vehicle = lockVehicle(vehicleId);
    old.forEach(VehicleOdometerReading::markDeleted);
    readings.flush();
    recompute(vehicle);
  }

  /**
   * Etabın aracı değişince (başka araç ya da taşeron) eski aracın etap km kayıtları düşer, etabın
   * km alanları boşalır.
   */
  @Transactional
  public void clearLeg(ShipmentLeg leg) {
    if (leg.getVehicleId() != null) {
      Vehicle vehicle = lockVehicle(leg.getVehicleId());
      dropLegReadings(vehicle, leg.getId());
    }
    leg.recordOdometer(null, null, null);
  }

  /**
   * Etap başı/sonu sayacı; gerçekleşen km ikisi birlikte girilince hesaplanır. Yeniden giriş etabın
   * önceki km kayıtlarının yerine geçer. Okumalar etabın planlanan başlangıç/bitiş gününe yazılır;
   * o gün ileri tarihliyse bugüne (km kaydı ileri tarihli olamaz).
   */
  @Transactional
  public LegOdometerResponse recordLeg(UUID legId, LegOdometerRequest request) {
    ShipmentLeg leg =
        legs.findById(legId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "LEG_NOT_FOUND", "Etap bulunamadı."));
    shipments
        .findById(leg.getShipmentId())
        .ifPresent(shipment -> scope.requireVisible(shipment.getBranchId()));
    if (leg.getVehicleId() == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "LEG_HAS_NO_VEHICLE",
          "Km yalnız öz filo aracı atanmış etaba girilir.");
    }
    BigDecimal start = request.startOdometer();
    BigDecimal end = request.endOdometer();
    if (start != null && end != null && end.compareTo(start) < 0) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "ODOMETER_RANGE_INVALID",
          "Bitiş km'si başlangıç km'sinden küçük olamaz.");
    }
    Vehicle vehicle = lockVehicle(leg.getVehicleId());
    dropLegReadings(vehicle, legId);
    if (start != null) {
      saveLeg(vehicle, leg.getPlannedStart(), start, OdometerSource.LEG_START, legId);
    }
    if (end != null) {
      saveLeg(vehicle, leg.getPlannedEnd(), end, OdometerSource.LEG_END, legId);
    }
    BigDecimal actual = start != null && end != null ? end.subtract(start) : null;
    leg.recordOdometer(start, end, actual);
    return new LegOdometerResponse(leg.getId(), vehicle.getId(), start, end, actual);
  }

  /** Etap okuması: gün planlanan günden (ileri tarihliyse bugün), sıra planlanan saatten. */
  private void saveLeg(
      Vehicle vehicle, Instant planned, BigDecimal km, OdometerSource source, UUID legId) {
    LocalDate date = notAfterToday(planned);
    ensureForward(vehicle, date, km, source, planned);
    readings.saveAndFlush(
        new VehicleOdometerReading(vehicle.getId(), date, km, source, legId, null)
            .at(planned, null));
    vehicle.recordOdometer(km);
  }

  private LocalDate notAfterToday(Instant planned) {
    LocalDate date = clock.dateOf(planned);
    LocalDate today = clock.today();
    return date.isAfter(today) ? today : date;
  }

  private void dropLegReadings(Vehicle vehicle, UUID legId) {
    List<VehicleOdometerReading> old = readings.findByShipmentLegId(legId);
    if (old.isEmpty()) {
      return;
    }
    old.forEach(VehicleOdometerReading::markDeleted);
    readings.flush();
    recompute(vehicle);
  }

  /** Güncel km: kalan km kayıtları ve giderlerdeki km'nin en büyüğü (hiçbiri yoksa boş). */
  private void recompute(Vehicle vehicle) {
    BigDecimal fromReadings =
        readings
            .findFirstByVehicleIdOrderByOdometerKmDesc(vehicle.getId())
            .map(VehicleOdometerReading::getOdometerKm)
            .orElse(null);
    BigDecimal fromExpenses =
        expenses
            .findFirstByVehicleIdAndOdometerKmNotNullOrderByOdometerKmDesc(vehicle.getId())
            .map(VehicleExpense::getOdometerKm)
            .orElse(null);
    if (fromReadings == null
        || (fromExpenses != null && fromExpenses.compareTo(fromReadings) > 0)) {
      vehicle.resetOdometer(fromExpenses);
    } else {
      vehicle.resetOdometer(fromReadings);
    }
  }

  private VehicleOdometerReading save(
      Vehicle vehicle,
      LocalDate date,
      BigDecimal km,
      OdometerSource source,
      UUID legId,
      String note) {
    ensureForward(vehicle, date, km, source, null);
    VehicleOdometerReading saved =
        readings.saveAndFlush(
            new VehicleOdometerReading(vehicle.getId(), date, km, source, legId, note));
    vehicle.recordOdometer(km);
    return saved;
  }

  /** Önceki en yüksek kayıt (saatliyse aynı günde yalnız saatsiz ya da en geç o saattekiler). */
  private Optional<VehicleOdometerReading> previous(UUID vehicleId, LocalDate date, Instant at) {
    if (at == null) {
      return readings.findFirstByVehicleIdAndReadingDateLessThanEqualOrderByOdometerKmDesc(
          vehicleId, date);
    }
    return history.previousAt(vehicleId, date, at, FIRST).stream().findFirst();
  }

  /** Sonraki en düşük kayıt (saatliyse aynı günde daha geç saatli kayıtlar da). */
  private Optional<VehicleOdometerReading> next(UUID vehicleId, LocalDate date, Instant at) {
    if (at == null) {
      return readings.findFirstByVehicleIdAndReadingDateAfterOrderByOdometerKmAsc(vehicleId, date);
    }
    return history.nextAt(vehicleId, date, at, FIRST).stream().findFirst();
  }

  private void ensureForward(
      Vehicle vehicle, LocalDate date, BigDecimal km, OdometerSource source, Instant at) {
    previous(vehicle.getId(), date, at)
        .filter(previous -> previous.getOdometerKm().compareTo(km) > 0)
        .ifPresent(
            previous -> {
              throw backwards(
                  "Km, "
                      + previous.getReadingDate()
                      + " tarihli "
                      + previous.getOdometerKm().toPlainString()
                      + " km kaydından küçük olamaz.");
            });
    next(vehicle.getId(), date, at)
        .filter(next -> next.getOdometerKm().compareTo(km) < 0)
        .ifPresent(
            next -> {
              throw backwards(
                  "Km, "
                      + next.getReadingDate()
                      + " tarihli "
                      + next.getOdometerKm().toPlainString()
                      + " km kaydından büyük olamaz.");
            });
    boolean noHistory =
        readings.findFirstByVehicleIdOrderByOdometerKmDesc(vehicle.getId()).isEmpty();
    if (source == OdometerSource.MANUAL
        && noHistory
        && !date.isBefore(clock.today())
        && vehicle.getOdometerKm() != null
        && vehicle.getOdometerKm().compareTo(km) > 0) {
      throw backwards(
          "Km, aracın güncel "
              + vehicle.getOdometerKm().toPlainString()
              + " km değerinden küçük olamaz.");
    }
  }

  private Vehicle lockVehicle(UUID id) {
    return vehicles.findForUpdate(id).orElseThrow(OdometerService::vehicleNotFound);
  }

  private static BusinessException backwards(String message) {
    return new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "ODOMETER_BACKWARDS", message);
  }

  private static BusinessException vehicleNotFound() {
    return new BusinessException(HttpStatus.NOT_FOUND, "VEHICLE_NOT_FOUND", "Araç bulunamadı.");
  }
}
