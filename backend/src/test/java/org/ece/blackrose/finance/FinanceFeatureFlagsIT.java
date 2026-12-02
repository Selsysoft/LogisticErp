package org.ece.blackrose.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * K10 kiracı özellik bayrakları (kullanıcı kararı 2026-12-01; V97): {@code creditFeaturesEnabled}
 * ve {@code paymentPlanningEnabled} finans ayarında, ikisi de varsayılan kapalı. Yalnız
 * FINANCE_MANAGE değiştirir; gönderilmeyen bayrak değişmez (eski istemci yalnız {@code
 * allowSelfApproval} gönderir). Her değişiklik denetime yazılır.
 */
class FinanceFeatureFlagsIT extends SettlementTestSupport {

  private static final String SETTINGS = FINANCE + "/settings";

  @Test
  void bayraklarVarsayilanKapaliYoneticiAcarEskiIstemciBozmaz() throws Exception {
    World w = world("ffl");
    send(w.t(), null, get(SETTINGS))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.creditFeaturesEnabled").value(false))
        .andExpect(jsonPath("$.paymentPlanningEnabled").value(false));

    sendJson(
            w.t(),
            null,
            put(SETTINGS),
            Map.of("allowSelfApproval", true, "paymentPlanningEnabled", true))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.allowSelfApproval").value(true))
        .andExpect(jsonPath("$.paymentPlanningEnabled").value(true))
        .andExpect(jsonPath("$.creditFeaturesEnabled").value(false));
    assertThat(audits(w, "FINANCE_SETTINGS_UPDATED", "paymentPlanningEnabled")).isEqualTo(1);
    assertThat(audits(w, "FINANCE_SETTINGS_UPDATED", "creditFeaturesEnabled")).isZero();

    // Eski istemci (Tanımlar ekranı yalnız allowSelfApproval): bayraklar korunur.
    sendJson(w.t(), null, put(SETTINGS), Map.of("allowSelfApproval", false))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.allowSelfApproval").value(false))
        .andExpect(jsonPath("$.paymentPlanningEnabled").value(true));

    sendJson(w.t(), null, put(SETTINGS), Map.of("creditFeaturesEnabled", true))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.creditFeaturesEnabled").value(true))
        .andExpect(jsonPath("$.allowSelfApproval").value(false));

    // Okuma FINANCE_VIEW; değiştirme FINANCE_MANAGE (ACCOUNTING'de yok).
    String accounting = userWithRole(w, "muh", "ACCOUNTING");
    send(w.t(), accounting, get(SETTINGS))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.creditFeaturesEnabled").value(true));
    sendJson(w.t(), accounting, put(SETTINGS), Map.of("paymentPlanningEnabled", false))
        .andExpect(status().isForbidden());
  }
}
