package org.ece.blackrose.fleet.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.stereotype.Component;

/**
 * P7-B3 döküm kaynakları: sefer, araç masrafı (yakıt dahil), sefer gideri, sürücü masrafı, masraf
 * payı, avans, harcırah/prim. Gider kümesi {@link FleetInsightService#vehicleCosts} ile aynı
 * kurallarla kurulur (aynı masraf bir kez: araç masrafına bağlı sefer gideri araç masrafı olarak,
 * sürücü masrafından doğan sefer gideri sürücü masrafı olarak sayılır; taşeron gideri hariç; masraf
 * payı geri kazanımdır, gider değildir). Tutarlar KDV hariç TL'dir; çevrilemeyen yabancı para null.
 * Silinmiş (ters çevrilmiş) kayıtlar listede yoktur.
 */
final class LedgerSources {

  private LedgerSources() {}

  /** Sefer etapları; araçta dorse olarak kullanılan etaplar da gelir. */
  @Component
  static class TripSource extends NativeLedgerSource {

    private static final String SQL =
        """
        select l.id, l.planned_start, l.vehicle_id, v.plate, l.driver_id, d.full_name,
               case when l.start_odometer is not null and l.end_odometer is not null
                         and l.end_odometer > l.start_odometer
                    then l.end_odometer - l.start_odometer end,
               null, null, s.status, s.id, s.number, l.origin, l.destination
        from shipment_leg l
          join shipment s on s.id = l.shipment_id and s.deleted = false
          left join vehicle v on v.id = l.vehicle_id
          left join driver d on d.id = l.driver_id
        where l.deleted = false and %s
          and l.planned_start >= :from and l.planned_start < :to
        order by l.planned_start
        """;

    TripSource(TenantClock clock) {
      super(clock);
    }

    @Override
    public Set<LedgerEntryType> types() {
      return Set.of(LedgerEntryType.TRIP);
    }

    @Override
    public List<LedgerEntry> vehicleEntries(UUID vehicleId, LocalDate from, LocalDate to) {
      return query("(l.vehicle_id = :id or l.trailer_id = :id)", vehicleId, from, to);
    }

    @Override
    public List<LedgerEntry> driverEntries(UUID driverId, LocalDate from, LocalDate to) {
      return query("l.driver_id = :id", driverId, from, to);
    }

    @Override
    public List<LedgerEntry> driversEntries(
        Collection<UUID> driverIds, LocalDate from, LocalDate to) {
      return driverIds.isEmpty() ? List.of() : query("l.driver_id in (:id)", driverIds, from, to);
    }

    private List<LedgerEntry> query(String condition, Object id, LocalDate from, LocalDate to) {
      return rows(SQL.formatted(condition), Map.of("id", id, "from", lower(from), "to", upper(to)))
          .stream()
          .map(
              r ->
                  new LedgerEntry(
                      dateOfInstant(r[1]),
                      LedgerEntryType.TRIP,
                      uuid(r[0]),
                      text(r[11]),
                      text(r[12]) + " → " + text(r[13]),
                      uuid(r[10]),
                      uuid(r[2]),
                      text(r[3]),
                      uuid(r[4]),
                      text(r[5]),
                      decimal(r[6]),
                      null,
                      null,
                      text(r[9])))
          .toList();
    }
  }

  /**
   * Araç masrafları (yakıt, bakım, onarım, lastik, geçiş, ceza, ...); sürücünün ceplerinden ödediği
   * de.
   */
  @Component
  static class VehicleExpenseSource extends NativeLedgerSource {

    private static final String SQL =
        """
        select e.id, e.expense_date, e.vehicle_id, v.plate, e.driver_id, d.full_name,
               e.odometer_km, e.liters,
               case when e.net_amount is null or e.amount = 0 then e.tl_amount
                    else round(e.tl_amount * e.net_amount / e.amount, 2) end,
               null, e.kind, e.description, e.receipt_no
        from vehicle_expense e
          left join vehicle v on v.id = e.vehicle_id
          left join driver d on d.id = e.driver_id
        where e.deleted = false and %s and e.expense_date between :from and :to
          and not exists (select 1 from fleet_incident i
                          where i.vehicle_expense_id = e.id and i.deleted = false)
        order by e.expense_date, e.odometer_km
        """;

    VehicleExpenseSource(TenantClock clock) {
      super(clock);
    }

    @Override
    public Set<LedgerEntryType> types() {
      return Set.of(
          LedgerEntryType.FUEL,
          LedgerEntryType.MAINTENANCE,
          LedgerEntryType.REPAIR,
          LedgerEntryType.SPARE_PART,
          LedgerEntryType.TIRE,
          LedgerEntryType.TOLL,
          LedgerEntryType.FINE,
          LedgerEntryType.WASH,
          LedgerEntryType.PARKING,
          LedgerEntryType.INSPECTION,
          LedgerEntryType.CONSUMABLE,
          LedgerEntryType.ADBLUE,
          LedgerEntryType.EQUIPMENT,
          LedgerEntryType.OTHER);
    }

    @Override
    public List<LedgerEntry> vehicleEntries(UUID vehicleId, LocalDate from, LocalDate to) {
      return query("e.vehicle_id = :id", vehicleId, from, to);
    }

    @Override
    public List<LedgerEntry> driverEntries(UUID driverId, LocalDate from, LocalDate to) {
      return query("e.driver_id = :id", driverId, from, to);
    }

    @Override
    public List<LedgerEntry> driversEntries(
        Collection<UUID> driverIds, LocalDate from, LocalDate to) {
      return driverIds.isEmpty() ? List.of() : query("e.driver_id in (:id)", driverIds, from, to);
    }

    private List<LedgerEntry> query(String condition, Object id, LocalDate from, LocalDate to) {
      return rows(SQL.formatted(condition), Map.of("id", id, "from", from, "to", to)).stream()
          .map(
              r -> {
                String reference = text(r[12]);
                return new LedgerEntry(
                    date(r[1]),
                    LedgerEntryType.valueOf(text(r[10])),
                    uuid(r[0]),
                    reference,
                    text(r[11]),
                    null,
                    uuid(r[2]),
                    text(r[3]),
                    uuid(r[4]),
                    text(r[5]),
                    decimal(r[6]),
                    decimal(r[7]),
                    decimal(r[8]),
                    null);
              })
          .toList();
    }
  }

  /**
   * Etap aracına yazılmış sefer giderleri (araç masrafına ve sürücü masrafına bağlı olmayan).
   * Etapsız gider seferin ilk araçlı etabının aracına yazılır (Paket 16b, HATA 3). Onaylı harcırahı
   * (V78) olan seferde aynı cariye girilmiş PER_DIEM gideri sayılmaz (kârlılık tabanıyla aynı
   * kural).
   */
  @Component
  static class TripCostSource extends NativeLedgerSource {

    private static final String SQL =
        """
        select tc.id, coalesce(tc.cost_date, cast(tc.created_at as date)),
               coalesce(l.vehicle_id, fl.vehicle_id) as vehicle_id, v.plate,
               tc.tl_amount, tc.kind, tc.description, s.id, s.number, tc.status
        from trip_cost tc
          join shipment s on s.id = tc.shipment_id
          left join shipment_leg l on l.id = tc.leg_id
          left join lateral (
            select x.vehicle_id from shipment_leg x
            where tc.leg_id is null and x.shipment_id = tc.shipment_id
              and x.deleted = false and x.vehicle_id is not null
            order by x.sequence_no limit 1) fl on true
          left join vehicle v on v.id = coalesce(l.vehicle_id, fl.vehicle_id)
        where tc.deleted = false and tc.status <> 'REVERSED' and tc.kind <> 'SUBCONTRACTOR'
          and tc.vehicle_expense_id is null and coalesce(l.vehicle_id, fl.vehicle_id) = :id
          and not exists (select 1 from driver_expense x where x.trip_cost_id = tc.id)
          and not (tc.kind = 'PER_DIEM' and exists (
                select 1 from per_diem p
                where p.shipment_id = tc.shipment_id and p.status <> 'REVERSED'
                  and p.deleted = false
                  and (tc.account_id is null or p.account_id = tc.account_id)))
          and coalesce(tc.cost_date, cast(tc.created_at as date)) between :from and :to
        order by 2
        """;

    TripCostSource(TenantClock clock) {
      super(clock);
    }

    @Override
    public Set<LedgerEntryType> types() {
      return Set.of(LedgerEntryType.TRIP_COST);
    }

    @Override
    public List<LedgerEntry> vehicleEntries(UUID vehicleId, LocalDate from, LocalDate to) {
      return rows(SQL, Map.of("id", vehicleId, "from", from, "to", to)).stream()
          .map(
              r ->
                  new LedgerEntry(
                      date(r[1]),
                      LedgerEntryType.TRIP_COST,
                      uuid(r[0]),
                      text(r[8]),
                      text(r[6]) == null ? text(r[5]) : text(r[5]) + " · " + text(r[6]),
                      uuid(r[7]),
                      uuid(r[2]),
                      text(r[3]),
                      null,
                      null,
                      null,
                      null,
                      decimal(r[4]),
                      text(r[9])))
          .toList();
    }
  }

  /**
   * Onaylı sürücü masrafları; araç, masrafın, bağlı giderin ya da sürücünün etabının aracıdır. TL
   * tutarı: bağlı sefer giderinin TL'si, TL masrafta tutarın kendisi, sefersiz döviz masrafta
   * onayda sürücü carisine yazılan hareketin TL'si; o da yoksa masraf tarihinin kuru (toplu, Paket
   * 16b HATA 4). Kur bulunamazsa boş.
   */
  @Component
  static class DriverExpenseSource extends NativeLedgerSource {

    private static final String SQL =
        """
        select y.id, y.expense_date, y.vehicle_id, v.plate, y.driver_id, d.full_name,
               y.tl, y.kind, y.description, y.shipment_id, y.number, y.currency, y.amount
        from (
          select de.id, de.expense_date, coalesce(de.vehicle_id, dl.vehicle_id, sl.vehicle_id)
                   as vehicle_id, de.driver_id, de.kind, de.description, de.shipment_id,
                 s.number, de.currency, de.amount,
                 coalesce(dtc.tl_amount, case when de.currency = 'TRY' then de.amount end,
                          dat.tl_amount) as tl
          from driver_expense de
            left join trip_cost dtc on dtc.id = de.trip_cost_id
                 and dtc.deleted = false and dtc.status <> 'REVERSED'
            left join shipment_leg dl on dl.id = dtc.leg_id
            left join shipment s on s.id = de.shipment_id
            left join account_transaction dat on de.trip_cost_id is null
                 and dat.source_type = 'DRIVER_EXPENSE' and dat.source_id = de.id
                 and dat.deleted = false
            left join lateral (
              select x.vehicle_id from shipment_leg x
              where x.shipment_id = de.shipment_id and x.driver_id = de.driver_id
                and x.deleted = false and x.vehicle_id is not null
              order by x.sequence_no limit 1) sl on true
          where de.deleted = false and de.status = 'APPROVED'
            and (de.trip_cost_id is null or dtc.id is not null)
            and de.expense_date between :from and :to
        ) y
          left join vehicle v on v.id = y.vehicle_id
          left join driver d on d.id = y.driver_id
        where %s
        order by y.expense_date
        """;

    private final ExchangeRateService rates;

    DriverExpenseSource(TenantClock clock, ExchangeRateService rates) {
      super(clock);
      this.rates = rates;
    }

    @Override
    public Set<LedgerEntryType> types() {
      return Set.of(LedgerEntryType.DRIVER_EXPENSE);
    }

    @Override
    public List<LedgerEntry> vehicleEntries(UUID vehicleId, LocalDate from, LocalDate to) {
      return query("y.vehicle_id = :id", vehicleId, from, to);
    }

    @Override
    public List<LedgerEntry> driverEntries(UUID driverId, LocalDate from, LocalDate to) {
      return query("y.driver_id = :id", driverId, from, to);
    }

    @Override
    public List<LedgerEntry> driversEntries(
        Collection<UUID> driverIds, LocalDate from, LocalDate to) {
      return driverIds.isEmpty() ? List.of() : query("y.driver_id in (:id)", driverIds, from, to);
    }

    private List<LedgerEntry> query(String condition, Object id, LocalDate from, LocalDate to) {
      List<Object[]> rows =
          rows(SQL.formatted(condition), Map.of("id", id, "from", from, "to", to));
      Map<String, Map<LocalDate, Optional<BigDecimal>>> fx = missingRates(rows);
      return rows.stream()
          .map(
              r ->
                  new LedgerEntry(
                      date(r[1]),
                      LedgerEntryType.DRIVER_EXPENSE,
                      uuid(r[0]),
                      text(r[10]),
                      text(r[8]) == null ? text(r[7]) : text(r[7]) + " · " + text(r[8]),
                      uuid(r[9]),
                      uuid(r[2]),
                      text(r[3]),
                      uuid(r[4]),
                      text(r[5]),
                      null,
                      null,
                      tl(r, fx),
                      "APPROVED"))
          .toList();
    }

    /** TL'si boş döviz satırlarının kurları: para birimi başına tek toplu çağrı (N+1 yok). */
    private Map<String, Map<LocalDate, Optional<BigDecimal>>> missingRates(List<Object[]> rows) {
      Map<String, Set<LocalDate>> days = new HashMap<>();
      for (Object[] r : rows) {
        if (r[6] == null && r[11] != null && r[12] != null) {
          days.computeIfAbsent(text(r[11]).trim(), c -> new HashSet<>()).add(date(r[1]));
        }
      }
      Map<String, Map<LocalDate, Optional<BigDecimal>>> result = new HashMap<>();
      days.forEach((currency, set) -> result.put(currency, rates.findRates(currency, set)));
      return result;
    }

    private static BigDecimal tl(Object[] r, Map<String, Map<LocalDate, Optional<BigDecimal>>> fx) {
      BigDecimal stored = decimal(r[6]);
      if (stored != null || r[11] == null || r[12] == null) {
        return stored;
      }
      Optional<BigDecimal> rate =
          fx.getOrDefault(text(r[11]).trim(), Map.of()).getOrDefault(date(r[1]), Optional.empty());
      return rate.map(value -> decimal(r[12]).multiply(value).setScale(2, RoundingMode.HALF_UP))
          .orElse(null);
    }
  }

  /**
   * Masraf payları (müşteri/taşeron/sürücü geri kazanımı; "bize ait" pay hariç). Gider değil, bilgi
   * satırıdır; araç masrafın, bağlı etabın, sürücü masrafının ya da masraf kaydının aracıdır. Tutar
   * KDV hariç TL'dir (Paket 16b: KDV'si ayrıştırılmış araç masrafı ve kayıtlı masrafta pay net
   * oranında; böylece gider satırıyla aynı tabandadır). Sürücü ve taşeron payı R.24'te gideri
   * azaltan "geri kazanım"dır ({@link #recovers}).
   */
  @Component
  static class CostShareSource extends NativeLedgerSource {

    static final String PREFIX = "Pay: ";

    private static final String SQL =
        """
        select z.id, z.d, z.vehicle_id, v.plate, z.party, z.pct, z.tl_amount, z.status
        from (
          select cs.id, coalesce(tc.cost_date, ve.expense_date, de.expense_date, e.invoice_date,
                                 cs.share_date) as d,
                 coalesce(ve.vehicle_id, l.vehicle_id, de.vehicle_id, e.vehicle_id, tl.vehicle_id)
                   as vehicle_id,
                 cs.party, cs.percent as pct,
                 case
                   when ve.id is not null and ve.net_amount is not null and ve.amount <> 0
                     then round(cs.tl_amount * ve.net_amount / ve.amount, 2)
                   when e.id is not null and e.total_amount <> 0
                     then round(cs.tl_amount * e.net_amount / e.total_amount, 2)
                   else cs.tl_amount end as tl_amount,
                 cs.status
          from cost_share cs
            left join trip_cost tc on cs.source_type = 'TRIP_COST' and tc.id = cs.source_id
            left join shipment_leg l on l.id = tc.leg_id
            left join driver_expense tde on tde.trip_cost_id = tc.id
            left join lateral (
              select x.vehicle_id from shipment_leg x
              where tc.leg_id is null and x.shipment_id = tc.shipment_id
                and (tde.driver_id is null or x.driver_id = tde.driver_id)
                and x.deleted = false and x.vehicle_id is not null
              order by x.sequence_no limit 1) tl on true
            left join vehicle_expense ve on cs.source_type = 'VEHICLE_EXPENSE'
                 and ve.id = cs.source_id
            left join driver_expense de on cs.source_type = 'DRIVER_EXPENSE'
                 and de.id = cs.source_id
            left join expense e on cs.source_type = 'EXPENSE' and e.id = cs.source_id
          where cs.deleted = false and cs.status <> 'REVERSED' and cs.party <> 'OURS'
        ) z
          left join vehicle v on v.id = z.vehicle_id
        where z.vehicle_id = :id and z.d between :from and :to
        order by z.d
        """;

    CostShareSource(TenantClock clock) {
      super(clock);
    }

    /** Sürücü ya da taşeron payı: şirket tutarı geri alır, gider azalır (Paket 16b, HATA 2). */
    static boolean recovers(LedgerEntry entry) {
      return entry.type() == LedgerEntryType.COST_SHARE
          && entry.description() != null
          && (entry.description().startsWith(PREFIX + "DRIVER")
              || entry.description().startsWith(PREFIX + "SUBCONTRACTOR"));
    }

    @Override
    public Set<LedgerEntryType> types() {
      return Set.of(LedgerEntryType.COST_SHARE);
    }

    @Override
    public List<LedgerEntry> vehicleEntries(UUID vehicleId, LocalDate from, LocalDate to) {
      return rows(SQL, Map.of("id", vehicleId, "from", from, "to", to)).stream()
          .map(
              r ->
                  new LedgerEntry(
                      date(r[1]),
                      LedgerEntryType.COST_SHARE,
                      uuid(r[0]),
                      null,
                      PREFIX
                          + text(r[4])
                          + (r[5] == null
                              ? ""
                              : " %" + decimal(r[5]).stripTrailingZeros().toPlainString()),
                      null,
                      uuid(r[2]),
                      text(r[3]),
                      null,
                      null,
                      null,
                      null,
                      decimal(r[6]),
                      text(r[7])))
          .toList();
    }
  }

  /**
   * Onaylı sefer harcırahı (V78, Paket 16b): araç, seferde sürücünün ilk araçlı etabının aracıdır;
   * sürücünün etabı yoksa seferin ilk araçlı etabı. Tutar onayda sürücü carisine yazılan hareketin
   * TL'sidir (kârlılık tabanıyla aynı); tarih onay tarihi. Yalnız araç dökümü ve R.24.
   */
  @Component
  static class PerDiemSource extends NativeLedgerSource {

    private static final String SQL =
        """
        select z.id, z.approval_date, z.vehicle_id, v.plate, z.driver_id, d.full_name, z.tl,
               z.shipment_id, z.number, z.status, z.days
        from (
          select p.id, p.approval_date, p.driver_id, p.shipment_id, s.number, p.status, p.days,
                 coalesce(dl.vehicle_id, fl.vehicle_id) as vehicle_id,
                 (select sum(t.tl_amount) from account_transaction t
                  where t.source_type = 'PER_DIEM' and t.source_id = p.id
                    and t.deleted = false) as tl
          from per_diem p
            join shipment s on s.id = p.shipment_id
            left join lateral (
              select x.vehicle_id from shipment_leg x
              where x.shipment_id = p.shipment_id and x.driver_id = p.driver_id
                and x.deleted = false and x.vehicle_id is not null
              order by x.sequence_no limit 1) dl on true
            left join lateral (
              select x.vehicle_id from shipment_leg x
              where x.shipment_id = p.shipment_id and x.deleted = false
                and x.vehicle_id is not null
              order by x.sequence_no limit 1) fl on true
          where p.deleted = false and p.status <> 'REVERSED'
            and p.approval_date between :from and :to
        ) z
          left join vehicle v on v.id = z.vehicle_id
          left join driver d on d.id = z.driver_id
        where z.vehicle_id = :id
        order by z.approval_date
        """;

    PerDiemSource(TenantClock clock) {
      super(clock);
    }

    @Override
    public Set<LedgerEntryType> types() {
      return Set.of(LedgerEntryType.PER_DIEM);
    }

    @Override
    public List<LedgerEntry> vehicleEntries(UUID vehicleId, LocalDate from, LocalDate to) {
      return rows(SQL, Map.of("id", vehicleId, "from", from, "to", to)).stream()
          .map(
              r ->
                  new LedgerEntry(
                      date(r[1]),
                      LedgerEntryType.PER_DIEM,
                      uuid(r[0]),
                      text(r[8]),
                      "Harcırah · " + text(r[10]) + " gün",
                      uuid(r[7]),
                      uuid(r[2]),
                      text(r[3]),
                      uuid(r[4]),
                      text(r[5]),
                      null,
                      null,
                      decimal(r[6]),
                      text(r[9])))
          .toList();
    }
  }

  /** Ödenmiş sürücü avansları; yalnız TL avans tutarlı (yabancı parada null). */
  @Component
  static class DriverAdvanceSource extends NativeLedgerSource {

    private static final String SQL =
        """
        select a.id, st.settlement_date, a.paid_at, a.driver_id, d.full_name, a.kind, a.reason, a.request_no,
               a.shipment_id, a.currency, a.amount
        from driver_advance_request a join driver d on d.id = a.driver_id
          left join settlement st on st.id = a.settlement_id and st.deleted = false
        where a.deleted = false and a.status = 'PAID' and %s
          and ((st.settlement_date is not null and st.settlement_date between :fromDate and :toDate)
               or (st.settlement_date is null and a.paid_at >= :from and a.paid_at < :to))
        order by coalesce(st.settlement_date, cast(a.paid_at as date)), a.paid_at
        """;

    DriverAdvanceSource(TenantClock clock) {
      super(clock);
    }

    @Override
    public Set<LedgerEntryType> types() {
      return Set.of(LedgerEntryType.DRIVER_ADVANCE);
    }

    @Override
    public List<LedgerEntry> driverEntries(UUID driverId, LocalDate from, LocalDate to) {
      return query("a.driver_id = :id", driverId, from, to);
    }

    @Override
    public List<LedgerEntry> driversEntries(
        Collection<UUID> driverIds, LocalDate from, LocalDate to) {
      return driverIds.isEmpty() ? List.of() : query("a.driver_id in (:id)", driverIds, from, to);
    }

    private List<LedgerEntry> query(String condition, Object id, LocalDate from, LocalDate to) {
      return rows(
              SQL.formatted(condition),
              Map.of(
                  "id", id, "from", lower(from), "to", upper(to), "fromDate", from, "toDate", to))
          .stream()
          .map(
              r ->
                  new LedgerEntry(
                      r[1] != null ? date(r[1]) : dateOfInstant(r[2]),
                      LedgerEntryType.DRIVER_ADVANCE,
                      uuid(r[0]),
                      text(r[7]),
                      "Avans (" + text(r[5]) + ")" + (r[6] == null ? "" : " · " + text(r[6])),
                      uuid(r[8]),
                      null,
                      null,
                      uuid(r[3]),
                      text(r[4]),
                      null,
                      null,
                      "TRY".equals(text(r[9])) ? decimal(r[10]) : null,
                      "PAID"))
          .toList();
    }
  }

  /** Sürücüye yapılan harcırah ve prim ödemeleri (maaş türleri dahil değildir). */
  @Component
  static class DriverPaymentSource extends NativeLedgerSource {

    private static final String SQL =
        """
        select p.id, p.payment_date, p.driver_id, d.full_name, p.kind, p.note, p.currency,
               p.amount
        from driver_payment p join driver d on d.id = p.driver_id
        where p.deleted = false and p.status = 'POSTED' and %s
          and p.kind in ('PER_DIEM', 'BONUS') and p.payment_date between :from and :to
        order by p.payment_date
        """;

    DriverPaymentSource(TenantClock clock) {
      super(clock);
    }

    @Override
    public Set<LedgerEntryType> types() {
      return Set.of(LedgerEntryType.PER_DIEM, LedgerEntryType.BONUS);
    }

    @Override
    public List<LedgerEntry> driverEntries(UUID driverId, LocalDate from, LocalDate to) {
      return query("p.driver_id = :id", driverId, from, to);
    }

    @Override
    public List<LedgerEntry> driversEntries(
        Collection<UUID> driverIds, LocalDate from, LocalDate to) {
      return driverIds.isEmpty() ? List.of() : query("p.driver_id in (:id)", driverIds, from, to);
    }

    private List<LedgerEntry> query(String condition, Object id, LocalDate from, LocalDate to) {
      return rows(SQL.formatted(condition), Map.of("id", id, "from", from, "to", to)).stream()
          .map(
              r ->
                  new LedgerEntry(
                      date(r[1]),
                      LedgerEntryType.valueOf(text(r[4])),
                      uuid(r[0]),
                      null,
                      text(r[5]),
                      null,
                      null,
                      null,
                      uuid(r[2]),
                      text(r[3]),
                      null,
                      null,
                      "TRY".equals(text(r[6])) ? decimal(r[7]) : null,
                      "POSTED"))
          .toList();
    }
  }

  /** Şoförün alıcıdan elden aldığı nakit tahsilatlar (sürücü carisine BORÇ / avans gibi). */
  @Component
  static class DriverCashCollectionSource extends NativeLedgerSource {

    private static final String SQL =
        """
        select c.id, c.collection_date, c.driver_id, d.full_name, a.name, c.note, c.shipment_id,
               s.number, c.currency, c.amount, c.tl_amount, c.status
        from driver_cash_collection c
          join driver d on d.id = c.driver_id
          join account a on a.id = c.customer_id
          left join shipment s on s.id = c.shipment_id
        where c.deleted = false and c.status = 'POSTED' and %s
          and c.collection_date between :from and :to
        order by c.collection_date, c.created_at
        """;

    DriverCashCollectionSource(TenantClock clock) {
      super(clock);
    }

    @Override
    public Set<LedgerEntryType> types() {
      return Set.of(LedgerEntryType.DRIVER_ADVANCE);
    }

    @Override
    public List<LedgerEntry> driverEntries(UUID driverId, LocalDate from, LocalDate to) {
      return query("c.driver_id = :id", driverId, from, to);
    }

    @Override
    public List<LedgerEntry> driversEntries(
        Collection<UUID> driverIds, LocalDate from, LocalDate to) {
      return driverIds.isEmpty() ? List.of() : query("c.driver_id in (:id)", driverIds, from, to);
    }

    private List<LedgerEntry> query(String condition, Object id, LocalDate from, LocalDate to) {
      return rows(SQL.formatted(condition), Map.of("id", id, "from", from, "to", to)).stream()
          .map(
              r ->
                  new LedgerEntry(
                      date(r[1]),
                      LedgerEntryType.DRIVER_ADVANCE,
                      uuid(r[0]),
                      text(r[7]),
                      "Alıcıdan elden tahsilat · "
                          + text(r[4])
                          + (r[5] == null ? "" : " · " + text(r[5])),
                      uuid(r[6]),
                      null,
                      null,
                      uuid(r[2]),
                      text(r[3]),
                      null,
                      null,
                      decimal(r[10]),
                      text(r[11])))
          .toList();
    }
  }
}
