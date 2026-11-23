package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

/**
 * P7-B2 (7.2, 7.3, 7.4, 7.7): deponun (iki tam dolum arası) seferlere km oranında paylaştırılması,
 * sürücü tüketim ortalamasının yalnız seferlerden hesaplanması, araç toplamı = sefer + sefer dışı,
 * 1 yıllık veride süre ve sabit sorgu sayısı, mali maske, yetki ve kapsam.
 */
class FuelAllocationIT extends DriverAdvanceSupport {

  private static final String FLEET = "/api/v1/fleet";
  private static final LocalDate FROM = TODAY.minusDays(60);

  @Autowired JdbcTemplate jdbc;
  @Autowired EntityManagerFactory emf;

  @Test
  void depoSeferlereKmOranindaPaylasilirToplamDepoyaEsitYuvarlamaSonPaya() throws Exception {
    World w = world("fa-split");
    String vehicle = vehicle(w, "34FA01");
    String a = driverRecord(w.t(), "FA1", w.branch());
    String b = driverRecord(w.t(), "FA2", w.branch());
    fill(w, vehicle, FROM.plusDays(1), "10000", "50", false, "1500");
    // Depo 1: 10000 → 11000, 300 L / 9000 TL; A 400 km, B 600 km.
    fill(w, vehicle, FROM.plusDays(5), "11000", "300", false, "9000");
    leg(w, shipment(w), vehicle, a, FROM.plusDays(2), "10000", "10400");
    leg(w, shipment(w), vehicle, b, FROM.plusDays(3), "10400", "11000");
    // Depo 2: 11000 → 11900, 100 L / 100 TL; üç eşit etap → 33.33 / 33.33 / 33.34.
    fill(w, vehicle, FROM.plusDays(9), "11900", "100", false, "100");
    leg(w, shipment(w), vehicle, a, FROM.plusDays(6), "11000", "11300");
    leg(w, shipment(w), vehicle, b, FROM.plusDays(7), "11300", "11600");
    leg(w, shipment(w), vehicle, a, FROM.plusDays(8), "11600", "11900");

    JsonNode body = ok(owner(w.t(), fuelAllocation(vehicle, null), null));

    JsonNode tanks = body.get("tanks");
    assertThat(tanks).hasSize(2);
    JsonNode first = tanks.get(0);
    assertThat(first.get("km").decimalValue()).isEqualByComparingTo("1000");
    assertThat(first.get("liters").decimalValue()).isEqualByComparingTo("300");
    assertThat(first.get("shares")).hasSize(2);
    assertThat(first.get("shares").get(0).get("liters").decimalValue()).isEqualByComparingTo("120");
    assertThat(first.get("shares").get(0).get("amountTl").decimalValue())
        .isEqualByComparingTo("3600");
    assertThat(first.get("shares").get(0).get("driverId").asText()).isEqualTo(a);
    assertThat(first.get("shares").get(0).get("driverName").asText()).isEqualTo("Sürücü FA1");
    assertThat(first.get("shares").get(1).get("liters").decimalValue()).isEqualByComparingTo("180");
    JsonNode second = tanks.get(1).get("shares");
    assertThat(List.of(second.get(0), second.get(1), second.get(2)))
        .extracting(s -> s.get("liters").decimalValue().toPlainString())
        .containsExactly("33.33", "33.33", "33.34");

    // Sefer satırları: L/100 km, TL/km ve sürücünün bu araçtaki ortalaması.
    JsonNode trips = body.get("trips");
    assertThat(trips).hasSize(5);
    JsonNode row = trips.get(0);
    assertThat(row.get("km").decimalValue()).isEqualByComparingTo("400");
    assertThat(row.get("litersPer100Km").decimalValue()).isEqualByComparingTo("30");
    assertThat(row.get("tlPerKm").decimalValue()).isEqualByComparingTo("9");
    assertThat(row.get("shipmentNumber").asText()).isNotBlank();
    // A: (120 + 33.33 + 33.34) L / 1000 km = 18.67 L/100 km.
    assertThat(row.get("driverLitersPer100Km").decimalValue()).isEqualByComparingTo("18.67");

    JsonNode summary = body.get("summary");
    assertThat(summary.get("totalLiters").decimalValue()).isEqualByComparingTo("400");
    assertThat(summary.get("tripLiters").decimalValue()).isEqualByComparingTo("400");
    assertThat(summary.get("nonTripLiters").decimalValue()).isEqualByComparingTo("0");
    assertThat(summary.get("totalAmountTl").decimalValue()).isEqualByComparingTo("9100");
    assertThat(summary.get("averageTlPerLiter").decimalValue()).isEqualByComparingTo("22.75");
    assertThat(summary.get("tlPerKm").decimalValue()).isEqualByComparingTo("4.79");

    // Mali görme izni olmayan: litre görünür, tutarlar null.
    String noFinance = userWith(w.t(), "filo", Set.of("FLEET_VIEW"));
    JsonNode masked =
        body(as(w.t(), noFinance, fuelAllocation(vehicle, null), null).andExpect(status().isOk()));
    assertThat(masked.get("tanks").get(0).get("liters").decimalValue()).isEqualByComparingTo("300");
    assertThat(masked.get("tanks").get(0).get("amountTl").isNull()).isTrue();
    assertThat(masked.get("tanks").get(0).get("shares").get(0).get("amountTl").isNull()).isTrue();
    assertThat(masked.get("trips").get(0).get("tlPerKm").isNull()).isTrue();
    assertThat(masked.get("summary").get("totalAmountTl").isNull()).isTrue();
    assertThat(masked.get("summary").get("averageTlPerLiter").isNull()).isTrue();
    assertThat(masked.get("summary").get("totalLiters").decimalValue()).isEqualByComparingTo("400");
  }

  @Test
  void seferDisiYakitSurucuOrtalamasiniDegistirmezAracToplamiSeferArtiSeferDisi() throws Exception {
    World w = world("fa-drv");
    String vehicle = vehicle(w, "34FA02");
    String a = driverRecord(w.t(), "FB1", w.branch());
    fill(w, vehicle, FROM.plusDays(1), "20000", "40", false, "1200");
    fill(w, vehicle, FROM.plusDays(4), "21000", "300", false, "9000");
    leg(w, shipment(w), vehicle, a, FROM.plusDays(2), "20000", "21000");

    assertThat(driverRate(w, a)).isEqualByComparingTo("30");

    // Sefersiz dönem: 1000 km, 600 L (araçta kalır, hiçbir sürücüye yazılmaz).
    fill(w, vehicle, FROM.plusDays(20), "22000", "600", false, "18000");
    assertThat(driverRate(w, a)).isEqualByComparingTo("30");
    JsonNode list =
        body(
            owner(w.t(), get(FLEET + "/drivers").param("search", "FB1"), null)
                .andExpect(status().isOk()));
    assertThat(list.get("content").get(0).get("fuelLitersPer100Km").decimalValue())
        .isEqualByComparingTo("30");

    JsonNode summary = ok(owner(w.t(), fuelAllocation(vehicle, null), null)).get("summary");
    assertThat(summary.get("tripLiters").decimalValue()).isEqualByComparingTo("300");
    assertThat(summary.get("nonTripLiters").decimalValue()).isEqualByComparingTo("600");
    assertThat(summary.get("totalLiters").decimalValue())
        .isEqualByComparingTo(
            summary
                .get("tripLiters")
                .decimalValue()
                .add(summary.get("nonTripLiters").decimalValue()));
    assertThat(summary.get("tripKm").decimalValue()).isEqualByComparingTo("1000");
    assertThat(summary.get("nonTripKm").decimalValue()).isEqualByComparingTo("1000");
    assertThat(summary.get("totalKm").decimalValue()).isEqualByComparingTo("2000");
    assertThat(summary.get("litersPer100Km").decimalValue()).isEqualByComparingTo("45");
    assertThat(summary.get("tripAmountTl").decimalValue()).isEqualByComparingTo("9000");
    assertThat(summary.get("nonTripAmountTl").decimalValue()).isEqualByComparingTo("18000");

    // Seferi olmayan sürücüde ortalama boş.
    String idle = driverRecord(w.t(), "FB2", w.branch());
    JsonNode detail =
        body(owner(w.t(), get(FLEET + "/drivers/" + idle), null).andExpect(status().isOk()));
    assertThat(detail.get("fuelLitersPer100Km").isNull()).isTrue();
  }

  @Test
  void birYillikVerideBirSaniyeAltindaVeSorguSayisiSabit() throws Exception {
    World w = world("fa-perf");
    String small = vehicle(w, "34FA03");
    String big = vehicle(w, "34FA04");
    String a = driverRecord(w.t(), "FC1", w.branch());
    String b = driverRecord(w.t(), "FC2", w.branch());
    String shipment = shipment(w);
    // Küçük: tek depo, tek etap.
    fill(w, small, TODAY.minusDays(10), "1000", "10", false, "300");
    fill(w, small, TODAY.minusDays(5), "2000", "300", false, "9000");
    leg(w, shipment, small, a, TODAY.minusDays(8), "1000", "2000");
    // Büyük: 80 dolum (her 4. kısmi), 60 etap, ~1 yıl.
    BigDecimal km = new BigDecimal("100000");
    for (int i = 0; i < 80; i++) {
      fill(w, big, TODAY.minusDays(360 - i * 4L), km.toPlainString(), "350", i % 4 == 3, "10500");
      km = km.add(new BigDecimal("1100"));
    }
    String first = shipment(w);
    BigDecimal start = new BigDecimal("100000");
    for (int i = 0; i < 60; i++) {
      BigDecimal end = start.add(new BigDecimal("1200"));
      if (i == 0) {
        leg(w, first, big, a, TODAY.minusDays(359), start.toPlainString(), end.toPlainString());
      } else {
        extraLeg(
            w, first, i + 1, big, i % 2 == 0 ? a : b, TODAY.minusDays(359 - i * 5L), start, end);
      }
      start = end.add(new BigDecimal("200"));
    }
    LocalDate yearAgo = TODAY.minusDays(365);
    Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
    stats.setStatisticsEnabled(true);
    ok(owner(w.t(), fuelAllocation(small, yearAgo), null)); // ısınma
    stats.clear();
    ok(owner(w.t(), fuelAllocation(small, yearAgo), null));
    long smallStatements = stats.getPrepareStatementCount();

    stats.clear();
    long begin = System.nanoTime();
    JsonNode body = ok(owner(w.t(), fuelAllocation(big, yearAgo), null));
    long millis = (System.nanoTime() - begin) / 1_000_000;
    long bigStatements = stats.getPrepareStatementCount();

    assertThat(body.get("trips")).hasSize(60);
    assertThat(body.get("tanks").size()).isGreaterThan(50);
    assertThat(millis).as("yanıt süresi ms").isLessThan(1000);
    assertThat(bigStatements).as("sorgu sayısı sabit").isEqualTo(smallStatements);
    JsonNode summary = body.get("summary");
    assertThat(summary.get("totalLiters").decimalValue())
        .isEqualByComparingTo(
            summary
                .get("tripLiters")
                .decimalValue()
                .add(summary.get("nonTripLiters").decimalValue()));

    // Sürücü listesi de sabit sorguyla (sayfa başına).
    stats.clear();
    owner(w.t(), get(FLEET + "/drivers"), null).andExpect(status().isOk());
    long listStatements = stats.getPrepareStatementCount();
    stats.clear();
    driverRecord(w.t(), "FC3", w.branch());
    stats.clear();
    owner(w.t(), get(FLEET + "/drivers"), null).andExpect(status().isOk());
    assertThat(stats.getPrepareStatementCount()).isEqualTo(listStatements);
    stats.setStatisticsEnabled(false);
  }

  @Test
  void yetkiKapsamVeDogrulama() throws Exception {
    World w = world("fa-sec");
    String other = newBranch(w.t(), "B2");
    String mine = vehicleIn(w, "34FA05", w.branch());
    String foreign = vehicleIn(w, "34FA06", other);

    String noFleet = userWith(w.t(), "yetkisiz", Set.of("BRANCH_VIEW"));
    as(w.t(), noFleet, fuelAllocation(mine, null), null).andExpect(status().isForbidden());

    owner(w.t(), fuelAllocation(UUID.randomUUID().toString(), null), null)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("VEHICLE_NOT_FOUND"));
    owner(
            w.t(),
            get(FLEET + "/vehicles/" + mine + "/fuel-allocation")
                .param("from", TODAY.toString())
                .param("to", TODAY.minusDays(1).toString()),
            null)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("PERIOD_INVALID"));
    // Varsayılan dönem (son 12 ay): veri yoksa boş özet.
    JsonNode empty =
        body(
            owner(w.t(), get(FLEET + "/vehicles/" + mine + "/fuel-allocation"), null)
                .andExpect(status().isOk()));
    assertThat(empty.get("tanks")).isEmpty();
    assertThat(empty.get("summary").get("totalLiters").decimalValue()).isEqualByComparingTo("0");
    assertThat(empty.get("summary").get("litersPer100Km").isNull()).isTrue();

    String limited = limitedUser(w, "sinirli", w.branch());
    as(w.t(), limited, fuelAllocation(mine, null), null).andExpect(status().isOk());
    as(w.t(), limited, fuelAllocation(foreign, null), null)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("BRANCH_OUT_OF_SCOPE"));
  }

  // --- yardımcılar

  private JsonNode ok(ResultActions actions) throws Exception {
    return body(actions.andExpect(status().isOk()));
  }

  private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
      fuelAllocation(String vehicle, LocalDate from) {
    return get(FLEET + "/vehicles/" + vehicle + "/fuel-allocation")
        .param("from", (from != null ? from : FROM).toString())
        .param("to", TODAY.toString());
  }

  private BigDecimal driverRate(World w, String driver) throws Exception {
    JsonNode detail =
        body(owner(w.t(), get(FLEET + "/drivers/" + driver), null).andExpect(status().isOk()));
    return detail.get("fuelLitersPer100Km").decimalValue();
  }

  private String schema(World w) {
    return "tenant_" + w.t().replace('-', '_');
  }

  private void fill(
      World w,
      String vehicle,
      LocalDate date,
      String km,
      String liters,
      boolean partial,
      String tl) {
    String s = schema(w);
    jdbc.update(
        ("insert into %s.vehicle_expense (id, vehicle_id, kind, expense_date, odometer_km, amount,"
                + " currency, tl_amount, branch_id, company_id, paid_by, liters, partial_fill,"
                + " created_by, created_at, updated_by, updated_at, deleted)"
                + " values (?, ?, 'FUEL', ?, ?, ?, 'TRY', ?, ?,"
                + " (select company_id from %s.branch where id = ?), 'UTTS', ?, ?,"
                + " 'test', now(), 'test', now(), false)")
            .formatted(s, s),
        UUID.randomUUID(),
        UUID.fromString(vehicle),
        date,
        new BigDecimal(km),
        new BigDecimal(tl),
        new BigDecimal(tl),
        UUID.fromString(w.branch()),
        UUID.fromString(w.branch()),
        new BigDecimal(liters),
        partial);
  }

  /** Yeni sefer; dönen değer ilk etabın kimliği. */
  private String shipment(World w) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", w.customer());
    body.put("branchId", w.branch());
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", at(FROM).toString());
    body.put("plannedDelivery", at(FROM.plusDays(1)).toString());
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

  private void extraLeg(
      World w,
      String firstLeg,
      int sequence,
      String vehicle,
      String driver,
      LocalDate day,
      BigDecimal start,
      BigDecimal end) {
    String s = schema(w);
    jdbc.update(
        ("insert into %s.shipment_leg (id, shipment_id, sequence_no, origin, destination,"
                + " planned_start, planned_end, vehicle_id, driver_id, start_odometer, end_odometer,"
                + " created_by, created_at, updated_by, updated_at, deleted)"
                + " select ?, shipment_id, ?, 'A', 'B', ?, ?, ?, ?, ?, ?, 'test', now(), 'test',"
                + " now(), false from %s.shipment_leg where id = ?")
            .formatted(s, s),
        UUID.randomUUID(),
        sequence,
        Timestamp.from(at(day)),
        Timestamp.from(at(day.plusDays(1))),
        UUID.fromString(vehicle),
        UUID.fromString(driver),
        start,
        end,
        UUID.fromString(firstLeg));
  }

  private String vehicleIn(World w, String plate, String branch) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", "TRUCK");
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    body.put("branchId", branch);
    return id(owner(w.t(), post(FLEET + "/vehicles"), body));
  }

  private String limitedUser(World w, String name, String branch) throws Exception {
    String token = userWith(w.t(), name, Set.of("FLEET_VIEW", "BRANCH_VIEW"));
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
    scope.put("branchIds", List.of(branch));
    scope.put("defaultBranchId", branch);
    owner(w.t(), put("/api/v1/identity/users/" + userId + "/branch-scope"), scope)
        .andExpect(status().isOk());
    return token;
  }

  private static Instant at(LocalDate day) {
    return day.atTime(8, 0).atZone(TENANT_ZONE).toInstant();
  }
}
