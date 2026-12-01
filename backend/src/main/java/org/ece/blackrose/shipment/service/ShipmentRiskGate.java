package org.ece.blackrose.shipment.service;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;
import org.ece.blackrose.finance.domain.ApprovalTypes.RiskSubject;
import org.ece.blackrose.finance.service.RiskLimitService;
import org.ece.blackrose.finance.service.RiskLimitService.Operation;
import org.ece.blackrose.finance.web.RiskLimitDtos.RiskLimitSummary;
import org.ece.blackrose.shipment.domain.FreightInvoice;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.web.ShipmentDtos.BulkInvoiceRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.CreateShipmentRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.IssueInvoiceRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sefer açılışı ve fatura kesiminin risk limiti denetimi (P3 K7, DA 11.7/11.33). İşlem ve denetim
 * tek işlemdedir: limit aşılsa da işlem kaydedilir, yanıta uyarı döner ve kaynak başına tek onay
 * kaydı açılır ({@link RiskLimitService#guard}). Fatura denetiminde faturanın kendi defter satırı
 * bakiyeye girmez, tutarı ayrıca eklenir.
 */
@Service
public class ShipmentRiskGate {

  static final String LEDGER_FREIGHT_INVOICE = "FREIGHT_INVOICE";

  /** İşlemin sonucu ve (varsa) risk uyarısı. */
  @Schema(name = "ShipmentRiskGuarded")
  public record Guarded<T>(T value, RiskLimitSummary warning) {}

  private final ShipmentService shipments;
  private final TripFinanceService finance;
  private final BulkFreightInvoiceService bulk;
  private final RiskLimitService risks;

  public ShipmentRiskGate(
      ShipmentService shipments,
      TripFinanceService finance,
      BulkFreightInvoiceService bulk,
      RiskLimitService risks) {
    this.shipments = shipments;
    this.finance = finance;
    this.bulk = bulk;
    this.risks = risks;
  }

  @Transactional
  public Guarded<Shipment> create(CreateShipmentRequest request) {
    Shipment shipment = shipments.create(request);
    return new Guarded<>(
        shipment,
        risks.guard(
            new Operation(
                RiskSubject.SHIPMENT,
                shipment.getId(),
                shipment.getNumber(),
                shipment.getAccountId(),
                shipment.getBranchId(),
                shipment.getCurrency() == null ? null : shipment.getTotal(),
                null)));
  }

  @Transactional
  public Guarded<FreightInvoice> issueInvoice(UUID shipmentId, IssueInvoiceRequest request) {
    return guarded(finance.issueInvoice(shipmentId, request));
  }

  @Transactional
  public Guarded<FreightInvoice> issueBulk(BulkInvoiceRequest request) {
    return guarded(bulk.issue(request));
  }

  private Guarded<FreightInvoice> guarded(FreightInvoice invoice) {
    return new Guarded<>(
        invoice,
        risks.guard(
            new Operation(
                RiskSubject.FREIGHT_INVOICE,
                invoice.getId(),
                invoice.getNumber(),
                invoice.getAccountId(),
                invoice.getBranchId(),
                invoice.getTotal(),
                LEDGER_FREIGHT_INVOICE)));
  }
}
