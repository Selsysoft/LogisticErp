package org.ece.blackrose.integration.tracking;

import java.time.Duration;
import org.ece.blackrose.common.scheduling.JobLock;
import org.ece.blackrose.tenant.TenantJobs;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Her dakika, çekme zamanı gelen takip sağlayıcılarını çeker (DA-21a). Aralık sağlayıcı ayarındadır
 * (varsayılan 5 dk). Testte {@code app.tracking.poll-enabled=false}.
 */
@Component
public class TrackingPollJob {

  private final JobLock jobLock;
  private final TenantJobs tenantJobs;
  private final TrackingProviderService providers;
  private final boolean enabled;

  public TrackingPollJob(
      JobLock jobLock,
      TenantJobs tenantJobs,
      TrackingProviderService providers,
      @Value("${app.tracking.poll-enabled:true}") boolean enabled) {
    this.jobLock = jobLock;
    this.tenantJobs = tenantJobs;
    this.providers = providers;
    this.enabled = enabled;
  }

  @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT2M")
  public void poll() {
    if (!enabled) {
      return;
    }
    jobLock.runExclusive(
        "integration.tracking-poll",
        Duration.ofMinutes(10),
        () -> tenantJobs.forEachActiveTenant(providers::pollDue));
  }
}
