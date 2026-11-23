package org.ece.blackrose.fleet.asset;

/** Demirbaş ve zimmet türleri (P7-B7, V75 {@code fleet_asset_status_ck}, {@code *_status_ck}). */
public final class AssetTypes {

  private AssetTypes() {}

  /** Demirbaş kartının durumu; kayıt silinmez, pasife alınır. */
  public enum AssetStatus {
    ACTIVE,
    PASSIVE
  }

  /**
   * Zimmetin durumu: ACTIVE açık zimmettir; kapanış iade (RETURNED), kayıp (LOST) ya da hurdadır
   * (SCRAPPED). Kayıp ve hurda adedi stoktan düşer.
   */
  public enum AssignmentStatus {
    ACTIVE("Zimmet"),
    RETURNED("İade"),
    LOST("Kayıp"),
    SCRAPPED("Hurda");

    private final String label;

    AssignmentStatus(String label) {
      this.label = label;
    }

    public String label() {
      return label;
    }

    /** Stoktan düşen kapanış mı (kayıp, hurda). */
    public boolean writesOff() {
      return this == LOST || this == SCRAPPED;
    }
  }
}
