package org.ece.blackrose.fleet.score;

/** Performans puanının konusu ve bileşenleri (P10-B6, V85 {@code performance_score_weight}). */
public final class ScoreTypes {

  private ScoreTypes() {}

  public enum ScoreSubject {
    DRIVER,
    VEHICLE
  }

  /** Bileşen; ağırlığı firma ayarıdır, verisi yoksa ağırlığı diğerlerine dağıtılır. */
  public enum ScoreComponent {
    ON_TIME(ScoreSubject.DRIVER, "Zamanında teslim"),
    TRIP_COUNT(ScoreSubject.DRIVER, "Sefer sayısı"),
    LONG_HAUL(ScoreSubject.DRIVER, "Uzun yol / uluslararası deneyim"),
    EXPENSE_REJECTION(ScoreSubject.DRIVER, "Masraf ret oranı"),
    DRIVER_DOCUMENTS(ScoreSubject.DRIVER, "Belge durumu"),
    INCIDENTS(ScoreSubject.DRIVER, "Ceza ve hasar"),
    AGE(ScoreSubject.VEHICLE, "Araç yaşı"),
    CONDITION(ScoreSubject.VEHICLE, "Fiziki durum"),
    FUEL_DEVIATION(ScoreSubject.VEHICLE, "Yakıt tüketim sapması"),
    REPAIR_COST(ScoreSubject.VEHICLE, "Onarım gideri / km"),
    VEHICLE_DOCUMENTS(ScoreSubject.VEHICLE, "Belge durumu");

    private final ScoreSubject subject;
    private final String label;

    ScoreComponent(ScoreSubject subject, String label) {
      this.subject = subject;
      this.label = label;
    }

    public ScoreSubject subject() {
      return subject;
    }

    public String label() {
      return label;
    }
  }
}
