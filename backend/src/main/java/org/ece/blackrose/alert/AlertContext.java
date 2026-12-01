package org.ece.blackrose.alert;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.alert.AlertDtos.AlertItem;
import org.ece.blackrose.alert.AlertTypes.AlertCategory;
import org.ece.blackrose.alert.AlertTypes.AlertSeverity;
import org.ece.blackrose.alert.AlertTypes.AlertSubjectType;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.FleetSettings;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleKind;
import org.ece.blackrose.fleet.domain.Vehicle;

/**
 * Sağlayıcılara verilen ortak girdi: bugün, eşikler ve kapsamdaki etkin konular (hizmet dışı araç
 * ve ayrılmış sürücü yok). Araç ve sürücüler bir kez okunur; sağlayıcı konu başına sorgu atmaz.
 *
 * @param window yaklaşan eşiği (gün; firma ayarı {@code reminderDays} ya da istekteki değer)
 * @param criticalDays kritik eşik (gün; firma ayarı {@code critical_days})
 * @param allowed izinli iş yerleri; {@code null} tümü (şubesiz kayıt her zaman görünür)
 */
public record AlertContext(
    LocalDate today,
    int window,
    int criticalDays,
    FleetSettings settings,
    Map<UUID, Vehicle> vehicles,
    Map<UUID, Driver> drivers,
    Set<UUID> allowed) {

  /** Bakımda kalan km bu kadar ya da azsa kritik. Ayarda alanı yok (göç yapılmadı). */
  public static final BigDecimal CRITICAL_KM = new BigDecimal("1000");

  /** Bakımda kalan km bu kadar ya da azsa yaklaşan. */
  public static final BigDecimal UPCOMING_KM = new BigDecimal("5000");

  /** Tarihe göre seviye; eşik dışındaysa {@code null}. Bugün biten belge kritiktir. */
  public AlertSeverity byDate(LocalDate due, int upcomingDays) {
    if (due == null) {
      return null;
    }
    long left = ChronoUnit.DAYS.between(today, due);
    if (left < 0) {
      return AlertSeverity.OVERDUE;
    }
    if (left <= criticalDays) {
      return AlertSeverity.CRITICAL;
    }
    return left <= upcomingDays ? AlertSeverity.UPCOMING : null;
  }

  public AlertSeverity byDate(LocalDate due) {
    return byDate(due, window);
  }

  /** Kalan km'ye göre seviye; eşik dışındaysa {@code null}. */
  public static AlertSeverity byKm(BigDecimal kmLeft) {
    if (kmLeft == null) {
      return null;
    }
    if (kmLeft.signum() <= 0) {
      return AlertSeverity.OVERDUE;
    }
    if (kmLeft.compareTo(CRITICAL_KM) <= 0) {
      return AlertSeverity.CRITICAL;
    }
    return kmLeft.compareTo(UPCOMING_KM) <= 0 ? AlertSeverity.UPCOMING : null;
  }

  public static AlertSubjectType subjectType(Vehicle vehicle) {
    return vehicle.getKind() == VehicleKind.TRAILER
        ? AlertSubjectType.TRAILER
        : AlertSubjectType.VEHICLE;
  }

  /** Şubesiz kayıt her kullanıcıya görünür. */
  public boolean visible(UUID branchId) {
    return allowed == null || branchId == null || allowed.contains(branchId);
  }

  /** Tarihli uyarı. */
  public AlertItem dated(
      AlertCategory category,
      AlertSeverity severity,
      Subject subject,
      String code,
      String label,
      LocalDate due) {
    return new AlertItem(
        key(category, subject, code),
        category,
        severity,
        subject.type(),
        subject.id(),
        subject.name(),
        code,
        label,
        due,
        (int) ChronoUnit.DAYS.between(today, due),
        null,
        null,
        subject.branchId());
  }

  /** Tarihsiz uyarı (eksik belge ya da km). */
  public static AlertItem undated(
      AlertCategory category,
      AlertSeverity severity,
      Subject subject,
      String code,
      String label,
      BigDecimal dueKm,
      BigDecimal kmLeft) {
    return new AlertItem(
        key(category, subject, code),
        category,
        severity,
        subject.type(),
        subject.id(),
        subject.name(),
        code,
        label,
        null,
        null,
        dueKm,
        kmLeft,
        subject.branchId());
  }

  private static String key(AlertCategory category, Subject subject, String code) {
    return category + ":" + subject.id() + ":" + code;
  }

  /** Uyarının konusu. */
  public record Subject(AlertSubjectType type, UUID id, String name, UUID branchId) {

    public static Subject of(Vehicle vehicle) {
      return new Subject(
          subjectType(vehicle), vehicle.getId(), vehicle.getPlate(), vehicle.getBranchId());
    }

    public static Subject of(Driver driver) {
      return new Subject(
          AlertSubjectType.DRIVER, driver.getId(), driver.getFullName(), driver.getBranchId());
    }
  }
}
