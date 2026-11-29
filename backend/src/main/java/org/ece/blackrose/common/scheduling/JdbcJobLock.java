package org.ece.blackrose.common.scheduling;

import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * {@code admin.scheduled_job_lock} tablosuyla iş kilidi. Oturum kilidi (advisory) yerine satır
 * kiralaması kullanılır: bağlantı havuzundan bağımsızdır, örnek düşse de süre dolunca kilit
 * kendiliğinden boşalır ve hangi örneğin tuttuğu görülebilir. Zamanlar veritabanı saatiyle yazılır.
 */
@Component
public class JdbcJobLock implements JobLock {

  private static final Logger log = LoggerFactory.getLogger(JdbcJobLock.class);

  /** Yalnız süresi dolmuş kilit devralınır; satır yoksa eklenir. */
  private static final String ACQUIRE =
      """
      insert into admin.scheduled_job_lock as l (name, locked_by, locked_at, locked_until)
      values (?, ?, now(), now() + make_interval(secs => ?))
      on conflict (name) do update
        set locked_by = excluded.locked_by,
            locked_at = excluded.locked_at,
            locked_until = excluded.locked_until
        where l.locked_until <= now()
      """;

  /**
   * Yalnız kendi kilidini bırakır; süre dolup başkası devraldıysa dokunmaz. Kilit en az {@link
   * #MIN_HOLD} (kira süresinden uzun değil) tutulur: hemen biten işte aynı cron anında saat farkı
   * ya da tetikleme gecikmesiyle geç gelen ikinci örnek işi art arda ikinci kez koşturmaz.
   */
  private static final String RELEASE =
      "update admin.scheduled_job_lock"
          + " set locked_until = greatest(now(), locked_at + make_interval(secs => ?))"
          + " where name = ? and locked_by = ?";

  /** En az tutma süresi; kilitli işlerin en sık aralığından (15 dk) kısa. */
  static final Duration MIN_HOLD = Duration.ofMinutes(1);

  private static final String INSTANCE = ManagementFactory.getRuntimeMXBean().getName();

  private final JdbcTemplate jdbc;

  public JdbcJobLock(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public boolean runExclusive(String name, Duration lease, Runnable job) {
    if (name == null || name.isBlank()) {
      throw new IllegalArgumentException("İş adı boş olamaz");
    }
    if (lease == null || lease.isNegative() || lease.isZero()) {
      throw new IllegalArgumentException("Kilit süresi pozitif olmalı");
    }
    String owner = INSTANCE + "/" + UUID.randomUUID();
    if (jdbc.update(ACQUIRE, name, owner, lease.toMillis() / 1000.0) == 0) {
      log.info("Zamanlanmış iş atlandı, başka yerde sürüyor: {}", name);
      return false;
    }
    try {
      job.run();
      return true;
    } finally {
      Duration hold = lease.compareTo(MIN_HOLD) < 0 ? lease : MIN_HOLD;
      if (jdbc.update(RELEASE, hold.toMillis() / 1000.0, name, owner) == 0) {
        log.warn("Zamanlanmış iş kilit süresini ({}) aştı: {}", lease, name);
      }
    }
  }
}
