package org.ece.blackrose.saas.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.saas.domain.Plan;
import org.ece.blackrose.saas.domain.SaasTypes.LimitedResource;
import org.ece.blackrose.saas.domain.TenantLimit;
import org.ece.blackrose.saas.web.SaasDtos.LimitUsage;
import org.ece.blackrose.saas.web.SaasDtos.Usage;
import org.junit.jupiter.api.Test;

/** DA 3.15: kiracı sınırı planı ezer; boşsa plana döner; plan yoksa da geçerlidir. */
class EffectiveLimitTest {

  private static Plan plan(Integer vehicles) {
    Plan plan = new Plan("P");
    plan.update("P", BigDecimal.ZERO, "TRY", 10, vehicles, 300, null, null, null, true);
    return plan;
  }

  private static TenantLimit override(Integer vehicles) {
    TenantLimit limit = new TenantLimit(UUID.randomUUID());
    limit.update(null, vehicles, null, null, null, null);
    return limit;
  }

  @Test
  void kiraciSiniriPlaniEzer() {
    assertThat(PlanLimitService.effectiveLimit(override(160), plan(80), LimitedResource.VEHICLES))
        .isEqualTo(160);
  }

  @Test
  void bosKiraciSiniriPlanaDoner() {
    assertThat(PlanLimitService.effectiveLimit(override(null), plan(80), LimitedResource.VEHICLES))
        .isEqualTo(80);
    assertThat(PlanLimitService.effectiveLimit((TenantLimit) null, plan(80), LimitedResource.USERS))
        .isEqualTo(10);
  }

  @Test
  void plansizKiracidaYalnizKiraciSiniri() {
    assertThat(PlanLimitService.effectiveLimit(override(5), null, LimitedResource.VEHICLES))
        .isEqualTo(5);
    assertThat(PlanLimitService.effectiveLimit((TenantLimit) null, null, LimitedResource.VEHICLES))
        .isNull();
  }

  @Test
  void planDegisimindeKiraciSiniriOlanKaynakAtlanirDigerleriPlanlaKarsilastirilir() {
    // 80 araçlı kiracıya 75 kiracı sınırı: araç kaynağı plan değişimini engellemez.
    List<LimitUsage> overridden =
        PlanLimitService.limits(new Usage(3, 80, 0, 1, 1, 0), override(75), plan(50));
    assertThat(SubscriptionService.planUsageConflict(overridden)).isNull();

    // Kiracı sınırı yoksa planın sınırı (50) aşılmıştır.
    List<LimitUsage> plain =
        PlanLimitService.limits(new Usage(3, 80, 0, 1, 1, 0), (TenantLimit) null, plan(50));
    LimitUsage conflict = SubscriptionService.planUsageConflict(plain);
    assertThat(conflict).isNotNull();
    assertThat(conflict.resource()).isEqualTo(LimitedResource.VEHICLES);
    assertThat(conflict.planLimit()).isEqualTo(50);
  }

  @Test
  void kullanimSatiriKaynaklariVeAsimiGosterir() {
    List<LimitUsage> rows =
        PlanLimitService.limits(new Usage(3, 7, 0, 1, 1, 0), override(5), plan(80));
    LimitUsage vehicles =
        rows.stream().filter(r -> r.resource() == LimitedResource.VEHICLES).findFirst().get();
    assertThat(vehicles.limit()).isEqualTo(5);
    assertThat(vehicles.planLimit()).isEqualTo(80);
    assertThat(vehicles.tenantLimit()).isEqualTo(5);
    assertThat(vehicles.reached()).as("kullanım sınırın üstünde").isTrue();
    LimitUsage companies =
        rows.stream().filter(r -> r.resource() == LimitedResource.COMPANIES).findFirst().get();
    assertThat(companies.limit()).isNull();
    assertThat(companies.reached()).isFalse();
  }
}
