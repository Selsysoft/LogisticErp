package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * K9 (Paket 17) 9.19 taksitli avans ve 9.9 sürekli kesinti bilgisi. Plan yalnız mahsup sırasını ve
 * tutarını belirler: avans tek seferde cariye borç yazılmıştır, plan işlemleri defter satırı
 * yazmaz. Mahsup önerisinde yalnız vadesi gelen taksit önerilir; plan değişikliği ve erken kapama
 * kalan tutarı korur.
 */
class AdvanceInstallmentIT extends PersonnelFinanceSupport {

  private static final String ADVANCES = "/api/v1/fleet/advance-requests/";
  private static final YearMonth PERIOD = YearMonth.from(TODAY).minusMonths(1);
  private static final YearMonth NEXT = PERIOD.plusMonths(1);

  @Test
  void taksitToplamiAvansaEsitVadesiGelenTaksitOnerilirPlanDegisikligiVeErkenKapama()
      throws Exception {
    World w = world("tks1");
    String driver = driverRecord(w.t(), "TK", w.branch());
    String card = cardOfDriver(w, driver);
    String account = accountOf(w, driver);
    define(w, card, "15000", "15000", PERIOD.minusMonths(1));
    String advance = advance(w, driver, "5000");
    List<String> ledgerBefore = ledger(w, account);

    // Plan yok: açık tutar avansın tamamı.
    JsonNode empty = plan(w, advance);
    assertThat(empty.get("installments")).isEmpty();
    assertThat(empty.get("open").decimalValue()).isEqualByComparingTo("5000");

    // Yetki ve doğrulama.
    String viewer = userWith(w.t(), "bordrogoren", Set.of("PAYROLL_VIEW"));
    as(w.t(), viewer, put(ADVANCES + advance + "/installments"), planBody(PERIOD, 3, null))
        .andExpect(status().isForbidden());
    String stranger = userWith(w.t(), "yabanci", Set.of("CRM_VIEW"));
    as(w.t(), stranger, get(ADVANCES + advance + "/installments"), null)
        .andExpect(status().isForbidden());
    owner(w.t(), put(ADVANCES + advance + "/installments"), planBody(PERIOD, 0, null))
        .andExpect(status().isBadRequest());
    owner(
            w.t(),
            put(ADVANCES + advance + "/installments"),
            planBody(PERIOD, 2, List.of("1000", "1000")))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("INSTALLMENT_TOTAL_MISMATCH"));
    owner(
            w.t(),
            post(ADVANCES + advance + "/installments/close-early"),
            Map.of("period", NEXT.toString()))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("INSTALLMENT_PLAN_NONE"));

    // 3 taksit: toplam avansa eşit, kuruş farkı son taksitte.
    JsonNode planned =
        body(
            owner(w.t(), put(ADVANCES + advance + "/installments"), planBody(PERIOD, 3, null))
                .andExpect(status().isOk()));
    assertThat(amounts(planned)).containsExactly("1666.66", "1666.66", "1666.68");
    assertThat(sum(planned)).isEqualByComparingTo("5000");
    assertThat(planned.get("installments").get(0).get("period").asText())
        .isEqualTo(PERIOD.toString());
    assertThat(planned.get("installments").get(2).get("period").asText())
        .isEqualTo(PERIOD.plusMonths(2).toString());

    // Mahsup önerisi: yalnız vadesi gelen taksit.
    JsonNode hint = advanceHint(w, card, PERIOD, advance);
    assertThat(hint.get("planned").asBoolean()).isTrue();
    assertThat(hint.get("suggested").decimalValue()).isEqualByComparingTo("1666.66");
    assertThat(hint.get("open").decimalValue()).isEqualByComparingTo("5000");
    assertThat(advanceHint(w, card, NEXT, advance).get("suggested").decimalValue())
        .isEqualByComparingTo("3333.32");

    // Ek ödemede ilk taksit mahsup edilir; sonra bu dönemde öneri kalmaz.
    owner(
            w.t(),
            post(PAYROLL + "/accruals"),
            Map.of("period", PERIOD.toString(), "personnelIds", List.of(card)))
        .andExpect(status().isOk());
    Map<String, Object> cash = new HashMap<>();
    cash.put("personnelId", card);
    cash.put("period", PERIOD.toString());
    cash.put("part", "CASH");
    cash.put("fundAccountId", w.cash());
    cash.put("date", TODAY.toString());
    cash.put("advances", List.of(Map.of("advanceId", advance, "amount", "1666.66")));
    owner(w.t(), post(PAYROLL + "/payments"), cash).andExpect(status().isCreated());
    assertThat(advanceHint(w, card, PERIOD, advance).get("suggested").decimalValue())
        .isEqualByComparingTo("0");
    assertThat(advanceHint(w, card, NEXT, advance).get("suggested").decimalValue())
        .isEqualByComparingTo("1666.66");
    JsonNode afterOffset = plan(w, advance);
    assertThat(afterOffset.get("used").decimalValue()).isEqualByComparingTo("1666.66");
    assertThat(afterOffset.get("installments").get(0).get("state").asText()).isEqualTo("PAID");
    assertThat(afterOffset.get("installments").get(1).get("state").asText()).isEqualTo("OPEN");

    // Plan değişikliği: kalan 3.333,34 iki taksite; mahsup edilmiş kısım korunur.
    JsonNode replanned =
        body(
            owner(w.t(), put(ADVANCES + advance + "/installments"), planBody(NEXT, 2, null))
                .andExpect(status().isOk()));
    assertThat(amounts(replanned)).containsExactly("1666.66", "1666.67", "1666.67");
    assertThat(replanned.get("installments").get(0).get("settled").asBoolean()).isTrue();
    assertThat(sum(replanned)).isEqualByComparingTo("5000");
    assertThat(advanceHint(w, card, NEXT, advance).get("suggested").decimalValue())
        .isEqualByComparingTo("1666.67");

    // Erken kapama: kalan tutarın tamamı verilen dönemde vadeli.
    JsonNode closed =
        body(
            owner(
                    w.t(),
                    post(ADVANCES + advance + "/installments/close-early"),
                    Map.of("period", NEXT.toString()))
                .andExpect(status().isOk()));
    assertThat(amounts(closed)).containsExactly("1666.66", "3333.34");
    assertThat(advanceHint(w, card, NEXT, advance).get("suggested").decimalValue())
        .isEqualByComparingTo("3333.34");

    // Mali izni olmayan plan yazamaz; tamamı mahsup edilmiş avansta planlanacak tutar yok.
    String noMoney = userWith(w.t(), "bordromali", Set.of("PAYROLL_VIEW", "PAYROLL_MANAGE"));
    as(w.t(), noMoney, put(ADVANCES + advance + "/installments"), planBody(NEXT, 1, null))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("FINANCIAL_VIEW_REQUIRED"));
    JsonNode masked =
        body(
            as(w.t(), noMoney, get(ADVANCES + advance + "/installments"), null)
                .andExpect(status().isOk()));
    assertThat(masked.get("open").isNull()).isTrue();
    String small = advance(w, driver, "100");
    Map<String, Object> next = new HashMap<>(cash);
    next.put("period", NEXT.toString());
    next.put("advances", List.of(Map.of("advanceId", small, "amount", "100")));
    owner(
            w.t(),
            post(PAYROLL + "/accruals"),
            Map.of("period", NEXT.toString(), "personnelIds", List.of(card)))
        .andExpect(status().isOk());
    owner(w.t(), post(PAYROLL + "/payments"), next).andExpect(status().isCreated());
    owner(w.t(), put(ADVANCES + small + "/installments"), planBody(NEXT, 1, null))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("INSTALLMENT_NOTHING_OPEN"));

    // Plan işlemleri defter satırı yazmadı (avans borcu tek kayıt, mahsup yalnız ödemede).
    List<String> ledgerAfter = ledger(w, account);
    assertThat(ledgerAfter).containsAll(ledgerBefore);
    assertThat(ledgerAfter.stream().filter(r -> r.startsWith("INSTALLMENT")).toList()).isEmpty();
  }

  @Test
  void surekliKesintiBilgiOlarakTutulurOneriEkranindaGorunurHesabaGirmez() throws Exception {
    World w = world("tks2");
    String driver = driverRecord(w.t(), "SK", w.branch());
    String card = cardOfDriver(w, driver);
    String base = PERSONNEL + "/" + card + "/standing-deductions";

    String viewer = userWith(w.t(), "pgoren", Set.of("PERSONNEL_VIEW"));
    Map<String, Object> body = new HashMap<>();
    body.put("kind", "GARNISHMENT");
    body.put("monthlyAmount", "1500");
    body.put("currency", "TRY");
    body.put("fileNo", "2025/77 E.");
    body.put("description", "İstanbul 5. İcra");
    body.put("startPeriod", PERIOD.toString());
    as(w.t(), viewer, post(base), body).andExpect(status().isForbidden());
    owner(w.t(), post(base), Map.of("kind", "NOPE")).andExpect(status().isBadRequest());
    owner(w.t(), post(base), Map.of("kind", "OTHER", "monthlyAmount", "10"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("STANDING_DEDUCTION_CURRENCY_REQUIRED"));
    String id = id(owner(w.t(), post(base), body));

    // Görüntüleyen listeyi görür; mali izni yoksa tutar boş.
    JsonNode seen = body(as(w.t(), viewer, get(base), null).andExpect(status().isOk()));
    assertThat(seen).hasSize(1);
    assertThat(seen.get(0).get("monthlyAmount").isNull()).isTrue();
    assertThat(seen.get(0).get("fileNo").asText()).isEqualTo("2025/77 E.");

    // Mahsup önerisinde bilgi olarak görünür; dönem dışında görünmez.
    JsonNode hints = hints(w, card, PERIOD);
    assertThat(hints.get("standingDeductions")).hasSize(1);
    assertThat(hints.get("standingDeductions").get(0).get("monthlyAmount").decimalValue())
        .isEqualByComparingTo("1500");
    assertThat(hints(w, card, PERIOD.minusMonths(1)).get("standingDeductions")).isEmpty();

    // Pasife alınınca öneri ekranından düşer; kayıt durur.
    body.put("active", false);
    owner(w.t(), put(PERSONNEL + "/standing-deductions/" + id), body)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(false));
    assertThat(hints(w, card, PERIOD).get("standingDeductions")).isEmpty();
    assertThat(body(owner(w.t(), get(base), null))).hasSize(1);

    // Dönem aralığı ve bilinmeyen kayıt.
    Map<String, Object> range = new HashMap<>(body);
    range.put("startPeriod", NEXT.toString());
    range.put("endPeriod", PERIOD.toString());
    owner(w.t(), put(PERSONNEL + "/standing-deductions/" + id), range)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("PERIOD_RANGE_INVALID"));
    owner(w.t(), put(PERSONNEL + "/standing-deductions/" + java.util.UUID.randomUUID()), body)
        .andExpect(status().isNotFound());

    // Sürücü olmayan personelde avans önerisi yok.
    Map<String, Object> office = new HashMap<>();
    office.put("fullName", "Muhasebe Personeli");
    office.put("position", "Muhasebe");
    office.put("branchId", w.branch());
    String clerk = id(owner(w.t(), post(PERSONNEL), office));
    assertThat(hints(w, clerk, PERIOD).get("advances")).isEmpty();
    owner(
            w.t(),
            get(PAYROLL + "/offset-hints")
                .param("personnelId", java.util.UUID.randomUUID().toString())
                .param("period", PERIOD.toString()),
            null)
        .andExpect(status().isNotFound());
  }

  // --- yardımcılar

  private JsonNode plan(World w, String advance) throws Exception {
    return body(
        owner(w.t(), get(ADVANCES + advance + "/installments"), null).andExpect(status().isOk()));
  }

  private JsonNode hints(World w, String card, YearMonth period) throws Exception {
    return body(
        owner(
                w.t(),
                get(PAYROLL + "/offset-hints")
                    .param("personnelId", card)
                    .param("period", period.toString()),
                null)
            .andExpect(status().isOk()));
  }

  private JsonNode advanceHint(World w, String card, YearMonth period, String advance)
      throws Exception {
    for (JsonNode h : hints(w, card, period).get("advances")) {
      if (advance.equals(h.get("advanceId").asText())) {
        return h;
      }
    }
    throw new IllegalStateException("öneri yok: " + advance);
  }

  private static Map<String, Object> planBody(YearMonth start, int count, List<String> amounts) {
    Map<String, Object> body = new HashMap<>();
    body.put("startPeriod", start.toString());
    body.put("count", count);
    if (amounts != null) {
      body.put("amounts", amounts);
    }
    return body;
  }

  private static List<String> amounts(JsonNode plan) {
    return java.util.stream.StreamSupport.stream(plan.get("installments").spliterator(), false)
        .map(n -> n.get("amount").decimalValue().setScale(2).toPlainString())
        .toList();
  }

  private static BigDecimal sum(JsonNode plan) {
    BigDecimal total = BigDecimal.ZERO;
    for (JsonNode n : plan.get("installments")) {
      total = total.add(n.get("amount").decimalValue());
    }
    return total;
  }
}
