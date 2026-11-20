package org.ece.blackrose.fleet.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import java.util.Set;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;
import org.ece.blackrose.fleet.domain.FleetTypes.SubjectType;
import org.junit.jupiter.api.Test;

class DocumentTypeSetConverterTest {

  private final DocumentTypeSetConverter converter = new DocumentTypeSetConverter();

  @Test
  void writesInEnumOrderAndReadsBack() {
    String column =
        converter.convertToDatabaseColumn(
            Set.of(DocumentType.K_CERTIFICATE, DocumentType.INSPECTION));
    assertThat(column).isEqualTo("INSPECTION,K_CERTIFICATE");
    assertThat(converter.convertToEntityAttribute(column))
        .containsExactly(DocumentType.INSPECTION, DocumentType.K_CERTIFICATE);
  }

  @Test
  void emptyAndNullAreEmptySetAndUnknownCodesAreSkipped() {
    assertThat(converter.convertToDatabaseColumn(null)).isEmpty();
    assertThat(converter.convertToDatabaseColumn(EnumSet.noneOf(DocumentType.class))).isEmpty();
    assertThat(converter.convertToEntityAttribute(null)).isEmpty();
    assertThat(converter.convertToEntityAttribute(" ")).isEmpty();
    assertThat(converter.convertToEntityAttribute("SRC, OLD_CODE ,LICENSE"))
        .containsExactly(DocumentType.LICENSE, DocumentType.SRC);
  }

  @Test
  void documentSubjectIsDerivedFromType() {
    assertThat(FleetTypes.subjectOf(DocumentType.K_CERTIFICATE)).isEqualTo(SubjectType.VEHICLE);
    assertThat(FleetTypes.subjectOf(DocumentType.HEALTH)).isEqualTo(SubjectType.DRIVER);
  }
}
