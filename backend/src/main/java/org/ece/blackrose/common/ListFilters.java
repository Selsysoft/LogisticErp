package org.ece.blackrose.common;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Liste uçlarının süzgeç yardımcıları (Paket 4 düzeltmesi): JPQL sorgularında boş liste "hepsi",
 * boş tarih sınırı "sınırsız", boş arama "eşleşme koşulu yok" demektir. Sorgular {@code :allX =
 * true or x in :xs} ve nöbetçi tarih kalıbıyla yazılır; böylece null/boş parametre bağlama sorunu
 * çıkmaz.
 */
public final class ListFilters {

  /** Alt sınır verilmediğinde kullanılan tarih (tüm geçmiş). */
  public static final LocalDate MIN_DATE = LocalDate.of(1900, 1, 1);

  /** Üst sınır verilmediğinde kullanılan tarih (tüm gelecek). */
  public static final LocalDate MAX_DATE = LocalDate.of(9999, 12, 31);

  private ListFilters() {}

  /** Liste boş ya da yoksa süzgeç uygulanmaz. */
  public static boolean all(Collection<?> values) {
    return values == null || values.isEmpty();
  }

  /** {@code in :values} için güvenli liste: boşsa tek elemanlı yer tutucu (sorgu bayrağı atlar). */
  public static <T> Collection<T> orPlaceholder(Collection<T> values, T placeholder) {
    return all(values) ? List.of(placeholder) : values;
  }

  public static LocalDate fromOrMin(LocalDate from) {
    return from == null ? MIN_DATE : from;
  }

  public static LocalDate toOrMax(LocalDate to) {
    return to == null ? MAX_DATE : to;
  }

  /**
   * Küçük harfli {@code %metin%} LIKE deseni ({@code escape '\'} ile kullanılır); {@code \ % _}
   * kaçışlanır. Arama boşsa "" döner (sorgu {@code :term = ''} ile koşulu atlar).
   */
  public static String likeTerm(String search) {
    if (search == null || search.isBlank()) {
      return "";
    }
    String lower = search.trim().toLowerCase(Locale.ROOT);
    return "%" + lower.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
  }
}
