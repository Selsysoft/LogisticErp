package org.ece.blackrose.shipment.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ChargeKind;
import org.hibernate.annotations.SQLRestriction;

/**
 * Navlun faturasının ek kalemi: müşteriye yansıtılan sefer gideri (DA-1 1.40, P4-B2b). Tutarlar
 * fatura başlığına dahildir; cariye ayrıca yazılmaz. Fatura iptalinde silinir, gider yeniden
 * faturalanabilir (bir gider aynı anda tek geçerli kalemde).
 */
@Entity
@Table(name = "freight_invoice_line")
@SQLRestriction("deleted = false")
public class FreightInvoiceLine extends AuditableEntity {

  @Id private UUID id;
  private UUID invoiceId;
  private UUID tripCostId;

  /** Faturalanan müşteri payı (P4b-B4); V59 öncesi iptal edilmiş kalemlerde boş. */
  private UUID costShareId;

  private String description;
  private String currency;
  private BigDecimal netAmount;
  private BigDecimal vatAmount;
  private BigDecimal withholdingAmount;
  private BigDecimal totalAmount;

  /** Toplu faturadaki seferin navlun kalemi (P6-B1, V64); yansıtılan gider kaleminde boş. */
  private UUID shipmentId;

  /** Toplu faturada kalemin TL neti (sefer kârlılığı); tek seferli faturada başlıktadır (boş). */
  private BigDecimal netTl;

  /** Seferin ek alacağı kalemi (P9-B2, V80): bekleme ya da durak masrafı; diğer kalemlerde boş. */
  @Enumerated(EnumType.STRING)
  private ChargeKind chargeKind;

  private UUID chargeShipmentId;

  /** Durak masrafı kaleminin durağı. */
  private UUID stopId;

  protected FreightInvoiceLine() {}

  public FreightInvoiceLine(
      UUID invoiceId,
      UUID tripCostId,
      UUID costShareId,
      String description,
      Money net,
      Money vat,
      Money withholding,
      Money total) {
    this.id = UUID.randomUUID();
    this.invoiceId = invoiceId;
    this.tripCostId = tripCostId;
    this.costShareId = costShareId;
    this.description = description;
    this.currency = total.currency();
    this.netAmount = net.amount();
    this.vatAmount = vat.amount();
    this.withholdingAmount = withholding.amount();
    this.totalAmount = total.amount();
  }

  /** Toplu faturada seferin navlun kalemi (P6-B1). */
  public static FreightInvoiceLine shipmentLine(
      UUID invoiceId,
      UUID shipmentId,
      String description,
      Money net,
      Money vat,
      Money withholding,
      Money total,
      BigDecimal netTl) {
    FreightInvoiceLine line =
        new FreightInvoiceLine(invoiceId, null, null, description, net, vat, withholding, total);
    line.shipmentId = shipmentId;
    line.netTl = netTl;
    return line;
  }

  /**
   * Seferin ek alacağı kalemi (P9-B2): bekleme ya da durak masrafı. {@code netTl} toplu faturada
   * dolu (sefer kârlılığı), tek seferli faturada boştur (başlıkta).
   */
  public static FreightInvoiceLine chargeLine(
      UUID invoiceId,
      UUID shipmentId,
      ChargeKind kind,
      UUID stopId,
      String description,
      Money net,
      Money vat,
      Money withholding,
      Money total,
      BigDecimal netTl) {
    FreightInvoiceLine line =
        new FreightInvoiceLine(invoiceId, null, null, description, net, vat, withholding, total);
    line.chargeKind = kind;
    line.chargeShipmentId = shipmentId;
    line.stopId = stopId;
    line.netTl = netTl;
    return line;
  }

  public ChargeKind getChargeKind() {
    return chargeKind;
  }

  public UUID getChargeShipmentId() {
    return chargeShipmentId;
  }

  public UUID getStopId() {
    return stopId;
  }

  /** Toplu faturada yansıtılan gider kalemi; TL neti sefer kârlılığında sayılır (P6-B1). */
  public FreightInvoiceLine withNetTl(BigDecimal value) {
    this.netTl = value;
    return this;
  }

  public UUID getShipmentId() {
    return shipmentId;
  }

  public BigDecimal getNetTl() {
    return netTl;
  }

  public UUID getId() {
    return id;
  }

  public UUID getInvoiceId() {
    return invoiceId;
  }

  public UUID getTripCostId() {
    return tripCostId;
  }

  public UUID getCostShareId() {
    return costShareId;
  }

  public String getDescription() {
    return description;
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
}
