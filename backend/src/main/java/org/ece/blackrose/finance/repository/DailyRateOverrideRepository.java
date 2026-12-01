package org.ece.blackrose.finance.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.finance.domain.DailyRateOverride;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DailyRateOverrideRepository extends JpaRepository<DailyRateOverride, UUID> {

  Optional<DailyRateOverride> findByRateDateAndCurrency(LocalDate rateDate, String currency);

  /** Aralıktaki elle kurlar (D-28 toplu kur çözümü). */
  List<DailyRateOverride> findByCurrencyAndRateDateBetween(
      String currency, LocalDate from, LocalDate to);
}
