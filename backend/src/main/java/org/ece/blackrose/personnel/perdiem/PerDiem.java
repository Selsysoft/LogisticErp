package org.ece.blackrose.personnel.perdiem;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.personnel.perdiem.PerDiemTypes.PerDiemStatus;
import org.ece.blackrose.personnel.perdiem.PerDiemTypes.TariffKind;
import org.ece.blackrose.personnel.perdiem.PerDiemTypes.TariffScope;
import org.hibernate.annotations.SQLRestriction;

/**
 * Sefer + sürücü başına onaylı harcırah hak edişi (P8-B3, V78). Onay sürücü carisine ALACAK yazar
 * (kaynak {@code PER_DIEM}/id); ödeme ve avans mahsubu aynı satırda tutulur (tek ödeme).
 */
@Entity
@Table(name = "per_diem")
@SQLRestriction("deleted = false")
public class PerDiem extends AuditableEntity {

  @Id private UUID id;
  private UUID shipmentId;
  private UUID driverId;
  private UUID accountId;
  private UUID companyId;
  private UUID branchId;
  private UUID tariffId;

  @Enumerated(EnumType.STRING)
  private TariffScope scope;

  @Enumerated(EnumType.STRING)
  private TariffKind kind;

  private int days;
  private BigDecimal suggestedAmount;
  private BigDecimal amount;
  private String currency;
  private LocalDate approvalDate;
  private BigDecimal exchangeRate;

  @Enumerated(EnumType.STRING)
  private PerDiemStatus status;

  private String note;
  private UUID fundAccountId;
  private LocalDate paymentDate;
  private BigDecimal paidAmount;
  private String paidCurrency;
  private BigDecimal crossRate;
  private UUID settlementId;
  private UUID advanceRequestId;
  private BigDecimal offsetAmount;
  private int payAttempt;

  protected PerDiem() {}

  /** Onaylı hak ediş; öneri ve tarife bilgisi iz için saklanır. */
  @SuppressWarnings("java:S107")
  PerDiem(
      UUID shipmentId,
      UUID driverId,
      UUID accountId,
      UUID companyId,
      UUID branchId,
      PerDiemService.Suggestion suggestion,
      BigDecimal amount,
      String currency,
      LocalDate approvalDate,
      BigDecimal exchangeRate,
      String note) {
    this.id = UUID.randomUUID();
    this.shipmentId = shipmentId;
    this.driverId = driverId;
    this.accountId = accountId;
    this.companyId = companyId;
    this.branchId = branchId;
    this.tariffId = suggestion.tariff() == null ? null : suggestion.tariff().getId();
    this.kind = suggestion.tariff() == null ? null : suggestion.tariff().getKind();
    this.scope = suggestion.scope();
    this.days = suggestion.days();
    this.suggestedAmount = suggestion.amount();
    this.amount = amount;
    this.currency = currency;
    this.approvalDate = approvalDate;
    this.exchangeRate = exchangeRate;
    this.status = PerDiemStatus.APPROVED;
    this.note = note;
  }

  /** Ödeme: kasa/banka tutarı (çapraz kurla) ve isteğe bağlı avans mahsubu (eşleşme kaydı). */
  @SuppressWarnings("java:S107")
  void markPaid(
      UUID fundAccountId,
      LocalDate paymentDate,
      BigDecimal paidAmount,
      String paidCurrency,
      BigDecimal crossRate,
      UUID settlementId,
      UUID advanceRequestId,
      BigDecimal offsetAmount) {
    this.fundAccountId = fundAccountId;
    this.paymentDate = paymentDate;
    this.paidAmount = paidAmount;
    this.paidCurrency = paidCurrency;
    this.crossRate = crossRate;
    this.settlementId = settlementId;
    this.advanceRequestId = advanceRequestId;
    this.offsetAmount = offsetAmount;
    this.status = PerDiemStatus.PAID;
  }

  /** Ödemenin settlement'ı ters çevrildi: hak ediş yeniden ödenebilir, mahsup serbest kalır. */
  void reopen() {
    markPaid(null, null, null, null, null, null, null, null);
    this.status = PerDiemStatus.APPROVED;
  }

  /**
   * Yeni ödeme denemesi: settlement anahtarı {@code pdiem:<id>:<n>} her denemede yenidir; ters
   * çevrilmiş ödemenin anahtarı yeniden ödemede eski (iptal) kaydı döndürmez.
   */
  int nextPayAttempt() {
    payAttempt++;
    return payAttempt;
  }

  void reversed() {
    this.status = PerDiemStatus.REVERSED;
  }

  public UUID getId() {
    return id;
  }

  public UUID getShipmentId() {
    return shipmentId;
  }

  public UUID getDriverId() {
    return driverId;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public UUID getBranchId() {
    return branchId;
  }

  public UUID getTariffId() {
    return tariffId;
  }

  public TariffScope getScope() {
    return scope;
  }

  public TariffKind getKind() {
    return kind;
  }

  public int getDays() {
    return days;
  }

  public BigDecimal getSuggestedAmount() {
    return suggestedAmount;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public String getCurrency() {
    return currency;
  }

  public LocalDate getApprovalDate() {
    return approvalDate;
  }

  public BigDecimal getExchangeRate() {
    return exchangeRate;
  }

  public PerDiemStatus getStatus() {
    return status;
  }

  public String getNote() {
    return note;
  }

  public UUID getFundAccountId() {
    return fundAccountId;
  }

  public LocalDate getPaymentDate() {
    return paymentDate;
  }

  public BigDecimal getPaidAmount() {
    return paidAmount;
  }

  public String getPaidCurrency() {
    return paidCurrency;
  }

  public BigDecimal getCrossRate() {
    return crossRate;
  }

  public UUID getSettlementId() {
    return settlementId;
  }

  public UUID getAdvanceRequestId() {
    return advanceRequestId;
  }

  public BigDecimal getOffsetAmount() {
    return offsetAmount;
  }
}
