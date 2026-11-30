package org.ece.blackrose.fleet.score;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import org.ece.blackrose.common.scheduling.JobLock;
import org.ece.blackrose.tenant.TenantJobs;
import org.junit.jupiter.api.Test;

class PerformanceScoreJobTest {

  private final TenantJobs tenantJobs = mock(TenantJobs.class);
  private final PerformanceScoreService scores = mock(PerformanceScoreService.class);

  @Test
  void recalculatesEveryActiveTenantUnderTheLock() {
    doAnswer(
            invocation -> {
              Runnable job = invocation.getArgument(0);
              job.run();
              job.run();
              return null;
            })
        .when(tenantJobs)
        .forEachActiveTenant(any());

    new PerformanceScoreJob(JobLock.NONE, tenantJobs, scores).refresh();

    verify(scores, times(2)).recalculateAll();
  }

  @Test
  void skipsWhenAnotherInstanceHoldsTheLock() {
    JobLock busy = mock(JobLock.class);
    when(busy.runExclusive(eq(PerformanceScoreJob.JOB), any(Duration.class), any()))
        .thenReturn(false);

    new PerformanceScoreJob(busy, tenantJobs, scores).refresh();

    verify(tenantJobs, never()).forEachActiveTenant(any());
    verify(scores, never()).recalculateAll();
  }
}
