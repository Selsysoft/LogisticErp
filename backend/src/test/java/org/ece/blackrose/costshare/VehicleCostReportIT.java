package org.ece.blackrose.costshare;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.junit.jupiter.api.Test;

/**
 * P4b-B4 araç maliyeti: araç masrafı net TL (net_amount varsa), etap aracı üzerinden sefer
 * giderleri (taşeron ve araç masrafına bağlı olanlar hariç) ve onaylı sürücü masrafları; müşteriden
 * / taşerondan / sürücüden geri kazanılan ayrı sütunlarda, brüt maliyetten düşmez (karar 35). Aynı
 * masraf iki kez sayılmaz.
 */
class VehicleCostReportIT extends CostShareSupport {

  private static final String SHIPMENT = "/api/v1/shipment";

  @Test
  void aracMaliyetiCiftSaymazGeriKazanilanAyriSutunda() throws Exception {
    World w = world("vcr1");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    String vehicle = vehicle(w, "34VC01");
    Map<String, String> driver = driver(w, "S1", w.a1());

    // Onarım 1200 KDV dahil (%20) → net 1000.
    String repair = expense(w, vehicle, "REPAIR", "1200", "20", null);
    // Sefer: etabın aracı bu araç; 300 TL yakıt gideri + sefere bağlı 100 TL geçiş masrafı.
    String trip = trip(w, customer, vehicle);
    String fuel = tripCost(w, trip, supplier, "300");
    expense(w, vehicle, "TOLL", "100", null, trip);
    // Sefersiz, araçlı sürücü masrafı 50 TL, ofisten girilip onaylanır.
    Map<String, Object> office = new HashMap<>();
    office.put("driverId", driver.get("id"));
    office.put("vehicleId", vehicle);
    office.put("kind", "OTHER");
    office.put("money", Map.of("amount", "50", "currency", "TRY"));
    office.put("date", TODAY.toString());
    office.put("channel", "OFFICE");
    String driverExpense = id(sendJson(w.t(), null, post(SHIPMENT + "/driver-expenses"), office));
    sendJson(w.t(), null, post(SHIPMENT + "/driver-expenses/" + driverExpense + "/approve"), null)
        .andExpect(status().isOk());

    // Geri kazanılan: onarımın 300'ü müşteriye, yakıtın 60'ı sürücüye.
    shares(
        w,
        "VEHICLE_EXPENSE",
        repair,
        List.of(share("CUSTOMER", "accountId", customer, "amount", "300"), share("OURS")));
    shares(
        w,
        "TRIP_COST",
        fuel,
        List.of(share("DRIVER", "driverId", driver.get("id"), "amount", "60"), share("OURS")));

    JsonNode rows =
        body(
            send(
                    w.t(),
                    null,
                    get("/api/v1/fleet/reports/vehicle-costs")
                        .param("from", TODAY.minusDays(1).toString())
                        .param("to", TODAY.plusDays(5).toString()))
                .andExpect(status().isOk()));
    JsonNode row = null;
    for (JsonNode candidate : rows) {
      if (vehicle.equals(candidate.get("vehicleId").asText())) {
        row = candidate;
      }
    }
    assertThat(row).isNotNull();
    assertThat(row.get("repairTl").decimalValue()).isEqualByComparingTo("1000");
    assertThat(row.get("tripCostTl").decimalValue()).isEqualByComparingTo("300");
    assertThat(row.get("driverExpenseTl").decimalValue()).isEqualByComparingTo("50");
    // 1000 onarım + 100 geçiş (bağlı sefer gideri ayrıca sayılmaz) + 300 yakıt + 50 sürücü.
    assertThat(row.get("totalTl").decimalValue()).isEqualByComparingTo("1450");
    assertThat(row.get("customerRecoveredTl").decimalValue()).isEqualByComparingTo("300");
    assertThat(row.get("driverRecoveredTl").decimalValue()).isEqualByComparingTo("60");
    assertThat(row.get("carrierRecoveredTl").decimalValue()).isEqualByComparingTo("0");
  }

  @Test
  void seferMasrafiEtapAraciylaSayilirBaskaIsYerindekiMasrafinPayiSeferKapsamindaGorunur()
      throws Exception {
    World w = world("vcr2");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    String vehicle = vehicle(w, "34VC02");
    Map<String, String> driver = driver(w, "S2", w.a1());
    String trip = trip(w, customer, vehicle);
    update(
        w,
        "update %s.shipment_leg set driver_id = ?::uuid where shipment_id = ?::uuid",
        driver.get("id"),
        trip);

    // Sürücünün seferine girdiği (araçsız, etapsız) masraf onaylanınca etap aracına sayılır.
    Map<String, Object> onTrip = new HashMap<>();
    onTrip.put("driverId", driver.get("id"));
    onTrip.put("shipmentId", trip);
    onTrip.put("kind", "FUEL");
    onTrip.put("money", Map.of("amount", "3000", "currency", "TRY"));
    onTrip.put("date", TODAY.toString());
    onTrip.put("channel", "PHONE");
    String driverExpense = id(sendJson(w.t(), null, post(SHIPMENT + "/driver-expenses"), onTrip));
    sendJson(w.t(), null, post(SHIPMENT + "/driver-expenses/" + driverExpense + "/approve"), null)
        .andExpect(status().isOk());
    JsonNode row = vehicleRow(w, vehicle);
    assertThat(row).isNotNull();
    assertThat(row.get("driverExpenseTl").decimalValue()).isEqualByComparingTo("3000");

    // A2'de girilen ve A1 seferine bağlanan araç masrafının müşteri payı, yalnız A1'i gören
    // kullanıcının sefer fatura diyaloğunda görünür.
    Map<String, Object> body = new HashMap<>();
    body.put("kind", "TOLL");
    body.put("date", TODAY.toString());
    body.put("branchId", w.a2());
    body.put("fundAccountId", w.fundA2());
    body.put("money", Map.of("amount", "100", "currency", "TRY"));
    body.put("shipmentId", trip);
    String toll =
        id(sendJson(w.t(), null, post("/api/v1/fleet/vehicles/" + vehicle + "/expenses"), body));
    shares(w, "VEHICLE_EXPENSE", toll, List.of(share("CUSTOMER", "accountId", customer)));
    String a1User = limitedUser(w, "a1", "FINANCE", List.of(w.a1()));
    JsonNode rebill =
        body(send(w.t(), a1User, get(REBILL).param("shipmentId", trip)).andExpect(status().isOk()));
    assertThat(rebill.get("totalElements").asLong()).isEqualTo(1);
  }

  private JsonNode vehicleRow(World w, String vehicle) throws Exception {
    JsonNode rows =
        body(
            send(
                    w.t(),
                    null,
                    get("/api/v1/fleet/reports/vehicle-costs")
                        .param("from", TODAY.minusDays(1).toString())
                        .param("to", TODAY.plusDays(5).toString()))
                .andExpect(status().isOk()));
    for (JsonNode candidate : rows) {
      if (vehicle.equals(candidate.get("vehicleId").asText())) {
        return candidate;
      }
    }
    return null;
  }

  private void shares(World w, String type, String id, List<Map<String, Object>> shares)
      throws Exception {
    sendJson(w.t(), null, put(SHARES), Map.of("sourceType", type, "sourceId", id, "shares", shares))
        .andExpect(status().isOk());
  }

  private String expense(
      World w, String vehicle, String kind, String amount, String vatRate, String trip)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("kind", kind);
    body.put("date", TODAY.toString());
    body.put("branchId", w.a1());
    body.put("fundAccountId", w.fundA1());
    body.put("money", Map.of("amount", amount, "currency", "TRY"));
    if (vatRate != null) {
      body.put("vatRate", vatRate);
    }
    if (trip != null) {
      body.put("shipmentId", trip);
    }
    return id(sendJson(w.t(), null, post("/api/v1/fleet/vehicles/" + vehicle + "/expenses"), body));
  }

  private String tripCost(World w, String trip, UUID supplier, String amount) throws Exception {
    String leg =
        body(send(w.t(), null, get(SHIPMENT + "/shipments/" + trip)))
            .get("legs")
            .get(0)
            .get("id")
            .asText();
    Map<String, Object> body = new HashMap<>();
    body.put("kind", "FUEL");
    body.put("legId", leg);
    body.put("accountId", supplier.toString());
    body.put("money", Map.of("amount", amount, "currency", "TRY"));
    body.put("date", TODAY.toString());
    return id(sendJson(w.t(), null, post(SHIPMENT + "/shipments/" + trip + "/costs"), body));
  }

  /** Planlı sefer; etabın aracı SQL ile atanır (belge politikası bu testin konusu değil). */
  private String trip(World w, UUID customer, String vehicle) throws Exception {
    Instant start = Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer.toString());
    body.put("branchId", w.a1());
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", start.toString());
    body.put("plannedDelivery", start.plus(2, ChronoUnit.DAYS).toString());
    body.put("manualNet", "1000");
    body.put("currency", "TRY");
    body.put("cargo", List.of(Map.of("description", "Kumaş", "weightKg", "500")));
    JsonNode shipment =
        body(
            sendJson(w.t(), null, post(SHIPMENT + "/shipments"), body)
                .andExpect(status().isCreated()));
    update(
        w,
        "update %s.shipment_leg set vehicle_id = ?::uuid where shipment_id = ?::uuid",
        vehicle,
        shipment.get("id").asText());
    return shipment.get("id").asText();
  }
}
