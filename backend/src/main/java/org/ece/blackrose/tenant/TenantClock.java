package org.ece.blackrose.tenant;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.springframework.stereotype.Component;

/** Sunucu UTC çalışır; iş kurallarındaki "bugün" firmanın saat dilimine göredir. */
@Component
public class TenantClock {

  private final TenantSettings settings;

  public TenantClock(TenantSettings settings) {
    this.settings = settings;
  }

  public LocalDate today() {
    return dateAt(Instant.now(), settings.current().timeZone());
  }

  public LocalDateTime localNow() {
    return LocalDateTime.ofInstant(Instant.now(), zone());
  }

  public LocalDate dateOf(Instant instant) {
    return LocalDate.ofInstant(instant, zone());
  }

  public Instant startOf(LocalDate date) {
    return date.atStartOfDay(zone()).toInstant();
  }

  public Instant instantOf(LocalDateTime local) {
    return local.atZone(zone()).toInstant();
  }

  /**
   * Saat dilimi istek/işlem başına bir kez okunur (D-28: satır başına kiracı kaydı sorgusu yok).
   */
  private ZoneId zone() {
    return settings.current().zone();
  }

  static LocalDate dateAt(Instant instant, String timeZone) {
    return LocalDate.ofInstant(instant, ZoneId.of(timeZone));
  }
}
