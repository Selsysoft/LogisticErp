package org.ece.blackrose.reporting.service;

import static org.ece.blackrose.reporting.service.ManagementReportSupport.date;
import static org.ece.blackrose.reporting.service.ManagementReportSupport.dec;
import static org.ece.blackrose.reporting.service.ManagementReportSupport.instant;
import static org.ece.blackrose.reporting.service.ManagementReportSupport.iso;
import static org.ece.blackrose.reporting.service.ManagementReportSupport.lng;
import static org.ece.blackrose.reporting.service.ManagementReportSupport.money;
import static org.ece.blackrose.reporting.service.ManagementReportSupport.nz;
import static org.ece.blackrose.reporting.service.ManagementReportSupport.ratio;
import static org.ece.blackrose.reporting.service.ManagementReportSupport.text;
import static org.ece.blackrose.reporting.service.ManagementReportSupport.uuid;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.ece.blackrose.fleet.service.DriverLedgerService;
import org.ece.blackrose.fleet.web.LedgerDtos.DriverLedgerSummaryResponse;
import org.ece.blackrose.reporting.service.ManagementReportSupport.ManagementFilter;
import org.ece.blackrose.reporting.web.ManagementReportDtos.ManagementReportKind;
import org.ece.blackrose.reporting.web.ManagementReportDtos.ReportGrid;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * P2 araç, yakıt ve sürücü yönetim raporları (P11-B56): R.28 araç TCO, R.29 arıza ve duruş, R.34
 * akaryakıt cari mutabakatı, R.74 anlaşma fiyatı uyumu, R.39 şoför dökümü, R.42 harcırah ve avans
 * mahsup, R.44 kaza/hasar/ceza. Yalnız okur; defter yazmaz. Mali sütunlar {@code FINANCIAL_VIEW}
 * yoksa üretilmez; kapsam sunucuda uygulanır.
 */
@Service
@Transactional(readOnly = true)
public class FleetManagementReports {

  private static final int DRIVER_LIMIT = 500;
  private static final BigDecimal LITER_TOLERANCE = new BigDecimal("0.01");
  private static final BigDecimal DISCOUNT_TOLERANCE = BigDecimal.ONE;
  private static final String NET =
      "case when e.net_amount is null or e.amount = 0 then e.tl_amount"
          + " else round(e.tl_amount * e.net_amount / e.amount, 2) end";

  private final ManagementReportSupport support;
  private final DriverLedgerService driverLedger;

  public FleetManagementReports(ManagementReportSupport support, DriverLedgerService driverLedger) {
    this.support = support;
    this.driverLedger = driverLedger;
  }

  // ---------------------------------------------------------------------------- R.28 araç TCO

  public ReportGrid vehicleTco(ManagementFilter f) {
    ManagementReportSupport.ensurePeriod(f.from(), f.to());
    LocalDate since = f.to().minusMonths(12);
    Map<String, Object> p = support.params();
    p.put("to", f.to());
    p.put("since", since);
    StringBuilder sql =
        new StringBuilder(
            "select v.id, v.plate, v.model_year, v.odometer_km,"
                + " coalesce(sum("
                + NET
                + ") filter (where e.kind in ('MAINTENANCE', 'REPAIR')), 0),"
                + " coalesce(sum("
                + NET
                + ") filter (where e.kind = 'TIRE'), 0),"
                + " coalesce(sum("
                + NET
                + ") filter (where e.kind in ('MAINTENANCE', 'REPAIR', 'TIRE')"
                + "   and e.expense_date > :since), 0),"
                + " coalesce(sum("
                + NET
                + "), 0)"
                + " from vehicle v left join branch b on b.id = v.branch_id"
                + " left join vehicle_expense e on e.vehicle_id = v.id and e.deleted = false"
                + "   and e.expense_date <= :to"
                + " where v.deleted = false");
    sql.append(support.scopeClause(f, "v.branch_id", "b.company_id", p, true));
    if (f.vehicleId() != null) {
      sql.append(" and v.id = :vehicle");
      p.put("vehicle", f.vehicleId());
    }
    sql.append(" group by v.id, v.plate, v.model_year, v.odometer_km order by v.plate");
    List<Object[]> rows = support.query(sql.toString(), p);
    Map<UUID, BigDecimal> km12 = new HashMap<>();
    if (!rows.isEmpty()) {
      Map<String, Object> kp = support.params();
      kp.put("ids", rows.stream().map(r -> uuid(r[0])).toList());
      kp.put("start", support.startOf(since.plusDays(1)));
      kp.put("end", support.startOf(f.to().plusDays(1)));
      for (Object[] r :
          support.query(
              "select l.vehicle_id, sum(l.actual_km) from shipment_leg l"
                  + " join shipment s on s.id = l.shipment_id"
                  + " where l.deleted = false and s.deleted = false"
                  + " and s.status not in ('QUOTED', 'CANCELLED') and l.vehicle_id in (:ids)"
                  + " and s.planned_pickup >= :start and s.planned_pickup < :end"
                  + " group by l.vehicle_id",
              kp)) {
        km12.put(uuid(r[0]), nz(dec(r[1])));
      }
    }
    GridBuilder g =
        new GridBuilder()
            .text("plate", "Araç")
            .number("age", "Yaş")
            .number("km", "Km")
            .text("purchase", "Alış bedeli")
            .text("depreciation", "Amortisman / faiz")
            .money("maintenance", "Kümülatif bakım-onarım (TL)")
            .money("tyre", "Kümülatif lastik (TL)")
            .money("last12", "Son 12 ay bakım+lastik (TL)")
            .number("km12", "Son 12 ay km")
            .money("last12PerKm", "Son 12 ay bakım / km (TL)")
            .money("total", "Toplam gider (TL)")
            .money("perKm", "Km başı maliyet (TL)");
    BigDecimal sumMaintenance = BigDecimal.ZERO;
    BigDecimal sumTyre = BigDecimal.ZERO;
    BigDecimal sumLast = BigDecimal.ZERO;
    BigDecimal sumTotal = BigDecimal.ZERO;
    for (Object[] r : rows) {
      Integer year = r[2] == null ? null : ((Number) r[2]).intValue();
      BigDecimal odometer = dec(r[3]);
      BigDecimal maintenance = nz(dec(r[4]));
      BigDecimal tyre = nz(dec(r[5]));
      BigDecimal last12 = nz(dec(r[6]));
      BigDecimal total = nz(dec(r[7]));
      BigDecimal km12v = km12.get(uuid(r[0]));
      g.row(
          text(r[1]),
          year == null ? null : (long) (f.to().getYear() - year),
          odometer,
          "Veri yok",
          "Veri yok",
          money(maintenance),
          money(tyre),
          money(last12),
          km12v,
          money(ratio(last12, km12v, 4)),
          money(total),
          money(ratio(total, odometer, 4)));
      sumMaintenance = sumMaintenance.add(maintenance);
      sumTyre = sumTyre.add(tyre);
      sumLast = sumLast.add(last12);
      sumTotal = sumTotal.add(total);
    }
    g.totals(
        "Toplam",
        null,
        null,
        null,
        null,
        money(sumMaintenance),
        money(sumTyre),
        money(sumLast),
        null,
        null,
        money(sumTotal),
        null);
    g.note("Alış bedeli ve amortisman/faiz araç kartında tutulmuyor; 'Veri yok' yazılır.");
    g.note(
        "Kümülatif tutarlar bitiş tarihine kadarki KDV hariç araç giderleridir (yakıt, ceza, poliçe dâhil toplamda).");
    g.note(
        "Son 12 ay km: seferlerin etap kilometresi; km başı maliyet toplam gider / araç sayacı.");
    return g.build(
        ManagementReportKind.VEHICLE_TCO, "Araç toplam sahip olma maliyeti", "Bitiş: " + f.to());
  }

  // ------------------------------------------------------------------------ R.29 arıza ve duruş

  public ReportGrid breakdowns(ManagementFilter f) {
    ManagementReportSupport.ensurePeriod(f.from(), f.to());
    Map<String, Object> p = support.params();
    p.put("start", support.startOf(f.from()));
    p.put("end", support.startOf(f.to().plusDays(1)));
    StringBuilder sql =
        new StringBuilder(
            """
            select v.id, v.plate, br.breakdown_type, br.occurred_at, br.service_in_at,
              br.service_out_at
            from vehicle_breakdown br join vehicle v on v.id = br.vehicle_id
              left join branch b on b.id = br.branch_id
            where br.deleted = false and br.occurred_at >= :start and br.occurred_at < :end
            """);
    sql.append(support.scopeClause(f, "br.branch_id", "b.company_id", p, false));
    if (f.vehicleId() != null) {
      sql.append(" and br.vehicle_id = :vehicle");
      p.put("vehicle", f.vehicleId());
    }
    sql.append(" order by v.plate, br.occurred_at");
    List<Object[]> rows = support.query(sql.toString(), p);
    Instant now = Instant.now();
    Instant periodEnd = support.startOf(f.to().plusDays(1));
    Instant cap = now.isBefore(periodEnd) ? now : periodEnd;
    Map<UUID, List<Object[]>> repairs = repairs(rows, f);
    Map<UUID, String> plates = new HashMap<>();
    Map<UUID, List<Object[]>> byVehicle = new java.util.LinkedHashMap<>();
    for (Object[] r : rows) {
      UUID id = uuid(r[0]);
      plates.put(id, text(r[1]));
      byVehicle.computeIfAbsent(id, k -> new ArrayList<>()).add(r);
    }
    BigDecimal periodHours =
        BigDecimal.valueOf(Duration.between(support.startOf(f.from()), cap).toMinutes())
            .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
    GridBuilder g =
        new GridBuilder()
            .text("plate", "Araç")
            .text("types", "Arıza türleri")
            .number("count", "Arıza")
            .number("open", "Açık")
            .number("downtime", "Toplam duruş (saat)")
            .number("mttr", "MTTR (saat)")
            .number("mtbf", "MTBF (saat)")
            .money("repair", "Onarım bedeli (TL)")
            .date("lastBreakdown", "Son arıza");
    long sumCount = 0;
    BigDecimal sumDown = BigDecimal.ZERO;
    BigDecimal sumRepair = BigDecimal.ZERO;
    for (Map.Entry<UUID, List<Object[]>> e : byVehicle.entrySet()) {
      Set<String> types = new TreeSet<>();
      BigDecimal downtime = BigDecimal.ZERO;
      BigDecimal closedDowntime = BigDecimal.ZERO;
      long closed = 0;
      long open = 0;
      Instant lastAt = null;
      Set<UUID> counted = new HashSet<>();
      BigDecimal repair = BigDecimal.ZERO;
      for (Object[] r : e.getValue()) {
        types.add(text(r[2]));
        Instant occurred = instant(r[3]);
        Instant out = instant(r[5]);
        Instant end = out == null ? cap : out;
        BigDecimal hours =
            end.isAfter(occurred)
                ? BigDecimal.valueOf(Duration.between(occurred, end).toMinutes())
                    .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        downtime = downtime.add(hours);
        if (out == null) {
          open++;
        } else {
          closed++;
          closedDowntime = closedDowntime.add(hours);
        }
        if (lastAt == null || occurred.isAfter(lastAt)) {
          lastAt = occurred;
        }
        LocalDate d0 = support.clock().dateOf(occurred);
        LocalDate d1 = support.clock().dateOf(end);
        for (Object[] s : repairs.getOrDefault(e.getKey(), List.of())) {
          LocalDate day = date(s[1]);
          UUID expenseId = uuid(s[0]);
          if (!day.isBefore(d0) && !day.isAfter(d1) && counted.add(expenseId)) {
            repair = repair.add(nz(dec(s[2])));
          }
        }
      }
      long count = e.getValue().size();
      BigDecimal uptime = periodHours.subtract(downtime).max(BigDecimal.ZERO);
      g.row(
          plates.get(e.getKey()),
          String.join(", ", types),
          count,
          open,
          downtime.setScale(1, RoundingMode.HALF_UP),
          closed == 0
              ? null
              : closedDowntime.divide(BigDecimal.valueOf(closed), 1, RoundingMode.HALF_UP),
          uptime.divide(BigDecimal.valueOf(count), 1, RoundingMode.HALF_UP),
          money(repair),
          iso(support.clock().dateOf(lastAt)));
      sumCount += count;
      sumDown = sumDown.add(downtime);
      sumRepair = sumRepair.add(repair);
    }
    g.totals(
        "Toplam",
        null,
        sumCount,
        null,
        sumDown.setScale(1, RoundingMode.HALF_UP),
        null,
        null,
        money(sumRepair),
        null);
    g.note("Duruş: arıza anından servis çıkışına (çıkış yoksa bugüne ya da dönem sonuna) kadar.");
    g.note("MTTR: kapanmış arızaların ortalama duruşu. MTBF: (dönem saati − duruş) / arıza adedi.");
    g.note("Onarım bedeli: aynı aracın arıza-çıkış aralığında kayıtlı onarım/kaporta servisleri.");
    return g.build(ManagementReportKind.BREAKDOWNS, "Arıza ve duruş", periodText(f));
  }

  private Map<UUID, List<Object[]>> repairs(List<Object[]> breakdowns, ManagementFilter f) {
    Map<UUID, List<Object[]>> result = new HashMap<>();
    if (breakdowns.isEmpty()) {
      return result;
    }
    Map<String, Object> p = support.params();
    p.put("ids", breakdowns.stream().map(r -> uuid(r[0])).distinct().toList());
    p.put("from", f.from().minusDays(1));
    p.put("to", f.to().plusDays(120));
    for (Object[] r :
        support.query(
            "select ms.vehicle_id, ms.service_date, e.tl_amount, e.id"
                + " from maintenance_service ms join vehicle_expense e on e.id = ms.vehicle_expense_id"
                + " where ms.deleted = false and ms.status = 'ACTIVE' and e.deleted = false"
                + " and ms.service_type in ('REPAIR', 'BODYWORK') and ms.vehicle_id in (:ids)"
                + " and ms.service_date between :from and :to",
            p)) {
      result
          .computeIfAbsent(uuid(r[0]), k -> new ArrayList<>())
          .add(new Object[] {r[3], r[1], r[2]});
    }
    return result;
  }

  // ------------------------------------------------------------ R.34 akaryakıt cari mutabakatı

  public ReportGrid fuelReconciliation(ManagementFilter f) {
    ManagementReportSupport.ensurePeriod(f.from(), f.to());
    Map<String, Object> p = support.params();
    p.put("from", f.from());
    p.put("to", f.to());
    StringBuilder sql =
        new StringBuilder(
            """
            select st.id, fs.name, st.period_from, st.period_to, st.total_liters, st.total_amount,
              st.currency, st.line_count,
              (select coalesce(sum(e.liters), 0) from vehicle_expense e
                 where e.fuel_statement_id = st.id and e.deleted = false),
              (select coalesce(sum(e.amount), 0) from vehicle_expense e
                 where e.fuel_statement_id = st.id and e.deleted = false),
              (select count(*) from vehicle_expense e
                 where e.fuel_statement_id = st.id and e.deleted = false)
            from fuel_statement st join fuel_station fs on fs.id = st.station_id
            left join branch b on b.id = st.branch_id
            where st.deleted = false and st.period_to >= :from and st.period_from <= :to
            """);
    sql.append(support.scopeClause(f, "st.branch_id", "st.company_id", p, false));
    if (f.stationId() != null) {
      sql.append(" and st.station_id = :station");
      p.put("station", f.stationId());
    }
    sql.append(" order by st.period_from, fs.name");
    List<Object[]> statements = support.query(sql.toString(), p);

    Map<String, Object> up = support.params();
    up.put("from", f.from());
    up.put("to", f.to());
    StringBuilder unmatchedSql =
        new StringBuilder(
            "select fs.name, e.expense_date, v.plate, e.liters, e.amount, e.currency, e.receipt_no,"
                + " (select v2.plate from vehicle_expense x join vehicle v2 on v2.id = x.vehicle_id"
                + "   where x.deleted = false and x.fuel_statement_id is not null"
                + "   and x.fuel_station_id = e.fuel_station_id and x.expense_date = e.expense_date"
                + "   and x.vehicle_id <> e.vehicle_id and abs(x.liters - e.liters) < :tol limit 1)"
                + " from vehicle_expense e join vehicle v on v.id = e.vehicle_id"
                + " join fuel_station fs on fs.id = e.fuel_station_id"
                + " left join branch b on b.id = e.branch_id"
                + " where e.deleted = false and e.kind = 'FUEL' and e.fuel_statement_id is null"
                + " and e.fuel_station_id is not null and e.expense_date between :from and :to");
    up.put("tol", LITER_TOLERANCE);
    unmatchedSql.append(support.scopeClause(f, "e.branch_id", "e.company_id", up, false));
    if (f.stationId() != null) {
      unmatchedSql.append(" and e.fuel_station_id = :station");
      up.put("station", f.stationId());
    }
    unmatchedSql.append(" order by e.expense_date, v.plate");
    List<Object[]> unmatched = support.query(unmatchedSql.toString(), up);

    GridBuilder g =
        new GridBuilder()
            .text("kind", "Kayıt")
            .text("station", "İstasyon")
            .text("period", "Dönem / tarih")
            .text("plate", "Plaka")
            .number("statementLiters", "Ekstre litre")
            .number("recordedLiters", "Kayıtlı litre")
            .number("literDiff", "Litre farkı")
            .money("statementAmount", "Ekstre tutar")
            .money("recordedAmount", "Kayıtlı tutar")
            .money("amountDiff", "Tutar farkı")
            .text("currency", "Para birimi")
            .text("receipt", "Fiş no")
            .text("note", "Not");
    long mismatches = 0;
    for (Object[] r : statements) {
      BigDecimal sl = nz(dec(r[4]));
      BigDecimal rl = nz(dec(r[8]));
      BigDecimal sa = nz(dec(r[5]));
      BigDecimal ra = nz(dec(r[9]));
      boolean lineMismatch = lng(r[7]) != lng(r[10]);
      boolean diff =
          sl.subtract(rl).abs().compareTo(LITER_TOLERANCE) > 0
              || sa.subtract(ra).abs().compareTo(LITER_TOLERANCE) > 0
              || lineMismatch;
      if (diff) {
        mismatches++;
      }
      g.row(
          "Ekstre",
          text(r[1]),
          r[2] + " - " + r[3],
          null,
          sl,
          rl,
          sl.subtract(rl),
          money(sa),
          money(ra),
          money(sa.subtract(ra)),
          text(r[6]),
          null,
          diff ? "Ekstre ile kayıtlı satırlar uyuşmuyor" : "Uyumlu");
    }
    for (Object[] r : unmatched) {
      mismatches++;
      g.row(
          "Eşleşmeyen fiş",
          text(r[0]),
          iso(date(r[1])),
          text(r[2]),
          null,
          dec(r[3]),
          null,
          null,
          money(dec(r[4])),
          null,
          text(r[5]),
          text(r[6]),
          r[7] == null ? "Ekstrede yok" : "Ekstrede aynı gün/litre farklı plakada: " + text(r[7]));
    }
    g.note(
        "Ekstre satırları kayıtlı yakıt giderleriyle toplam litre, tutar ve satır sayısında karşılaştırılır.");
    g.note(
        "Eşleşmeyen fiş: istasyonlu ama hiçbir ekstreye bağlanmamış yakıt kaydı. Toplam uyuşmazlık: "
            + mismatches);
    return g.build(
        ManagementReportKind.FUEL_RECONCILIATION, "Akaryakıt cari mutabakatı", periodText(f));
  }

  // ----------------------------------------------------------------- R.74 anlaşma fiyatı uyumu

  public ReportGrid fuelDiscount(ManagementFilter f) {
    ManagementReportSupport.ensurePeriod(f.from(), f.to());
    Map<String, Object> p = support.params();
    p.put("from", f.from());
    p.put("to", f.to());
    String scope = support.scopeClause(f, "e.branch_id", "e.company_id", p, false);
    StringBuilder sql =
        new StringBuilder(
            "select fs.id, fs.name, fs.discount_rate, coalesce(sum(e.liters), 0),"
                + " coalesce(sum(e.tl_amount), 0)"
                + " from fuel_station fs left join vehicle_expense e on e.fuel_station_id = fs.id"
                + " and e.deleted = false and e.kind = 'FUEL' and e.fuel_statement_id is not null"
                + " and e.liters > 0 and e.expense_date between :from and :to"
                + scope
                + " where fs.deleted = false");
    if (f.stationId() != null) {
      sql.append(" and fs.id = :station");
      p.put("station", f.stationId());
    }
    sql.append(" group by fs.id, fs.name, fs.discount_rate order by fs.name");
    List<Object[]> stations = support.query(sql.toString(), p);
    Map<String, Object> rp = support.params();
    rp.put("from", f.from());
    rp.put("to", f.to());
    String refScope = support.scopeClause(f, "e.branch_id", "e.company_id", rp, false);
    Object[] ref =
        support
            .query(
                "select coalesce(sum(e.liters), 0), coalesce(sum(e.tl_amount), 0)"
                    + " from vehicle_expense e where e.deleted = false and e.kind = 'FUEL'"
                    + " and e.liters > 0 and e.expense_date between :from and :to"
                    + refScope,
                rp)
            .get(0);
    BigDecimal refAverage = ratio(dec(ref[1]), dec(ref[0]), 4);
    GridBuilder g =
        new GridBuilder()
            .text("station", "İstasyon")
            .percent("agreed", "Anlaşma iskonto %")
            .number("liters", "Ekstre litre")
            .money("amount", "Ekstre tutar (TL)")
            .money("average", "Ort. litre fiyatı (TL)")
            .money("reference", "Dönem ort. litre fiyatı (TL)")
            .percent("applied", "Uygulanan iskonto % (ortalamaya göre)")
            .percent("diff", "Fark (puan)")
            .text("state", "Durum");
    for (Object[] r : stations) {
      BigDecimal agreed = dec(r[2]);
      BigDecimal liters = nz(dec(r[3]));
      BigDecimal amount = nz(dec(r[4]));
      BigDecimal average = ratio(amount, liters, 4);
      BigDecimal applied = null;
      if (average != null && refAverage != null && refAverage.signum() != 0) {
        applied =
            BigDecimal.ONE
                .subtract(average.divide(refAverage, 6, RoundingMode.HALF_UP))
                .multiply(BigDecimal.valueOf(100))
                .setScale(2, RoundingMode.HALF_UP);
      }
      BigDecimal diff = applied == null || agreed == null ? null : applied.subtract(agreed);
      String state =
          liters.signum() == 0
              ? "Dönemde ekstre yok"
              : agreed == null
                  ? "Anlaşma oranı tanımsız"
                  : diff.compareTo(DISCOUNT_TOLERANCE.negate()) < 0 ? "İskonto düşük" : "Uyumlu";
      g.row(
          text(r[1]),
          agreed,
          liters,
          money(amount),
          money(average),
          money(refAverage),
          applied,
          diff,
          state);
    }
    g.note(
        "Ekstrelerde liste fiyatı tutulmadığından uygulanan iskonto, istasyonun ortalama litre fiyatının dönemdeki tüm yakıt alımlarının ortalamasına göre farkıyla tahmin edilir.");
    g.note("Fark −1 puandan küçükse 'İskonto düşük' işaretlenir.");
    return g.build(ManagementReportKind.FUEL_DISCOUNT, "Anlaşma fiyatı uyumu", periodText(f));
  }

  // -------------------------------------------------------------------------- R.39 şoför dökümü

  public ReportGrid driverLedger(ManagementFilter f) {
    ManagementReportSupport.ensurePeriod(f.from(), f.to());
    Map<String, Object> p = support.params();
    StringBuilder sql =
        new StringBuilder(
            "select d.id, d.full_name from driver d left join branch b on b.id = d.branch_id"
                + " where d.deleted = false");
    sql.append(support.scopeClause(f, "d.branch_id", "b.company_id", p, true));
    if (f.driverId() != null) {
      sql.append(" and d.id = :driver");
      p.put("driver", f.driverId());
    }
    sql.append(" order by d.full_name");
    List<Object[]> ids = support.query(sql.toString(), p, DRIVER_LIMIT + 1);
    if (ids.size() > DRIVER_LIMIT) {
      throw new org.ece.blackrose.common.error.BusinessException(
          org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,
          "RESULT_TOO_LARGE",
          "En çok " + DRIVER_LIMIT + " sürücü listelenir; süzgeci daraltın.");
    }
    GridBuilder g =
        new GridBuilder()
            .text("driver", "Sürücü")
            .number("trips", "Sefer")
            .number("km", "Km")
            .number("avgKm", "Sefer başı km")
            .number("litersPer100", "L/100 km")
            .money("expense", "Gider (TL)")
            .money("perTrip", "Sefer başı gider (TL)");
    long sumTrips = 0;
    BigDecimal sumKm = BigDecimal.ZERO;
    BigDecimal sumExpense = BigDecimal.ZERO;
    // Sürücü sayısından bağımsız sabit sorgu: ekstreyle aynı kaynaklardan toplu özet.
    Map<UUID, DriverLedgerSummaryResponse> summaries =
        driverLedger.summaries(ids.stream().map(id -> uuid(id[0])).toList(), f.from(), f.to());
    for (Object[] id : ids) {
      DriverLedgerSummaryResponse s = summaries.get(uuid(id[0]));
      g.row(
          s.driverName(),
          (long) s.tripCount(),
          s.totalKm(),
          s.averageKmPerTrip(),
          s.litersPer100Km(),
          money(s.expenseTl()),
          money(s.expensePerTripTl()));
      sumTrips += s.tripCount();
      sumKm = sumKm.add(nz(s.totalKm()));
      sumExpense = sumExpense.add(nz(s.expenseTl()));
    }
    g.totals("Toplam", sumTrips, sumKm, null, null, money(sumExpense), null);
    g.note("Rakamlar sürücü dökümü özetiyle aynı kaynaktan gelir (DriverLedgerService).");
    return g.build(ManagementReportKind.DRIVER_LEDGER, "Şoför dökümü", periodText(f));
  }

  // ----------------------------------------------------------------- R.42 harcırah ve avans mahsup

  public ReportGrid perDiemAdvance(ManagementFilter f) {
    ManagementReportSupport.ensurePeriod(f.from(), f.to());
    Map<String, Object> p = support.params();
    p.put("from", f.from());
    p.put("to", f.to());
    StringBuilder sql =
        new StringBuilder(
            """
            select d.full_name, s.number, pd.approval_date, pd.days, pd.scope, pd.amount,
              pd.currency, coalesce(pd.offset_amount, 0), pd.status
            from per_diem pd join driver d on d.id = pd.driver_id
              left join shipment s on s.id = pd.shipment_id
            where pd.deleted = false and pd.status <> 'REVERSED'
              and pd.approval_date between :from and :to
            """);
    sql.append(support.scopeClause(f, "pd.branch_id", "pd.company_id", p, false));
    if (f.driverId() != null) {
      sql.append(" and pd.driver_id = :driver");
      p.put("driver", f.driverId());
    }
    sql.append(" order by d.full_name, pd.approval_date");
    List<Object[]> perDiems = support.query(sql.toString(), p);

    Map<String, Object> ap = support.params();
    ap.put("from", f.from());
    ap.put("to", f.to());
    ap.put("start", support.startOf(f.from()));
    ap.put("end", support.startOf(f.to().plusDays(1)));
    StringBuilder advSql =
        new StringBuilder(
            """
            select d.full_name, s.number, st.settlement_date, r.paid_at, r.amount, r.currency, r.kind
            from driver_advance_request r join driver d on d.id = r.driver_id
              left join shipment s on s.id = r.shipment_id
              left join settlement st on st.id = r.settlement_id and st.deleted = false
            where r.deleted = false and r.status = 'PAID'
              and ((st.settlement_date is not null and st.settlement_date between :from and :to)
                   or (st.settlement_date is null and r.paid_at >= :start and r.paid_at < :end))
            """);
    advSql.append(support.scopeClause(f, "r.branch_id", "r.company_id", ap, false));
    if (f.driverId() != null) {
      advSql.append(" and r.driver_id = :driver");
      ap.put("driver", f.driverId());
    }
    advSql.append(
        " order by d.full_name, coalesce(st.settlement_date, cast(r.paid_at as date)), r.paid_at");
    List<Object[]> advances = support.query(advSql.toString(), ap);

    Map<String, Object> dp = support.params();
    dp.put("from", f.from());
    dp.put("to", f.to());
    StringBuilder dpSql =
        new StringBuilder(
            """
            select d.full_name, dp.payment_date, dp.amount, dp.currency
            from driver_payment dp join driver d on d.id = dp.driver_id
            where dp.deleted = false and dp.status = 'POSTED' and dp.kind = 'PER_DIEM'
              and dp.payment_date between :from and :to
            """);
    dpSql.append(support.scopeClause(f, "dp.branch_id", "dp.company_id", dp, false));
    if (f.driverId() != null) {
      dpSql.append(" and dp.driver_id = :driver");
      dp.put("driver", f.driverId());
    }
    dpSql.append(" order by d.full_name, dp.payment_date");
    List<Object[]> driverPayments = support.query(dpSql.toString(), dp);

    GridBuilder g =
        new GridBuilder()
            .text("kind", "Kayıt")
            .text("driver", "Sürücü")
            .text("shipment", "Sefer")
            .date("date", "Tarih")
            .number("days", "Gün")
            .text("scope", "Kapsam")
            .money("amount", "Tutar")
            .text("currency", "Para birimi")
            .money("offset", "Avans mahsubu")
            .money("net", "Net ödenecek")
            .text("status", "Durum");
    Map<String, BigDecimal> totals = new HashMap<>();
    java.util.Set<String> currencies = new java.util.TreeSet<>();
    for (Object[] r : perDiems) {
      BigDecimal amount = nz(dec(r[5]));
      BigDecimal offset = nz(dec(r[7]));
      currencies.add(text(r[6]));
      totals.merge("amount", amount, BigDecimal::add);
      totals.merge("offset", offset, BigDecimal::add);
      g.row(
          "Harcırah",
          text(r[0]),
          text(r[1]),
          iso(date(r[2])),
          r[3] == null ? null : lng(r[3]),
          "ABROAD".equals(text(r[4])) ? "Yurt dışı" : "Yurt içi",
          money(amount),
          text(r[6]),
          money(offset),
          money(amount.subtract(offset)),
          "PAID".equals(text(r[8])) ? "Ödendi" : "Onaylı");
    }
    for (Object[] r : driverPayments) {
      BigDecimal amount = nz(dec(r[2]));
      currencies.add(text(r[3]));
      totals.merge("amount", amount, BigDecimal::add);
      g.row(
          "Harcırah ödemesi",
          text(r[0]),
          null,
          iso(date(r[1])),
          null,
          null,
          money(amount),
          text(r[3]),
          money(BigDecimal.ZERO),
          money(amount),
          "Ödendi");
    }
    for (Object[] r : advances) {
      BigDecimal amount = nz(dec(r[4]));
      totals.merge("advance", amount, BigDecimal::add);
      g.row(
          "Avans (ödenmiş)",
          text(r[0]),
          text(r[1]),
          iso(r[2] != null ? date(r[2]) : support.clock().dateOf(instant(r[3]))),
          null,
          null,
          money(amount),
          text(r[5]),
          null,
          null,
          "Ödendi");
    }
    // Toplam yalnız tek para biriminde anlamlıdır; EUR ile TRY aynı hücrede toplanmaz.
    boolean single = currencies.size() <= 1;
    g.totals(
        "Harcırah toplamı",
        null,
        null,
        null,
        null,
        null,
        single ? money(nz(totals.get("amount"))) : null,
        single && !currencies.isEmpty() ? currencies.iterator().next() : null,
        single ? money(nz(totals.get("offset"))) : null,
        single ? money(nz(totals.get("amount")).subtract(nz(totals.get("offset")))) : null,
        null);
    g.note(
        "Avans mahsubu harcırah hak edişinde kayıtlı tutardır (AdvanceOffsets); ters kayıtlı hak edişler dışarıda.");
    g.note(
        single
            ? "Tutarlar kayıt para birimindedir."
            : "Hak edişler birden çok para biriminde ("
                + String.join(", ", currencies)
                + "); toplam verilmez, tutarlar kayıt para birimindedir.");
    return g.build(
        ManagementReportKind.PER_DIEM_ADVANCE, "Harcırah ve avans mahsup", periodText(f));
  }

  // ------------------------------------------------------------------- R.44 kaza, hasar, ceza

  public ReportGrid incidents(ManagementFilter f) {
    ManagementReportSupport.ensurePeriod(f.from(), f.to());
    Map<String, Object> p = support.params();
    p.put("from", f.from());
    p.put("to", f.to());
    StringBuilder sql =
        new StringBuilder(
            """
            select i.incident_date, i.incident_type, v.plate, d.full_name, i.location,
              coalesce(e.tl_amount, i.amount), coalesce(e.currency, i.currency), i.paid,
              i.discount_deadline, i.document_no,
              (select coalesce(sum(cs.tl_amount), 0) from cost_share cs
                 where cs.source_type = 'VEHICLE_EXPENSE' and cs.source_id = i.vehicle_expense_id
                   and cs.party = 'DRIVER' and cs.deleted = false and cs.status <> 'REVERSED')
            from fleet_incident i join vehicle v on v.id = i.vehicle_id
              left join driver d on d.id = i.driver_id
              left join vehicle_expense e on e.id = i.vehicle_expense_id and e.deleted = false
            where i.deleted = false and i.status = 'ACTIVE'
              and i.incident_date between :from and :to
            """);
    sql.append(support.scopeClause(f, "i.branch_id", "i.company_id", p, false));
    if (f.vehicleId() != null) {
      sql.append(" and i.vehicle_id = :vehicle");
      p.put("vehicle", f.vehicleId());
    }
    if (f.driverId() != null) {
      sql.append(" and i.driver_id = :driver");
      p.put("driver", f.driverId());
    }
    sql.append(" order by i.incident_date desc, v.plate");
    List<Object[]> rows = support.query(sql.toString(), p);
    GridBuilder g =
        new GridBuilder()
            .date("date", "Tarih")
            .text("type", "Tür")
            .text("plate", "Araç")
            .text("driver", "Sürücü")
            .text("location", "Yer")
            .money("amount", "Tutar (TL)")
            .text("currency", "Para birimi")
            .text("paid", "Ödendi")
            .date("deadline", "İndirimli son ödeme")
            .money("driverShare", "Sürücüye yansıyan (TL)")
            .text("document", "Belge no");
    BigDecimal sum = BigDecimal.ZERO;
    BigDecimal sumDriver = BigDecimal.ZERO;
    Map<String, long[]> perType = new java.util.TreeMap<>();
    for (Object[] r : rows) {
      BigDecimal amount = nz(dec(r[5]));
      BigDecimal share = nz(dec(r[10]));
      sum = sum.add(amount);
      sumDriver = sumDriver.add(share);
      perType.computeIfAbsent(typeLabel(text(r[1])), k -> new long[1])[0]++;
      g.row(
          iso(date(r[0])),
          typeLabel(text(r[1])),
          text(r[2]),
          text(r[3]),
          text(r[4]),
          money(amount),
          text(r[6]),
          Boolean.TRUE.equals(r[7]) ? "Evet" : "Hayır",
          iso(date(r[8])),
          money(share),
          text(r[9]));
    }
    g.totals(
        "Toplam", null, null, null, null, money(sum), null, null, null, money(sumDriver), null);
    perType.forEach((k, v) -> g.note(k + ": " + v[0] + " kayıt"));
    g.note("Tutar kayıtlı araç giderinin TL karşılığıdır; ters kayıtlı olaylar dışarıda.");
    return g.build(ManagementReportKind.INCIDENTS, "Kaza, hasar ve ceza", periodText(f));
  }

  private static String typeLabel(String type) {
    return switch (type == null ? "" : type) {
      case "TRAFFIC_FINE" -> "Trafik cezası";
      case "TOLL_EVASION" -> "HGS kaçak geçiş";
      case "ACCIDENT" -> "Kaza";
      case "DAMAGE" -> "Hasar";
      default -> String.valueOf(type);
    };
  }

  private static String periodText(ManagementFilter f) {
    return f.from() + " - " + f.to();
  }
}
