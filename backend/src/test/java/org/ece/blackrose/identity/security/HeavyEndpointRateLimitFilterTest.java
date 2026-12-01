package org.ece.blackrose.identity.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.ece.blackrose.common.web.ApiErrorWriter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

class HeavyEndpointRateLimitFilterTest {

  private final AtomicLong clock = new AtomicLong(1_000);
  private final HeavyEndpointRateLimitFilter filter =
      new HeavyEndpointRateLimitFilter(
          new RateLimitProperties(1, 1, 1, 1, 1, 2),
          new ApiErrorWriter(new ObjectMapper()),
          clock::get);

  @AfterEach
  void clear() {
    SecurityContextHolder.clearContext();
  }

  private static void login(UUID id) {
    AuthenticatedUser user = new AuthenticatedUser(id, "a@b.c", UUID.randomUUID(), Instant.MAX);
    SecurityContextHolder.getContext()
        .setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
  }

  private MockHttpServletResponse call(String path) throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
    MockHttpServletResponse response = new MockHttpServletResponse();
    filter.doFilter(request, response, new MockFilterChain());
    return response;
  }

  @Test
  void agirUcYollariTanınır() {
    assertThat(HeavyEndpointRateLimitFilter.heavy("/api/v1/fleet/vehicles/export")).isTrue();
    assertThat(HeavyEndpointRateLimitFilter.heavy("/api/v1/shipment/invoices/5/pdf")).isTrue();
    assertThat(HeavyEndpointRateLimitFilter.heavy("/api/v1/reports/trips")).isFalse();
    assertThat(HeavyEndpointRateLimitFilter.heavy("/api/v1/finance/reports/aging/export")).isTrue();
    assertThat(HeavyEndpointRateLimitFilter.heavy("/api/v1/fleet/vehicles")).isFalse();
    assertThat(HeavyEndpointRateLimitFilter.heavy("/actuator/export")).isFalse();
  }

  @Test
  void sinirdanSonra429RetryAfterVeKullaniciBazlidir() throws Exception {
    UUID first = UUID.randomUUID();
    login(first);
    assertThat(call("/api/v1/fleet/vehicles/export").getStatus()).isEqualTo(200);
    assertThat(call("/api/v1/reports/x/export").getStatus()).isEqualTo(200);
    MockHttpServletResponse limited = call("/api/v1/fleet/drivers/export");
    assertThat(limited.getStatus()).isEqualTo(429);
    assertThat(limited.getHeader("Retry-After")).isNotNull();
    assertThat(limited.getContentAsString()).contains("TOO_MANY_REQUESTS");

    login(UUID.randomUUID());
    assertThat(call("/api/v1/fleet/drivers/export").getStatus()).isEqualTo(200);

    login(first);
    clock.addAndGet(61_000);
    assertThat(call("/api/v1/fleet/drivers/export").getStatus()).isEqualTo(200);
  }

  @Test
  void hafifUcSayilmazAnonimGecer() throws Exception {
    login(UUID.randomUUID());
    for (int i = 0; i < 5; i++) {
      assertThat(call("/api/v1/fleet/vehicles").getStatus()).isEqualTo(200);
    }
    SecurityContextHolder.clearContext();
    for (int i = 0; i < 5; i++) {
      assertThat(call("/api/v1/reports/x/export").getStatus()).isEqualTo(200);
    }
    SecurityContextHolder.getContext()
        .setAuthentication(
            new AnonymousAuthenticationToken(
                "k", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
    for (int i = 0; i < 5; i++) {
      assertThat(call("/api/v1/reports/x/export").getStatus()).isEqualTo(200);
    }
  }

  @Test
  void kullaniciKimligiOlmayanPrincipalAdlaSayilir() throws Exception {
    TestingAuthenticationToken token = new TestingAuthenticationToken("admin", "x");
    token.setAuthenticated(true);
    SecurityContextHolder.getContext().setAuthentication(token);
    call("/api/v1/reports/x/export");
    call("/api/v1/reports/x/export");
    assertThat(call("/api/v1/reports/x/export").getStatus()).isEqualTo(429);
  }
}
