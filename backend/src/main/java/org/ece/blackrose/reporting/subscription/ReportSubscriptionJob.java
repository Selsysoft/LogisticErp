package org.ece.blackrose.reporting.subscription;

import java.time.Duration;
import org.ece.blackrose.common.scheduling.JobLock;
import org.ece.blackrose.tenant.TenantClock;
import org.ece.blackrose.tenant.TenantJobs;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Zamanlanmış rapor e-postası işi (DA R.86): saatlik bakılır (firmalar farklı saat diliminde
 * olabilir), tek örnekte {@link JobLock} ile koşar; aynı gün ikinci gönderimi {@code last_sent_at}
 * engeller.
 */
@Component
public class ReportSubscriptionJob {

  static final String JOB = "reporting.report-subscription";
  private static final Duration LEASE = Duration.ofMinutes(50);

  private final JobLock jobLock;
  private final TenantJobs tenantJobs;
  private final TenantClock clock;
  private final ReportSubscriptionService service;

  public ReportSubscriptionJob(
      JobLock jobLock,
      TenantJobs tenantJobs,
      TenantClock clock,
      ReportSubscriptionService service) {
    this.jobLock = jobLock;
    this.tenantJobs = tenantJobs;
    this.clock = clock;
    this.service = service;
  }

  @Scheduled(cron = "0 20 * * * *")
  public void sendDue() {
    jobLock.runExclusive(
        JOB, LEASE, () -> tenantJobs.forEachActiveTenant(() -> service.sendDue(clock.localNow())));
  }
}
