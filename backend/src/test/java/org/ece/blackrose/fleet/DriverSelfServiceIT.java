package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

/**
 * P4b-B2b sürücü "Hesabım" uçları: {@code /driver/me}, {@code /driver/trips/list}, {@code
 * /driver/trips/{id}/detail}. Oturumdaki sürücüye kilitli (başkasının seferi 404, bağsız kullanıcı
 * 403), yanıtta fiyat/cari ve düz kişisel veri yok; {@code /driver/trips} yanıtı değişmez; DRIVER
 * rolünün açılış yolu {@code /hesabim}.
 */
class DriverSelfServiceIT extends DriverAdvanceSupport {

  private static final String DRIVER = "/api/v1/driver";
  private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};

  @Test
  void meReturnsOwnProfileWithoutPlainPersonalData() throws Exception {
    World w = world("self-me");
    Drv d = linkedDriver(w, "S1");
    String truck = vehicle(w, "34SM01");
    owner(
            w.t(),
            post("/api/v1/fleet/vehicles/" + truck + "/drivers"),
            Map.of("driverId", d.id(), "validFrom", TODAY.toString()))
        .andExpect(status().isCreated());

    JsonNode me = body(as(w.t(), d.token(), get(DRIVER + "/me"), null).andExpect(status().isOk()));
    assertThat(me.get("id").asText()).isEqualTo(d.id());
    assertThat(me.get("code").asText()).isEqualTo("S1");
    assertThat(me.get("fullName").asText()).isEqualTo("Sürücü S1");
    assertThat(me.get("status").asText()).isEqualTo("ACTIVE");
    assertThat(me.get("branchId").asText()).isEqualTo(w.branch());
    assertThat(me.get("branchName").asText()).isNotBlank();
    assertThat(me.get("companyName").asText()).isNotBlank();
    assertThat(me.get("currentVehiclePlate").asText()).isEqualTo("34SM01");
    assertThat(me.get("hasAddress").asBoolean()).isFalse();
    assertThat(me.has("nationalIdMasked")).isTrue();
    assertThat(me.has("nationalId")).isFalse();
    assertThat(me.has("address")).isFalse();
    assertThat(me.has("accountId")).isFalse();
    List<String> codes = new ArrayList<>();
    me.get("documents").forEach(doc -> codes.add(doc.get("code").asText()));
    assertThat(codes).contains("LICENSE", "SRC", "PSYCHOTECHNIC");
    assertThat(me.get("documents").get(0).get("expiresOn").asText()).isNotBlank();

    // Açılış yolu: DRIVER rolü /hesabim (V57).
    JsonNode auth = body(as(w.t(), d.token(), get("/api/v1/auth/me"), null));
    assertThat(auth.get("landingPath").asText()).isEqualTo("/hesabim");
  }

  @Test
  void unlinkedOrUnauthorizedUserIsRejected() throws Exception {
    World w = world("self-403");
    String unlinked = userWith(w.t(), "bagsiz", Set.of("DRIVER_APP"));
    as(w.t(), unlinked, get(DRIVER + "/me"), null)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("DRIVER_NOT_LINKED"));
    as(w.t(), unlinked, get(DRIVER + "/trips/list").param("scope", "UPCOMING"), null)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("DRIVER_NOT_LINKED"));
    String office = userWith(w.t(), "ofis", Set.of("FLEET_VIEW"));
    as(w.t(), office, get(DRIVER + "/me"), null).andExpect(status().isForbidden());
  }

  @Test
  void tripListSplitsUpcomingAndPastAndDetailShowsStopsWithoutPrice() throws Exception {
    World w = world("self-trips");
    Drv d = linkedDriver(w, "S1");
    Drv other = linkedDriver(w, "S2");
    Instant start = Instant.now().plus(1, ChronoUnit.DAYS);
    String upcoming =
        tripWithStops(w, d.id(), "34ST01", start.plus(5, ChronoUnit.DAYS), "Gebze Depo");
    JsonNode quotedShipment = quotedTrip(w, start.plus(8, ChronoUnit.DAYS));
    assign(w, quotedShipment, d.id(), "34ST02");
    String quoted = quotedShipment.get("id").asText();
    String delivered = tripWithStops(w, d.id(), "34ST03", start, "Kartal Depo");
    String cancelled =
        trip(w, d.id(), "34ST04", start.plus(10, ChronoUnit.DAYS), start.plus(11, ChronoUnit.DAYS));
    owner(
            w.t(),
            post("/api/v1/shipment/shipments/" + cancelled + "/status"),
            Map.of("status", "CANCELLED"))
        .andExpect(status().isOk());
    String foreign =
        tripWithStops(w, other.id(), "34ST05", start.plus(2, ChronoUnit.DAYS), "Başka Depo");
    deliver(w, d, delivered);

    JsonNode up =
        body(
            as(w.t(), d.token(), get(DRIVER + "/trips/list").param("scope", "UPCOMING"), null)
                .andExpect(status().isOk()));
    List<String> upIds = new ArrayList<>();
    up.get("content").forEach(row -> upIds.add(row.get("id").asText()));
    assertThat(upIds).containsExactly(upcoming, quoted);
    assertThat(up.get("totalElements").asInt()).isEqualTo(2);
    JsonNode quotedRow = up.get("content").get(1);
    assertThat(quotedRow.get("confirmed").asBoolean()).isFalse();
    assertThat(up.get("content").get(0).get("confirmed").asBoolean()).isTrue();
    assertThat(up.get("content").get(0).get("vehiclePlate").asText()).isEqualTo("34ST01");
    // P8-B4: gideceği adres (son durak); durak yoksa null; fiyat/cari yok.
    JsonNode stop = up.get("content").get(0).get("destinationStop");
    assertThat(stop.get("name").asText()).isEqualTo("Alıcı Depo");
    assertThat(stop.get("address").asText()).isEqualTo("Ostim");
    assertThat(stop.get("city").asText()).isEqualTo("Ankara");
    assertThat(stop.has("latitude")).isTrue();
    assertThat(up.get("content").get(1).get("destinationStop").isNull()).isTrue();
    assertThat(up.get("content").get(0).has("price")).isFalse();
    assertThat(up.get("content").get(0).has("accountId")).isFalse();

    JsonNode past =
        body(
            as(w.t(), d.token(), get(DRIVER + "/trips/list").param("scope", "PAST"), null)
                .andExpect(status().isOk()));
    assertThat(past.get("content")).hasSize(1);
    assertThat(past.get("content").get(0).get("id").asText()).isEqualTo(delivered);
    as(w.t(), d.token(), get(DRIVER + "/trips/list").param("scope", "OTHER"), null)
        .andExpect(status().isBadRequest());

    // Ayrıntı: duraklar koordinatlı, irtibat yalnız gelecek seferde; fiyat ve cari yok.
    JsonNode detail =
        body(
            as(w.t(), d.token(), get(DRIVER + "/trips/" + upcoming + "/detail"), null)
                .andExpect(status().isOk()));
    assertThat(detail.get("number").asText()).isNotBlank();
    assertThat(detail.get("stops")).hasSize(2);
    JsonNode pickup = detail.get("stops").get(0);
    assertThat(pickup.get("kind").asText()).isEqualTo("PICKUP");
    assertThat(pickup.get("name").asText()).isEqualTo("Gebze Depo");
    assertThat(pickup.get("latitude").decimalValue()).isEqualByComparingTo("40.8");
    assertThat(pickup.get("longitude").decimalValue()).isEqualByComparingTo("29.4");
    assertThat(pickup.get("contactPhone").asText()).isEqualTo("05550000000");
    assertThat(detail.get("legs")).hasSize(1);
    assertThat(detail.get("cargo")).hasSize(1);
    String raw =
        as(w.t(), d.token(), get(DRIVER + "/trips/" + upcoming + "/detail"), null)
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(raw).doesNotContain("price", "manualNet", "accountId", "\"net\"", w.customer());

    JsonNode pastDetail =
        body(
            as(w.t(), d.token(), get(DRIVER + "/trips/" + delivered + "/detail"), null)
                .andExpect(status().isOk()));
    assertThat(pastDetail.get("stops").get(0).get("contactPhone").isNull()).isTrue();
    assertThat(pastDetail.get("stops").get(0).get("contactName").isNull()).isTrue();
    // Kendi ücreti ve masrafları (sofor.md SFR-014): dizi olarak gelir; kâr ve fiyat yok.
    assertThat(pastDetail.get("myFees").isArray()).isTrue();
    assertThat(pastDetail.get("myExpenses").isArray()).isTrue();
    assertThat(pastDetail.toString()).doesNotContain("revenue").doesNotContain("profit");

    // Kilit: başkasının seferi ve iptal edilen sefer 404.
    as(w.t(), d.token(), get(DRIVER + "/trips/" + foreign + "/detail"), null)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("TRIP_NOT_FOUND"));
    as(w.t(), d.token(), get(DRIVER + "/trips/" + cancelled + "/detail"), null)
        .andExpect(status().isNotFound());
    as(w.t(), d.token(), get(DRIVER + "/trips/" + UUID.randomUUID() + "/detail"), null)
        .andExpect(status().isNotFound());

    // Aktif sefer kartı ucu (PWA önbelleği): eski alanlar korunur; F03 yalnız "steps" ekler.
    JsonNode cards = body(as(w.t(), d.token(), get(DRIVER + "/trips"), null));
    List<String> fields = new ArrayList<>();
    cards.get(0).fieldNames().forEachRemaining(fields::add);
    assertThat(fields)
        .containsExactly(
            "id",
            "number",
            "status",
            "origin",
            "destination",
            "plannedPickup",
            "plannedDelivery",
            "shipperName",
            "consigneeName",
            "legs",
            "cargo",
            "steps",
            "trackedByDevice");
  }

  // --- yardımcılar

  private String tripWithStops(World w, String driverId, String plate, Instant pickup, String name)
      throws Exception {
    Map<String, Object> body = shipmentBody(w, pickup);
    Map<String, Object> first = new HashMap<>();
    first.put("kind", "PICKUP");
    first.put("name", name);
    first.put("city", "Kocaeli");
    first.put("latitude", "40.8");
    first.put("longitude", "29.4");
    first.put("contactName", "Depo Sorumlusu");
    first.put("contactPhone", "05550000000");
    Map<String, Object> second = new HashMap<>();
    second.put("kind", "DELIVERY");
    second.put("name", "Alıcı Depo");
    second.put("city", "Ankara");
    second.put("address", "Ostim");
    body.put("stops", List.of(first, second));
    JsonNode created =
        body(
            owner(w.t(), post("/api/v1/shipment/shipments"), body).andExpect(status().isCreated()));
    String id = created.get("id").asText();
    assign(w, created, driverId, plate);
    owner(w.t(), post("/api/v1/shipment/shipments/" + id + "/status"), Map.of("status", "PLANNED"))
        .andExpect(status().isOk());
    return id;
  }

  private JsonNode quotedTrip(World w, Instant pickup) throws Exception {
    return body(
        owner(w.t(), post("/api/v1/shipment/shipments"), shipmentBody(w, pickup))
            .andExpect(status().isCreated()));
  }

  private Map<String, Object> shipmentBody(World w, Instant pickup) {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", w.customer());
    body.put("branchId", w.branch());
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "Kocaeli");
    body.put("destination", "Ankara");
    body.put("plannedPickup", pickup.toString());
    body.put("plannedDelivery", pickup.plus(1, ChronoUnit.DAYS).toString());
    body.put("currency", "TRY");
    body.put("manualNet", "1000");
    body.put("cargo", List.of(Map.of("description", "Yük", "weightKg", "1000")));
    return body;
  }

  private void assign(World w, JsonNode detail, String driverId, String plate) throws Exception {
    String vehicle = vehicle(w, plate);
    owner(
            w.t(),
            post(
                "/api/v1/shipment/legs/"
                    + detail.get("legs").get(0).get("id").asText()
                    + "/assign"),
            Map.of("vehicleId", vehicle, "driverId", driverId))
        .andExpect(status().isOk());
  }

  private void deliver(World w, Drv d, String trip) throws Exception {
    for (String kind : List.of("ARRIVED_PICKUP", "LOADED", "IN_TRANSIT", "ARRIVED_DELIVERY")) {
      as(
              w.t(),
              d.token(),
              post(DRIVER + "/trips/" + trip + "/events"),
              Map.of(
                  "clientId",
                  UUID.randomUUID().toString(),
                  "kind",
                  kind,
                  "occurredAt",
                  Instant.now().toString()))
          .andExpect(status().isOk());
    }
    mvc.perform(
            multipart(DRIVER + "/trips/" + trip + "/pod")
                .file(new MockMultipartFile("signature", "imza.png", "image/png", PNG))
                .param("clientId", UUID.randomUUID().toString())
                .param("recipientName", "Alıcı")
                .param("deliveredAt", Instant.now().toString())
                .with(user(w.t(), d.token())))
        .andExpect(status().isOk());
  }
}
