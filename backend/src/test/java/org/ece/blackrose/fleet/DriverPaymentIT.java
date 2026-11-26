package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * P4b-B2a sürücüye basit ödeme (K-3; P8-B2'den beri maaş türleri kapalı): prim/harcırah ödemesiyle
 * aynı tutarda tahakkuk (ALACAK) yazılır, sürücü carisi sıfır kalır; ters kayıtta ikisi de ters
 * çevrilir.
 */
class DriverPaymentIT extends DriverAdvanceSupport {

  private static final String FLEET = "/api/v1/fleet";

  @Test
  void bonusPaymentWritesAccrualSoBalanceStaysZeroAndReversalReversesBoth() throws Exception {
    World w = world("dpay");
    Drv d = linkedDriver(w, "S1");
    String fleet = userWith(w.t(), "filo", Set.of("FLEET_VIEW", "FLEET_EDIT"));
    String payer = userWith(w.t(), "odeyen", Set.of("FINANCE_VIEW", "FINANCE_PAYMENT_CREATE"));

    Map<String, Object> body = new HashMap<>();
    body.put("kind", "BONUS");
    body.put("money", money("10000"));
    body.put("fundAccountId", w.cash());
    body.put("date", TODAY.toString());
    body.put("note", "Kasım maaşı");

    as(w.t(), fleet, post(FLEET + "/drivers/" + d.id() + "/payments"), body)
        .andExpect(status().isForbidden());
    JsonNode paid =
        body(
            as(
                    w.t(),
                    payer,
                    post(FLEET + "/drivers/" + d.id() + "/payments")
                        .header("Idempotency-Key", "dp-1"),
                    body)
                .andExpect(status().isCreated()));
    assertThat(paid.get("kind").asText()).isEqualTo("BONUS");
    assertThat(paid.get("status").asText()).isEqualTo("POSTED");
    String settlement = paid.get("settlementId").asText();
    assertThat(balance(w, d.accountId())).isEqualByComparingTo("0");

    // Aynı anahtar tekrar yazmaz.
    JsonNode replay =
        body(
            as(
                    w.t(),
                    payer,
                    post(FLEET + "/drivers/" + d.id() + "/payments")
                        .header("Idempotency-Key", "dp-1"),
                    body)
                .andExpect(status().isCreated()));
    assertThat(replay.get("id").asText()).isEqualTo(paid.get("id").asText());

    JsonNode statement = statement(w, d.accountId());
    assertThat(statement.toString())
        .contains("Prim ödemesi")
        .contains("Prim tahakkuku")
        .contains("ödeyen: Kullanıcı odeyen");
    assertThat(rows(statement)).isEqualTo(2);

    // Avans tahakkuk yazmaz: bakiye avans kadar (eşik yok; finans onaylı kullanıcı öder).
    Map<String, Object> advance =
        Map.of(
            "branchId",
            w.branch(),
            "fundAccountId",
            w.cash(),
            "money",
            money("300"),
            "date",
            TODAY.toString());
    owner(w.t(), post(FLEET + "/drivers/" + d.id() + "/advances"), advance)
        .andExpect(status().isCreated());
    assertThat(balance(w, d.accountId())).isEqualByComparingTo("300");

    // Ödemenin ters kaydı tahakkuku da ters çevirir.
    owner(
            w.t(),
            post("/api/v1/finance/settlements/" + settlement + "/reverse"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());
    assertThat(balance(w, d.accountId())).isEqualByComparingTo("300");
    assertThat(rows(statement(w, d.accountId()))).isEqualTo(5);

    // P8-B2: maaş türleri kapandı; yeni kayıt 409, maaş ekranına yönlendirme.
    body.put("kind", "SALARY_OFFICIAL");
    as(w.t(), payer, post(FLEET + "/drivers/" + d.id() + "/payments"), body)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("SALARY_USE_PAYROLL"))
        .andExpect(jsonPath("$.details[0]").value("route=/personnel/payroll"));

    // Geçersiz tür 400; sıfır tutar 400.
    body.put("kind", "ADVANCE");
    as(w.t(), payer, post(FLEET + "/drivers/" + d.id() + "/payments"), body)
        .andExpect(status().isBadRequest());
    body.put("kind", "BONUS");
    body.put("money", money("0"));
    as(w.t(), payer, post(FLEET + "/drivers/" + d.id() + "/payments"), body)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").exists());
  }

  @Test
  void sourceManagedCorrectionAndOtherCompanyFundAreRefused() throws Exception {
    World w = world("dpay2");
    Drv d = linkedDriver(w, "S2");
    Map<String, Object> body = new HashMap<>();
    body.put("kind", "PER_DIEM");
    body.put("money", money("5000"));
    body.put("fundAccountId", w.cash());
    body.put("date", TODAY.toString());
    JsonNode paid =
        body(
            owner(w.t(), post(FLEET + "/drivers/" + d.id() + "/payments"), body)
                .andExpect(status().isCreated()));

    // Sürücü ödemesine bağlı mahsup "Düzenle" ile değiştirilemez; tahakkuk yetim kalırdı.
    Map<String, Object> replacement = new HashMap<>();
    replacement.put("method", "CASH");
    replacement.put("accountId", d.accountId());
    replacement.put("branchId", w.branch());
    replacement.put("fundAccountId", w.cash());
    replacement.put("money", money("5000"));
    replacement.put("date", TODAY.toString());
    owner(
            w.t(),
            post("/api/v1/finance/settlements/" + paid.get("settlementId").asText() + "/correct"),
            Map.of("replacement", replacement))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("SETTLEMENT_SOURCE_MANAGED"));

    // Avansa bağlı mahsup da düzenlenemez.
    JsonNode advance =
        body(
            owner(
                    w.t(),
                    post(FLEET + "/drivers/" + d.id() + "/advances"),
                    Map.of(
                        "branchId",
                        w.branch(),
                        "fundAccountId",
                        w.cash(),
                        "money",
                        money("300"),
                        "date",
                        TODAY.toString()))
                .andExpect(status().isCreated()));
    replacement.put("money", money("300"));
    owner(
            w.t(),
            post(
                "/api/v1/finance/settlements/" + advance.get("settlementId").asText() + "/correct"),
            Map.of("replacement", replacement))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("SETTLEMENT_SOURCE_MANAGED"));

    // Başka şirketin kasası: 422, hiçbir şey yazılmaz.
    String otherCompany =
        id(
            owner(
                w.t(),
                post("/api/v1/organization/companies"),
                Map.of(
                    "code",
                    "SIR2",
                    "title",
                    "Beta Lojistik AS",
                    "shortName",
                    "Beta",
                    "taxIdType",
                    "VKN")));
    String otherBranch =
        id(
            owner(
                w.t(),
                post("/api/v1/organization/branches"),
                Map.of("code", "B1", "name", "B1 Merkez", "companyId", otherCompany)));
    String otherCash = fund(w.t(), "KASA-B1", otherBranch);
    body.put("fundAccountId", otherCash);
    owner(w.t(), post(FLEET + "/drivers/" + d.id() + "/payments"), body)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("COMPANY_MISMATCH"));
    assertThat(balance(w, d.accountId())).isEqualByComparingTo("300");
  }

  private JsonNode statement(World w, String account) throws Exception {
    return body(
        mvc.perform(
                get("/api/v1/finance/accounts/" + account + "/statement")
                    .param("from", TODAY.minusDays(1).toString())
                    .param("to", TODAY.plusDays(1).toString())
                    .param("size", "50")
                    .with(asOwner(w.t())))
            .andExpect(status().isOk()));
  }

  private static int rows(JsonNode statement) {
    return (int) statement.get("totalElements").asLong();
  }
}
