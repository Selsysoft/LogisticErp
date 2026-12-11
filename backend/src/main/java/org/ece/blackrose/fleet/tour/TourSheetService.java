package org.ece.blackrose.fleet.tour;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.FleetSettings;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.FleetSettingsRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.tour.TourRepositories.FixedCostDefinitionRepository;
import org.ece.blackrose.fleet.tour.TourRepositories.VehicleTourEntitlementRepository;
import org.ece.blackrose.fleet.tour.TourRepositories.VehicleTourFixedShareRepository;
import org.ece.blackrose.fleet.tour.TourRepositories.VehicleTourShipmentRepository;
import org.ece.blackrose.fleet.tour.TourSheetCalculator.FuelCheck;
import org.ece.blackrose.fleet.tour.TourSheetCalculator.FuelInputs;
import org.ece.blackrose.fleet.tour.TourSheetCalculator.PricePoint;
import org.ece.blackrose.fleet.tour.TourSheetCalculator.ShareInput;
import org.ece.blackrose.fleet.tour.TourSheetCalculator.ShareResult;
import org.ece.blackrose.fleet.tour.TourSheetDtos.TourSheetFixedShare;
import org.ece.blackrose.fleet.tour.TourSheetDtos.TourSheetFuelCheck;
import org.ece.blackrose.fleet.tour.TourSheetDtos.TourSheetFuelLine;
import org.ece.blackrose.fleet.tour.TourSheetDtos.TourSheetIncome;
import org.ece.blackrose.fleet.tour.TourSheetDtos.TourSheetOutput;
import org.ece.blackrose.fleet.tour.TourSheetDtos.TourSheetPayableLine;
import org.ece.blackrose.fleet.tour.TourSheetDtos.TourSheetResponse;
import org.ece.blackrose.fleet.tour.TourSheetDtos.TourSheetTank;
import org.ece.blackrose.fleet.tour.TourSheetDtos.TourSheetWarning;
import org.ece.blackrose.fleet.tour.TourTypes.EntitlementKind;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostAllocation;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostKind;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostPeriod;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostScope;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.service.ProfitBasis;
import org.ece.blackrose.shipment.service.ProfitBasis.ShipmentProfit;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Sefer Hesabı" (K12; 14 §5): turun verisini okur, formülleri {@link TourSheetCalculator}'a
 * bırakır. Salt okumadır, yazım yapmaz.
 *
 * <p><b>Kur kararı:</b> her kalem gerçekleştiği günün kuruyla görüntü para birimine çevrilir (TL
 * kuru oranı: kaynak TL kuru ÷ hedef TL kuru; {@link ExchangeRateService#findRate}: günlük elle kur
 * > TCMB'nin o gün ya da öncesindeki son kuru). Müşteri tablosunda TL/RUB/GEL masraflar
 * gerçekleştiği günün kuruyla USD'ye çevrilmiş görünüyor; tek kurla (tur bitişi) çevirmek erken
 * kalemleri bozardı. Gelir ProfitBasis'in TL'sidir ve tahmini gelirin TL'ye çevrildiği gün olan
 * yükleme gününün kuruyla geri çevrilir (aynı kur: seferin kendi para birimi görüntü para birimiyse
 * tutar kuruşuna kadar korunur). Sabit paylar, depo fiyatı ve ek hak edişin tarihi boşsa tur bitiş
 * günü kullanılır. Kur bulunamayan kalem boş tutarla döner, toplama girmez ve uyarı yazılır.
 *
 * <p><b>Çift sayım yok:</b> ProfitBasis'ten yalnız gelir alınır; yakıt (mazot kartı) ve şoför
 * masrafları burada doğrudan okunur, ProfitBasis'in FUEL_ALLOCATED/gider tabanı kullanılmaz.
 *
 * <p><b>Yurt dışı yakıt:</b> yakıt istasyonunda ülke alanı yoktur; TL dışı para birimiyle alınan
 * yakıt yurt dışı sayılır.
 *
 * <p><b>Yakıt açığı fiyatı:</b> turdaki en yüksek yurt dışı litre fiyatı (müşteri örneğinde E100
 * 0,69 $ yerine Lukoil 0,923 $ kullanılmış: açık en pahalı yurt dışı fiyattan kesiliyor); yurt dışı
 * alım yoksa depo fiyatı. Elle açık (K12b): turda elle litre/fiyat varsa açık tutarı onlardan
 * (fiyat tur bitiş kuruyla görüntü para birimine), hesaplanan açık öneri olarak yanında kalır.
 *
 * <p><b>Sabit paylar (K12b):</b> filo ayarı {@code fixedCostAllocation} ile TOUR_MONTHLY (her tura
 * bir aylık pay) ya da DAILY_PRORATA (gün oranı, dinlenme kuralı); tür başına tek pay ({@link
 * TourSheetCalculator#allocate}). Kapalı turda paylar kapanış anlık görüntüsünden okunur.
 */
@Service
public class TourSheetService {

  static final String TRY = ExchangeRateService.LOCAL_CURRENCY;
  private static final String SHIP_PATTERN = "(gemi|feribot|ferry|ro-?ro)";
  private static final int RATE_PREFETCH_DAYS = 10;
  static final String ENTITLEMENT = "ENTITLEMENT";
  static final String DEDUCTION = "DEDUCTION";

  private final VehicleTourShipmentRepository links;
  private final VehicleTourEntitlementRepository entitlements;
  private final FixedCostDefinitionRepository fixedCosts;
  private final VehicleTourFixedShareRepository snapshots;
  private final FleetSettingsRepository fleetSettings;
  private final ShipmentRepository shipments;
  private final VehicleRepository vehicles;
  private final DriverRepository drivers;
  private final ProfitBasis profit;
  private final ExchangeRateService rates;
  private final TenantClock clock;

  @PersistenceContext private EntityManager entityManager;

  @SuppressWarnings("java:S107")
  public TourSheetService(
      VehicleTourShipmentRepository links,
      VehicleTourEntitlementRepository entitlements,
      FixedCostDefinitionRepository fixedCosts,
      VehicleTourFixedShareRepository snapshots,
      FleetSettingsRepository fleetSettings,
      ShipmentRepository shipments,
      VehicleRepository vehicles,
      DriverRepository drivers,
      ProfitBasis profit,
      ExchangeRateService rates,
      TenantClock clock) {
    this.links = links;
    this.entitlements = entitlements;
    this.fixedCosts = fixedCosts;
    this.snapshots = snapshots;
    this.fleetSettings = fleetSettings;
    this.shipments = shipments;
    this.vehicles = vehicles;
    this.drivers = drivers;
    this.profit = profit;
    this.rates = rates;
    this.clock = clock;
  }

  /**
   * Ham (maskesiz) sabit pay: anlık görüntü ve araç-ay mutabakatı içindir. {@code amount} turun
   * görüntü para birimindedir (kur yoksa boş); {@code originalAmount} tanımın tutarıdır.
   */
  public record RawShare(
      UUID definitionId,
      FixedCostScope scope,
      UUID vehicleId,
      UUID driverId,
      String kind,
      String label,
      String period,
      BigDecimal originalAmount,
      String originalCurrency,
      BigDecimal amount,
      Integer days) {

    RawShare with(BigDecimal newAmount, Integer newDays) {
      return new RawShare(
          definitionId,
          scope,
          vehicleId,
          driverId,
          kind,
          label,
          period,
          originalAmount,
          originalCurrency,
          newAmount,
          newDays);
    }
  }

  /** Kapanış anlık görüntüsü: maskesiz net (görüntü para biriminde) ve sabit paylar. */
  public record Snapshot(BigDecimal net, List<RawShare> shares) {}

  /** Varsayılan amortisman tabanı (araç alış bilgisi). */
  public record Purchase(
      UUID vehicleId, String plate, BigDecimal price, String currency, LocalDate date) {}

  /** Kapsam denetimi çağıranda ({@link VehicleTourService#visible}). */
  @Transactional(readOnly = true)
  public TourSheetResponse sheet(VehicleTour tour) {
    return compute(tour, true).response();
  }

  /** Kapanış anlık görüntüsü için maskesiz hesap (mali izinden bağımsız). */
  @Transactional(readOnly = true)
  public Snapshot snapshot(VehicleTour tour) {
    Ctx c = compute(tour, false);
    return new Snapshot(c.rawNet(), List.copyOf(c.fixedRaw));
  }

  /**
   * DA-20b P2: turun sabit paylarının TL toplamı (kapalı turda anlık görüntü). Yalnız sabit pay
   * hesabını çalıştırır, {@link ProfitBasis}'i çağırmaz (sefer kârı bunu kullanır; döngü yok). Kur
   * bulunamazsa boş.
   */
  @Transactional(readOnly = true)
  public BigDecimal fixedTotalTl(VehicleTour tour) {
    Ctx c = new Ctx(tour);
    fixedShares(c);
    if (c.fixedRaw.isEmpty()) {
      return BigDecimal.ZERO.setScale(2);
    }
    if (c.fixedRaw.stream().anyMatch(r -> r.amount() == null)) {
      return null;
    }
    BigDecimal rate = c.rates.tl(tour.getDisplayCurrency(), tour.getEndDate());
    return rate == null
        ? null
        : c.fixedTotal.multiply(rate).setScale(2, java.math.RoundingMode.HALF_UP);
  }

  /**
   * Sabit payların satır satır TL karşılığı (kârlılık detayı): rol TRACTOR / TRAILER / DRIVER /
   * GENERAL. Toplam {@link #fixedTotalTl} ile aynıdır (yuvarlama farkı son satıra); tutarı ya da
   * kuru bilinmeyen satır varsa boş.
   */
  @Transactional(readOnly = true)
  public List<FixedLineTl> fixedLinesTl(VehicleTour tour) {
    Ctx c = new Ctx(tour);
    fixedShares(c);
    if (c.fixedRaw.isEmpty()) {
      return List.of();
    }
    if (c.fixedRaw.stream().anyMatch(r -> r.amount() == null)) {
      return null;
    }
    BigDecimal rate = c.rates.tl(tour.getDisplayCurrency(), tour.getEndDate());
    if (rate == null) {
      return null;
    }
    BigDecimal total = c.fixedTotal.multiply(rate).setScale(2, java.math.RoundingMode.HALF_UP);
    List<FixedLineTl> lines = new ArrayList<>();
    BigDecimal sum = BigDecimal.ZERO;
    for (int i = 0; i < c.fixedRaw.size(); i++) {
      RawShare r = c.fixedRaw.get(i);
      BigDecimal tl =
          i == c.fixedRaw.size() - 1
              ? total.subtract(sum)
              : r.amount().multiply(rate).setScale(2, java.math.RoundingMode.HALF_UP);
      sum = sum.add(tl);
      String role =
          r.vehicleId() != null && r.vehicleId().equals(tour.getTractorId())
              ? "TRACTOR"
              : r.vehicleId() != null && r.vehicleId().equals(tour.getTrailerId())
                  ? "TRAILER"
                  : r.scope() == FixedCostScope.DRIVER ? "DRIVER" : "GENERAL";
      lines.add(
          new FixedLineTl(r.kind(), r.label(), role, tl, r.amount(), tour.getDisplayCurrency()));
    }
    return lines;
  }

  /** Sabit pay satırının TL karşılığı; {@code amount} tur görüntü para birimindedir. */
  public record FixedLineTl(
      String kind, String label, String role, BigDecimal tl, BigDecimal amount, String currency) {}

  /**
   * Turun maskesiz neti: kapalı ve anlık görüntülü turda saklanan net, değilse hesap. Liste ve
   * ayrıntı yanıtındaki net bunu kullanır.
   */
  @Transactional(readOnly = true)
  public BigDecimal net(VehicleTour tour) {
    if (tour.hasSnapshot()) {
      return tour.getClosedNet();
    }
    return compute(tour, false).rawNet();
  }

  private Ctx compute(VehicleTour tour, boolean full) {
    Ctx c = new Ctx(tour);
    c.rates.prefetch(
        tour.getDisplayCurrency(),
        tour.getStartDate().minusDays(RATE_PREFETCH_DAYS),
        tour.getEndDate());
    incomes(c);
    outputs(c);
    fuelCard(c);
    tank(c);
    fixedShares(c);
    payable(c);
    if (full) {
      warnings(c);
    }
    return c;
  }

  // ------------------------------------------------------------------ girdiler

  private void incomes(Ctx c) {
    List<UUID> ids =
        links.findByTourIdOrderByCreatedAtAsc(c.tour.getId()).stream()
            .map(VehicleTourShipment::getShipmentId)
            .toList();
    c.shipmentIds.addAll(ids);
    if (ids.isEmpty()) {
      c.warn("TOUR_NO_SHIPMENTS", "Tura bağlı sefer yok; girdiler boş.");
      return;
    }
    Map<UUID, Shipment> byId = new HashMap<>();
    shipments.findAllById(ids).forEach(s -> byId.put(s.getId(), s));
    Map<UUID, ShipmentProfit> profits = new HashMap<>();
    profit.ofIds(ids).forEach(p -> profits.put(p.shipmentId(), p));
    Set<UUID> accounts = new HashSet<>();
    byId.values().forEach(s -> accounts.add(s.getAccountId()));
    Map<UUID, String> names = accountNames(accounts);
    for (UUID id : ids) {
      Shipment s = byId.get(id);
      ShipmentProfit p = profits.get(id);
      if (s == null || p == null) {
        continue;
      }
      LocalDate date =
          s.getPlannedPickup() == null ? c.tour.getEndDate() : clock.dateOf(s.getPlannedPickup());
      BigDecimal revenueTl = p.revenueTl();
      BigDecimal amount = revenueTl == null ? null : c.rates.convert(revenueTl, TRY, date);
      if (revenueTl == null) {
        c.warn("REVENUE_UNKNOWN", "Sefer " + s.getNumber() + " geliri bilinmiyor (kur yok).");
      }
      c.inputsTotal = add(c.inputsTotal, amount);
      c.inputs.add(
          new TourSheetIncome(
              id,
              s.getNumber(),
              s.getOrigin() + " → " + s.getDestination(),
              names.get(s.getAccountId()),
              date,
              m(s.getNet().amount()),
              s.getCurrency(),
              p.invoiced(),
              m(amount)));
    }
  }

  // ------------------------------------------------------------------ çıktılar

  private void outputs(Ctx c) {
    UUID driver = c.tour.getDriverId();
    List<VehicleTourEntitlement> entitlementList =
        entitlements.findByTourIdOrderByCreatedAtAsc(c.tour.getId());
    if (driver != null) {
      driverExpenses(c, driver);
      driverVehicleExpenses(c, driver);
      perDiems(c, driver);
      if (entitlementList.stream().noneMatch(e -> e.getKind() == EntitlementKind.TRIP_FEE)) {
        automaticTripFees(c, driver);
      }
    } else {
      c.warn("TOUR_NO_DRIVER", "Turun şoförü seçilmemiş; şoför masrafı ve kesintiler okunmadı.");
    }
    for (VehicleTourEntitlement e : entitlementList) {
      LocalDate date =
          e.getEntitlementDate() == null ? c.tour.getEndDate() : e.getEntitlementDate();
      BigDecimal amount = c.rates.convert(e.getAmount(), e.getCurrency(), date);
      String text =
          e.getNote() == null ? e.getKind().label() : e.getKind().label() + " · " + e.getNote();
      c.addOutput(
          new Out(
              ENTITLEMENT,
              e.getId(),
              e.getKind().name(),
              text,
              date,
              e.getAmount(),
              e.getCurrency(),
              amount,
              null,
              null,
              e.isPaidByCompany()));
      if (!e.isPaidByCompany()) {
        c.plus(e.getKind().name(), e.getId(), text, date, e.getAmount(), e.getCurrency(), amount);
      }
    }
  }

  private void driverExpenses(Ctx c, UUID driver) {
    List<?> rows =
        entityManager
            .createNativeQuery(
                """
                select de.id, de.expense_date, de.kind, de.description, de.amount, de.currency,
                  coalesce((select sum(cs.amount) from cost_share cs
                     where cs.deleted = false and cs.status <> 'REVERSED' and cs.party = 'CUSTOMER'
                       and cs.currency = de.currency
                       and ((cs.source_type = 'DRIVER_EXPENSE' and cs.source_id = de.id)
                         or (cs.source_type = 'TRIP_COST' and cs.source_id = de.trip_cost_id))), 0),
                  coalesce((select sum(cs.amount) from cost_share cs
                     where cs.deleted = false and cs.status <> 'REVERSED'
                       and cs.party in ('DRIVER', 'SUBCONTRACTOR') and cs.currency = de.currency
                       and ((cs.source_type = 'DRIVER_EXPENSE' and cs.source_id = de.id)
                         or (cs.source_type = 'TRIP_COST' and cs.source_id = de.trip_cost_id))), 0)
                from driver_expense de
                where de.deleted = false and de.status = 'APPROVED' and de.driver_id = :driver
                  and (de.shipment_id in (:ships)
                       or (de.shipment_id is null and de.expense_date between :from and :to))
                order by de.expense_date, de.created_at
                """)
            .setParameter("driver", driver)
            .setParameter("ships", c.shipmentsOrNone())
            .setParameter("from", c.tour.getStartDate())
            .setParameter("to", c.tour.getEndDate())
            .getResultList();
    for (Object item : rows) {
      Object[] r = (Object[]) item;
      UUID id = uuid(r[0]);
      LocalDate date = date(r[1]);
      String kind = String.valueOf(r[2]);
      String text = r[3] == null ? kind : r[3].toString();
      BigDecimal original = (BigDecimal) r[4];
      String currency = r[5].toString().trim();
      BigDecimal amount = c.rates.convert(original, currency, date);
      BigDecimal customer = c.rates.convert((BigDecimal) r[6], currency, date);
      BigDecimal driverShare = c.rates.convert((BigDecimal) r[7], currency, date);
      if ("FUEL".equals(kind)) {
        c.driverFuel = true;
      }
      c.addOutput(
          new Out(
              "DRIVER_EXPENSE",
              id,
              kind,
              text,
              date,
              original,
              currency,
              amount,
              customer,
              driverShare,
              false));
      BigDecimal reimbursable = amount == null ? null : amount.subtract(nz(driverShare));
      c.plus("DRIVER_EXPENSE", id, text, date, original, currency, reimbursable);
    }
  }

  /**
   * Şoförün cebinden ödediği yakıt/gemi dışı araç masrafları (ör. geçiş, ceza, onarım): şoför
   * carisine ve tur hak edişine eklenir (kendi payı düşülerek); yakıt/AdBlue/gemi {@link #fuelCard}
   * tarafından zaten okunur ve {@code driver_expense} bağlantılı olanlar elenir.
   */
  private void driverVehicleExpenses(Ctx c, UUID driver) {
    List<?> rows =
        entityManager
            .createNativeQuery(
                """
                select ve.id, ve.expense_date, ve.kind, ve.description, ve.amount, ve.currency,
                  coalesce((select sum(cs.amount) from cost_share cs
                     where cs.deleted = false and cs.status <> 'REVERSED' and cs.party = 'CUSTOMER'
                       and cs.currency = ve.currency and cs.source_type = 'VEHICLE_EXPENSE'
                       and cs.source_id = ve.id), 0),
                  coalesce((select sum(cs.amount) from cost_share cs
                     where cs.deleted = false and cs.status <> 'REVERSED'
                       and cs.party in ('DRIVER', 'SUBCONTRACTOR') and cs.currency = ve.currency
                       and cs.source_type = 'VEHICLE_EXPENSE' and cs.source_id = ve.id), 0)
                from vehicle_expense ve
                where ve.deleted = false and ve.paid_by = 'DRIVER' and ve.driver_id = :driver
                  and ve.kind not in ('FUEL', 'ADBLUE')
                  and not (ve.kind = 'OTHER' and lower(coalesce(ve.description, '')) ~ :pattern)
                  and ((ve.vehicle_id in (:vehicles) and ve.expense_date between :from and :to)
                       or exists (select 1 from trip_cost tc where tc.vehicle_expense_id = ve.id
                                  and tc.shipment_id in (:ships) and tc.deleted = false))
                  and not exists (select 1 from driver_expense de join trip_cost tc
                                  on tc.id = de.trip_cost_id
                                  where de.deleted = false and tc.vehicle_expense_id = ve.id)
                order by ve.expense_date, ve.created_at
                """)
            .setParameter("driver", driver)
            .setParameter("pattern", SHIP_PATTERN)
            .setParameter("vehicles", c.vehicleIds())
            .setParameter("from", c.tour.getStartDate())
            .setParameter("to", c.tour.getEndDate())
            .setParameter("ships", c.shipmentsOrNone())
            .getResultList();
    for (Object item : rows) {
      Object[] r = (Object[]) item;
      UUID id = uuid(r[0]);
      LocalDate date = date(r[1]);
      String kind = String.valueOf(r[2]);
      String text = r[3] == null || r[3].toString().isBlank() ? kind : r[3].toString();
      BigDecimal original = (BigDecimal) r[4];
      String currency = r[5].toString().trim();
      BigDecimal amount = c.rates.convert(original, currency, date);
      BigDecimal customer = c.rates.convert((BigDecimal) r[6], currency, date);
      BigDecimal driverShare = c.rates.convert((BigDecimal) r[7], currency, date);
      c.addOutput(
          new Out(
              "VEHICLE_EXPENSE",
              id,
              kind,
              text,
              date,
              original,
              currency,
              amount,
              customer,
              driverShare,
              false));
      BigDecimal reimbursable = amount == null ? null : amount.subtract(nz(driverShare));
      c.plus("DRIVER_EXPENSE", id, text, date, original, currency, reimbursable);
    }
  }

  /**
   * Maaş tanımında sefer ücretli ({@code TRIP_FEE}) şoförün bu turdaki sefer hak edişleri: önce
   * gerçekleşen {@code trip_fee_accrual}, yoksa açık seferler için geçerli {@code
   * salary_definition} üzerinden hesaplanır (yalnız turda elle {@code TRIP_FEE} girilmemişse).
   */
  private void automaticTripFees(Ctx c, UUID driver) {
    if (c.shipmentIds.isEmpty()) {
      return;
    }
    Set<UUID> accruedShipments = new HashSet<>();
    for (Object item :
        entityManager
            .createNativeQuery(
                """
                select tfa.id, tfa.shipment_id, s.number, tfa.trip_date, tfa.amount, tfa.currency
                from trip_fee_accrual tfa
                  join shipment s on s.id = tfa.shipment_id
                  join personnel p on p.id = tfa.personnel_id and p.deleted = false
                where tfa.deleted = false and tfa.status = 'ACTIVE'
                  and tfa.shipment_id in (:ships) and p.driver_id = :driver
                order by tfa.trip_date, s.number
                """)
            .setParameter("ships", c.shipmentIds)
            .setParameter("driver", driver)
            .getResultList()) {
      Object[] r = (Object[]) item;
      UUID id = uuid(r[0]);
      UUID shipmentId = uuid(r[1]);
      accruedShipments.add(shipmentId);
      String text = "Sefer ücreti · " + c.tour.getTourNo() + " (Maaş tanımı)";
      LocalDate date = date(r[3]);
      BigDecimal original = (BigDecimal) r[4];
      String currency = r[5].toString().trim();
      BigDecimal amount = c.rates.convert(original, currency, date);
      c.addOutput(
          new Out(
              "TRIP_FEE",
              id,
              "TRIP_FEE",
              text,
              date,
              original,
              currency,
              amount,
              null,
              null,
              false));
      c.plus("TRIP_FEE", id, text, date, original, currency, amount);
    }
    if (!accruedShipments.isEmpty()) {
      return;
    }
    for (Object item :
        entityManager
            .createNativeQuery(
                """
                with t as (
                  select s.id, s.number, coalesce(min(l.planned_start), s.planned_pickup) as at
                  from shipment s left join shipment_leg l on l.shipment_id = s.id and l.deleted = false
                  where s.id in (:ships) and s.deleted = false and s.status <> 'CANCELLED'
                    and exists (select 1 from shipment_leg sl where sl.shipment_id = s.id
                                and sl.deleted = false and sl.driver_id = :driver)
                  group by s.id, s.number, s.planned_pickup)
                select t.id, t.number, t.at, p.id as personnel_id
                from t join personnel p on p.driver_id = :driver and p.deleted = false
                where exists (select 1 from salary_definition d where d.personnel_id = p.id
                              and d.deleted = false and d.pay_model = 'TRIP_FEE')
                order by t.at, t.number
                """)
            .setParameter("ships", c.shipmentIds)
            .setParameter("driver", driver)
            .getResultList()) {
      Object[] r = (Object[]) item;
      UUID shipmentId = uuid(r[0]);
      LocalDate day = clock.dateOf(instant(r[2]));
      List<?> defs =
          entityManager
              .createNativeQuery(
                  "select trip_fee, coalesce(trip_fee_currency, currency) from salary_definition"
                      + " where personnel_id = :p and deleted = false and pay_model = 'TRIP_FEE'"
                      + " and valid_from <= :day and (valid_to is null or valid_to >= :day)"
                      + " order by valid_from desc")
              .setParameter("p", uuid(r[3]))
              .setParameter("day", day)
              .getResultList();
      if (defs.isEmpty()) {
        continue;
      }
      Object[] def = (Object[]) defs.get(0);
      BigDecimal original = (BigDecimal) def[0];
      String currency = def[1].toString().trim();
      BigDecimal amount = c.rates.convert(original, currency, day);
      String text = "Sefer ücreti · " + c.tour.getTourNo() + " (Maaş tanımı)";
      c.addOutput(
          new Out(
              "TRIP_FEE",
              shipmentId,
              "TRIP_FEE",
              text,
              day,
              original,
              currency,
              amount,
              null,
              null,
              false));
      c.plus("TRIP_FEE", shipmentId, text, day, original, currency, amount);
      break;
    }
  }

  private void perDiems(Ctx c, UUID driver) {
    if (c.shipmentIds.isEmpty()) {
      return;
    }
    List<?> rows =
        entityManager
            .createNativeQuery(
                """
                select p.id, p.approval_date, p.amount, p.currency, p.status, p.payment_date,
                       p.paid_amount, p.paid_currency, s.number
                from per_diem p join shipment s on s.id = p.shipment_id
                where p.deleted = false and p.status <> 'REVERSED' and p.driver_id = :driver
                  and p.shipment_id in (:ships)
                order by p.approval_date
                """)
            .setParameter("driver", driver)
            .setParameter("ships", c.shipmentIds)
            .getResultList();
    for (Object item : rows) {
      Object[] r = (Object[]) item;
      UUID id = uuid(r[0]);
      LocalDate date = date(r[1]);
      BigDecimal original = (BigDecimal) r[2];
      String currency = r[3].toString().trim();
      String text = "Harcırah · " + r[8];
      BigDecimal amount = c.rates.convert(original, currency, date);
      c.addOutput(
          new Out(
              "PER_DIEM",
              id,
              "PER_DIEM",
              text,
              date,
              original,
              currency,
              amount,
              null,
              null,
              false));
      c.plus("PER_DIEM", id, text, date, original, currency, amount);
      if ("PAID".equals(String.valueOf(r[4]))) {
        LocalDate paidOn = r[5] == null ? date : date(r[5]);
        BigDecimal paid = r[6] == null ? original : (BigDecimal) r[6];
        String paidCurrency = r[7] == null ? currency : r[7].toString().trim();
        c.minus(
            "PER_DIEM_PAID",
            id,
            "Harcırah ödemesi · " + r[8],
            paidOn,
            paid,
            paidCurrency,
            c.rates.convert(paid, paidCurrency, paidOn),
            false);
      }
    }
  }

  // ------------------------------------------------------------------ mazot kartı

  private void fuelCard(Ctx c) {
    List<?> rows =
        entityManager
            .createNativeQuery(
                """
                select ve.id, ve.expense_date, ve.kind, coalesce(fs.name, ve.station), ve.liters,
                       ve.amount, ve.currency, ve.paid_by
                from vehicle_expense ve left join fuel_station fs on fs.id = ve.fuel_station_id
                where ve.deleted = false and ve.vehicle_id = :tractor
                  and ve.kind in ('FUEL', 'ADBLUE')
                  and ve.expense_date between :from and :to
                order by ve.expense_date, ve.created_at
                """)
            .setParameter("tractor", c.tour.getTractorId())
            .setParameter("from", c.tour.getStartDate())
            .setParameter("to", c.tour.getEndDate())
            .getResultList();
    for (Object item : rows) {
      Object[] r = (Object[]) item;
      c.addFuel(
          uuid(r[0]),
          String.valueOf(r[2]),
          date(r[1]),
          r[3] == null ? null : r[3].toString(),
          (BigDecimal) r[4],
          (BigDecimal) r[5],
          r[6].toString().trim(),
          "DRIVER".equals(String.valueOf(r[7])));
    }
    List<UUID> tourVehicles = c.vehicleIds();
    List<?> ships =
        entityManager
            .createNativeQuery(
                """
                select ve.id, ve.expense_date, ve.description, ve.amount, ve.currency, ve.paid_by
                from vehicle_expense ve
                where ve.deleted = false and ve.vehicle_id in (:vehicles) and ve.kind = 'OTHER'
                  and ve.expense_date between :from and :to
                  and lower(coalesce(ve.description, '')) ~ :pattern
                union all
                select tc.id, coalesce(tc.cost_date, cast(:to as date)), tc.description, tc.amount,
                       tc.currency, 'SUPPLIER'
                from trip_cost tc left join shipment_leg l on l.id = tc.leg_id
                where tc.deleted = false and tc.status <> 'REVERSED' and tc.shipment_id in (:ships)
                  and tc.vehicle_expense_id is null
                  and not exists (select 1 from driver_expense de
                                  where de.trip_cost_id = tc.id and de.deleted = false)
                  and (l.transport_mode = 'SEA' or lower(coalesce(tc.description, '')) ~ :pattern)
                """)
            .setParameter("vehicles", tourVehicles)
            .setParameter("from", c.tour.getStartDate())
            .setParameter("to", c.tour.getEndDate())
            .setParameter("pattern", SHIP_PATTERN)
            .setParameter("ships", c.shipmentsOrNone())
            .getResultList();
    for (Object item : ships) {
      Object[] r = (Object[]) item;
      c.addFuel(
          uuid(r[0]),
          "SHIP",
          date(r[1]),
          r[2] == null ? null : r[2].toString(),
          null,
          (BigDecimal) r[3],
          r[4].toString().trim(),
          "DRIVER".equals(String.valueOf(r[5])));
    }
  }

  // ------------------------------------------------------------------ depo ve mutabakat

  private void tank(Ctx c) {
    VehicleTour t = c.tour;
    BigDecimal price = null;
    String source = null;
    if (t.getTankPrice() != null) {
      price = c.rates.convertPrice(t.getTankPrice(), t.getTankPriceCurrency(), t.getEndDate());
      source = "MANUAL";
    } else {
      price = TourSheetCalculator.weightedPrice(c.abroadFuel);
      if (price != null) {
        source = "WEIGHTED_ABROAD";
      } else {
        price = lastAbroadPrice(c);
        source = price == null ? null : "LAST_ABROAD";
      }
    }
    if (price == null) {
      c.warn("TANK_PRICE_MISSING", "Depo mazotu fiyatı yok: yurt dışı yakıt alımı bulunamadı.");
    }
    if (t.getStartTankLiters() == null || t.getEndTankLiters() == null) {
      c.warn(
          "TANK_LEVELS_MISSING", "Gidiş/dönüş depo litresi girilmemiş; depo farkı hesaplanmadı.");
    }
    c.tankPrice = price;
    c.tankAdjustment =
        TourSheetCalculator.tankAdjustment(t.getStartTankLiters(), t.getEndTankLiters(), price);
    c.tank =
        new TourSheetTank(
            t.getStartTankLiters(), t.getEndTankLiters(), m(price), source, m(c.tankAdjustment));

    FuelCheck check =
        TourSheetCalculator.reconcile(
            new FuelInputs(
                t.getStartTankLiters(),
                t.getEndTankLiters(),
                c.fuelLiters,
                t.getTelemetryLiters(),
                t.getTelemetryKm(),
                t.getReeferHours(),
                t.getReeferDays(),
                t.getReeferLitersPerUnit(),
                t.getHeaterLiters(),
                t.getShortageToleranceLiters()));
    if (t.getTelemetryLiters() == null) {
      c.warn(
          "TELEMETRY_MISSING",
          "Seyir (takip cihazı) tüketimi girilmemiş; yakıt açığı hesaplanmadı.");
    }
    BigDecimal shortagePrice = TourSheetCalculator.maxPrice(c.abroadFuel);
    if (shortagePrice == null) {
      shortagePrice = price;
    }
    BigDecimal suggested =
        TourSheetCalculator.shortageAmount(check.shortageLiters(), shortagePrice);
    BigDecimal manualPrice =
        t.getShortagePriceManual() == null
            ? null
            : c.rates.convertPrice(
                t.getShortagePriceManual(), t.getShortagePriceCurrency(), t.getEndDate());
    boolean manual = t.getShortageLitersManual() != null || t.getShortagePriceManual() != null;
    c.shortageAmount =
        manual
            ? TourSheetCalculator.shortageAmount(
                t.getShortageLitersManual() != null
                    ? t.getShortageLitersManual()
                    : check.shortageLiters(),
                manualPrice != null ? manualPrice : shortagePrice)
            : suggested;
    Charged charged = charged(t);
    c.charged = charged;
    c.fuelCheck =
        new TourSheetFuelCheck(
            check.purchased(),
            check.consumed(),
            t.getTelemetryLiters(),
            check.reeferLiters(),
            t.getHeaterLiters(),
            check.expected(),
            t.getShortageToleranceLiters(),
            check.shortageLiters(),
            m(shortagePrice),
            m(c.shortageAmount),
            check.litersPer100Km(),
            charged == null ? null : charged.id(),
            charged == null ? null : m(charged.amount()),
            m(suggested),
            manual,
            t.getShortageLitersManual(),
            m(t.getShortagePriceManual()),
            FinancialMask.value(t.getShortagePriceCurrency()),
            m(manualPrice));
  }

  private BigDecimal lastAbroadPrice(Ctx c) {
    List<?> rows =
        entityManager
            .createNativeQuery(
                """
                select ve.expense_date, ve.liters, ve.amount, ve.currency from vehicle_expense ve
                where ve.deleted = false and ve.vehicle_id = :tractor and ve.kind = 'FUEL'
                  and ve.currency <> 'TRY' and ve.liters > 0 and ve.expense_date <= :to
                order by ve.expense_date desc, ve.created_at desc limit 1
                """)
            .setParameter("tractor", c.tour.getTractorId())
            .setParameter("to", c.tour.getEndDate())
            .getResultList();
    if (rows.isEmpty()) {
      return null;
    }
    Object[] r = (Object[]) rows.get(0);
    BigDecimal liters = (BigDecimal) r[1];
    BigDecimal unit =
        ((BigDecimal) r[2])
            .divide(liters, TourSheetCalculator.PRICE, java.math.RoundingMode.HALF_UP);
    return c.rates.convertPrice(unit, r[3].toString().trim(), date(r[0]));
  }

  /** Turun yakıt açığı kesintisi (iptal edilmemişse). */
  private Charged charged(VehicleTour t) {
    if (t.getFuelDeductionId() == null) {
      return null;
    }
    List<?> rows =
        entityManager
            .createNativeQuery(
                "select id, amount, currency, deduction_date from driver_deduction"
                    + " where id = :id and deleted = false and status = 'POSTED'")
            .setParameter("id", t.getFuelDeductionId())
            .getResultList();
    if (rows.isEmpty()) {
      return null;
    }
    Object[] r = (Object[]) rows.get(0);
    return new Charged(uuid(r[0]), (BigDecimal) r[1], r[2].toString().trim(), date(r[3]));
  }

  private record Charged(UUID id, BigDecimal amount, String currency, LocalDate date) {}

  // ------------------------------------------------------------------ sabit paylar

  private void fixedShares(Ctx c) {
    VehicleTour t = c.tour;
    if (t.hasSnapshot()) {
      c.fixedFromSnapshot = true;
      for (VehicleTourFixedShare row : snapshots.findByTourIdOrderByLineNoAsc(t.getId())) {
        c.addFixed(row.toRaw());
      }
      return;
    }
    FleetSettings settings = fleetSettings.findById(FleetSettings.SINGLETON_ID).orElseThrow();
    FixedCostAllocation method = settings.getFixedCostAllocation();
    List<UUID> tourVehicles = c.vehicleIds();
    UUID driver = t.getDriverId() == null ? BranchFilter.NONE : t.getDriverId();
    List<ShareInput<RawShare>> inputs =
        shareInputs(
            fixedCosts.candidates(t.getCompanyId(), tourVehicles, driver),
            purchases(tourVehicles),
            t.getStartDate(),
            t.getEndDate(),
            method == FixedCostAllocation.TOUR_MONTHLY);
    LocalDate effective = t.getStartDate();
    if (method == FixedCostAllocation.DAILY_PRORATA) {
      effective =
          TourSheetCalculator.effectiveStart(
              t.getStartDate(), previousEnd(t), settings.getRestGapDays());
      c.allocationDays = TourSheetCalculator.days(effective, t.getEndDate());
    }
    c.allocation = method;
    for (ShareResult<RawShare> r :
        TourSheetCalculator.allocate(inputs, t.getStartDate(), t.getEndDate(), effective, method)) {
      RawShare base = r.input().ref();
      BigDecimal amount = c.rates.convert(r.amount(), base.originalCurrency(), t.getEndDate());
      c.addFixed(base.with(amount, r.days()));
    }
  }

  /** Aynı çekicinin bu turdan önce biten son turunun bitişi (dinlenme kuralı). */
  private LocalDate previousEnd(VehicleTour t) {
    Object value =
        entityManager
            .createNativeQuery(
                "select max(end_date) from vehicle_tour where deleted = false"
                    + " and tractor_id = :tractor and id <> :id and end_date < :start")
            .setParameter("tractor", t.getTractorId())
            .setParameter("id", t.getId())
            .setParameter("start", t.getStartDate())
            .getSingleResult();
    return value == null ? null : date(value);
  }

  /** Araçların alış bilgisi (tek sorgu); alış bedeli olmayan dönmez. */
  List<Purchase> purchases(Collection<UUID> vehicleIds) {
    if (vehicleIds.isEmpty()) {
      return List.of();
    }
    List<Purchase> result = new ArrayList<>();
    for (Object item :
        entityManager
            .createNativeQuery(
                "select id, plate, purchase_price, purchase_price_currency, purchase_date"
                    + " from vehicle where id in (:ids) and purchase_price is not null"
                    + " order by plate")
            .setParameter("ids", vehicleIds)
            .getResultList()) {
      Object[] r = (Object[]) item;
      result.add(
          new Purchase(
              uuid(r[0]),
              String.valueOf(r[1]),
              (BigDecimal) r[2],
              r[3].toString().trim(),
              r[4] == null ? null : date(r[4])));
    }
    return result;
  }

  /**
   * Sabit pay girdileri: tanımlar (tür başına tek pay grubu) ve amortisman tanımı olmayan araçlar
   * için varsayılan amortisman (alış ÷ 60, alıştan 60 ay). {@code activeAtEnd}: TOUR_MONTHLY'de
   * varsayılan amortisman yalnız dönem sonunda sürüyorsa yazılır (K12 davranışı).
   */
  static List<ShareInput<RawShare>> shareInputs(
      List<FixedCostDefinition> definitions,
      List<Purchase> purchases,
      LocalDate from,
      LocalDate to,
      boolean activeAtEnd) {
    List<ShareInput<RawShare>> inputs = new ArrayList<>();
    Set<UUID> depreciationDefined = new HashSet<>();
    for (FixedCostDefinition d : definitions) {
      if (d.getKind() == FixedCostKind.DEPRECIATION
          && d.getScope() == FixedCostScope.VEHICLE
          && d.overlaps(from, to)) {
        depreciationDefined.add(d.getVehicleId());
      }
      inputs.add(
          new ShareInput<>(
              new RawShare(
                  d.getId(),
                  d.getScope(),
                  d.getVehicleId(),
                  d.getDriverId(),
                  d.getKind().name(),
                  d.getLabel(),
                  d.getPeriod().name(),
                  d.getAmount(),
                  d.getCurrency(),
                  null,
                  null),
              group(d),
              d.getValidFrom(),
              d.getValidTo(),
              d.getAmount(),
              d.getPeriod()));
    }
    for (Purchase p : purchases) {
      if (depreciationDefined.contains(p.vehicleId())
          || (activeAtEnd && !TourSheetCalculator.depreciating(p.date(), to))) {
        continue;
      }
      BigDecimal monthly = TourSheetCalculator.monthlyDepreciation(p.price());
      inputs.add(
          new ShareInput<>(
              new RawShare(
                  null,
                  FixedCostScope.VEHICLE,
                  p.vehicleId(),
                  null,
                  FixedCostKind.DEPRECIATION.name(),
                  "Amortisman · "
                      + p.plate()
                      + " (alış ÷ "
                      + TourSheetCalculator.DEPRECIATION_MONTHS
                      + " ay)",
                  FixedCostPeriod.MONTH.name(),
                  monthly,
                  p.currency(),
                  null,
                  null),
              "DEFAULT_DEPRECIATION|" + p.vehicleId(),
              null,
              p.date() == null
                  ? null
                  : p.date().plusMonths(TourSheetCalculator.DEPRECIATION_MONTHS).minusDays(1),
              monthly,
              FixedCostPeriod.MONTH));
    }
    return inputs;
  }

  /**
   * "Tür başına tek pay" grubu: kapsam + araç/sürücü + tür; OTHER türünde etiket de ayırır (farklı
   * "diğer" giderler ayrı paydır).
   */
  static String group(FixedCostDefinition d) {
    String key = d.getScope() + "|" + d.getVehicleId() + "|" + d.getDriverId() + "|" + d.getKind();
    return d.getKind() == FixedCostKind.OTHER
        ? key + "|" + d.getLabel().trim().toLowerCase(Locale.ROOT)
        : key;
  }

  // ------------------------------------------------------------------ şoför ödenecek

  private void payable(Ctx c) {
    UUID driver = c.tour.getDriverId();
    if (driver == null) {
      return;
    }
    VehicleTour t = c.tour;
    Instant from = clock.startOf(t.getStartDate());
    Instant to = clock.startOf(t.getEndDate().plusDays(1));
    for (Object item :
        entityManager
            .createNativeQuery(
                """
                select r.id, r.request_no, st.settlement_date, r.paid_at, r.amount, r.currency, r.kind
                from driver_advance_request r
                  left join settlement st on st.id = r.settlement_id and st.deleted = false
                where r.deleted = false and r.status = 'PAID' and r.driver_id = :driver
                  and (((st.settlement_date is not null and st.settlement_date between :fromDate and :toDate)
                        or (st.settlement_date is null and r.paid_at >= :from and r.paid_at < :to))
                       or r.shipment_id in (:ships))
                  and not exists (select 1 from driver_advance_installment i
                                  where i.advance_request_id = r.id and i.deleted = false)
                order by coalesce(st.settlement_date, cast(r.paid_at as date)), r.paid_at
                """)
            .setParameter("driver", driver)
            .setParameter("fromDate", t.getStartDate())
            .setParameter("toDate", t.getEndDate())
            .setParameter("from", from)
            .setParameter("to", to)
            .setParameter("ships", c.shipmentsOrNone())
            .getResultList()) {
      Object[] r = (Object[]) item;
      LocalDate date =
          r[2] != null
              ? date(r[2])
              : (r[3] == null ? t.getStartDate() : clock.dateOf(instant(r[3])));
      BigDecimal amount = (BigDecimal) r[4];
      String currency = r[5].toString().trim();
      c.minus(
          "ADVANCE",
          uuid(r[0]),
          "Avans " + r[1],
          date,
          amount,
          currency,
          c.rates.convert(amount, currency, date),
          false);
    }
    String period = YearMonth.from(t.getEndDate()).toString();
    for (Object item :
        entityManager
            .createNativeQuery(
                """
                select i.id, i.seq_no, i.amount, r.currency, r.request_no
                from driver_advance_installment i
                join driver_advance_request r on r.id = i.advance_request_id
                where i.deleted = false and r.deleted = false and r.status = 'PAID'
                  and r.driver_id = :driver and i.period = :period
                order by r.request_no, i.seq_no
                """)
            .setParameter("driver", driver)
            .setParameter("period", period)
            .getResultList()) {
      Object[] r = (Object[]) item;
      BigDecimal amount = (BigDecimal) r[2];
      String currency = r[3].toString().trim();
      c.minus(
          "INSTALLMENT",
          uuid(r[0]),
          "Taksitli avans " + r[4] + " · " + r[1] + ". taksit (" + period + ")",
          t.getEndDate(),
          amount,
          currency,
          c.rates.convert(amount, currency, t.getEndDate()),
          false);
    }
    for (Object item :
        entityManager
            .createNativeQuery(
                """
                select p.id, p.kind, p.payment_date, p.amount, p.currency from driver_payment p
                where p.deleted = false and p.status = 'POSTED' and p.driver_id = :driver
                  and p.payment_date between :from and :to
                order by p.payment_date
                """)
            .setParameter("driver", driver)
            .setParameter("from", t.getStartDate())
            .setParameter("to", t.getEndDate())
            .getResultList()) {
      Object[] r = (Object[]) item;
      LocalDate date = date(r[2]);
      BigDecimal amount = (BigDecimal) r[3];
      String currency = r[4].toString().trim();
      c.minus(
          "PAYMENT",
          uuid(r[0]),
          "Hesabına ödeme · " + r[1],
          date,
          amount,
          currency,
          c.rates.convert(amount, currency, date),
          false);
    }
    UUID fuelDeduction =
        t.getFuelDeductionId() == null ? BranchFilter.NONE : t.getFuelDeductionId();
    for (Object item :
        entityManager
            .createNativeQuery(
                """
                select d.id, d.kind, d.deduction_date, d.amount, d.currency, d.description
                from driver_deduction d
                where d.deleted = false and d.status = 'POSTED' and d.driver_id = :driver
                  and d.deduction_date between :from and :to and d.id <> :fuel
                order by d.deduction_date
                """)
            .setParameter("driver", driver)
            .setParameter("from", t.getStartDate())
            .setParameter("to", t.getEndDate())
            .setParameter("fuel", fuelDeduction)
            .getResultList()) {
      Object[] r = (Object[]) item;
      LocalDate date = date(r[2]);
      BigDecimal amount = (BigDecimal) r[3];
      String currency = r[4].toString().trim();
      c.minus(
          "DEDUCTION",
          uuid(r[0]),
          r[5] == null ? String.valueOf(r[1]) : r[5].toString(),
          date,
          amount,
          currency,
          c.rates.convert(amount, currency, date),
          false);
    }
    driverVehicleCostShares(c, driver);
    officialSalaryOffsets(c, driver);
    driverCashCollections(c, driver);
    if (c.charged != null) {
      c.minus(
          "FUEL_SHORTAGE",
          c.charged.id(),
          "Yakıt açığı kesintisi",
          c.charged.date(),
          c.charged.amount(),
          c.charged.currency(),
          c.rates.convert(c.charged.amount(), c.charged.currency(), c.charged.date()),
          false);
    } else if (t.getFuelDeductionId() == null
        && c.shortageAmount != null
        && c.shortageAmount.signum() > 0) {
      c.minus(
          "FUEL_SHORTAGE",
          null,
          "Yakıt açığı (öneri)",
          t.getEndDate(),
          c.shortageAmount,
          t.getDisplayCurrency(),
          c.shortageAmount,
          true);
    }
  }

  private void driverVehicleCostSharesForAccount(Ctx c, UUID accountId) {
    for (Object item :
        entityManager
            .createNativeQuery(
                """
                select cs.id, cs.share_date, cs.amount, cs.currency, ve.kind, ve.description
                from cost_share cs join vehicle_expense ve on ve.id = cs.source_id
                where cs.deleted = false and cs.status <> 'REVERSED'
                  and cs.party = 'DRIVER' and cs.source_type = 'VEHICLE_EXPENSE'
                  and cs.account_id = :accountId
                  and ve.deleted = false and ve.paid_by <> 'DRIVER'
                  and ((ve.vehicle_id in (:vehicles) and ve.expense_date between :from and :to)
                       or exists (select 1 from trip_cost tc where tc.vehicle_expense_id = ve.id
                                  and tc.shipment_id in (:ships) and tc.deleted = false))
                order by cs.share_date, cs.created_at
                """)
            .setParameter("accountId", accountId)
            .setParameter("vehicles", c.vehicleIds())
            .setParameter("from", c.tour.getStartDate())
            .setParameter("to", c.tour.getEndDate())
            .setParameter("ships", c.shipmentsOrNone())
            .getResultList()) {
      Object[] r = (Object[]) item;
      LocalDate date = date(r[1]);
      BigDecimal amount = (BigDecimal) r[2];
      String currency = r[3].toString().trim();
      String text =
          r[5] == null || r[5].toString().isBlank()
              ? "Masraf/ceza payı · " + r[4]
              : r[5].toString();
      c.minus(
          "COST_SHARE",
          uuid(r[0]),
          text,
          date,
          amount,
          currency,
          c.rates.convert(amount, currency, date),
          false);
    }
  }

  private void driverVehicleCostShares(Ctx c, UUID driver) {
    drivers
        .findById(driver)
        .map(Driver::getAccountId)
        .ifPresent(accountId -> driverVehicleCostSharesForAccount(c, accountId));
  }

  /**
   * Sefer ücretli (TRIP_FEE) şoföre o ay bankadan ödenen resmi maaş mahsubu (DA-23): aynı aydaki
   * ilk tur kartından düşülür, böylece ayda birden fazla tur varsa resmi maaş iki kez düşülmez.
   */
  private void officialSalaryOffsets(Ctx c, UUID driver) {
    LocalDate ref = c.tour.getEndDate() != null ? c.tour.getEndDate() : c.tour.getStartDate();
    if (ref == null) {
      return;
    }
    YearMonth period = YearMonth.from(ref);
    List<?> earliest =
        entityManager
            .createNativeQuery(
                """
                select id from vehicle_tour
                where deleted = false and driver_id = :driver
                  and start_date <= :monthEnd and end_date >= :monthStart
                order by start_date asc, created_at asc
                """)
            .setParameter("driver", driver)
            .setParameter("monthStart", period.atDay(1))
            .setParameter("monthEnd", period.atEndOfMonth())
            .setMaxResults(1)
            .getResultList();
    if (earliest.isEmpty() || !c.tour.getId().equals(uuid(earliest.get(0)))) {
      return;
    }
    for (Object item :
        entityManager
            .createNativeQuery(
                """
                select sp.id,
                       coalesce(fx.transaction_date, sp.payment_date),
                       coalesce(fx.amount, sp.amount),
                       coalesce(fx.currency, sp.currency)
                from salary_payment sp
                  join salary_accrual sa on sa.id = sp.accrual_id and sa.deleted = false
                  join salary_definition sd on sd.id = sa.salary_definition_id
                   and sd.deleted = false and sd.pay_model = 'TRIP_FEE'
                  join personnel p on p.id = sp.personnel_id and p.deleted = false
                  left join account_transaction fx
                    on fx.source_type = 'PAYMENT_FX_OUT'
                   and fx.source_id = sp.settlement_id
                   and fx.deleted = false
                   and fx.direction = 'DEBIT'
                where sp.deleted = false and sp.status = 'POSTED' and sp.part = 'OFFICIAL'
                  and sp.period = :period and p.driver_id = :driver
                order by sp.payment_date, sp.created_at
                """)
            .setParameter("period", period.toString())
            .setParameter("driver", driver)
            .getResultList()) {
      Object[] r = (Object[]) item;
      LocalDate date = date(r[1]);
      BigDecimal amount = (BigDecimal) r[2];
      String currency = r[3].toString().trim();
      c.minus(
          "OFFICIAL_SALARY_OFFSET",
          uuid(r[0]),
          "Resmi maaş mahsubu (banka · " + period + ")",
          date,
          amount,
          currency,
          c.rates.convert(amount, currency, date),
          false);
    }
  }

  private void driverCashCollections(Ctx c, UUID driver) {
    for (Object item :
        entityManager
            .createNativeQuery(
                """
                select dcc.id, dcc.collection_date, dcc.amount, dcc.currency, a.name, dcc.note
                from driver_cash_collection dcc join account a on a.id = dcc.customer_id
                where dcc.deleted = false and dcc.status = 'POSTED' and dcc.driver_id = :driver
                  and (dcc.shipment_id in (:ships)
                       or (dcc.shipment_id is null and dcc.collection_date between :from and :to))
                order by dcc.collection_date, dcc.created_at
                """)
            .setParameter("driver", driver)
            .setParameter("ships", c.shipmentsOrNone())
            .setParameter("from", c.tour.getStartDate())
            .setParameter("to", c.tour.getEndDate())
            .getResultList()) {
      Object[] r = (Object[]) item;
      LocalDate date = date(r[1]);
      BigDecimal amount = (BigDecimal) r[2];
      String currency = r[3].toString().trim();
      String text = "Alıcıdan tahsilat · " + r[4] + (r[5] == null ? "" : " (" + r[5] + ")");
      c.minus(
          "CUSTOMER_COLLECTION",
          uuid(r[0]),
          text,
          date,
          amount,
          currency,
          c.rates.convert(amount, currency, date),
          false);
    }
  }

  // ------------------------------------------------------------------ uyarılar

  private void warnings(Ctx c) {
    if (c.driverFuel) {
      c.warn(
          "DRIVER_FUEL_EXPENSE",
          "Şoför masraflarında yakıt var; litresi bilinmediği için yakıt mutabakatına girmez.");
    }
    long unlinked =
        ((Number)
                entityManager
                    .createNativeQuery(
                        """
                        select count(distinct s.id) from shipment s
                        join shipment_leg l on l.shipment_id = s.id and l.deleted = false
                        where s.deleted = false and s.status <> 'CANCELLED'
                          and l.vehicle_id = :tractor
                          and s.planned_pickup >= :from and s.planned_pickup < :to
                          and not exists (select 1 from vehicle_tour_shipment ts
                                          where ts.shipment_id = s.id and ts.deleted = false)
                        """)
                    .setParameter("tractor", c.tour.getTractorId())
                    .setParameter("from", clock.startOf(c.tour.getStartDate()))
                    .setParameter("to", clock.startOf(c.tour.getEndDate().plusDays(1)))
                    .getSingleResult())
            .longValue();
    if (unlinked > 0) {
      c.warn(
          "UNLINKED_SHIPMENTS",
          "Çekicinin bu tarihlerde tura bağlı olmayan " + unlinked + " seferi var.");
    }
    for (String missing : c.rates.missing) {
      c.warn("RATE_MISSING", missing + " için kur bulunamadı; kalem toplama girmedi.");
    }
  }

  // ------------------------------------------------------------------ yardımcılar

  /** Cari adları (tek sorgu). */
  Map<UUID, String> accountNames(Collection<UUID> ids) {
    Map<UUID, String> result = new HashMap<>();
    List<UUID> list = ids.stream().filter(id -> id != null).toList();
    if (list.isEmpty()) {
      return result;
    }
    for (Object row :
        entityManager
            .createNativeQuery("select id, name from account where id in (:ids)")
            .setParameter("ids", list)
            .getResultList()) {
      Object[] cells = (Object[]) row;
      result.put(uuid(cells[0]), String.valueOf(cells[1]));
    }
    return result;
  }

  static UUID uuid(Object value) {
    return value instanceof UUID id ? id : UUID.fromString(value.toString());
  }

  static LocalDate date(Object value) {
    if (value instanceof LocalDate d) {
      return d;
    }
    if (value instanceof Date d) {
      return d.toLocalDate();
    }
    return LocalDate.parse(value.toString().substring(0, 10));
  }

  static Instant instant(Object value) {
    if (value instanceof Instant i) {
      return i;
    }
    if (value instanceof Timestamp ts) {
      return ts.toInstant();
    }
    if (value instanceof OffsetDateTime odt) {
      return odt.toInstant();
    }
    return Instant.parse(value.toString());
  }

  static BigDecimal add(BigDecimal total, BigDecimal amount) {
    return amount == null ? total : total.add(amount);
  }

  static BigDecimal nz(BigDecimal value) {
    return value == null ? BigDecimal.ZERO : value;
  }

  /** Mali maske. */
  static BigDecimal m(BigDecimal value) {
    return FinancialMask.value(value);
  }

  private record Out(
      String source,
      UUID id,
      String kind,
      String text,
      LocalDate date,
      BigDecimal original,
      String currency,
      BigDecimal amount,
      BigDecimal customerShare,
      BigDecimal driverShare,
      boolean paidByCompany) {}

  /** Kur önbelleği: (para birimi, gün) → TL kuru. Eksik kurlar uyarıya yazılır. */
  private final class Rates {
    private final String display;
    private final Map<String, Map<LocalDate, Optional<BigDecimal>>> cache = new HashMap<>();
    final Set<String> missing = new LinkedHashSet<>();

    Rates(String display) {
      this.display = display;
    }

    void prefetch(String currency, LocalDate from, LocalDate to) {
      if (TRY.equals(currency)) {
        return;
      }
      List<LocalDate> days = new ArrayList<>();
      for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
        days.add(d);
      }
      cache.computeIfAbsent(currency, k -> new HashMap<>()).putAll(rates.findRates(currency, days));
    }

    BigDecimal tl(String currency, LocalDate date) {
      if (TRY.equals(currency)) {
        return BigDecimal.ONE;
      }
      return cache
          .computeIfAbsent(currency, k -> new HashMap<>())
          .computeIfAbsent(date, d -> rates.findRate(currency, d))
          .orElse(null);
    }

    BigDecimal convert(BigDecimal amount, String currency, LocalDate date) {
      return convert(amount, currency, date, TourSheetCalculator.MONEY);
    }

    BigDecimal convertPrice(BigDecimal amount, String currency, LocalDate date) {
      return convert(amount, currency, date, TourSheetCalculator.PRICE);
    }

    private BigDecimal convert(BigDecimal amount, String currency, LocalDate date, int scale) {
      if (amount == null) {
        return null;
      }
      if (currency.equals(display)) {
        return amount.setScale(scale, java.math.RoundingMode.HALF_UP);
      }
      BigDecimal source = tl(currency, date);
      BigDecimal target = tl(display, date);
      if (source == null) {
        missing.add(currency + " (" + date + ")");
        return null;
      }
      if (target == null) {
        missing.add(display + " (" + date + ")");
        return null;
      }
      return TourSheetCalculator.convert(amount, source, target, scale);
    }
  }

  /** Bir hesap çalışmasının durumu. */
  private final class Ctx {
    final VehicleTour tour;
    final Rates rates;
    final List<UUID> shipmentIds = new ArrayList<>();
    final List<TourSheetIncome> inputs = new ArrayList<>();
    BigDecimal inputsTotal = BigDecimal.ZERO.setScale(2);
    final List<TourSheetOutput> outputs = new ArrayList<>();
    BigDecimal outputsTotal = BigDecimal.ZERO.setScale(2);
    BigDecimal recovered = BigDecimal.ZERO.setScale(2);
    final List<TourSheetFuelLine> fuel = new ArrayList<>();
    final List<PricePoint> abroadFuel = new ArrayList<>();
    BigDecimal fuelLiters = BigDecimal.ZERO.setScale(2);
    BigDecimal fuelTotal = BigDecimal.ZERO.setScale(2);
    BigDecimal tankPrice;
    BigDecimal tankAdjustment;
    TourSheetTank tank;
    TourSheetFuelCheck fuelCheck;
    BigDecimal shortageAmount;
    Charged charged;
    final List<TourSheetFixedShare> fixed = new ArrayList<>();
    final List<RawShare> fixedRaw = new ArrayList<>();
    BigDecimal fixedTotal = BigDecimal.ZERO.setScale(2);
    FixedCostAllocation allocation;
    Integer allocationDays;
    boolean fixedFromSnapshot;
    final List<TourSheetPayableLine> payable = new ArrayList<>();
    BigDecimal payPlus = BigDecimal.ZERO.setScale(2);
    BigDecimal payMinus = BigDecimal.ZERO.setScale(2);
    boolean driverFuel;
    final List<TourSheetWarning> warnings = new ArrayList<>();

    Ctx(VehicleTour tour) {
      this.tour = tour;
      this.rates = new Rates(tour.getDisplayCurrency());
    }

    List<UUID> shipmentsOrNone() {
      return shipmentIds.isEmpty() ? List.of(BranchFilter.NONE) : shipmentIds;
    }

    List<UUID> vehicleIds() {
      List<UUID> ids = new ArrayList<>();
      ids.add(tour.getTractorId());
      if (tour.getTrailerId() != null) {
        ids.add(tour.getTrailerId());
      }
      return ids;
    }

    void warn(String code, String message) {
      warnings.add(new TourSheetWarning(code, message));
    }

    void addFixed(RawShare r) {
      fixedRaw.add(r);
      fixedTotal = add(fixedTotal, r.amount());
      fixed.add(
          new TourSheetFixedShare(
              r.definitionId(),
              r.kind(),
              r.label(),
              r.period(),
              m(r.originalAmount()),
              r.originalCurrency(),
              m(r.amount()),
              r.days()));
    }

    BigDecimal rawNet() {
      return TourSheetCalculator.net(
          inputsTotal, outputsTotal, recovered, fuelTotal, fixedTotal, tankAdjustment);
    }

    void addOutput(Out o) {
      outputsTotal = add(outputsTotal, o.amount());
      recovered = add(recovered, o.customerShare());
      recovered = add(recovered, o.driverShare());
      outputs.add(
          new TourSheetOutput(
              o.source(),
              o.id(),
              o.kind(),
              o.text(),
              o.date(),
              m(o.original()),
              o.currency(),
              m(o.amount()),
              m(o.customerShare()),
              m(o.driverShare()),
              o.paidByCompany()));
    }

    @SuppressWarnings("java:S107")
    void addFuel(
        UUID id,
        String kind,
        LocalDate date,
        String station,
        BigDecimal liters,
        BigDecimal original,
        String currency,
        boolean byDriver) {
      BigDecimal amount = rates.convert(original, currency, date);
      boolean abroad = !TRY.equals(currency);
      BigDecimal unit =
          amount == null || liters == null || liters.signum() <= 0
              ? null
              : amount.divide(liters, TourSheetCalculator.PRICE, java.math.RoundingMode.HALF_UP);
      if ("FUEL".equals(kind) && liters != null) {
        fuelLiters = fuelLiters.add(liters);
        if (abroad && amount != null) {
          abroadFuel.add(new PricePoint(liters, amount));
        }
      }
      fuelTotal = add(fuelTotal, amount);
      fuel.add(
          new TourSheetFuelLine(
              id,
              kind,
              date,
              station,
              abroad,
              liters,
              m(original),
              currency,
              m(amount),
              m(unit),
              byDriver));
      if (byDriver) {
        plus("DRIVER_PAID_FUEL", id, "Şoförün ödediği " + kind, date, original, currency, amount);
      }
    }

    @SuppressWarnings("java:S107")
    void plus(
        String kind,
        UUID id,
        String text,
        LocalDate date,
        BigDecimal original,
        String currency,
        BigDecimal amount) {
      payPlus = add(payPlus, amount);
      payable.add(
          new TourSheetPayableLine(
              ENTITLEMENT, kind, id, text, date, m(original), currency, m(amount), false));
    }

    @SuppressWarnings("java:S107")
    void minus(
        String kind,
        UUID id,
        String text,
        LocalDate date,
        BigDecimal original,
        String currency,
        BigDecimal amount,
        boolean proposed) {
      payMinus = add(payMinus, amount);
      payable.add(
          new TourSheetPayableLine(
              DEDUCTION, kind, id, text, date, m(original), currency, m(amount), proposed));
    }

    TourSheetResponse response() {
      Vehicle tractor = vehicles.findById(tour.getTractorId()).orElse(null);
      Vehicle trailer =
          tour.getTrailerId() == null ? null : vehicles.findById(tour.getTrailerId()).orElse(null);
      Driver driver =
          tour.getDriverId() == null ? null : drivers.findById(tour.getDriverId()).orElse(null);
      BigDecimal net = rawNet();
      BigDecimal payableTotal = TourSheetCalculator.payable(payPlus, payMinus);
      return new TourSheetResponse(
          tour.getId(),
          tour.getTourNo(),
          tour.getStatus(),
          tour.getDisplayCurrency(),
          tour.getStartDate(),
          tour.getEndDate(),
          tractor == null ? null : tractor.getPlate(),
          trailer == null ? null : trailer.getPlate(),
          driver == null ? null : driver.getFullName(),
          inputs,
          m(inputsTotal),
          outputs,
          m(outputsTotal),
          m(recovered),
          fuel,
          fuelLiters,
          m(fuelTotal),
          tank,
          fuelCheck,
          fixed,
          m(fixedTotal),
          payable,
          m(payableTotal),
          m(net),
          warnings,
          allocation == null ? null : allocation.name(),
          allocationDays,
          fixedFromSnapshot);
    }
  }
}
