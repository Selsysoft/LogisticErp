package org.ece.blackrose.shipment.repository;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** "Müşteriden tahsil edilecekler" araması: LIKE joker karakterleri düz metin aranır. */
class RebillQueryTest {

  @Test
  void jokerKarakterlerKacirilir() {
    assertThat(RebillQuery.escapeLike("%")).isEqualTo("\\%");
    assertThat(RebillQuery.escapeLike("a_b\\c")).isEqualTo("a\\_b\\\\c");
    assertThat(RebillQuery.escapeLike("izmir")).isEqualTo("izmir");
  }
}
