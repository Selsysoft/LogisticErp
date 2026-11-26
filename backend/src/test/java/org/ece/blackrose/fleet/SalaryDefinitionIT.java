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
 * P8-B1 maaş tanımı (9.4): personel başına geçerlilik tarihli iki net tutar (Ana ödeme = resmi, Ek
 * ödeme = elden). Çakışmayan aralıklar, PAYROLL_VIEW/MANAGE, 80 satırlık toplu giriş tek işlemde,
 * maskeli denetim ve LIMITED kapsam.
 */
class SalaryDefinitionIT extends DriverAdvanceSupport {

  private static final String PERSONNEL = "/api/v1/personnel";
  private static final String SALARIES = PERSONNEL + "/salary-definitions";

  @Autowired JdbcTemplate jdbc;
  @Autowired TenantRepository tenants;

  @Test
  void rangesNeverOverlapAndChangeClosesPreviousRecord() throws Exception {
    World w = world("sal1");
    String person = office(w, "Ayşe Muhasebe", w.branch());
    LocalDate jan = TODAY.minusMonths(6).withDayOfMonth(1);
    LocalDate jun = TODAY.minusMonths(1).withDayOfMonth(1);

    JsonNode first =
        body(
            owner(
                    w.t(),
                    put(PERSONNEL + "/" + person + "/salary-definition"),
                    def("30000", "10000", jan, null))
                .andExpect(status().isOk()));
    assertThat(first.get("officialNet").decimalValue()).isEqualByComparingTo("30000");
    assertThat(first.get("cashNet").decimalValue()).isEqualByComparingTo("10000");
    assertThat(first.get("currency").asText()).isEqualTo("TRY");
    assertThat(first.get("openDebt").decimalValue()).isEqualByComparingTo("0");

    // Değişim: önceki kayıt yeni başlangıçtan bir gün önce kapanır.
    owner(
            w.t(),
            put(PERSONNEL + "/" + person + "/salary-definition"),
            def("32000", "12000", jun, null))
        .andExpect(status().isOk());
    assertThat(validTo(w, person, jan)).isEqualTo(jun.minusDays(1));
    assertThat(validTo(w, person, jun)).isNull();

    // Geriye dönük açık uçlu kayıt mevcut aralıklarla çakışır.
    owner(
            w.t(),
            put(PERSONNEL + "/" + person + "/salary-definition"),
            def("1", "1", jan.plusMonths(2), null))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SALARY_RANGE_OVERLAP"));
    owner(
            w.t(),
            put(PERSONNEL + "/" + person + "/salary-definition"),
            def("1", "1", jan.minusMonths(2), jan))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SALARY_RANGE_OVERLAP"));
    // Önceki dönem için kapalı aralık serbest.
    owner(
            w.t(),
            put(PERSONNEL + "/" + person + "/salary-definition"),
            def("20000", "5000", jan.minusYears(1), jan.minusDays(1)))
        .andExpect(status().isOk());
    owner(
            w.t(),
            put(PERSONNEL + "/" + person + "/salary-definition"),
            def("1", "1", jan, jan.minusDays(1)))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SALARY_RANGE_INVALID"));
    // Aynı gün başlayan kayıt düzeltmedir: eski kayıt silinir, etkin kayıt tek kalır.
    owner(
            w.t(),
            put(PERSONNEL + "/" + person + "/salary-definition"),
            def("33000", "12500", jun, null))
        .andExpect(status().isOk());
    assertThat(count(w, "select count(*) from %s.salary_definition where deleted = false"))
        .isEqualTo(3);
    assertThat(
            count(
                w,
                "select count(*) from %s.salary_definition where valid_to is null and deleted = false"))
        .isEqualTo(1);

    // Doğrulama: eksi tutar ve geçersiz para birimi 400; bilinmeyen personel 404.
    owner(w.t(), put(PERSONNEL + "/" + person + "/salary-definition"), def("-1", "0", jun, null))
        .andExpect(status().isBadRequest());
    Map<String, Object> bad = def("1", "0", jun, null);
    bad.put("currency", "try");
    owner(w.t(), put(PERSONNEL + "/" + person + "/salary-definition"), bad)
        .andExpect(status().isBadRequest());
    owner(
            w.t(),
            put(PERSONNEL + "/" + UUID.randomUUID() + "/salary-definition"),
            def("1", "0", jun, null))
        .andExpect(status().isNotFound());

    // Liste: bugün geçerli tanım; tanımı olan/olmayan süzgeci ve adetleri.
    office(w, "Tanımsız Kişi", w.branch());
    JsonNode list = body(owner(w.t(), get(SALARIES), null).andExpect(status().isOk()));
    assertThat(list.get("totalElements").asInt()).isEqualTo(2);
    JsonNode defined =
        body(owner(w.t(), get(SALARIES).param("defined", "true"), null).andExpect(status().isOk()));
    assertThat(defined.get("totalElements").asInt()).isEqualTo(1);
    JsonNode row = defined.get("content").get(0);
    assertThat(row.get("fullName").asText()).isEqualTo("Ayşe Muhasebe");
    assertThat(row.get("officialNet").decimalValue()).isEqualByComparingTo("33000");
    assertThat(row.get("cashNet").decimalValue()).isEqualByComparingTo("12500");
    assertThat(row.get("validFrom").asText()).isEqualTo(jun.toString());
    JsonNode past =
        body(
            owner(w.t(), get(SALARIES).param("defined", "true").param("asOf", jan.toString()), null)
                .andExpect(status().isOk()));
    assertThat(past.get("content").get(0).get("officialNet").decimalValue())
        .isEqualByComparingTo("30000");
    JsonNode undefined =
        body(
            owner(w.t(), get(SALARIES).param("defined", "false"), null).andExpect(status().isOk()));
    assertThat(undefined.get("content").get(0).get("fullName").asText()).isEqualTo("Tanımsız Kişi");
    assertThat(undefined.get("content").get(0).get("definitionId").isNull()).isTrue();
    JsonNode facets =
        body(owner(w.t(), get(SALARIES + "/facets"), null).andExpect(status().isOk()));
    assertThat(facets.toString())
        .contains("\"defined\"")
        .contains("\"company\"")
        .contains("Muhasebe");
    owner(w.t(), get(SALARIES + "/facets").param("facet", "nope"), null)
        .andExpect(status().isBadRequest());
    owner(w.t(), get(SALARIES).param("sort", "officialNet,asc"), null)
        .andExpect(status().isBadRequest());
    assertThat(
            body(owner(
                    w.t(),
                    get(SALARIES).param("search", "ayşe").param("sort", "fullName,desc"),
                    null))
                .get("totalElements")
                .asInt())
        .isEqualTo(1);

    // (4) Denetim: her değişiklik bir olay; ayrıntıda tutar maskeli.
    List<String> details =
        jdbc.queryForList(
            "select details from \"%s\".audit_log where event_type = 'SALARY_DEFINITION_CHANGED'"
                .formatted(schema(w)),
            String.class);
    assertThat(details).hasSize(4);
    assertThat(details)
        .allSatisfy(
            d ->
                assertThat(d)
                    .contains("official: ***")
                    .contains("cash: ***")
                    .doesNotContain("30000")
                    .doesNotContain("33000")
                    .doesNotContain("12500"));
  }

  @Test
  void cashPaymentShowsOpenDriverDebtAndOtherResponsesCarryNoSalary() throws Exception {
    World w = world("sal2");
    String driver = driverRecord(w.t(), "S1", w.branch());
    owner(
            w.t(),
            post("/api/v1/fleet/drivers/" + driver + "/advances"),
            Map.of(
                "branchId",
                w.branch(),
                "fundAccountId",
                w.cash(),
                "money",
                money("300"),
                "date",
                TODAY.toString()))
        .andExpect(status().isCreated());
    String card = cardOfDriver(w, driver);

    JsonNode saved =
        body(
            owner(
                    w.t(),
                    put(PERSONNEL + "/" + card + "/salary-definition"),
                    def("98765.43", "45678.91", TODAY, null))
                .andExpect(status().isOk()));
    assertThat(saved.get("openDebt").decimalValue()).isEqualByComparingTo("300");

    // (2) Maaş alanı diğer yanıtlarda yok (sahip dahil).
    String personnelList =
        owner(w.t(), get(PERSONNEL), null).andReturn().getResponse().getContentAsString();
    String personnelDetail =
        owner(w.t(), get(PERSONNEL + "/" + card), null)
            .andReturn()
            .getResponse()
            .getContentAsString();
    String driverDetail =
        owner(w.t(), get("/api/v1/fleet/drivers/" + driver), null)
            .andReturn()
            .getResponse()
            .getContentAsString();
    for (String text : List.of(personnelList, personnelDetail, driverDetail)) {
      assertThat(text)
          .doesNotContain("98765")
          .doesNotContain("45678")
          .doesNotContain("officialNet")
          .doesNotContain("cashNet");
    }

    // (2) PAYROLL_VIEW yoksa 403; yalnız VIEW ile okuma serbest, yazma 403.
    String noPayroll =
        userWith(w.t(), "nopay", Set.of("PERSONNEL_VIEW", "PERSONNEL_EDIT", "FLEET_VIEW"));
    as(w.t(), noPayroll, get(SALARIES), null).andExpect(status().isForbidden());
    as(w.t(), noPayroll, get(SALARIES + "/facets"), null).andExpect(status().isForbidden());
    as(
            w.t(),
            noPayroll,
            put(PERSONNEL + "/" + card + "/salary-definition"),
            def("1", "1", TODAY, null))
        .andExpect(status().isForbidden());
    Map<String, Object> bulkRow = def("1", "1", TODAY, null);
    bulkRow.put("personnelId", card);
    as(w.t(), noPayroll, post(SALARIES + "/bulk"), Map.of("rows", List.of(bulkRow)))
        .andExpect(status().isForbidden());
    String reader = userWith(w.t(), "payview", Set.of("PAYROLL_VIEW"));
    JsonNode seen = body(as(w.t(), reader, get(SALARIES), null).andExpect(status().isOk()));
    assertThat(seen.toString()).contains("98765.43");
    as(
            w.t(),
            reader,
            put(PERSONNEL + "/" + card + "/salary-definition"),
            def("1", "1", TODAY, null))
        .andExpect(status().isForbidden());
  }

  @Test
  void bulkSavesEightyRowsInOneTransactionAndRejectsAllOnRowErrors() throws Exception {
    World w = world("sal3");
    List<String> people = new ArrayList<>();
    for (int i = 0; i < 80; i++) {
      people.add(office(w, "Personel %02d".formatted(i), w.branch()));
    }
    LocalDate from = TODAY.withDayOfMonth(1);
    List<Map<String, Object>> rows = new ArrayList<>();
    for (String person : people) {
      Map<String, Object> row = def("25000", "5000", from, null);
      row.put("personnelId", person);
      rows.add(row);
    }
    JsonNode result =
        body(
            owner(w.t(), post(SALARIES + "/bulk"), Map.of("rows", rows))
                .andExpect(status().isOk()));
    assertThat(result.get("saved").asInt()).isEqualTo(80);
    assertThat(count(w, "select count(*) from %s.salary_definition where deleted = false"))
        .isEqualTo(80);
    assertThat(
            count(
                w,
                "select count(*) from %s.audit_log where event_type = 'SALARY_DEFINITION_CHANGED'"))
        .isEqualTo(80);

    // Satır hatası: hiçbir satır yazılmaz, hatalar satır numarasıyla döner.
    List<Map<String, Object>> next = new ArrayList<>();
    Map<String, Object> ok = def("26000", "5000", from.plusMonths(1), null);
    ok.put("personnelId", people.get(0));
    next.add(ok);
    Map<String, Object> overlap = def("26000", "5000", from.minusMonths(1), from);
    overlap.put("personnelId", people.get(1));
    next.add(overlap);
    Map<String, Object> missing = def("26000", "5000", from, null);
    missing.put("personnelId", UUID.randomUUID().toString());
    next.add(missing);
    Map<String, Object> twice = def("27000", "5000", from.plusMonths(1), null);
    twice.put("personnelId", people.get(0));
    next.add(twice);
    owner(w.t(), post(SALARIES + "/bulk"), Map.of("rows", next))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SALARY_BULK_INVALID"))
        .andExpect(jsonPath("$.details[0]").value("row=2:SALARY_RANGE_OVERLAP"))
        .andExpect(jsonPath("$.details[1]").value("row=3:PERSONNEL_NOT_FOUND"))
        .andExpect(jsonPath("$.details[2]").value("row=4:SALARY_DUPLICATE_ROW"));
    assertThat(count(w, "select count(*) from %s.salary_definition where deleted = false"))
        .isEqualTo(80);
    assertThat(count(w, "select count(*) from %s.salary_definition where valid_to is not null"))
        .isZero();
    owner(w.t(), post(SALARIES + "/bulk"), Map.of("rows", List.of()))
        .andExpect(status().isBadRequest());
  }

  @Test
  void limitedUserSeesAndWritesOnlyOwnBranch() throws Exception {
    World w = world("sal4");
    String far = newBranch(w.t(), "UZAK");
    String near = office(w, "Yakın Personel", w.branch());
    String farPerson = office(w, "Uzak Personel", far);
    owner(
            w.t(),
            put(PERSONNEL + "/" + farPerson + "/salary-definition"),
            def("40000", "1", TODAY, null))
        .andExpect(status().isOk());

    String limited = limitedUser(w, Set.of("PAYROLL_VIEW", "PAYROLL_MANAGE"));
    JsonNode list = body(as(w.t(), limited, get(SALARIES), null).andExpect(status().isOk()));
    assertThat(list.get("totalElements").asInt()).isEqualTo(1);
    assertThat(list.toString()).doesNotContain("40000").doesNotContain("Uzak Personel");
    as(w.t(), limited, get(SALARIES).param("branchId", far), null)
        .andExpect(status().isForbidden());
    as(
            w.t(),
            limited,
            put(PERSONNEL + "/" + farPerson + "/salary-definition"),
            def("1", "1", TODAY, null))
        .andExpect(status().isForbidden());
    Map<String, Object> row = def("1", "1", TODAY, null);
    row.put("personnelId", farPerson);
    as(w.t(), limited, post(SALARIES + "/bulk"), Map.of("rows", List.of(row)))
        .andExpect(status().isForbidden());
    as(
            w.t(),
            limited,
            put(PERSONNEL + "/" + near + "/salary-definition"),
            def("20000", "2000", TODAY, null))
        .andExpect(status().isOk());
  }

  // --- yardımcılar

  private static Map<String, Object> def(
      String official, String cash, LocalDate from, LocalDate to) {
    Map<String, Object> body = new HashMap<>();
    body.put("officialNet", new BigDecimal(official));
    body.put("cashNet", new BigDecimal(cash));
    body.put("validFrom", from.toString());
    if (to != null) {
      body.put("validTo", to.toString());
    }
    return body;
  }

  private String office(World w, String name, String branch) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("fullName", name);
    body.put("position", "Muhasebe");
    body.put("branchId", branch);
    return id(owner(w.t(), post(PERSONNEL), body));
  }

  private String cardOfDriver(World w, String driverId) throws Exception {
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

  private LocalDate validTo(World w, String person, LocalDate from) {
    return jdbc.queryForObject(
        ("select valid_to from \"%s\".salary_definition where personnel_id = ?::uuid"
                + " and valid_from = ? and deleted = false")
            .formatted(schema(w)),
        LocalDate.class,
        person,
        from);
  }

  private String schema(World w) {
    return tenants.findByCode(w.t()).orElseThrow().getSchemaName();
  }

  private int count(World w, String sql) {
    return jdbc.queryForObject(sql.formatted("\"" + schema(w) + "\""), Integer.class);
  }
}
