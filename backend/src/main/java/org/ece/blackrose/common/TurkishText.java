package org.ece.blackrose.common;

import java.util.Locale;

/**
 * Türkçe harf duyarsız arama (P6-B6, 11.25): {@code lower()} ve {@code toLowerCase(Locale.ROOT)}
 * Türkçe "İ/I/ı/i" harflerini tutarsız çevirir ("IŞIK" → "işık" değil "ışık" beklenir; "İ" → "i̇").
 * Arama terimi ve sütun aynı katlamadan geçer: dört harf de düz "i" olur, sonra küçük harf. Sütun
 * tarafı native SQL'de {@link #sql(String)}, JPQL'de iç içe {@code replace} + {@code lower} ile
 * katlanır (cari arama sorguları).
 */
public final class TurkishText {

  private TurkishText() {}

  /** Arama için katlama: kırpılır, İ/I/ı → i, küçük harf; boş/null → "". */
  public static String fold(String value) {
    if (value == null || value.isBlank()) {
      return "";
    }
    return value
        .strip()
        .replace('İ', 'i')
        .replace('I', 'i')
        .replace('ı', 'i')
        .toLowerCase(Locale.ROOT);
  }

  /**
   * Katlanmış {@code %metin%} LIKE deseni ({@code escape '\'} ile); {@code \ % _} kaçışlanır. Boş
   * arama "" döner.
   */
  public static String likeTerm(String search) {
    String folded = fold(search);
    if (folded.isEmpty()) {
      return "";
    }
    return "%" + folded.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
  }

  /** Native SQL ifadesinin katlanmış hâli: {@code lower(translate(x, 'İIı', 'iii'))}. */
  public static String sql(String expression) {
    return "lower(translate(" + expression + ", 'İIı', 'iii'))";
  }
}
