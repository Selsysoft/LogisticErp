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
    T1("Sınır geçiş ücreti (T1)"),
    OTHER("Diğer hak ediş");

    private final String label;

    EntitlementKind(String label) {
      this.label = label;
    }

    public String label() {
      return label;
    }
  }

  /** Tanımın kaynağı (DA-20b P1, V103): elle ya da aracın poliçe kaydından (salt okunur). */
  public enum FixedCostSource {
    MANUAL,
    POLICY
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

  /**
   * Sabit giderin tura dağıtımı (K12b, V100; 14 §7): TOUR_MONTHLY her tura bir aylık pay (müşteri
   * yöntemi, varsayılan); DAILY_PRORATA yıllık karşılık ÷ 365 × tur günü (önceki turla arası {@code
   * restGapDays}'ten kısaysa dinlenme günleri tura eklenir).
   */
  public enum FixedCostAllocation {
    TOUR_MONTHLY,
    DAILY_PRORATA
  }

  /** Tanım tutarının dönemi: tur payı YEAR → /12, MONTH → aynen, TOUR → aynen. */
  public enum FixedCostPeriod {
    YEAR,
    MONTH,
    TOUR
  }
}
