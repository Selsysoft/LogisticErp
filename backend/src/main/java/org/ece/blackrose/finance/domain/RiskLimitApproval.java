package org.ece.blackrose.finance.domain;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.finance.domain.ApprovalTypes.RiskApprovalStatus;
import org.ece.blackrose.finance.domain.ApprovalTypes.RiskScope;
import org.ece.blackrose.finance.domain.ApprovalTypes.RiskSubject;

/**
 * Risk limitini aşan sefer ya da faturanın yönetici onay kaydı (P3 K7, DA 11.7/11.33). İşlem
 * engellenmez; kayıt onay kutusunda {@code RISK_LIMIT} türüyle görünür. Tutarlar açılış anındaki
 * özetin izidir (limit para biriminde); kaynak başına tek kayıt.
 */
@Entity
@Table(name = "risk_limit_approval")
public class RiskLimitApproval extends AuditableEntity {

  @Id private UUID id;

  @Enumerated(EnumType.STRING)
  private RiskSubject sourceType;

  private UUID sourceId;
  private String referenceNo;
  private UUID accountId;
  private UUID companyId;
  private UUID branchId;

  @Enumerated(EnumType.STRING)
  private RiskScope scope;

  private String currency;
  private BigDecimal limitAmount;
  private BigDecimal balanceAmount;
  private BigDecimal projectedAmount;
  private BigDecimal excessAmount;
  private BigDecimal operationAmount;
  private String operationCurrency;
  private String description;

  @Enumerated(EnumType.STRING)
  private RiskApprovalStatus status;

  private UUID requestedBy;
  private Instant requestedAt;
  private UUID decidedBy;
  private Instant decidedAt;
  private String decisionNote;

  @Version private Long version;

  protected RiskLimitApproval() {}

  /** Kaynak, cari ve iş yeri. */
  @Schema(name = "RiskLimitApprovalSource")
  public record Source(
      RiskSubject type,
      UUID id,
      String referenceNo,
      UUID accountId,
      UUID companyId,
      UUID branchId) {}

  /** Aşan kapsamın özeti (limit para biriminde) ve işlemin kendi tutarı. */
  @Schema(name = "RiskLimitBreach")
  public record Breach(
      RiskScope scope,
      String currency,
      BigDecimal limit,
      BigDecimal balance,
      BigDecimal projected,
      BigDecimal excess,
      BigDecimal operationAmount,
      String operationCurrency,
      String description) {}

  public RiskLimitApproval(Source source, Breach breach, UUID requestedBy, Instant requestedAt) {
    this.id = UUID.randomUUID();
    this.sourceType = source.type();
    this.sourceId = source.id();
    this.referenceNo = source.referenceNo();
    this.accountId = source.accountId();
    this.companyId = source.companyId();
    this.branchId = source.branchId();
    this.scope = breach.scope();
    this.currency = breach.currency();
    this.limitAmount = breach.limit();
    this.balanceAmount = breach.balance();
    this.projectedAmount = breach.projected();
    this.excessAmount = breach.excess();
    this.operationAmount = breach.operationAmount();
    this.operationCurrency = breach.operationCurrency();
    this.description = breach.description();
    this.status = RiskApprovalStatus.PENDING;
    this.requestedBy = requestedBy;
    this.requestedAt = requestedAt;
  }

  /** Onay ya da ret; ret gerekçesi zorunludur (serviste denetlenir). */
  public void decide(boolean approved, UUID user, Instant at, String note) {
    this.status = approved ? RiskApprovalStatus.APPROVED : RiskApprovalStatus.REJECTED;
    this.decidedBy = user;
    this.decidedAt = at;
    this.decisionNote = note;
  }

  public UUID getId() {
    return id;
  }

  public RiskSubject getSourceType() {
    return sourceType;
  }

  public UUID getSourceId() {
    return sourceId;
  }

  public String getReferenceNo() {
    return referenceNo;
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

  public RiskScope getScope() {
    return scope;
  }

  public String getCurrency() {
    return currency;
  }

  public BigDecimal getLimitAmount() {
    return limitAmount;
  }

  public BigDecimal getBalanceAmount() {
    return balanceAmount;
  }

  public BigDecimal getProjectedAmount() {
    return projectedAmount;
  }

  public BigDecimal getExcessAmount() {
    return excessAmount;
  }

  public BigDecimal getOperationAmount() {
    return operationAmount;
  }

  public String getOperationCurrency() {
    return operationCurrency;
  }

  public String getDescription() {
    return description;
  }

  public RiskApprovalStatus getStatus() {
    return status;
  }

  public UUID getRequestedBy() {
    return requestedBy;
  }

  public Instant getRequestedAt() {
    return requestedAt;
  }

  public UUID getDecidedBy() {
    return decidedBy;
  }

  public Instant getDecidedAt() {
    return decidedAt;
  }

  public String getDecisionNote() {
    return decisionNote;
  }
}
