package org.ece.blackrose.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SpreadsheetSafeTest {

  @Test
  void formulBaslangiclariTekTirnakAlir() {
    for (String text : new String[] {"=1+1", "+1", "-1", "@SUM(A1)", "\tx", "\rx", "-abc"}) {
      assertThat(SpreadsheetSafe.safe(text)).isEqualTo("'" + text);
    }
  }

  @Test
  void duzMetinBosVeNullDegismez() {
    assertThat(SpreadsheetSafe.safe("düz = metin")).isEqualTo("düz = metin");
    assertThat(SpreadsheetSafe.safe("")).isEmpty();
    assertThat(SpreadsheetSafe.safe(null)).isEmpty();
    assertThat(SpreadsheetSafe.safe("'zaten")).isEqualTo("'zaten");
  }
}
