package org.ece.blackrose.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

/** P5-B1: mali alan maskesinin tek karar noktası. */
class FinancialMaskTest {

  @AfterEach
  void tearDown() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void izinliKullaniciTutariGorur() {
    login("FINANCIAL_VIEW", "SHIPMENT_VIEW");

    assertThat(FinancialMask.visible()).isTrue();
    assertThat(FinancialMask.value(BigDecimal.TEN)).isEqualTo(BigDecimal.TEN);
  }

  @Test
  void izinsizKullanicidaTutarYok() {
    login("SHIPMENT_VIEW", "FINANCE_VIEW");

    assertThat(FinancialMask.visible()).isFalse();
    assertThat(FinancialMask.value(BigDecimal.TEN)).isNull();
  }

  @Test
  void oturumsuzSistemIsiMaskelenmez() {
    SecurityContextHolder.clearContext();

    assertThat(FinancialMask.visible()).isTrue();
    assertThat(FinancialMask.value("x")).isEqualTo("x");
  }

  private static void login(String... authorities) {
    SecurityContextHolder.getContext()
        .setAuthentication(new TestingAuthenticationToken("kullanici", null, authorities));
  }
}
