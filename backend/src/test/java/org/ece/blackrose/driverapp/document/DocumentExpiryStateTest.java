package org.ece.blackrose.driverapp.document;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.ece.blackrose.driverapp.document.DocumentSubmissionService.ExpiryState;
import org.ece.blackrose.fleet.domain.ComplianceDocument;
import org.junit.jupiter.api.Test;

/** Evraklarım süre durumu (sofor.md §17): tarihten hesaplanır, saklanmaz. */
class DocumentExpiryStateTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 20);

  @Test
  void stateFollowsWarningWindow() {
    assertThat(DocumentSubmissionService.state(TODAY.plusDays(31), 30, TODAY))
        .isEqualTo(ExpiryState.VALID);
    assertThat(DocumentSubmissionService.state(TODAY.plusDays(30), 30, TODAY))
        .isEqualTo(ExpiryState.EXPIRING);
    assertThat(DocumentSubmissionService.state(TODAY, 30, TODAY)).isEqualTo(ExpiryState.EXPIRING);
    assertThat(DocumentSubmissionService.state(TODAY.minusDays(1), 30, TODAY))
        .isEqualTo(ExpiryState.EXPIRED);
  }

  @Test
  void openEndedAndMissingDateHaveNoExpiry() {
    assertThat(DocumentSubmissionService.state(null, 30, TODAY)).isEqualTo(ExpiryState.NO_EXPIRY);
    assertThat(DocumentSubmissionService.state(ComplianceDocument.OPEN_ENDED, 30, TODAY))
        .isEqualTo(ExpiryState.NO_EXPIRY);
  }

  @Test
  void driverComplianceTypesExcludeVehicleDocuments() {
    assertThat(DocumentSubmissionService.DRIVER_COMPLIANCE)
        .extracting(Enum::name)
        .containsExactly("LICENSE", "SRC", "PSYCHOTECHNIC", "DRIVER_ADR", "HEALTH");
  }
}
