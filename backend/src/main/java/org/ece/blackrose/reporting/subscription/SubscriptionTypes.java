package org.ece.blackrose.reporting.subscription;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Set;
import org.ece.blackrose.identity.domain.Permission;

/** Zamanlanmış rapor e-postasının sabit listeleri (DA R.86). */
public final class SubscriptionTypes {

  private SubscriptionTypes() {}

  @Schema(name = "ReportSubscriptionFrequency")
  public enum ReportFrequency {
    DAILY,
    WEEKLY,
    MONTHLY
  }

  /**
   * Aboneliğe açık raporlar (mevcut dışa aktarım uçlarından seçilmiş beyaz liste). Her rapor,
   * uçtaki dışa aktarımla aynı izinleri ister; kullanıcı izinlerinden biri düşerse abonelik pasife
   * alınır.
   */
  @Schema(name = "SubscribedReport")
  public enum SubscribedReport {
    TRIP_PROFITABILITY(
        "Sefer kârlılığı", Set.of(Permission.REPORT_VIEW, Permission.SHIPMENT_VIEW), true),
    CUSTOMER_SCORECARD(
        "Müşteri karnesi", Set.of(Permission.REPORT_VIEW, Permission.SHIPMENT_VIEW), true),
    VEHICLE_TCO(
        "Araç toplam sahip olma maliyeti",
        Set.of(Permission.REPORT_VIEW, Permission.FLEET_VIEW),
        true),
    DRIVER_LEDGER("Sürücü dökümü", Set.of(Permission.REPORT_VIEW, Permission.FLEET_VIEW), true),
    FINANCE_EXPENSE_DISTRIBUTION("Gider dağılımı", Set.of(Permission.FINANCE_VIEW), true),
    FINANCE_ALL_EXPENSES("Tüm masraflar", Set.of(Permission.FINANCE_VIEW), true),
    FINANCE_TREASURY("Hızlı bakiye özeti", Set.of(Permission.FINANCE_VIEW), false),
    FINANCE_POSITION("Döviz pozisyonu", Set.of(Permission.FINANCE_VIEW), false);

    private final String title;
    private final Set<Permission> required;
    private final boolean periodic;

    SubscribedReport(String title, Set<Permission> required, boolean periodic) {
      this.title = title;
      this.required = required;
      this.periodic = periodic;
    }

    public String title() {
      return title;
    }

    public Set<Permission> required() {
      return required;
    }

    /** Dönemli rapor mu (gün sayısı kullanılır); değilse anlık durum raporudur. */
    public boolean periodic() {
      return periodic;
    }

    public boolean allowedFor(Set<Permission> held) {
      return held.containsAll(required);
    }
  }

  /** Dosya biçimleri. */
  public static final List<String> FORMATS = List.of("xlsx", "pdf");
}
