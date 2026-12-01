package org.ece.blackrose.finance.domain;

/** Birleşik onay kutusunun (P6-B5, DA 11.1) türleri. */
public final class ApprovalTypes {

  private ApprovalTypes() {}

  /**
   * Kutudaki talebin kaynağı; işlem bu kaynağın kendi servisine gider. {@code RISK_LIMIT} (P3 K7,
   * DA 11.7/11.33): risk limitini aşan sefer ya da faturanın yönetici onayı; ödenmez, talimat
   * almaz.
   */
  public enum ApprovalSource {
    ADVANCE_REQUEST,
    DRIVER_EXPENSE,
    PAYMENT_REQUEST,
    RISK_LIMIT
  }

  /** Risk limiti onayının kaynağı (işlem engellenmez; kayıt sonradan onaylanır/reddedilir). */
  public enum RiskSubject {
    SHIPMENT,
    FREIGHT_INVOICE
  }

  /** Limitin kapsamı: carinin tüm şirketlerdeki toplamı ya da tek şirketin bakiyesi. */
  public enum RiskScope {
    TOTAL,
    COMPANY
  }

  /** Risk limiti onay kaydının durumu; ret işlemi geri almaz, yalnız kayıt düşer. */
  public enum RiskApprovalStatus {
    PENDING,
    APPROVED,
    REJECTED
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
