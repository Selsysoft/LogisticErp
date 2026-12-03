package org.ece.blackrose.finance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import org.ece.blackrose.finance.service.RateSource.FetchedRate;
import org.junit.jupiter.api.Test;

class TcmbRateSourceTest {

  private static final String XML =
      """
      <?xml version="1.0" encoding="UTF-8"?>
      <Tarih_Date Tarih="04.11.2026" Date="11/04/2026" Bulten_No="2026/210">
        <Currency CrossOrder="0" Kod="USD" CurrencyCode="USD">
          <Unit>1</Unit><ForexBuying>40.1234</ForexBuying><ForexSelling>40.2</ForexSelling>
        </Currency>
        <Currency CrossOrder="1" Kod="JPY" CurrencyCode="JPY">
          <Unit>100</Unit><ForexBuying>26.5000</ForexBuying><ForexSelling>26.6</ForexSelling>
        </Currency>
        <Currency CrossOrder="2" Kod="XDR" CurrencyCode="XDR">
          <Unit>1</Unit><ForexBuying></ForexBuying><ForexSelling></ForexSelling>
        </Currency>
      </Tarih_Date>
      """;

  @Test
  void parsesBuyingRatePerSingleUnitAndSkipsBlankRates() {
    List<FetchedRate> rates = TcmbRateSource.parse(XML);

    assertThat(rates).hasSize(2);
    assertThat(rates.get(0).currency()).isEqualTo("USD");
    assertThat(rates.get(0).date()).isEqualTo(LocalDate.of(2026, 11, 4));
    assertThat(rates.get(0).rate()).isEqualByComparingTo("40.1234");
    assertThat(rates.get(1).rate()).isEqualByComparingTo("0.265");
    // DA 11.21: satış kuru da birim başına okunur.
    assertThat(rates.get(0).sellingRate()).isEqualByComparingTo("40.2");
    assertThat(rates.get(1).sellingRate()).isEqualByComparingTo("0.266");
  }

  @Test
  void ornekTcmbDosyasindanAlisVeSatisOkunurSatisYoksaNull() throws Exception {
    String xml;
    try (var in = getClass().getResourceAsStream("/tcmb/today-sample.xml")) {
      xml = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
    }

    List<FetchedRate> rates = TcmbRateSource.parse(xml);

    assertThat(rates).extracting(FetchedRate::currency).containsExactly("USD", "EUR", "JPY", "KWD");
    FetchedRate usd = rates.get(0);
    assertThat(usd.date()).isEqualTo(LocalDate.of(2026, 12, 1));
    assertThat(usd.rate()).isEqualByComparingTo("42.5103");
    assertThat(usd.sellingRate()).isEqualByComparingTo("42.5869");
    assertThat(rates.get(2).rate()).isEqualByComparingTo("0.272844");
    assertThat(rates.get(2).sellingRate()).isEqualByComparingTo("0.274651");
    // Satış kuru boş verilen para biriminde satış kuru null, alış okunur.
    assertThat(rates.get(3).rate()).isEqualByComparingTo("138.1");
    assertThat(rates.get(3).sellingRate()).isNull();
  }

  @Test
  void arsivAdresiTodayAdresindenTuretilir() {
    assertThat(
            TcmbRateSource.archiveUrl(
                "https://www.tcmb.gov.tr/kurlar/today.xml", java.time.LocalDate.of(2026, 3, 5)))
        .isEqualTo("https://www.tcmb.gov.tr/kurlar/202603/05032026.xml");
    assertThat(TcmbRateSource.archiveUrl("http://localhost/kur", java.time.LocalDate.now()))
        .isNull();
  }

  @Test
  void rejectsDocumentTypeDeclarations() {
    String malicious =
        """
        <?xml version="1.0"?>
        <!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
        <Tarih_Date Tarih="04.11.2026">&xxe;</Tarih_Date>
        """;

    assertThatThrownBy(() -> TcmbRateSource.parse(malicious))
        .isInstanceOf(IllegalStateException.class);
  }
}
