package org.ece.blackrose.finance.domain;

/** Birleşik onay kutusunun (P6-B5, DA 11.1) türleri. */
public final class ApprovalTypes {

  private ApprovalTypes() {}

  /** Kutudaki talebin kaynağı; işlem bu kaynağın kendi servisine gider. */
  public enum ApprovalSource {
    ADVANCE_REQUEST,
    DRIVER_EXPENSE,
    PAYMENT_REQUEST
  }

  /**
   * ZTO PaymentApproval durum adları: Beklemede → Onay Bekliyor → Onaylandı → Talimat Verildi →
   * Tamamlandı / Reddedildi. Kaynağın kendi durumundan türetilir; talimat ve ikinci onay {@link
   * PaymentEvidence}'tan.
   */
  public enum ApprovalStatus {
    PENDING,
    AWAITING_APPROVAL,
    APPROVED,
    INSTRUCTED,
    COMPLETED,
    REJECTED;

    /** Onay ya da ret verilebilecek durum. */
    public boolean undecided() {
      return this == PENDING || this == AWAITING_APPROVAL;
    }

    /** Ödenebilir (onaylı) durum. */
    public boolean payable() {
      return this == APPROVED || this == INSTRUCTED;
    }
  }
}
