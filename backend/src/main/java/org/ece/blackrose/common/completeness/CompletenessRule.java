package org.ece.blackrose.common.completeness;

import org.ece.blackrose.common.completeness.CompletenessTypes.Severity;
import org.ece.blackrose.common.completeness.CompletenessTypes.Subject;

/**
 * Kodda tanımlı tek eksik kuralı. {@code condition} varlığın takma adını ({@link Subject#alias()})
 * kullanan sabit bir SQL koşuludur; kullanıcı girdisi içermez. Tarih gereken koşul yalnız {@value
 * #TODAY_PARAM} parametresini kullanır (kiracı günü, bağlı parametre).
 */
public record CompletenessRule(
    String code,
    Subject subject,
    Severity severity,
    String label,
    String condition,
    boolean defaultEnabled) {

  /** Koşullarda kiracının bugünkü tarihi için bağlı parametre adı. */
  public static final String TODAY_PARAM = "cplToday";

  /** Temel koşulla birlikte (silinmemiş, etkin kayıt) etkin SQL ifadesi. */
  public String sql() {
    return "((" + subject.base() + ") and (" + condition + "))";
  }

  public boolean usesToday() {
    return condition.contains(":" + TODAY_PARAM);
  }
}
