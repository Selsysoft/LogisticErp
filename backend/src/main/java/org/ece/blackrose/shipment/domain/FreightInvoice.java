package org.ece.blackrose.shipment.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.shipment.domain.ShipmentTypes.InvoiceKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.InvoiceStatus;

/** Navlun faturası. Kesildiği an müşteri carisine BORÇ yazılır; bu gelirin tek kayıt noktasıdır. */
@Entity
@Table(name = "freight_invoice")
public class FreightInvoice extends AuditableEntity {

  @Id private UUID id;
  private String number;
  private UUID shipmentId;
  private UUID accountId;
  private UUID branchId;
  private UUID companyId;
  private LocalDate invoiceDate;
  private LocalDate dueDate;
  private String currency;
  private BigDecimal netAmount;
  private BigDecimal vatAmount;
  private BigDecimal withholdingAmount;
  private BigDecimal totalAmount;
  private BigDecimal netTl;

  @Enumerated(EnumType.STRING)
  private InvoiceStatus status;

  @Enumerated(EnumType.STRING)
  private InvoiceKind kind = InvoiceKind.FREIGHT;

  protected FreightInvoice() {}

  public FreightInvoice(
      String number,
      Shipment shipment,
      UUID companyId,
      LocalDate invoiceDate,
      LocalDate dueDate,
      BigDecimal netTl) {
    this.id = UUID.randomUUID();
    this.number = number;
    this.shipmentId = shipment.getId();
    this.accountId = shipment.getAccountId();
    this.branchId = shipment.getBranchId();
    this.companyId = companyId;
    this.invoiceDate = invoiceDate;
    this.dueDate = dueDate;
    this.currency = shipment.getTotal().currency();
    this.netAmount = shipment.getNet().amount();
    this.vatAmount = shipment.getVat().amount();
    this.withholdingAmount = shipment.getWithholding().amount();
    this.totalAmount = shipment.getTotal().amount();
    this.netTl = netTl;
    this.status = InvoiceStatus.ISSUED;
  }

  /**
   * Açık tutarlı fatura (P4-B1a): iptal bedeli gibi sefer fiyatından gelmeyen tutarlar. Para birimi
   * seferinkidir.
   */
  public FreightInvoice(
      String number,
      Shipment shipment,
      UUID companyId,
      InvoiceKind kind,
      LocalDate invoiceDate,
      LocalDate dueDate,
      Money net,
      Money vat,
      Money withholding,
      Money total,
      BigDecimal netTl) {
    this.id = UUID.randomUUID();
    this.number = number;
    this.shipmentId = shipment.getId();
    this.accountId = shipment.getAccountId();
    this.branchId = shipment.getBranchId();
    this.companyId = companyId;
    this.kind = kind;
    this.invoiceDate = invoiceDate;
    this.dueDate = dueDate;
    this.currency = total.currency();
    this.netAmount = net.amount();
    this.vatAmount = vat.amount();
    this.withholdingAmount = withholding.amount();
    this.totalAmount = total.amount();
    this.netTl = netTl;
    this.status = InvoiceStatus.ISSUED;
  }

  /**
   * Toplu (çok seferli) fatura (P6-B1): başlık sefere bağlı değildir; seferler ve yansıtılan
   * giderler kalemdir. Numara elle girilir.
   */
  @SuppressWarnings("java:S107")
  public static FreightInvoice bulk(
      String number,
      UUID accountId,
      UUID branchId,
      UUID companyId,
      LocalDate invoiceDate,
      LocalDate dueDate,
      Money net,
      Money vat,
      Money withholding,
      Money total,
      BigDecimal netTl) {
    FreightInvoice invoice = new FreightInvoice();
    invoice.id = UUID.randomUUID();
    invoice.number = number;
    invoice.accountId = accountId;
    invoice.branchId = branchId;
    invoice.companyId = companyId;
    invoice.kind = InvoiceKind.BULK;
    invoice.invoiceDate = invoiceDate;
    invoice.dueDate = dueDate;
    invoice.currency = total.currency();
    invoice.netAmount = net.amount();
    invoice.vatAmount = vat.amount();
    invoice.withholdingAmount = withholding.amount();
    invoice.totalAmount = total.amount();
    invoice.netTl = netTl;
    invoice.status = InvoiceStatus.ISSUED;
    return invoice;
  }

  public String getCurrency() {
    return currency;
  }

  public void cancel() {
    status = InvoiceStatus.CANCELLED;
  }

  public Money getNet() {
    return new Money(netAmount, currency);
  }

  public Money getVat() {
    return new Money(vatAmount, currency);
  }

  public Money getWithholding() {
    return new Money(withholdingAmount, currency);
  }

  public Money getTotal() {
    return new Money(totalAmount, currency);
  }

  public UUID getId() {
    return id;
  }

  public String getNumber() {
    return number;
  }

  public UUID getShipmentId() {
    return shipmentId;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public UUID getBranchId() {
    return branchId;
  }

  public LocalDate getInvoiceDate() {
    return invoiceDate;
  }

  public LocalDate getDueDate() {
    return dueDate;
  }

  public BigDecimal getNetTl() {
    return netTl;
  }

  public InvoiceStatus getStatus() {
    return status;
  }

  public InvoiceKind getKind() {
    return kind;
  }

  public UUID getCompanyId() {
    return companyId;
  }
}
