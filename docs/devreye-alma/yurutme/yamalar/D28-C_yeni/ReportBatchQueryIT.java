package org.ece.blackrose.reporting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.ThreadStatementCounter;
import org.ece.blackrose.ThreadStatementCounter.Counts;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.tenant.TenantContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * D-28 (yük düzeltmesi, D28-C): ağır raporlar satır/sefer/araç başına sorgu atmaz. Kârlılık
 * tabanında faturasız dövizli seferin gelir tahmini kuru sefer başına değil para birimi başına
 * toplu okunur ve tutar eski tekil çevrimle ({@link ExchangeRateService#convert}) birebir aynıdır;
 * araç kırılımında poliçe payı araç başına değil tek sorguyla okunur.
 */
class ReportBatchQueryIT extends ManagementReportTestSupport {

  private static final String PROFITABILITY = "/api/v1/reports/profitability";

  @Autowired ExchangeRateService rates;

  @Test
  void dovizliSeferTahminiTopluKurlaAyniVeSorguSayisiSeferSayisindanBagimsiz() throws Exception {
    World w = world("rbq-fx");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    Map<String, Trip> trips = new LinkedHashMap<>();
    Map<String, Object> crew =
        Map.of("vehicleId", docVehicle(w, "34RBF1", w.a1(), "TRUCK"), "driverId", driver(w, "F1"));
    eurTrip(w, customer, crew, 0, true, trips);

    profitability(w, "CUSTOMER"); // ısınma
    report(w, null, "/trip-profitability", Map.of());
    Counts customerOne = counted(() -> profitability(w, "CUSTOMER"));
    Counts tripOne = counted(() -> report(w, null, "/trip-profitability", Map.of()));
    // Elle kurlu ve kursuz (TCMB'ye düşen ya da kur bulunamayan) günler karışık.
    for (int i = 1; i <= 6; i++) {
      eurTrip(w, customer, crew, i, i % 2 == 0, trips);
    }
    Counts customerMany = counted(() -> profitability(w, "CUSTOMER"));
    Counts tripMany = counted(() -> report(w, null, "/trip-profitability", Map.of()));

    assertThat(customerMany.total()).as("müşteri kırılımı sorgu").isEqualTo(customerOne.total());
    assertThat(tripMany.total()).as("R.11 sorgu").isEqualTo(tripOne.total());

    JsonNode grid = report(w, null, "/trip-profitability", Map.of());
    BigDecimal sum = BigDecimal.ZERO;
    for (Map.Entry<String, Trip> e : trips.entrySet()) {
      BigDecimal expected = expectedTl(w, e.getValue());
      JsonNode revenue = cell(grid, "number", e.getKey(), "revenue");
      if (expected == null) {
        assertThat(revenue.isNull()).as(e.getKey()).isTrue();
        assertThat(cell(grid, "number", e.getKey(), "revenueKind").asText()).isEqualTo("Gelir yok");
      } else {
        assertThat(revenue.decimalValue()).as(e.getKey()).isEqualByComparingTo(expected);
        sum = sum.add(expected);
      }
    }
    JsonNode row = profitability(w, "CUSTOMER").get("rows").get(0);
    assertThat(row.get("shipments").asInt()).isEqualTo(trips.size());
    assertThat(row.get("estimatedRevenueTl").decimalValue()).isEqualByComparingTo(sum);
  }

  @Test
  void aracKirilimiPoliceSorgusuAracSayisindanBagimsiz() throws Exception {
    World w = world("rbq-veh");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    assignedTrip(w, customer, docVehicle(w, "34RBQ1", w.a1(), "TRUCK"), driver(w, "V1"), 0);

    profitability(w, "VEHICLE"); // ısınma
    Counts one = counted(() -> profitability(w, "VEHICLE"));
    for (int i = 2; i <= 5; i++) {
      assignedTrip(w, customer, docVehicle(w, "34RBQ" + i, w.a1(), "TRUCK"), driver(w, "V" + i), i);
    }
    JsonNode[] many = new JsonNode[1];
    Counts counts = counted(() -> many[0] = profitability(w, "VEHICLE"));

    assertThat(many[0].get("rows")).hasSize(5);
    assertThat(counts.total()).as("araç kırılımı sorgu").isEqualTo(one.total());
  }

  @Test
  void r24SorguSayisiAracSayisindanBagimsizDorseVeYakitAyni() throws Exception {
    World w = world("rbq-r24");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    String trailer = docVehicle(w, "34RBD9", w.a1(), "TRAILER");
    String first = docVehicle(w, "34RBR1", w.a1(), "TRUCK");
    fuel(w, first, 1000);
    fuel(w, first, 1500);
    plannedTrip(
        w,
        customer,
        Map.of("vehicleId", first, "trailerId", trailer, "driverId", driver(w, "R1")),
        0);

    vehicleProfitability(w); // ısınma
    Counts one = counted(() -> vehicleProfitability(w));
    for (int i = 2; i <= 4; i++) {
      String vehicle = docVehicle(w, "34RBR" + i, w.a1(), "TRUCK");
      fuel(w, vehicle, 1000);
      fuel(w, vehicle, 1000 + 100L * i);
      plannedTrip(w, customer, Map.of("vehicleId", vehicle, "driverId", driver(w, "R" + i)), i);
    }
    JsonNode[] report = new JsonNode[1];
    Counts many = counted(() -> report[0] = vehicleProfitability(w));

    assertThat(many.total()).as("R.24 sorgu").isEqualTo(one.total());
    JsonNode rows = report[0].get("rows");
    assertThat(rows).hasSize(5);
    for (JsonNode row : rows) {
      String plate = row.get("plate").asText();
      assertThat(row.get("tripCount").asInt()).as(plate).isEqualTo(1);
      if (plate.equals("34RBD9")) {
        // Dorse seferi sayar ama gelir almaz; yakıtı yoktur.
        assertThat(row.get("revenueTl").decimalValue()).isEqualByComparingTo("0");
        assertThat(row.get("totalKm").decimalValue()).isEqualByComparingTo("0");
      } else {
        int index = Integer.parseInt(plate.substring(plate.length() - 1));
        long km = index == 1 ? 500 : 100L * index;
        assertThat(row.get("totalKm").decimalValue())
            .as(plate)
            .isEqualByComparingTo(String.valueOf(km));
        assertThat(row.get("totalLiters").decimalValue()).as(plate).isEqualByComparingTo("100");
        assertThat(row.get("fuelTl").decimalValue()).as(plate).isEqualByComparingTo("8000");
      }
    }
  }

  private JsonNode vehicleProfitability(World w) throws Exception {
    return body(
        send(
                w.t(),
                null,
                get("/api/v1/reports/fleet/vehicle-profitability")
                    .param("from", FROM.toString())
                    .param("to", TO.toString()))
            .andExpect(status().isOk()));
  }

  /** Kasadan ödenmiş tam depo yakıt fişi (100 litre, 4.000 TL). */
  private void fuel(World w, String vehicle, long odometerKm) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("kind", "FUEL");
    body.put("date", TODAY.toString());
    body.put("odometerKm", odometerKm);
    body.put("liters", 100);
    body.put("money", Map.of("amount", "4000", "currency", "TRY"));
    body.put("branchId", w.a1());
    body.put("fundAccountId", w.fundA1());
    sendJson(w.t(), null, post("/api/v1/fleet/vehicles/" + vehicle + "/expenses"), body)
        .andExpect(status().isCreated());
  }

  private interface Call {
    Object run() throws Exception;
  }

  private static Counts counted(Call call) throws Exception {
    ThreadStatementCounter.start();
    try {
      call.run();
    } catch (Exception | AssertionError ex) {
      ThreadStatementCounter.stop();
      throw ex;
    }
    return ThreadStatementCounter.stop();
  }

  private JsonNode profitability(World w, String group) throws Exception {
    return body(
        send(
                w.t(),
                null,
                get(PROFITABILITY)
                    .param("group", group)
                    .param("from", FROM.toString())
                    .param("to", TO.toString()))
            .andExpect(status().isOk()));
  }

  /** Eski tekil yol: sefer gününün kuruyla çevrim; kur yoksa boş. */
  private BigDecimal expectedTl(World w, Trip trip) {
    TenantContext.Current previous = TenantContext.current().orElse(null);
    TenantContext.set(w.t(), w.schema());
    try {
      return rates.convert(new Money(trip.net(), "EUR"), trip.day(), null).tlAmount();
    } catch (BusinessException ex) {
      return null;
    } finally {
      TenantContext.restore(previous);
    }
  }

  private record Trip(BigDecimal net, LocalDate day) {}

  /** Planlı, faturasız EUR seferi; {@code override} ise sefer gününe elle kur girilir. */
  private void eurTrip(
      World w,
      UUID customer,
      Map<String, Object> crew,
      int offset,
      boolean override,
      Map<String, Trip> trips)
      throws Exception {
    Instant start = START.minus(3L * offset + 1, ChronoUnit.DAYS);
    LocalDate day = start.atZone(TENANT_ZONE).toLocalDate();
    BigDecimal net = new BigDecimal("100.37").add(BigDecimal.valueOf(offset));
    if (override) {
      Map<String, Object> rate = new HashMap<>();
      rate.put("date", day.toString());
      rate.put("currency", "EUR");
      rate.put("rate", new BigDecimal("35.123456").add(BigDecimal.valueOf(offset)).toString());
      sendJson(w.t(), null, put("/api/v1/finance/exchange-rates/daily"), rate)
          .andExpect(status().isOk());
    }
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer.toString());
    body.put("branchId", w.a1());
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İzmir");
    body.put("destination", "Bursa");
    body.put("plannedPickup", start.toString());
    body.put("plannedDelivery", start.plus(1, ChronoUnit.DAYS).toString());
    body.put("currency", "EUR");
    body.put("manualNet", net.toPlainString());
    JsonNode shipment =
        body(
            sendJson(w.t(), null, post("/api/v1/shipment/shipments"), body)
                .andExpect(status().isCreated()));
    plan(w, shipment, crew);
    trips.put(shipment.get("number").asText(), new Trip(net, day));
  }

  private void assignedTrip(World w, UUID customer, String vehicle, String driver, int offset)
      throws Exception {
    plannedTrip(w, customer, Map.of("vehicleId", vehicle, "driverId", driver), offset);
  }

  private void plannedTrip(World w, UUID customer, Map<String, Object> crew, int offset)
      throws Exception {
    JsonNode shipment =
        shipment(
            w,
            w.a1(),
            customer,
            String.valueOf(1000 + offset),
            START.minus(offset, ChronoUnit.DAYS));
    plan(w, shipment, crew);
  }

  /** Atar ve planlı duruma geçirir (kârlılık teklif aşamasındaki seferi saymaz). */
  private void plan(World w, JsonNode shipment, Map<String, Object> crew) throws Exception {
    assign(w, shipment, crew);
    sendJson(
            w.t(),
            null,
            post("/api/v1/shipment/shipments/" + shipment.get("id").asText() + "/status"),
            Map.of("status", "PLANNED"))
        .andExpect(status().isOk());
  }
}
