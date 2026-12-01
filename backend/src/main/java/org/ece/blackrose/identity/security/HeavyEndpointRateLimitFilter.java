package org.ece.blackrose.identity.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.OptionalLong;
import java.util.function.LongSupplier;
import org.ece.blackrose.common.web.ApiErrorWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 0.20: dışa aktarım ({@code .../export}) ve PDF ({@code .../pdf}) uçlarını kimliği doğrulanmış
 * KULLANICI başına dakikada {@link RateLimitProperties#heavyPerMinute()} istekle sınırlar. Kimliği
 * doğrulanmamış istek sayılmaz (güvenlik zinciri zaten reddeder). Aşımda 429 {@code
 * TOO_MANY_REQUESTS} ve {@code Retry-After}; kod {@link AuthRateLimitFilter} ile aynıdır.
 *
 * <p>Bean değildir: servlet filtresi olarak kendiliğinden kaydedilmesin diye {@link SecurityConfig}
 * içinde, kimlik doğrulamadan sonra oluşturulur.
 */
public class HeavyEndpointRateLimitFilter extends OncePerRequestFilter {

  private static final Logger log = LoggerFactory.getLogger(HeavyEndpointRateLimitFilter.class);
  private static final long WINDOW_MILLIS = Duration.ofMinutes(1).toMillis();
  private static final String API = "/api/v1/";

  private final RateLimitProperties limits;
  private final ApiErrorWriter errors;
  private final FixedWindowLimiter limiter;

  public HeavyEndpointRateLimitFilter(RateLimitProperties limits, ApiErrorWriter errors) {
    this(limits, errors, System::currentTimeMillis);
  }

  HeavyEndpointRateLimitFilter(
      RateLimitProperties limits, ApiErrorWriter errors, LongSupplier clock) {
    this.limits = limits;
    this.errors = errors;
    this.limiter = new FixedWindowLimiter(WINDOW_MILLIS, clock);
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return !heavy(path(request));
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String user = userKey();
    if (user == null) {
      chain.doFilter(request, response);
      return;
    }
    OptionalLong retryMillis = limiter.tryAcquire(user, limits.heavyPerMinute());
    if (retryMillis.isEmpty()) {
      chain.doFilter(request, response);
      return;
    }
    log.warn("Ağır uç istek sınırı aşıldı: kullanıcı {}", user);
    long retrySeconds = Math.max(1, (retryMillis.getAsLong() + 999) / 1000);
    response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(retrySeconds));
    errors.write(
        response,
        HttpStatus.TOO_MANY_REQUESTS,
        "TOO_MANY_REQUESTS",
        "Çok fazla rapor/dışa aktarım isteği yapıldı. Lütfen biraz sonra tekrar deneyin.");
  }

  /** Oturumdaki kullanıcı kimliği; oturum yoksa (anonim) null. */
  private static String userKey() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null
        || !authentication.isAuthenticated()
        || "anonymousUser".equals(authentication.getPrincipal())) {
      return null;
    }
    return AuthenticatedUser.current()
        .map(user -> user.id().toString())
        .orElseGet(authentication::getName);
  }

  private static String path(HttpServletRequest request) {
    return request.getRequestURI().substring(request.getContextPath().length());
  }

  static boolean heavy(String path) {
    if (!path.startsWith(API)) {
      return false;
    }
    // Rapor okuma uçları (pano dahil) sayılmaz: ekran açılışında birkaç uç birden çağrılır ve
    // statement_timeout zaten korur; yalnız dosya üreten uçlar sınırlanır.
    return path.endsWith("/export") || path.endsWith("/pdf");
  }
}
