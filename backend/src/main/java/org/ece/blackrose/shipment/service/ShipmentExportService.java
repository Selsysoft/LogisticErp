package org.ece.blackrose.shipment.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.reporting.service.ExportBranding;
import org.ece.blackrose.reporting.service.TableDownload;
import org.ece.blackrose.reporting.service.TableExporter.Table;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.web.ShipmentDtos.ShipmentSummary;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sefer listesinin süzgeçli tüm satırları (P6-B7). Liste servisiyle aynı süzgeç, iş yeri kapsamı ve
 * {@code FINANCIAL_VIEW} maskesi (tutar hücreleri izinsiz kullanıcıda boş) uygulanır; sayfalama
 * yoktur, en çok {@value TableDownload#MAX_ROWS} satır (fazlası 422).
 */
@Service
public class ShipmentExportService {

  /**
   * Sefer listesindeki fatura durumu süzgeci (ekranda {@code ?fatura=}): faturalı =
   * INVOICED/CLOSED, faturasız = teslim edilmiş, bekleyen = teslim öncesi; iptal edilmiş sefer
   * hiçbirine girmez.
   */
  public enum InvoiceState {
    INVOICED(EnumSet.of(ShipmentStatus.INVOICED, ShipmentStatus.CLOSED)),
    UNINVOICED(EnumSet.of(ShipmentStatus.DELIVERED)),
    PENDING(
        EnumSet.of(
            ShipmentStatus.QUOTED,
            ShipmentStatus.PLANNED,
            ShipmentStatus.LOADED,
            ShipmentStatus.IN_TRANSIT));

    private final Set<ShipmentStatus> statuses;

    InvoiceState(Set<ShipmentStatus> statuses) {
      this.statuses = statuses;
    }

    public boolean matches(ShipmentStatus status) {
      return statuses.contains(status);
    }
  }

  /** Kimlik listesi PostgreSQL parametre sınırına takılmasın diye dilimli okunur. */
  static final int BATCH = 1000;

  private final ShipmentListService list;
  private final ShipmentViews views;
  private final ExportBranding branding;

  public ShipmentExportService(
      ShipmentListService list, ShipmentViews views, ExportBranding branding) {
    this.list = list;
    this.views = views;
    this.branding = branding;
  }

  @Transactional(readOnly = true)
  public Table table(ShipmentListService.Filter filter) {
    return table(filter, null);
  }

  /** {@code invoiceState} boş değilse yalnız o fatura durumundaki seferler (ekran süzgeci). */
  @Transactional(readOnly = true)
  public Table table(ShipmentListService.Filter filter, InvoiceState invoiceState) {
    Page<Shipment> first = list.list(filter, PageRequest.of(0, BATCH));
    TableDownload.requireWithinLimit((int) Math.min(first.getTotalElements(), Integer.MAX_VALUE));
    List<ShipmentSummary> all = new ArrayList<>(views.summaries(first.getContent()));
    for (int page = 1; page < first.getTotalPages(); page++) {
      all.addAll(views.summaries(list.list(filter, PageRequest.of(page, BATCH)).getContent()));
    }
    boolean money = FinancialMask.visible();
    List<List<Object>> rows = new ArrayList<>();
    Set<String> currencies = new HashSet<>();
    BigDecimal net = BigDecimal.ZERO;
    BigDecimal total = BigDecimal.ZERO;
    for (ShipmentSummary s : all) {
      if (invoiceState != null && !invoiceState.matches(s.status())) {
        continue;
      }
      List<Object> row = new ArrayList<>();
      row.add(s.number());
      row.add(s.accountName());
      row.add(s.status() == null ? null : s.status().name());
      row.add(s.origin());
      row.add(s.destination());
      row.add(s.plannedPickup() == null ? null : s.plannedPickup().toString());
      row.add(s.plannedDelivery() == null ? null : s.plannedDelivery().toString());
      if (money) {
        row.add(s.net() == null ? null : s.net().amount());
        row.add(s.net() == null ? null : s.net().currency());
        row.add(s.total() == null ? null : s.total().amount());
        if (s.net() != null) {
          currencies.add(s.net().currency());
          net = net.add(s.net().amount());
        }
        if (s.total() != null) {
          total = total.add(s.total().amount());
        }
      }
      row.add(String.join(", ", s.vehiclePlates()));
      row.add(String.join(", ", s.trailerPlates()));
      row.add(String.join(", ", s.driverNames()));
      row.add(s.tonnage());
      rows.add(row);
    }
    List<String> headers =
        new ArrayList<>(
            List.of("No", "Cari", "Durum", "Çıkış", "Varış", "Planlı yükleme", "Planlı teslim"));
    if (money) {
      headers.addAll(List.of("Net tutar", "Para birimi", "Toplam"));
    }
    headers.addAll(List.of("Araçlar", "Dorseler", "Sürücüler", "Tonaj"));
    Table table = new Table("Sefer listesi", "Süzgeçli tüm satırlar", headers, rows);
    if (money && currencies.size() == 1) {
      List<Object> totals = new ArrayList<>(List.of("Toplam", "", "", "", "", "", ""));
      totals.addAll(List.of(net, currencies.iterator().next(), total));
      table = table.withTotals(totals);
    }
    return branding.brand(
        table,
        null,
        ExportBranding.summary(
            "Arama",
            filter.search(),
            "Durum",
            filter.status(),
            "Başlangıç",
            filter.from(),
            "Bitiş",
            filter.to(),
            "Fatura durumu",
            invoiceState));
  }
}
