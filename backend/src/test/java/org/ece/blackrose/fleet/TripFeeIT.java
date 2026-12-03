package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * DA-20b P3: şoföre göre seçimli sefer ücreti. Sefer ücretli (TRIP_FEE) şoförde teslim edilen her
 * sefer ücret kadar cariye alacak yazar, ayın ilk seferinden resmi maaş düşülür (3.000 − 500 =
 * 2.500, sonraki 3.000 → ay sonu elden 5.500); geç teslim edilen daha erken sefer ilk sefer olur
 * (yeniden eşleme, ters kayıt). Kâra tam ücret girer. Aylık modeldeki şoförde hiçbir şey yazılmaz.
 * Sefer ücretli şoförün turuna elle sefer ücreti girilemez.
 */
class TripFeeIT extends DriverAdvanceSupport {

  private static final String PERSONNEL = "/api/v1/personnel";
  private static final String SHIPMENTS = "/api/v1/shipment/shipments/";
  private static final YearMonth MONTH = YearMonth.from(TODAY).minusMonths(1);

  @Autowired JdbcTemplate jdbc;
  @Autowired TenantRepository tenants;

  @Test
  void seferUcretliSoforAyinIlkSeferindeResmiMaasMahsupEdilir() throws Exception {
    World w = world("tfee1");
    Drv d = linkedDriver(w, "TF1");
    String card = cardOfDriver(w, d.id());

    // Sefer ücretli modelde elden maaş 0 olmalı; ücretsiz seçim 422.
    Map<String, Object> wrong = definition("500", "100", "TRIP_FEE", "3000");
    owner(w.t(), put(PERSONNEL + "/" + card + "/salary-definition"), wrong)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("SALARY_TRIP_FEE_INVALID"));
    owner(
            w.t(),
            put(PERSONNEL + "/" + card + "/salary-definition"),
            definition("500", "0", "TRIP_FEE", null))
        .andExpect(status().isUnprocessableEntity());
    owner(
            w.t(),
            put(PERSONNEL + "/" + card + "/salary-definition"),
            definition("500", "0", "TRIP_FEE", "3000"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.payModel").value("TRIP_FEE"));

    String early = trip(w, d.id(), "34 TF 01", noon(MONTH.atDay(5)), noon(MONTH.atDay(6)));
    String late = trip(w, d.id(), "34 TF 02", noon(MONTH.atDay(12)), noon(MONTH.atDay(13)));
    // Kâr tahmini teslim beklemez: tam ücret.
    assertThat(kindTl(w, late, "DRIVER_TRIP_FEE")).isEqualByComparingTo("3000");

    deliver(w, late);
    assertThat(active(w, late)).isEqualByComparingTo("2500");
    deliver(w, early);
    // Erken sefer ayın ilk seferi oldu: mahsup ona geçti, geç seferin satırı yeniden yazıldı.
    assertThat(active(w, early)).isEqualByComparingTo("2500");
    assertThat(active(w, late)).isEqualByComparingTo("3000");
    assertThat(accountNet(w, d.accountId())).isEqualByComparingTo("5500");
    assertThat(kindTl(w, early, "DRIVER_TRIP_FEE")).isEqualByComparingTo("3000");

    // DA-20b P4: aylık hak ediş kartı — sefer ücreti ayrı kovada, hak ediş = kalan (ödeme yok).
    JsonNode summary =
        body(
            owner(
                    w.t(),
                    get("/api/v1/fleet/drivers/" + d.id() + "/summary")
                        .param("from", MONTH.atDay(1).toString())
                        .param("to", MONTH.atEndOfMonth().toString()),
                    null)
                .andExpect(status().isOk()));
    JsonNode line = summary.get("lines").get(0);
    assertThat(line.get("tripFee").decimalValue()).isEqualByComparingTo("5500");
    assertThat(line.get("cashSalary").decimalValue()).isEqualByComparingTo("0");
    assertThat(line.get("earned").decimalValue()).isEqualByComparingTo("5500");
    assertThat(line.get("remaining").decimalValue()).isEqualByComparingTo("5500");

    // DA-20b P4: sefere özel avansta sefer zorunlu; seferli avans kabul edilir.
    Map<String, Object> advance = new HashMap<>();
    advance.put("branchId", w.branch());
    advance.put("fundAccountId", w.cash());
    advance.put("money", money("1000"));
    advance.put("date", TODAY.toString());
    advance.put("kind", "TRIP");
    owner(w.t(), post("/api/v1/fleet/drivers/" + d.id() + "/advances"), advance)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("ADVANCE_TRIP_REQUIRES_SHIPMENT"));
    advance.put("shipmentId", early);
    owner(w.t(), post("/api/v1/fleet/drivers/" + d.id() + "/advances"), advance)
        .andExpect(status().isCreated());
    assertThat(
            jdbc.queryForObject(
                ("select count(*) from \"%s\".driver_advance_request where kind = 'TRIP'"
                        + " and shipment_id = ?::uuid")
                    .formatted(schema(w)),
                Long.class,
                early))
        .isEqualTo(1L);

    // Turda elle sefer ücreti girilemez (otomatik gelir).
    String truck = vehicle(w, "34 TF 09");
    Map<String, Object> tour = new HashMap<>();
    tour.put("branchId", w.branch());
    tour.put("tractorId", truck);
    tour.put("driverId", d.id());
    tour.put("startDate", MONTH.atDay(1).toString());
    tour.put("endDate", MONTH.atDay(20).toString());
    String tourId =
        body(owner(w.t(), post("/api/v1/fleet/tours"), tour).andExpect(status().isCreated()))
            .get("id")
            .asText();
    owner(
            w.t(),
            post("/api/v1/fleet/tours/" + tourId + "/entitlements"),
            Map.of(
                "kind", "TRIP_FEE",
                "money", Map.of("amount", "3000", "currency", "TRY"),
                "date", MONTH.atDay(5).toString()))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("TRIP_FEE_AUTOMATIC"));
  }

  @Test
  void aylikModeldekiSoforeSeferUcretiYazilmaz() throws Exception {
    World w = world("tfee2");
    Drv d = linkedDriver(w, "TF2");
    String card = cardOfDriver(w, d.id());
    owner(
            w.t(),
            put(PERSONNEL + "/" + card + "/salary-definition"),
            definition("15000", "10000", null, null))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.payModel").value("MONTHLY"));
    String trip = trip(w, d.id(), "34 TF 11", noon(MONTH.atDay(5)), noon(MONTH.atDay(6)));
    deliver(w, trip);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from \"%s\".trip_fee_accrual".formatted(schema(w)), Long.class))
        .isZero();
    assertThat(kindTl(w, trip, "DRIVER_TRIP_FEE")).isEqualByComparingTo("0");
  }

  // --- yardımcılar

  private static Map<String, Object> definition(
      String official, String cash, String model, String fee) {
    Map<String, Object> body = new HashMap<>();
    body.put("officialNet", official);
    body.put("cashNet", cash);
    body.put("validFrom", MONTH.minusMonths(1).atDay(1).toString());
    if (model != null) {
      body.put("payModel", model);
    }
    if (fee != null) {
      body.put("tripFee", fee);
    }
    return body;
  }

  private static Instant noon(LocalDate day) {
    return day.atTime(12, 0).toInstant(ZoneOffset.UTC);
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

  private BigDecimal active(World w, String trip) {
    return jdbc.queryForObject(
        ("select coalesce(sum(amount), 0) from \"%s\".trip_fee_accrual"
                + " where shipment_id = ?::uuid and status = 'ACTIVE' and deleted = false")
            .formatted(schema(w)),
        BigDecimal.class,
        trip);
  }

  private BigDecimal accountNet(World w, String account) {
    return jdbc.queryForObject(
        ("select coalesce(sum(case when direction = 'CREDIT' then amount else -amount end), 0)"
                + " from \"%s\".account_transaction where account_id = ?::uuid"
                + " and deleted = false")
            .formatted(schema(w)),
        BigDecimal.class,
        account);
  }

  private BigDecimal kindTl(World w, String trip, String kind) throws Exception {
    JsonNode profit =
        body(owner(w.t(), get(SHIPMENTS + trip + "/profit"), null).andExpect(status().isOk()));
    for (JsonNode share : profit.path("costBreakdown")) {
      if (kind.equals(share.get("kind").asText())) {
        return share.get("costTl").decimalValue();
      }
    }
    return BigDecimal.ZERO;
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
