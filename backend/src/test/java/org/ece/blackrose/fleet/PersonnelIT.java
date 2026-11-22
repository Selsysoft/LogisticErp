package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * P5-B4 personel kartı (9.12, 9.14, 2.11): tek kart, şirkete bağlı personel carisi, sürücülerden
 * idempotent üretim, maskeli liste, düz okuma denetimi, iş yeri kapsamı.
 */
class PersonnelIT extends DriverAdvanceSupport {

  private static final String PERSONNEL = "/api/v1/personnel";
  private static final String FLEET = "/api/v1/fleet";
  private static final String TCKN = "10000000146";
  private static final String IBAN = "TR330006100519786457841326";

  @Autowired JdbcTemplate jdbc;
  @Autowired TenantRepository tenants;

  /** İkinci şirket ve onun iş yeri + kasası. */
  record Second(String company, String branch, String cash) {}

  @Test
  void fromDriversIsIdempotentAndAdvanceLandsOnDriversOwnCompany() throws Exception {
    World w = world("per1");
    Second b = second(w);
    String driverA = driverRecord(w.t(), "S1", w.branch());
    String driverB = driverRecord(w.t(), "S2", b.branch());

    JsonNode first =
        body(owner(w.t(), post(PERSONNEL + "/from-drivers"), null).andExpect(status().isOk()));
    assertThat(first.get("created").asInt()).isEqualTo(2);
    assertThat(first.get("existing").asInt()).isZero();
    JsonNode again =
        body(owner(w.t(), post(PERSONNEL + "/from-drivers"), null).andExpect(status().isOk()));
    assertThat(again.get("created").asInt()).isZero();
    assertThat(again.get("existing").asInt()).isEqualTo(2);
    assertThat(count(w, "select count(*) from %s.personnel")).isEqualTo(2);

    JsonNode cardB = cardOfDriver(w, driverB);
    String accountB = driverAccount(w, driverB);
    assertThat(cardB.get("companyId").asText()).isEqualTo(b.company());
    assertThat(cardB.get("accountId").asText()).isEqualTo(accountB);
    assertThat(cardB.get("driver").asBoolean()).isTrue();
    assertThat(accountCompany(w, accountB)).isEqualTo(b.company());
    String companyA = companyOf(w, w.branch());
    assertThat(cardOfDriver(w, driverA).get("companyId").asText()).isEqualTo(companyA);
    assertThat(accountCompany(w, driverAccount(w, driverA))).isEqualTo(companyA);

    // (1) Sürücü avansı sürücünün şirketindeki personel carisine yazılır.
    owner(
            w.t(),
            post(FLEET + "/drivers/" + driverB + "/advances"),
            Map.of(
                "branchId",
                b.branch(),
                "fundAccountId",
                b.cash(),
                "money",
                money("300"),
                "date",
                TODAY.toString()))
        .andExpect(status().isCreated());
    assertThat(transactions(w, accountB, b.company())).isEqualTo(1);
    assertThat(transactions(w, accountB, companyA)).isZero();
    // Başka şirketin kasasıyla ödeme yazılmaz.
    Map<String, Object> pay = new HashMap<>();
    pay.put("kind", "BONUS");
    pay.put("money", money("100"));
    pay.put("fundAccountId", w.cash());
    pay.put("date", TODAY.toString());
    owner(w.t(), post(FLEET + "/drivers/" + driverB + "/payments"), pay)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("COMPANY_MISMATCH"));
    pay.put("fundAccountId", b.cash());
    owner(w.t(), post(FLEET + "/drivers/" + driverB + "/payments"), pay)
        .andExpect(status().isCreated());
    assertThat(transactions(w, accountB, b.company())).isEqualTo(3);
    assertThat(audits(w, "PERSONNEL_FROM_DRIVERS")).isEqualTo(2);
  }

  @Test
  void paymentCreatesMissingCardAndDriverOnOtherCompanysTripKeepsOwnCompany() throws Exception {
    World w = world("per2");
    Second b = second(w);
    String driver = driverRecord(w.t(), "S1", w.branch());
    String account = driverAccount(w, driver);
    String companyA = companyOf(w, w.branch());

    // Kart yokken doğrudan ödeme kartı ve şirket bağını kurar.
    Map<String, Object> pay = new HashMap<>();
    pay.put("kind", "BONUS");
    pay.put("money", money("50"));
    pay.put("fundAccountId", w.cash());
    pay.put("date", TODAY.toString());
    owner(w.t(), post(FLEET + "/drivers/" + driver + "/payments"), pay)
        .andExpect(status().isCreated());
    assertThat(cardOfDriver(w, driver).get("companyId").asText()).isEqualTo(companyA);
    assertThat(accountCompany(w, account)).isEqualTo(companyA);

    // (4) B şirketinin seferi için ofis avans talebi: talep ve cari hareketi A'da kalır.
    String shipment = otherCompanyShipment(w, b);
    String request =
        id(
            owner(
                w.t(),
                post(FLEET + "/drivers/" + driver + "/advance-requests"),
                Map.of(
                    "kind",
                    "TRIP",
                    "shipmentId",
                    shipment,
                    "money",
                    money("400"),
                    "channel",
                    "OFFICE")));
    owner(w.t(), post(FLEET + "/advance-requests/" + request + "/forward"), null)
        .andExpect(status().isOk());
    owner(w.t(), post(FLEET + "/advance-requests/" + request + "/approve"), null)
        .andExpect(status().isOk());
    owner(
            w.t(),
            post(FLEET + "/advance-requests/" + request + "/pay"),
            Map.of("fundAccountId", b.cash(), "date", TODAY.toString()))
        .andExpect(status().isUnprocessableEntity());
    owner(
            w.t(),
            post(FLEET + "/advance-requests/" + request + "/pay"),
            Map.of("fundAccountId", w.cash(), "date", TODAY.toString()))
        .andExpect(status().isOk());
    assertThat(transactions(w, account, b.company())).isZero();
    assertThat(transactions(w, account, companyA)).isEqualTo(3);
  }

  @Test
  void unboundAccountWithOtherCompanyMovementIsNotBoundAndDriverIsSkipped() throws Exception {
    World w = world("per-lock");
    Second b = second(w);
    String driver = driverRecord(w.t(), "S9", b.branch());
    String account = driverAccount(w, driver);
    Map<String, Object> pay = new HashMap<>();
    pay.put("kind", "BONUS");
    pay.put("money", money("70"));
    pay.put("fundAccountId", b.cash());
    pay.put("date", TODAY.toString());
    owner(w.t(), post(FLEET + "/drivers/" + driver + "/payments"), pay)
        .andExpect(status().isCreated());
    // Eski veri: cari şirketsiz, B şirketinde hareketi var; sürücü A şirketinin iş yerinde.
    String s = "\"" + schema(w) + "\"";
    jdbc.update("delete from " + s + ".personnel where driver_id = ?::uuid", driver);
    jdbc.update("update " + s + ".account set company_id = null where id = ?::uuid", account);
    jdbc.update(
        "update " + s + ".driver set branch_id = ?::uuid where id = ?::uuid", w.branch(), driver);

    JsonNode result =
        body(owner(w.t(), post(PERSONNEL + "/from-drivers"), null).andExpect(status().isOk()));
    assertThat(result.get("skippedDriverCodes").toString()).contains("S9");
    assertThat(accountCompany(w, account)).isNull();
  }

  @Test
  void driverWithCardCannotMoveToOtherCompanysBranch() throws Exception {
    World w = world("per-move");
    Second b = second(w);
    String driver = driverRecord(w.t(), "S8", w.branch());
    Map<String, Object> pay = new HashMap<>();
    pay.put("kind", "BONUS");
    pay.put("money", money("20"));
    pay.put("fundAccountId", w.cash());
    pay.put("date", TODAY.toString());
    owner(w.t(), post(FLEET + "/drivers/" + driver + "/payments"), pay)
        .andExpect(status().isCreated());

    Map<String, Object> update = new HashMap<>();
    update.put("fullName", "Sürücü S8");
    update.put("status", "ACTIVE");
    update.put("branchId", b.branch());
    owner(w.t(), put(FLEET + "/drivers/" + driver), update)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("DRIVER_COMPANY_LOCKED"));
    // Aynı şirket içinde iş yeri değişimi serbest.
    update.put("branchId", w.branch());
    owner(w.t(), put(FLEET + "/drivers/" + driver), update).andExpect(status().isOk());
  }

  @Test
  void officeCardMasksPersonalDataAuditsPlainReadAndValidates() throws Exception {
    World w = world("per3");
    String viewer = userWith(w.t(), "izleyen", Set.of("PERSONNEL_VIEW"));
    String stranger = userWith(w.t(), "yabanci", Set.of("FLEET_VIEW"));

    Map<String, Object> body = new HashMap<>();
    body.put("fullName", "Ayşe Muhasebe");
    body.put("position", "Muhasebe");
    body.put("branchId", w.branch());
    body.put("hireDate", TODAY.minusYears(1).toString());
    body.put("nationalId", TCKN);
    body.put("iban", "tr33 0006 1005 1978 6457 8413 26");
    body.put("address", "Gizli Sokak 7");

    as(w.t(), viewer, post(PERSONNEL), body).andExpect(status().isForbidden());
    JsonNode created = body(owner(w.t(), post(PERSONNEL), body).andExpect(status().isCreated()));
    String id = created.get("id").asText();
    assertThat(created.get("nationalIdMasked").asText()).isEqualTo("*******0146");
    assertThat(created.get("ibanMasked").asText()).isEqualTo("TR33 **** 1326");
    assertThat(created.get("status").asText()).isEqualTo("ACTIVE");
    assertThat(created.get("driver").asBoolean()).isFalse();
    assertThat(created.toString())
        .doesNotContain(TCKN)
        .doesNotContain(IBAN)
        .doesNotContain("Gizli");
    String account = created.get("accountId").asText();
    assertThat(accountCompany(w, account)).isEqualTo(companyOf(w, w.branch()));
    assertThat(
            jdbc.queryForObject(
                "select type from \"%s\".account where id = ?::uuid".formatted(schema(w)),
                String.class,
                account))
        .isEqualTo("EMPLOYEE");

    // (3) Liste yalnız maskeli; düz değer yalnız ayrı uçta, düzenleme izniyle ve denetimle.
    JsonNode list =
        body(
            as(w.t(), viewer, get(PERSONNEL).param("search", "ayşe"), null)
                .andExpect(status().isOk()));
    assertThat(list.get("totalElements").asInt()).isEqualTo(1);
    assertThat(list.toString()).doesNotContain(TCKN).doesNotContain(IBAN).contains("*******0146");
    assertThat(
            body(owner(w.t(), get(PERSONNEL).param("search", TCKN), null))
                .get("totalElements")
                .asInt())
        .isEqualTo(1);
    as(w.t(), stranger, get(PERSONNEL), null).andExpect(status().isForbidden());
    as(w.t(), viewer, get(PERSONNEL + "/" + id + "/personal-data"), null)
        .andExpect(status().isForbidden());
    JsonNode plain =
        body(
            owner(w.t(), get(PERSONNEL + "/" + id + "/personal-data"), null)
                .andExpect(status().isOk()));
    assertThat(plain.get("nationalId").asText()).isEqualTo(TCKN);
    assertThat(plain.get("iban").asText()).isEqualTo(IBAN);
    assertThat(plain.get("address").asText()).isEqualTo("Gizli Sokak 7");
    assertThat(audits(w, "PERSONNEL_PERSONAL_DATA_VIEWED")).isEqualTo(1);
    assertThat(audits(w, "PERSONNEL_CREATED")).isEqualTo(1);

    // Süzgeç adetleri.
    JsonNode facets =
        body(as(w.t(), viewer, get(PERSONNEL + "/facets"), null).andExpect(status().isOk()));
    assertThat(facets.toString()).contains("\"position\"").contains("Muhasebe");
    owner(w.t(), get(PERSONNEL + "/facets").param("facet", "nope"), null)
        .andExpect(status().isBadRequest());
    assertThat(
            body(owner(w.t(), get(PERSONNEL).param("driver", "true"), null))
                .get("totalElements")
                .asInt())
        .isZero();
    owner(w.t(), get(PERSONNEL).param("sort", "secret,asc"), null)
        .andExpect(status().isBadRequest());

    // Doğrulama.
    Map<String, Object> bad = new HashMap<>(body);
    bad.put("fullName", " ");
    owner(w.t(), post(PERSONNEL), bad).andExpect(status().isBadRequest());
    bad.put("fullName", "Başka");
    owner(w.t(), post(PERSONNEL), bad)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("NATIONAL_ID_TAKEN"));
    bad.put("nationalId", "12345678901");
    owner(w.t(), post(PERSONNEL), bad)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("NATIONAL_ID_INVALID"));
    bad.remove("nationalId");
    bad.put("iban", "TR330006100519786457841327");
    owner(w.t(), post(PERSONNEL), bad)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("IBAN_INVALID"));

    // Güncelleme: ayrılış tarihsiz LEFT 422; tarih girişten önce 422; doğru olan 200.
    Map<String, Object> update = new HashMap<>(body);
    update.put("position", "Muhasebe Şefi");
    update.put("status", "LEFT");
    update.remove("nationalId");
    update.remove("iban");
    update.remove("address");
    owner(w.t(), put(PERSONNEL + "/" + id), update)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("PERSONNEL_EXIT_DATE_REQUIRED"));
    update.put("exitDate", TODAY.minusYears(2).toString());
    owner(w.t(), put(PERSONNEL + "/" + id), update)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("PERSONNEL_DATES_INVALID"));
    update.put("exitDate", TODAY.toString());
    JsonNode updated =
        body(owner(w.t(), put(PERSONNEL + "/" + id), update).andExpect(status().isOk()));
    assertThat(updated.get("status").asText()).isEqualTo("LEFT");
    assertThat(updated.get("position").asText()).isEqualTo("Muhasebe Şefi");
    assertThat(updated.get("nationalIdMasked").asText()).isEqualTo("*******0146");
    assertThat(audits(w, "PERSONNEL_UPDATED")).isEqualTo(1);
    // Başka şirketin iş yerine taşınamaz (cari şirkette kalır).
    Second b = second(w);
    update.put("branchId", b.branch());
    owner(w.t(), put(PERSONNEL + "/" + id), update)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("PERSONNEL_COMPANY_LOCKED"));
    owner(w.t(), get(PERSONNEL + "/" + java.util.UUID.randomUUID()), null)
        .andExpect(status().isNotFound());
  }

  @Test
  void driverLinkAndUserLinkAreUnique() throws Exception {
    World w = world("per4");
    Second b = second(w);
    String driver = driverRecord(w.t(), "S1", w.branch());
    Map<String, Object> body = new HashMap<>();
    body.put("fullName", "Sürücü S1");
    body.put("branchId", b.branch());
    body.put("driverId", driver);
    owner(w.t(), post(PERSONNEL), body)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("PERSONNEL_DRIVER_COMPANY_MISMATCH"));
    body.put("branchId", w.branch());
    JsonNode card = body(owner(w.t(), post(PERSONNEL), body).andExpect(status().isCreated()));
    assertThat(card.get("accountId").asText()).isEqualTo(driverAccount(w, driver));
    owner(w.t(), post(PERSONNEL), body)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PERSONNEL_DRIVER_TAKEN"));

    String userId = ownerUserId(w);
    Map<String, Object> office = new HashMap<>();
    office.put("fullName", "Ofis");
    office.put("branchId", w.branch());
    office.put("userId", userId);
    owner(w.t(), post(PERSONNEL), office).andExpect(status().isCreated());
    office.put("fullName", "Ofis 2");
    owner(w.t(), post(PERSONNEL), office)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PERSONNEL_USER_TAKEN"));
    office.put("userId", java.util.UUID.randomUUID().toString());
    owner(w.t(), post(PERSONNEL), office)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));

    // Kart varken from-drivers yeni kart açmaz.
    JsonNode result =
        body(owner(w.t(), post(PERSONNEL + "/from-drivers"), null).andExpect(status().isOk()));
    assertThat(result.get("created").asInt()).isZero();
    assertThat(result.get("existing").asInt()).isEqualTo(1);
  }

  @Test
  void limitedUserSeesAndWritesOnlyOwnBranch() throws Exception {
    World w = world("per5");
    String far = newBranch(w.t(), "UZAK");
    driverRecord(w.t(), "S1", w.branch());
    driverRecord(w.t(), "S2", far);
    Map<String, Object> body = new HashMap<>();
    body.put("fullName", "Uzak Personel");
    body.put("branchId", far);
    String farId = id(owner(w.t(), post(PERSONNEL), body));

    String limited = limitedUser(w, Set.of("PERSONNEL_VIEW", "PERSONNEL_EDIT"));
    // LIMITED from-drivers yalnız görünür sürücüleri işler.
    JsonNode result =
        body(
            as(w.t(), limited, post(PERSONNEL + "/from-drivers"), null).andExpect(status().isOk()));
    assertThat(result.get("created").asInt()).isEqualTo(1);
    JsonNode list = body(as(w.t(), limited, get(PERSONNEL), null).andExpect(status().isOk()));
    assertThat(list.get("totalElements").asInt()).isEqualTo(1);
    as(w.t(), limited, get(PERSONNEL + "/" + farId), null).andExpect(status().isForbidden());
    as(w.t(), limited, get(PERSONNEL + "/" + farId + "/personal-data"), null)
        .andExpect(status().isForbidden());
    Map<String, Object> update = new HashMap<>(body);
    update.put("status", "ACTIVE");
    as(w.t(), limited, put(PERSONNEL + "/" + farId), update).andExpect(status().isForbidden());
    as(w.t(), limited, post(PERSONNEL), body).andExpect(status().isForbidden());
    as(w.t(), limited, get(PERSONNEL).param("branchId", far), null)
        .andExpect(status().isForbidden());
  }

  // --- yardımcılar

  private Second second(World w) throws Exception {
    String company =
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
    String branch =
        id(
            owner(
                w.t(),
                post("/api/v1/organization/branches"),
                Map.of("code", "B1", "name", "B1 Merkez", "companyId", company)));
    return new Second(company, branch, fund(w.t(), "KASA-B1", branch));
  }

  private String otherCompanyShipment(World w, Second b) throws Exception {
    Instant pickup = Instant.now().plus(1, ChronoUnit.DAYS);
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", w.customer());
    body.put("branchId", b.branch());
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", pickup.toString());
    body.put("plannedDelivery", pickup.plus(1, ChronoUnit.DAYS).toString());
    body.put("currency", "TRY");
    body.put("manualNet", "1000");
    body.put("cargo", List.of(Map.of("description", "Yük", "weightKg", "1000")));
    return id(owner(w.t(), post("/api/v1/shipment/shipments"), body));
  }

  private String limitedUser(World w, Set<String> permissions) throws Exception {
    String token = userWith(w.t(), "sinirli", permissions);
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
    assertThat(token).isNotBlank();
    return login(w.t(), "sinirli@" + w.t() + ".test", PASSWORD, null).get("accessToken").asText();
  }

  private String ownerUserId(World w) throws Exception {
    for (JsonNode u :
        body(owner(w.t(), get("/api/v1/identity/users").param("size", "100"), null))
            .get("content")) {
      if (u.get("email").asText().equals(ownerEmail(w.t()))) {
        return u.get("id").asText();
      }
    }
    throw new IllegalStateException("sahip yok");
  }

  private JsonNode cardOfDriver(World w, String driverId) throws Exception {
    for (JsonNode row :
        body(owner(w.t(), get(PERSONNEL).param("size", "100"), null).andExpect(status().isOk()))
            .get("content")) {
      if (driverId.equals(row.path("driverId").asText())) {
        return row;
      }
    }
    throw new IllegalStateException("kart yok: " + driverId);
  }

  private String driverAccount(World w, String driverId) throws Exception {
    return body(owner(w.t(), get(FLEET + "/drivers/" + driverId), null)).get("accountId").asText();
  }

  private String schema(World w) {
    return tenants.findByCode(w.t()).orElseThrow().getSchemaName();
  }

  private String companyOf(World w, String branch) {
    return jdbc.queryForObject(
        "select company_id::text from \"%s\".branch where id = ?::uuid".formatted(schema(w)),
        String.class,
        branch);
  }

  private String accountCompany(World w, String account) {
    return jdbc.queryForObject(
        "select company_id::text from \"%s\".account where id = ?::uuid".formatted(schema(w)),
        String.class,
        account);
  }

  private int transactions(World w, String account, String company) {
    return jdbc.queryForObject(
        ("select count(*) from \"%s\".account_transaction where account_id = ?::uuid"
                + " and company_id = ?::uuid")
            .formatted(schema(w)),
        Integer.class,
        account,
        company);
  }

  private int count(World w, String sql) {
    return jdbc.queryForObject(sql.formatted("\"" + schema(w) + "\""), Integer.class);
  }

  private int audits(World w, String event) {
    return jdbc.queryForObject(
        "select count(*) from \"%s\".audit_log where event_type = ?".formatted(schema(w)),
        Integer.class,
        event);
  }
}
