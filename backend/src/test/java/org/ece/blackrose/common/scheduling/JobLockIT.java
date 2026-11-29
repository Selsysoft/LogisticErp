package org.ece.blackrose.common.scheduling;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** İş kilidi: aynı iş eşzamanlı ikinci tetiklemede atlanır, süresi dolan kilit devralınır. */
class JobLockIT extends AbstractIntegrationTest {

  private static final Duration LEASE = Duration.ofMinutes(5);

  @Autowired JobLock jobLock;
  @Autowired JdbcTemplate jdbc;
  @Autowired SchedulingConfig scheduling;

  @Test
  void ayniIsEsZamanliIkinciTetiklemedeAtlanir() throws Exception {
    CountDownLatch started = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    AtomicInteger runs = new AtomicInteger();
    CompletableFuture<Boolean> first =
        CompletableFuture.supplyAsync(
            () ->
                jobLock.runExclusive(
                    "it.concurrent",
                    LEASE,
                    () -> {
                      runs.incrementAndGet();
                      started.countDown();
                      await(release);
                    }));
    assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();

    boolean second = jobLock.runExclusive("it.concurrent", LEASE, runs::incrementAndGet);
    // Başka iş kilidi tutarken çalışır.
    boolean other = jobLock.runExclusive("it.other", LEASE, runs::incrementAndGet);

    release.countDown();
    assertThat(first.get(10, TimeUnit.SECONDS)).isTrue();
    assertThat(second).isFalse();
    assertThat(other).isTrue();
    assertThat(runs).hasValue(2);

    // Hemen biten iş kilidi en az tutma süresi boyunca bırakmaz: aynı cron anındaki (saat farkı ya
    // da tetikleme gecikmesiyle geç kalan) ikinci tetikleme işi ikinci kez koşturmaz.
    assertThat(jobLock.runExclusive("it.concurrent", LEASE, runs::incrementAndGet)).isFalse();
    assertThat(runs).hasValue(2);
    // En az tutma süresi geçince kilit yeniden alınır.
    age("it.concurrent");
    assertThat(jobLock.runExclusive("it.concurrent", LEASE, runs::incrementAndGet)).isTrue();
    assertThat(runs).hasValue(3);
  }

  @Test
  void enAzTutmaSuresiKiraSuresiniAsmaz() {
    Duration shortLease = Duration.ofSeconds(1);
    assertThat(jobLock.runExclusive("it.short", shortLease, () -> {})).isTrue();
    Boolean heldLonger =
        jdbc.queryForObject(
            "select locked_until > locked_at + interval '1 second' from admin.scheduled_job_lock"
                + " where name = ?",
            Boolean.class,
            "it.short");
    assertThat(heldLonger).isFalse();
  }

  @Test
  void suresiDolanKilitDevralinirDolmayanAtlanir() {
    hold("it.expired", "baska-ornek", Instant.now().minusSeconds(1));
    hold("it.held", "baska-ornek", Instant.now().plus(Duration.ofHours(1)));
    AtomicInteger runs = new AtomicInteger();

    assertThat(jobLock.runExclusive("it.expired", LEASE, runs::incrementAndGet)).isTrue();
    assertThat(jobLock.runExclusive("it.held", LEASE, runs::incrementAndGet)).isFalse();
    assertThat(runs).hasValue(1);
    // Başkasının kilidine dokunulmaz.
    assertThat(owner("it.held")).isEqualTo("baska-ornek");
  }

  @Test
  void uzunIsteSureDolunca_kilitBaskasinaGecerVeBirakmaOnuSilmez() {
    AtomicInteger runs = new AtomicInteger();
    boolean ran =
        jobLock.runExclusive(
            "it.long",
            LEASE,
            () -> {
              // İş zaman aşımını geçti: kilit süresi doldu, başka örnek devraldı.
              hold("it.long", "devralan", Instant.now().plus(Duration.ofHours(1)));
              runs.incrementAndGet();
            });
    assertThat(ran).isTrue();
    assertThat(owner("it.long")).isEqualTo("devralan");
    assertThat(jobLock.runExclusive("it.long", LEASE, runs::incrementAndGet)).isFalse();
  }

  @Test
  void hataVerenIsKilidiBirakirVeHatayiIletir() {
    assertThatThrownBy(
            () ->
                jobLock.runExclusive(
                    "it.failing",
                    LEASE,
                    () -> {
                      throw new IllegalStateException("bozuk");
                    }))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("bozuk");
    AtomicInteger runs = new AtomicInteger();
    age("it.failing");
    assertThat(jobLock.runExclusive("it.failing", LEASE, runs::incrementAndGet)).isTrue();
    assertThat(runs).hasValue(1);
  }

  @Test
  void gecersizGirdiReddedilir() {
    assertThatThrownBy(() -> jobLock.runExclusive(" ", LEASE, () -> {}))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> jobLock.runExclusive("it.bad", Duration.ZERO, () -> {}))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void zamanlanmisIslerAyriCokIsParcacikliHavuzdaKosar() {
    assertThat(scheduling.scheduler().getPoolSize()).isGreaterThan(1);
    assertThat(scheduling.scheduler().getThreadNamePrefix()).isEqualTo("job-");
  }

  private void hold(String name, String owner, Instant until) {
    jdbc.update(
        """
        insert into admin.scheduled_job_lock (name, locked_by, locked_at, locked_until)
        values (?, ?, now(), ?)
        on conflict (name) do update
          set locked_by = excluded.locked_by, locked_until = excluded.locked_until
        """,
        name,
        owner,
        Timestamp.from(until));
  }

  /** En az tutma süresinin geçtiğini canlandırır: kilit zamanlarını geriye alır. */
  private void age(String name) {
    jdbc.update(
        "update admin.scheduled_job_lock set locked_at = locked_at - interval '10 minutes',"
            + " locked_until = locked_until - interval '10 minutes' where name = ?",
        name);
  }

  private String owner(String name) {
    return jdbc.queryForObject(
        "select locked_by from admin.scheduled_job_lock where name = ?", String.class, name);
  }

  private static void await(CountDownLatch latch) {
    try {
      latch.await(10, TimeUnit.SECONDS);
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
    }
  }
}
