package org.ece.blackrose.fleet.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;
import org.ece.blackrose.fleet.domain.FleetTypes.SubjectType;
import org.junit.jupiter.api.Test;

/**
 * P4-B1b (karar 43): süresiz ruhsat saklamada hiç dolmayan tarihle, yanıtta boş bitişle tutulur.
 */
class ComplianceDocumentTest {

  @Test
  void openEndedDocumentNeverExpiresAndShowsNoExpiry() {
    ComplianceDocument doc =
        new ComplianceDocument(
            SubjectType.VEHICLE, UUID.randomUUID(), DocumentType.REGISTRATION, "R1", null, null);
    assertThat(doc.isOpenEnded()).isTrue();
    assertThat(doc.getDisplayExpiresOn()).isNull();
    assertThat(doc.getExpiresOn()).isEqualTo(ComplianceDocument.OPEN_ENDED);

    LocalDate end = LocalDate.of(2027, 1, 1);
    ComplianceDocument dated =
        new ComplianceDocument(
            SubjectType.VEHICLE, UUID.randomUUID(), DocumentType.REGISTRATION, "R2", null, end);
    assertThat(dated.isOpenEnded()).isFalse();
    assertThat(dated.getDisplayExpiresOn()).isEqualTo(end);
    assertThat(FleetTypes.subjectOf(DocumentType.REGISTRATION)).isEqualTo(SubjectType.VEHICLE);
  }
}
