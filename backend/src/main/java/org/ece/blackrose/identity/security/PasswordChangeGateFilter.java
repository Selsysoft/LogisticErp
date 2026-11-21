package org.ece.blackrose.identity.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.ece.blackrose.common.web.ApiErrorWriter;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * DA 3.14: yönetici "ilk girişte değiştir" dediyse kullanıcı şifresini değiştirene kadar yalnız
 * kimlik uçları ({@code /api/v1/auth/**}: oturum bilgisi, şifre değiştirme, çıkış) açıktır; diğer
 * her uç 403 {@code PASSWORD_CHANGE_REQUIRED} döner. Bayrak her istekte veritabanından okunur
 * ({@link JwtPrincipalConverter}); şifre değişince token'lar zaten geçersizleşir.
 *
 * <p>Bean değildir: servlet filtresi olarak kendiliğinden kaydedilmesin diye {@link SecurityConfig}
 * içinde oluşturulur.
 */
public class PasswordChangeGateFilter extends OncePerRequestFilter {

  /** Yalnız bu yetkiyle kimliği doğrulanan kullanıcının şifresini değiştirmesi gerekir. */
  public static final String AUTHORITY = "PASSWORD_CHANGE_REQUIRED";

  private static final String OPEN_PREFIX = "/api/v1/auth/";

  private final ApiErrorWriter errors;

  public PasswordChangeGateFilter(ApiErrorWriter errors) {
    this.errors = errors;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    if (mustChange() && !open(request)) {
      errors.write(
          response, HttpStatus.FORBIDDEN, AUTHORITY, "Devam etmek için önce şifrenizi değiştirin.");
      return;
    }
    chain.doFilter(request, response);
  }

  private static boolean mustChange() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    return authentication != null
        && authentication.getAuthorities().stream()
            .anyMatch(authority -> AUTHORITY.equals(authority.getAuthority()));
  }

  private static boolean open(HttpServletRequest request) {
    String path = request.getRequestURI().substring(request.getContextPath().length());
    return path.startsWith(OPEN_PREFIX);
  }
}
