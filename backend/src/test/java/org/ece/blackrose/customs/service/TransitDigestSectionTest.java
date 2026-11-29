package org.ece.blackrose.customs.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.customs.domain.CustomsTypes.TransitKind;
import org.ece.blackrose.customs.domain.CustomsTypes.TransitStatus;
import org.ece.blackrose.customs.domain.TransitDocument;
import org.ece.blackrose.customs.service.TransitDigestSection.DueTransitRepository;
import org.ece.blackrose.notification.DigestSection.Content;
import org.ece.blackrose.notification.NotificationTopic;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

/** Açık transit özet bölümü: boş, gecikmiş ayrımı ve bilinmeyen sefer numarası. */
class TransitDigestSectionTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 11, 26);

  private final DueTransitRepository transits = mock(DueTransitRepository.class);
  private final ShipmentRepository shipments = mock(ShipmentRepository.class);
  private final TransitDigestSection section = new TransitDigestSection(transits, shipments);

  @Test
  void bosIseBolumYok() {
    stub(List.of());
    assertThat(section.topic()).isEqualTo(NotificationTopic.TRANSIT_DEADLINE);
    assertThat(section.build(TODAY, BranchFilter.all(null))).isEmpty();
  }

  @Test
  void gecikmisVeYaklasanAyriGosterilir() {
    stub(List.of(transit("T1-A", TODAY.minusDays(1)), transit("T1-B", TODAY.plusDays(2))));
    when(shipments.findAllById(any())).thenReturn(List.of());

    Content content = section.build(TODAY, BranchFilter.all(null)).orElseThrow();

    assertThat(content.title()).isEqualTo("Süresi yaklaşan transit: 2, 1 tanesi gecikmiş");
    assertThat(content.path()).isEqualTo("/customs");
    assertThat(content.lines())
        .containsExactly(
            "T1 T1-A — sefer - — teminat 100 EUR, son tarih 25.11.2026 (GECİKMİŞ)",
            "T1 T1-B — sefer - — teminat 100 EUR, son tarih 28.11.2026");
  }

  @Test
  void gecikmeYoksaSayiBaslikta() {
    stub(List.of(transit("T1-C", TODAY)));
    when(shipments.findAllById(any())).thenReturn(List.of());
    assertThat(section.build(TODAY, BranchFilter.all(null)).orElseThrow().title())
        .isEqualTo("Süresi yaklaşan transit: 1");
  }

  private void stub(List<TransitDocument> rows) {
    Page<TransitDocument> page = new PageImpl<>(rows);
    when(transits.dueUntil(
            eq(TODAY.plusDays(TransitDigestSection.WINDOW_DAYS)),
            eq(TransitStatus.OPEN),
            anyBoolean(),
            anyCollection(),
            any(Pageable.class)))
        .thenReturn(page);
  }

  private static TransitDocument transit(String number, LocalDate deadline) {
    TransitDocument document = mock(TransitDocument.class);
    when(document.getKind()).thenReturn(TransitKind.T1);
    when(document.getDocumentNo()).thenReturn(number);
    when(document.getShipmentId()).thenReturn(UUID.randomUUID());
    when(document.getDeadline()).thenReturn(deadline);
    when(document.getGuarantee()).thenReturn(new Money(new BigDecimal("100.00"), "EUR"));
    return document;
  }
}
