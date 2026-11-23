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
import org.hibernate.annotations.SQLRestriction;

/**
 * Taşerona etap için verilen yakıt ya da nakit avansı (P6-B8, 11.19). Nakit avansın cari ve fon
 * hareketi ödeme kaydındadır ({@code settlementId}); yakıt avansında taşeron carisi borç, istasyon
 * carisi alacak yazılır (kaynak bu satır). Hakediş cariye yazılınca avans mahsup edilir ({@code
 * OFFSET}); gider iptal edilirse yeniden açılır. Silinmez, ters kaydı {@code REVERSED}'dir.
 */
@Entity
@Table(name = "subcontract_advance")
@SQLRestriction("deleted = false")
public class SubcontractAdvance extends AuditableEntity {

  /** Avans türü: istasyondan yakıt ya da fondan nakit. */
  public enum Kind {
    FUEL,
    CASH
  }

  /** Açık (mahsup bekliyor), hakedişe mahsup edildi, ters çevrildi. */
  public enum Status {
    OPEN,
    OFFSET,
    REVERSED
  }

  @Id private UUID id;
  private UUID companyId;
  private UUID branchId;
  private UUID shipmentId;
  private UUID legId;
  private UUID carrierAccountId;

  @Enumerated(EnumType.STRING)
  private Kind kind;

  private BigDecimal amount;
  private String currency;
  private BigDecimal exchangeRate;
  private UUID fundAccountId;
  private UUID stationAccountId;
  private UUID settlementId;
  private LocalDate advanceDate;
  private String description;

  @Enumerated(EnumType.STRING)
  private Status status;

  private UUID offsetCostId;
  private LocalDate offsetOn;
  private LocalDate reversedOn;
  private String reverseReason;
  private String idempotencyKey;

  protected SubcontractAdvance() {}

  /** Yeni avansın değerleri (yalnız kurucuya taşınır). */
  public record Values(
      UUID companyId,
      UUID branchId,
      UUID shipmentId,
      UUID legId,
      UUID carrierAccountId,
      Kind kind,
      Money money,
      BigDecimal exchangeRate,
      UUID fundAccountId,
      UUID stationAccountId,
      LocalDate advanceDate,
      String description,
      String idempotencyKey) {}

  public SubcontractAdvance(Values v) {
    this.id = UUID.randomUUID();
    this.companyId = v.companyId();
    this.branchId = v.branchId();
    this.shipmentId = v.shipmentId();
    this.legId = v.legId();
    this.carrierAccountId = v.carrierAccountId();
    this.kind = v.kind();
    this.amount = v.money().amount();
    this.currency = v.money().currency();
    this.exchangeRate = v.exchangeRate();
    this.fundAccountId = v.fundAccountId();
    this.stationAccountId = v.stationAccountId();
    this.advanceDate = v.advanceDate();
    this.description = v.description();
    this.idempotencyKey = v.idempotencyKey();
    this.status = Status.OPEN;
  }

  public void paidWith(UUID settlementId) {
    this.settlementId = settlementId;
  }

  /** Hakedişe (taşeron giderine) mahsup edildi. */
  public void offset(UUID costId, LocalDate on) {
    status = Status.OFFSET;
    offsetCostId = costId;
    offsetOn = on;
  }

  /** Hakediş iptal edildi: avans yeniden açıkta. */
  public void reopen() {
    status = Status.OPEN;
    offsetCostId = null;
    offsetOn = null;
  }

  public void reverse(LocalDate on, String reason) {
    status = Status.REVERSED;
    reversedOn = on;
    reverseReason = reason;
    offsetCostId = null;
    offsetOn = null;
  }

  public Money getMoney() {
    return new Money(amount, currency);
  }

  public UUID getId() {
    return id;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public UUID getBranchId() {
    return branchId;
  }

  public UUID getShipmentId() {
    return shipmentId;
  }

  public UUID getLegId() {
    return legId;
  }

  public UUID getCarrierAccountId() {
    return carrierAccountId;
  }

  public Kind getKind() {
    return kind;
  }

  public BigDecimal getExchangeRate() {
    return exchangeRate;
  }

  public UUID getFundAccountId() {
    return fundAccountId;
  }

  public UUID getStationAccountId() {
    return stationAccountId;
  }

  public UUID getSettlementId() {
    return settlementId;
  }

  public LocalDate getAdvanceDate() {
    return advanceDate;
  }

  public String getDescription() {
    return description;
  }

  public Status getStatus() {
    return status;
  }

  public UUID getOffsetCostId() {
    return offsetCostId;
  }

  public LocalDate getOffsetOn() {
    return offsetOn;
  }

  public LocalDate getReversedOn() {
    return reversedOn;
  }

  public String getReverseReason() {
    return reverseReason;
  }

  public String getIdempotencyKey() {
    return idempotencyKey;
  }
}
