package org.ece.blackrose.personnel.payroll;

/** Maaş tahakkuku ve ödemesi türleri (P8-B2). */
public final class PayrollTypes {

  private PayrollTypes() {}

  /** Maaş parçası: Ana ödeme (resmi aylık net) ve Ek ödeme (elden aylık net). */
  public enum SalaryPart {
    OFFICIAL("Ana ödeme"),
    CASH("Ek ödeme");

    private final String label;

    SalaryPart(String label) {
      this.label = label;
    }

    public String label() {
      return label;
    }
  }

  /** Tahakkuk satırı: etkin ya da tutar değişimiyle yerine yenisi yazılmış. */
  public enum AccrualStatus {
    ACTIVE,
    REPLACED
  }

  /** Ödeme: kayıtlı ya da settlement'ı ters çevrilmiş. */
  public enum SalaryPaymentStatus {
    POSTED,
    REVERSED
  }

  /**
   * Ödeme satırı. Kesinti ve devreden borç cari BORÇ, prim cari ALACAK yazar; avans ve borç mahsubu
   * yalnız eşleşme kaydıdır (defter satırı yok).
   */
  public enum LineKind {
    LEAVE_DEDUCTION,
    DEDUCTION_CARRY,
    ADVANCE_OFFSET,
    DEBT_OFFSET,
    BONUS
  }

  /** Parça durumu. */
  public enum PartStatus {
    NOT_ACCRUED,
    OPEN,
    PAID
  }

  /** Personel + dönem durumu ("resmi ödendi, elden kaldı" = {@link #OFFICIAL_PAID}). */
  public enum PayrollStatus {
    NOT_ACCRUED,
    ACCRUED,
    OFFICIAL_PAID,
    CASH_PAID,
    PAID
  }
}
