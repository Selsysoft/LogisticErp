package org.ece.blackrose.shipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * P4-B2a: sefer durakları (DA-1 1.17) ve yükleme/teslim noktası kartı (1.18). Durak varsa çıkış ve
 * varış duraklardan türetilir; doğrudan rota düzenlemesi 422; tamamlanan durak değişmez; nokta
 * kartı iş yeri kapsamına uyar (boş iş yeri = tüm iş yerleri).
 */
class ShipmentStopIT extends AbstractIntegrationTest {

  private static final String API = "/api/v1/shipment";
  private static final String POINTS = API + "/location-points";
  private static final LocalDate FAR = tenantToday().plusDays(400);
  private static final Instant START =
      Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
  private static final Instant END = START.plus(2, ChronoUnit.DAYS);

  private record Ctx(String t, String branch, String customer) {}

  // --- 1.17 durak

  @Test
  void shipmentWithStopsDerivesRouteAndCarriesRouteSummary() throws Exception {
    Ctx c = ctx("crt");
    Map<String, Object> body = shipmentBody(c);
    body.remove("origin");
    body.remove("destination");
    body.put(
        "stops",
        List.of(
            stop("PICKUP", "Gebze Fabrika", "Kocaeli"),
            stop("DELIVERY", "Ankara Depo", "Ankara"),
            stop("DELIVERY", "Konya Bayi", "Konya")));
    JsonNode shipment = create(c.t(), body);
    assertThat(shipment.get("origin").asText()).isEqualTo("Kocaeli");
    assertThat(shipment.get("destination").asText()).isEqualTo("Konya");
    assertThat(shipment.get("legs").get(0).get("origin").asText()).isEqualTo("Kocaeli");
    assertThat(shipment.get("legs").get(0).get("destination").asText()).isEqualTo("Konya");
    JsonNode stops = shipment.get("stops");
    assertThat(stops.size()).isEqualTo(3);
    assertThat(stops.get(0).get("sequenceNo").asInt()).isEqualTo(1);
    assertThat(stops.get(0).get("kind").asText()).isEqualTo("PICKUP");
    assertThat(stops.get(2).get("name").asText()).isEqualTo("Konya Bayi");
    assertThat(stops.get(0).get("status").asText()).isEqualTo("PENDING");
    JsonNode summary = shipment.get("routeSummary");
    assertThat(summary.get("stopCount").asInt()).isEqualTo(3);
    assertThat(summary.get("deliveryStops").asInt()).isEqualTo(2);
    assertThat(summary.get("deliveredStops").asInt()).isZero();
    assertThat(summary.get("pendingStops").asInt()).isEqualTo(3);

    // Durak yoksa çıkış/varış zorunlu (geri uyum).
    Map<String, Object> bare = shipmentBody(c);
    bare.remove("origin");
    expect(post(c.t(), API + "/shipments", bare), 400, "ROUTE_REQUIRED");
  }

  @Test
  void reorderingAndAddingStopsRederivesRouteAndDirectRouteEditIsRefused() throws Exception {
    Ctx c = ctx("ord");
    JsonNode shipment = create(c.t(), shipmentBody(c));
    String id = shipment.get("id").asText();
    // Durak yokken rota doğrudan düzenlenir.
    patch(c.t(), null, id, Map.of("destination", "Sivas")).andExpect(status().isOk());

    String cargoId = shipment.get("cargo").get(0).get("id").asText();
    Map<String, Object> pickup = stop("PICKUP", "Gebze Fabrika", "Kocaeli");
    pickup.put("cargoIds", List.of(cargoId));
    JsonNode first =
        body(
            post(c.t(), API + "/shipments/" + id + "/stops", pickup)
                .andExpect(status().isCreated()));
    assertThat(first.get("cargoIds").get(0).asText()).isEqualTo(cargoId);
    String a = first.get("id").asText();
    String b =
        created(
            post(
                c.t(),
                API + "/shipments/" + id + "/stops",
                stop("DELIVERY", "Ankara Depo", "Ankara")));
    String d =
        created(
            post(
                c.t(),
                API + "/shipments/" + id + "/stops",
                stop("DELIVERY", "Konya Bayi", "Konya")));
    JsonNode detail = detail(c.t(), null, id);
    assertThat(detail.get("origin").asText()).isEqualTo("Kocaeli");
    assertThat(detail.get("destination").asText()).isEqualTo("Konya");

    JsonNode ordered =
        body(
            send(
                    c.t(),
                    null,
                    json(
                        MockMvcRequestBuilders.put(API + "/shipments/" + id + "/stops/order"),
                        Map.of("stopIds", List.of(a, d, b))))
                .andExpect(status().isOk()));
    assertThat(ordered.get(2).get("id").asText()).isEqualTo(b);
    assertThat(ordered.get(2).get("sequenceNo").asInt()).isEqualTo(3);
    detail = detail(c.t(), null, id);
    assertThat(detail.get("destination").asText()).isEqualTo("Ankara");
    assertThat(detail.get("legs").get(0).get("destination").asText()).isEqualTo("Ankara");

    // Eksik liste 400.
    expect(
        send(
            c.t(),
            null,
            json(
                MockMvcRequestBuilders.put(API + "/shipments/" + id + "/stops/order"),
                Map.of("stopIds", List.of(a, d)))),
        400,
        "STOP_ORDER_INVALID");

    // Durak varken çıkış/varış doğrudan değişmez.
    expect(patch(c.t(), null, id, Map.of("origin", "Bursa")), 422, "ROUTE_FROM_STOPS");

    // Başka seferin yük kalemi bağlanamaz.
    JsonNode other = create(c.t(), shipmentBody(c));
    Map<String, Object> foreign = stop("DELIVERY", "Yabancı", "İzmir");
    foreign.put("cargoIds", List.of(other.get("cargo").get(0).get("id").asText()));
    expect(post(c.t(), API + "/shipments/" + id + "/stops", foreign), 422, "CARGO_NOT_IN_SHIPMENT");

    // Durak silinince (yumuşak) rota yeniden türetilir; değişiklikler günlükte.
    send(c.t(), null, MockMvcRequestBuilders.delete(API + "/stops/" + b))
        .andExpect(status().isNoContent());
    detail = detail(c.t(), null, id);
    assertThat(detail.get("stops").size()).isEqualTo(2);
    assertThat(detail.get("destination").asText()).isEqualTo("Konya");
    List<String> fields = new ArrayList<>();
    for (JsonNode row : body(send(c.t(), null, get(API + "/shipments/" + id + "/change-log")))) {
      fields.add(row.get("entity").asText() + "." + row.get("field").asText());
    }
    assertThat(fields)
        .contains("STOP.added", "STOP.sequenceNo", "STOP.removed", "SHIPMENT.destination");
  }

  @Test
  void completedStopIsLockedAndStructuralEditsNeedEditableShipment() throws Exception {
    Ctx c = ctx("lck");
    Map<String, Object> body = shipmentBody(c);
    body.put(
        "stops",
        List.of(
            stop("PICKUP", "Gebze Fabrika", "Kocaeli"),
            stop("DELIVERY", "Ankara Depo", "Ankara"),
            stop("DELIVERY", "Konya Bayi", "Konya")));
    JsonNode shipment = create(c.t(), body);
    String id = shipment.get("id").asText();
    String a = shipment.get("stops").get(0).get("id").asText();
    String b = shipment.get("stops").get(1).get("id").asText();
    String d = shipment.get("stops").get(2).get("id").asText();

    // Teklif durumunda durak durumu güncellenmez.
    expect(stopStatus(c.t(), a, "ARRIVED"), 422, "STOP_STATUS_NOT_ALLOWED");

    String truck = compliantVehicle(c, "34ST01");
    String driver = compliantDriver(c, "ST1");
    post(
            c.t(),
            API + "/legs/" + shipment.get("legs").get(0).get("id").asText() + "/assign",
            Map.of("vehicleId", truck, "driverId", driver))
        .andExpect(status().isOk());
    moveTo(c.t(), id, "PLANNED").andExpect(status().isOk());

    stopStatus(c.t(), a, "ARRIVED")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.arrivedAt").isNotEmpty());
    stopStatus(c.t(), a, "COMPLETED")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"))
        .andExpect(jsonPath("$.completedAt").isNotEmpty());
    expect(stopStatus(c.t(), a, "PENDING"), 422, "STOP_STATUS_INVALID");

    // Tamamlanan durak düzenlenmez, silinmez, yeri değişmez.
    expect(
        send(
            c.t(),
            null,
            json(
                MockMvcRequestBuilders.put(API + "/stops/" + a), stop("PICKUP", "Başka", "Bursa"))),
        422,
        "STOP_COMPLETED");
    expect(
        send(c.t(), null, MockMvcRequestBuilders.delete(API + "/stops/" + a)),
        422,
        "STOP_COMPLETED");
    expect(
        send(
            c.t(),
            null,
            json(
                MockMvcRequestBuilders.put(API + "/shipments/" + id + "/stops/order"),
                Map.of("stopIds", List.of(b, a, d)))),
        422,
        "STOP_COMPLETED");
    // Tamamlanmamış duraklar yer değiştirebilir.
    send(
            c.t(),
            null,
            json(
                MockMvcRequestBuilders.put(API + "/shipments/" + id + "/stops/order"),
                Map.of("stopIds", List.of(a, d, b))))
        .andExpect(status().isOk());

    JsonNode summary = detail(c.t(), null, id).get("routeSummary");
    assertThat(summary.get("completedStops").asInt()).isEqualTo(1);
    assertThat(summary.get("pendingStops").asInt()).isEqualTo(2);

    // Yüklenmiş seferde yapısal durak değişikliği yok; durum güncellemesi var.
    moveTo(c.t(), id, "LOADED").andExpect(status().isOk());
    expect(
        post(c.t(), API + "/shipments/" + id + "/stops", stop("DELIVERY", "Ek", "Kayseri")),
        422,
        "FIELD_NOT_EDITABLE");
    stopStatus(c.t(), b, "COMPLETED").andExpect(status().isOk());
    assertThat(detail(c.t(), null, id).get("routeSummary").get("deliveredStops").asInt())
        .isEqualTo(1);
    stopStatus(c.t(), d, "SKIPPED").andExpect(status().isOk());
    assertThat(detail(c.t(), null, id).get("routeSummary").get("pendingStops").asInt()).isZero();
    expect(
        stopStatus(c.t(), java.util.UUID.randomUUID().toString(), "ARRIVED"),
        404,
        "STOP_NOT_FOUND");
  }

  /** Biten duraktan önceki açık durak silinemez: biten durak yerinde kalır (sıra kaymaz). */
  @Test
  void deletingOpenStopBeforeCompletedStopIsRefused() throws Exception {
    Ctx c = ctx("del");
    Map<String, Object> body = shipmentBody(c);
    body.put(
        "stops",
        List.of(
            stop("PICKUP", "Gebze Fabrika", "Kocaeli"),
            stop("DELIVERY", "Ankara Depo", "Ankara"),
            stop("DELIVERY", "Konya Bayi", "Konya")));
    JsonNode shipment = create(c.t(), body);
    String id = shipment.get("id").asText();
    String a = shipment.get("stops").get(0).get("id").asText();
    String b = shipment.get("stops").get(1).get("id").asText();
    String d = shipment.get("stops").get(2).get("id").asText();
    post(
            c.t(),
            API + "/legs/" + shipment.get("legs").get(0).get("id").asText() + "/assign",
            Map.of(
                "vehicleId", compliantVehicle(c, "34SD01"), "driverId", compliantDriver(c, "SD1")))
        .andExpect(status().isOk());
    moveTo(c.t(), id, "PLANNED").andExpect(status().isOk());
    stopStatus(c.t(), b, "COMPLETED").andExpect(status().isOk());

    expect(
        send(c.t(), null, MockMvcRequestBuilders.delete(API + "/stops/" + a)),
        422,
        "STOP_COMPLETED");
    // Biten duraktan sonraki açık durak silinebilir; biten durak 2. sırada kalır.
    send(c.t(), null, MockMvcRequestBuilders.delete(API + "/stops/" + d))
        .andExpect(status().isNoContent());
    JsonNode stops = detail(c.t(), null, id).get("stops");
    assertThat(stops).hasSize(2);
    assertThat(stops.get(1).get("id").asText()).isEqualTo(b);
    assertThat(stops.get(1).get("sequenceNo").asInt()).isEqualTo(2);
  }

  @Test
  void stopsOfOtherBranchShipmentAreHiddenFromLimitedUser() throws Exception {
    Ctx c = ctx("lim");
    String otherBranch = branch(c.t());
    Map<String, Object> body = shipmentBody(c);
    body.put("branchId", otherBranch);
    body.put("stops", List.of(stop("PICKUP", "Gebze Fabrika", "Kocaeli")));
    JsonNode foreign = create(c.t(), body);
    String foreignStop = foreign.get("stops").get(0).get("id").asText();
    String token = limitedUser(c, "STP_LIM");

    expect(
        send(c.t(), token, get(API + "/shipments/" + foreign.get("id").asText() + "/stops")),
        403,
        null);
    expect(
        send(
            c.t(),
            token,
            json(
                MockMvcRequestBuilders.post(
                    API + "/shipments/" + foreign.get("id").asText() + "/stops"),
                stop("DELIVERY", "X", "Ankara"))),
        403,
        null);
    expect(
        send(
            c.t(),
            token,
            json(
                MockMvcRequestBuilders.put(API + "/stops/" + foreignStop),
                stop("PICKUP", "Y", "Bursa"))),
        403,
        null);
    expect(
        send(c.t(), token, MockMvcRequestBuilders.delete(API + "/stops/" + foreignStop)),
        403,
        null);
  }

  // --- 1.18 nokta kartı

  @Test
  void locationPointCrudListFacetsAndStopFromPoint() throws Exception {
    Ctx c = ctx("pnt");
    Map<String, Object> point = point("Gebze Fabrika", "Kocaeli", c.branch());
    point.put("accountId", c.customer());
    point.put("latitude", "40.802500");
    point.put("longitude", "29.430100");
    point.put("contactName", "Ali Veli");
    point.put("contactPhone", "05550000000");
    JsonNode saved = body(post(c.t(), POINTS, point).andExpect(status().isCreated()));
    String id = saved.get("id").asText();
    assertThat(saved.get("accountName").asText()).isEqualTo("Müşteri");
    assertThat(saved.get("active").asBoolean()).isTrue();
    assertThat(saved.get("latitude").decimalValue()).isEqualByComparingTo("40.8025");
    created(post(c.t(), POINTS, point("Ankara Depo", "Ankara", null)));
    created(post(c.t(), POINTS, point("Ankara Antrepo", "Ankara", null)));

    // Aralık dışı koordinat 400; tek koordinat 400.
    Map<String, Object> bad = point("Hatalı", "İzmir", null);
    bad.put("latitude", "95");
    bad.put("longitude", "29");
    expect(post(c.t(), POINTS, bad), 400, null);
    Map<String, Object> half = point("Yarım", "İzmir", null);
    half.put("latitude", "38");
    expect(post(c.t(), POINTS, half), 400, "COORDINATES_INCOMPLETE");

    // Liste: arama ve il süzgeci; adetler kaskad.
    JsonNode list = body(send(c.t(), null, get(POINTS).param("search", "ankara")));
    assertThat(list.get("totalElements").asLong()).isEqualTo(2);
    list = body(send(c.t(), null, get(POINTS).param("city", "Kocaeli")));
    assertThat(list.get("content").get(0).get("name").asText()).isEqualTo("Gebze Fabrika");
    JsonNode facets = body(send(c.t(), null, get(POINTS + "/facets").param("city", "Kocaeli")));
    Map<String, JsonNode> byField = new HashMap<>();
    facets.forEach(f -> byField.put(f.get("field").asText(), f));
    assertThat(byField).containsKeys("city", "account", "branch");
    // İl alanı kendi süzgecini saymaz: iki il görünür.
    assertThat(byField.get("city").get("values").size()).isEqualTo(2);
    assertThat(byField.get("account").get("values").get(0).get("count").asLong()).isEqualTo(1);
    JsonNode searched =
        body(send(c.t(), null, get(POINTS + "/facets").param("facet", "city").param("q", "ank")));
    assertThat(searched.get(0).get("values").size()).isEqualTo(1);
    expect(send(c.t(), null, get(POINTS + "/facets").param("facet", "x")), 400, "FACET_INVALID");
    expect(send(c.t(), null, get(POINTS).param("sort", "x")), 400, "SORT_INVALID");
    JsonNode sorted = body(send(c.t(), null, get(POINTS).param("sort", "city,desc")));
    assertThat(sorted.get("content").get(0).get("city").asText()).isEqualTo("Kocaeli");

    // Düzenle, pasifleştir.
    // PUT tüm alanları değiştirir (koordinat ve cari yeniden gönderilir).
    Map<String, Object> change = new HashMap<>(point);
    change.put("name", "Gebze Fabrika 2");
    change.put("active", false);
    send(c.t(), null, json(MockMvcRequestBuilders.put(POINTS + "/" + id), change))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Gebze Fabrika 2"))
        .andExpect(jsonPath("$.active").value(false));
    assertThat(
            body(send(c.t(), null, get(POINTS).param("active", "true")))
                .get("totalElements")
                .asLong())
        .isEqualTo(2);

    // Pasif nokta yeni durakta seçilmez; etkin nokta bilgileri durağa kopyalanır.
    JsonNode shipment = create(c.t(), shipmentBody(c));
    String sid = shipment.get("id").asText();
    expect(
        post(
            c.t(),
            API + "/shipments/" + sid + "/stops",
            Map.of("kind", "PICKUP", "locationPointId", id)),
        422,
        "LOCATION_POINT_INACTIVE");
    change.put("active", true);
    send(c.t(), null, json(MockMvcRequestBuilders.put(POINTS + "/" + id), change))
        .andExpect(status().isOk());
    JsonNode fromPoint =
        body(
            post(
                    c.t(),
                    API + "/shipments/" + sid + "/stops",
                    Map.of("kind", "PICKUP", "locationPointId", id))
                .andExpect(status().isCreated()));
    assertThat(fromPoint.get("name").asText()).isEqualTo("Gebze Fabrika 2");
    assertThat(fromPoint.get("city").asText()).isEqualTo("Kocaeli");
    assertThat(fromPoint.get("latitude").decimalValue()).isEqualByComparingTo("40.8025");
    assertThat(fromPoint.get("accountId").asText()).isEqualTo(c.customer());

    // Silme yumuşak: listeden ve kimlikten düşer, durak kopyası kalır.
    send(c.t(), null, MockMvcRequestBuilders.delete(POINTS + "/" + id))
        .andExpect(status().isNoContent());
    expect(send(c.t(), null, get(POINTS + "/" + id)), 404, "LOCATION_POINT_NOT_FOUND");
    assertThat(detail(c.t(), null, sid).get("stops").get(0).get("name").asText())
        .isEqualTo("Gebze Fabrika 2");
  }

  @Test
  void limitedUserSeesOwnAndSharedPointsOnly() throws Exception {
    Ctx c = ctx("plm");
    String otherBranch = branch(c.t());
    String own = created(post(c.t(), POINTS, point("Kendi", "Bursa", c.branch())));
    String shared = created(post(c.t(), POINTS, point("Ortak", "Bursa", null)));
    String foreign = created(post(c.t(), POINTS, point("Yabancı", "Bursa", otherBranch)));
    String token = limitedUser(c, "PNT_LIM");
    // Yalnız görüntüleme izni: okur, yazamaz (403).
    String viewer = limitedUser(c, "PNT_VIEW", List.of("SHIPMENT_VIEW", "BRANCH_VIEW"));
    send(c.t(), viewer, get(POINTS + "/" + own)).andExpect(status().isOk());
    expect(
        send(
            c.t(),
            viewer,
            json(MockMvcRequestBuilders.post(POINTS), point("V", "Bursa", c.branch()))),
        403,
        null);

    JsonNode list = body(send(c.t(), token, get(POINTS).param("size", "50")));
    List<String> names = new ArrayList<>();
    list.get("content").forEach(p -> names.add(p.get("name").asText()));
    assertThat(names).containsExactlyInAnyOrder("Kendi", "Ortak");
    JsonNode facets = body(send(c.t(), token, get(POINTS + "/facets")));
    for (JsonNode f : facets) {
      if ("city".equals(f.get("field").asText())) {
        assertThat(f.get("values").get(0).get("count").asLong()).isEqualTo(2);
      }
    }
    send(c.t(), token, get(POINTS + "/" + own)).andExpect(status().isOk());
    send(c.t(), token, get(POINTS + "/" + shared)).andExpect(status().isOk());
    expect(send(c.t(), token, get(POINTS + "/" + foreign)), 403, null);
    expect(
        send(
            c.t(),
            token,
            json(
                MockMvcRequestBuilders.put(POINTS + "/" + foreign),
                point("X", "Bursa", otherBranch))),
        403,
        null);
    expect(send(c.t(), token, MockMvcRequestBuilders.delete(POINTS + "/" + foreign)), 403, null);
    // Başka iş yerine ya da tüm iş yerlerine (boş) nokta açamaz; ortak noktayı değiştiremez.
    expect(
        send(
            c.t(),
            token,
            json(MockMvcRequestBuilders.post(POINTS), point("Y", "Bursa", otherBranch))),
        403,
        null);
    expect(
        send(c.t(), token, json(MockMvcRequestBuilders.post(POINTS), point("Z", "Bursa", null))),
        403,
        null);
    expect(
        send(
            c.t(),
            token,
            json(
                MockMvcRequestBuilders.put(POINTS + "/" + shared), point("Ortak2", "Bursa", null))),
        403,
        null);
    // Kendi iş yerine açar ve düzenler; başka iş yerine taşıyamaz.
    send(
            c.t(),
            token,
            json(MockMvcRequestBuilders.post(POINTS), point("Yeni", "Bursa", c.branch())))
        .andExpect(status().isCreated());
    send(
            c.t(),
            token,
            json(
                MockMvcRequestBuilders.put(POINTS + "/" + own),
                point("Kendi 2", "Bursa", c.branch())))
        .andExpect(status().isOk());
    expect(
        send(
            c.t(),
            token,
            json(
                MockMvcRequestBuilders.put(POINTS + "/" + own),
                point("Kendi 3", "Bursa", otherBranch))),
        403,
        null);
    // Başka iş yerinin noktası durakta seçilemez.
    JsonNode shipment = create(c.t(), shipmentBody(c));
    expect(
        send(
            c.t(),
            token,
            json(
                MockMvcRequestBuilders.post(
                    API + "/shipments/" + shipment.get("id").asText() + "/stops"),
                Map.of("kind", "PICKUP", "locationPointId", foreign))),
        403,
        null);
  }

  // --- yardımcılar

  private static Map<String, Object> stop(String kind, String name, String city) {
    Map<String, Object> stop = new HashMap<>();
    stop.put("kind", kind);
    stop.put("name", name);
    stop.put("city", city);
    stop.put("address", name + " adresi");
    stop.put("plannedAt", START.toString());
    return stop;
  }

  private static Map<String, Object> point(String name, String city, String branchId) {
    Map<String, Object> point = new HashMap<>();
    point.put("name", name);
    point.put("city", city);
    point.put("district", "Merkez");
    point.put("address", name + " adresi");
    point.put("branchId", branchId);
    point.put("active", true);
    return point;
  }

  private ResultActions stopStatus(String t, String stopId, String target) throws Exception {
    return post(t, API + "/stops/" + stopId + "/status", Map.of("status", target));
  }

  private Ctx ctx(String prefix) throws Exception {
    String t = "stp-" + prefix;
    createTenant(t);
    String customer =
        created(
            post(
                t,
                "/api/v1/finance/accounts",
                Map.of("code", "M1", "name", "Müşteri", "type", "CUSTOMER")));
    return new Ctx(t, branch(t), customer);
  }

  private String branch(String t) throws Exception {
    return created(
        post(
            t,
            "/api/v1/organization/branches",
            Map.of("code", "S" + System.nanoTime(), "name", "Şube")));
  }

  private Map<String, Object> shipmentBody(Ctx c) {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", c.customer());
    body.put("branchId", c.branch());
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", START.toString());
    body.put("plannedDelivery", END.toString());
    body.put("currency", "TRY");
    body.put("manualNet", "1000");
    body.put("cargo", List.of(Map.of("description", "Kumaş", "quantity", "1", "weightKg", "5000")));
    return body;
  }

  private String compliantVehicle(Ctx c, String plate) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", "TRUCK");
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    body.put("branchId", c.branch());
    String id = created(post(c.t(), "/api/v1/fleet/vehicles", body));
    document(c, "VEHICLE", id, "INSPECTION");
    document(c, "VEHICLE", id, "TRAFFIC_INSURANCE");
    return id;
  }

  private String compliantDriver(Ctx c, String code) throws Exception {
    String id =
        created(
            post(
                c.t(),
                "/api/v1/fleet/drivers",
                Map.of(
                    "code",
                    code,
                    "fullName",
                    "Sürücü " + code,
                    "status",
                    "ACTIVE",
                    "branchId",
                    c.branch())));
    document(c, "DRIVER", id, "LICENSE");
    document(c, "DRIVER", id, "SRC");
    document(c, "DRIVER", id, "PSYCHOTECHNIC");
    return id;
  }

  private void document(Ctx c, String subject, String id, String type) throws Exception {
    post(
            c.t(),
            "/api/v1/fleet/" + subject + "/" + id + "/documents",
            Map.of("docType", type, "expiresOn", FAR.toString()))
        .andExpect(status().isCreated());
  }

  /** Sefer görüntüleme/sevk ile LIMITED (ilk iş yeri) kullanıcı. */
  private String limitedUser(Ctx c, String roleCode) throws Exception {
    return limitedUser(c, roleCode, List.of("SHIPMENT_VIEW", "SHIPMENT_DISPATCH", "BRANCH_VIEW"));
  }

  private String limitedUser(Ctx c, String roleCode, List<String> permissions) throws Exception {
    String role =
        created(
            post(
                c.t(),
                "/api/v1/identity/roles",
                Map.of(
                    "code",
                    roleCode,
                    "name",
                    roleCode,
                    "priority",
                    5,
                    "landingPath",
                    "/operations",
                    "permissions",
                    permissions)));
    String email = roleCode.toLowerCase() + "@" + c.t() + ".test";
    post(
            c.t(),
            "/api/v1/identity/users",
            Map.of("email", email, "fullName", "Şube", "roleIds", List.of(role)))
        .andExpect(status().isCreated());
    String token = acceptInviteAndLogin(c.t(), email);
    String userId = null;
    for (JsonNode user :
        body(send(c.t(), null, get("/api/v1/identity/users").param("size", "100")))
            .get("content")) {
      if (email.equals(user.get("email").asText())) {
        userId = user.get("id").asText();
      }
    }
    Map<String, Object> scope = new HashMap<>();
    scope.put("scope", "LIMITED");
    scope.put("branchIds", List.of(c.branch()));
    scope.put("defaultBranchId", c.branch());
    send(
            c.t(),
            null,
            json(
                MockMvcRequestBuilders.put("/api/v1/identity/users/" + userId + "/branch-scope"),
                scope))
        .andExpect(status().isOk());
    return token;
  }

  private JsonNode create(String t, Map<String, Object> body) throws Exception {
    return body(post(t, API + "/shipments", body).andExpect(status().isCreated()));
  }

  private JsonNode detail(String t, String token, String id) throws Exception {
    return body(send(t, token, get(API + "/shipments/" + id)).andExpect(status().isOk()));
  }

  private ResultActions moveTo(String t, String id, String target) throws Exception {
    return post(t, API + "/shipments/" + id + "/status", Map.of("status", target));
  }

  private ResultActions patch(String t, String token, String id, Map<String, Object> body)
      throws Exception {
    return send(t, token, json(MockMvcRequestBuilders.patch(API + "/shipments/" + id), body));
  }

  private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body)
      throws Exception {
    return request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
  }

  /** {@code token} null ise patron. */
  private ResultActions send(String t, String token, MockHttpServletRequestBuilder request)
      throws Exception {
    return mvc.perform(request.with(token == null ? asOwner(t) : bearer(token)).with(tenant(t)));
  }

  private ResultActions post(String t, String path, Object body) throws Exception {
    return send(t, null, json(MockMvcRequestBuilders.post(path), body));
  }

  private String created(ResultActions actions) throws Exception {
    return body(actions.andExpect(status().isCreated())).get("id").asText();
  }

  private static ResultActions expect(ResultActions result, int status, String code)
      throws Exception {
    result.andExpect(status().is(status));
    if (code != null) {
      result.andExpect(jsonPath("$.code").value(code));
    }
    return result;
  }
}
