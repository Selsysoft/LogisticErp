package org.ece.blackrose.reporting.service;

import static org.ece.blackrose.reporting.service.ManagementReportSupport.date;
import static org.ece.blackrose.reporting.service.ManagementReportSupport.dec;
import static org.ece.blackrose.reporting.service.ManagementReportSupport.instant;
import static org.ece.blackrose.reporting.service.ManagementReportSupport.iso;
import static org.ece.blackrose.reporting.service.ManagementReportSupport.lng;
import static org.ece.blackrose.reporting.service.ManagementReportSupport.money;
import static org.ece.blackrose.reporting.service.ManagementReportSupport.nz;
import static org.ece.blackrose.reporting.service.ManagementReportSupport.percent;
import static org.ece.blackrose.reporting.service.ManagementReportSupport.ratio;
import static org.ece.blackrose.reporting.service.ManagementReportSupport.text;
import static org.ece.blackrose.reporting.service.ManagementReportSupport.uuid;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.crm.service.PricingService;
import org.ece.blackrose.crm.web.CrmDtos.PriceBreakdown;
import org.ece.blackrose.crm.web.CrmDtos.PriceRequest;
import org.ece.blackrose.reporting.service.ManagementReportSupport.ManagementFilter;
import org.ece.blackrose.reporting.web.ManagementReportDtos.ManagementReportKind;
import org.ece.blackrose.reporting.web.ManagementReportDtos.ReportGrid;
import org.ece.blackrose.shipment.service.ProfitBasis;
import org.ece.blackrose.shipment.service.ProfitBasis.CostKindShare;
import org.ece.blackrose.shipment.service.ProfitBasis.ShipmentProfit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * P2 sefer ve müşteri yönetim raporları (P11-B56): R.11 sefer kârlılık, R.18 dorse kullanım, R.19
 * uluslararası sefer, R.20 müşteri ciro trendi + ABC, R.22 fiyat uyumu, R.23 müşteri hizmet
 * karnesi. Kârlılık rakamı {@link ProfitBasis}'ten gelir; yeni defter yolu yoktur. Mali sütunlar
 * {@code FINANCIAL_VIEW} yoksa üretilmez; kapsam sunucuda uygulanır.
 */
@Service
@Transactional(readOnly = true)
public class TripManagementReports {

  private static final int DEFAULT_INACTIVE_DAYS = 60;
  private static final int PRICE_LIMIT = 2000;
  private static final BigDecimal TOLERANCE = new BigDecimal("0.01");
  private static final BigDecimal EIGHTY = BigDecimal.valueOf(80);
  private static final BigDecimal NINETY_FIVE = BigDecimal.valueOf(95);
  private static final List<String> COST_KINDS =
      List.of(
          "FUEL",
          "FUEL_ALLOCATED",
          "ADBLUE",
          "TOLL",
          "PER_DIEM",
          "SUBCONTRACTOR",
          "BORDER_FEE",
          "COMMISSION",
          "OTHER",
          "EXPENSE",
          "RECOVERED");
  private static final List<String> COST_LABELS =
      List.of(
          "Yakıt",
          "Yakıt payı (km oranlı)",
          "AdBlue",
          "Geçiş",
          "Harcırah",
          "Taşeron",
          "Sınır masrafı",
          "Komisyon",
          "Diğer sefer gideri",
          "Kayıtlı masraf",
          "Geri kazanım (sürücü/taşeron)");

  private final ManagementReportSupport support;
  private final ProfitBasis profitBasis;
  private final PricingService pricing;

  public TripManagementReports(
      ManagementReportSupport support, ProfitBasis profitBasis, PricingService pricing) {
    this.support = support;
    this.profitBasis = profitBasis;
    this.pricing = pricing;
  }

  // ------------------------------------------------------------------------ R.11 sefer kârlılık

  public ReportGrid tripProfitability(ManagementFilter f) {
    ManagementReportSupport.ensurePeriod(f.from(), f.to());
    Map<String, Object> p = support.params();
    StringBuilder sql =
        new StringBuilder(
            """
            select s.id, s.number, s.status, a.name, s.origin, s.destination, s.planned_pickup,
              coalesce(nullif((select sum(l.actual_km) from shipment_leg l
                 where l.shipment_id = s.id and l.deleted = false), 0), s.distance_km)
            from shipment s join account a on a.id = s.account_id
              join branch b on b.id = s.branch_id
            where s.deleted = false and s.status <> 'QUOTED'
              and s.planned_pickup >= :start and s.planned_pickup < :end
            """);
    period(p, f);
    sql.append(support.scopeClause(f, "s.branch_id", "b.company_id", p, false));
    accountAndVehicle(sql, p, f);
    sql.append(" order by s.planned_pickup, s.number");
    List<Object[]> facts = support.query(sql.toString(), p);
    Map<UUID, ShipmentProfit> profit = new HashMap<>();
    profitBasis
        .ofIds(facts.stream().map(r -> uuid(r[0])).toList())
        .forEach(x -> profit.put(x.shipmentId(), x));
    boolean money = FinancialMask.visible();
    boolean lossOnly = f.lossOnly() && money;
    GridBuilder g =
        new GridBuilder()
            .text("number", "Sefer no")
            .text("status", "Durum")
            .date("date", "Tarih")
            .text("customer", "Müşteri")
            .text("route", "Güzergâh")
            .number("km", "Km")
            .money("revenue", "Gelir (TL)")
            .financialText("revenueKind", "Gelir türü");
    for (int i = 0; i < COST_KINDS.size(); i++) {
      g.money("cost" + COST_KINDS.get(i), COST_LABELS.get(i) + " (TL)");
    }
    g.money("cost", "Gider toplamı (TL)")
        .money("profit", "Kâr (TL)")
        .financialPercent("margin", "Marj %")
        .financialPercent("share", "Katkı payı %")
        .money("profitPerKm", "Km başı kâr (TL)");
    List<Object[]> kept = new ArrayList<>();
    BigDecimal totalProfit = BigDecimal.ZERO;
    for (Object[] r : facts) {
      ShipmentProfit sp = profit.get(uuid(r[0]));
      if (sp == null
          || (sp.cancelled() && sp.billedRevenueTl().signum() == 0 && sp.costTl().signum() == 0)) {
        continue;
      }
      BigDecimal margin = sp.marginTl();
      if (lossOnly && (margin == null || margin.signum() >= 0)) {
        continue;
      }
      kept.add(r);
      if (margin != null) {
        totalProfit = totalProfit.add(margin);
      }
    }
    BigDecimal sumRevenue = BigDecimal.ZERO;
    BigDecimal sumCost = BigDecimal.ZERO;
    BigDecimal sumProfit = BigDecimal.ZERO;
    BigDecimal sumKm = BigDecimal.ZERO;
    for (Object[] r : kept) {
      ShipmentProfit sp = profit.get(uuid(r[0]));
      BigDecimal revenue = sp.revenueTl();
      BigDecimal margin = sp.marginTl();
      BigDecimal km = dec(r[7]);
      Map<String, BigDecimal> kinds = new HashMap<>();
      for (CostKindShare k : sp.costBreakdown()) {
        kinds.merge(k.kind(), k.costTl(), BigDecimal::add);
      }
      List<Object> cells = new ArrayList<>();
      cells.add(text(r[1]));
      cells.add(text(r[2]));
      cells.add(iso(day(r[6])));
      cells.add(text(r[3]));
      cells.add(text(r[4]) + " → " + text(r[5]));
      cells.add(km);
      cells.add(money(revenue));
      cells.add(sp.invoiced() ? "Faturalı" : revenue == null ? "Gelir yok" : "Tahmini");
      for (String kind : COST_KINDS) {
        cells.add(money(nz(kinds.get(kind))));
      }
      cells.add(money(sp.costTl()));
      cells.add(money(margin));
      cells.add(margin == null ? null : percent(margin, revenue));
      cells.add(margin == null ? null : percent(margin, totalProfit));
      cells.add(margin == null ? null : money(ratio(margin, km, 4)));
      g.row(cells.toArray());
      if (revenue != null) {
        sumRevenue = sumRevenue.add(revenue);
      }
      sumCost = sumCost.add(sp.costTl());
      if (margin != null) {
        sumProfit = sumProfit.add(margin);
      }
      if (km != null) {
        sumKm = sumKm.add(km);
      }
    }
    Object[] total = new Object[g.columnCount()];
    int base = 8 + COST_KINDS.size();
    total[0] = "Toplam";
    total[5] = sumKm;
    total[6] = money(sumRevenue);
    total[base] = money(sumCost);
    total[base + 1] = money(sumProfit);
    total[base + 2] = percent(sumProfit, sumRevenue);
    g.totals(total);
    g.note(
        "Faturasız seferin geliri tahminidir (sefer alacağı); 'Gelir türü' sütununda işaretlidir.");
    g.note("Gider KDV hariç tek tabandır; harcırah ve poliçe payı ProfitBasis kuralıyla sayılır.");
    g.note(
        "Sürücü/taşeron payı geri kazanımdır, giderden düşülür; km oranlı yakıt payına sefere"
            + " doğrudan bağlı yakıt alımı girmez (çift sayım yok).");
    if (f.lossOnly() && !money) {
      g.note("Zararına süzgeci mali yetki gerektirir; uygulanmadı.");
    }
    return g.build(ManagementReportKind.TRIP_PROFITABILITY, "Sefer kârlılık", periodText(f));
  }

  // ----------------------------------------------------------------------- R.18 dorse kullanım

  public ReportGrid trailerUsage(ManagementFilter f) {
    ManagementReportSupport.ensurePeriod(f.from(), f.to());
    Map<String, Object> p = support.params();
    StringBuilder sql =
        new StringBuilder(
            """
            select t.id, t.plate,
              (select min(m) from (select max(d.expires_on) as m from compliance_document d
                 where d.subject_type = 'VEHICLE' and d.subject_id = t.id and d.deleted = false
                 group by d.doc_type) x)
            from vehicle t left join branch b on b.id = t.branch_id
            where t.deleted = false and t.kind = 'TRAILER'
            """);
    sql.append(support.scopeClause(f, "t.branch_id", "b.company_id", p, true));
    if (f.vehicleId() != null) {
      sql.append(" and t.id = :vehicle");
      p.put("vehicle", f.vehicleId());
    }
    sql.append(" order by t.plate");
    List<Object[]> trailers = support.query(sql.toString(), p);
    Map<UUID, List<Object[]>> legsOf = new HashMap<>();
    if (!trailers.isEmpty()) {
      Map<String, Object> lp = support.params();
      lp.put("ids", trailers.stream().map(r -> uuid(r[0])).toList());
      period(lp, f);
      List<Object[]> legs =
          support.query(
              """
              select l.trailer_id, s.id, tr.plate, coalesce(l.planned_start, s.planned_pickup),
                coalesce(l.planned_end, s.planned_delivery), l.actual_km,
                coalesce(p.delivered_at, s.planned_delivery)
              from shipment_leg l join shipment s on s.id = l.shipment_id
                left join vehicle tr on tr.id = l.vehicle_id
                left join proof_of_delivery p on p.shipment_id = s.id and p.deleted = false
              where l.deleted = false and s.deleted = false
                and s.status not in ('QUOTED', 'CANCELLED') and l.trailer_id in (:ids)
                and coalesce(l.planned_start, s.planned_pickup) < :end
                and coalesce(l.planned_end, s.planned_delivery,
                      l.planned_start, s.planned_pickup) >= :start
              """,
              lp);
      for (Object[] r : legs) {
        legsOf.computeIfAbsent(uuid(r[0]), k -> new ArrayList<>()).add(r);
      }
    }
    long periodDays = ChronoUnit.DAYS.between(f.from(), f.to()) + 1;
    GridBuilder g =
        new GridBuilder()
            .text("plate", "Dorse")
            .text("tractors", "Çekiciler")
            .number("trips", "Sefer")
            .number("km", "Km")
            .number("loadedDays", "Yüklü gün")
            .number("idleDays", "Boşta gün")
            .date("lastArrival", "Son varış")
            .date("documentExpiry", "Belge bitişi");
    long sumTrips = 0;
    BigDecimal sumKm = BigDecimal.ZERO;
    for (Object[] t : trailers) {
      Set<UUID> trips = new HashSet<>();
      Set<String> tractors = new TreeSet<>();
      Set<LocalDate> loaded = new HashSet<>();
      BigDecimal km = BigDecimal.ZERO;
      Instant last = null;
      for (Object[] l : legsOf.getOrDefault(uuid(t[0]), List.of())) {
        trips.add(uuid(l[1]));
        if (l[2] != null) {
          tractors.add(text(l[2]));
        }
        km = km.add(nz(dec(l[5])));
        LocalDate d0 = max(day(l[3]), f.from());
        LocalDate end = l[4] == null ? day(l[3]) : day(l[4]);
        LocalDate d1 = end.isAfter(f.to()) ? f.to() : end;
        for (LocalDate d = d0; !d.isAfter(d1); d = d.plusDays(1)) {
          loaded.add(d);
        }
        Instant arrival = instant(l[6]);
        if (arrival != null && (last == null || arrival.isAfter(last))) {
          last = arrival;
        }
      }
      long loadedDays = Math.min(loaded.size(), periodDays);
      g.row(
          text(t[1]),
          String.join(", ", tractors),
          (long) trips.size(),
          km,
          loadedDays,
          periodDays - loadedDays,
          last == null ? null : iso(support.clock().dateOf(last)),
          iso(date(t[2])));
      sumTrips += trips.size();
      sumKm = sumKm.add(km);
    }
    g.totals("Toplam", null, sumTrips, sumKm, null, null, null, null);
    g.note("Yüklü gün: dorsenin atandığı etapların tarih aralığının dönemle kesişen günleri.");
    g.note("Belge bitişi: belge türlerinin en geç bitişlerinden en erken olanı.");
    return g.build(ManagementReportKind.TRAILER_USAGE, "Dorse kullanım", periodText(f));
  }

  // ------------------------------------------------------------------ R.19 uluslararası sefer

  public ReportGrid internationalTrips(ManagementFilter f) {
    ManagementReportSupport.ensurePeriod(f.from(), f.to());
    Map<String, Object> p = support.params();
    StringBuilder sql =
        new StringBuilder(
            """
            select s.id, s.number, a.name, s.planned_pickup, s.origin_country, s.destination_country,
              s.currency, s.net_amount,
              (select string_agg(c.gate, ', ' order by c.crossed_on) from border_crossing c
                 where c.shipment_id = s.id and c.deleted = false),
              (select string_agg(t.kind || ' ' || coalesce(t.document_no, ''), ', ')
                 from transit_document t where t.shipment_id = s.id and t.deleted = false
                 and t.status <> 'CANCELLED'),
              (select string_agg(round(g.total, 2) || ' ' || g.currency, ' + ') from (
                 select t.currency, sum(t.guarantee_amount) as total from transit_document t
                 where t.shipment_id = s.id and t.deleted = false and t.status <> 'CANCELLED'
                   and t.guarantee_amount is not null group by t.currency) g),
              (select max(t.deadline - t.issued_on) from transit_document t
                 where t.shipment_id = s.id and t.deleted = false and t.status <> 'CANCELLED'
                   and t.issued_on is not null and t.deadline is not null),
              (select sum(i.net_tl) / nullif(sum(i.net_amount), 0) from freight_invoice i
                 where i.shipment_id = s.id and i.deleted = false and i.status = 'ISSUED'
                   and i.kind = 'FREIGHT')
            from shipment s join account a on a.id = s.account_id
              join branch b on b.id = s.branch_id
            where s.deleted = false and s.status <> 'QUOTED'
              and coalesce(s.origin_country, 'TR') <> coalesce(s.destination_country, 'TR')
              and s.planned_pickup >= :start and s.planned_pickup < :end
            """);
    period(p, f);
    sql.append(support.scopeClause(f, "s.branch_id", "b.company_id", p, false));
    accountAndVehicle(sql, p, f);
    sql.append(" order by s.planned_pickup, s.number");
    List<Object[]> rows = support.query(sql.toString(), p);
    Map<UUID, ShipmentProfit> profit = new HashMap<>();
    profitBasis
        .ofIds(rows.stream().map(r -> uuid(r[0])).toList())
        .forEach(x -> profit.put(x.shipmentId(), x));
    GridBuilder g =
        new GridBuilder()
            .text("number", "Sefer no")
            .date("date", "Tarih")
            .text("customer", "Müşteri")
            .text("route", "Ülke güzergâhı")
            .text("gates", "Sınır kapısı")
            .text("transit", "Transit belge")
            .financialText("guarantee", "Teminat")
            .number("transitDays", "Transit süre (gün)")
            .text("currency", "Para birimi")
            .money("freight", "Navlun (döviz)")
            .money("rate", "Kur")
            .money("revenue", "Gelir (TL)")
            .money("cost", "Gider (TL)")
            .money("margin", "TL marj");
    BigDecimal sumMargin = BigDecimal.ZERO;
    for (Object[] r : rows) {
      ShipmentProfit sp = profit.get(uuid(r[0]));
      BigDecimal freight = dec(r[7]);
      BigDecimal rate = dec(r[12]);
      BigDecimal revenue = sp == null ? null : sp.revenueTl();
      if (rate == null && revenue != null && freight != null && freight.signum() != 0) {
        rate = revenue.divide(freight, 4, RoundingMode.HALF_UP);
      }
      BigDecimal margin = sp == null ? null : sp.marginTl();
      g.row(
          text(r[1]),
          iso(day(r[3])),
          text(r[2]),
          (r[4] == null ? "?" : text(r[4])) + " → " + (r[5] == null ? "?" : text(r[5])),
          text(r[8]),
          text(r[9]),
          text(r[10]),
          r[11] == null ? null : lng(r[11]),
          text(r[6]),
          freight,
          rate,
          money(revenue),
          sp == null ? null : money(sp.costTl()),
          money(margin));
      if (margin != null) {
        sumMargin = sumMargin.add(margin);
      }
    }
    Object[] total = new Object[g.columnCount()];
    total[0] = "Toplam";
    total[total.length - 1] = money(sumMargin);
    g.totals(total);
    g.note(
        "Kur: faturalı seferde fatura TL/döviz oranı, faturasızda tahmini gelir / döviz navlun.");
    g.note("Teminat transit belge para biriminde gösterilir (TL'ye çevrilmez).");
    return g.build(ManagementReportKind.INTERNATIONAL_TRIPS, "Uluslararası sefer", periodText(f));
  }

  // ------------------------------------------------------------- R.20 müşteri ciro trendi + ABC

  public ReportGrid customerTrend(ManagementFilter f) {
    LocalDate anchor = f.to() == null ? support.clock().today() : f.to();
    YearMonth last = YearMonth.from(anchor);
    YearMonth first = last.minusMonths(11);
    YearMonth previousFirst = first.minusMonths(12);
    Map<String, Object> p = support.params();
    p.put("start", previousFirst.atDay(1));
    p.put("end", last.atEndOfMonth());
    StringBuilder sql =
        new StringBuilder(
            """
            select i.account_id, a.name, to_char(i.invoice_date, 'YYYY-MM'), sum(i.net_tl)
            from freight_invoice i join account a on a.id = i.account_id
              join branch b on b.id = i.branch_id
            where i.deleted = false and i.status = 'ISSUED'
              and i.invoice_date between :start and :end
            """);
    sql.append(support.scopeClause(f, "i.branch_id", "b.company_id", p, false));
    if (f.accountId() != null) {
      sql.append(" and i.account_id = :account");
      p.put("account", f.accountId());
    }
    sql.append(" group by i.account_id, a.name, to_char(i.invoice_date, 'YYYY-MM')");
    Map<UUID, String> names = new LinkedHashMap<>();
    Map<UUID, Map<String, BigDecimal>> byAccount = new HashMap<>();
    for (Object[] r : support.query(sql.toString(), p)) {
      UUID id = uuid(r[0]);
      names.put(id, text(r[1]));
      byAccount.computeIfAbsent(id, k -> new HashMap<>()).put(text(r[2]), nz(dec(r[3])));
    }
    Map<UUID, Instant> lastTrip = lastTrips(f, names.keySet());
    int inactiveLimit = f.inactiveDays() == null ? DEFAULT_INACTIVE_DAYS : f.inactiveDays();
    LocalDate today = support.clock().today();
    Map<UUID, BigDecimal> totals = new HashMap<>();
    Map<UUID, BigDecimal> previous = new HashMap<>();
    for (UUID id : names.keySet()) {
      BigDecimal t = BigDecimal.ZERO;
      BigDecimal pr = BigDecimal.ZERO;
      for (int i = 0; i < 12; i++) {
        t = t.add(byAccount.get(id).getOrDefault(first.plusMonths(i).toString(), BigDecimal.ZERO));
        pr =
            pr.add(
                byAccount
                    .get(id)
                    .getOrDefault(previousFirst.plusMonths(i).toString(), BigDecimal.ZERO));
      }
      totals.put(id, t);
      previous.put(id, pr);
    }
    List<UUID> order = new ArrayList<>(names.keySet());
    order.sort(
        Comparator.comparing((UUID id) -> totals.get(id))
            .reversed()
            .thenComparing(id -> names.get(id)));
    BigDecimal grand = BigDecimal.ZERO;
    for (BigDecimal v : totals.values()) {
      grand = grand.add(v.max(BigDecimal.ZERO));
    }
    GridBuilder g = new GridBuilder().text("customer", "Müşteri");
    for (int i = 0; i < 12; i++) {
      g.money("m" + (i + 1), first.plusMonths(i).toString());
    }
    g.money("total", "12 ay toplam (TL)")
        .money("previous", "Geçen yıl aynı dönem (TL)")
        .financialPercent("change", "Değişim %")
        .financialPercent("share", "Pay %")
        .financialPercent("cumulative", "Kümülatif %")
        .financialText("abc", "ABC")
        .date("lastTrip", "Son sefer")
        .number("daysSince", "Gündür sefer yok")
        .text("inactive", "Sefer vermiyor");
    BigDecimal cumulative = BigDecimal.ZERO;
    Map<String, BigDecimal> monthTotals = new TreeMap<>();
    BigDecimal shown = BigDecimal.ZERO;
    BigDecimal shownPrevious = BigDecimal.ZERO;
    for (UUID id : order) {
      Instant trip = lastTrip.get(id);
      Long days =
          trip == null ? null : ChronoUnit.DAYS.between(support.clock().dateOf(trip), today);
      boolean inactive = days == null || days >= inactiveLimit;
      BigDecimal total = totals.get(id);
      BigDecimal before = cumulative;
      cumulative = cumulative.add(total.max(BigDecimal.ZERO));
      if (f.onlyInactive() && !inactive) {
        continue;
      }
      BigDecimal beforePercent = percent(before, grand);
      String abc =
          beforePercent == null
              ? null
              : beforePercent.compareTo(EIGHTY) < 0
                  ? "A"
                  : beforePercent.compareTo(NINETY_FIVE) < 0 ? "B" : "C";
      List<Object> cells = new ArrayList<>();
      cells.add(names.get(id));
      for (int i = 0; i < 12; i++) {
        String key = first.plusMonths(i).toString();
        BigDecimal v = byAccount.get(id).getOrDefault(key, BigDecimal.ZERO);
        monthTotals.merge(key, v, BigDecimal::add);
        cells.add(money(v));
      }
      BigDecimal prev = previous.get(id);
      shown = shown.add(total);
      shownPrevious = shownPrevious.add(prev);
      cells.add(money(total));
      cells.add(money(prev));
      cells.add(prev.signum() == 0 ? null : percent(total.subtract(prev), prev));
      cells.add(percent(total, grand));
      cells.add(percent(cumulative, grand));
      cells.add(abc);
      cells.add(trip == null ? null : iso(support.clock().dateOf(trip)));
      cells.add(days);
      cells.add(inactive ? "Evet (" + inactiveLimit + "+ gün)" : "Hayır");
      g.row(cells.toArray());
    }
    List<Object> total = new ArrayList<>();
    total.add("Toplam");
    for (int i = 0; i < 12; i++) {
      total.add(money(monthTotals.getOrDefault(first.plusMonths(i).toString(), BigDecimal.ZERO)));
    }
    total.add(money(shown));
    total.add(money(shownPrevious));
    total.add(
        shownPrevious.signum() == 0 ? null : percent(shown.subtract(shownPrevious), shownPrevious));
    for (int i = 0; i < 6; i++) {
      total.add(null);
    }
    g.totals(total.toArray());
    g.note(
        "Ciro: kesilmiş (iptal edilmemiş) faturaların KDV hariç TL tutarı, fatura tarihine göre.");
    g.note(
        "ABC: kümülatif paya göre A %80'e, B %95'e kadar, kalanı C. Dönem: bitiş ayından geriye 12 ay.");
    return g.build(
        ManagementReportKind.CUSTOMER_TREND, "Müşteri ciro trendi ve ABC", first + " - " + last);
  }

  /** Son sefer tarihi; iş yeri/şirket kapsamı ciroyla aynıdır (kapsam dışı sefer sayılmaz). */
  private Map<UUID, Instant> lastTrips(ManagementFilter f, Collection<UUID> accounts) {
    Map<UUID, Instant> result = new HashMap<>();
    if (accounts.isEmpty()) {
      return result;
    }
    Map<String, Object> p = support.params();
    p.put("ids", accounts);
    String sql =
        "select s.account_id, max(s.planned_pickup) from shipment s"
            + " join branch b on b.id = s.branch_id"
            + " where s.deleted = false and s.status not in ('QUOTED', 'CANCELLED')"
            + " and s.account_id in (:ids)"
            + support.scopeClause(f, "s.branch_id", "b.company_id", p, false)
            + " group by s.account_id";
    for (Object[] r : support.query(sql, p)) {
      result.put(uuid(r[0]), instant(r[1]));
    }
    return result;
  }

  // ------------------------------------------------------------------------ R.22 fiyat uyumu

  public ReportGrid priceCompliance(ManagementFilter f) {
    ManagementReportSupport.ensurePeriod(f.from(), f.to());
    Map<String, Object> p = support.params();
    p.put("from", f.from());
    p.put("to", f.to());
    StringBuilder sql =
        new StringBuilder(
            """
            select i.id, i.number, i.invoice_date, s.id, s.number, s.account_id, a.name, s.origin,
              s.destination, s.vehicle_type, s.distance_km, s.planned_pickup, i.currency,
              i.net_amount, b.company_id,
              (select sum(c.weight_kg) / 1000 from shipment_cargo c
                 where c.shipment_id = s.id and c.deleted = false)
            from freight_invoice i join shipment s on s.id = i.shipment_id
              join account a on a.id = i.account_id join branch b on b.id = i.branch_id
            where i.deleted = false and i.status = 'ISSUED' and i.kind = 'FREIGHT'
              and i.invoice_date between :from and :to
            """);
    sql.append(support.scopeClause(f, "i.branch_id", "b.company_id", p, false));
    if (f.accountId() != null) {
      sql.append(" and i.account_id = :account");
      p.put("account", f.accountId());
    }
    sql.append(" order by i.invoice_date, i.number");
    List<Object[]> rows = support.query(sql.toString(), p, PRICE_LIMIT + 1);
    if (rows.size() > PRICE_LIMIT) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "RESULT_TOO_LARGE",
          "Sonuç en çok " + PRICE_LIMIT + " fatura olabilir; süzgeci daraltın.");
    }
    GridBuilder g =
        new GridBuilder()
            .text("invoice", "Fatura no")
            .date("invoiceDate", "Fatura tarihi")
            .text("shipment", "Sefer no")
            .text("customer", "Müşteri")
            .text("route", "Güzergâh")
            .text("currency", "Para birimi")
            .money("billed", "Faturalanan navlun")
            .money("tariff", "Tarife fiyatı")
            .financialText("multiplier", "Müşteri çarpanı")
            .money("expected", "Beklenen (tarife × çarpan)")
            .money("diff", "Fark")
            .financialPercent("diffPercent", "Fark %")
            .financialText("state", "Durum");
    BigDecimal sumDiff = BigDecimal.ZERO;
    // Aynı müşteri/güzergâh/araç tipi/gün/yük için tarife bir kez çözülür (istek başına önbellek).
    Map<PriceRequest, Object> priced = new HashMap<>();
    for (Object[] r : rows) {
      BigDecimal billed = dec(r[13]);
      String currency = text(r[12]);
      BigDecimal tariff = null;
      BigDecimal multiplier = null;
      BigDecimal expected = null;
      String state;
      try {
        PriceBreakdown price =
            price(
                priced,
                new PriceRequest(
                    uuid(r[5]),
                    null,
                    null,
                    day(r[11]),
                    text(r[7]),
                    text(r[8]),
                    text(r[9]),
                    dec(r[15]),
                    null,
                    dec(r[10]),
                    null,
                    null,
                    false,
                    null,
                    uuid(r[14])));
        if (price.currency() != null && !price.currency().equals(currency)) {
          state = "Para birimi farklı (" + price.currency() + ")";
        } else {
          tariff = price.tariffPrice();
          multiplier = price.priceMultiplier();
          expected = price.suggestedPrice();
          state = "Karşılaştırıldı";
        }
      } catch (BusinessException ex) {
        state = "Tarife yok";
      }
      BigDecimal diff = expected == null ? null : billed.subtract(expected);
      if (diff != null) {
        sumDiff = sumDiff.add(diff);
        state =
            diff.abs().compareTo(TOLERANCE) <= 0
                ? "Uyumlu"
                : diff.signum() < 0 ? "Düşük faturalanmış" : "Yüksek faturalanmış";
      }
      g.row(
          text(r[1]),
          iso(date(r[2])),
          text(r[4]),
          text(r[6]),
          text(r[7]) + " → " + text(r[8]),
          currency,
          money(billed),
          money(tariff),
          multiplier == null ? null : multiplier.stripTrailingZeros().toPlainString(),
          money(expected),
          money(diff),
          diff == null ? null : percent(diff, expected),
          state);
    }
    Object[] total = new Object[g.columnCount()];
    total[0] = "Toplam";
    total[10] = money(sumDiff);
    g.totals(total);
    g.note(
        "Beklenen = geçerli tarife (sözleşme > müşteri > genel) × müşteri fiyat çarpanı; geçiş ücreti hariç.");
    g.note("Faturalanan navlun, kesilmiş navlun faturasının KDV hariç tutarıdır.");
    return g.build(ManagementReportKind.PRICE_COMPLIANCE, "Fiyat uyumu", periodText(f));
  }

  /** Önbellekli fiyat: tarife bulunamadıysa aynı hata yeniden fırlatılır, sorgu tekrarlanmaz. */
  private PriceBreakdown price(Map<PriceRequest, Object> cache, PriceRequest request) {
    Object hit =
        cache.computeIfAbsent(
            request,
            key -> {
              try {
                return pricing.price(key);
              } catch (BusinessException ex) {
                return ex;
              }
            });
    if (hit instanceof BusinessException ex) {
      throw ex;
    }
    return (PriceBreakdown) hit;
  }

  // ------------------------------------------------------------- R.23 müşteri hizmet karnesi

  public ReportGrid customerScorecard(ManagementFilter f) {
    ManagementReportSupport.ensurePeriod(f.from(), f.to());
    Map<String, Object> p = support.params();
    period(p, f);
    StringBuilder sql =
        new StringBuilder(
            """
            select a.id, a.name, count(s.id),
              count(*) filter (where p.delivered_at is not null and s.planned_delivery is not null),
              count(*) filter (where p.delivered_at is not null and s.planned_delivery is not null
                 and p.delivered_at <= s.planned_delivery),
              avg(s.waiting_hours) filter (where s.waiting_hours is not null),
              avg(extract(epoch from (p.created_at - p.delivered_at)) / 3600)
                 filter (where p.id is not null and p.delivered_at is not null),
              count(*) filter (where p.missing_quantity > 0 or p.damaged),
              count(*) filter (where p.missing_quantity > 0),
              count(*) filter (where p.damaged)
            from shipment s join account a on a.id = s.account_id
              join branch b on b.id = s.branch_id
              left join proof_of_delivery p on p.shipment_id = s.id and p.deleted = false
            where s.deleted = false and s.status not in ('QUOTED', 'CANCELLED')
              and s.planned_pickup >= :start and s.planned_pickup < :end
            """);
    sql.append(support.scopeClause(f, "s.branch_id", "b.company_id", p, false));
    if (f.accountId() != null) {
      sql.append(" and s.account_id = :account");
      p.put("account", f.accountId());
    }
    sql.append(" group by a.id, a.name order by a.name");
    List<Object[]> rows = support.query(sql.toString(), p);
    Map<UUID, long[]> damageCount = new HashMap<>();
    Map<UUID, BigDecimal> damageAmount = new HashMap<>();
    damages(f, damageCount, damageAmount);
    GridBuilder g =
        new GridBuilder()
            .text("customer", "Müşteri")
            .number("trips", "Sefer")
            .number("measured", "Teslim süresi ölçülen")
            .percent("onTime", "Zamanında teslim %")
            .number("damageCount", "Hasar adet")
            .money("damageAmount", "Hasar tutar (TL)")
            .number("waiting", "Ort. bekleme (saat)")
            .number("pod", "Ort. POD süresi (saat)")
            .number("deliveryIssues", "Teslim sorunlu sefer")
            .percent("deliveryIssueRate", "Teslim sorunlu %")
            .number("shortDeliveries", "Eksik teslim")
            .number("damagedDeliveries", "Hasarlı teslim");
    for (Object[] r : rows) {
      UUID id = uuid(r[0]);
      long measured = lng(r[3]);
      long[] dc = damageCount.get(id);
      g.row(
          text(r[1]),
          lng(r[2]),
          measured,
          measured == 0
              ? null
              : percent(BigDecimal.valueOf(lng(r[4])), BigDecimal.valueOf(measured)),
          dc == null ? 0L : dc[0],
          money(damageAmount.getOrDefault(id, BigDecimal.ZERO)),
          oneDecimal(dec(r[5])),
          oneDecimal(dec(r[6])),
          lng(r[7]),
          lng(r[2]) == 0
              ? null
              : percent(BigDecimal.valueOf(lng(r[7])), BigDecimal.valueOf(lng(r[2]))),
          lng(r[8]),
          lng(r[9]));
    }
    g.note("Veri olmayan göstergeler boş bırakılır (POD kaydı, planlanan teslim, bekleme saati).");
    g.note("Hasar: seferin etap aracına, etap tarihleri içinde işlenen kaza/hasar kayıtları.");
    g.note("POD süresi: teslim anından POD kaydının girilmesine kadar geçen saat.");
    g.note(
        "Teslim sorunlu: teslim kanıtında eksik miktar ya da hasar işareti olan sefer;"
            + " oran sefer sayısına göre.");
    return g.build(
        ManagementReportKind.CUSTOMER_SCORECARD, "Müşteri hizmet karnesi", periodText(f));
  }

  private void damages(
      ManagementFilter f, Map<UUID, long[]> counts, Map<UUID, BigDecimal> amounts) {
    Map<String, Object> p = support.params();
    p.put("from", f.from());
    p.put("to", f.to());
    StringBuilder sql =
        new StringBuilder(
            """
            select distinct s.account_id, i.id, coalesce(e.tl_amount, i.amount, 0)
            from fleet_incident i
              join shipment_leg l on l.vehicle_id = i.vehicle_id and l.deleted = false
              join shipment s on s.id = l.shipment_id and s.deleted = false
              join branch b on b.id = s.branch_id
              left join vehicle_expense e on e.id = i.vehicle_expense_id and e.deleted = false
            where i.deleted = false and i.status = 'ACTIVE'
              and i.incident_type in ('ACCIDENT', 'DAMAGE')
              and i.incident_date between :from and :to
              and s.status not in ('QUOTED', 'CANCELLED')
              and i.incident_date >= cast(coalesce(l.planned_start, s.planned_pickup) as date)
              and i.incident_date <= cast(coalesce(l.planned_end, s.planned_delivery,
                    l.planned_start, s.planned_pickup) as date)
            """);
    sql.append(support.scopeClause(f, "s.branch_id", "b.company_id", p, false));
    for (Object[] r : support.query(sql.toString(), p)) {
      UUID id = uuid(r[0]);
      counts.computeIfAbsent(id, k -> new long[1])[0]++;
      amounts.merge(id, nz(dec(r[2])), BigDecimal::add);
    }
  }

  // ------------------------------------------------------------------------------ yardımcılar

  private void period(Map<String, Object> p, ManagementFilter f) {
    p.put("start", support.startOf(f.from()));
    p.put("end", support.startOf(f.to().plusDays(1)));
  }

  private static void accountAndVehicle(
      StringBuilder sql, Map<String, Object> p, ManagementFilter f) {
    if (f.accountId() != null) {
      sql.append(" and s.account_id = :account");
      p.put("account", f.accountId());
    }
    if (f.vehicleId() != null) {
      sql.append(
          " and exists (select 1 from shipment_leg lv where lv.shipment_id = s.id"
              + " and lv.deleted = false and (lv.vehicle_id = :vehicle or lv.trailer_id = :vehicle))");
      p.put("vehicle", f.vehicleId());
    }
  }

  private static String periodText(ManagementFilter f) {
    return f.from() + " - " + f.to();
  }

  private LocalDate day(Object value) {
    return value == null ? null : support.clock().dateOf(instant(value));
  }

  private static LocalDate max(LocalDate a, LocalDate b) {
    return a.isAfter(b) ? a : b;
  }

  private static BigDecimal oneDecimal(BigDecimal value) {
    return value == null ? null : value.setScale(1, RoundingMode.HALF_UP);
  }
}
