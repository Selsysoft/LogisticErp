package org.ece.blackrose.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.atomic.AtomicReference;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.Ordered;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Gerçek Tomcat'te, IIS/ARR'ın gönderdiği başlıklarla (X-Forwarded-Proto/For) isteğin şemasının ve
 * istemci IP'sinin doğru görüldüğünü kanıtlar (üretimdeki native strateji). Ana bilgisayar Host'tan
 * gelir (ARR Host'u korur); istemcinin X-Forwarded-Host'u yok sayılır (application-prod.yml).
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "server.forward-headers-strategy=native",
      "server.tomcat.remoteip.host-header=",
      "server.tomcat.remoteip.port-header="
    })
@Import(ReverseProxyForwardedHeadersIT.ProbeConfig.class)
class ReverseProxyForwardedHeadersIT extends AbstractIntegrationTest {

  record Seen(String scheme, boolean secure, String host, String remoteAddr, String absoluteUrl) {}

  static final AtomicReference<Seen> SEEN = new AtomicReference<>();

  @TestConfiguration
  static class ProbeConfig {
    @Bean
    FilterRegistrationBean<OncePerRequestFilter> forwardedProbe() {
      FilterRegistrationBean<OncePerRequestFilter> reg =
          new FilterRegistrationBean<>(
              new OncePerRequestFilter() {
                @Override
                protected void doFilterInternal(
                    HttpServletRequest req, HttpServletResponse res, FilterChain chain)
                    throws ServletException, IOException {
                  SEEN.set(
                      new Seen(
                          req.getScheme(),
                          req.isSecure(),
                          req.getServerName(),
                          req.getRemoteAddr(),
                          req.getRequestURL().toString()));
                  chain.doFilter(req, res);
                }
              });
      reg.setOrder(Ordered.HIGHEST_PRECEDENCE);
      return reg;
    }
  }

  @LocalServerPort int port;

  @BeforeEach
  void reset() {
    SEEN.set(null);
  }

  private HttpResponse<String> ping(String... headers) throws Exception {
    HttpRequest.Builder b =
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/ping"));
    if (headers.length > 0) {
      b.headers(headers);
    }
    return HttpClient.newHttpClient().send(b.build(), HttpResponse.BodyHandlers.ofString());
  }

  @Test
  void forwardedProtoAndClientIpAreHonouredButForwardedHostIsIgnored() throws Exception {
    HttpResponse<String> res =
        ping(
            "X-Forwarded-Proto", "https",
            "X-Forwarded-Host", "erp.firmaniz.com",
            "X-Forwarded-For", "203.0.113.7");

    assertThat(res.statusCode()).isEqualTo(200);
    Seen seen = SEEN.get();
    assertThat(seen.scheme()).isEqualTo("https");
    assertThat(seen.secure()).isTrue();
    assertThat(seen.host()).isEqualTo("127.0.0.1");
    assertThat(seen.remoteAddr()).isEqualTo("203.0.113.7");
    assertThat(seen.absoluteUrl()).startsWith("https://127.0.0.1");
  }

  @Test
  void withoutProxyHeadersRequestStaysPlainHttp() throws Exception {
    ping();

    Seen seen = SEEN.get();
    assertThat(seen.scheme()).isEqualTo("http");
    assertThat(seen.secure()).isFalse();
    assertThat(seen.remoteAddr()).isEqualTo("127.0.0.1");
  }
}
