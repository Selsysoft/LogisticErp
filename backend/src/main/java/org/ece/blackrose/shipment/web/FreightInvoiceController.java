package org.ece.blackrose.shipment.web;

import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.common.web.PageResponse;
import org.ece.blackrose.shipment.domain.FreightInvoice;
import org.ece.blackrose.shipment.domain.ShipmentTypes.InvoiceKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.InvoiceStatus;
import org.ece.blackrose.shipment.service.BulkFreightInvoiceService;
import org.ece.blackrose.shipment.service.ShipmentRiskGate;
import org.ece.blackrose.shipment.web.ShipmentDtos.BulkInvoiceRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.InvoiceResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.Uninvoiced;
import org.ece.blackrose.shipment.web.ShipmentDtos.UninvoicedRebill;
import org.ece.blackrose.shipment.web.ShipmentDtos.UninvoicedShipment;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Toplu (çok seferli) navlun faturası (P6-B1, DA-1 1.11, 1.23, 1.40). Fatura işi: {@code
 * SHIPMENT_INVOICE}; tutarlar {@code FINANCIAL_VIEW} yoksa boş. İş yeri kapsamı serviste. İptal
 * mevcut {@code POST /invoices/{id}/cancel} ucuyladır.
 */
@RestController
@RequestMapping("/api/v1/shipment")
public class FreightInvoiceController {

  private static final String INVOICE = "hasAuthority('SHIPMENT_INVOICE')";

  private final BulkFreightInvoiceService bulk;
  private final ShipmentMapper mapper;
  private final ShipmentRiskGate risk;

  public FreightInvoiceController(
      BulkFreightInvoiceService bulk, ShipmentMapper mapper, ShipmentRiskGate risk) {
    this.bulk = bulk;
    this.mapper = mapper;
    this.risk = risk;
  }

  /**
   * Toplu faturaya adaylar: müşterinin şirket ve para birimindeki faturası kesilmemiş teslim
   * edilmiş seferleri ({@code from}–{@code to}: planlanan teslim günü) ve açık yansıtma kalemleri.
   */
  @GetMapping("/shipments/uninvoiced")
  @PreAuthorize(INVOICE)
  Uninvoiced uninvoiced(
      @RequestParam UUID accountId,
      @RequestParam UUID companyId,
      @RequestParam String currency,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    Uninvoiced result = bulk.uninvoiced(accountId, companyId, currency, from, to);
    if (FinancialMask.visible()) {
      return result;
    }
    return new Uninvoiced(
        result.shipments().stream()
            .map(
                row ->
                    new UninvoicedShipment(
                        row.id(),
                        row.number(),
                        row.origin(),
                        row.destination(),
                        row.plannedPickup(),
                        row.plannedDelivery(),
                        row.branchId(),
                        row.branchName(),
                        row.plates(),
                        null,
                        null,
                        null,
                        null,
                        null))
            .toList(),
        result.rebills().stream()
            .map(
                row ->
                    new UninvoicedRebill(
                        row.shareId(),
                        row.tripCostId(),
                        row.shipmentId(),
                        row.shipmentNumber(),
                        row.kind(),
                        row.description(),
                        null,
                        row.paidOn()))
            .toList());
  }

  /**
   * Kesilmiş navlun faturaları (P6 inceleme 8): {@code kind=BULK} toplu faturalar (yalnız yansıtma
   * kalemli olanlar dahil) kalıcı listelenir ve buradan iptal edilir. Şirket, müşteri, durum,
   * fatura tarihi süzgeci; iş yeri kapsamı serviste; tutarlar {@code FINANCIAL_VIEW} yoksa boş.
   */
  @GetMapping("/freight-invoices")
  @PreAuthorize(INVOICE)
  PageResponse<InvoiceResponse> list(
      @RequestParam(required = false) InvoiceKind kind,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID accountId,
      @RequestParam(required = false) InvoiceStatus status,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      Pageable pageable) {
    return PageResponse.from(
        bulk.list(kind, companyId, accountId, status, from, to, pageable),
        invoice -> ShipmentController.masked(mapper.toResponse(invoice)));
  }

  /** Tek fatura: sefer başına bir kalem + yansıtma kalemleri; cariye tek borç. */
  @PostMapping("/freight-invoices/bulk")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(INVOICE)
  InvoiceResponse issue(@Valid @RequestBody BulkInvoiceRequest request) {
    // P3 K7: risk limiti aşılsa da fatura kesilir; yanıtta uyarı, onay kutusunda RISK_LIMIT kaydı.
    ShipmentRiskGate.Guarded<FreightInvoice> issued = risk.issueBulk(request);
    return ShipmentController.masked(
        mapper.toResponse(issued.value()).withRiskWarning(issued.warning()));
  }
}
