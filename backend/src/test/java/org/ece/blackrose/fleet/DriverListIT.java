package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * P4b-B2a sürücü liste verisi: {@code activity}, güncel araç, bekleyen avans talebi ve masraf onayı
 * sayıları, ayın sürüş günü (çakışan gün bir kez) ve {@code /auth/me} {@code linkedDriverId}.
 */
class DriverListIT extends DriverAdvanceSupport {

  private static final String FLEET = "/api/v1/fleet";

  @Test
  void listCarriesActivityVehiclePendingCountsAndDrivingDays() throws Exception {
    World w = world("drvlist");
    Drv onTrip = linkedDriver(w, "S1");
    String free = driverRecord(w.t(), "S2", w.branch());
    String leave = driverRecord(w.t(), "S3", w.branch());
    owner(
            w.t(),
            put(FLEET + "/drivers/" + leave),
            Map.of("fullName", "Sürücü S3", "status", "ON_LEAVE", "branchId", w.branch()))
        .andExpect(status().isOk());

    // Gelecek ay: 3–5 ve 5–6 (aynı gün 5 iki etapta) → 4 gün; ay dışı etap sayılmaz.
    YearMonth month = YearMonth.from(TODAY).plusMonths(1);
    String first = trip(w, onTrip.id(), "34DL01", at(month.atDay(3), 8), at(month.atDay(5), 8));
    trip(w, onTrip.id(), "34DL02", at(month.atDay(5), 12), at(month.atDay(6), 12));
    trip(
        w,
        onTrip.id(),
        "34DL03",
        at(month.plusMonths(1).atDay(10), 8),
        at(month.plusMonths(1).atDay(11), 8));
    // İlk sefer yüklendi → yolda (sofor.md §11: önce yükleme noktasına varış).
    for (String kind : List.of("ARRIVED_PICKUP", "LOADED")) {
      mvc.perform(
              post("/api/v1/driver/trips/" + first + "/events")
                  .with(user(w.t(), onTrip.token()))
                  .contentType("application/json")
                  .content(
                      json.writeValueAsString(
                          Map.of(
                              "clientId",
                              UUID.randomUUID().toString(),
                              "kind",
                              kind,
                              "occurredAt",
                              java.time.Instant.now().toString()))))
          .andExpect(status().isOk());
    }

    // Güncel araç eşlemesi (serbest sürücü).
    String truck = vehicle(w, "34DL09");
    owner(
            w.t(),
            post(FLEET + "/vehicles/" + truck + "/drivers"),
            Map.of("driverId", free, "validFrom", TODAY.toString()))
        .andExpect(status().isCreated());

    // Bekleyen: bir avans talebi, bir masraf.
    Map<String, Object> advance = new HashMap<>();
    advance.put("kind", "TRIP");
    advance.put("money", money("100"));
    advance.put("reason", "Yol");
    as(w.t(), onTrip.token(), post("/api/v1/driver/advance-requests"), advance)
        .andExpect(status().isCreated());
    mvc.perform(
            multipart("/api/v1/driver/trips/" + first + "/expenses")
                .param("clientId", UUID.randomUUID().toString())
                .param("kind", "FUEL")
                .param("amount", "50")
                .param("currency", "TRY")
                .param("date", TODAY.toString())
                .with(user(w.t(), onTrip.token())))
        .andExpect(status().isOk());

    JsonNode page =
        body(
            owner(w.t(), get(FLEET + "/drivers").param("month", month.toString()), null)
                .andExpect(status().isOk()));
    Map<String, JsonNode> byCode = new HashMap<>();
    for (JsonNode row : page.get("content")) {
      byCode.put(row.get("code").asText(), row);
    }
    JsonNode s1 = byCode.get("S1");
    assertThat(s1.get("activity").asText()).isEqualTo("ON_TRIP");
    assertThat(s1.get("drivingDays").asInt()).isEqualTo(4);
    assertThat(s1.get("pendingAdvanceRequests").asInt()).isEqualTo(1);
    assertThat(s1.get("pendingExpenseApprovals").asInt()).isEqualTo(1);
    JsonNode s2 = byCode.get("S2");
    assertThat(s2.get("activity").asText()).isEqualTo("AVAILABLE");
    assertThat(s2.get("currentVehiclePlate").asText()).isEqualTo("34DL09");
    assertThat(s2.get("currentVehicleId").asText()).isEqualTo(truck);
    assertThat(s2.get("drivingDays").asInt()).isZero();
    assertThat(s2.get("pendingAdvanceRequests").asInt()).isZero();
    assertThat(byCode.get("S3").get("activity").asText()).isEqualTo("ON_LEAVE");

    // Ay verilmezse bu ay; geçersiz ay 400.
    JsonNode current = body(owner(w.t(), get(FLEET + "/drivers/" + onTrip.id()), null));
    assertThat(current.get("activity").asText()).isEqualTo("ON_TRIP");
    assertThat(current.get("drivingDays").asInt()).isZero();
    owner(w.t(), get(FLEET + "/drivers").param("month", "2026-13"), null)
        .andExpect(status().isBadRequest());

    // Bağlı sürücü kimliği
    JsonNode me = body(mvc.perform(get("/api/v1/auth/me").with(user(w.t(), onTrip.token()))));
    assertThat(me.get("linkedDriverId").asText()).isEqualTo(onTrip.id());
    JsonNode ownerMe = body(mvc.perform(get("/api/v1/auth/me").with(asOwner(w.t()))));
    assertThat(ownerMe.get("linkedDriverId").isNull()).isTrue();
  }

  private static java.time.Instant at(LocalDate day, int hour) {
    return LocalDateTime.of(day, java.time.LocalTime.of(hour, 0)).atZone(TENANT_ZONE).toInstant();
  }
}
