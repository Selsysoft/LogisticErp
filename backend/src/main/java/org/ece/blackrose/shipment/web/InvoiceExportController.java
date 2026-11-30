package org.ece.blackrose.shipment.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.reporting.service.ExportBranding;
import org.ece.blackrose.reporting.service.ExportPaging;
import org.ece.blackrose.reporting.service.TableDownload;
import org.ece.blackrose.reporting.service.TableExporter.Table;
import org.ece.blackrose.shipment.domain.ShipmentTypes.InvoiceKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.InvoiceStatus;
import org.ece.blackrose.shipment.service.BulkFreightInvoiceService;
import org.ece.blackrose.shipment.web.ShipmentDtos.InvoiceResponse;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Kesilmiş navlun faturaları listesinin dosya çıktısı (P11-B4): liste ucuyla aynı servis, süzgeç ve
 * iş yeri kapsamı. Tutar sütunları {@code FINANCIAL_VIEW} yoksa dosyada yoktur. Alt toplam yalnız
 * tüm satırlar tek para birimindeyse yazılır (farklı para birimi toplanmaz).
 */
@RestController
@RequestMapping("/api/v1/shipment")
public class InvoiceExportController {

  private static final String INVOICE = "hasAuthority('SHIPMENT_INVOICE')";

  private final BulkFreightInvoiceService bulk;
  private final ShipmentMapper mapper;
  private final AccountRepository accounts;
  private final ExportBranding branding;

  public InvoiceExportController(
      BulkFreightInvoiceService bulk,
      ShipmentMapper mapper,
      AccountRepository accounts,
      ExportBranding branding) {
    this.bulk = bulk;
    this.mapper = mapper;
    this.accounts = accounts;
    this.branding = branding;
  }

  @GetMapping("/freight-invoices/export")
  @PreAuthorize(INVOICE)
  @Transactional(readOnly = true)
  @SuppressWarnings("java:S107")
  public ResponseEntity<byte[]> export(
      @RequestParam String format,
      @RequestParam(required = false) InvoiceKind kind,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID accountId,
      @RequestParam(required = false) InvoiceStatus status,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    TableDownload.requireFormat(format);
    List<InvoiceResponse> all =
        ExportPaging.collect(
                Sort.by(Sort.Direction.DESC, "invoiceDate"),
                page -> bulk.list(kind, companyId, accountId, status, from, to, page))
            .stream()
            .map(mapper::toResponse)
            .toList();
    Map<UUID, String> names =
        accounts
            .findAllById(all.stream().map(InvoiceResponse::accountId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(Account::getId, Account::getName));
    boolean money = FinancialMask.visible();
    List<List<Object>> rows = new ArrayList<>();
    Set<String> currencies = new HashSet<>();
    BigDecimal net = BigDecimal.ZERO;
    BigDecimal vat = BigDecimal.ZERO;
    BigDecimal withholding = BigDecimal.ZERO;
    BigDecimal total = BigDecimal.ZERO;
    for (InvoiceResponse i : all) {
      List<Object> cells = new ArrayList<>();
      cells.add(i.number());
      cells.add(i.invoiceDate() == null ? null : i.invoiceDate().toString());
      cells.add(i.dueDate() == null ? null : i.dueDate().toString());
      cells.add(names.get(i.accountId()));
      cells.add(i.kind() == null ? null : i.kind().name());
      cells.add(i.status() == null ? null : i.status().name());
      if (money) {
        cells.add(i.net() == null ? null : i.net().amount());
        cells.add(i.vat() == null ? null : i.vat().amount());
        cells.add(i.withholding() == null ? null : i.withholding().amount());
        cells.add(i.total() == null ? null : i.total().amount());
        cells.add(i.total() == null ? null : i.total().currency());
        if (i.total() != null) {
          currencies.add(i.total().currency());
          net = net.add(zero(i.net() == null ? null : i.net().amount()));
          vat = vat.add(zero(i.vat() == null ? null : i.vat().amount()));
          withholding =
              withholding.add(zero(i.withholding() == null ? null : i.withholding().amount()));
          total = total.add(zero(i.total().amount()));
        }
      }
      rows.add(cells);
    }
    List<String> headers =
        new ArrayList<>(List.of("Fatura no", "Tarih", "Vade", "Cari", "Tür", "Durum"));
    if (money) {
      headers.addAll(List.of("Net", "KDV", "Tevkifat", "Toplam", "Para birimi"));
    }
    Table table = new Table("Navlun fatura listesi", "Süzgeçli tüm satırlar", headers, rows);
    if (money && currencies.size() == 1) {
      List<Object> totals = new ArrayList<>(List.of("Toplam", "", "", "", "", ""));
      totals.addAll(List.of(net, vat, withholding, total, currencies.iterator().next()));
      table = table.withTotals(totals);
    }
    return TableDownload.respond(
        branding.brand(
            table,
            companyId,
            ExportBranding.summary("Tür", kind, "Durum", status, "Başlangıç", from, "Bitiş", to)),
        format,
        "fatura-listesi");
  }

  private static BigDecimal zero(BigDecimal value) {
    return value == null ? BigDecimal.ZERO : value;
  }
}
