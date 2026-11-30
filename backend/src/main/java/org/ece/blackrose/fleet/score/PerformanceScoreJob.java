package org.ece.blackrose.fleet.score;

import java.time.Duration;
import org.ece.blackrose.common.scheduling.JobLock;
import org.ece.blackrose.tenant.TenantJobs;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Performans puanlarını her gece her etkin kiracı için yeniler (P10-B6); tek örnekte koşar. */
@Component
public class PerformanceScoreJob {

  static final String JOB = "fleet.performance-score";
  private static final Duration LEASE = Duration.ofMinutes(50);

  private final JobLock jobLock;
  private final TenantJobs tenantJobs;
  private final PerformanceScoreService scores;

  public PerformanceScoreJob(
      JobLock jobLock, TenantJobs tenantJobs, PerformanceScoreService scores) {
    this.jobLock = jobLock;
    this.tenantJobs = tenantJobs;
    this.scores = scores;
  }

  @Scheduled(cron = "0 20 2 * * *", zone = "Europe/Istanbul")
  public void refresh() {
    jobLock.runExclusive(JOB, LEASE, () -> tenantJobs.forEachActiveTenant(scores::recalculateAll));
  }
}
