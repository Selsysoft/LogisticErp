package org.ece.blackrose.finance.repository;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.finance.domain.DailyRateOverride;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DailyRateOverrideRepository extends JpaRepository<DailyRateOverride, UUID> {

  Optional<DailyRateOverride> findByRateDateAndCurrency(LocalDate rateDate, String currency);
}
