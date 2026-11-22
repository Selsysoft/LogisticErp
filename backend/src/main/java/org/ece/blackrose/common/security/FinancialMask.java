package org.ece.blackrose.common.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Mali alan maskesinin tek karar noktası (P5-B1, 1.25): {@code FINANCIAL_VIEW} izni olmayan
 * oturumda fiyat, maliyet ve kâr alanları yanıta, toplamlara ve dışa aktarıma hiç girmez (null); bu
 * alanlara göre sıralama yok sayılır. Oturumu olmayan sistem işleri (zamanlanmış görev, e-posta)
 * maskelenmez. Personel carisi ayrıca {@code FINANCE_EMPLOYEE_VIEW} kapısından geçer.
 */
public final class FinancialMask {

  public static final String PERMISSION = "FINANCIAL_VIEW";

  private FinancialMask() {}

  /** Oturumdaki kullanıcı mali alanları görebilir mi. */
  public static boolean visible() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    return auth == null
        || auth.getAuthorities().stream().anyMatch(a -> PERMISSION.equals(a.getAuthority()));
  }

  /** İzin varsa değerin kendisi, yoksa null. */
  public static <T> T value(T value) {
    return visible() ? value : null;
  }
}
