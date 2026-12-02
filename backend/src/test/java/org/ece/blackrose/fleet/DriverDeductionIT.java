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
 * K9 (Paket 17) haciz/icra kesintisi (14 §5.4): şirketin sürücü adına ödediği tutar sürücü carisine
 * BORÇ. Kasadan ödenirse tek settlement hem fon çıkışını hem cari borcunu yazar; ödemesiz kayıt
 * LedgerService ile yazılır. Aynı anahtar tek kayıt; iptal ters kayıttır; sürücü dökümünde ayrı
 * tür.
 */
class DriverDeductionIT extends PersonnelFinanceSupport {

  private static final String FLEET = "/api/v1/fleet";

  @Test
  void hacizOdemesiSuruceCarisineBorcTekIslemIdempotentTersKayitlaIptal() throws Exception {
    World w = world("ded1");
    String driver = driverRecord(w.t(), "HC", w.branch());
    String account = accountOf(w, driver);
    String url = FLEET + "/drivers/" + driver + "/deductions";

    Map<String, Object> paid = new HashMap<>();
    paid.put("kind", "GARNISHMENT");
    paid.put("money", money("2500"));
    paid.put("date", TODAY.toString());
    paid.put("description", "İcra dairesine ödeme");
    paid.put("fileNo", "2026/123 E.");
    paid.put("fundAccountId", w.cash());

    // Yetki: filo kullanıcısı yazamaz; maaş yöneticisi ödemeli kayıt açamaz (ödeme izni yok).
    String fleet = userWith(w.t(), "filo", Set.of("FLEET_VIEW", "FLEET_EDIT"));
    as(w.t(), fleet, post(url), paid).andExpect(status().isForbidden());
    String payroll =
        userWith(w.t(), "bordro", Set.of("PAYROLL_VIEW", "PAYROLL_MANAGE", "FINANCIAL_VIEW"));
    as(w.t(), payroll, post(url), paid)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PAYMENT_PERMISSION_REQUIRED"));
    owner(w.t(), post(url), Map.of("kind", "GARNISHMENT", "money", money("10")))
        .andExpect(status().isBadRequest());

    // Ödemeli haciz: settlement + cari borç tek işlemde; aynı anahtar aynı kaydı döner.
    JsonNode first =
        body(
            owner(w.t(), post(url).header("Idempotency-Key", "ded-1"), paid)
                .andExpect(status().isCreated()));
    assertThat(first.get("status").asText()).isEqualTo("POSTED");
    assertThat(first.get("settlementId").isNull()).isFalse();
    JsonNode replay =
        body(
            owner(w.t(), post(url).header("Idempotency-Key", "ded-1"), paid)
                .andExpect(status().isCreated()));
    assertThat(replay.get("id").asText()).isEqualTo(first.get("id").asText());
    assertThat(balance(w, account)).isEqualByComparingTo("2500");
    assertThat(ledger(w, account)).containsExactly("SETTLEMENT:DEBIT:2500");

    // Ödemesiz kesinti: yalnız cari borç (LedgerService, kaynak DRIVER_DEDUCTION).
    Map<String, Object> other = new HashMap<>(paid);
    other.remove("fundAccountId");
    other.put("kind", "OTHER");
    other.put("money", money("300"));
    other.put("description", "Trafik cezası payı");
    other.remove("fileNo");
    JsonNode second = body(as(w.t(), payroll, post(url), other).andExpect(status().isCreated()));
    assertThat(second.get("settlementId").isNull()).isTrue();
    assertThat(balance(w, account)).isEqualByComparingTo("2800");
    assertThat(ledger(w, account))
        .containsExactlyInAnyOrder("SETTLEMENT:DEBIT:2500", "DRIVER_DEDUCTION:DEBIT:300");

    // Liste ve sürücü dökümünde ayrı tür.
    JsonNode list = body(owner(w.t(), get(url), null).andExpect(status().isOk()));
    assertThat(list).hasSize(2);
    JsonNode garnishments =
        body(
            owner(
                    w.t(),
                    get(FLEET + "/drivers/" + driver + "/ledger")
                        .param("from", TODAY.minusDays(5).toString())
                        .param("to", TODAY.toString())
                        .param("type", "GARNISHMENT"),
                    null)
                .andExpect(status().isOk()));
    assertThat(garnishments.get("content")).hasSize(1);
    assertThat(garnishments.get("content").get(0).get("reference").asText())
        .isEqualTo("2026/123 E.");
    assertThat(garnishments.get("content").get(0).get("amountTl").decimalValue())
        .isEqualByComparingTo("2500");

    // İptal: tarih kayıttan önce olamaz; ödemesiz kesinti defterden ters çevrilir.
    String reverse2 = FLEET + "/driver-deductions/" + second.get("id").asText() + "/reverse";
    owner(w.t(), post(reverse2), Map.of("date", TODAY.minusDays(1).toString()))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("DEDUCTION_REVERSE_DATE_INVALID"));
    as(w.t(), fleet, post(reverse2), Map.of("date", TODAY.toString()))
        .andExpect(status().isForbidden());
    owner(w.t(), post(reverse2), Map.of("date", TODAY.toString(), "reason", "Hatalı"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("REVERSED"));
    owner(w.t(), post(reverse2), Map.of("date", TODAY.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("REVERSED"));
    assertThat(balance(w, account)).isEqualByComparingTo("2500");

    // Ödemeli kesintiyi ödeme izni olmayan iptal edemez.
    as(
            w.t(),
            payroll,
            post(FLEET + "/driver-deductions/" + first.get("id").asText() + "/reverse"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("PAYMENT_PERMISSION_REQUIRED"));

    // Ödemeli haciz iptali settlement'ı ters çevirir (fon ve cari birlikte).
    owner(
            w.t(),
            post(FLEET + "/driver-deductions/" + first.get("id").asText() + "/reverse"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("REVERSED"));
    assertThat(balance(w, account)).isEqualByComparingTo("0");
    assertThat(
            jdbc.queryForObject(
                "select status from \"%s\".settlement where id = ?::uuid".formatted(schema(w)),
                String.class,
                first.get("settlementId").asText()))
        .isEqualTo("REVERSED");

    // Finans ekranından ters çevrilen ödeme kesintiyi de iptal eder (olay).
    JsonNode third =
        body(
            owner(w.t(), post(url).header("Idempotency-Key", "ded-3"), paid)
                .andExpect(status().isCreated()));
    owner(
            w.t(),
            post("/api/v1/finance/settlements/" + third.get("settlementId").asText() + "/reverse"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());
    JsonNode after = body(owner(w.t(), get(url), null).andExpect(status().isOk()));
    for (JsonNode row : after) {
      if (third.get("id").asText().equals(row.get("id").asText())) {
        assertThat(row.get("status").asText()).isEqualTo("REVERSED");
      }
    }
    assertThat(balance(w, account)).isEqualByComparingTo("0");

    // Tutar sıfır olamaz; anahtar başka sürücüde kullanılamaz; bilinmeyen kesinti 404.
    Map<String, Object> zero = new HashMap<>(other);
    zero.put("money", money("0"));
    owner(w.t(), post(url), zero)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("AMOUNT_INVALID"));
    String second2 = driverRecord(w.t(), "HD", w.branch());
    owner(
            w.t(),
            post(FLEET + "/drivers/" + second2 + "/deductions").header("Idempotency-Key", "ded-1"),
            paid)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
    owner(
            w.t(),
            post(FLEET + "/driver-deductions/" + java.util.UUID.randomUUID() + "/reverse"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isNotFound());

    // Bilinmeyen sürücü 404.
    owner(w.t(), post(FLEET + "/drivers/" + java.util.UUID.randomUUID() + "/deductions"), other)
        .andExpect(status().isNotFound());
  }

  @Test
  void sinirliKullaniciBaskaIsYerininSurucusuneKesintiYazamaz() throws Exception {
    World w = world("ded2");
    String other = newBranch(w.t(), "B2");
    String foreign = driverRecord(w.t(), "YB", other);
    String limited =
        limitedUser(
            w, "sinirli", Set.of("PAYROLL_VIEW", "PAYROLL_MANAGE", "FINANCIAL_VIEW", "FLEET_VIEW"));
    Map<String, Object> body = new HashMap<>();
    body.put("kind", "GARNISHMENT");
    body.put("money", money("100"));
    body.put("date", TODAY.toString());
    body.put("description", "İcra");
    as(w.t(), limited, post(FLEET + "/drivers/" + foreign + "/deductions"), body)
        .andExpect(status().isForbidden());
    as(w.t(), limited, get(FLEET + "/drivers/" + foreign + "/deductions"), null)
        .andExpect(status().isForbidden());
  }
}
