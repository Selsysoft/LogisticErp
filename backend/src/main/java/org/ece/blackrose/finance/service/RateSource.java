package org.ece.blackrose.finance.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Dış kur kaynağı. */
public interface RateSource {

  /**
   * {@code rate} döviz alış (ForexBuying), {@code sellingRate} döviz satış (ForexSelling; kaynak
   * vermezse null) — ikisi de 1 birim dövizin TL karşılığı.
   */
  record FetchedRate(String currency, LocalDate date, BigDecimal rate, BigDecimal sellingRate) {

    public FetchedRate(String currency, LocalDate date, BigDecimal rate) {
      this(currency, date, rate, null);
    }
  }

  List<FetchedRate> fetchLatest();

  /**
   * Verilen günün yayımlanmış kurları (arşiv). Gün yayımlanmadıysa (hafta sonu, tatil, henüz 15:30
   * olmadı) boş liste döner. Arşiv desteklemeyen kaynak için boş.
   */
  default List<FetchedRate> fetchOn(LocalDate date) {
    return List.of();
  }
}
