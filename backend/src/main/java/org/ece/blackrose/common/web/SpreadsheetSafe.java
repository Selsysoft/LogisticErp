package org.ece.blackrose.common.web;

/**
 * Formül enjeksiyonu kaçışı (0.21): {@code = + - @ TAB CR} ile başlayan METİN hücresinin başına tek
 * tırnak konur; Excel/Sheets hücreyi formül yerine metin sayar. Yalnız metne uygulanır; sayı ve
 * tarih hücreleri (negatif sayı dahil) dokunulmadan sayı olarak yazılmalıdır.
 */
public final class SpreadsheetSafe {

  private SpreadsheetSafe() {}

  /** Boş/null metin boş döner; formül başlangıcı olan metin {@code '} önekiyle döner. */
  public static String safe(String text) {
    if (text == null || text.isEmpty()) {
      return "";
    }
    char first = text.charAt(0);
    boolean formula =
        first == '='
            || first == '+'
            || first == '-'
            || first == '@'
            || first == '\t'
            || first == '\r';
    return formula ? "'" + text : text;
  }
}
