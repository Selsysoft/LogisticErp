package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.fleet.score.PerformanceScoreQuery;
import org.ece.blackrose.fleet.score.ScoreTypes.ScoreSubject;
import org.ece.blackrose.tenant.TenantContext;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** P10-B6: sürücü ve araç performans puanı, ağırlık ayarı, uygunluk ve öneri sırası. */
class PerformanceScoreIT extends DriverAdvanceSupport {

  private static final String FLEET = "/api/v1/fleet";
  private static final String WEIGHTS = FLEET + "/performance-score/weights";
  private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.SECONDS);

  @Autowired PerformanceScoreQuery scoreQuery;
  @Autowired TenantRepository tenants;

  @Test
  void driverComponentsComeFromKnownDataAndWeightsChangeTheScore() throws Exception {
    World w = world("psc-drv");
    Drv d = linkedDriver(w, "S1");
    // Geç teslim: planlanan teslim 2 gün önce, tutanak 1 saat önce.
    deliver(
        w,
        trip(w, d.id(), "34PS01", NOW.minus(3, ChronoUnit.DAYS), NOW.minus(2, ChronoUnit.DAYS)),
        NOW.minus(1, ChronoUnit.HOURS));
    // Zamanında teslim: planlanan teslim yarın. Seferde reddedilen bir masraf.
    String onTimeTrip = trip(w, d.id(), "34PS02", NOW, NOW.plus(1, ChronoUnit.DAYS));
    Map<String, Object> expense = new HashMap<>();
    expense.put("driverId", d.id());
    expense.put("shipmentId", onTimeTrip);
    expense.put("kind", "FUEL");
    expense.put("money", money("100"));
    expense.put("date", TODAY.toString());
    expense.put("channel", "PHONE");
    String expenseId = id(owner(w.t(), post("/api/v1/shipment/driver-expenses"), expense));
    owner(
            w.t(),
            post("/api/v1/shipment/driver-expenses/" + expenseId + "/reject"),
            Map.of("note", "Fiş yok"))
        .andExpect(status().isOk());
    deliver(w, onTimeTrip, NOW);
    // Sürücülü bir hasar olayı (kasadan ödendi; araca onarım gideri yazar).
    Map<String, Object> damage = new HashMap<>();
    damage.put("type", "DAMAGE");
    damage.put("date", TODAY.toString());
    damage.put("vehicleId", vehicle(w, "34IN01"));
    damage.put("driverId", d.id());
    damage.put("branchId", w.branch());
    damage.put("money", money("250"));
    damage.put("paidBy", "FUND");
    damage.put("fundAccountId", w.cash());
    id(owner(w.t(), post(FLEET + "/incidents"), damage));

    JsonNode score = body(owner(w.t(), get(FLEET + "/drivers/" + d.id() + "/score"), null));
    assertThat(score.get("subjectType").asText()).isEqualTo("DRIVER");
    assertThat(score.get("name").asText()).isEqualTo("Sürücü S1");
    assertThat(score.get("periodFrom").asText()).isEqualTo(TODAY.minusMonths(6).toString());
    JsonNode onTime = component(score, "ON_TIME");
    assertThat(onTime.get("subScore").decimalValue()).isEqualByComparingTo("50");
    assertThat(onTime.get("rawValue").asText()).isEqualTo("1/2 sefer zamanında");
    assertThat(component(score, "TRIP_COUNT").get("subScore").decimalValue())
        .isEqualByComparingTo("6.7");
    assertThat(component(score, "LONG_HAUL").get("subScore").decimalValue())
        .isEqualByComparingTo("0");
    JsonNode expenses = component(score, "EXPENSE_REJECTION");
    assertThat(expenses.get("subScore").decimalValue()).isEqualByComparingTo("0");
    assertThat(expenses.get("rawValue").asText()).isEqualTo("1/1 masraf reddedildi");
    assertThat(component(score, "DRIVER_DOCUMENTS").get("subScore").decimalValue())
        .isEqualByComparingTo("100");
    JsonNode incidents = component(score, "INCIDENTS");
    assertThat(incidents.get("subScore").decimalValue()).isEqualByComparingTo("80");
    assertThat(incidents.get("rawValue").asText()).isEqualTo("1 ceza/hasar");
    assertThat(score.get("score").decimalValue()).isEqualByComparingTo(expected(score));

    // Yalnız zamanında teslim sayılırsa puan 50 olur; kayıt puanları hemen yeniler.
    owner(
            w.t(),
            put(WEIGHTS),
            Map.of(
                "weights",
                List.of(
                    weight("ON_TIME", 100),
                    weight("TRIP_COUNT", 0),
                    weight("LONG_HAUL", 0),
                    weight("EXPENSE_REJECTION", 0),
                    weight("DRIVER_DOCUMENTS", 0),
                    weight("INCIDENTS", 0))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[?(@.component == 'ON_TIME')].weight").value(100));
    JsonNode reweighted = body(owner(w.t(), get(FLEET + "/drivers/" + d.id() + "/score"), null));
    assertThat(reweighted.get("score").decimalValue()).isEqualByComparingTo("50");
    assertThat(reweighted.get("score").decimalValue())
        .isNotEqualByComparingTo(score.get("score").decimalValue());
    JsonNode list = body(owner(w.t(), get(FLEET + "/drivers"), null));
    assertThat(list.get("content").get(0).get("score").decimalValue()).isEqualByComparingTo("50");
    JsonNode detail = body(owner(w.t(), get(FLEET + "/drivers/" + d.id()), null));
    assertThat(detail.get("score").decimalValue()).isEqualByComparingTo("50");

    // Sorgu katmanı: etap → araç eşlemesi (yakıt payı için) ve boş kimlik listesi.
    JsonNode leg =
        body(owner(w.t(), get("/api/v1/shipment/shipments/" + onTimeTrip), null))
            .get("legs")
            .get(0);
    TenantContext.set(w.t(), tenants.findByCode(w.t()).orElseThrow().getSchemaName());
    try {
      UUID legId = UUID.fromString(leg.get("id").asText());
      assertThat(scoreQuery.legVehicles(List.of(legId)))
          .containsEntry(legId, UUID.fromString(leg.get("vehicleId").asText()));
      assertThat(scoreQuery.legVehicles(List.of())).isEmpty();
      assertThat(scoreQuery.driverTrips(List.of(), TODAY)).isEmpty();
      assertThat(scoreQuery.expenseDecisions(List.of(), TODAY, TODAY)).isEmpty();
      assertThat(scoreQuery.tripKm(List.of(), TODAY)).isEmpty();
      assertThat(scoreQuery.scores(ScoreSubject.DRIVER, List.of())).isEmpty();
    } finally {
      TenantContext.clear();
    }

    // Sürücü uygulamasına puan dönmez.
    for (String path :
        List.of(
            "/api/v1/driver/me",
            "/api/v1/driver/trips",
            "/api/v1/driver/trips/list?scope=PAST",
            "/api/v1/driver/earnings")) {
      String response =
          as(w.t(), d.token(), get(path), null)
              .andExpect(status().isOk())
              .andReturn()
              .getResponse()
              .getContentAsString();
      assertThat(response.toLowerCase(Locale.ROOT)).as(path).doesNotContain("score");
    }
  }

  @Test
  void vehicleScoreUsesAgeAndManualConditionAndSkipsSubcontractedVehicles() throws Exception {
    World w = world("psc-veh");
    Map<String, Object> body = new HashMap<>();
    body.put("plate", "34VH01");
    body.put("kind", "TRUCK");
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    body.put("modelYear", 2020);
    String vehicle = id(owner(w.t(), post(FLEET + "/vehicles"), body));

    owner(
            w.t(),
            put(FLEET + "/vehicles/" + vehicle + "/condition"),
            Map.of("rating", 4, "ratedOn", TODAY.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.rating").value(4));
    JsonNode card = body(owner(w.t(), get(FLEET + "/vehicles/" + vehicle), null));
    assertThat(card.get("conditionRating").asInt()).isEqualTo(4);
    assertThat(card.get("conditionRatedOn").asText()).isEqualTo(TODAY.toString());

    JsonNode score = body(owner(w.t(), get(FLEET + "/vehicles/" + vehicle + "/score"), null));
    int age = TODAY.getYear() - 2020;
    BigDecimal ageScore =
        BigDecimal.valueOf(100)
            .subtract(
                BigDecimal.valueOf(age * 100L)
                    .divide(BigDecimal.valueOf(15), 1, RoundingMode.HALF_UP))
            .max(BigDecimal.ZERO);
    assertThat(component(score, "AGE").get("subScore").decimalValue())
        .isEqualByComparingTo(ageScore);
    assertThat(component(score, "AGE").get("rawValue").asText()).startsWith("2020 model");
    assertThat(component(score, "CONDITION").get("subScore").decimalValue())
        .isEqualByComparingTo("75");
    assertThat(component(score, "FUEL_DEVIATION").get("noData").asBoolean()).isTrue();
    assertThat(component(score, "REPAIR_COST").get("noData").asBoolean()).isTrue();
    // Zorunlu belgeleri yok: belge bileşeni düşük ama veri var.
    assertThat(component(score, "VEHICLE_DOCUMENTS").get("noData").asBoolean()).isFalse();
    assertThat(component(score, "VEHICLE_DOCUMENTS").get("rawValue").asText()).contains("sorun");
    assertThat(score.get("score").decimalValue()).isEqualByComparingTo(expected(score));

    // Değerlendirme doğrulaması.
    owner(
            w.t(),
            put(FLEET + "/vehicles/" + vehicle + "/condition"),
            Map.of("rating", 6, "ratedOn", TODAY.toString()))
        .andExpect(status().isBadRequest());
    owner(w.t(), put(FLEET + "/vehicles/" + vehicle + "/condition"), Map.of("rating", 3))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("CONDITION_DATE_REQUIRED"));
    owner(
            w.t(),
            put(FLEET + "/vehicles/" + vehicle + "/condition"),
            Map.of("rating", 3, "ratedOn", TODAY.plusDays(1).toString()))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("CONDITION_DATE_FUTURE"));

    // Piyasa aracı puanlanmaz.
    Map<String, Object> market = new HashMap<>(body);
    market.put("plate", "34MK01");
    market.put("ownership", "SUBCONTRACTED");
    String marketId = id(owner(w.t(), post(FLEET + "/vehicles"), market));
    owner(w.t(), get(FLEET + "/vehicles/" + marketId + "/score"), null)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SCORE_OWN_VEHICLE_ONLY"));

    JsonNode recalculated =
        body(owner(w.t(), post(FLEET + "/performance-score/recalculate"), null));
    assertThat(recalculated.get("vehicles").asInt()).isEqualTo(1);
  }

  @Test
  void suggestionPrefersFixedDriverThenScore() throws Exception {
    World w = world("psc-order");
    // Yalnız sefer sayısı sayılsın: seferli sürücü 3,3; seferi olmayanın puanı yok (ölçülemez).
    owner(
            w.t(),
            put(WEIGHTS),
            Map.of(
                "weights",
                List.of(
                    weight("ON_TIME", 0),
                    weight("TRIP_COUNT", 100),
                    weight("LONG_HAUL", 0),
                    weight("EXPENSE_REJECTION", 0),
                    weight("DRIVER_DOCUMENTS", 0),
                    weight("INCIDENTS", 0))))
        .andExpect(status().isOk());
    String low = driverRecord(w.t(), "LOW", w.branch());
    String high = driverRecord(w.t(), "HIGH", w.branch());
    String spareLow = driverRecord(w.t(), "SLOW", w.branch());
    String spareHigh = driverRecord(w.t(), "SHIGH", w.branch());
    for (String driver : List.of(high, spareHigh)) {
      String plate = driver.equals(high) ? "34TP01" : "34TP02";
      deliver(
          w,
          trip(w, driver, plate, NOW.minus(5, ChronoUnit.DAYS), NOW.minus(4, ChronoUnit.DAYS)),
          NOW.minus(4, ChronoUnit.DAYS));
    }
    String a = vehicle(w, "34AA01");
    String b = vehicle(w, "34BB01");
    vehicle(w, "34CC01");
    mapDriver(w, a, low);
    mapDriver(w, b, high);
    owner(w.t(), post(FLEET + "/performance-score/recalculate"), null).andExpect(status().isOk());

    Map<String, Object> request = new HashMap<>();
    request.put("from", TODAY.plusDays(1).toString());
    request.put("to", TODAY.plusDays(3).toString());
    request.put("dangerousGoods", false);
    JsonNode rows =
        body(
            owner(w.t(), post(FLEET + "/assignment-suggestions"), request)
                .andExpect(status().isOk()));
    List<String> plates = new ArrayList<>();
    rows.forEach(row -> plates.add(row.get("vehicle").get("plate").asText()));
    // Sabit sürücülü takımlar önce; aralarında puanı yüksek olan (plaka sırasına rağmen) önde.
    assertThat(plates.subList(0, 2)).containsExactly("34BB01", "34AA01");
    JsonNode first = rows.get(0);
    assertThat(first.get("score").decimalValue()).isEqualByComparingTo("3.3");
    assertThat(rows.get(1).hasNonNull("score")).isFalse();
    // Sabit sürücüsüz araç boştaki sürücülerden puanı yüksek olanı alır.
    JsonNode loose = rows.get(2);
    assertThat(loose.get("vehicle").get("plate").asText()).isEqualTo("34CC01");
    assertThat(loose.get("readyTeam").asBoolean()).isFalse();
    assertThat(loose.get("driver").get("id").asText()).isEqualTo(spareHigh);
    assertThat(spareLow).isNotBlank();
  }

  @Test
  void permissionsValidationAndBranchScopeAreEnforced() throws Exception {
    World w = world("psc-guard");
    String other = newBranch(w.t(), "PSC2");
    String mine = driverRecord(w.t(), "MINE", w.branch());
    String theirs = driverRecord(w.t(), "THEIRS", other);
    String truck = vehicle(w, "34GD01");

    String viewer = userWith(w.t(), "pscview", Set.of("FLEET_VIEW"));
    as(w.t(), viewer, get(WEIGHTS), null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(11));
    as(w.t(), viewer, put(WEIGHTS), Map.of("weights", List.of(weight("AGE", 10))))
        .andExpect(status().isForbidden());
    as(w.t(), viewer, post(FLEET + "/performance-score/recalculate"), null)
        .andExpect(status().isForbidden());
    as(
            w.t(),
            viewer,
            put(FLEET + "/vehicles/" + truck + "/condition"),
            Map.of("rating", 3, "ratedOn", TODAY.toString()))
        .andExpect(status().isForbidden());
    String outsider = userWith(w.t(), "pscout", Set.of("SHIPMENT_VIEW"));
    as(w.t(), outsider, get(FLEET + "/drivers/" + mine + "/score"), null)
        .andExpect(status().isForbidden());
    as(w.t(), outsider, get(FLEET + "/vehicles/" + truck + "/score"), null)
        .andExpect(status().isForbidden());

    owner(w.t(), put(WEIGHTS), Map.of("weights", List.of(weight("AGE", 101))))
        .andExpect(status().isBadRequest());
    owner(w.t(), put(WEIGHTS), Map.of("weights", List.of())).andExpect(status().isBadRequest());
    owner(
            w.t(),
            put(WEIGHTS),
            Map.of(
                "weights",
                List.of(
                    weight("AGE", 0),
                    weight("CONDITION", 0),
                    weight("FUEL_DEVIATION", 0),
                    weight("REPAIR_COST", 0),
                    weight("VEHICLE_DOCUMENTS", 0))))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SCORE_WEIGHTS_ZERO"));
    owner(w.t(), put(WEIGHTS), Map.of("weights", List.of(weight("AGE", 10), weight("AGE", 20))))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SCORE_WEIGHT_DUPLICATE"));

    String limited = limitedUser(w, "psclim", Set.of("FLEET_VIEW"));
    as(w.t(), limited, get(FLEET + "/drivers/" + mine + "/score"), null).andExpect(status().isOk());
    int code =
        as(w.t(), limited, get(FLEET + "/drivers/" + theirs + "/score"), null)
            .andReturn()
            .getResponse()
            .getStatus();
    assertThat(code).isIn(403, 404);
  }

  // --- yardımcılar

  private void deliver(World w, String shipmentId, Instant deliveredAt) throws Exception {
    String base = "/api/v1/shipment/shipments/" + shipmentId;
    for (String target : List.of("LOADED", "IN_TRANSIT")) {
      owner(w.t(), post(base + "/status"), Map.of("status", target)).andExpect(status().isOk());
    }
    owner(
            w.t(),
            post(base + "/pod"),
            Map.of("recipientName", "Teslim Alan", "deliveredAt", deliveredAt.toString()))
        .andExpect(status().isOk());
    owner(w.t(), post(base + "/status"), Map.of("status", "DELIVERED")).andExpect(status().isOk());
  }

  private void mapDriver(World w, String vehicle, String driver) throws Exception {
    owner(
            w.t(),
            post(FLEET + "/vehicles/" + vehicle + "/drivers"),
            Map.of("driverId", driver, "validFrom", TODAY.toString()))
        .andExpect(status().isCreated());
  }

  private String limitedUser(World w, String name, Set<String> permissions) throws Exception {
    Set<String> all = new java.util.HashSet<>(permissions);
    all.add("BRANCH_VIEW");
    String token = userWith(w.t(), name, all);
    String email = name + "@" + w.t() + ".test";
    String userId = null;
    for (JsonNode u :
        body(owner(w.t(), get("/api/v1/identity/users").param("size", "100"), null))
            .get("content")) {
      if (email.equals(u.get("email").asText())) {
        userId = u.get("id").asText();
      }
    }
    Map<String, Object> scope = new HashMap<>();
    scope.put("scope", "LIMITED");
    scope.put("branchIds", List.of(w.branch()));
    scope.put("defaultBranchId", w.branch());
    owner(w.t(), put("/api/v1/identity/users/" + userId + "/branch-scope"), scope)
        .andExpect(status().isOk());
    return token;
  }

  private static Map<String, Object> weight(String component, int value) {
    return Map.of("component", component, "weight", value);
  }

  private static JsonNode component(JsonNode score, String component) {
    for (JsonNode row : score.get("components")) {
      if (component.equals(row.get("component").asText())) {
        return row;
      }
    }
    throw new AssertionError("Bileşen yok: " + component);
  }

  /** Verisi olan bileşenlerin ağırlıklı ortalaması (veri yoksa ağırlık dağıtılır). */
  private static BigDecimal expected(JsonNode score) {
    BigDecimal sum = BigDecimal.ZERO;
    int total = 0;
    for (JsonNode row : score.get("components")) {
      if (!row.get("noData").asBoolean()) {
        sum =
            sum.add(
                row.get("subScore")
                    .decimalValue()
                    .multiply(BigDecimal.valueOf(row.get("weight").asInt())));
        total += row.get("weight").asInt();
      }
    }
    return sum.divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP);
  }
}
