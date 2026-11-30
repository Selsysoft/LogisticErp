package org.ece.blackrose.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/**
 * Üretim profili ters vekil (IIS/ARR) arkasında doğru çalışsın diye vekil başlıklarını kullanır.
 */
class ProdForwardHeadersTest {

  private static Object property(String file, String key) throws Exception {
    List<PropertySource<?>> sources =
        new YamlPropertySourceLoader().load(file, new ClassPathResource(file));
    return sources.get(0).getProperty(key);
  }

  @Test
  void prodProfileUsesNativeForwardHeadersStrategyByDefault() throws Exception {
    // Ortam değişkeni unutulsa bile vekil başlıkları işlenir.
    assertThat(property("application-prod.yml", "server.forward-headers-strategy"))
        .isEqualTo("${FORWARD_HEADERS_STRATEGY:native}");
  }

  @Test
  void prodProfileIgnoresClientForwardedHostAndPort() throws Exception {
    // Kiracı Host'tan çözülür; istemcinin X-Forwarded-Host/Port'u Host'u ezmesin.
    assertThat(property("application-prod.yml", "server.tomcat.remoteip.host-header"))
        .isEqualTo("");
    assertThat(property("application-prod.yml", "server.tomcat.remoteip.port-header"))
        .isEqualTo("");
  }

  @Test
  void refreshCookieIsSecureByDefault() throws Exception {
    assertThat(property("application.yml", "app.security.refresh-cookie-secure"))
        .isEqualTo("${REFRESH_COOKIE_SECURE:true}");
  }
}
