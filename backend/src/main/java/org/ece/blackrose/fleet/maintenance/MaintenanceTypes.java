package org.ece.blackrose.fleet.maintenance;

import org.ece.blackrose.fleet.domain.FleetTypes.ExpenseKind;

/** Servis, lastik ve arıza kayıtlarının türleri (P7-B5, V73 denetim kısıtları). */
public final class MaintenanceTypes {

  private MaintenanceTypes() {}

  /** Servis türü; ürettiği araç masrafının türünü belirler. */
  public enum ServiceType {
    PERIODIC_MAINTENANCE(ExpenseKind.MAINTENANCE, "Periyodik bakım"),
    REPAIR(ExpenseKind.REPAIR, "Onarım"),
    TYRE_SERVICE(ExpenseKind.TIRE, "Lastik servisi"),
    BODYWORK(ExpenseKind.REPAIR, "Kaporta/boya"),
    OTHER(ExpenseKind.MAINTENANCE, "Diğer servis");

    private final ExpenseKind expenseKind;
    private final String label;

    ServiceType(ExpenseKind expenseKind, String label) {
      this.expenseKind = expenseKind;
      this.label = label;
    }

    public ExpenseKind expenseKind() {
      return expenseKind;
    }

    public String label() {
      return label;
    }
  }

  public enum ServiceStatus {
    ACTIVE,
    REVERSED
  }

  /** Aracın bakım durumu: plan yok, yolunda, yaklaşıyor (1.000 km ya da 15 gün), gecikti. */
  public enum MaintenanceState {
    NONE,
    OK,
    DUE_SOON,
    OVERDUE
  }

  public enum BreakdownType {
    ENGINE("Motor"),
    ELECTRICAL("Elektrik"),
    BRAKE("Fren"),
    TYRE("Lastik"),
    TRANSMISSION("Şanzıman"),
    COOLING("Soğutma"),
    ACCIDENT("Kaza"),
    OTHER("Diğer arıza");

    private final String label;

    BreakdownType(String label) {
      this.label = label;
    }

    public String label() {
      return label;
    }
  }

  /** Arızanın yeri: yolda ya da tesiste. */
  public enum BreakdownLocation {
    ON_ROAD,
    AT_FACILITY
  }
}
