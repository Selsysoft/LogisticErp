package org.ece.blackrose.shipment.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.shipment.domain.FreightInvoice;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentTypes.InvoiceKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.InvoiceStatus;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.FreightInvoiceRepository;
import org.ece.blackrose.shipment.service.ProfitBasis.CostItem;
import org.ece.blackrose.shipment.service.ProfitBasis.CostKindShare;
import org.ece.blackrose.shipment.service.ProfitBasis.ShipmentProfit;
import org.ece.blackrose.shipment.web.ProfitDetailDtos.Amount;
import org.ece.blackrose.shipment.web.ProfitDetailDtos.DetailGroup;
import org.ece.blackrose.shipment.web.ProfitDetailDtos.DetailLine;
import org.ece.blackrose.shipment.web.ProfitDetailDtos.ProfitDetailResponse;
import org.ece.blackrose.shipment.web.ProfitDetailDtos.SummaryRow;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Kârlılık sekmesi detayı (2026-12-04): {@link ProfitBasis} kalemleri gruplanır (şoför hak edişi,
 * çekici / dorse / diğer sabit paylar, sefer giderleri) ve her tutar TL + USD verilir. Kalem
 * toplamları türe göre kârlılık kırılımına eşitlenir (yuvarlama farkı türün en büyük kalemine). USD
 * salt görünümdür; kayıt yazılmaz.
 */
@Service
public class ProfitDetailService {

  private static final String USD = "USD";
  private static final int SCALE = 2;
  private static final BigDecimal HUNDRED = new BigDecimal("100");

  private final ProfitBasis basis;
  private final FreightInvoiceRepository invoices;
  private final ExchangeRateService rates;
  private final TenantClock clock;

  @PersistenceContext private EntityManager entityManager;

  public ProfitDetailService(
      ProfitBasis basis,
      FreightInvoiceRepository invoices,
      ExchangeRateService rates,
      TenantClock clock) {
    this.basis = basis;
    this.invoices = invoices;
    this.rates = rates;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public ProfitDetailResponse detail(Shipment shipment) {
    ProfitBasis.ProfitDetail detail = basis.detail(shipment);
    ShipmentProfit profit = detail.profit();
    // Tarihsiz kalemin günü: seferin yükleme günü; ileri tarihse bugün (kur henüz yok).
    LocalDate planned =
        clock.dateOf(
            shipment.getPlannedPickup() != null
                ? shipment.getPlannedPickup()
                : shipment.getCreatedAt());
    LocalDate tripDay = planned.isAfter(clock.today()) ? clock.today() : planned;
    List<FreightInvoice> issuedInvoices =
        invoices.findByShipmentIdInAndStatus(List.of(shipment.getId()), InvoiceStatus.ISSUED);
    List<BulkRevenueRow> bulkLines = bulkRevenueLines(shipment.getId());
    LocalDate revenueDay =
        issuedInvoices.stream()
            .map(FreightInvoice::getInvoiceDate)
            .min(Comparator.naturalOrder())
            .or(() -> bulkLines.stream().map(BulkRevenueRow::date).min(Comparator.naturalOrder()))
            .orElse(clock.dateOf(shipment.getCreatedAt()));

    List<CostItem> items = reconcile(detail.items(), profit.costBreakdown());
    List<Extra> extras = extras(shipment.getId());
    Set<LocalDate> days = new HashSet<>();
    days.add(revenueDay);
    days.add(tripDay);
    issuedInvoices.forEach(inv -> days.add(inv.getInvoiceDate()));
    bulkLines.forEach(row -> days.add(row.date()));
    items.forEach(item -> days.add(item.date() == null ? tripDay : item.date()));
    extras.forEach(extra -> days.add(extra.date()));
    Map<LocalDate, Optional<BigDecimal>> usd = rates.findRates(USD, days);

    int[] missing = {0};
    Map<String, List<DetailLine>> groups = new LinkedHashMap<>();
    for (String key :
        List.of(
            "DRIVER",
            "FIXED_TRACTOR",
            "FIXED_TRAILER",
            "FIXED_DRIVER",
            "FIXED_GENERAL",
            "OPERATION")) {
      groups.put(key, new ArrayList<>());
    }
    Map<String, BigDecimal> usdByKind = new LinkedHashMap<>();
    Set<String> kindMissing = new HashSet<>();
    for (CostItem item : items) {
      LocalDate day = item.date() == null ? tripDay : item.date();
      BigDecimal rate = usd.getOrDefault(day, Optional.empty()).orElse(null);
      BigDecimal usdAmount = toUsd(item.tl(), item.currency(), item.originalAmount(), rate);
      if (usdAmount == null) {
        missing[0]++;
        kindMissing.add(item.kind());
      } else {
        usdByKind.merge(item.kind(), usdAmount, BigDecimal::add);
      }
      groups
          .get(groupOf(item))
          .add(
              new DetailLine(
                  item.kind(),
                  item.label(),
                  new Amount(round(item.tl()), usdAmount),
                  item.currency(),
                  item.originalAmount() == null
                      ? null
                      : item.originalAmount().setScale(SCALE, RoundingMode.HALF_UP),
                  day,
                  usdRate(item.currency(), rate),
                  false,
                  item.source(),
                  item.sourceId()));
    }
    for (Extra extra : extras) {
      BigDecimal rate = usd.getOrDefault(extra.date(), Optional.empty()).orElse(null);
      BigDecimal tl =
          extra.currency().equals("TRY")
              ? extra.amount()
              : rate == null || !USD.equals(extra.currency())
                  ? null
                  : extra.amount().multiply(rate);
      groups
          .get("DRIVER")
          .add(
              new DetailLine(
                  extra.kind(),
                  null,
                  new Amount(
                      tl == null ? null : round(tl),
                      toUsd(tl, extra.currency(), extra.amount(), rate)),
                  extra.currency(),
                  extra.amount().setScale(SCALE, RoundingMode.HALF_UP),
                  extra.date(),
                  usdRate(extra.currency(), rate),
                  true,
                  null,
                  null));
    }

    List<SummaryRow> costs = new ArrayList<>();
    BigDecimal costUsd = BigDecimal.ZERO;
    for (CostKindShare share : profit.costBreakdown()) {
      BigDecimal kindUsd =
          kindMissing.contains(share.kind())
              ? null
              : round(usdByKind.getOrDefault(share.kind(), BigDecimal.ZERO));
      costs.add(new SummaryRow(share.kind(), new Amount(share.costTl(), kindUsd)));
      costUsd = costUsd == null || kindUsd == null ? null : costUsd.add(kindUsd);
    }
    BigDecimal revenueRate = usd.getOrDefault(revenueDay, Optional.empty()).orElse(null);
    BigDecimal revenueTl = profit.revenueTl();
    BigDecimal revenueUsd =
        revenueTl == null || revenueRate == null ? null : div(revenueTl, revenueRate);
    if (revenueTl != null && revenueRate == null) {
      missing[0]++;
    }
    BigDecimal marginUsd =
        revenueUsd == null || costUsd == null ? null : revenueUsd.subtract(costUsd);

    List<DetailGroup> result = new ArrayList<>();
    Map<String, Amount> sections = new LinkedHashMap<>();
    for (String section : List.of("DRIVER", "FIXED", "OPERATION")) {
      sections.put(
          section, new Amount(BigDecimal.ZERO.setScale(SCALE), BigDecimal.ZERO.setScale(SCALE)));
    }
    groups.forEach(
        (key, lines) -> {
          if (!lines.isEmpty()) {
            Amount total = total(lines);
            result.add(new DetailGroup(key, lines, total));
            String section = key.startsWith("FIXED_") ? "FIXED" : key;
            sections.merge(section, total, ProfitDetailService::sum);
          }
        });
    List<SummaryRow> sectionRows = new ArrayList<>();
    sections.forEach((key, amount) -> sectionRows.add(new SummaryRow(key, amount)));
    List<DetailLine> revenueLines =
        buildRevenueLines(shipment, profit, issuedInvoices, bulkLines, revenueDay, usd);
    return new ProfitDetailResponse(
        shipment.getId(),
        profit.invoiced(),
        new Amount(revenueTl, revenueUsd),
        revenueDay,
        revenueRate,
        revenueLines,
        costs,
        sectionRows,
        new Amount(profit.costTl(), costUsd),
        new Amount(profit.marginTl(), marginUsd),
        percent(profit.marginTl(), revenueTl),
        percent(marginUsd, revenueUsd),
        result,
        missing[0]);
  }

  /** Kalem TL'lerini 2 haneye yuvarlar; türün toplamı kırılımdaki tutara eşitlenir. */
  static List<CostItem> reconcile(List<CostItem> raw, List<CostKindShare> breakdown) {
    Map<String, BigDecimal> target = new LinkedHashMap<>();
    breakdown.forEach(share -> target.put(share.kind(), share.costTl()));
    List<CostItem> rounded = new ArrayList<>();
    for (CostItem item : raw) {
      if (item.tl() == null || item.tl().signum() == 0 || !target.containsKey(item.kind())) {
        continue;
      }
      rounded.add(item.withTl(round(item.tl())));
    }
    target.forEach(
        (kind, total) -> {
          int largest = -1;
          BigDecimal sum = BigDecimal.ZERO;
          for (int i = 0; i < rounded.size(); i++) {
            CostItem item = rounded.get(i);
            if (item.kind().equals(kind)) {
              sum = sum.add(item.tl());
              if (largest < 0 || item.tl().abs().compareTo(rounded.get(largest).tl().abs()) > 0) {
                largest = i;
              }
            }
          }
          BigDecimal diff = total.subtract(sum);
          if (largest >= 0 && diff.signum() != 0) {
            CostItem item = rounded.get(largest);
            rounded.set(largest, item.withTl(item.tl().add(diff)));
          }
        });
    return rounded;
  }

  private static String groupOf(CostItem item) {
    if (ProfitBasis.FIXED_SHARE_KIND.equals(item.kind())) {
      return switch (item.group() == null ? "" : item.group()) {
        case "TRACTOR" -> "FIXED_TRACTOR";
        case "TRAILER" -> "FIXED_TRAILER";
        case "DRIVER" -> "FIXED_DRIVER";
        default -> "FIXED_GENERAL";
      };
    }
    return "DRIVER".equals(item.group()) ? "DRIVER" : "OPERATION";
  }

  private record BulkRevenueRow(
      UUID invoiceId,
      String invoiceNumber,
      LocalDate date,
      String description,
      String currency,
      BigDecimal netAmount,
      BigDecimal netTl) {}

  private List<BulkRevenueRow> bulkRevenueLines(UUID shipmentId) {
    List<BulkRevenueRow> result = new ArrayList<>();
    for (Object row :
        entityManager
            .createNativeQuery(
                """
                select f.id,
                       f.number,
                       f.invoice_date,
                       l.description,
                       l.currency,
                       l.net_amount,
                       l.net_tl
                from freight_invoice_line l
                join freight_invoice f on f.id = l.invoice_id
                where (l.shipment_id = :sid or l.charge_shipment_id = :sid)
                  and f.shipment_id is null
                  and f.status = 'ISSUED'
                  and f.deleted = false
                  and l.deleted = false
                order by f.invoice_date asc, f.number asc
                """)
            .setParameter("sid", shipmentId)
            .getResultList()) {
      Object[] r = (Object[]) row;
      LocalDate date = r[2] instanceof LocalDate ld ? ld : ((java.sql.Date) r[2]).toLocalDate();
      result.add(
          new BulkRevenueRow(
              r[0] instanceof UUID id ? id : UUID.fromString(r[0].toString()),
              r[1].toString(),
              date,
              r[3] == null ? null : r[3].toString(),
              r[4].toString().trim(),
              (BigDecimal) r[5],
              (BigDecimal) r[6]));
    }
    return result;
  }

  private static List<DetailLine> buildRevenueLines(
      Shipment shipment,
      ShipmentProfit profit,
      List<FreightInvoice> issuedInvoices,
      List<BulkRevenueRow> bulkLines,
      LocalDate revenueDay,
      Map<LocalDate, Optional<BigDecimal>> usd) {
    List<DetailLine> lines = new ArrayList<>();
    for (FreightInvoice inv : issuedInvoices) {
      BigDecimal rate = usd.getOrDefault(inv.getInvoiceDate(), Optional.empty()).orElse(null);
      BigDecimal netTl = inv.getNetTl() == null ? null : round(inv.getNetTl());
      String currency = inv.getNet().currency();
      BigDecimal original = inv.getNet().amount();
      lines.add(
          new DetailLine(
              inv.getKind() == InvoiceKind.CANCELLATION_FEE
                  ? "CANCELLATION_FEE"
                  : "FREIGHT_INVOICE",
              inv.getNumber(),
              new Amount(netTl, toUsd(netTl, currency, original, rate)),
              currency,
              original == null ? null : round(original),
              inv.getInvoiceDate(),
              usdRate(currency, rate),
              false,
              "FREIGHT_INVOICE",
              inv.getId()));
    }
    for (BulkRevenueRow row : bulkLines) {
      BigDecimal rate = usd.getOrDefault(row.date(), Optional.empty()).orElse(null);
      BigDecimal tl = row.netTl() == null ? null : round(row.netTl());
      lines.add(
          new DetailLine(
              "FREIGHT_INVOICE",
              row.description() != null && !row.description().isBlank()
                  ? row.invoiceNumber() + " · " + row.description()
                  : row.invoiceNumber(),
              new Amount(tl, toUsd(tl, row.currency(), row.netAmount(), rate)),
              row.currency(),
              row.netAmount() == null ? null : round(row.netAmount()),
              row.date(),
              usdRate(row.currency(), rate),
              false,
              "FREIGHT_INVOICE",
              row.invoiceId()));
    }
    if (!profit.invoiced()
        && profit.estimatedRevenueTl() != null
        && profit.estimatedRevenueTl().signum() != 0) {
      BigDecimal estTl = round(profit.estimatedRevenueTl());
      BigDecimal rate = usd.getOrDefault(revenueDay, Optional.empty()).orElse(null);
      String currency = shipment.getCurrency();
      BigDecimal original = shipment.getNet().amount();
      lines.add(
          new DetailLine(
              "ESTIMATED_FREIGHT",
              shipment.getNumber() + " (Tahmini)",
              new Amount(estTl, toUsd(estTl, currency, original, rate)),
              currency,
              original == null ? null : round(original),
              revenueDay,
              usdRate(currency, rate),
              false,
              "SHIPMENT",
              shipment.getId()));
    }
    return lines;
  }

  /** Bilgi satırı: sefer hakedişi (eski kayıtta resmi maaş mahsubu), sefere özel avans. */
  private record Extra(String kind, BigDecimal amount, String currency, LocalDate date) {}

  private List<Extra> extras(UUID shipmentId) {
    List<Extra> result = new ArrayList<>();
    for (Object row :
        entityManager
            .createNativeQuery(
                "select official_offset, amount, currency, trip_date from trip_fee_accrual"
                    + " where shipment_id = :id and status = 'ACTIVE' and deleted = false"
                    + " order by trip_date")
            .setParameter("id", shipmentId)
            .getResultList()) {
      Object[] r = (Object[]) row;
      BigDecimal offset = (BigDecimal) r[0];
      // Tutar zaten ücret − mahsup (DA-23'ten beri mahsup 0, tutar tam ücret).
      BigDecimal cash = (BigDecimal) r[1];
      String currency = r[2].toString().trim();
      LocalDate date = ((java.sql.Date) r[3]).toLocalDate();
      if (offset.signum() > 0) {
        result.add(new Extra("TRIP_FEE_OFFSET", offset, currency, date));
      }
      result.add(new Extra("TRIP_FEE_CASH", cash, currency, date));
    }
    for (Object row :
        entityManager
            .createNativeQuery(
                "select r.amount, r.currency,"
                    + " coalesce(st.settlement_date, cast(coalesce(r.paid_at, r.requested_at) as date))"
                    + " from driver_advance_request r"
                    + " left join settlement st on st.id = r.settlement_id and st.deleted = false"
                    + " where r.shipment_id = :id and r.kind = 'TRIP'"
                    + " and r.status in ('APPROVED', 'PAID') and r.deleted = false"
                    + " order by coalesce(st.settlement_date, cast(coalesce(r.paid_at, r.requested_at) as date)),"
                    + " r.requested_at")
            .setParameter("id", shipmentId)
            .getResultList()) {
      Object[] r = (Object[]) row;
      LocalDate date = r[2] instanceof LocalDate ld ? ld : ((java.sql.Date) r[2]).toLocalDate();
      result.add(new Extra("TRIP_ADVANCE", (BigDecimal) r[0], r[1].toString().trim(), date));
    }
    return result;
  }

  private static BigDecimal toUsd(
      BigDecimal tl, String currency, BigDecimal original, BigDecimal rate) {
    if (USD.equals(currency) && original != null) {
      return round(original);
    }
    if (tl == null || rate == null) {
      return null;
    }
    return div(tl, rate);
  }

  private static BigDecimal usdRate(String currency, BigDecimal rate) {
    return USD.equals(currency) ? null : rate;
  }

  private static Amount sum(Amount a, Amount b) {
    return new Amount(
        a.tl() == null || b.tl() == null ? null : a.tl().add(b.tl()),
        a.usd() == null || b.usd() == null ? null : a.usd().add(b.usd()));
  }

  private static Amount total(List<DetailLine> lines) {
    BigDecimal tl = BigDecimal.ZERO.setScale(SCALE);
    BigDecimal usd = BigDecimal.ZERO.setScale(SCALE);
    for (DetailLine line : lines) {
      if (line.info()) {
        continue;
      }
      tl = line.amount().tl() == null || tl == null ? null : tl.add(line.amount().tl());
      usd = line.amount().usd() == null || usd == null ? null : usd.add(line.amount().usd());
    }
    return new Amount(tl, usd);
  }

  private static BigDecimal percent(BigDecimal margin, BigDecimal revenue) {
    if (margin == null || revenue == null || revenue.signum() == 0) {
      return null;
    }
    return margin.multiply(HUNDRED).divide(revenue, SCALE, RoundingMode.HALF_UP);
  }

  private static BigDecimal div(BigDecimal tl, BigDecimal rate) {
    return tl.divide(rate, SCALE, RoundingMode.HALF_UP);
  }

  private static BigDecimal round(BigDecimal value) {
    return value.setScale(SCALE, RoundingMode.HALF_UP);
  }
}
