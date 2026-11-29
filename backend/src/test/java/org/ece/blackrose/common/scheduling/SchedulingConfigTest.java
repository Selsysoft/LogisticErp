package org.ece.blackrose.common.scheduling;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;

/** Zamanlanmış işler ayrı, çok iş parçacıklı havuzda: takılan iş diğerini bekletmez. */
class SchedulingConfigTest {

  @Test
  void takilanIsDigeriniBekletmez() throws Exception {
    SchedulingConfig config = new SchedulingConfig(4);
    ScheduledTaskRegistrar registrar = new ScheduledTaskRegistrar();
    config.configureTasks(registrar);
    ThreadPoolTaskScheduler scheduler = config.scheduler();
    assertThat(registrar.getScheduler()).isSameAs(scheduler);
    CountDownLatch stuck = new CountDownLatch(1);
    CountDownLatch otherRan = new CountDownLatch(1);
    try {
      scheduler.schedule(() -> await(stuck), java.time.Instant.now());
      scheduler.scheduleWithFixedDelay(otherRan::countDown, Duration.ofMillis(50));
      assertThat(otherRan.await(5, TimeUnit.SECONDS)).isTrue();
    } finally {
      stuck.countDown();
      config.destroy();
    }
    assertThat(scheduler.getScheduledExecutor().isShutdown()).isTrue();
  }

  @Test
  void hataVerenIsHavuzuDurdurmaz() throws Exception {
    SchedulingConfig config = new SchedulingConfig(2);
    AtomicInteger runs = new AtomicInteger();
    CountDownLatch twice = new CountDownLatch(2);
    try {
      config
          .scheduler()
          .scheduleWithFixedDelay(
              () -> {
                runs.incrementAndGet();
                twice.countDown();
                throw new IllegalStateException("bozuk");
              },
              Duration.ofMillis(20));
      assertThat(twice.await(5, TimeUnit.SECONDS)).isTrue();
    } finally {
      config.destroy();
    }
    assertThat(runs.get()).isGreaterThanOrEqualTo(2);
  }

  @Test
  void havuzEnAzIkiIsParcacikli() {
    assertThatThrownBy(() -> new SchedulingConfig(1)).isInstanceOf(IllegalArgumentException.class);
  }

  private static void await(CountDownLatch latch) {
    try {
      latch.await(10, TimeUnit.SECONDS);
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
    }
  }
}
