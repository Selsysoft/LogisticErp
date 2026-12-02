package org.ece.blackrose.personnel.deduction;

/** Sürücü kesintisi ve sürekli kesinti bilgisi türleri (K9). */
public final class DeductionTypes {

  private DeductionTypes() {}

  /** Şirketin sürücü adına ödediği/kestiği tutarın türü (14 §5.4). */
  public enum DeductionKind {
    GARNISHMENT("Haciz/icra ödemesi"),
    OTHER("Sürücü kesintisi");

    private final String label;

    DeductionKind(String label) {
      this.label = label;
    }

    public String label() {
      return label;
    }
  }

  public enum DeductionStatus {
    POSTED,
    REVERSED
  }

  /** Sürekli kesinti bilgisinin türü (9.9): icra, nafaka, BES, diğer. */
  public enum StandingKind {
    GARNISHMENT,
    ALIMONY,
    PENSION,
    OTHER
  }
}
