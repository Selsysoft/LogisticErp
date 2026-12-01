package org.ece.blackrose.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** 0.20: ağır uçlar (dışa aktarım, PDF, rapor) kullanıcı başına sınırlanır. */
@TestPropertySource(properties = "app.security.rate-limit.heavy-per-minute=3")
class HeavyRateLimitIT extends AbstractIntegrationTest {

  private int statusOf(String tenant, String path) throws Exception {
    return mvc.perform(get(path).with(asOwner(tenant))).andReturn().getResponse().getStatus();
  }

  @Test
  void sinirdanSonra429BaskaKullaniciEtkilenmezHafifUcSayilmaz() throws Exception {
    createTenant("hrla");
    createTenant("hrlb");

    for (int i = 0; i < 3; i++) {
      assertThat(statusOf("hrla", "/api/v1/fleet/vehicles/export")).isNotEqualTo(429);
    }
    mvc.perform(get("/api/v1/finance/reports/aging/export").with(asOwner("hrla")))
        .andExpect(status().isTooManyRequests())
        .andExpect(header().exists("Retry-After"))
        .andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"));
    assertThat(statusOf("hrla", "/api/v1/reports/dashboard")).isNotEqualTo(429);

    assertThat(statusOf("hrlb", "/api/v1/fleet/vehicles/export")).isNotEqualTo(429);
    assertThat(statusOf("hrla", "/api/v1/fleet/vehicles")).isNotEqualTo(429);
  }
}
