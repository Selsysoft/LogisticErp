package org.ece.blackrose.common.scheduling;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;

/**
 * {@code @Scheduled} işleri için ayrı, çok iş parçacıklı havuz. Varsayılan tek iş parçacıklı
 * zamanlayıcıda takılan bir iş (ör. yanıt vermeyen dış servis) diğer bütün işleri bekletirdi. Havuz
 * bean olarak açılmaz: {@code @Async} yürütücüsünün seçimini etkilemesin.
 */
@Configuration
public class SchedulingConfig implements SchedulingConfigurer, DisposableBean {

  private static final Logger log = LoggerFactory.getLogger(SchedulingConfig.class);

  private final ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();

  public SchedulingConfig(@Value("${app.scheduling.pool-size:4}") int poolSize) {
    if (poolSize < 2) {
      throw new IllegalArgumentException("Zamanlanmış iş havuzu en az 2 iş parçacıklı olmalı");
    }
    scheduler.setPoolSize(poolSize);
    scheduler.setThreadNamePrefix("job-");
    scheduler.setErrorHandler(ex -> log.error("Zamanlanmış iş başarısız", ex));
    scheduler.setWaitForTasksToCompleteOnShutdown(false);
    scheduler.initialize();
  }

  @Override
  public void configureTasks(ScheduledTaskRegistrar registrar) {
    registrar.setScheduler(scheduler);
  }

  ThreadPoolTaskScheduler scheduler() {
    return scheduler;
  }

  @Override
  public void destroy() {
    scheduler.shutdown();
  }
}
