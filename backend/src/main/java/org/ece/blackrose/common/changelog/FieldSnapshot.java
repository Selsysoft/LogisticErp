package org.ece.blackrose.common.changelog;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/** Kartın izlenen alanlarının güncellemeden önceki/sonraki görüntüsü (alan adı → değer). */
public final class FieldSnapshot {

  record Entry(String text, Sensitivity sensitivity) {}

  private static final int MAX_VALUE = 1000;

  private final Map<String, Entry> entries = new LinkedHashMap<>();

  public static FieldSnapshot create() {
    return new FieldSnapshot();
  }

  /** Düz alan. */
  public FieldSnapshot put(String field, Object value) {
    return add(field, value, Sensitivity.NORMAL);
  }

  /** Kişisel alan: yalnız "değişti" bilgisi için karşılaştırılır, değer günlüğe yazılmaz. */
  public FieldSnapshot personal(String field, Object value) {
    return add(field, value, Sensitivity.PERSONAL);
  }

  /** Mali alan: değer yazılır, mali izni olmayan okuyucuya gösterilmez. */
  public FieldSnapshot financial(String field, Object value) {
    return add(field, value, Sensitivity.FINANCIAL);
  }

  Map<String, Entry> entries() {
    return entries;
  }

  private FieldSnapshot add(String field, Object value, Sensitivity sensitivity) {
    entries.put(field, new Entry(format(value), sensitivity));
    return this;
  }

  /** Tutar sondaki sıfırlar olmadan; tarih ISO; boş metin = değer yok. */
  static String format(Object value) {
    if (value == null) {
      return null;
    }
    String text =
        value instanceof BigDecimal number
            ? number.stripTrailingZeros().toPlainString()
            : value.toString();
    if (text.isBlank()) {
      return null;
    }
    return text.length() > MAX_VALUE ? text.substring(0, MAX_VALUE) : text;
  }
}
