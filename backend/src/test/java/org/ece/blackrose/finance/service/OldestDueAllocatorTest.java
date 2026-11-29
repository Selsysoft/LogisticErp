package org.ece.blackrose.finance.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.finance.domain.FinanceTypes.AllocationTargetType;
import org.ece.blackrose.finance.service.OldestDueAllocator.OpenItem;
import org.ece.blackrose.finance.web.FinanceDtos.AllocationRequest;
import org.junit.jupiter.api.Test;

class OldestDueAllocatorTest {

  private static final UUID A = UUID.randomUUID();
  private static final UUID B = UUID.randomUUID();
  private static final UUID C = UUID.randomUUID();

  private static OpenItem item(UUID id, String remaining) {
    return new OpenItem(AllocationTargetType.FREIGHT_INVOICE, id, new BigDecimal(remaining));
  }

  @Test
  void sirayla_dagitir_son_kalem_kismi() {
    List<AllocationRequest> lines =
        OldestDueAllocator.distribute(
            List.of(item(A, "100"), item(B, "100"), item(C, "100")), new BigDecimal("150"));
    assertThat(lines).hasSize(2);
    assertThat(lines.get(0).targetId()).isEqualTo(A);
    assertThat(lines.get(0).amount()).isEqualByComparingTo("100");
    assertThat(lines.get(1).targetId()).isEqualTo(B);
    assertThat(lines.get(1).amount()).isEqualByComparingTo("50");
    assertThat(lines.get(1).targetType()).isEqualTo(AllocationTargetType.FREIGHT_INVOICE);
  }

  @Test
  void tutar_kalanlardan_fazlaysa_hepsi_kapanir() {
    List<AllocationRequest> lines =
        OldestDueAllocator.distribute(List.of(item(A, "10"), item(B, "20")), new BigDecimal("99"));
    assertThat(lines)
        .extracting(AllocationRequest::amount)
        .containsExactly(new BigDecimal("10"), new BigDecimal("20"));
  }

  @Test
  void bos_liste_sifir_ve_kalansiz_kalem() {
    assertThat(OldestDueAllocator.distribute(List.of(), new BigDecimal("5"))).isEmpty();
    assertThat(OldestDueAllocator.distribute(List.of(item(A, "5")), BigDecimal.ZERO)).isEmpty();
    assertThat(
            OldestDueAllocator.distribute(List.of(item(A, "0"), item(B, "5")), new BigDecimal("3")))
        .singleElement()
        .satisfies(line -> assertThat(line.targetId()).isEqualTo(B));
  }
}
