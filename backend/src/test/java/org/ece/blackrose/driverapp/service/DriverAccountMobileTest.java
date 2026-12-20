package org.ece.blackrose.driverapp.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.ece.blackrose.identity.service.AccountMailer;
import org.junit.jupiter.api.Test;

/**
 * Toplu hesap kullanıcı adının telefon kuralı ve yer tutucu adrese posta gitmemesi (SFR-F12-003).
 */
class DriverAccountMobileTest {

  @Test
  void normalizesTurkishMobileNumbers() {
    assertThat(DriverAccountService.mobile("0532 123 45 67")).isEqualTo("5321234567");
    assertThat(DriverAccountService.mobile("+90 (532) 123-45-67")).isEqualTo("5321234567");
    assertThat(DriverAccountService.mobile("5321234567")).isEqualTo("5321234567");
  }

  @Test
  void rejectsLandlinesShortAndMissingNumbers() {
    assertThat(DriverAccountService.mobile("0212 123 45 67")).isNull();
    assertThat(DriverAccountService.mobile("532123")).isNull();
    assertThat(DriverAccountService.mobile(null)).isNull();
  }

  @Test
  void placeholderAddressIsNotDeliverable() {
    assertThat(AccountMailer.deliverable("sofor5321234567@sofor.invalid")).isFalse();
    assertThat(AccountMailer.deliverable("ali@firma.com")).isTrue();
  }
}
