package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Paket 15 K3 (V91): dorsenin zorunlu belge kümesi ayrıdır (varsayılan muayene, kasko, CMR) ve
 * kritik eşik gün sayısı filo ayarıdır; araç kartı kayıtlı şirket, L2 şirketi, seyir ve soğutucu
 * ünite alanlarını taşır.
 */
class FleetTrailerDataIT extends AbstractIntegrationTest {

  private static final String FLEET = "/api/v1/fleet";
  private static final String SETTINGS = FLEET + "/settings";
  private static final LocalDate FAR = tenantToday().plusDays(400);

  @Test
  void dorseKumesiAyridirEgzozDorseyiEksikSaymazCmrEksigiSayilir() throws Exception {
    String t = newTenant("ftd");
    JsonNode defaults = body(send(t, get(SETTINGS)).andExpect(status().isOk()));
    assertThat(texts(defaults.get("requiredTrailerDocuments")))
        .containsExactly("INSPECTION", "KASKO", "CMR_INSURANCE");
    assertThat(defaults.get("criticalDays").asInt()).isEqualTo(7);

    Map<String, Object> body = new HashMap<>();
    body.put("requiredVehicleDocuments", List.of("INSPECTION", "TRAFFIC_INSURANCE", "EXHAUST"));
    body.put("reminderDays", 30);
    body.put("criticalDays", 10);
    JsonNode saved = body(send(t, put(SETTINGS, body)).andExpect(status().isOk()));
    assertThat(saved.get("criticalDays").asInt()).isEqualTo(10);
    assertThat(texts(saved.get("requiredTrailerDocuments")))
        .containsExactly("INSPECTION", "KASKO", "CMR_INSURANCE");

    // Dorse kümesinde sürücü belgesi olamaz; kritik gün 1–90.
    Map<String, Object> wrong = new HashMap<>(body);
    wrong.put("requiredTrailerDocuments", List.of("LICENSE"));
    send(t, put(SETTINGS, wrong))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("DOCUMENT_TYPE_INVALID"));
    Map<String, Object> zero = new HashMap<>(body);
    zero.put("criticalDays", 0);
    send(t, put(SETTINGS, zero)).andExpect(status().isBadRequest());

    String tractor = vehicle(t, "34TD01", "TRACTOR", Map.of());
    document(t, tractor, "INSPECTION");
    document(t, tractor, "TRAFFIC_INSURANCE");
    String complete = vehicle(t, "34TD02", "TRAILER", Map.of());
    document(t, complete, "INSPECTION");
    document(t, complete, "KASKO");
    document(t, complete, "CMR_INSURANCE");
    String noCmr = vehicle(t, "34TD03", "TRAILER", Map.of());
    document(t, noCmr, "INSPECTION");
    document(t, noCmr, "KASKO");

    JsonNode list = body(send(t, get(FLEET + "/vehicles").param("size", "50")));
    assertThat(missing(list, "34TD01")).contains("VEHICLE_DOCUMENT_MISSING");
    assertThat(missing(list, "34TD02")).doesNotContain("VEHICLE_DOCUMENT_MISSING");
    assertThat(missing(list, "34TD03")).contains("VEHICLE_DOCUMENT_MISSING");

    JsonNode availability =
        body(
            send(
                    t,
                    get(FLEET + "/availability")
                        .param("type", "VEHICLE")
                        .param("from", tenantToday().toString())
                        .param("to", tenantToday().plusDays(1).toString()))
                .andExpect(status().isOk()));
    assertThat(issues(availability, tractor)).contains("MISSING:EXHAUST");
    assertThat(issues(availability, complete)).isEmpty();
    assertThat(issues(availability, noCmr))
        .containsExactly("MISSING:CMR_INSURANCE")
        .doesNotContain("MISSING:EXHAUST", "MISSING:TRAFFIC_INSURANCE");

    // Belge çizelgesi: dorseler işaretli; yalnız sorunlularda CMR'siz dorse kalır, tam dorse düşer.
    JsonNode calendar =
        body(
            send(
                    t,
                    get("/api/v1/reports/document-calendar")
                        .param("subjectType", "VEHICLE")
                        .param("to", FAR.plusDays(1).toString())
                        .param("includeEmpty", "true")
                        .param("onlyIssues", "true"))
                .andExpect(status().isOk()));
    List<String> subjects = new ArrayList<>();
    calendar.get("rows").forEach(row -> subjects.add(row.get("subjectId").asText()));
    assertThat(subjects).contains(noCmr, tractor).doesNotContain(complete);
    assertThat(texts(calendar.get("trailerIds"))).containsExactly(noCmr);

    // Dorse kümesi değişince kural yeni kümeyi kullanır.
    Map<String, Object> trailerOnly = new HashMap<>(body);
    trailerOnly.put("requiredTrailerDocuments", List.of("INSPECTION"));
    JsonNode narrowed = body(send(t, put(SETTINGS, trailerOnly)).andExpect(status().isOk()));
    assertThat(texts(narrowed.get("requiredTrailerDocuments"))).containsExactly("INSPECTION");
    list = body(send(t, get(FLEET + "/vehicles").param("size", "50")));
    assertThat(missing(list, "34TD03")).doesNotContain("VEHICLE_DOCUMENT_MISSING");
  }

  @Test
  void aracKartiSirketSeyirVeSogutucuAlanlariniTasir() throws Exception {
    String t = newTenant("fcd");
    String company =
        body(send(t, get("/api/v1/organization/companies")))
            .get("content")
            .get(0)
            .get("id")
            .asText();
    Map<String, Object> extra = new HashMap<>();
    extra.put("registeredCompanyId", company);
    extra.put("authorityCompanyId", company);
    extra.put("seyirInfo", "Avrupa hattı");
    extra.put("refrigerated", true);
    extra.put("coolingUnitBrand", "Thermo King");
    extra.put("coolingUnitModel", "SLX E300");
    extra.put("coolingUnitYear", 2019);
    extra.put("coolingUnitSerial", "TK-778");
    String id = vehicle(t, "34CD01", "TRAILER", extra);
    JsonNode detail = body(send(t, get(FLEET + "/vehicles/" + id)).andExpect(status().isOk()));
    assertThat(detail.get("registeredCompanyId").asText()).isEqualTo(company);
    assertThat(detail.get("authorityCompanyId").asText()).isEqualTo(company);
    assertThat(detail.get("seyirInfo").asText()).isEqualTo("Avrupa hattı");
    assertThat(detail.get("coolingUnitBrand").asText()).isEqualTo("Thermo King");
    assertThat(detail.get("coolingUnitModel").asText()).isEqualTo("SLX E300");
    assertThat(detail.get("coolingUnitYear").asInt()).isEqualTo(2019);
    assertThat(detail.get("coolingUnitSerial").asText()).isEqualTo("TK-778");

    Map<String, Object> unknown = new HashMap<>(extra);
    unknown.put("authorityCompanyId", UUID.randomUUID().toString());
    send(t, post(FLEET + "/vehicles", vehicleBody("34CD02", "TRAILER", unknown)))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("COMPANY_INVALID"));
    Map<String, Object> oldYear = new HashMap<>(extra);
    oldYear.put("coolingUnitYear", 1900);
    send(t, post(FLEET + "/vehicles", vehicleBody("34CD03", "TRAILER", oldYear)))
        .andExpect(status().isBadRequest());

    // Güncellemede alanlar boşaltılabilir.
    Map<String, Object> cleared = vehicleBody("34CD01", "TRAILER", Map.of());
    cleared.put("branchId", anyBranch(t));
    JsonNode updated =
        body(send(t, put(FLEET + "/vehicles/" + id, cleared)).andExpect(status().isOk()));
    assertThat(updated.get("registeredCompanyId").isNull()).isTrue();
    assertThat(updated.get("coolingUnitBrand").isNull()).isTrue();
  }

  // --- yardımcılar

  private String newTenant(String prefix) throws Exception {
    String t = prefix + "-" + Long.toString(System.nanoTime(), 36);
    createTenant(t);
    return t;
  }

  private static Map<String, Object> vehicleBody(
      String plate, String kind, Map<String, Object> extra) {
    Map<String, Object> body = new HashMap<>(extra);
    body.put("plate", plate);
    body.put("kind", kind);
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    return body;
  }

  private String vehicle(String t, String plate, String kind, Map<String, Object> extra)
      throws Exception {
    Map<String, Object> body = vehicleBody(plate, kind, extra);
    body.put("branchId", anyBranch(t));
    return body(send(t, post(FLEET + "/vehicles", body)).andExpect(status().isCreated()))
        .get("id")
        .asText();
  }

  private void document(String t, String vehicle, String type) throws Exception {
    send(
            t,
            post(
                FLEET + "/VEHICLE/" + vehicle + "/documents",
                Map.of("docType", type, "expiresOn", FAR.toString())))
        .andExpect(status().isCreated());
  }

  private static List<String> missing(JsonNode page, String plate) {
    for (JsonNode row : page.get("content")) {
      if (plate.equals(row.get("plate").asText())) {
        List<String> codes = new ArrayList<>();
        row.get("missing").forEach(item -> codes.add(item.get("code").asText()));
        return codes;
      }
    }
    throw new AssertionError(plate + " bulunamadı");
  }

  private static List<String> issues(JsonNode rows, String id) {
    for (JsonNode row : rows) {
      if (id.equals(row.get("subjectId").asText())) {
        return texts(row.get("issues"));
      }
    }
    throw new AssertionError(id + " bulunamadı");
  }

  private static List<String> texts(JsonNode array) {
    List<String> values = new ArrayList<>();
    array.forEach(node -> values.add(node.asText()));
    return values;
  }

  private MockHttpServletRequestBuilder post(String path, Object body) throws Exception {
    return json(MockMvcRequestBuilders.post(path), body);
  }

  private MockHttpServletRequestBuilder put(String path, Object body) throws Exception {
    return json(MockMvcRequestBuilders.put(path), body);
  }

  private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body)
      throws Exception {
    return request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
  }

  private ResultActions send(String t, MockHttpServletRequestBuilder request) throws Exception {
    return mvc.perform(request.with(asOwner(t)).with(tenant(t)));
  }
}
