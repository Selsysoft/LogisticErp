package org.ece.blackrose.personnel.installment;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;

/**
 * Taksitli avansın bir taksiti (K9, 9.19). Defter karşılığı yoktur; yalnız mahsup sırasını ve
 * dönemini belirler. {@code settled}: plan değişikliğinde o ana dek mahsup edilmiş kısmı taşıyan
 * satır (etkin satırların toplamı her zaman avans tutarıdır).
 */
@Entity
@Table(name = "driver_advance_installment")
public class AdvanceInstallment extends AuditableEntity {

  @Id private UUID id;
  private UUID advanceRequestId;
  private int seqNo;
  private String period;
  private BigDecimal amount;
  private boolean settled;

  protected AdvanceInstallment() {}

  public AdvanceInstallment(
      UUID advanceRequestId, int seqNo, YearMonth period, BigDecimal amount, boolean settled) {
    this.id = UUID.randomUUID();
    this.advanceRequestId = advanceRequestId;
    this.seqNo = seqNo;
    this.period = period.toString();
    this.amount = amount;
    this.settled = settled;
  }

  public UUID getId() {
    return id;
  }

  public UUID getAdvanceRequestId() {
    return advanceRequestId;
  }

  public int getSeqNo() {
    return seqNo;
  }

  public YearMonth getPeriod() {
    return YearMonth.parse(period);
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public boolean isSettled() {
    return settled;
  }
}
