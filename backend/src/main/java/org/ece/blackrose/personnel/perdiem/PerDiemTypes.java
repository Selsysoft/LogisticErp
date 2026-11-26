package org.ece.blackrose.personnel.perdiem;

/** Harcırah tarifesi ve hak edişinin sabitleri (P8-B3, 9.2). */
public final class PerDiemTypes {

  private PerDiemTypes() {}

  /** Tarife türü: gün başı (tutar × gün) ya da sefer başı (sabit tutar). */
  public enum TariffKind {
    DAILY,
    TRIP
  }

  /** Kapsam: çıkış ve varış ülkesi farklıysa yurt dışı. */
  public enum TariffScope {
    DOMESTIC,
    ABROAD
  }

  /** Hak ediş durumu; ters kayıtlı hak edişin yerine yenisi onaylanabilir. */
  public enum PerDiemStatus {
    APPROVED,
    PAID,
    REVERSED
  }
}
