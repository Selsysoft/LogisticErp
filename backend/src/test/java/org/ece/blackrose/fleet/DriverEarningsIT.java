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
 * P8-B4 sürücü özet kartları (9.25, 9.27): ofis ucu {@code /fleet/drivers/{id}/summary} ve
 * sürücünün kendi uçları {@code /driver/earnings}, {@code /driver/assets}. Kart toplamları personel
 * carisi ekstresiyle aynıdır (kaynak: hesap hareketleri); maaş alanları PAYROLL_VIEW ister; sürücü
 * yalnız kendi verisini görür.
 */
class DriverEarningsIT extends DriverAdvanceSupport {

  private static final String PERSONNEL = "/api/v1/personnel";
  private static final String PAYROLL = PERSONNEL + "/payroll";
  private static final YearMonth PERIOD = YearMonth.from(TODAY).minusMonths(1);

  @Autowired JdbcTemplate jdbc;
  @Autowired TenantRepository tenants;

  @Test
  void cardTotalsEqualStatementAndSalaryFieldsNeedPayrollView() throws Exception {
    World w = world("earn1");
    Drv d = linkedDriver(w, "E1");
    String card = cardOfDriver(w, d.id());
    define(w, card, "15000", "15000");
    leave(w, d.id(), PERIOD.atDay(10), PERIOD.atDay(11));
    String advance = advance(w, d.id(), "5000");
    owner(w.t(), post(PAYROLL + "/accruals"), accrue(card)).andExpect(status().isOk());
    owner(
            w.t(),
            post(PAYROLL + "/payments").header("Idempotency-Key", "e1-o"),
            pay(w, card, "OFFICIAL"))
        .andExpect(status().isCreated());
    Map<String, Object> cash = pay(w, card, "CASH");
    cash.put("advances", List.of(Map.of("advanceId", advance, "amount", "5000")));
    cash.put("bonus", Map.of("amount", "3000", "note", "Kasım primi"));
    owner(w.t(), post(PAYROLL + "/payments").header("Idempotency-Key", "e1-c"), cash)
        .andExpect(status().isCreated());

    JsonNode line =
        tryLine(body(owner(w.t(), get(office(d.id())), null).andExpect(status().isOk())));
    assertThat(line.get("officialSalary").decimalValue()).isEqualByComparingTo("15000");
    assertThat(line.get("cashSalary").decimalValue()).isEqualByComparingTo("15000");
    assertThat(line.get("bonus").decimalValue()).isEqualByComparingTo("3000");
    assertThat(line.get("deductions").decimalValue()).isEqualByComparingTo("2000");
    assertThat(line.get("perDiem").decimalValue()).isEqualByComparingTo("0");
    assertThat(line.get("paid").decimalValue()).isEqualByComparingTo("26000");
    assertThat(line.get("advancesPaid").decimalValue()).isEqualByComparingTo("5000");
    assertThat(line.get("remaining").decimalValue()).isEqualByComparingTo("0");
    assertThat(line.get("openAdvance").decimalValue()).isEqualByComparingTo("0");
    assertThat(line.get("openDebt").decimalValue()).isEqualByComparingTo("0");

    // Ekstreyle aynı: cari hareketlerinin alacak - borç toplamı = kalan.
    BigDecimal ledgerNet =
        jdbc.queryForObject(
            ("select coalesce(sum(case when direction = 'CREDIT' then amount else -amount end), 0)"
                    + " from \"%s\".account_transaction where account_id = ?::uuid"
                    + " and deleted = false")
                .formatted(schema(w)),
            BigDecimal.class,
            d.accountId());
    assertThat(ledgerNet).isEqualByComparingTo(line.get("remaining").decimalValue());
    // TL karşılığı finans carisiyle aynı kaynak: satırların işlem günü kuruyla tl_amount'u.
    BigDecimal ledgerTl =
        jdbc.queryForObject(
            ("select coalesce(sum(case when direction = 'CREDIT' then tl_amount else -tl_amount"
                    + " end), 0) from \"%s\".account_transaction where account_id = ?::uuid"
                    + " and deleted = false")
                .formatted(schema(w)),
            BigDecimal.class,
            d.accountId());
    assertThat(line.get("tlRemaining").decimalValue()).isEqualByComparingTo(ledgerTl);
    BigDecimal credits =
        line.get("officialSalary")
            .decimalValue()
            .add(line.get("cashSalary").decimalValue())
            .add(line.get("bonus").decimalValue());
    BigDecimal debits =
        line.get("deductions")
            .decimalValue()
            .add(line.get("paid").decimalValue())
            .add(line.get("advancesPaid").decimalValue());
    assertThat(credits.subtract(debits)).isEqualByComparingTo(ledgerNet);

    // Sürücünün kendi kartı aynı toplamı verir (maskesiz).
    JsonNode own =
        tryLine(
            body(
                as(w.t(), d.token(), get("/api/v1/driver/earnings"), null)
                    .andExpect(status().isOk())));
    assertThat(own).isEqualTo(line);

    // Dönem dışı: gelecek bir pencere boş satır listesi.
    JsonNode none =
        body(
            owner(
                    w.t(),
                    get(office(d.id()))
                        .param("from", TODAY.plusDays(30).toString())
                        .param("to", TODAY.plusDays(40).toString()),
                    null)
                .andExpect(status().isOk()));
    assertThat(none.get("lines")).isEmpty();
    owner(
            w.t(),
            get(office(d.id()))
                .param("from", TODAY.toString())
                .param("to", TODAY.minusDays(1).toString()),
            null)
        .andExpect(status().isBadRequest());

    // Yetki: FLEET_VIEW yoksa 403; yalnız FLEET_VIEW maaşı görmez; PAYROLL_VIEW ile görür.
    String payrollOnly = userWith(w.t(), "yalnizmaas", Set.of("PAYROLL_VIEW"));
    as(w.t(), payrollOnly, get(office(d.id())), null).andExpect(status().isForbidden());
    String fleetOnly = userWith(w.t(), "filo", Set.of("FLEET_VIEW"));
    JsonNode masked =
        tryLine(body(as(w.t(), fleetOnly, get(office(d.id())), null).andExpect(status().isOk())));
    assertThat(masked.get("officialSalary").isNull()).isTrue();
    assertThat(masked.get("cashSalary").isNull()).isTrue();
    assertThat(masked.get("paid").isNull()).isTrue();
    assertThat(masked.get("remaining").isNull()).isTrue();
    assertThat(masked.get("tlRemaining").isNull()).isTrue();
    // Filo/finans izni maaşı türetecek alanları (izin kesintisi, devreden borç) görmez.
    String fleetEditor = userWith(w.t(), "filoyaz", Set.of("FLEET_VIEW", "FLEET_EDIT"));
    JsonNode editor =
        tryLine(body(as(w.t(), fleetEditor, get(office(d.id())), null).andExpect(status().isOk())));
    assertThat(editor.get("deductions").isNull()).isTrue();
    assertThat(editor.get("openDebt").isNull()).isTrue();
    assertThat(editor.get("officialSalary").isNull()).isTrue();
    assertThat(editor.get("bonus").decimalValue()).isEqualByComparingTo("3000");
    assertThat(editor.get("advancesPaid").decimalValue()).isEqualByComparingTo("5000");
    String both = userWith(w.t(), "filomaas", Set.of("FLEET_VIEW", "PAYROLL_VIEW"));
    JsonNode visible =
        tryLine(body(as(w.t(), both, get(office(d.id())), null).andExpect(status().isOk())));
    assertThat(visible.get("officialSalary").decimalValue()).isEqualByComparingTo("15000");

    // Bilinmeyen sürücü 404.
    owner(w.t(), get(office(UUID.randomUUID().toString())), null)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("DRIVER_NOT_FOUND"));
  }

  @Test
  void driverSeesOnlyOwnEarningsAndAssets() throws Exception {
    World w = world("earn2");
    Drv a = linkedDriver(w, "A1");
    Drv b = linkedDriver(w, "B1");
    advance(w, a.id(), "700");
    String asset =
        id(
            owner(
                w.t(),
                post("/api/v1/fleet/assets"),
                Map.of(
                    "name",
                    "Telsiz",
                    "category",
                    "Elektronik",
                    "quantity",
                    2,
                    "branchId",
                    w.branch())));
    Map<String, Object> give = new HashMap<>();
    give.put("driverId", a.id());
    give.put("quantity", 1);
    give.put("date", TODAY.toString());
    owner(w.t(), post("/api/v1/fleet/assets/" + asset + "/assignments"), give)
        .andExpect(status().isCreated());

    JsonNode mineA =
        body(as(w.t(), a.token(), get("/api/v1/driver/earnings"), null).andExpect(status().isOk()));
    assertThat(mineA.get("driverId").asText()).isEqualTo(a.id());
    assertThat(tryLine(mineA).get("advancesPaid").decimalValue()).isEqualByComparingTo("700");
    assertThat(tryLine(mineA).get("openAdvance").decimalValue()).isEqualByComparingTo("700");
    JsonNode mineB =
        body(as(w.t(), b.token(), get("/api/v1/driver/earnings"), null).andExpect(status().isOk()));
    assertThat(mineB.get("driverId").asText()).isEqualTo(b.id());
    assertThat(mineB.get("lines")).isEmpty();

    JsonNode assetsA =
        body(as(w.t(), a.token(), get("/api/v1/driver/assets"), null).andExpect(status().isOk()));
    assertThat(assetsA).hasSize(1);
    assertThat(assetsA.get(0).get("assetName").asText()).isEqualTo("Telsiz");
    assertThat(assetsA.get(0).get("status").asText()).isEqualTo("ACTIVE");
    assertThat(assetsA.get(0).has("value")).isFalse();
    assertThat(assetsA.get(0).has("driverId")).isFalse();
    assertThat(body(as(w.t(), b.token(), get("/api/v1/driver/assets"), null))).isEmpty();

    // Bağsız / yetkisiz kullanıcı.
    String unlinked = userWith(w.t(), "bagsiz", Set.of("DRIVER_APP"));
    as(w.t(), unlinked, get("/api/v1/driver/earnings"), null)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("DRIVER_NOT_LINKED"));
    as(w.t(), unlinked, get("/api/v1/driver/assets"), null)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("DRIVER_NOT_LINKED"));
    String office = userWith(w.t(), "ofis", Set.of("FLEET_VIEW"));
    as(w.t(), office, get("/api/v1/driver/earnings"), null).andExpect(status().isForbidden());
    as(w.t(), office, get("/api/v1/driver/assets"), null).andExpect(status().isForbidden());
    // Kimlik parametresi yok: başka sürücünün kimliği verilse de yok sayılır.
    JsonNode spoof =
        body(
            as(w.t(), b.token(), get("/api/v1/driver/earnings").param("driverId", a.id()), null)
                .andExpect(status().isOk()));
    assertThat(spoof.get("driverId").asText()).isEqualTo(b.id());
  }

  private static String office(String driverId) {
    return "/api/v1/fleet/drivers/" + driverId + "/summary";
  }

  private static JsonNode tryLine(JsonNode summary) {
    for (JsonNode line : summary.get("lines")) {
      if ("TRY".equals(line.get("currency").asText())) {
        return line;
      }
    }
    throw new IllegalStateException("TRY satırı yok");
  }

  private static Map<String, Object> accrue(String card) {
    return Map.of("period", PERIOD.toString(), "personnelIds", List.of(card));
  }

  private static Map<String, Object> pay(World w, String card, String part) {
    Map<String, Object> body = new HashMap<>();
    body.put("personnelId", card);
    body.put("period", PERIOD.toString());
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

  private void leave(World w, String driver, LocalDate from, LocalDate to) {
    String s = schema(w);
    jdbc.update(
        ("insert into \"%s\".driver_leave_request (id, driver_id, company_id, branch_id,"
                + " leave_type, start_date, end_date, channel, status, requested_at, created_by,"
                + " created_at, updated_by, updated_at, deleted)"
                + " select ?, d.id, b.company_id, d.branch_id, 'UNPAID', ?, ?, 'OFFICE', 'APPROVED',"
                + " now(), 'test', now(), 'test', now(), false"
                + " from \"%s\".driver d join \"%s\".branch b on b.id = d.branch_id where d.id = ?")
            .formatted(s, s, s),
        UUID.randomUUID(),
        from,
        to,
        UUID.fromString(driver));
  }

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

  private String schema(World w) {
    return tenants.findByCode(w.t()).orElseThrow().getSchemaName();
  }
}
