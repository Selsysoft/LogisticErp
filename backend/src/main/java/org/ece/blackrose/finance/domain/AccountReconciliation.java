package org.ece.blackrose.finance.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;

/**
 * Cari mutabakat formu (P3 K8, DA 11.11): şirket bazlı, para birimi başına bir kayıt. {@code
 * balance} belgenin düzenlendiği andaki dondurulmuş anlık görüntüdür (karşı tarafa giden tutar
 * sonradan değişmez); defter bakiyesi yine her zaman defterden hesaplanır. Pozitif tutar borç (cari
 * bize borçlu), negatif alacak bakiyesidir.
 */
@Entity
@Table(name = "account_reconciliation")
public class AccountReconciliation extends AuditableEntity {

  /** Mutabakat durumu: taslak, gönderildi, mutabık, mutabık değil. */
  public enum Status {
    DRAFT,
    SENT,
    AGREED,
    DISAGREED
  }

  @Id private UUID id;
  private UUID accountId;
  private UUID companyId;
  private LocalDate asOfDate;
  private String currency;
  private BigDecimal balance;

  @Enumerated(EnumType.STRING)
  private Status status;

  private Instant sentAt;
  private String sentTo;
  private String responseNote;
  private Instant respondedAt;
  private UUID respondedBy;

  @Version private Long version;

  protected AccountReconciliation() {}

  public AccountReconciliation(
      UUID accountId, UUID companyId, LocalDate asOfDate, String currency, BigDecimal balance) {
    this.id = UUID.randomUUID();
    this.accountId = accountId;
    this.companyId = companyId;
    this.asOfDate = asOfDate;
    this.currency = currency;
    this.balance = balance;
    this.status = Status.DRAFT;
  }

  public void markSent(String email, Instant at) {
    this.status = Status.SENT;
    this.sentTo = email;
    this.sentAt = at;
  }

  public void answer(Status answer, String note, UUID by, Instant at) {
    this.status = answer;
    this.responseNote = note;
    this.respondedBy = by;
    this.respondedAt = at;
  }

  public UUID getId() {
    return id;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public LocalDate getAsOfDate() {
    return asOfDate;
  }

  public String getCurrency() {
    return currency;
  }

  public BigDecimal getBalance() {
    return balance;
  }

  public Status getStatus() {
    return status;
  }

  public Instant getSentAt() {
    return sentAt;
  }

  public String getSentTo() {
    return sentTo;
  }

  public String getResponseNote() {
    return responseNote;
  }

  public Instant getRespondedAt() {
    return respondedAt;
  }

  public UUID getRespondedBy() {
    return respondedBy;
  }
}
