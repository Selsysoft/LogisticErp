package org.ece.blackrose.finance.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.finance.domain.ApprovalTypes.ApprovalSource;

/**
 * Onay kutusundaki talebin ödeme izi (P6-B5): kaynaktan türetilemeyen ilk onaycı (ikinci onay
 * düzeyi), onaylayan, talimat (alıcı IBAN şifreli + maskeli), ödeyen ve settlement. Dekont dosyası
 * {@code stored_file} içinde sahip türü {@code PAYMENT_EVIDENCE} ile durur. Kaynak başına tek
 * satır.
 */
@Entity
@Table(name = "payment_evidence")
public class PaymentEvidence extends AuditableEntity {

  @Id private UUID id;

  @Enumerated(EnumType.STRING)
  private ApprovalSource sourceType;

  private UUID sourceId;
  private UUID companyId;
  private UUID branchId;
  private UUID firstApprovedBy;
  private Instant firstApprovedAt;
  private UUID approvedBy;
  private Instant approvedAt;
  private UUID instructedBy;
  private Instant instructedAt;
  private boolean instructionSelf;
  private String instructionIbanEnc;
  private String instructionIbanMasked;
  private String instructionHolder;
  private String instructionNote;
  private UUID paidBy;
  private Instant paidAt;
  private UUID settlementId;
  private int payCount;

  @Version private Long version;

  protected PaymentEvidence() {}

  public PaymentEvidence(ApprovalSource sourceType, UUID sourceId, UUID companyId, UUID branchId) {
    this.id = UUID.randomUUID();
    this.sourceType = sourceType;
    this.sourceId = sourceId;
    this.companyId = companyId;
    this.branchId = branchId;
  }

  public void firstApproval(UUID user, Instant at) {
    this.firstApprovedBy = user;
    this.firstApprovedAt = at;
  }

  public void approved(UUID user, Instant at) {
    this.approvedBy = user;
    this.approvedAt = at;
  }

  public void instruct(
      UUID user,
      Instant at,
      boolean self,
      String ibanEnc,
      String ibanMasked,
      String holder,
      String note) {
    this.instructedBy = user;
    this.instructedAt = at;
    this.instructionSelf = self;
    this.instructionIbanEnc = ibanEnc;
    this.instructionIbanMasked = ibanMasked;
    this.instructionHolder = holder;
    this.instructionNote = note;
  }

  /** Settlement idempotency anahtarı için sıradaki deneme (ters kayıttan sonra yeni anahtar). */
  public int nextPayAttempt() {
    payCount++;
    return payCount;
  }

  public void paid(UUID user, Instant at, UUID settlement) {
    this.paidBy = user;
    this.paidAt = at;
    this.settlementId = settlement;
  }

  /** Ödemenin settlement'ı ters çevrildi: ödeme izi silinir, talep yeniden ödenebilir. */
  public void paymentReversed() {
    this.paidBy = null;
    this.paidAt = null;
    this.settlementId = null;
  }

  public UUID getId() {
    return id;
  }

  public ApprovalSource getSourceType() {
    return sourceType;
  }

  public UUID getSourceId() {
    return sourceId;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public UUID getBranchId() {
    return branchId;
  }

  public UUID getFirstApprovedBy() {
    return firstApprovedBy;
  }

  public UUID getApprovedBy() {
    return approvedBy;
  }

  public Instant getApprovedAt() {
    return approvedAt;
  }

  public Instant getInstructedAt() {
    return instructedAt;
  }

  public boolean isInstructionSelf() {
    return instructionSelf;
  }

  public String getInstructionIbanMasked() {
    return instructionIbanMasked;
  }

  public String getInstructionHolder() {
    return instructionHolder;
  }

  /** Şifreli alıcı IBAN'ı; düz değer yalnız talimat dosyasında açılır (DA 13.4). */
  public String getInstructionIbanEnc() {
    return instructionIbanEnc;
  }

  public String getInstructionNote() {
    return instructionNote;
  }

  public UUID getPaidBy() {
    return paidBy;
  }

  public Instant getPaidAt() {
    return paidAt;
  }

  public UUID getSettlementId() {
    return settlementId;
  }
}
