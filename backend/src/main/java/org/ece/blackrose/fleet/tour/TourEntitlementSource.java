package org.ece.blackrose.fleet.tour;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.fleet.tour.TourRepositories.VehicleTourEntitlementRepository;
import org.ece.blackrose.fleet.tour.TourRepositories.VehicleTourRepository;
import org.ece.blackrose.fleet.tour.TourRepositories.VehicleTourShipmentRepository;
import org.ece.blackrose.personnel.payroll.TripFeeService;
import org.ece.blackrose.shipment.service.TripEntitlementSource;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tur hak edişlerinin TL karşılığı (2026-12-03). Kur, hak edişin tarihindeki (yoksa tur bitişi, o
 * da yoksa başlangıcı) kurdur; kur bulunamayan satır atlanır (tur kartı uyarısı ayrıdır). Turun ilk
 * sorgusu dışında en çok üç sorgu. DA-20b P2: turun sabit payları da {@link
 * TripEntitlementSource#FIXED_SHARE} satırı olarak döner.
 */
@Component
class TourEntitlementSource implements TripEntitlementSource {

  private final VehicleTourShipmentRepository members;
  private final VehicleTourEntitlementRepository entitlements;
  private final VehicleTourRepository tours;
  private final ExchangeRateService rates;
  private final TourSheetService sheets;
  private final TripFeeService tripFees;
  private final FixedCostReconciliationService reconciliation;
  private final TenantClock clock;

  TourEntitlementSource(
      VehicleTourShipmentRepository members,
      VehicleTourEntitlementRepository entitlements,
      VehicleTourRepository tours,
      ExchangeRateService rates,
      TourSheetService sheets,
      TripFeeService tripFees,
      FixedCostReconciliationService reconciliation,
      TenantClock clock) {
    this.tripFees = tripFees;
    this.reconciliation = reconciliation;
    this.clock = clock;
    this.sheets = sheets;
    this.members = members;
    this.entitlements = entitlements;
    this.tours = tours;
    this.rates = rates;
  }

  @Override
  @Transactional(readOnly = true)
  public Tours forShipments(Collection<UUID> shipmentIds) {
    if (shipmentIds.isEmpty()) {
      return Tours.EMPTY;
    }
    Set<UUID> tourIds =
        members.findByShipmentIdIn(shipmentIds).stream()
            .map(VehicleTourShipment::getTourId)
            .collect(Collectors.toSet());
    Tours idle = idleTours(shipmentIds);
    if (tourIds.isEmpty()) {
      return idle;
    }
    List<VehicleTourEntitlement> rows = entitlements.findByTourIdInOrderByCreatedAtAsc(tourIds);
    Map<UUID, VehicleTour> tourById = new HashMap<>();
    tours.findAllById(tourIds).forEach(tour -> tourById.put(tour.getId(), tour));
    Map<UUID, List<EntitlementTl>> byTour = new LinkedHashMap<>();
    // DA-20b P2: turun sabit payları (poliçe, amortisman, sabit maaş; tek kaynak) sefer kârına.
    for (VehicleTour tour : tourById.values()) {
      if (tour.isDeleted()) {
        continue;
      }
      // Kârlılık detayı için satır satır (çekici/dorse/şoför); toplam fixedTotalTl ile aynı.
      var fixed = sheets.fixedLinesTl(tour);
      if (fixed != null) {
        for (TourSheetService.FixedLineTl line : fixed) {
          if (line.tl().signum() != 0) {
            byTour
                .computeIfAbsent(tour.getId(), key -> new ArrayList<>())
                .add(
                    new EntitlementTl(
                        tour.getId(),
                        FIXED_SHARE,
                        line.tl(),
                        line.label(),
                        line.role(),
                        tour.getEndDate(),
                        line.currency(),
                        line.amount()));
          }
        }
      }
    }
    for (VehicleTourEntitlement row : rows) {
      VehicleTour tour = tourById.get(row.getTourId());
      if (tour == null || tour.isDeleted()) {
        continue;
      }
      LocalDate date =
          row.getEntitlementDate() != null
              ? row.getEntitlementDate()
              : tour.getEndDate() != null ? tour.getEndDate() : tour.getStartDate();
      if (row.getKind() == TourTypes.EntitlementKind.TRIP_FEE
          && tripFees.automatic(tour.getDriverId(), date)) {
        // DA-20b P3: sefer ücretli şoförde ücret ProfitBasis'e seferden gelir (çift sayım yok).
        continue;
      }
      try {
        var tl =
            rates.convert(new Money(row.getAmount(), row.getCurrency()), date, null).tlAmount();
        byTour
            .computeIfAbsent(row.getTourId(), key -> new ArrayList<>())
            .add(
                new EntitlementTl(
                    row.getTourId(),
                    row.getKind().name(),
                    tl,
                    row.getKind().label()
                        + (row.getNote() == null || row.getNote().isBlank()
                            ? ""
                            : " — " + row.getNote().strip()),
                    "DRIVER",
                    date,
                    row.getCurrency(),
                    row.getAmount()));
      } catch (BusinessException ex) {
        // Kur yok: satır kâra girmez (tur kartı kur uyarısını gösterir).
      }
    }
    Map<UUID, List<UUID>> membersByTour = new LinkedHashMap<>();
    if (!byTour.isEmpty()) {
      for (VehicleTourShipment member :
          members.findByTourIdInOrderByCreatedAtAsc(byTour.keySet())) {
        membersByTour
            .computeIfAbsent(member.getTourId(), key -> new ArrayList<>())
            .add(member.getShipmentId());
      }
    }
    membersByTour.putAll(idle.membersByTour());
    byTour.putAll(idle.entitlements());
    return byTour.isEmpty() ? Tours.EMPTY : new Tours(membersByTour, byTour);
  }

  /**
   * DA-22 (2026-12-04): tura bağlı olmayan seferlerin araç-ay grubu, sanal bir tur gibi döner
   * (kimlik araç + aydan türetilir). Satırlar mutabakattaki ay kalanıdır (F − Y); ProfitBasis bunu
   * turdaki gibi gelir ağırlığıyla grubun seferlerine böler. Tarih ay sonu (ay bitmediyse bugün):
   * USD görünümü o günün kurunu kullanır.
   */
  private Tours idleTours(Collection<UUID> shipmentIds) {
    List<FixedCostReconciliationService.IdleGroup> groups = reconciliation.idleGroups(shipmentIds);
    if (groups.isEmpty()) {
      return Tours.EMPTY;
    }
    Map<UUID, List<UUID>> membersByTour = new LinkedHashMap<>();
    Map<UUID, List<EntitlementTl>> byTour = new LinkedHashMap<>();
    LocalDate today = clock.today();
    for (FixedCostReconciliationService.IdleGroup group : groups) {
      UUID key =
          UUID.nameUUIDFromBytes(
              ("idle-fixed:" + group.vehicleId() + ":" + group.month())
                  .getBytes(StandardCharsets.UTF_8));
      LocalDate end = group.month().atEndOfMonth();
      LocalDate date = end.isAfter(today) ? today : end;
      membersByTour.put(key, group.members());
      List<EntitlementTl> lines = new ArrayList<>();
      for (FixedCostReconciliationService.IdleLine line : group.lines()) {
        lines.add(
            new EntitlementTl(
                key, FIXED_SHARE, line.tl(), line.label(), line.role(), date, "TRY", line.tl()));
      }
      byTour.put(key, lines);
    }
    return new Tours(membersByTour, byTour);
  }
}
