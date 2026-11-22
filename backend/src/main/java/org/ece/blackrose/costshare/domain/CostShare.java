package org.ece.blackrose.costshare.domain;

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
import org.ece.blackrose.costshare.domain.CostShareTypes.Basis;
import org.ece.blackrose.costshare.domain.CostShareTypes.CarrierMode;
import org.ece.blackrose.costshare.domain.CostShareTypes.Party;
import org.ece.blackrose.costshare.domain.CostShareTypes.SourceType;
import org.ece.blackrose.costshare.domain.CostShareTypes.Status;
import org.hibernate.annotations.SQLRestriction;

/**
 * Masrafın bir payı (P4b-B4). Bir kaynağın geçerli (REVERSED olmayan) payları toplamı masrafa eşit
 * tam takımdır. Pay değişmez: değişiklik eskisini REVERSED yapar ({@code replacedById}) ve yenisini
 * açar. Cari etkisi kaynağı bu satır ({@code COST_SHARE}) ya da yansıtma faturasıdır; bakiye
 * saklanmaz.
 */
@Entity
@Table(name = "cost_share")
@SQLRestriction("deleted = false")
public class CostShare extends AuditableEntity {

  @Id private UUID id;
  private UUID companyId;
  private UUID branchId;

  @Enumerated(EnumType.STRING)
  private SourceType sourceType;

  private UUID sourceId;

  @Enumerated(EnumType.STRING)
  private Party party;

  private UUID accountId;

  @Enumerated(EnumType.STRING)
  private Basis basis;

  private BigDecimal percent;
  private BigDecimal amount;
  private String currency;
  private BigDecimal tlAmount;

  @Enumerated(EnumType.STRING)
  private CarrierMode carrierMode;

  @Enumerated(EnumType.STRING)
  private Status status;

  private UUID accountDocumentId;
  private UUID offsetCostId;
  private UUID replacedById;
  private LocalDate shareDate;
  private LocalDate reversedOn;

  protected CostShare() {}

  @SuppressWarnings("java:S107")
  public CostShare(
      UUID companyId,
      UUID branchId,
      SourceType sourceType,
      UUID sourceId,
      Party party,
      UUID accountId,
      BigDecimal percent,
      Money money,
      BigDecimal tlAmount,
      CarrierMode carrierMode,
      UUID offsetCostId,
      LocalDate shareDate) {
    this.id = UUID.randomUUID();
    this.companyId = companyId;
    this.branchId = branchId;
    this.sourceType = sourceType;
    this.sourceId = sourceId;
    this.party = party;
    this.accountId = accountId;
    this.basis = percent == null ? Basis.AMOUNT : Basis.PERCENT;
    this.percent = percent;
    this.amount = money.amount();
    this.currency = money.currency();
    this.tlAmount = tlAmount;
    this.carrierMode = carrierMode;
    this.offsetCostId = offsetCostId;
    this.shareDate = shareDate;
    this.status = Status.OPEN;
  }

  public void markPosted() {
    status = Status.POSTED;
  }

  public void markInvoiced(UUID documentId) {
    status = Status.INVOICED;
    accountDocumentId = documentId;
  }

  /** Yansıtma ya da navlun faturası iptal edildi: pay yeniden faturalanabilir. */
  public void reopen() {
    status = Status.OPEN;
    accountDocumentId = null;
  }

  public void reverse(LocalDate on, UUID replacedBy) {
    status = Status.REVERSED;
    reversedOn = on;
    replacedById = replacedBy;
  }

  public boolean isActive() {
    return status != Status.REVERSED;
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

  public SourceType getSourceType() {
    return sourceType;
  }

  public UUID getSourceId() {
    return sourceId;
  }

  public Party getParty() {
    return party;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public Basis getBasis() {
    return basis;
  }

  public BigDecimal getPercent() {
    return percent;
  }

  public BigDecimal getTlAmount() {
    return tlAmount;
  }

  public CarrierMode getCarrierMode() {
    return carrierMode;
  }

  public Status getStatus() {
    return status;
  }

  public UUID getAccountDocumentId() {
    return accountDocumentId;
  }

  public UUID getOffsetCostId() {
    return offsetCostId;
  }

  public UUID getReplacedById() {
    return replacedById;
  }

  public LocalDate getShareDate() {
    return shareDate;
  }

  public LocalDate getReversedOn() {
    return reversedOn;
  }
}
