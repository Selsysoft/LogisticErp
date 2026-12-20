package org.ece.blackrose.driverapp.document;

import java.time.Duration;
import org.ece.blackrose.common.scheduling.JobLock;
import org.ece.blackrose.tenant.TenantJobs;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Şoför belge süresi hatırlatması (SFR-F08-004): her sabah, tek örnekte, her etkin kiracı için. */
@Component
public class DocumentReminderJob {

  static final String JOB = "driver.document-reminder";
  private static final Duration LEASE = Duration.ofMinutes(30);

  private final JobLock jobLock;
  private final TenantJobs tenantJobs;
  private final DocumentReminderService reminders;

  public DocumentReminderJob(
      JobLock jobLock, TenantJobs tenantJobs, DocumentReminderService reminders) {
    this.jobLock = jobLock;
    this.tenantJobs = tenantJobs;
    this.reminders = reminders;
  }

  @Scheduled(cron = "0 30 8 * * *", zone = "Europe/Istanbul")
  public void remind() {
    jobLock.runExclusive(JOB, LEASE, () -> tenantJobs.forEachActiveTenant(reminders::remindAll));
  }
}
