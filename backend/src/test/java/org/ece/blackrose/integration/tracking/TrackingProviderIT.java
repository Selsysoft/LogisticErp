package org.ece.blackrose.integration.tracking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * DA-21a: takip sağlayıcısı ayarı (PIN şifreli, yanıtta yok), Arvento'dan elle çekme, cihaz no ve
 * plaka eşlemesi, tekrar çekmede tekilleştirme, hata kaydı ve yetki/kapsam.
 */
class TrackingProviderIT extends AbstractIntegrationTest {

  private static final String API = "/api/v1/integration/tracking-providers";
  private static final Instant AT = Instant.now().truncatedTo(ChronoUnit.SECONDS);

  private HttpServer server;
  private final List<String> requests = new CopyOnWriteArrayList<>();
  private volatile int status = 200;
  private volatile String statusBody;

  @BeforeEach
  void startServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/report.asmx",
        exchange -> {
          String request =
              new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
          requests.add(exchange.getRequestHeaders().getFirst("SOAPAction") + " " + request);
          String response;
          int code = status;
          if (code != 200) {
            response = fault("Kullanıcı adı veya PIN hatalı");
          } else if (request.contains("GetLicensePlateNodeMappings")) {
            response = envelope("GetLicensePlateNodeMappings", mapping("D200", "34 ABC 12"));
          } else {
            response =
                envelope(
                    "GetVehicleStatusV2",
                    statusBody != null
                        ? statusBody
                        : row("D100", AT, "41.01", "28.97")
                            + row("D200", AT, "40.10", "29.00")
                            + row("D300", AT, "39.90", "32.85"));
          }
          byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "text/xml; charset=utf-8");
          exchange.sendResponseHeaders(code, bytes.length);
          try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
          }
        });
    server.start();
  }

  @AfterEach
  void stopServer() {
    server.stop(0);
  }

  @Test
  void arventoKonumlariCihazVePlakaIleEslenir() throws Exception {
    String t = "trk-ok";
    createTenant(t);
    String branch = anyBranch(t);

    JsonNode provider =
        body(
            sendJson(t, post(API), arvento("Arvento", "1111", "2222"))
                .andExpect(status().isCreated()));
    String id = provider.get("id").asText();
    assertThat(provider.get("hasPassword").asBoolean()).isTrue();
    assertThat(provider.toString()).doesNotContain("1111").doesNotContain("2222");
    assertThat(provider.get("pollingEnabled").asBoolean()).isTrue();

    String truck = vehicle(t, branch, "06 TRK 01", id, "D100");
    vehicle(t, branch, "34 ABC 12", null, null);

    JsonNode poll = body(send(t, post(API + "/" + id + "/poll")).andExpect(status().isOk()));
    assertThat(poll.get("ok").asBoolean()).isTrue();
    assertThat(poll.get("received").asInt()).isEqualTo(3);
    assertThat(poll.get("stored").asInt()).isEqualTo(2);
    assertThat(poll.get("unknownVehicles").asInt()).isEqualTo(1);
    assertThat(poll.get("message").asText()).contains("1 cihaz");
    assertThat(requests)
        .anySatisfy(r -> assertThat(r).contains("GetVehicleStatusV2").contains("<PIN1>1111</PIN1>"))
        .anySatisfy(
            r ->
                assertThat(r).startsWith("\"http://www.arvento.com/GetLicensePlateNodeMappings\""));

    JsonNode again = body(send(t, post(API + "/" + id + "/poll")).andExpect(status().isOk()));
    assertThat(again.get("stored").asInt()).isZero();
    assertThat(again.get("duplicates").asInt()).isEqualTo(2);

    JsonNode positions = body(send(t, get("/api/v1/integration/gps/positions")));
    assertThat(positions.findValuesAsText("plate")).containsExactlyInAnyOrder("06TRK01", "34ABC12");
    // DA-21b: harita açılır kutusu için adres ve yön.
    assertThat(positions.findValuesAsText("address")).containsOnly("Yol");
    assertThat(positions.get(0).get("course").asInt()).isEqualTo(90);

    // DA-21c: takipten km önerisi = aralıktaki km sayacı farkı (bir saat önceki 750 → 1000).
    statusBody = row("D100", AT.minus(1, ChronoUnit.HOURS), "41.00", "28.90", "750");
    assertThat(body(send(t, post(API + "/" + id + "/poll"))).get("stored").asInt()).isEqualTo(1);
    String from = tenantToday().minusDays(1).toString();
    JsonNode km =
        body(
            send(t, get("/api/v1/integration/gps/vehicles/" + truck + "/odometer?from=" + from))
                .andExpect(status().isOk()));
    assertThat(km.get("distanceKm").decimalValue()).isEqualByComparingTo("250");
    assertThat(km.get("readings").asLong()).isEqualTo(2);
    assertThat(km.get("to").asText()).isEqualTo(tenantToday().toString());
    JsonNode none =
        body(
            send(
                t,
                get(
                    "/api/v1/integration/gps/vehicles/"
                        + truck
                        + "/odometer?from=2020-01-01&to=2020-01-31")));
    assertThat(none.get("distanceKm").isNull()).isTrue();
    expect(
        send(
            t,
            get(
                "/api/v1/integration/gps/vehicles/"
                    + truck
                    + "/odometer?from=2020-02-01&to=2020-01-31")),
        422,
        "DATE_RANGE_INVALID");
    statusBody = null;

    JsonNode listed = body(send(t, get(API))).get(0);
    assertThat(listed.get("lastStatus").asText()).isEqualTo("OK");
    // Son çekme (DA-21c km sayacı satırı) bir yeni konum yazdı.
    assertThat(listed.get("lastCount").asInt()).isEqualTo(1);
    assertThat(listed.get("vehicleCount").asInt()).isEqualTo(1);
    assertThat(listed.get("vehiclesWithDevice").asInt()).isEqualTo(1);

    // Araca bağlı sağlayıcı silinmez; sağlayıcı listesi araç formunda da görünür.
    expect(send(t, delete(API + "/" + id)), 409, "TRACKING_PROVIDER_IN_USE");
    assertThat(body(send(t, get("/api/v1/fleet/tracking-providers"))).findValuesAsText("name"))
        .contains("Arvento");
  }

  @Test
  void hataKaydedilirPinKorunurKapsamDenetlenir() throws Exception {
    String t = "trk-err";
    createTenant(t);
    String id = body(sendJson(t, post(API), arvento("Arvento", "1", "2"))).get("id").asText();

    status = 500;
    JsonNode failed = body(send(t, post(API + "/" + id + "/poll")).andExpect(status().isOk()));
    assertThat(failed.get("ok").asBoolean()).isFalse();
    assertThat(failed.get("message").asText()).contains("Kullanıcı adı veya PIN hatalı");
    JsonNode row = body(send(t, get(API))).get(0);
    assertThat(row.get("lastStatus").asText()).isEqualTo("FAILED");
    assertThat(row.get("lastMessage").asText()).contains("PIN hatalı");

    status = 200;
    statusBody = "";
    assertThat(body(send(t, post(API + "/" + id + "/poll"))).get("received").asInt()).isZero();

    // PIN'siz güncelleme kayıtlı PIN'i korur; silme isteği kaldırır.
    Map<String, Object> update = arvento("Arvento Yeni", null, null);
    JsonNode kept = body(sendJson(t, put(API + "/" + id), update).andExpect(status().isOk()));
    assertThat(kept.get("name").asText()).isEqualTo("Arvento Yeni");
    assertThat(kept.get("hasPassword").asBoolean()).isTrue();
    update.put("clearPassword", true);
    assertThat(body(sendJson(t, put(API + "/" + id), update)).get("hasPassword").asBoolean())
        .isFalse();
    JsonNode noPin = body(send(t, post(API + "/" + id + "/poll")));
    assertThat(noPin.get("message").asText()).contains("PIN1 ve PIN2");

    expect(
        sendJson(t, post(API), arvento("Tek PIN", "1", null)), 422, "TRACKING_PIN_PAIR_REQUIRED");
    expect(
        sendJson(t, post(API), arvento("arvento yeni", "1", "2")),
        409,
        "TRACKING_PROVIDER_NAME_TAKEN");

    Map<String, Object> seyir = arvento("Seyir", null, null);
    seyir.put("kind", "SEYIR");
    JsonNode manual = body(sendJson(t, post(API), seyir).andExpect(status().isCreated()));
    assertThat(manual.get("pollingEnabled").asBoolean()).isFalse();
    expect(
        send(t, post(API + "/" + manual.get("id").asText() + "/poll")),
        422,
        "TRACKING_PROVIDER_NOT_POLLABLE");
    send(t, delete(API + "/" + manual.get("id").asText())).andExpect(status().isNoContent());
    assertThat(body(send(t, get(API))).findValuesAsText("name")).containsExactly("Arvento Yeni");
  }

  private Map<String, Object> arvento(String name, String pin1, String pin2) {
    Map<String, Object> body = new HashMap<>();
    body.put("name", name);
    body.put("kind", "ARVENTO");
    body.put("enabled", true);
    body.put("endpointUrl", "http://127.0.0.1:" + server.getAddress().getPort() + "/report.asmx");
    body.put("username", "zto");
    body.put("password", pin1);
    body.put("password2", pin2);
    body.put("pollingEnabled", true);
    body.put("pollMinutes", 5);
    return body;
  }

  private String vehicle(String t, String branch, String plate, String provider, String device)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", "TRUCK");
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    body.put("branchId", branch);
    body.put("trackingProviderId", provider);
    body.put("trackingDeviceSerial", device);
    return body(sendJson(t, post("/api/v1/fleet/vehicles"), body).andExpect(status().isCreated()))
        .get("id")
        .asText();
  }

  private ResultActions send(String t, MockHttpServletRequestBuilder request) throws Exception {
    return mvc.perform(request.with(asOwner(t)).with(tenant(t)));
  }

  private ResultActions sendJson(String t, MockHttpServletRequestBuilder request, Object body)
      throws Exception {
    return send(
        t, request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
  }

  private static void expect(ResultActions actions, int status, String code) throws Exception {
    actions.andExpect(status().is(status)).andExpect(jsonPath("$.code").value(code));
  }

  private static String envelope(String method, String rows) {
    return "<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\"><soap:Body><"
        + method
        + "Response xmlns=\"http://www.arvento.com/\"><"
        + method
        + "Result><diffgr:diffgram xmlns:diffgr=\"urn:schemas-microsoft-com:xml-diffgram-v1\">"
        + "<NewDataSet xmlns=\"\">"
        + rows
        + "</NewDataSet></diffgr:diffgram></"
        + method
        + "Result></"
        + method
        + "Response></soap:Body></soap:Envelope>";
  }

  private static String row(String device, Instant at, String lat, String lng) {
    return row(device, at, lat, lng, "1000");
  }

  private static String row(String device, Instant at, String lat, String lng, String km) {
    return "<Table1><Device_x0020_No>"
        + device
        + "</Device_x0020_No><GMT_x0020_Date_x002F_Time>"
        + at
        + "</GMT_x0020_Date_x002F_Time><Latitude>"
        + lat
        + "</Latitude><Longitude>"
        + lng
        + "</Longitude><Speed>60</Speed><Address>Yol</Address><Course>90</Course>"
        + "<Odometer>"
        + km
        + "</Odometer></Table1>";
  }

  private static String mapping(String device, String plate) {
    return "<Table1><Device_x0020_No>"
        + device
        + "</Device_x0020_No><License_x0020_Plate>"
        + plate
        + "</License_x0020_Plate></Table1>";
  }

  private static String fault(String message) {
    return "<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\"><soap:Body>"
        + "<soap:Fault><faultcode>soap:Server</faultcode><faultstring>"
        + message
        + "</faultstring></soap:Fault></soap:Body></soap:Envelope>";
  }
}
