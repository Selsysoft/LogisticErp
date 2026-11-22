package org.ece.blackrose.integration.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.integration.service.UblWriter.InvoiceLine;
import org.ece.blackrose.shipment.domain.FreightInvoiceLine;
import org.ece.blackrose.shipment.domain.ShipmentTypes.InvoiceKind;
import org.junit.jupiter.api.Test;

/** e-Belge kalemleri faturanın türüne göre adlandırılır (P4-B1a iptal bedeli, 1.40 ek kalem). */
class EDocumentLinesTest {

  private static Money tl(String amount) {
    return new Money(new BigDecimal(amount), "TRY");
  }

  @Test
  void iptalBedeliFaturasiNavlunDegilIptalBedeliKalemiBasar() {
    List<InvoiceLine> lines =
        EDocumentService.invoiceLines(InvoiceKind.CANCELLATION_FEE, tl("100"), List.of());

    assertThat(lines).extracting(InvoiceLine::name).containsExactly("İptal bedeli");
    assertThat(lines.get(0).net().amount()).isEqualByComparingTo("100");
  }

  @Test
  void navlunFaturasiEkKalemleriNavlundanSonraBasar() {
    FreightInvoiceLine extra =
        new FreightInvoiceLine(
            UUID.randomUUID(),
            UUID.randomUUID(),
            UUID.randomUUID(),
            "Yansıtılan gider: yakıt",
            tl("200"),
            tl("40"),
            tl("0"),
            tl("240"));

    List<InvoiceLine> lines =
        EDocumentService.invoiceLines(InvoiceKind.FREIGHT, tl("1200"), List.of(extra));

    assertThat(lines)
        .extracting(InvoiceLine::name)
        .containsExactly("Navlun bedeli", "Yansıtılan gider: yakıt");
    assertThat(lines.get(0).net().amount()).isEqualByComparingTo("1000");
    assertThat(
            EDocumentService.invoiceLines(InvoiceKind.FREIGHT, tl("1000"), List.of()).get(0).name())
        .isEqualTo("Navlun bedeli");
  }
}
