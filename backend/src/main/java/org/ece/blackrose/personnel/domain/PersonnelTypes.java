package org.ece.blackrose.personnel.domain;

/** Personel kartı türleri (P5-B4). */
public final class PersonnelTypes {

  private PersonnelTypes() {}

  /** Kartın durumu: çalışıyor ya da ayrıldı (ayrılış tarihi zorunlu). */
  public enum PersonnelStatus {
    ACTIVE,
    LEFT
  }
}
