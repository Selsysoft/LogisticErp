package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.ece.blackrose.finance.repository.FinanceRepositories.ExchangeRateRepository;
import org.ece.blackrose.finance.service.RateRefresher;
import org.ece.blackrose.finance.service.RateSource.FetchedRate;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * P8-B3 harcırah tarifesi (9.2): teslim edilen seferden sürücü başına öneri (gün = etap yükleme–
 * teslim takvim günleri; yurt dışı = çıkış/varış ülkesi farklı), elle düzeltmeyle onay sürücü
 * carisine dövizli ALACAK (kaynak PER_DIEM); aynı sefer + sürücü için ikinci hak ediş yok; ödeme
 * SettlementService ile çapraz kurla; sefer avansı mahsubu yalnız eşleşme kaydı.
 */
class PerDiemIT extends DriverAdvanceSupport {

  private static final String TARIFFS = "/api/v1/personnel/per-diem-tariffs";
  private static final String PER_DIEMS = "/api/v1/personnel/per-diems";
  private static final String SHIPMENTS = "/api/v1/shipment/shipments/";
  private static final String PAYROLL = "/api/v1/personnel/payroll";

  @Autowired JdbcTemplate jdbc;
  @Autowired TenantRepository tenants;
  @Autowired ExchangeRateRepository rates;

  @Test
  void yurtDisiBesGunOneriOnayCaprazKurlaOdemeVeIkinciHakEdisYok() throws Exception {
    World w = world("pd1");
    String driver = driverRecord(w.t(), "YD", w.branch());
    String account = accountOf(w, driver);

    // Yetki: okuyan yazamaz; izinsiz tarife ve öneri göremez.
    String viewer = userWith(w.t(), "goren", Set.of("PAYROLL_VIEW"));
    String stranger = userWith(w.t(), "yabanci", Set.of("FINANCE_VIEW", "SHIPMENT_VIEW"));
    as(w.t(), viewer, post(TARIFFS), tariff("DAILY", "ABROAD", "50", null))
        .andExpect(status().isForbidden());
    as(w.t(), stranger, get(TARIFFS), null).andExpect(status().isForbidden());

    // Yurt dışı tarifesi: para birimi boşsa USD.
    JsonNode daily =
        body(
            owner(w.t(), post(TARIFFS), tariff("DAILY", "ABROAD", "50", null))
                .andExpect(status().isCreated()));
    assertThat(daily.get("currency").asText()).isEqualTo("USD");
    JsonNode listed = body(as(w.t(), viewer, get(TARIFFS), null).andExpect(status().isOk()));
    assertThat(listed.size()).isEqualTo(1);

    // 5 takvim günlük yurt dışı sefer (TR → DE).
    LocalDate start = TODAY.minusDays(10);
    String trip = trip(w, driver, "34 PD 01", noon(start), noon(start.plusDays(4)));
    owner(
            w.t(),
            put(SHIPMENTS + trip + "/international"),
            Map.of("originCountry", "TR", "destinationCountry", "DE"))
        .andExpect(status().isOk());
    as(w.t(), stranger, get(SHIPMENTS + trip + "/per-diem"), null)
        .andExpect(status().isForbidden());

    // Teslimden önce öneri görünür ama onaylanamaz.
    JsonNode early = suggestion(w, trip);
    assertThat(early.get("delivered").asBoolean()).isFalse();
    owner(w.t(), post(SHIPMENTS + trip + "/per-diem/approve"), approve(driver, null, "40"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PER_DIEM_NOT_DELIVERED"));

    deliver(w, trip);
    JsonNode offer = suggestion(w, trip);
    assertThat(offer.get("delivered").asBoolean()).isTrue();
    assertThat(offer.get("scope").asText()).isEqualTo("ABROAD");
    JsonNode row = offer.get("drivers").get(0);
    assertThat(row.get("driverId").asText()).isEqualTo(driver);
    assertThat(row.get("days").asInt()).isEqualTo(5);
    assertThat(row.get("suggestedAmount").decimalValue()).isEqualByComparingTo("250");
    assertThat(row.get("currency").asText()).isEqualTo("USD");
    assertThat(row.get("perDiemId").isNull()).isTrue();

    // Onay: yalnız görüntüleyen onaylayamaz; sürücü sefer dışındaysa 422.
    as(w.t(), viewer, post(SHIPMENTS + trip + "/per-diem/approve"), approve(driver, null, "40"))
        .andExpect(status().isForbidden());
    String outsider = driverRecord(w.t(), "YX", w.branch());
    owner(w.t(), post(SHIPMENTS + trip + "/per-diem/approve"), approve(outsider, null, "40"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("PER_DIEM_DRIVER_NOT_ON_SHIPMENT"));
    JsonNode approved =
        body(
            owner(w.t(), post(SHIPMENTS + trip + "/per-diem/approve"), approve(driver, null, "40"))
                .andExpect(status().isCreated()));
    assertThat(approved.get("amount").decimalValue()).isEqualByComparingTo("250");
    assertThat(approved.get("currency").asText()).isEqualTo("USD");
    assertThat(approved.get("status").asText()).isEqualTo("APPROVED");
    String perDiem = approved.get("id").asText();
    assertThat(ledger(w, account)).containsExactly("PER_DIEM:CREDIT:250:USD:10000");
    // Onaylı harcırah sefer giderine (kârlılık tabanı) TL karşılığıyla girer.
    assertThat(
            body(owner(w.t(), get(SHIPMENTS + trip + "/profit"), null).andExpect(status().isOk()))
                .get("costTl")
                .decimalValue())
        .isEqualByComparingTo("10000");
    // DA-22 (2026-12-04): harcırah kârlılık detayında "Sefer giderleri" bölümündedir.
    JsonNode detail =
        body(
            owner(w.t(), get(SHIPMENTS + trip + "/profit/detail"), null)
                .andExpect(status().isOk()));
    for (JsonNode section : detail.get("sections")) {
      assertThat(section.get("amount").get("tl").decimalValue())
          .isEqualByComparingTo("OPERATION".equals(section.get("kind").asText()) ? "10000" : "0");
    }

    // Aynı sefer + sürücü için ikinci hak ediş üretilmez.
    owner(w.t(), post(SHIPMENTS + trip + "/per-diem/approve"), approve(driver, "300", "40"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PER_DIEM_ALREADY_APPROVED"));
    assertThat(ledger(w, account)).hasSize(1);
    assertThat(suggestion(w, trip).get("drivers").get(0).get("perDiemId").asText())
        .isEqualTo(perDiem);

    // Açık hak edişi olan sürücüye eski basit "harcırah ödemesi" yazılamaz (cari çift
    // alacaklanırdı).
    Map<String, Object> legacy = new HashMap<>();
    legacy.put("kind", "PER_DIEM");
    legacy.put("money", money("100"));
    legacy.put("fundAccountId", w.cash());
    legacy.put("date", TODAY.toString());
    owner(w.t(), post("/api/v1/fleet/drivers/" + driver + "/payments"), legacy)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PER_DIEM_USE_SHIPMENT"));

    // TL kasadan ödeme: çapraz kur zorunlu; 250 USD × 40 = 10.000 TL; TL bakiyesi sıfır.
    Map<String, Object> pay = pay(w, null);
    owner(w.t(), post(PER_DIEMS + "/" + perDiem + "/pay"), pay)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("PER_DIEM_CROSS_RATE_REQUIRED"));
    as(w.t(), viewer, post(PER_DIEMS + "/" + perDiem + "/pay"), pay(w, "40"))
        .andExpect(status().isForbidden());
    JsonNode paid =
        body(
            owner(w.t(), post(PER_DIEMS + "/" + perDiem + "/pay"), pay(w, "40"))
                .andExpect(status().isOk()));
    assertThat(paid.get("status").asText()).isEqualTo("PAID");
    assertThat(paid.get("paidAmount").decimalValue()).isEqualByComparingTo("10000");
    assertThat(paid.get("paidCurrency").asText()).isEqualTo("TRY");
    // Cari hak ediş parasında kapanır: çevrim çifti USD BORÇ / TRY ALACAK (kaynak settlement).
    assertThat(ledger(w, account))
        .containsExactlyInAnyOrder(
            "PER_DIEM:CREDIT:250:USD:10000",
            "SETTLEMENT:DEBIT:10000:TRY:10000",
            "PAYMENT_FX_OUT:DEBIT:250:USD:10000",
            "PAYMENT_FX_IN:CREDIT:10000:TRY:10000");
    assertThat(tlBalance(w, account)).isEqualByComparingTo("0");
    assertThat(balanceIn(w, account, "USD")).isEqualByComparingTo("0");
    assertThat(balanceIn(w, account, "TRY")).isEqualByComparingTo("0");
    owner(w.t(), post(PER_DIEMS + "/" + perDiem + "/pay"), pay(w, "40"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PER_DIEM_ALREADY_PAID"));
    owner(w.t(), post(PER_DIEMS + "/" + perDiem + "/reverse"), Map.of("date", TODAY.toString()))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PER_DIEM_PAID"));

    // Liste: görüntüleyen görür, izinsiz göremez.
    JsonNode list = body(as(w.t(), viewer, get(PER_DIEMS), null).andExpect(status().isOk()));
    assertThat(list.size()).isEqualTo(1);
    assertThat(list.get(0).get("shipmentId").asText()).isEqualTo(trip);
    assertThat(list.get(0).get("driverName").asText()).isEqualTo("Sürücü YD");
    as(w.t(), stranger, get(PER_DIEMS), null).andExpect(status().isForbidden());

    // Harcırah ödemesine bağlı mahsup "Düzenle" ile değiştirilemez; hak ediş ve çevrim çifti
    // eski kayda bağlı kalırdı (yalnız ters kayıt / ödemeyi geri al).
    Map<String, Object> replacement = new HashMap<>();
    replacement.put("method", "CASH");
    replacement.put("accountId", account);
    replacement.put("branchId", w.branch());
    replacement.put("fundAccountId", w.cash());
    replacement.put("money", money("10000"));
    replacement.put("date", TODAY.toString());
    owner(
            w.t(),
            post("/api/v1/finance/settlements/" + paid.get("settlementId").asText() + "/correct"),
            Map.of("replacement", replacement))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("SETTLEMENT_SOURCE_MANAGED"));

    // Ödemenin ters kaydı hak edişi yeniden onaylı yapar.
    owner(
            w.t(),
            post("/api/v1/finance/settlements/" + paid.get("settlementId").asText() + "/reverse"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());
    JsonNode reopened = body(owner(w.t(), get(PER_DIEMS), null).andExpect(status().isOk()));
    assertThat(reopened.get(0).get("status").asText()).isEqualTo("APPROVED");
    assertThat(reopened.get(0).get("settlementId").isNull()).isTrue();
    assertThat(balanceIn(w, account, "USD")).isEqualByComparingTo("-250");
    assertThat(balanceIn(w, account, "TRY")).isEqualByComparingTo("0");

    // Yeniden ödeme yeni settlement açar (eski anahtar dönmez): para gerçekten çıkar.
    JsonNode repaid =
        body(
            owner(w.t(), post(PER_DIEMS + "/" + perDiem + "/pay"), pay(w, "40"))
                .andExpect(status().isOk()));
    assertThat(repaid.get("settlementId").asText()).isNotEqualTo(paid.get("settlementId").asText());
    assertThat(ledger(w, account).stream().filter("SETTLEMENT:DEBIT:10000:TRY:10000"::equals))
        .hasSize(2);
    assertThat(balanceIn(w, account, "USD")).isEqualByComparingTo("0");
    assertThat(balanceIn(w, account, "TRY")).isEqualByComparingTo("0");

    // "Ödemeyi geri al" settlement'ı ters çevirir; görüntüleyen yapamaz.
    as(w.t(), viewer, post(PER_DIEMS + "/" + perDiem + "/unpay"), Map.of("date", TODAY.toString()))
        .andExpect(status().isForbidden());
    owner(w.t(), post(PER_DIEMS + "/" + perDiem + "/unpay"), Map.of("date", TODAY.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("APPROVED"));
    assertThat(balanceIn(w, account, "USD")).isEqualByComparingTo("-250");
    owner(w.t(), post(PER_DIEMS + "/" + perDiem + "/unpay"), Map.of("date", TODAY.toString()))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PER_DIEM_NOT_PAID"));
  }

  @Test
  void seferBasiRubTarifeElleDuzeltmeAvansMahsubuVeTersKayit() throws Exception {
    World w = world("pd2");
    String driver = driverRecord(w.t(), "RB", w.branch());
    String account = accountOf(w, driver);

    // RUB ortak para birimi listesinde; TCMB kaynağından kur geliyor.
    List<String> codes = new ArrayList<>();
    body(owner(w.t(), get("/api/v1/finance/currencies"), null).andExpect(status().isOk()))
        .forEach(c -> codes.add(c.get("code").asText()));
    assertThat(codes).contains("RUB", "USD", "EUR");
    LocalDate rateDay = TODAY.minusDays(40);
    new RateRefresher(
            () -> List.of(new FetchedRate("RUB", rateDay, new BigDecimal("0.450000"))), rates, true)
        .refresh();
    assertThat(rates.findFirstByCurrencyAndRateDateLessThanEqualOrderByRateDateDesc("RUB", TODAY))
        .isPresent();

    // Tarife doğrulamaları: bilinmeyen para, ters aralık, çakışma.
    owner(w.t(), post(TARIFFS), tariff("TRIP", "DOMESTIC", "1000", "XYZ"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("CURRENCY_UNKNOWN"));
    Map<String, Object> reversed = tariff("TRIP", "DOMESTIC", "1000", "RUB");
    reversed.put("validTo", TODAY.minusDays(200).toString());
    owner(w.t(), post(TARIFFS), reversed)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("PER_DIEM_TARIFF_RANGE"));
    owner(w.t(), post(TARIFFS), Map.of("kind", "TRIP")).andExpect(status().isBadRequest());
    Map<String, Object> closed = tariff("TRIP", "DOMESTIC", "500", "TRY");
    closed.put("validFrom", TODAY.minusDays(300).toString());
    closed.put("validTo", TODAY.minusDays(100).toString());
    String old =
        body(owner(w.t(), post(TARIFFS), closed).andExpect(status().isCreated()))
            .get("id")
            .asText();
    Map<String, Object> overlap = tariff("TRIP", "DOMESTIC", "700", "TRY");
    overlap.put("validFrom", TODAY.minusDays(150).toString());
    overlap.put("validTo", TODAY.minusDays(120).toString());
    owner(w.t(), post(TARIFFS), overlap)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("PER_DIEM_TARIFF_OVERLAP"));
    // Açık uçlu eski tarife yenisi gelince bir gün önce kapanır.
    Map<String, Object> first = tariff("TRIP", "DOMESTIC", "800", "RUB");
    first.put("validFrom", TODAY.minusDays(99).toString());
    String open =
        body(owner(w.t(), post(TARIFFS), first).andExpect(status().isCreated())).get("id").asText();
    JsonNode current =
        body(
            owner(w.t(), post(TARIFFS), tariff("TRIP", "DOMESTIC", "1000", "RUB"))
                .andExpect(status().isCreated()));
    JsonNode all = body(owner(w.t(), get(TARIFFS), null).andExpect(status().isOk()));
    for (JsonNode t : all) {
      if (open.equals(t.get("id").asText())) {
        assertThat(t.get("validTo").asText()).isEqualTo(TODAY.minusDays(61).toString());
      }
    }
    // Güncelleme ve silme (eski kayıt).
    Map<String, Object> change = tariff("TRIP", "DOMESTIC", "550", "TRY");
    change.put("validFrom", TODAY.minusDays(300).toString());
    change.put("validTo", TODAY.minusDays(100).toString());
    assertThat(
            body(owner(w.t(), put(TARIFFS + "/" + old), change).andExpect(status().isOk()))
                .get("amount")
                .decimalValue())
        .isEqualByComparingTo("550");
    owner(w.t(), delete(TARIFFS + "/" + old), null).andExpect(status().isNoContent());
    owner(w.t(), put(TARIFFS + "/" + old), change).andExpect(status().isNotFound());
    assertThat(body(owner(w.t(), get(TARIFFS), null)).size()).isEqualTo(2);

    // Yurt içi sefer: sefer başı 1.000 RUB önerilir; 1.200'e elle düzeltilir; kur TCMB'den.
    LocalDate start = TODAY.minusDays(5);
    String trip = trip(w, driver, "34 PD 02", noon(start), noon(start.plusDays(1)));
    String advance = advance(w, driver, trip, "100");
    deliver(w, trip);
    JsonNode row = suggestion(w, trip).get("drivers").get(0);
    assertThat(row.get("days").asInt()).isEqualTo(2);
    assertThat(row.get("kind").asText()).isEqualTo("TRIP");
    assertThat(row.get("tariffId").asText()).isEqualTo(current.get("id").asText());
    assertThat(row.get("suggestedAmount").decimalValue()).isEqualByComparingTo("1000");
    assertThat(row.get("currency").asText()).isEqualTo("RUB");
    JsonNode approved =
        body(
            owner(
                    w.t(),
                    post(SHIPMENTS + trip + "/per-diem/approve"),
                    approve(driver, "1200", null))
                .andExpect(status().isCreated()));
    assertThat(approved.get("amount").decimalValue()).isEqualByComparingTo("1200");
    assertThat(approved.get("suggestedAmount").decimalValue()).isEqualByComparingTo("1000");
    assertThat(ledger(w, account)).contains("PER_DIEM:CREDIT:1200:RUB:540");
    String perDiem = approved.get("id").asText();

    // Onaylı hak edişin ters kaydı: cari ters çevrilir, yeniden onaylanabilir.
    owner(w.t(), post(PER_DIEMS + "/" + perDiem + "/reverse"), Map.of("date", TODAY.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("REVERSED"));
    owner(w.t(), post(PER_DIEMS + "/" + perDiem + "/reverse"), Map.of("date", TODAY.toString()))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PER_DIEM_NOT_APPROVED"));
    Map<String, Object> unknown = approve(driver, "100", "0.5");
    unknown.put("currency", "XYZ");
    owner(w.t(), post(SHIPMENTS + trip + "/per-diem/approve"), unknown)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("CURRENCY_UNKNOWN"));
    perDiem =
        body(owner(
                    w.t(),
                    post(SHIPMENTS + trip + "/per-diem/approve"),
                    approve(driver, "100", "0.5"))
                .andExpect(status().isCreated()))
            .get("id")
            .asText();

    // Sefer avansı mahsubu: farklı para birimindeki (TL) avans RUB hak edişe bağlanamaz.
    Map<String, Object> offset = pay(w, "0.5");
    offset.put("advanceRequestId", advance);
    offset.put("offsetAmount", "100");
    owner(w.t(), post(PER_DIEMS + "/" + perDiem + "/pay"), offset)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("PER_DIEM_ADVANCE_INVALID"));
    offset.remove("offsetAmount");
    owner(w.t(), post(PER_DIEMS + "/" + perDiem + "/pay"), offset)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("PER_DIEM_OFFSET_INCOMPLETE"));
  }

  @Test
  void tlHakEdisAvansMahsubuEslesmeKaydiVeKapsamDisiSefer() throws Exception {
    World w = world("pd3");
    String driver = driverRecord(w.t(), "AV", w.branch());
    String account = accountOf(w, driver);
    owner(w.t(), post(TARIFFS), tariff("DAILY", "DOMESTIC", "300", null))
        .andExpect(status().isCreated());
    LocalDate start = TODAY.minusDays(8);
    String trip = trip(w, driver, "34 PD 03", noon(start), noon(start.plusDays(2)));
    String advance = advance(w, driver, trip, "400");
    deliver(w, trip);
    JsonNode approved =
        body(
            owner(w.t(), post(SHIPMENTS + trip + "/per-diem/approve"), approve(driver, null, null))
                .andExpect(status().isCreated()));
    assertThat(approved.get("amount").decimalValue()).isEqualByComparingTo("900");
    assertThat(approved.get("currency").asText()).isEqualTo("TRY");
    String perDiem = approved.get("id").asText();

    // Mahsup açık avansı ve hak edişi aşamaz.
    Map<String, Object> pay = pay(w, null);
    pay.put("advanceRequestId", advance);
    pay.put("offsetAmount", "400.01");
    owner(w.t(), post(PER_DIEMS + "/" + perDiem + "/pay"), pay)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("PER_DIEM_OFFSET_EXCEEDS"));
    // Hak edişin tamamı kalmıyorsa kasa zorunlu değil; kalan varsa zorunlu.
    pay.put("offsetAmount", "400");
    Map<String, Object> noFund = new HashMap<>(pay);
    noFund.remove("fundAccountId");
    owner(w.t(), post(PER_DIEMS + "/" + perDiem + "/pay"), noFund)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("FUND_REQUIRED"));
    JsonNode paid =
        body(
            owner(w.t(), post(PER_DIEMS + "/" + perDiem + "/pay"), pay).andExpect(status().isOk()));
    assertThat(paid.get("paidAmount").decimalValue()).isEqualByComparingTo("500");
    assertThat(paid.get("offsetAmount").decimalValue()).isEqualByComparingTo("400");
    // Avans 400 BORÇ + hak ediş 900 ALACAK + ödeme 500 BORÇ = 0; mahsup defter satırı yazmaz.
    assertThat(ledger(w, account))
        .containsExactlyInAnyOrder(
            "SETTLEMENT:DEBIT:400:TRY:400",
            "PER_DIEM:CREDIT:900:TRY:900",
            "SETTLEMENT:DEBIT:500:TRY:500");
    assertThat(tlBalance(w, account)).isEqualByComparingTo("0");

    // Harcırahta kapatılan avans maaşta yeniden düşülemez (tek açık avans hesabı).
    String card = cardOfDriver(w, driver);
    YearMonth period = YearMonth.from(TODAY).minusMonths(1);
    owner(
            w.t(),
            put("/api/v1/personnel/" + card + "/salary-definition"),
            Map.of(
                "officialNet",
                "1000",
                "cashNet",
                "1000",
                "validFrom",
                period.minusMonths(1).atDay(1).toString()))
        .andExpect(status().isOk());
    owner(
            w.t(),
            post(PAYROLL + "/accruals"),
            Map.of("period", period.toString(), "personnelIds", List.of(card)))
        .andExpect(status().isOk());
    Map<String, Object> salary = new HashMap<>();
    salary.put("personnelId", card);
    salary.put("period", period.toString());
    salary.put("part", "CASH");
    salary.put("fundAccountId", w.cash());
    salary.put("date", TODAY.toString());
    salary.put("advances", List.of(Map.of("advanceId", advance, "amount", "1")));
    owner(w.t(), post(PAYROLL + "/payments"), salary)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SALARY_ADVANCE_OFFSET_EXCEEDS"));
    // Sürücü özet kartı da harcırahta kapatılan avansı açık göstermez.
    JsonNode summary =
        body(
            owner(w.t(), get("/api/v1/fleet/drivers/" + driver + "/summary"), null)
                .andExpect(status().isOk()));
    for (JsonNode line : summary.get("lines")) {
      if ("TRY".equals(line.get("currency").asText())) {
        assertThat(line.get("openAdvance").decimalValue()).isEqualByComparingTo("0");
      }
    }

    // Tamamı mahsup edilen hak ediş: kasa hareketi yok; "ödemeyi geri al" mahsubu serbest bırakır.
    LocalDate second = TODAY.minusDays(3);
    String trip2 = trip(w, driver, "34 PD 04", noon(second), noon(second));
    String advance2 = advance(w, driver, trip2, "300");
    deliver(w, trip2);
    String perDiem2 =
        body(owner(
                    w.t(),
                    post(SHIPMENTS + trip2 + "/per-diem/approve"),
                    approve(driver, null, null))
                .andExpect(status().isCreated()))
            .get("id")
            .asText();
    Map<String, Object> full = new HashMap<>();
    full.put("date", TODAY.toString());
    full.put("advanceRequestId", advance2);
    full.put("offsetAmount", "300");
    JsonNode zero =
        body(
            owner(w.t(), post(PER_DIEMS + "/" + perDiem2 + "/pay"), full)
                .andExpect(status().isOk()));
    assertThat(zero.get("paidAmount").decimalValue()).isEqualByComparingTo("0");
    assertThat(zero.get("settlementId").isNull()).isTrue();
    owner(w.t(), post(PER_DIEMS + "/" + perDiem2 + "/reverse"), Map.of("date", TODAY.toString()))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PER_DIEM_PAID"));
    JsonNode undone =
        body(
            owner(
                    w.t(),
                    post(PER_DIEMS + "/" + perDiem2 + "/unpay"),
                    Map.of("date", TODAY.toString()))
                .andExpect(status().isOk()));
    assertThat(undone.get("status").asText()).isEqualTo("APPROVED");
    assertThat(undone.get("offsetAmount").isNull()).isTrue();
    owner(w.t(), post(PER_DIEMS + "/" + perDiem2 + "/reverse"), Map.of("date", TODAY.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("REVERSED"));

    // LIMITED: başka iş yerinin seferi ve hak edişi görünmez.
    String other = newBranch(w.t(), "PD9");
    String otherDriver = driverRecord(w.t(), "OT", other);
    String limited = limitedUser(w, other, Set.of("PAYROLL_VIEW", "PAYROLL_MANAGE"));
    as(w.t(), limited, get(SHIPMENTS + trip + "/per-diem"), null).andExpect(status().isForbidden());
    as(
            w.t(),
            limited,
            post(PER_DIEMS + "/" + perDiem + "/reverse"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isNotFound());
    assertThat(body(as(w.t(), limited, get(PER_DIEMS), null).andExpect(status().isOk())).size())
        .isZero();
    assertThat(otherDriver).isNotBlank();
    // Tarife şirket düzeyindedir: kısıtlı kullanıcı görünür şirketinin tarifesini görür.
    assertThat(body(as(w.t(), limited, get(TARIFFS), null).andExpect(status().isOk())).size())
        .isEqualTo(1);
    owner(w.t(), post(PER_DIEMS + "/00000000-0000-0000-0000-000000000000/pay"), pay)
        .andExpect(status().isNotFound());
  }

  // --- yardımcılar

  private static Instant noon(LocalDate day) {
    return day.atTime(12, 0).toInstant(ZoneOffset.UTC);
  }

  private static Map<String, Object> tariff(
      String kind, String scope, String amount, String currency) {
    Map<String, Object> body = new HashMap<>();
    body.put("kind", kind);
    body.put("scope", scope);
    body.put("amount", amount);
    if (currency != null) {
      body.put("currency", currency);
    }
    body.put("validFrom", TODAY.minusDays(60).toString());
    return body;
  }

  private static Map<String, Object> approve(String driver, String amount, String rate) {
    Map<String, Object> body = new HashMap<>();
    body.put("driverId", driver);
    body.put("date", TODAY.toString());
    if (amount != null) {
      body.put("amount", amount);
    }
    if (rate != null) {
      body.put("exchangeRate", rate);
    }
    return body;
  }

  private static Map<String, Object> pay(World w, String crossRate) {
    Map<String, Object> body = new HashMap<>();
    body.put("fundAccountId", w.cash());
    body.put("date", TODAY.toString());
    if (crossRate != null) {
      body.put("crossRate", crossRate);
    }
    return body;
  }

  private JsonNode suggestion(World w, String trip) throws Exception {
    return body(owner(w.t(), get(SHIPMENTS + trip + "/per-diem"), null).andExpect(status().isOk()));
  }

  private void deliver(World w, String trip) throws Exception {
    for (String target : List.of("LOADED", "IN_TRANSIT")) {
      owner(w.t(), post(SHIPMENTS + trip + "/status"), Map.of("status", target))
          .andExpect(status().isOk());
    }
    owner(
            w.t(),
            post(SHIPMENTS + trip + "/pod"),
            Map.of("recipientName", "Teslim Alan", "deliveredAt", Instant.now().toString()))
        .andExpect(status().isOk());
    owner(w.t(), post(SHIPMENTS + trip + "/status"), Map.of("status", "DELIVERED"))
        .andExpect(status().isOk());
  }

  private String advance(World w, String driver, String trip, String amount) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("branchId", w.branch());
    body.put("fundAccountId", w.cash());
    body.put("money", money(amount));
    body.put("date", TODAY.toString());
    return body(owner(w.t(), post("/api/v1/fleet/drivers/" + driver + "/advances"), body)
            .andExpect(status().isCreated()))
        .get("requestId")
        .asText();
  }

  private String accountOf(World w, String driver) throws Exception {
    return body(owner(w.t(), get("/api/v1/fleet/drivers/" + driver), null))
        .get("accountId")
        .asText();
  }

  private List<String> ledger(World w, String account) {
    return jdbc.query(
        ("select source_type, direction, amount, currency, tl_amount from \"%s\".account_transaction"
                + " where account_id = ?::uuid and deleted = false")
            .formatted(schema(w)),
        (rs, i) ->
            rs.getString(1)
                + ":"
                + rs.getString(2)
                + ":"
                + rs.getBigDecimal(3).stripTrailingZeros().toPlainString()
                + ":"
                + rs.getString(4)
                + ":"
                + rs.getBigDecimal(5).stripTrailingZeros().toPlainString(),
        account);
  }

  private BigDecimal tlBalance(World w, String account) {
    return jdbc.queryForObject(
        ("select coalesce(sum(case when direction = 'DEBIT' then tl_amount else -tl_amount end), 0)"
                + " from \"%s\".account_transaction where account_id = ?::uuid and deleted = false")
            .formatted(schema(w)),
        BigDecimal.class,
        account);
  }

  private BigDecimal balanceIn(World w, String account, String currency) {
    return jdbc.queryForObject(
        ("select coalesce(sum(case when direction = 'DEBIT' then amount else -amount end), 0)"
                + " from \"%s\".account_transaction where account_id = ?::uuid and currency = ?"
                + " and deleted = false")
            .formatted(schema(w)),
        BigDecimal.class,
        account,
        currency);
  }

  /** Sürücünün personel kartı ("sürücülerden aç" ile). */
  private String cardOfDriver(World w, String driverId) throws Exception {
    owner(w.t(), post("/api/v1/personnel/from-drivers"), null).andExpect(status().isOk());
    for (JsonNode row :
        body(owner(w.t(), get("/api/v1/personnel").param("size", "100"), null)
                .andExpect(status().isOk()))
            .get("content")) {
      if (driverId.equals(row.path("driverId").asText())) {
        return row.get("id").asText();
      }
    }
    throw new IllegalStateException("kart yok: " + driverId);
  }

  private String limitedUser(World w, String branch, Set<String> permissions) throws Exception {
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
            Map.of("scope", "LIMITED", "branchIds", List.of(branch), "defaultBranchId", branch))
        .andExpect(status().isOk());
    return login(w.t(), "sinirli@" + w.t() + ".test", PASSWORD, null).get("accessToken").asText();
  }

  private String schema(World w) {
    return tenants.findByCode(w.t()).orElseThrow().getSchemaName();
  }
}
