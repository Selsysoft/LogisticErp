package org.ece.blackrose.reporting.subscription;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.scheduling.JobLock;
import org.ece.blackrose.reporting.subscription.SubscriptionTypes.ReportFrequency;
import org.ece.blackrose.reporting.subscription.SubscriptionTypes.SubscribedReport;
import org.ece.blackrose.tenant.TenantClock;
import org.ece.blackrose.tenant.TenantJobs;
import org.junit.jupiter.api.Test;

/** DA R.86: gönderim zamanı kuralı ve iş kilidi (JobLock). */
class ReportSubscriptionScheduleTest {

  // 2026-12-02 Çarşamba.
  private static final LocalDate WED = LocalDate.of(2026, 12, 2);

  @Test
  void gunlukSaatGelinceVeGundeBirKez() {
    ReportSubscription s = subscription(ReportFrequency.DAILY, null, null, 7);
    assertThat(ReportSubscriptionService.due(s, WED.atTime(6, 59), null)).isFalse();
    assertThat(ReportSubscriptionService.due(s, WED.atTime(7, 0), null)).isTrue();
    assertThat(ReportSubscriptionService.due(s, WED.atTime(9, 0), WED)).isFalse();
    assertThat(ReportSubscriptionService.due(s, WED.atTime(9, 0), WED.minusDays(1))).isTrue();
  }

  @Test
  void haftalikYalnizSecilenGun() {
    ReportSubscription s = subscription(ReportFrequency.WEEKLY, 3, null, 0);
    assertThat(ReportSubscriptionService.due(s, WED.atTime(1, 0), null)).isTrue();
    assertThat(ReportSubscriptionService.due(s, WED.plusDays(1).atTime(1, 0), null)).isFalse();
  }

  @Test
  void aylikKisaAydaSonGun() {
    ReportSubscription s = subscription(ReportFrequency.MONTHLY, null, 31, 0);
    LocalDateTime febEnd = LocalDate.of(2027, 2, 28).atTime(8, 0);
    assertThat(ReportSubscriptionService.due(s, febEnd, null)).isTrue();
    assertThat(ReportSubscriptionService.due(s, febEnd.minusDays(1), null)).isFalse();
    ReportSubscription mid = subscription(ReportFrequency.MONTHLY, null, 2, 0);
    assertThat(ReportSubscriptionService.due(mid, WED.atTime(0, 0), null)).isTrue();
  }

  @Test
  void isKilitliCalisirKilitBaskasindaysaAtlanir() {
    TenantJobs tenantJobs = mock(TenantJobs.class);
    ReportSubscriptionService service = mock(ReportSubscriptionService.class);
    List<String> names = new ArrayList<>();
    JobLock busy =
        (name, lease, job) -> {
          names.add(name);
          return false;
        };
    new ReportSubscriptionJob(busy, tenantJobs, mock(TenantClock.class), service).sendDue();
    assertThat(names).containsExactly(ReportSubscriptionJob.JOB);
    verify(tenantJobs, never()).forEachActiveTenant(any());

    new ReportSubscriptionJob(JobLock.NONE, tenantJobs, mock(TenantClock.class), service).sendDue();
    verify(tenantJobs).forEachActiveTenant(any());
  }

  private static ReportSubscription subscription(
      ReportFrequency frequency, Integer dayOfWeek, Integer dayOfMonth, int hour) {
    ReportSubscription s = new ReportSubscription(UUID.randomUUID());
    s.update(
        SubscribedReport.FINANCE_TREASURY,
        null,
        null,
        30,
        "xlsx",
        frequency,
        dayOfWeek,
        dayOfMonth,
        hour,
        true);
    return s;
  }
}
