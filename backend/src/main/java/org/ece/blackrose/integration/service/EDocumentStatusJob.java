package org.ece.blackrose.integration.service;

import java.time.Duration;
import org.ece.blackrose.common.scheduling.JobLock;
import org.ece.blackrose.tenant.TenantJobs;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Gönderilen belgelerin sonucunu düzenli olarak sorar. */
@Component
public class EDocumentStatusJob {

  private final JobLock jobLock;
  private final TenantJobs tenantJobs;
  private final EDocumentService documents;

  public EDocumentStatusJob(JobLock jobLock, TenantJobs tenantJobs, EDocumentService documents) {
    this.jobLock = jobLock;
    this.tenantJobs = tenantJobs;
    this.documents = documents;
  }

  @Scheduled(fixedDelayString = "PT15M", initialDelayString = "PT15M")
  public void refresh() {
    jobLock.runExclusive(
        "integration.edocument-status",
        Duration.ofMinutes(14),
        () -> tenantJobs.forEachActiveTenant(documents::refreshPending));
  }
}
