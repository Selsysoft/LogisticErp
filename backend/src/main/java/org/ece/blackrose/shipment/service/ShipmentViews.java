package org.ece.blackrose.shipment.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.audit.AuditNames;
import org.ece.blackrose.common.completeness.CompletenessService;
import org.ece.blackrose.common.completeness.CompletenessTypes.MissingItem;
import org.ece.blackrose.common.completeness.CompletenessTypes.Subject;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.crm.web.CrmDtos.PriceBreakdown;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.shipment.domain.ProofOfDelivery;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentCargo;
import org.ece.blackrose.shipment.domain.ShipmentLeg;
import org.ece.blackrose.shipment.domain.ShipmentStop;
import org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.DeliveryIssue;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StopKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StopStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.TripCostStatus;
import org.ece.blackrose.shipment.domain.TripCost;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ProofOfDeliveryRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentCargoRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentLegRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentStopRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.TripCostRepository;
import org.ece.blackrose.shipment.web.ShipmentDtos.CargoResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.DeliverySummary;
import org.ece.blackrose.shipment.web.ShipmentDtos.LegResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.NextStep;
import org.ece.blackrose.shipment.web.ShipmentDtos.RouteSummary;
import org.ece.blackrose.shipment.web.ShipmentDtos.ShipmentResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.ShipmentSummary;
import org.ece.blackrose.shipment.web.ShipmentDtos.StopResponse;
import org.springframework.stereotype.Component;

/** Kimlikleri plaka ve ad gibi okunur bilgilere çevirerek yanıtları üretir. */
@Component
public class ShipmentViews {

  private static final BigDecimal KG_PER_TON = new BigDecimal("1000");

  private final ShipmentLegRepository legs;
  private final ShipmentCargoRepository cargo;
  private final VehicleRepository vehicles;
  private final DriverRepository drivers;
  private final AccountRepository accounts;
  private final ObjectMapper json;
  private final ProofOfDeliveryRepository pods;
  private final TripCostRepository costs;
  private final ShipmentStopRepository stops;
  private final RebillService rebills;
  private final AuditNames auditNames;

  @SuppressWarnings("java:S107")
  private final CompletenessService completeness;

  public ShipmentViews(
      ShipmentLegRepository legs,
      ShipmentCargoRepository cargo,
      VehicleRepository vehicles,
      DriverRepository drivers,
      AccountRepository accounts,
      ObjectMapper json,
      ProofOfDeliveryRepository pods,
      TripCostRepository costs,
      ShipmentStopRepository stops,
      RebillService rebills,
      CompletenessService completeness,
      AuditNames auditNames) {
    this.auditNames = auditNames;
    this.completeness = completeness;
    this.rebills = rebills;
    this.stops = stops;
    this.pods = pods;
    this.costs = costs;
    this.legs = legs;
    this.cargo = cargo;
    this.vehicles = vehicles;
    this.drivers = drivers;
    this.accounts = accounts;
    this.json = json;
  }

  /**
   * Sefer detayı. P5-B1: {@code FINANCIAL_VIEW} yoksa fiyat (net, KDV, tevkifat, toplam, fiyat
   * dökümü) ve yansıtılacak gider özeti boş döner.
   */
  public ShipmentResponse detail(Shipment shipment) {
    boolean financial = FinancialMask.visible();
    List<ShipmentCargo> items = cargo.findByShipmentIdOrderByCreatedAt(shipment.getId());
    BigDecimal weightKg = totalWeightKg(items);
    List<ShipmentStop> stopList = stops.findByShipmentIdOrderBySequenceNo(shipment.getId());
    Map<String, String> trail =
        auditNames.namesOf(Arrays.asList(shipment.getCreatedBy(), shipment.getUpdatedBy()));
    List<TripCharges.Charge> charges = TripCharges.of(shipment, stopList);
    String currency = shipment.getCurrency();
    BigDecimal waiting = TripCharges.waitingAmount(shipment);
    return new ShipmentResponse(
        shipment.getId(),
        shipment.getNumber(),
        shipment.getAccountId(),
        accountName(shipment.getAccountId()),
        shipment.getBranchId(),
        shipment.getStatus(),
        shipment.getShipperName(),
        shipment.getShipperAddress(),
        shipment.getConsigneeName(),
        shipment.getConsigneeAddress(),
        shipment.getOrigin(),
        shipment.getDestination(),
        shipment.getPlannedPickup(),
        shipment.getPlannedDelivery(),
        shipment.getVehicleType(),
        shipment.getDistanceKm(),
        financial ? shipment.getNet() : null,
        financial ? shipment.getVat() : null,
        financial ? shipment.getWithholding() : null,
        financial ? shipment.getTotal() : null,
        financial ? readBreakdown(shipment.getBreakdown()) : null,
        shipment.getNotes(),
        items.stream().map(ShipmentViews::cargoResponse).toList(),
        legResponses(legs.findByShipmentIdOrderBySequenceNo(shipment.getId())),
        shipment.isInternational(),
        shipment.getOriginCountry(),
        shipment.getDestinationCountry(),
        shipment.getIncoterm(),
        shipment.getLiabilityPolicy(),
        shipment.getSenderInstructions(),
        shipment.getAttachedDocuments(),
        weightKg,
        tonnage(weightKg),
        nextSteps(shipment),
        stopResponses(stopList),
        routeSummary(stopList),
        financial ? rebills.ofShipment(shipment.getId()) : null,
        shipment.getWaitingHours(),
        financial && waiting != null ? new Money(shipment.getWaitingHourlyRate(), currency) : null,
        financial && waiting != null ? new Money(waiting, currency) : null,
        financial ? new Money(TripCharges.stopTotal(charges), currency) : null,
        financial
            ? new Money(shipment.getNet().amount().add(TripCharges.total(charges)), currency)
            : null,
        shipment.getCreatedBy(),
        trail.get(shipment.getCreatedBy()),
        shipment.getCreatedAt(),
        shipment.getUpdatedBy(),
        trail.get(shipment.getUpdatedBy()),
        shipment.getUpdatedAt(),
        delivery(shipment.getId(), items),
        null);
  }

  /** Teslim özeti (P3 K6): teslim kanıtı yoksa boş; yük miktarı kalemlerin toplamı. */
  private DeliverySummary delivery(UUID shipmentId, List<ShipmentCargo> items) {
    return pods.findByShipmentId(shipmentId)
        .map(
            pod ->
                new DeliverySummary(
                    pod.getDeliveryIssue(),
                    pod.getRecipientName(),
                    pod.getDeliveredAt(),
                    items.stream()
                        .map(ShipmentCargo::getQuantity)
                        .filter(Objects::nonNull)
                        .reduce(BigDecimal::add)
                        .orElse(null),
                    pod.getDeliveredQuantity(),
                    pod.getMissingQuantity(),
                    pod.getDeliveredWeightKg(),
                    pod.isDamaged(),
                    pod.getDamageNote()))
        .orElse(null);
  }

  /** Durak yanıtları; cari adları tek sorguda. */
  public List<StopResponse> stopResponses(List<ShipmentStop> list) {
    boolean financial = FinancialMask.visible();
    Set<UUID> accountIds = new HashSet<>();
    list.stream().map(ShipmentStop::getAccountId).filter(Objects::nonNull).forEach(accountIds::add);
    Map<UUID, String> names =
        accounts.findAllById(accountIds).stream()
            .collect(Collectors.toMap(Account::getId, Account::getName));
    return list.stream()
        .map(
            stop ->
                new StopResponse(
                    stop.getId(),
                    stop.getSequenceNo(),
                    stop.getKind(),
                    stop.getStatus(),
                    stop.getLocationPointId(),
                    stop.getAccountId(),
                    names.get(stop.getAccountId()),
                    stop.getName(),
                    stop.getAddress(),
                    stop.getCity(),
                    stop.getDistrict(),
                    stop.getLatitude(),
                    stop.getLongitude(),
                    stop.getContactName(),
                    stop.getContactPhone(),
                    stop.getPlannedAt(),
                    stop.getArrivedAt(),
                    stop.getCompletedAt(),
                    stop.getNotes(),
                    stop.getCargoIds().stream().sorted().toList(),
                    financial ? stop.getCharge() : null,
                    stop.getChargeDescription()))
        .toList();
  }

  /** Rota özeti (DA-1 1.17): bekleyen = PENDING + ARRIVED; atlanan bekleyen sayılmaz. */
  static RouteSummary routeSummary(List<ShipmentStop> list) {
    int completed = 0;
    int pending = 0;
    int deliveries = 0;
    int delivered = 0;
    for (ShipmentStop stop : list) {
      boolean done = stop.getStatus() == StopStatus.COMPLETED;
      if (done) {
        completed++;
      } else if (!stop.getStatus().isFinal()) {
        pending++;
      }
      if (stop.getKind() == StopKind.DELIVERY) {
        deliveries++;
        if (done) {
          delivered++;
        }
      }
    }
    return new RouteSummary(list.size(), completed, pending, deliveries, delivered);
  }

  /** Sefer tonajı kalemlerin net ağırlığından (DA-1 1.16); hiç ağırlık yoksa boş. */
  static BigDecimal totalWeightKg(List<ShipmentCargo> items) {
    return items.stream()
        .map(ShipmentCargo::getWeightKg)
        .filter(Objects::nonNull)
        .reduce(BigDecimal::add)
        .orElse(null);
  }

  private static BigDecimal tonnage(BigDecimal weightKg) {
    return weightKg == null ? null : weightKg.divide(KG_PER_TON).stripTrailingZeros();
  }

  /**
   * Durum tablosunun koruma girdileri (etap ataması, teslim kanıtı, cariye işlenmiş taşeron, cariye
   * bağlı açık gider).
   */
  public ShipmentTransitions.Facts facts(UUID shipmentId) {
    return new ShipmentTransitions.Facts(
        allAssigned(legs.findByShipmentIdOrderBySequenceNo(shipmentId)),
        pods.findByShipmentId(shipmentId).isPresent(),
        costs.existsByShipmentIdAndKindAndStatus(
            shipmentId, CostKind.SUBCONTRACTOR, TripCostStatus.POSTED),
        costs.existsByShipmentIdAndStatusAndAccountIdIsNotNull(shipmentId, TripCostStatus.OPEN));
  }

  /** Seferin durum tablosundan sonraki adımları (izinli/pasif + neden). */
  public List<NextStep> nextSteps(Shipment shipment) {
    return ShipmentTransitions.nextSteps(shipment.getStatus(), facts(shipment.getId()));
  }

  /** Liste satırları için sonraki adımlar; koşullar toplu okunur (satır başına sorgu yok). */
  private Map<UUID, List<NextStep>> nextSteps(
      List<Shipment> list, Map<UUID, List<ShipmentLeg>> legsOf, Map<UUID, ProofOfDelivery> podsOf) {
    if (list.isEmpty()) {
      return Map.of();
    }
    List<UUID> ids = list.stream().map(Shipment::getId).toList();
    Set<UUID> delivered = podsOf.keySet();
    Set<UUID> posted = new HashSet<>();
    Set<UUID> openCosts = new HashSet<>();
    for (TripCost cost : costs.findByShipmentIdIn(ids)) {
      if (cost.getKind() == CostKind.SUBCONTRACTOR && cost.getStatus() == TripCostStatus.POSTED) {
        posted.add(cost.getShipmentId());
      }
      if (cost.getStatus() == TripCostStatus.OPEN && cost.getAccountId() != null) {
        openCosts.add(cost.getShipmentId());
      }
    }
    Map<UUID, List<NextStep>> result = new HashMap<>();
    for (Shipment shipment : list) {
      UUID id = shipment.getId();
      result.put(
          id,
          ShipmentTransitions.nextSteps(
              shipment.getStatus(),
              new ShipmentTransitions.Facts(
                  allAssigned(legsOf.get(id)),
                  delivered.contains(id),
                  posted.contains(id),
                  openCosts.contains(id))));
    }
    return result;
  }

  private static boolean allAssigned(List<ShipmentLeg> list) {
    return list != null && !list.isEmpty() && list.stream().allMatch(ShipmentLeg::isAssigned);
  }

  /** Liste satırları. P5-B1: {@code FINANCIAL_VIEW} yoksa net ve toplam boş döner. */
  public List<ShipmentSummary> summaries(List<Shipment> shipments) {
    boolean financial = FinancialMask.visible();
    Map<UUID, String> names =
        accountNames(shipments.stream().map(Shipment::getAccountId).collect(Collectors.toSet()));
    // DA-2 2.7: liste satırında etaplardaki araç, dorse ve sürücü (etap sırasıyla, tekrarsız).
    Map<UUID, List<ShipmentLeg>> legsByShipment =
        shipments.isEmpty()
            ? Map.of()
            : legs.findByShipmentIdIn(shipments.stream().map(Shipment::getId).toList()).stream()
                .sorted(Comparator.comparingInt(ShipmentLeg::getSequenceNo))
                .collect(Collectors.groupingBy(ShipmentLeg::getShipmentId));
    Set<UUID> vehicleIds = new HashSet<>();
    Set<UUID> driverIds = new HashSet<>();
    legsByShipment.values().stream()
        .flatMap(List::stream)
        .forEach(
            leg -> {
              addIfPresent(vehicleIds, leg.getVehicleId());
              addIfPresent(vehicleIds, leg.getTrailerId());
              addIfPresent(driverIds, leg.getDriverId());
            });
    Map<UUID, String> plates =
        vehicleIds.isEmpty()
            ? Map.of()
            : vehicles.findAllById(vehicleIds).stream()
                .collect(Collectors.toMap(Vehicle::getId, Vehicle::getPlate));
    Map<UUID, String> driverNames =
        driverIds.isEmpty()
            ? Map.of()
            : drivers.findAllById(driverIds).stream()
                .collect(Collectors.toMap(Driver::getId, Driver::getFullName));
    // Teslim kanıtları tek sorguda: sonraki adım ve teslim sorunu (P3 K6) aynı okumadan.
    Map<UUID, ProofOfDelivery> podsOf =
        shipments.isEmpty()
            ? Map.of()
            : pods.findByShipmentIdIn(shipments.stream().map(Shipment::getId).toList()).stream()
                .collect(
                    Collectors.toMap(
                        ProofOfDelivery::getShipmentId, Function.identity(), (a, b) -> a));
    Map<UUID, List<NextStep>> steps = nextSteps(shipments, legsByShipment, podsOf);
    // P5-B5: eksikler sayfa kimlikleri için tek sorguda.
    Map<UUID, List<MissingItem>> missing =
        completeness.missing(Subject.SHIPMENT, shipments.stream().map(Shipment::getId).toList());
    Map<UUID, List<ShipmentCargo>> cargoOf = new HashMap<>();
    if (!shipments.isEmpty()) {
      cargo
          .findByShipmentIdIn(shipments.stream().map(Shipment::getId).toList())
          .forEach(
              item ->
                  cargoOf
                      .computeIfAbsent(item.getShipmentId(), key -> new ArrayList<>())
                      .add(item));
    }
    return shipments.stream()
        .map(
            shipment ->
                new ShipmentSummary(
                    shipment.getId(),
                    shipment.getNumber(),
                    shipment.getAccountId(),
                    names.get(shipment.getAccountId()),
                    shipment.getStatus(),
                    shipment.getOrigin(),
                    shipment.getDestination(),
                    shipment.getPlannedPickup(),
                    shipment.getPlannedDelivery(),
                    financial ? shipment.getNet() : null,
                    financial ? shipment.getTotal() : null,
                    distinct(
                        legsByShipment.get(shipment.getId()), ShipmentLeg::getVehicleId, plates),
                    distinct(
                        legsByShipment.get(shipment.getId()), ShipmentLeg::getTrailerId, plates),
                    distinct(
                        legsByShipment.get(shipment.getId()),
                        ShipmentLeg::getDriverId,
                        driverNames),
                    tonnage(totalWeightKg(cargoOf.getOrDefault(shipment.getId(), List.of()))),
                    steps.get(shipment.getId()),
                    shipment.getVehicleType(),
                    carrierPlates(legsByShipment.get(shipment.getId())),
                    missing.getOrDefault(shipment.getId(), List.of()),
                    podsOf.containsKey(shipment.getId())
                        ? podsOf.get(shipment.getId()).getDeliveryIssue()
                        : DeliveryIssue.NONE))
        .toList();
  }

  /** Etaplarda girilen taşeron plakaları (D-16), tekrarsız. */
  private static List<String> carrierPlates(List<ShipmentLeg> list) {
    if (list == null) {
      return List.of();
    }
    return list.stream()
        .map(ShipmentLeg::getCarrierPlate)
        .filter(Objects::nonNull)
        .distinct()
        .toList();
  }

  private static List<String> distinct(
      List<ShipmentLeg> list, Function<ShipmentLeg, UUID> key, Map<UUID, String> labels) {
    if (list == null) {
      return List.of();
    }
    return list.stream()
        .map(key)
        .filter(Objects::nonNull)
        .map(labels::get)
        .filter(Objects::nonNull)
        .distinct()
        .toList();
  }

  public List<LegResponse> legResponses(List<ShipmentLeg> list) {
    Set<UUID> vehicleIds = new HashSet<>();
    Set<UUID> driverIds = new HashSet<>();
    Set<UUID> accountIds = new HashSet<>();
    for (ShipmentLeg leg : list) {
      addIfPresent(vehicleIds, leg.getVehicleId());
      addIfPresent(vehicleIds, leg.getTrailerId());
      addIfPresent(driverIds, leg.getDriverId());
      addIfPresent(accountIds, leg.getCarrierAccountId());
    }
    Map<UUID, String> plates =
        vehicles.findAllById(vehicleIds).stream()
            .collect(Collectors.toMap(Vehicle::getId, Vehicle::getPlate));
    Map<UUID, String> driverNames =
        drivers.findAllById(driverIds).stream()
            .collect(Collectors.toMap(Driver::getId, Driver::getFullName));
    Map<UUID, String> carriers = accountNames(accountIds);
    return list.stream()
        .map(
            leg ->
                new LegResponse(
                    leg.getId(),
                    leg.getSequenceNo(),
                    leg.getOrigin(),
                    leg.getDestination(),
                    leg.getPlannedStart(),
                    leg.getPlannedEnd(),
                    leg.getVehicleId(),
                    plates.get(leg.getVehicleId()),
                    leg.getTrailerId(),
                    plates.get(leg.getTrailerId()),
                    leg.getDriverId(),
                    driverNames.get(leg.getDriverId()),
                    leg.getCarrierAccountId(),
                    carriers.get(leg.getCarrierAccountId()),
                    leg.getTransportMode(),
                    leg.getCarrierPlate(),
                    leg.getCarrierTrailerPlate(),
                    leg.getCarrierDriverName(),
                    leg.getCarrierDriverPhone(),
                    leg.getStartOdometer(),
                    leg.getEndOdometer(),
                    leg.getActualKm(),
                    leg.getContainerNo(),
                    leg.getContainerType(),
                    leg.getBillOfLadingType(),
                    leg.getInsuranceType(),
                    leg.getTrackingNo(),
                    leg.getTrackingCompany(),
                    leg.getTrackingUrl(),
                    leg.getBatchNo(),
                    leg.getDeliveryNo(),
                    leg.getEmptyWeightKg(),
                    leg.getEmptyWeighedAt(),
                    leg.getFullWeightKg(),
                    leg.getFullWeighedAt(),
                    leg.getPalletCount(),
                    leg.getBoxCount(),
                    leg.getNetKg(),
                    leg.getGrossKg(),
                    leg.getSecondCarrierName(),
                    secondCarrierAmount(leg),
                    leg.getVesselDepartureDate()))
        .toList();
  }

  /** İkinci nakliye bedeli mali veridir: {@code FINANCIAL_VIEW} yoksa yanıtta yok (P6-B4). */
  private static Money secondCarrierAmount(ShipmentLeg leg) {
    if (leg.getSecondCarrierAmount() == null || !FinancialMask.visible()) {
      return null;
    }
    return new Money(leg.getSecondCarrierAmount(), leg.getSecondCarrierCurrency());
  }

  public Map<UUID, String> accountNames(Collection<UUID> ids) {
    return accounts.findAllById(ids).stream()
        .collect(Collectors.toMap(Account::getId, Account::getName, (a, b) -> a));
  }

  public String accountName(UUID id) {
    return accounts.findById(id).map(Account::getName).orElse(null);
  }

  public static CargoResponse cargoResponse(ShipmentCargo item) {
    return new CargoResponse(
        item.getId(),
        item.getDescription(),
        item.getQuantity(),
        item.getPackaging(),
        item.getWeightKg(),
        item.getVolumeM3(),
        item.getAdrClass(),
        item.getUnNumber(),
        item.getGrossWeightKg(),
        item.getTareWeightKg(),
        item.getReceiptNo(),
        item.getWeighbridgeNo());
  }

  public String write(Object value) {
    try {
      return json.writeValueAsString(value);
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException(ex);
    }
  }

  public PriceBreakdown readBreakdown(String value) {
    try {
      return json.readValue(value, PriceBreakdown.class);
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException(ex);
    }
  }

  public <T> T read(String value, Class<T> type) {
    try {
      return json.readValue(value, type);
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException(ex);
    }
  }

  public static <T> Map<UUID, T> index(List<T> items, Function<T, UUID> key) {
    return items.stream().collect(Collectors.toMap(key, Function.identity(), (a, b) -> a));
  }

  private static void addIfPresent(Set<UUID> set, UUID id) {
    if (id != null) {
      set.add(id);
    }
  }
}
