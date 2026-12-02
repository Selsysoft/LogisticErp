package org.ece.blackrose.fleet.tour;

/** "Sefer Hesabı" tur kartı ve sabit gider tanımı sözlüğü (K12, V98). */
public final class TourTypes {

  private TourTypes() {}

  /** DRAFT düzenlenir; CLOSED alanları kilitli (yeniden açılabilir). */
  public enum TourStatus {
    DRAFT,
    CLOSED
  }

  /** Turun ek hak ediş satırı türü (V78 harcırahı sefer başına tek olduğu için tur satırı). */
  public enum EntitlementKind {
    TRIP_FEE("Sefer ücreti"),
    MEAL("Yemek"),
    CARNET("Karne"),
    T1("T1"),
    OTHER("Diğer hak ediş");

    private final String label;

    EntitlementKind(String label) {
      this.label = label;
    }

    public String label() {
      return label;
    }
  }

  public enum FixedCostScope {
    VEHICLE,
    DRIVER,
    TENANT
  }

  public enum FixedCostKind {
    INSURANCE_KASKO,
    DRIVER_INSURANCE,
    MAINTENANCE_SHARE,
    TOLL_TAX_INSPECTION,
    DEPRECIATION,
    DRIVER_WAGE,
    OTHER
  }

  /** Tanım tutarının dönemi: tur payı YEAR → /12, MONTH → aynen, TOUR → aynen. */
  public enum FixedCostPeriod {
    YEAR,
    MONTH,
    TOUR
  }
}
