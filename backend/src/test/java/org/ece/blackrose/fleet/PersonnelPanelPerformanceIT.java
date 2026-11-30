package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.completeness.CountingStatementInspector;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

/**
 * P11-B3 personel panosu (9.24) ve maaş performansı raporu (R.41, 9.5): bilinen veriyle sayılar,
 * sefer/km/ciro ile maaş yan yana, ücret/sefer, ücret/km, ücret/ciro; izin maskesi; yetkisiz 403;
 * LIMITED kapsam.
 */
@TestPropertySource(
    properties =
        "spring.jpa.properties.hibernate.session_factory.statement_inspector="
            + "org.ece.blackrose.common.completeness.CountingStatementInspector")
class PersonnelPanelPerformanceIT extends DriverAdvanceSupport {

  private static final String PERSONNEL = "/api/v1/personnel";
  private static final YearMonth PERIOD = YearMonth.from(TODAY).minusMonths(1);

  @Autowired JdbcTemplate jdbc;
  @Autowired TenantRepository tenants;

  @Test
  void dashboardCountsAndMasksFinancialFields() throws Exception {
    World w = world("pnl1");
    String d1 = driverRecord(w.t(), "D1", w.branch());
    String d2 = driverRecord(w.t(), "D2", w.branch());
    driverRecord(w.t(), "D3", w.branch());
    owner(w.t(), post(PERSONNEL), Map.of("fullName", "Ofis Kişisi", "branchId", w.branch()))
        .andExpect(status().isCreated());
    owner(w.t(), post(PERSONNEL + "/from-drivers"), null).andExpect(status().isOk());
    leave(w, d1, TODAY.minusDays(1), TODAY.plusDays(1));
    String tripId = trip(w, d2, "34 PN 001", Instant.now().plusSeconds(3600), later());
    jdbc.update(
        "update \"%s\".shipment set status = 'IN_TRANSIT' where id = ?::uuid".formatted(schema(w)),
        tripId);
    String card3 = cardOfDriver(w, d1);
    advance(w, d1, "5000");
    // Maaş ödemesi: son ödeme kartı.
    String card2 = cardOfDriver(w, d2);
    define(w, card2, "30000", "10000");
    owner(
            w.t(),
            post(PERSONNEL + "/payroll/accruals"),
            Map.of("period", PERIOD.toString(), "personnelIds", List.of(card2)))
        .andExpect(status().isOk());
    Map<String, Object> pay = new HashMap<>();
    pay.put("personnelId", card2);
    pay.put("period", PERIOD.toString());
    pay.put("part", "OFFICIAL");
    pay.put("fundAccountId", w.cash());
    pay.put("date", TODAY.toString());
    owner(w.t(), post(PERSONNEL + "/payroll/payments"), pay).andExpect(status().isCreated());
    assertThat(card3).isNotBlank();

    JsonNode full =
        body(owner(w.t(), get(PERSONNEL + "/dashboard"), null).andExpect(status().isOk()));
    assertThat(full.get("active").asLong()).isEqualTo(4);
    assertThat(full.get("left").asLong()).isZero();
    assertThat(full.get("onLeave").asLong()).isEqualTo(1);
    assertThat(full.get("onTrip").asLong()).isEqualTo(1);
    assertThat(full.get("available").asLong()).isEqualTo(2);
    assertThat(full.get("openAdvance")).hasSize(1);
    assertThat(full.get("openAdvance").get(0).get("currency").asText()).isEqualTo("TRY");
    assertThat(full.get("openAdvance").get(0).get("amount").decimalValue())
        .isEqualByComparingTo("5000");
    assertThat(full.get("openDebt")).isEmpty();
    assertThat(full.get("lastPayment").get("personnelName").asText()).isEqualTo("Sürücü D2");
    assertThat(full.get("lastPayment").get("amount").decimalValue()).isEqualByComparingTo("30000");

    // PAYROLL_VIEW'siz: sayılar var, mali alanlar null.
    String viewer = userWith(w.t(), "gorur", Set.of("PERSONNEL_VIEW"));
    JsonNode masked =
        body(as(w.t(), viewer, get(PERSONNEL + "/dashboard"), null).andExpect(status().isOk()));
    assertThat(masked.get("active").asLong()).isEqualTo(4);
    assertThat(masked.get("openAdvance").isNull()).isTrue();
    assertThat(masked.get("openDebt").isNull()).isTrue();
    assertThat(masked.get("lastPayment").isNull()).isTrue();
    assertThat(masked.toString()).doesNotContain("30000").doesNotContain("5000");

    // Yetkisiz 403.
    String stranger = userWith(w.t(), "yabanci", Set.of("FLEET_VIEW"));
    as(w.t(), stranger, get(PERSONNEL + "/dashboard"), null).andExpect(status().isForbidden());
  }

  @Test
  void dashboardLimitedUserSeesOnlyOwnBranchAndEmptyTenantIsZero() throws Exception {
    World empty = world("pnl2");
    JsonNode zero =
        body(owner(empty.t(), get(PERSONNEL + "/dashboard"), null).andExpect(status().isOk()));
    assertThat(zero.get("active").asLong()).isZero();
    assertThat(zero.get("available").asLong()).isZero();
    assertThat(zero.get("lastPayment").isNull()).isTrue();

    World w = world("pnl3");
    String far = newBranch(w.t(), "UZAK");
    owner(w.t(), post(PERSONNEL), Map.of("fullName", "Yakın", "branchId", w.branch()))
        .andExpect(status().isCreated());
    owner(w.t(), post(PERSONNEL), Map.of("fullName", "Uzak", "branchId", far))
        .andExpect(status().isCreated());
    JsonNode all =
        body(owner(w.t(), get(PERSONNEL + "/dashboard"), null).andExpect(status().isOk()));
    assertThat(all.get("active").asLong()).isEqualTo(2);
    String limited = limitedUser(w, Set.of("PERSONNEL_VIEW", "PAYROLL_VIEW"));
    JsonNode own =
        body(as(w.t(), limited, get(PERSONNEL + "/dashboard"), null).andExpect(status().isOk()));
    assertThat(own.get("active").asLong()).isEqualTo(1);
    as(w.t(), limited, get(PERSONNEL + "/dashboard").param("branchId", far), null)
        .andExpect(status().isForbidden());
  }

  @Test
  void performanceReportUsesConstantQueriesAndAgreesWithDriverSummaries() throws Exception {
    World w = world("prf9");
    List<String> drivers = new ArrayList<>();
    List<String> cards = new ArrayList<>();
    for (int i = 1; i <= 4; i++) {
      drivers.add(driverRecord(w.t(), "Q" + i, w.branch()));
    }
    for (String driver : drivers) {
      cards.add(cardOfDriver(w, driver));
    }
    for (int i = 0; i < cards.size(); i++) {
      define(w, cards.get(i), String.valueOf(20000 + i * 1000), String.valueOf(i * 500));
    }
    owner(
            w.t(),
            post(PERSONNEL + "/payroll/accruals"),
            Map.of("period", PERIOD.toString(), "personnelIds", cards))
        .andExpect(status().isOk());
    advance(w, drivers.get(1), "700");
    trip(w, drivers.get(2), "34 PQ 003", Instant.now().plusSeconds(3600), later());

    LocalDate from = TODAY.minusMonths(2);
    LocalDate to = TODAY.plusDays(3);
    // Isınma: ilk çağrı tek seferlik önbellekleri doldurur.
    performance(w, from, to, null);
    long one = performanceStatements(w, from, to, "q2", 1);
    long four = performanceStatements(w, from, to, null, 4);
    assertThat(four).isEqualTo(one);

    // Toplu sonuç, sürücü başına özet ucuyla (tek sürücülü yol) aynı ücret tutarlarını verir.
    JsonNode report = performance(w, from, to, null);
    for (int i = 0; i < drivers.size(); i++) {
      JsonNode summary =
          body(
              owner(
                      w.t(),
                      get("/api/v1/fleet/drivers/" + drivers.get(i) + "/summary")
                          .param("from", from.toString())
                          .param("to", to.toString()),
                      null)
                  .andExpect(status().isOk()));
      JsonNode line = summary.get("lines").get(0);
      JsonNode row = rowOf(report, "Sürücü Q" + (i + 1));
      assertThat(row.get("salaryTl").decimalValue())
          .isEqualByComparingTo(
              line.get("officialSalary").decimalValue().add(line.get("cashSalary").decimalValue()));
      assertThat(row.get("bonusTl").decimalValue())
          .isEqualByComparingTo(line.get("bonus").decimalValue());
      assertThat(row.get("perDiemTl").decimalValue())
          .isEqualByComparingTo(line.get("perDiem").decimalValue());
    }
  }

  private JsonNode performance(World w, LocalDate from, LocalDate to, String search)
      throws Exception {
    var request =
        get(PERSONNEL + "/performance").param("from", from.toString()).param("to", to.toString());
    if (search != null) {
      request.param("search", search);
    }
    return body(owner(w.t(), request, null).andExpect(status().isOk()));
  }

  private long performanceStatements(
      World w, LocalDate from, LocalDate to, String search, int expectedRows) throws Exception {
    CountingStatementInspector.start();
    JsonNode report = performance(w, from, to, search);
    long count = CountingStatementInspector.stop();
    assertThat(report.get("rows")).hasSize(expectedRows);
    return count;
  }

  @Test
  void performanceReportMatchesKnownDataAndMasks() throws Exception {
    World w = world("prf1");
    String far = newBranch(w.t(), "UZAK");
    String d1 = driverRecord(w.t(), "D1", w.branch());
    String d2 = driverRecord(w.t(), "D2", w.branch());
    String d3 = driverRecord(w.t(), "D3", w.branch());
    String d4 = driverRecord(w.t(), "D4", far);
    owner(w.t(), post(PERSONNEL + "/from-drivers"), null).andExpect(status().isOk());
    String trip = trip(w, d2, "34 PR 002", Instant.now().plusSeconds(3600), later());
    trip(w, d4, "34 PR 004", Instant.now().plusSeconds(3600), later());
    jdbc.update(
        "update \"%s\".shipment_leg set actual_km = 250 where shipment_id = ?::uuid"
            .formatted(schema(w)),
        trip);
    String card2 = cardOfDriver(w, d2);
    String card3 = cardOfDriver(w, d3);
    define(w, card2, "30000", "10000");
    define(w, card3, "20000", "0");
    owner(
            w.t(),
            post(PERSONNEL + "/payroll/accruals"),
            Map.of("period", PERIOD.toString(), "personnelIds", List.of(card2, card3)))
        .andExpect(status().isOk());
    assertThat(d1).isNotBlank();

    LocalDate from = TODAY.minusMonths(2);
    LocalDate to = TODAY.plusDays(3);
    JsonNode report =
        body(
            owner(
                    w.t(),
                    get(PERSONNEL + "/performance")
                        .param("from", from.toString())
                        .param("to", to.toString()),
                    null)
                .andExpect(status().isOk()));
    // D1 (sefersiz, ücretsiz) listede yok; D2 (sefer + maaş), D3 (yalnız maaş), D4 (yalnız sefer).
    assertThat(report.get("rows")).hasSize(3);
    JsonNode r2 = rowOf(report, "Sürücü D2");
    assertThat(r2.get("trips").asLong()).isEqualTo(1);
    assertThat(r2.get("km").decimalValue()).isEqualByComparingTo("250");
    assertThat(r2.get("revenueTl").decimalValue()).isEqualByComparingTo("1000");
    assertThat(r2.get("marginTl").decimalValue()).isEqualByComparingTo("1000");
    assertThat(r2.get("salaryTl").decimalValue()).isEqualByComparingTo("40000");
    assertThat(r2.get("bonusTl").decimalValue()).isEqualByComparingTo("0");
    assertThat(r2.get("perDiemTl").decimalValue()).isEqualByComparingTo("0");
    assertThat(r2.get("totalPayTl").decimalValue()).isEqualByComparingTo("40000");
    assertThat(r2.get("payPerTripTl").decimalValue()).isEqualByComparingTo("40000");
    assertThat(r2.get("payPerKmTl").decimalValue()).isEqualByComparingTo("160");
    assertThat(r2.get("payPercentOfRevenue").decimalValue()).isEqualByComparingTo("4000");
    assertThat(r2.get("revenueIncomplete").asBoolean()).isFalse();
    JsonNode r3 = rowOf(report, "Sürücü D3");
    assertThat(r3.get("trips").asLong()).isZero();
    assertThat(r3.get("totalPayTl").decimalValue()).isEqualByComparingTo("20000");
    assertThat(r3.get("payPerTripTl").isNull()).isTrue();
    assertThat(r3.get("payPerKmTl").isNull()).isTrue();
    assertThat(r3.get("payPercentOfRevenue").isNull()).isTrue();
    JsonNode r4 = rowOf(report, "Sürücü D4");
    assertThat(r4.get("trips").asLong()).isEqualTo(1);
    assertThat(r4.get("km").decimalValue()).isEqualByComparingTo("0");
    assertThat(r4.get("totalPayTl").decimalValue()).isEqualByComparingTo("0");
    assertThat(r4.get("payPerKmTl").isNull()).isTrue();
    JsonNode totals = report.get("totals");
    assertThat(totals.get("trips").asLong()).isEqualTo(2);
    assertThat(totals.get("revenueTl").decimalValue()).isEqualByComparingTo("2000");
    assertThat(totals.get("totalPayTl").decimalValue()).isEqualByComparingTo("60000");
    assertThat(totals.get("payPercentOfRevenue").decimalValue()).isEqualByComparingTo("3000");

    // Süzgeç: arama ve iş yeri.
    JsonNode searched =
        body(
            owner(
                    w.t(),
                    get(PERSONNEL + "/performance")
                        .param("from", from.toString())
                        .param("to", to.toString())
                        .param("search", "d3"),
                    null)
                .andExpect(status().isOk()));
    assertThat(searched.get("rows")).hasSize(1);
    JsonNode byBranch =
        body(
            owner(
                    w.t(),
                    get(PERSONNEL + "/performance")
                        .param("from", from.toString())
                        .param("to", to.toString())
                        .param("branchId", far),
                    null)
                .andExpect(status().isOk()));
    assertThat(byBranch.get("rows")).hasSize(1);
    assertThat(byBranch.get("rows").get(0).get("fullName").asText()).isEqualTo("Sürücü D4");
    String company =
        jdbc.queryForObject(
            "select id::text from \"%s\".company where is_default".formatted(schema(w)),
            String.class);
    JsonNode byCompany =
        body(
            owner(
                    w.t(),
                    get(PERSONNEL + "/performance")
                        .param("from", from.toString())
                        .param("to", to.toString())
                        .param("companyId", company),
                    null)
                .andExpect(status().isOk()));
    assertThat(byCompany.get("rows")).hasSize(3);

    // Maske: yalnız PERSONNEL_VIEW — ciro/kâr ve ücret yok, sefer/km var.
    String plain = userWith(w.t(), "duz", Set.of("PERSONNEL_VIEW"));
    JsonNode plainReport =
        body(
            as(
                    w.t(),
                    plain,
                    get(PERSONNEL + "/performance")
                        .param("from", from.toString())
                        .param("to", to.toString()),
                    null)
                .andExpect(status().isOk()));
    JsonNode p2 = rowOf(plainReport, "Sürücü D2");
    assertThat(p2.get("trips").asLong()).isEqualTo(1);
    assertThat(p2.get("km").decimalValue()).isEqualByComparingTo("250");
    for (String field :
        List.of(
            "revenueTl",
            "marginTl",
            "salaryTl",
            "bonusTl",
            "perDiemTl",
            "totalPayTl",
            "payPerTripTl",
            "payPerKmTl",
            "payPercentOfRevenue")) {
      assertThat(p2.get(field).isNull()).as(field).isTrue();
    }
    assertThat(plainReport.toString()).doesNotContain("40000").doesNotContain("1000.00");
    assertThat(plainReport.get("totals").get("totalPayTl").isNull()).isTrue();

    // Ciro görür, ücret görmez: oran yok. Ücret görür, ciro görmez: oran yok.
    String finance = userWith(w.t(), "mali", Set.of("PERSONNEL_VIEW", "FINANCIAL_VIEW"));
    JsonNode f2 =
        rowOf(
            body(
                as(
                        w.t(),
                        finance,
                        get(PERSONNEL + "/performance")
                            .param("from", from.toString())
                            .param("to", to.toString()),
                        null)
                    .andExpect(status().isOk())),
            "Sürücü D2");
    assertThat(f2.get("revenueTl").decimalValue()).isEqualByComparingTo("1000");
    assertThat(f2.get("totalPayTl").isNull()).isTrue();
    assertThat(f2.get("payPercentOfRevenue").isNull()).isTrue();
    String payroll = userWith(w.t(), "bordro", Set.of("PERSONNEL_VIEW", "PAYROLL_VIEW"));
    JsonNode b2 =
        rowOf(
            body(
                as(
                        w.t(),
                        payroll,
                        get(PERSONNEL + "/performance")
                            .param("from", from.toString())
                            .param("to", to.toString()),
                        null)
                    .andExpect(status().isOk())),
            "Sürücü D2");
    assertThat(b2.get("revenueTl").isNull()).isTrue();
    assertThat(b2.get("totalPayTl").decimalValue()).isEqualByComparingTo("40000");
    assertThat(b2.get("payPerKmTl").decimalValue()).isEqualByComparingTo("160");
    assertThat(b2.get("payPercentOfRevenue").isNull()).isTrue();

    // Yetkisiz 403; dönem doğrulaması 400.
    String stranger = userWith(w.t(), "yabanci", Set.of("FLEET_VIEW"));
    as(w.t(), stranger, get(PERSONNEL + "/performance"), null).andExpect(status().isForbidden());
    owner(
            w.t(),
            get(PERSONNEL + "/performance")
                .param("from", to.toString())
                .param("to", from.toString()),
            null)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("PERIOD_INVALID"));
    owner(
            w.t(),
            get(PERSONNEL + "/performance")
                .param("from", TODAY.minusYears(7).toString())
                .param("to", to.toString()),
            null)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("PERIOD_TOO_LONG"));
    // Varsayılan dönem (içinde bulunulan ay) hata vermez.
    owner(w.t(), get(PERSONNEL + "/performance"), null).andExpect(status().isOk());

    // LIMITED: yalnız kendi iş yerinin sürücüleri; uzak iş yeri 403.
    String limited = limitedUser(w, Set.of("PERSONNEL_VIEW", "PAYROLL_VIEW"));
    JsonNode own =
        body(
            as(
                    w.t(),
                    limited,
                    get(PERSONNEL + "/performance")
                        .param("from", from.toString())
                        .param("to", to.toString()),
                    null)
                .andExpect(status().isOk()));
    assertThat(own.get("rows")).hasSize(2);
    assertThat(own.toString()).doesNotContain("Sürücü D4");
    as(
            w.t(),
            limited,
            get(PERSONNEL + "/performance")
                .param("from", from.toString())
                .param("to", to.toString())
                .param("branchId", far),
            null)
        .andExpect(status().isForbidden());
  }

  // --- yardımcılar

  private static JsonNode rowOf(JsonNode report, String name) {
    for (JsonNode row : report.get("rows")) {
      if (name.equals(row.get("fullName").asText())) {
        return row;
      }
    }
    throw new IllegalStateException("satır yok: " + name);
  }

  private static Instant later() {
    return Instant.now().plusSeconds(2 * 86400);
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

  private void advance(World w, String driver, String amount) throws Exception {
    owner(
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
        .andExpect(status().isCreated());
  }

  private void leave(World w, String driver, LocalDate from, LocalDate to) {
    String s = schema(w);
    jdbc.update(
        ("insert into \"%s\".driver_leave_request (id, driver_id, company_id, branch_id,"
                + " leave_type, start_date, end_date, channel, status, requested_at, created_by,"
                + " created_at, updated_by, updated_at, deleted)"
                + " select ?, d.id, b.company_id, d.branch_id, 'PAID', ?, ?, 'OFFICE', 'APPROVED',"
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
