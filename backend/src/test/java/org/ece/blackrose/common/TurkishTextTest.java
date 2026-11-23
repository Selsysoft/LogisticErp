package org.ece.blackrose.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** P6-B6: Türkçe İ/ı aramada büyük/küçük harften bağımsız eşleşir. */
class TurkishTextTest {

  @Test
  void foldAllIVariantsToPlainI() {
    assertThat(TurkishText.fold("IŞIK İNŞAAT")).isEqualTo("işik inşaat");
    assertThat(TurkishText.fold("ışık inşaat")).isEqualTo("işik inşaat");
    assertThat(TurkishText.fold("  İZMİR ")).isEqualTo("izmir");
    assertThat(TurkishText.fold("Çağrı ÖĞÜT")).isEqualTo("çağri öğüt");
    assertThat(TurkishText.fold(null)).isEmpty();
    assertThat(TurkishText.fold("   ")).isEmpty();
  }

  @Test
  void likeTermIsFoldedAndEscaped() {
    assertThat(TurkishText.likeTerm("İz_%\\")).isEqualTo("%iz\\_\\%\\\\%");
    assertThat(TurkishText.likeTerm(" ")).isEmpty();
    assertThat(TurkishText.likeTerm(null)).isEmpty();
  }

  @Test
  void sqlFoldWrapsColumnWithTranslateAndLower() {
    assertThat(TurkishText.sql("a.name")).isEqualTo("lower(translate(a.name, 'İIı', 'iii'))");
  }
}
