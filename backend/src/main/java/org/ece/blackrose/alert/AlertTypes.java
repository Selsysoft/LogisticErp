package org.ece.blackrose.alert;

/** Uyarı merkezinin (Paket 15 K4) sözlüğü. Uyarı saklanmaz; canlı veriden türetilir. */
public final class AlertTypes {

  private AlertTypes() {}

  /** Uyarının kaynağı. */
  public enum AlertCategory {
    VEHICLE_DOCUMENT,
    DRIVER_DOCUMENT,
    PERSONNEL_DOCUMENT,
    MAINTENANCE,
    POLICY,
    ASSET_ITEM,
    /** DA-21c: yoldaki seferin tahmini varışı plandan 1 saatten fazla geç. */
    TRACKING
  }

  /**
   * Seviye; bildirim sırası aynı zamanda ağırlıktır (en kötü önce): eksik zorunlu belge, süresi
   * geçmiş, kritik eşikte, yaklaşan.
   */
  public enum AlertSeverity {
    MISSING,
    OVERDUE,
    CRITICAL,
    UPCOMING;

    /** Rozet sayacına giren seviye (yaklaşan girmez). */
    public boolean badge() {
      return this != UPCOMING;
    }

    public AlertSeverity worse(AlertSeverity other) {
      return other == null || ordinal() <= other.ordinal() ? this : other;
    }
  }

  /** Uyarının konusu; dorse araçtan ayrı, süreli demirbaş kalemi kendi kartıyla. */
  public enum AlertSubjectType {
    VEHICLE,
    TRAILER,
    DRIVER,
    PERSONNEL,
    ASSET
  }
}
