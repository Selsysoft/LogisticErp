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
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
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
import org.springframework.jdbc.core.JdbcTemplate;

/** P10-B6: sürücü ve araç performans puanı, ağırlık ayarı, uygunluk ve öneri sırası. */
class PerformanceScoreIT extends DriverAdvanceSupport {

  private static final String FLEET = "/api/v1/fleet";
  private static final String WEIGHTS = FLEET + "/performance-score/weights";
  private static final String THRESHOLDS = FLEET + "/performance-score/thresholds";
  private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.SECONDS);

  @Autowired PerformanceScoreQuery scoreQuery;
  @Autowired TenantRepository tenants;
  @Autowired JdbcTemplate jdbc;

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
      assertThat(scoreQuery.driverTrips(List.of(), TODAY, 500)).isEmpty();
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

  @Test
  void thresholdsAreFirmSettingsDefaultsKeepTodaysScoreAndChangesRescore() throws Exception {
    World w = world("psc-thr");
    Drv d = linkedDriver(w, "T1");
    for (String plate : List.of("34TH01", "34TH02")) {
      deliver(
          w,
          trip(w, d.id(), plate, NOW.minus(3, ChronoUnit.DAYS), NOW.plus(1, ChronoUnit.DAYS)),
          NOW.minus(1, ChronoUnit.HOURS));
    }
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

    // Varsayılanlar göçteki (eski sabit) değerler; puan bugünküyle aynı: 2/30 sefer = 6,7.
    JsonNode defaults = body(owner(w.t(), get(THRESHOLDS), null).andExpect(status().isOk()));
    assertThat(defaults.get("tripTarget").asInt()).isEqualTo(30);
    assertThat(defaults.get("longHaulKm").asInt()).isEqualTo(500);
    assertThat(defaults.get("documentPenalty").asInt()).isEqualTo(25);
    assertThat(defaults.get("incidentPenalty").asInt()).isEqualTo(20);
    assertThat(defaults.get("ageZeroYears").asInt()).isEqualTo(15);
    assertThat(defaults.get("fuelZeroPercent").asInt()).isEqualTo(40);
    assertThat(defaults.get("repairZeroTlPerKm").decimalValue()).isEqualByComparingTo("3");
    assertThat(driverScore(w, d.id())).isEqualByComparingTo("6.7");

    // Sefer hedefi 2 olunca aynı sürücü tam puan alır; kayıt saklı puanı da yeniler.
    Map<String, Object> next = thresholds(2, 500, 40, "3");
    owner(w.t(), put(THRESHOLDS), next)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.tripTarget").value(2));
    assertThat(driverScore(w, d.id())).isEqualByComparingTo("100");
    JsonNode list = body(owner(w.t(), get(FLEET + "/drivers"), null));
    assertThat(list.get("content").get(0).get("score").decimalValue()).isEqualByComparingTo("100");
    assertThat(body(owner(w.t(), get(THRESHOLDS), null)).get("tripTarget").asInt()).isEqualTo(2);

    // Aralık dışı değer 422, eksik alan 400; kayıt değişmez.
    for (Map<String, Object> bad :
        List.of(
            thresholds(0, 500, 40, "3"),
            thresholds(30, 0, 40, "3"),
            thresholds(30, 500, 501, "3"),
            thresholds(30, 500, 40, "0"))) {
      owner(w.t(), put(THRESHOLDS), bad)
          .andExpect(status().isUnprocessableEntity())
          .andExpect(jsonPath("$.code").value("SCORE_THRESHOLD_RANGE"));
    }
    Map<String, Object> missing = new HashMap<>(next);
    missing.remove("tripTarget");
    owner(w.t(), put(THRESHOLDS), missing).andExpect(status().isBadRequest());
    assertThat(body(owner(w.t(), get(THRESHOLDS), null)).get("tripTarget").asInt()).isEqualTo(2);

    // Okuma FLEET_VIEW, yazma FLEET_EDIT; sınırlı (LIMITED) kullanıcı okur.
    String viewer = userWith(w.t(), "thrview", Set.of("FLEET_VIEW"));
    as(w.t(), viewer, get(THRESHOLDS), null).andExpect(status().isOk());
    as(w.t(), viewer, put(THRESHOLDS), next).andExpect(status().isForbidden());
    String outsider = userWith(w.t(), "throut", Set.of("SHIPMENT_VIEW"));
    as(w.t(), outsider, get(THRESHOLDS), null).andExpect(status().isForbidden());
    String limited = limitedUser(w, "thrlim", Set.of("FLEET_VIEW"));
    as(w.t(), limited, get(THRESHOLDS), null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.tripTarget").value(2));
    // R-SEC ORTA-3: kiracı geneli ayar ve toplu yeniden hesaplama LIMITED düzenleyiciye kapalı.
    String limitedEditor = limitedUser(w, "thrlimed", Set.of("FLEET_VIEW", "FLEET_EDIT"));
    as(w.t(), limitedEditor, put(THRESHOLDS), next)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("BRANCH_SCOPE_ALL_REQUIRED"));
    as(w.t(), limitedEditor, put(WEIGHTS), Map.of("weights", List.of(weight("AGE", 10))))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("BRANCH_SCOPE_ALL_REQUIRED"));
    as(w.t(), limitedEditor, post(FLEET + "/performance-score/recalculate"), null)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("BRANCH_SCOPE_ALL_REQUIRED"));
    assertThat(body(owner(w.t(), get(THRESHOLDS), null)).get("tripTarget").asInt()).isEqualTo(2);
  }

  @Test
  void thresholdSaveInsertsRowWhenNoActiveRowExists() throws Exception {
    World w = world("psc-thr0");
    jdbc.update("update %s.performance_score_threshold set deleted = true".formatted(schema(w)));
    assertThat(body(owner(w.t(), get(THRESHOLDS), null)).get("tripTarget").asInt()).isEqualTo(30);

    owner(w.t(), put(THRESHOLDS), thresholds(7, 500, 40, "3"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.tripTarget").value(7));
    assertThat(body(owner(w.t(), get(THRESHOLDS), null)).get("tripTarget").asInt()).isEqualTo(7);
    // İkinci kayıt yeni satır açmaz, var olanı günceller.
    owner(w.t(), put(THRESHOLDS), thresholds(8, 500, 40, "3")).andExpect(status().isOk());
    assertThat(
            jdbc.queryForObject(
                "select count(*) from %s.performance_score_threshold where deleted = false"
                    .formatted(schema(w)),
                Long.class))
        .isEqualTo(1);
    assertThat(body(owner(w.t(), get(THRESHOLDS), null)).get("tripTarget").asInt()).isEqualTo(8);
  }

  @Test
  void fuelDeviationComesFromRealFuelEntriesOfSameKindVehicles() throws Exception {
    World w = world("psc-fuel");
    String heavy = vehicle(w, "34FU01");
    String frugal = vehicle(w, "34FU02");
    String a = driverRecord(w.t(), "FU1", w.branch());
    String b = driverRecord(w.t(), "FU2", w.branch());
    LocalDate from = TODAY.minusDays(30);
    // Ağır: 1000 km'de 400 L (40 L/100 km); tutumlu: 1000 km'de 200 L (20 L/100 km).
    fill(w, heavy, from.plusDays(1), "10000", "50");
    fill(w, heavy, from.plusDays(5), "11000", "400");
    leg(w, shipmentLeg(w, from), heavy, a, from.plusDays(2), "10000", "11000");
    fill(w, frugal, from.plusDays(1), "20000", "50");
    fill(w, frugal, from.plusDays(5), "21000", "200");
    leg(w, shipmentLeg(w, from), frugal, b, from.plusDays(2), "20000", "21000");

    // Tür ortalaması 600 L / 2000 km = 30: ağır %33,3 fazla → 100 − 33,3 × 100/40 = 16,7.
    JsonNode heavyFuel = component(vehicleScore(w, heavy), "FUEL_DEVIATION");
    assertThat(heavyFuel.get("noData").asBoolean()).isFalse();
    assertThat(heavyFuel.get("subScore").decimalValue()).isEqualByComparingTo("16.7");
    assertThat(heavyFuel.get("rawValue").asText()).isEqualTo("40 L/100 km (tür ortalaması 30)");
    assertThat(component(vehicleScore(w, frugal), "FUEL_DEVIATION").get("subScore").decimalValue())
        .isEqualByComparingTo("100");

    // Sıfır eşiği %80 olunca: 100 − 33,3 × 100/80 = 58,3.
    owner(w.t(), put(THRESHOLDS), thresholds(30, 500, 80, "3")).andExpect(status().isOk());
    assertThat(component(vehicleScore(w, heavy), "FUEL_DEVIATION").get("subScore").decimalValue())
        .isEqualByComparingTo("58.3");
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

  private JsonNode vehicleScore(World w, String vehicle) throws Exception {
    return body(owner(w.t(), get(FLEET + "/vehicles/" + vehicle + "/score"), null));
  }

  private BigDecimal driverScore(World w, String driver) throws Exception {
    return body(owner(w.t(), get(FLEET + "/drivers/" + driver + "/score"), null))
        .get("score")
        .decimalValue();
  }

  private static Map<String, Object> thresholds(
      int tripTarget, int longHaulKm, int fuelZeroPercent, String repair) {
    Map<String, Object> body = new HashMap<>();
    body.put("tripTarget", tripTarget);
    body.put("longHaulKm", longHaulKm);
    body.put("documentPenalty", 25);
    body.put("incidentPenalty", 20);
    body.put("ageZeroYears", 15);
    body.put("fuelZeroPercent", fuelZeroPercent);
    body.put("repairZeroTlPerKm", new BigDecimal(repair));
    return body;
  }

  private String schema(World w) {
    return "tenant_" + w.t().replace('-', '_');
  }

  /** Tam dolum (yakıt gideri) kaydı; iki tam dolum arası bir depodur. */
  private void fill(World w, String vehicle, LocalDate date, String km, String liters) {
    String s = schema(w);
    jdbc.update(
        ("insert into %s.vehicle_expense (id, vehicle_id, kind, expense_date, odometer_km, amount,"
                + " currency, tl_amount, branch_id, company_id, paid_by, liters, partial_fill,"
                + " created_by, created_at, updated_by, updated_at, deleted)"
                + " values (?, ?, 'FUEL', ?, ?, 1000, 'TRY', 1000, ?,"
                + " (select company_id from %s.branch where id = ?), 'UTTS', ?, false,"
                + " 'test', now(), 'test', now(), false)")
            .formatted(s, s),
        UUID.randomUUID(),
        UUID.fromString(vehicle),
        date,
        new BigDecimal(km),
        UUID.fromString(w.branch()),
        UUID.fromString(w.branch()),
        new BigDecimal(liters));
  }

  /** Yeni sefer; dönen değer ilk etabın kimliği. */
  private String shipmentLeg(World w, LocalDate day) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", w.customer());
    body.put("branchId", w.branch());
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", at(day).toString());
    body.put("plannedDelivery", at(day.plusDays(1)).toString());
    body.put("currency", "TRY");
    body.put("manualNet", "1000");
    body.put("cargo", List.of(Map.of("description", "Yük", "weightKg", "1000")));
    JsonNode shipment =
        body(
            owner(w.t(), post("/api/v1/shipment/shipments"), body).andExpect(status().isCreated()));
    return shipment.get("legs").get(0).get("id").asText();
  }

  private void leg(
      World w,
      String legId,
      String vehicle,
      String driver,
      LocalDate day,
      String start,
      String end) {
    jdbc.update(
        ("update %s.shipment_leg set vehicle_id = ?, driver_id = ?, planned_start = ?,"
                + " planned_end = ?, start_odometer = ?, end_odometer = ? where id = ?")
            .formatted(schema(w)),
        UUID.fromString(vehicle),
        UUID.fromString(driver),
        Timestamp.from(at(day)),
        Timestamp.from(at(day.plusDays(1))),
        new BigDecimal(start),
        new BigDecimal(end),
        UUID.fromString(legId));
  }

  private static Instant at(LocalDate day) {
    return day.atTime(8, 0).atZone(TENANT_ZONE).toInstant();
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
