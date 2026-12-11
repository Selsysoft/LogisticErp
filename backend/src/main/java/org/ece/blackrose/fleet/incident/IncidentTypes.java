package org.ece.blackrose.fleet.incident;

import org.ece.blackrose.fleet.domain.FleetTypes.ExpenseKind;

/** Ceza ve hasar/kaza kaydının türleri (P7-B4, V72 {@code fleet_incident_type_ck}). */
public final class IncidentTypes {

  private IncidentTypes() {}

  /** Olay türü; ürettiği araç masrafının türü cezada FINE, kaza ve hasarda REPAIR'dir. */
  public enum IncidentType {
    TRAFFIC_FINE("Trafik cezası", ExpenseKind.FINE),
    TOLL_EVASION("HGS kaçak geçiş", ExpenseKind.FINE),
    FUEL_FINE("Sınır yakıt cezası", ExpenseKind.FINE),
    ACCIDENT("Kaza", ExpenseKind.REPAIR),
    DAMAGE("Hasar", ExpenseKind.REPAIR);

    private final String label;
    private final ExpenseKind expenseKind;

    IncidentType(String label, ExpenseKind expenseKind) {
      this.label = label;
      this.expenseKind = expenseKind;
    }

    public String label() {
      return label;
    }

    public ExpenseKind expenseKind() {
      return expenseKind;
    }
  }

  /** Silme yok: iptal edilen olay REVERSED olur, masrafı ters kayıtla kapanır. */
  public enum IncidentStatus {
    ACTIVE,
    REVERSED
  }
}
