package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * P8-B2 maaş hesapla, tahakkuk ve ödeme (9.8, 9.3, 9.28, 9.1). Tahakkuk iki parça (Ana ödeme =
 * resmi, Ek ödeme = elden) personel carisine ALACAK; izin kesintisi eldenden düşer, aşan kısım
 * sonraki aya borç; avans/borç mahsubu yalnız eşleşme kaydıdır (defter satırı yazmaz); prim ödemede
 * yazılır. 02 karar 39 kabul örneği rakamları birebir doğrulanır.
 */
class PayrollIT extends DriverAdvanceSupport {

  private static final String PERSONNEL = "/api/v1/personnel";
  private static final String PAYROLL = PERSONNEL + "/payroll";
  private static final YearMonth PERIOD = YearMonth.from(TODAY).minusMonths(1);
  private static final YearMonth NEXT = PERIOD.plusMonths(1);

  @Autowired JdbcTemplate jdbc;
  @Autowired TenantRepository tenants;

  @Test
  void kabulOrnegiMehmetAliTahakkukKesintiAvansPrimVeBakiyeSifir() throws Exception {
    World w = world("pay1");
    String driver = driverRecord(w.t(), "MA", w.branch());
    String card = cardOfDriver(w, driver);
    String account = accountOf(w, driver);
    define(w, card, "15000", "15000");
    leave(w, driver, "UNPAID", PERIOD.atDay(10), PERIOD.atDay(11));
    leave(w, driver, "PAID", PERIOD.atDay(20), PERIOD.atDay(20)); // ücretli izin kesmez
    String advance = advance(w, driver, "5000");
    assertThat(balance(w, account)).isEqualByComparingTo("5000");

    // Yetki: yalnız görüntüleyen hesaplayamaz; izinsiz liste göremez.
    String viewer = userWith(w.t(), "goren", Set.of("PAYROLL_VIEW"));
    String stranger = userWith(w.t(), "yabanci", Set.of("FINANCE_VIEW"));
    as(w.t(), viewer, post(PAYROLL + "/accruals"), accrue(card)).andExpect(status().isForbidden());
    as(w.t(), stranger, get(PAYROLL).param("period", PERIOD.toString()), null)
        .andExpect(status().isForbidden());

    // Maaş hesapla: iki parça; ikinci çağrı aynı satırları döner.
    JsonNode first =
        body(owner(w.t(), post(PAYROLL + "/accruals"), accrue(card)).andExpect(status().isOk()));
    JsonNode again =
        body(owner(w.t(), post(PAYROLL + "/accruals"), accrue(card)).andExpect(status().isOk()));
    assertThat(first.size()).isEqualTo(2);
    assertThat(ids(again)).containsExactlyInAnyOrderElementsOf(ids(first));
    assertThat(ledgerRows(w, account, "SALARY_ACCRUAL")).hasSize(2);

    // Liste: kesinti önizlemesi ve açık avans; ödeme yok.
    JsonNode row = row(w, card);
    assertThat(row.get("official").decimalValue()).isEqualByComparingTo("15000");
    assertThat(row.get("cash").decimalValue()).isEqualByComparingTo("15000");
    assertThat(row.get("deduction").decimalValue()).isEqualByComparingTo("2000");
    assertThat(row.get("leaveDays").asInt()).isEqualTo(2);
    assertThat(row.get("openAdvance").decimalValue()).isEqualByComparingTo("5000");
    assertThat(row.get("remaining").decimalValue()).isEqualByComparingTo("28000");
    assertThat(row.get("status").asText()).isEqualTo("ACCRUED");

    // Avans resmi satıra bağlanamaz.
    Map<String, Object> official = pay(w, card, PERIOD, "OFFICIAL");
    official.put("advances", List.of(Map.of("advanceId", advance, "amount", "5000")));
    owner(w.t(), post(PAYROLL + "/payments"), official)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SALARY_OFFSET_OFFICIAL"));
    official.remove("advances");

    // Resmi ödeme (banka yolu: SettlementService); çift gönderim tek kayıt.
    as(w.t(), viewer, post(PAYROLL + "/payments"), official).andExpect(status().isForbidden());
    JsonNode paidOfficial =
        body(
            owner(w.t(), post(PAYROLL + "/payments").header("Idempotency-Key", "pay1-o"), official)
                .andExpect(status().isCreated()));
    assertThat(paidOfficial.get("paidAmount").decimalValue()).isEqualByComparingTo("15000");
    JsonNode replay =
        body(
            owner(w.t(), post(PAYROLL + "/payments").header("Idempotency-Key", "pay1-o"), official)
                .andExpect(status().isCreated()));
    assertThat(replay.get("id").asText()).isEqualTo(paidOfficial.get("id").asText());
    owner(w.t(), post(PAYROLL + "/payments").header("Idempotency-Key", "pay1-o2"), official)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("SALARY_PART_ALREADY_PAID"));
    assertThat(row(w, card).get("status").asText()).isEqualTo("OFFICIAL_PAID");

    // Avans mahsubu açık avansı aşamaz.
    Map<String, Object> cash = pay(w, card, PERIOD, "CASH");
    cash.put("advances", List.of(Map.of("advanceId", advance, "amount", "5000.01")));
    owner(w.t(), post(PAYROLL + "/payments"), cash)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SALARY_ADVANCE_OFFSET_EXCEEDS"));

    // Elden: 15.000 − 2.000 kesinti − 5.000 avans + 3.000 prim = 11.000.
    cash.put("advances", List.of(Map.of("advanceId", advance, "amount", "5000")));
    cash.put("bonus", Map.of("amount", "3000", "note", "Kasım primi"));
    BigDecimal before = balance(w, account);
    JsonNode paidCash =
        body(
            owner(w.t(), post(PAYROLL + "/payments").header("Idempotency-Key", "pay1-c"), cash)
                .andExpect(status().isCreated()));
    assertThat(paidCash.get("paidAmount").decimalValue()).isEqualByComparingTo("11000");
    assertThat(paidCash.get("deduction").decimalValue()).isEqualByComparingTo("2000");
    assertThat(paidCash.get("carry").decimalValue()).isEqualByComparingTo("0");
    assertThat(paidCash.get("advanceOffset").decimalValue()).isEqualByComparingTo("5000");
    assertThat(paidCash.get("bonus").decimalValue()).isEqualByComparingTo("3000");
    assertThat(before)
        .isEqualByComparingTo("-10000"); // avans 5.000 − tahakkuk 30.000 + resmi 15.000

    // Cari ekstre birebir; avans mahsubu defter satırı yazmadı; bakiye sıfır.
    assertThat(ledger(w, account))
        .containsExactlyInAnyOrder(
            "SALARY_ACCRUAL:CREDIT:15000",
            "SALARY_ACCRUAL:CREDIT:15000",
            "SALARY_BONUS:CREDIT:3000",
            "SALARY_DEDUCTION:DEBIT:2000",
            "SETTLEMENT:DEBIT:15000",
            "SETTLEMENT:DEBIT:11000",
            "SETTLEMENT:DEBIT:5000");
    assertThat(balance(w, account)).isEqualByComparingTo("0");

    JsonNode done = row(w, card);
    assertThat(done.get("status").asText()).isEqualTo("PAID");
    assertThat(done.get("openAdvance").decimalValue()).isEqualByComparingTo("0");
    assertThat(done.get("advanceOffset").decimalValue()).isEqualByComparingTo("5000");
    assertThat(done.get("bonus").decimalValue()).isEqualByComparingTo("3000");
    assertThat(done.get("paid").decimalValue()).isEqualByComparingTo("26000");
    assertThat(done.get("remaining").decimalValue()).isEqualByComparingTo("0");

    // Ödenmiş parçanın tahakkuku değiştirilemez.
    owner(
            w.t(),
            put(PAYROLL + "/accruals/" + paidOfficial.get("accrualId").asText()),
            Map.of("amount", "16000"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("SALARY_ACCRUAL_PAID"));

    // Elden ödemenin ters kaydı: prim ve kesinti ters çevrilir, mahsup serbest kalır.
    owner(
            w.t(),
            post(
                "/api/v1/finance/settlements/"
                    + paidCash.get("settlementId").asText()
                    + "/reverse"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());
    JsonNode reopened = row(w, card);
    assertThat(reopened.get("status").asText()).isEqualTo("OFFICIAL_PAID");
    assertThat(reopened.get("openAdvance").decimalValue()).isEqualByComparingTo("5000");
    assertThat(balance(w, account)).isEqualByComparingTo("-10000");
  }

  @Test
  void kesintiEldeniAsincaEldenSifirFarkSonrakiAyaBorcDevreder() throws Exception {
    World w = world("pay2");
    String driver = driverRecord(w.t(), "KS", w.branch());
    String card = cardOfDriver(w, driver);
    String account = accountOf(w, driver);
    define(w, card, "15000", "1000");
    leave(w, driver, "UNPAID", PERIOD.atDay(3), PERIOD.atDay(4));

    owner(w.t(), post(PAYROLL + "/accruals"), accrue(card)).andExpect(status().isOk());
    owner(w.t(), post(PAYROLL + "/payments"), pay(w, card, PERIOD, "OFFICIAL"))
        .andExpect(status().isCreated());
    JsonNode cash =
        body(
            owner(w.t(), post(PAYROLL + "/payments"), pay(w, card, PERIOD, "CASH"))
                .andExpect(status().isCreated()));
    // 16.000 / 30 × 2 = 1.066,67: 1.000 eldenden, 66,67 sonraki aya borç; elden 0 ödenir.
    assertThat(cash.get("deduction").decimalValue()).isEqualByComparingTo("1000");
    assertThat(cash.get("carry").decimalValue()).isEqualByComparingTo("66.67");
    assertThat(cash.get("paidAmount").decimalValue()).isEqualByComparingTo("0");
    assertThat(cash.get("settlementId").isNull()).isTrue();
    assertThat(ledger(w, account))
        .contains("SALARY_DEDUCTION:DEBIT:1000", "SALARY_DEDUCTION_CARRY:DEBIT:66.67");
    assertThat(balance(w, account)).isEqualByComparingTo("66.67");

    // Kasadan çıkışı 0 olan ödeme de geri alınabilir: kesinti ve devir ters çevrilir.
    String viewer = userWith(w.t(), "bordrogoren", Set.of("PAYROLL_VIEW"));
    String reverseUrl = PAYROLL + "/payments/" + cash.get("id").asText() + "/reverse";
    as(w.t(), viewer, post(reverseUrl), Map.of("date", TODAY.toString()))
        .andExpect(status().isForbidden());
    owner(w.t(), post(reverseUrl), Map.of("date", TODAY.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("REVERSED"));
    assertThat(balance(w, account)).isEqualByComparingTo("-1000");
    owner(w.t(), post(reverseUrl), Map.of("date", TODAY.toString()))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("SALARY_PAYMENT_NOT_POSTED"));
    owner(
            w.t(),
            post(PAYROLL + "/payments/" + UUID.randomUUID() + "/reverse"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isNotFound());
    owner(w.t(), post(PAYROLL + "/payments"), pay(w, card, PERIOD, "CASH"))
        .andExpect(status().isCreated());
    assertThat(balance(w, account)).isEqualByComparingTo("66.67");

    // Sonraki ay: açık borç listede; fazla mahsup reddedilir, tam mahsup bakiyeyi sıfırlar.
    Map<String, Object> next = new HashMap<>(accrue(card));
    next.put("period", NEXT.toString());
    owner(w.t(), post(PAYROLL + "/accruals"), next).andExpect(status().isOk());
    JsonNode row =
        body(owner(w.t(), get(PAYROLL).param("period", NEXT.toString()), null)
                .andExpect(status().isOk()))
            .get(0);
    assertThat(row.get("openDebt").decimalValue()).isEqualByComparingTo("66.67");
    Map<String, Object> nextCash = pay(w, card, NEXT, "CASH");
    nextCash.put("debtOffset", "70");
    owner(w.t(), post(PAYROLL + "/payments"), nextCash)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SALARY_DEBT_OFFSET_EXCEEDS"));
    nextCash.put("debtOffset", "66.67");
    JsonNode paid =
        body(owner(w.t(), post(PAYROLL + "/payments"), nextCash).andExpect(status().isCreated()));
    assertThat(paid.get("paidAmount").decimalValue()).isEqualByComparingTo("933.33");
    assertThat(paid.get("debtOffset").decimalValue()).isEqualByComparingTo("66.67");
    owner(w.t(), post(PAYROLL + "/payments"), pay(w, card, NEXT, "OFFICIAL"))
        .andExpect(status().isCreated());
    assertThat(balance(w, account)).isEqualByComparingTo("0");
  }

  @Test
  void tutarDegisimiTersKayitPrimUyarisiDogrulamaVeKapsam() throws Exception {
    World w = world("pay3");
    String driver = driverRecord(w.t(), "PR", w.branch());
    String card = cardOfDriver(w, driver);
    String account = accountOf(w, driver);
    define(w, card, "20000", "5000");

    // Tanımı olmayan personel hesaplanamaz; dönem biçimi ve boş liste doğrulanır.
    String office = office(w, "Tanımsız Kişi", w.branch());
    owner(w.t(), post(PAYROLL + "/accruals"), accrue(office))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SALARY_DEFINITION_MISSING"));
    owner(
            w.t(),
            post(PAYROLL + "/accruals"),
            Map.of("period", "2026-13", "personnelIds", List.of(card)))
        .andExpect(status().isBadRequest());
    owner(
            w.t(),
            post(PAYROLL + "/accruals"),
            Map.of("period", PERIOD.toString(), "personnelIds", List.of()))
        .andExpect(status().isBadRequest());
    owner(w.t(), post(PAYROLL + "/payments"), pay(w, card, PERIOD, "CASH"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SALARY_NOT_ACCRUED"));

    JsonNode lines =
        body(owner(w.t(), post(PAYROLL + "/accruals"), accrue(card)).andExpect(status().isOk()));
    String cashLine = null;
    for (JsonNode line : lines) {
      if ("CASH".equals(line.get("part").asText())) {
        cashLine = line.get("id").asText();
      }
    }

    // O ay için tutar değişimi: eski satır ters kayıtla kapanır, yeni satır yazılır.
    JsonNode changed =
        body(
            owner(w.t(), put(PAYROLL + "/accruals/" + cashLine), Map.of("amount", "6000"))
                .andExpect(status().isOk()));
    assertThat(changed.get("amount").decimalValue()).isEqualByComparingTo("6000");
    assertThat(changed.get("id").asText()).isNotEqualTo(cashLine);
    assertThat(ledger(w, account))
        .containsExactlyInAnyOrder(
            "SALARY_ACCRUAL:CREDIT:20000",
            "SALARY_ACCRUAL:CREDIT:5000",
            "REVERSAL:DEBIT:5000",
            "SALARY_ACCRUAL:CREDIT:6000");
    owner(w.t(), put(PAYROLL + "/accruals/" + cashLine), Map.of("amount", "7000"))
        .andExpect(status().isNotFound());
    owner(w.t(), put(PAYROLL + "/accruals/" + changed.get("id").asText()), Map.of("amount", "-1"))
        .andExpect(status().isBadRequest());
    // Hesapla tekrarı değişmiş tutarı korur.
    JsonNode again =
        body(owner(w.t(), post(PAYROLL + "/accruals"), accrue(card)).andExpect(status().isOk()));
    assertThat(ids(again)).contains(changed.get("id").asText());

    // Aynı personel + dönem + sefer için ikinci prim uyarı; onayla geçer.
    String trip = trip(w, driver, "34PR01", tomorrow(), tomorrow().plusSeconds(3600));
    Map<String, Object> official = pay(w, card, PERIOD, "OFFICIAL");
    official.put("bonus", Map.of("amount", "1000", "shipmentId", trip));
    owner(w.t(), post(PAYROLL + "/payments"), official).andExpect(status().isCreated());
    Map<String, Object> cash = pay(w, card, PERIOD, "CASH");
    cash.put("bonus", Map.of("amount", "500", "shipmentId", trip));
    owner(w.t(), post(PAYROLL + "/payments"), cash)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SALARY_BONUS_DUPLICATE"));
    cash.put("confirmWarnings", true);
    JsonNode paid =
        body(owner(w.t(), post(PAYROLL + "/payments"), cash).andExpect(status().isCreated()));
    assertThat(paid.get("paidAmount").decimalValue()).isEqualByComparingTo("6500");
    assertThat(balance(w, account)).isEqualByComparingTo("0");

    // Eski basit ödemede maaş türleri kapandı: 409, maaş ekranına yönlendirme.
    Map<String, Object> legacy = new HashMap<>();
    legacy.put("kind", "SALARY_CASH");
    legacy.put("money", money("100"));
    legacy.put("fundAccountId", w.cash());
    legacy.put("date", TODAY.toString());
    owner(w.t(), post("/api/v1/fleet/drivers/" + driver + "/payments"), legacy)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("SALARY_USE_PAYROLL"));

    // LIMITED: başka iş yerindeki personel görünmez ve hesaplanamaz.
    String other = newBranch(w.t(), "PR2");
    String otherDriver = driverRecord(w.t(), "PO", other);
    String otherCard = cardOfDriver(w, otherDriver);
    define(w, otherCard, "1000", "1000");
    String limited = limitedUser(w, Set.of("PAYROLL_VIEW", "PAYROLL_MANAGE"));
    as(w.t(), limited, post(PAYROLL + "/accruals"), accrue(otherCard))
        .andExpect(status().isForbidden());
    JsonNode visible =
        body(
            as(w.t(), limited, get(PAYROLL).param("period", PERIOD.toString()), null)
                .andExpect(status().isOk()));
    List<String> people = new ArrayList<>();
    visible.forEach(r -> people.add(r.get("personnelId").asText()));
    assertThat(people).contains(card).doesNotContain(otherCard);
  }

  @Test
  void odemeHataYollariVeEldenOnceOdenince() throws Exception {
    World w = world("pay4");
    String driver = driverRecord(w.t(), "HY", w.branch());
    String card = cardOfDriver(w, driver);
    define(w, card, "10000", "5000");
    owner(w.t(), post(PAYROLL + "/accruals"), accrue(card)).andExpect(status().isOk());
    String advance = advance(w, driver, "6000");
    String unknown = UUID.randomUUID().toString();

    Map<String, Object> cash = pay(w, card, PERIOD, "CASH");
    cash.put("advances", List.of(Map.of("advanceId", unknown, "amount", "10")));
    owner(w.t(), post(PAYROLL + "/payments"), cash)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SALARY_ADVANCE_INVALID"));
    cash.put(
        "advances",
        List.of(
            Map.of("advanceId", advance, "amount", "10"),
            Map.of("advanceId", advance, "amount", "20")));
    owner(w.t(), post(PAYROLL + "/payments"), cash)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("SALARY_ADVANCE_DUPLICATE"));
    cash.put("advances", List.of(Map.of("advanceId", advance, "amount", "6000")));
    owner(w.t(), post(PAYROLL + "/payments"), cash)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SALARY_OFFSET_EXCEEDS_CASH"));
    cash.remove("advances");
    cash.put("bonus", Map.of("amount", "100", "shipmentId", unknown));
    owner(w.t(), post(PAYROLL + "/payments"), cash)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SHIPMENT_NOT_FOUND"));
    cash.remove("bonus");
    cash.remove("fundAccountId");
    owner(w.t(), post(PAYROLL + "/payments"), cash)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("FUND_REQUIRED"));
    cash.put("fundAccountId", w.cash());
    owner(w.t(), post(PAYROLL + "/payments").header("Idempotency-Key", "k".repeat(91)), cash)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_INVALID"));
    Map<String, Object> stranger = pay(w, unknown, PERIOD, "CASH");
    owner(w.t(), post(PAYROLL + "/payments"), stranger).andExpect(status().isNotFound());

    // Önce elden ödenir: durum "elden ödendi, resmi kaldı"; anahtar başka parçada kullanılamaz.
    JsonNode paid =
        body(
            owner(w.t(), post(PAYROLL + "/payments").header("Idempotency-Key", "pay4-c"), cash)
                .andExpect(status().isCreated()));
    assertThat(paid.get("paidAmount").decimalValue()).isEqualByComparingTo("5000");
    assertThat(row(w, card).get("status").asText()).isEqualTo("CASH_PAID");
    assertThat(row(w, card).get("cashStatus").asText()).isEqualTo("PAID");
    owner(
            w.t(),
            post(PAYROLL + "/payments").header("Idempotency-Key", "pay4-c"),
            pay(w, card, PERIOD, "OFFICIAL"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));

    // Liste doğrulaması ve arama.
    owner(w.t(), get(PAYROLL).param("period", "2026-1"), null)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("PERIOD_INVALID"));
    JsonNode none =
        body(
            owner(
                    w.t(),
                    get(PAYROLL).param("period", PERIOD.toString()).param("search", "zzz-yok"),
                    null)
                .andExpect(status().isOk()));
    assertThat(none.size()).isZero();
    owner(w.t(), put(PAYROLL + "/accruals/" + unknown), Map.of("amount", "1"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("SALARY_ACCRUAL_NOT_FOUND"));

    // Kasadan çıkışlı ödemenin geri alınması settlement'ı ters çevirir (aynı defter yolu).
    owner(
            w.t(),
            post(PAYROLL + "/payments/" + paid.get("id").asText() + "/reverse"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("REVERSED"));
    assertThat(
            jdbc.queryForObject(
                "select status from \"%s\".settlement where id = ?::uuid".formatted(schema(w)),
                String.class,
                paid.get("settlementId").asText()))
        .isEqualTo("REVERSED");
    assertThat(row(w, card).get("cashStatus").asText()).isNotEqualTo("PAID");
  }

  // --- yardımcılar

  private static java.time.Instant tomorrow() {
    return java.time.Instant.now().plusSeconds(86400);
  }

  private static Map<String, Object> accrue(String card) {
    return Map.of("period", PERIOD.toString(), "personnelIds", List.of(card));
  }

  private static Map<String, Object> pay(World w, String card, YearMonth period, String part) {
    Map<String, Object> body = new HashMap<>();
    body.put("personnelId", card);
    body.put("period", period.toString());
    body.put("part", part);
    body.put("fundAccountId", w.cash());
    body.put("date", TODAY.toString());
    return body;
  }

  private void define(World w, String card, String official, String cash) throws Exception {
    owner(
            w.t(),
            put(PERSONNEL + "/" + card + "/salary-definition"),
            Map.of(
                "officialNet",
                official,
                "cashNet",
                cash,
                "validFrom",
                PERIOD.minusMonths(1).atDay(1).toString()))
        .andExpect(status().isOk());
  }

  private String advance(World w, String driver, String amount) throws Exception {
    return body(owner(
                w.t(),
                post("/api/v1/fleet/drivers/" + driver + "/advances"),
                Map.of(
                    "branchId",
                    w.branch(),
                    "fundAccountId",
                    w.cash(),
                    "money",
                    money(amount),
                    "date",
                    TODAY.toString()))
            .andExpect(status().isCreated()))
        .get("requestId")
        .asText();
  }

  private void leave(World w, String driver, String type, LocalDate from, LocalDate to) {
    String s = schema(w);
    jdbc.update(
        ("insert into \"%s\".driver_leave_request (id, driver_id, company_id, branch_id,"
                + " leave_type, start_date, end_date, channel, status, requested_at, created_by,"
                + " created_at, updated_by, updated_at, deleted)"
                + " select ?, d.id, b.company_id, d.branch_id, ?, ?, ?, 'OFFICE', 'APPROVED', now(),"
                + " 'test', now(), 'test', now(), false"
                + " from \"%s\".driver d join \"%s\".branch b on b.id = d.branch_id where d.id = ?")
            .formatted(s, s, s),
        UUID.randomUUID(),
        type,
        from,
        to,
        UUID.fromString(driver));
  }

  private JsonNode row(World w, String card) throws Exception {
    for (JsonNode r :
        body(
            owner(w.t(), get(PAYROLL).param("period", PERIOD.toString()), null)
                .andExpect(status().isOk()))) {
      if (card.equals(r.get("personnelId").asText())) {
        return r;
      }
    }
    throw new IllegalStateException("satır yok: " + card);
  }

  private static List<String> ids(JsonNode array) {
    List<String> ids = new ArrayList<>();
    array.forEach(n -> ids.add(n.get("id").asText()));
    return ids;
  }

  private String accountOf(World w, String driver) throws Exception {
    return body(owner(w.t(), get("/api/v1/fleet/drivers/" + driver), null))
        .get("accountId")
        .asText();
  }

  private List<String> ledger(World w, String account) {
    return jdbc.query(
        ("select source_type, direction, amount from \"%s\".account_transaction"
                + " where account_id = ?::uuid and deleted = false")
            .formatted(schema(w)),
        (rs, i) ->
            rs.getString(1)
                + ":"
                + rs.getString(2)
                + ":"
                + rs.getBigDecimal(3).stripTrailingZeros().toPlainString(),
        account);
  }

  private List<String> ledgerRows(World w, String account, String source) {
    return ledger(w, account).stream().filter(r -> r.startsWith(source + ":")).toList();
  }

  private String office(World w, String name, String branch) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("fullName", name);
    body.put("position", "Muhasebe");
    body.put("branchId", branch);
    return id(owner(w.t(), post(PERSONNEL), body));
  }

  /** Sürücünün personel kartı (yoksa "sürücülerden aç" ile açılır). */
  private String cardOfDriver(World w, String driverId) throws Exception {
    owner(w.t(), post(PERSONNEL + "/from-drivers"), null).andExpect(status().isOk());
    for (JsonNode row :
        body(owner(w.t(), get(PERSONNEL).param("size", "100"), null).andExpect(status().isOk()))
            .get("content")) {
      if (driverId.equals(row.path("driverId").asText())) {
        return row.get("id").asText();
      }
    }
    throw new IllegalStateException("kart yok: " + driverId);
  }

  private String limitedUser(World w, Set<String> permissions) throws Exception {
    userWith(w.t(), "sinirli", permissions);
    String userId = null;
    for (JsonNode u :
        body(owner(w.t(), get("/api/v1/identity/users").param("size", "100"), null))
            .get("content")) {
      if (u.get("email").asText().startsWith("sinirli@")) {
        userId = u.get("id").asText();
      }
    }
    owner(
            w.t(),
            put("/api/v1/identity/users/" + userId + "/branch-scope"),
            Map.of(
                "scope",
                "LIMITED",
                "branchIds",
                List.of(w.branch()),
                "defaultBranchId",
                w.branch()))
        .andExpect(status().isOk());
    return login(w.t(), "sinirli@" + w.t() + ".test", PASSWORD, null).get("accessToken").asText();
  }

  private String schema(World w) {
    return tenants.findByCode(w.t()).orElseThrow().getSchemaName();
  }
}
