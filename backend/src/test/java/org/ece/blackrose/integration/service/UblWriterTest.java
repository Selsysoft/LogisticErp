package org.ece.blackrose.integration.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.integration.service.UblWriter.InvoiceData;
import org.ece.blackrose.integration.service.UblWriter.InvoiceLine;
import org.ece.blackrose.integration.service.UblWriter.Party;
import org.junit.jupiter.api.Test;

/** P4-B2b (1.40): navlun faturasının UBL'i yansıtılan giderleri ayrı kalem olarak basar. */
class UblWriterTest {

  private static final Party SUPPLIER = new Party("Satıcı", "1234567890", "VD", "Adres");
  private static final Party CUSTOMER = new Party("Alıcı", "9876543210", null, null);

  private static Money tl(String amount) {
    return new Money(new BigDecimal(amount), "TRY");
  }

  private static InvoiceData data(List<InvoiceLine> lines) {
    return new InvoiceData(
        "TEMELFATURA",
        "NF-1",
        UUID.randomUUID(),
        LocalDate.of(2026, 11, 20),
        SUPPLIER,
        CUSTOMER,
        tl("1200"),
        tl("240"),
        tl("0"),
        tl("1440"),
        lines);
  }

  @Test
  void kalemVerilirseHerKalemAyriInvoiceLineOlur() {
    String xml =
        UblWriter.invoice(
            data(
                List.of(
                    new InvoiceLine("Navlun bedeli", tl("1000")),
                    new InvoiceLine("Yansıtılan gider: yakıt", tl("200")))));

    assertThat(xml.split("<cac:InvoiceLine>", -1)).hasSize(3);
    assertThat(xml)
        .contains("Yansıtılan gider: yakıt")
        .contains("currencyID=\"TRY\">200")
        .contains(">2<");
  }

  @Test
  void kalemYoksaTekNavlunKalemiBasilir() {
    String xml = UblWriter.invoice(data(List.of()));

    assertThat(xml.split("<cac:InvoiceLine>", -1)).hasSize(2);
    assertThat(xml).contains("Navlun bedeli");
  }
}
