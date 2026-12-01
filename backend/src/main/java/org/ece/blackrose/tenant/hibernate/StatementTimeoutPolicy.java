package org.ece.blackrose.tenant.hibernate;

import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Kiracı sorgularında tek SQL deyiminin süre sınırı (D-28, YUK_OLCUMU.md öneri 7). İstemci vazgeçse
 * de PostgreSQL'de dakikalarca CPU tutan sorgu {@code statement_timeout} ile sunucuda kesilir.
 * Yalnız HTTP isteğinden gelen kiracı bağlantılarına uygulanır; dışa aktarım/PDF yolları,
 * zamanlanmış ve arka plan işleri (istek bağlamı yok) ve Flyway göçleri (havuzdan doğrudan
 * bağlantı) kesilmez. Süre 0 ise kapalıdır.
 */
@Component
public class StatementTimeoutPolicy {

  private final long millis;
  private final List<String> exemptPaths;
  private final AntPathMatcher matcher = new AntPathMatcher();

  public StatementTimeoutPolicy(
      @Value("${app.database.statement-timeout:30s}") Duration timeout,
      @Value("${app.database.statement-timeout-exempt-paths:/**/export,/**/export/**,/**/pdf}")
          List<String> exemptPaths) {
    this.millis = timeout == null ? 0 : Math.max(0, timeout.toMillis());
    this.exemptPaths = exemptPaths == null ? List.of() : List.copyOf(exemptPaths);
  }

  /** Şu anki iş parçacığındaki istek için sınır (ms); 0 = sınır yok. */
  public long currentMillis() {
    if (millis == 0
        || !(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes web)) {
      return 0;
    }
    String uri = web.getRequest().getRequestURI();
    String path = uri.substring(web.getRequest().getContextPath().length());
    return exemptPaths.stream().anyMatch(pattern -> matcher.match(pattern, path)) ? 0 : millis;
  }
}
