package org.ece.blackrose.personnel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.personnel.domain.PersonnelTypes.PersonnelStatus;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

/** P5-B4 personel kartı kuralları: tarih, T.C. no, IBAN, sıralama beyaz listesi. */
class PersonnelServiceTest {

  private static final LocalDate HIRE = LocalDate.of(2025, 1, 10);

  @Test
  void leftNeedsExitDateAndExitCannotPrecedeHire() {
    assertThatThrownBy(() -> PersonnelService.requireDates(HIRE, null, PersonnelStatus.LEFT))
        .isInstanceOf(BusinessException.class)
        .hasFieldOrPropertyWithValue("code", "PERSONNEL_EXIT_DATE_REQUIRED");
    assertThatThrownBy(
            () -> PersonnelService.requireDates(HIRE, HIRE.minusDays(1), PersonnelStatus.ACTIVE))
        .hasFieldOrPropertyWithValue("code", "PERSONNEL_DATES_INVALID");
    PersonnelService.requireDates(HIRE, HIRE, PersonnelStatus.LEFT);
    PersonnelService.requireDates(null, HIRE, PersonnelStatus.LEFT);
    PersonnelService.requireDates(HIRE, null, PersonnelStatus.ACTIVE);
  }

  @Test
  void nationalIdAndIbanAreNormalizedOrRejected() {
    assertThat(PersonnelService.normalizeNationalId(null)).isNull();
    assertThat(PersonnelService.normalizeNationalId("  ")).isNull();
    assertThat(PersonnelService.normalizeNationalId("100 000 001 46")).isEqualTo("10000000146");
    assertThatThrownBy(() -> PersonnelService.normalizeNationalId("12345678901"))
        .hasFieldOrPropertyWithValue("code", "NATIONAL_ID_INVALID");

    assertThat(PersonnelService.normalizeIban(null)).isNull();
    assertThat(PersonnelService.normalizeIban("")).isNull();
    assertThat(PersonnelService.normalizeIban("tr33 0006-1005 1978 6457 8413 26"))
        .isEqualTo("TR330006100519786457841326");
    assertThatThrownBy(() -> PersonnelService.normalizeIban("TR330006100519786457841327"))
        .hasFieldOrPropertyWithValue("code", "IBAN_INVALID");
  }

  @Test
  void sortIsWhitelisted() {
    assertThat(PersonnelService.orderBy(null)).isEqualTo("p.full_name asc");
    assertThat(PersonnelService.orderBy(Sort.unsorted())).isEqualTo("p.full_name asc");
    assertThat(
            PersonnelService.orderBy(
                Sort.by(Sort.Order.desc("hireDate"), Sort.Order.asc("fullName"))))
        .isEqualTo("p.hire_date desc, p.full_name asc");
    assertThatThrownBy(() -> PersonnelService.orderBy(Sort.by("nationalIdHash")))
        .hasFieldOrPropertyWithValue("code", "SORT_INVALID");
  }
}
