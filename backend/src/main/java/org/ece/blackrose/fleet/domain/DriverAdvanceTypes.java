package org.ece.blackrose.fleet.domain;

import java.util.EnumSet;
import java.util.Set;

/** Sürücü avans talebi, sürücüye ödeme ve sürücü liste durumu türleri (P4b-B2a). */
public final class DriverAdvanceTypes {

  private DriverAdvanceTypes() {}

  /** Avansın türü: sefer avansı ya da maaştan avans. */
  public enum AdvanceKind {
    TRIP,
    SALARY
  }

  /** Talep durumu; açık durumlar {@link #OPEN}. */
  public enum AdvanceStatus {
    SUBMITTED,
    SENT_TO_FINANCE,
    APPROVED,
    PAID,
    REJECTED,
    CANCELLED;

    public static final Set<AdvanceStatus> OPEN = EnumSet.of(SUBMITTED, SENT_TO_FINANCE, APPROVED);
  }

  /** Talebin geldiği kanal (karar 9): sürücü web/PWA, ofis, telefon. */
  public enum AdvanceChannel {
    DRIVER_WEB,
    DRIVER_PWA,
    OFFICE,
    PHONE
  }

  /** Talep olay geçmişindeki eylem. */
  public enum AdvanceAction {
    SUBMITTED,
    FORWARDED,
    APPROVED,
    REJECTED,
    CANCELLED,
    PAID,
    PAYMENT_REVERSED
  }

  /** Sürücüye basit ödeme türü (karar 8; resmi/elden iki net tutar). */
  public enum DriverPaymentKind {
    SALARY_OFFICIAL("Maaş ödemesi (resmi)", "Maaş tahakkuku (resmi)"),
    SALARY_CASH("Maaş ödemesi (elden)", "Maaş tahakkuku (elden)"),
    BONUS("Prim ödemesi", "Prim tahakkuku"),
    PER_DIEM("Harcırah ödemesi", "Harcırah tahakkuku");

    private final String paymentText;
    private final String accrualText;

    DriverPaymentKind(String paymentText, String accrualText) {
      this.paymentText = paymentText;
      this.accrualText = accrualText;
    }

    public String paymentText() {
      return paymentText;
    }

    public String accrualText() {
      return accrualText;
    }
  }

  public enum DriverPaymentStatus {
    POSTED,
    REVERSED
  }

  /**
   * Sürücünün bugünkü durumu (liste): yüklenmiş/yoldaki seferi varsa ON_TRIP, {@code
   * Driver.status=ON_LEAVE} ya da bugünü kapsayan onaylı izin talebi (P4b-B2b) varsa ON_LEAVE, aksi
   * AVAILABLE. Ayrılmış (LEFT) sürücüde boş.
   */
  public enum DriverActivity {
    ON_TRIP,
    AVAILABLE,
    ON_LEAVE
  }
}
