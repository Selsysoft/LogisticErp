package org.ece.blackrose.reporting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.ece.blackrose.finance.SettlementTestSupport;
import org.junit.jupiter.api.Test;

/**
 * P8-B8 · R.63 belge takvimi: araç ve sürücü belgelerinin bitiş tarihleri. Bilinen veri → beklenen
 * satırlar, durum, süzgeçler, dışa aktarım tüm satırlar (formül kaçışı), izin ve iş yeri kapsamı.
 */
class DocumentCalendarIT extends SettlementTestSupport {

  private static final String URL = "/api/v1/reports/document-calendar";

  private record Seed(World w, String v1, String v2, String d1) {}

  private Seed seed(String prefix) throws Exception {
    World w = world(prefix);
    String v1 = vehicle(w, "34DC01");
    String v2 = vehicle(w, "34DC02");
    jdbc.update(
        "update \"%s\".vehicle set branch_id = ?::uuid where id = ?::uuid".formatted(w.schema()),
        w.a1(),
        v1);
    jdbc.update(
        "update \"%s\".vehicle set branch_id = ?::uuid where id = ?::uuid".formatted(w.schema()),
        w.a2(),
        v2);
    String d1 = driver(w, "DC1", w.a1());
    // Muayene: eski kayıt (yenilenmiş) listede yok, güncel olan süresi geçmiş.
    compliance(w, "VEHICLE", v1, "INSPECTION", TODAY.minusDays(400), "M-1");
    compliance(w, "VEHICLE", v1, "INSPECTION", TODAY.minusDays(5), "=CMD()");
    compliance(w, "VEHICLE", v1, "KASKO", TODAY.plusDays(10), "K-1");
    compliance(w, "VEHICLE", v1, "TRAFFIC_INSURANCE", TODAY.plusDays(200), "T-1");
    compliance(w, "VEHICLE", v1, "LICENSE", LocalDate.of(9999, 12, 31), "R-1");
    compliance(w, "VEHICLE", v2, "EXHAUST", TODAY.plusDays(40), "E-2");
    compliance(w, "DRIVER", d1, "SRC", TODAY.plusDays(20), "S-1");
    String type =
        jdbc.queryForObject(
            "select id::text from \"%s\".personnel_document_type where code = 'TACHOGRAPH_CARD'"
                .formatted(w.schema()),
            String.class);
    Map<String, Object> custom = new LinkedHashMap<>();
    custom.put("driver_id", java.util.UUID.fromString(d1));
    custom.put("document_type_id", java.util.UUID.fromString(type));
    custom.put("number", "TK-1");
    custom.put("expires_on", TODAY.plusDays(15));
    custom.put("deleted", false);
    insert(w, "driver_document", custom);
    return new Seed(w, v1, v2, d1);
  }

  @Test
  void bilinenVeriBeklenenSatirlarVeDurum() throws Exception {
    Seed s = seed("dc1");
    JsonNode report = call(s, null, Map.of());
    // Pencere bugün+60: süresi geçmiş muayene, kasko, takograf, SRC, egzoz; trafik sigortası
    // dışarıda.
    List<String> rows = new ArrayList<>();
    report
        .get("rows")
        .forEach(
            r ->
                rows.add(
                    r.get("subjectLabel").asText()
                        + "|"
                        + r.get("docType").asText()
                        + "|"
                        + r.get("status").asText()));
    assertThat(rows)
        .containsExactly(
            "34DC01|INSPECTION|EXPIRED",
            "34DC01|KASKO|DUE_SOON",
            "Sürücü DC1|TACHOGRAPH_CARD|DUE_SOON",
            "Sürücü DC1|SRC|DUE_SOON",
            "34DC02|EXHAUST|VALID");
    assertThat(report.get("expired").asInt()).isEqualTo(1);
    assertThat(report.get("dueSoon").asInt()).isEqualTo(3);
    assertThat(report.get("total").asInt()).isEqualTo(5);
    JsonNode first = report.get("rows").get(0);
    assertThat(first.get("daysLeft").asInt()).isEqualTo(-5);
    assertThat(first.get("number").asText()).isEqualTo("=CMD()");
    assertThat(first.get("docTypeName").asText()).isEqualTo("Muayene");

    // Süzgeçler.
    assertThat(call(s, null, Map.of("subjectType", "DRIVER")).get("rows")).hasSize(2);
    assertThat(call(s, null, Map.of("subjectType", "VEHICLE")).get("rows")).hasSize(3);
    assertThat(call(s, null, Map.of("from", TODAY.toString())).get("rows")).hasSize(4);
    assertThat(call(s, null, Map.of("to", TODAY.plusDays(300).toString())).get("rows")).hasSize(6);
    assertThat(call(s, null, Map.of("branchId", s.w().a2())).get("rows")).hasSize(1);
    assertThat(call(s, null, Map.of("search", "kasko")).get("rows")).hasSize(1);
    assertThat(call(s, null, Map.of("search", "34dc02")).get("rows")).hasSize(1);
    expect(
        send(s.w().t(), null, get(URL).param("from", "2030-01-01").param("to", "2029-01-01")),
        400,
        "PERIOD_INVALID");
  }

  @Test
  void disaAktarimTumSatirlarVeFormulKacisi() throws Exception {
    Seed s = seed("dc2");
    Map<String, Object> widen = Map.of("from", TODAY.minusDays(500).toString());
    byte[] xlsx = export(s, null, "xlsx", widen);
    try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
      Sheet sheet = book.getSheetAt(0);
      // Başlık satırı 3; güncel belgeler 5 satır (eski muayene yenilenmiş, listede yok).
      assertThat(sheet.getLastRowNum() - 3).isEqualTo(5);
    }
    String csv =
        new String(export(s, null, "csv", Map.of("search", "CMD")), StandardCharsets.UTF_8);
    assertThat(csv).contains("'=CMD()");
    assertThat(csv.split("\r\n")).hasSize(2);
    String all = new String(export(s, null, "csv", widen), StandardCharsets.UTF_8);
    assertThat(all.split("\r\n")).hasSize(6);
    assertThat(all).contains("Muayene");
    byte[] pdf = export(s, null, "pdf", Map.of());
    assertThat(new String(pdf, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
    expect(
        send(s.w().t(), null, get(URL + "/export").param("format", "doc")),
        400,
        "EXPORT_FORMAT_INVALID");
  }

  @Test
  void izinVeIsYeriKapsami() throws Exception {
    Seed s = seed("dc3");
    String noFleet = roleUser(s.w(), List.of("REPORT_VIEW"), null);
    send(s.w().t(), noFleet, get(URL)).andExpect(status().isForbidden());
    send(s.w().t(), noFleet, get(URL + "/export").param("format", "csv"))
        .andExpect(status().isForbidden());
    String noReport = roleUser(s.w(), List.of("FLEET_VIEW"), null);
    send(s.w().t(), noReport, get(URL)).andExpect(status().isForbidden());

    String limited =
        roleUser(s.w(), List.of("REPORT_VIEW", "FLEET_VIEW", "BRANCH_VIEW"), s.w().a1());
    JsonNode seen = call(s, limited, Map.of());
    // A2'deki araç (egzoz) görünmez.
    assertThat(seen.get("rows")).hasSize(4);
    seen.get("rows")
        .forEach(r -> assertThat(r.get("subjectLabel").asText()).isNotEqualTo("34DC02"));
    send(s.w().t(), limited, get(URL).param("branchId", s.w().a2()))
        .andExpect(status().isForbidden());
    assertThat(new String(export(s, limited, "csv", Map.of()), StandardCharsets.UTF_8))
        .doesNotContain("34DC02");
  }

  @Test
  void includeEmptyBelgesizAracVeKapsam() throws Exception {
    Seed s = seed("dc4");
    String v3 = vehicle(s.w(), "34DC03");
    String v4 = vehicle(s.w(), "34DC04");
    String v5 = vehicle(s.w(), "34DC05");
    for (String id : List.of(v3, v4)) {
      jdbc.update(
          "update \"%s\".vehicle set branch_id = ?::uuid where id = ?::uuid"
              .formatted(s.w().schema()),
          s.w().a1(),
          id);
    }
    jdbc.update(
        "update \"%s\".vehicle set branch_id = ?::uuid where id = ?::uuid"
            .formatted(s.w().schema()),
        s.w().a2(),
        v5);
    // v4 yalnız süresiz ruhsat taşır: takvimde satırı yok, yine de "belgesiz" listelenir.
    compliance(s.w(), "VEHICLE", v4, "LICENSE", LocalDate.of(9999, 12, 31), "R-4");

    JsonNode off = call(s, null, Map.of("subjectType", "VEHICLE"));
    assertThat(off.get("emptySubjects")).isEmpty();

    JsonNode on = call(s, null, Map.of("subjectType", "VEHICLE", "includeEmpty", "true"));
    List<String> labels = new ArrayList<>();
    on.get("emptySubjects").forEach(r -> labels.add(r.get("label").asText()));
    assertThat(labels).containsExactly("34DC03", "34DC04", "34DC05");
    assertThat(on.get("rows")).hasSize(3);
    assertThat(on.get("emptySubjects").get(0).get("subjectType").asText()).isEqualTo("VEHICLE");

    // Arama emptySubjects'i de süzer; sürücü türü araçları getirmez.
    JsonNode searched =
        call(s, null, Map.of("subjectType", "VEHICLE", "includeEmpty", "true", "search", "dc03"));
    assertThat(searched.get("emptySubjects")).hasSize(1);
    JsonNode drivers = call(s, null, Map.of("subjectType", "DRIVER", "includeEmpty", "true"));
    assertThat(drivers.get("emptySubjects")).isEmpty();

    // İş yeri kapsamı: A1 kullanıcısı A2'deki belgesiz aracı görmez.
    String limited =
        roleUser(s.w(), List.of("REPORT_VIEW", "FLEET_VIEW", "BRANCH_VIEW"), s.w().a1());
    JsonNode seen = call(s, limited, Map.of("subjectType", "VEHICLE", "includeEmpty", "true"));
    List<String> seenLabels = new ArrayList<>();
    seen.get("emptySubjects").forEach(r -> seenLabels.add(r.get("label").asText()));
    assertThat(seenLabels).containsExactly("34DC03", "34DC04");
  }

  /**
   * P13-B2: çizelgedeki "yalnız sorunlular" (süresi geçmiş/yaklaşan belge ya da zorunlu belgesi
   * eksik araç) ekran ve dışa aktarımda aynı; dışa aktarım includeEmpty ile eksik zorunlu belgeleri
   * "Yok", belgesiz ve zorunlusu olmayan aracı "Belge yok" satırıyla verir.
   */
  @Test
  void yalnizSorunlularVeBelgesizlerEkranVeDisaAktarimdaAyni() throws Exception {
    Seed s = seed("dc5");
    String v3 = vehicle(s.w(), "34DC03");
    vehicle(s.w(), "34DC04");
    // v3 zorunlu belgelerin (varsayılan muayene + trafik sigortası) ikisi de geçerli: sorunsuz.
    compliance(s.w(), "VEHICLE", v3, "INSPECTION", TODAY.plusDays(100), "M-3");
    compliance(s.w(), "VEHICLE", v3, "TRAFFIC_INSURANCE", TODAY.plusDays(120), "T-3");
    Map<String, Object> matrix = new HashMap<>();
    matrix.put("subjectType", "VEHICLE");
    matrix.put("to", TODAY.plusDays(3650).toString());
    matrix.put("includeEmpty", "true");

    JsonNode all = call(s, null, matrix);
    assertThat(labels(all.get("rows"), "subjectLabel")).contains("34DC03");
    Map<String, Object> issues = new HashMap<>(matrix);
    issues.put("onlyIssues", "true");
    JsonNode only = call(s, null, issues);
    // v1 süresi geçmiş/yaklaşan, v2 zorunluları eksik, v4 hiç belgesiz (zorunlular eksik).
    assertThat(labels(only.get("rows"), "subjectLabel"))
        .containsExactlyInAnyOrder("34DC01", "34DC01", "34DC01", "34DC02");
    assertThat(labels(only.get("emptySubjects"), "label")).containsExactly("34DC04");
    assertThat(only.get("total").asInt()).isEqualTo(4);
    assertThat(only.get("expired").asInt()).isEqualTo(1);
    assertThat(only.get("dueSoon").asInt()).isEqualTo(1);

    String csv = new String(export(s, null, "csv", issues), StandardCharsets.UTF_8);
    List<String> lines = List.of(csv.split("\r\n"));
    // Başlık + v1 üç belge + v2 egzoz + v2/v4 için ikişer "Yok" satırı.
    assertThat(lines).hasSize(1 + 3 + 1 + 4);
    assertThat(csv).doesNotContain("34DC03");
    assertThat(lines.stream().filter(l -> l.contains("34DC04") && l.contains("Yok"))).hasSize(2);
    assertThat(lines.stream().filter(l -> l.contains("34DC02") && l.contains("Muayene")))
        .singleElement()
        .satisfies(l -> assertThat(l).contains("Yok"));
    // includeEmpty olmadan dışa aktarım eskisi gibi yalnız belge satırları.
    Map<String, Object> plain = new HashMap<>(matrix);
    plain.remove("includeEmpty");
    String rowsOnly = new String(export(s, null, "csv", plain), StandardCharsets.UTF_8);
    assertThat(rowsOnly.split("\r\n")).hasSize(1 + 3 + 1 + 2);
    assertThat(rowsOnly).doesNotContain("Yok");

    // Zorunlu araç belgesi yoksa belgesiz araç sorunlu değildir; dışa aktarımda "Belge yok".
    sendJson(
            s.w().t(),
            null,
            put("/api/v1/fleet/settings"),
            Map.of("requiredVehicleDocuments", List.of(), "reminderDays", 30))
        .andExpect(status().isOk());
    assertThat(call(s, null, issues).get("emptySubjects")).isEmpty();
    assertThat(labels(call(s, null, issues).get("rows"), "subjectLabel")).containsOnly("34DC01");
    String empty = new String(export(s, null, "csv", matrix), StandardCharsets.UTF_8);
    assertThat(List.of(empty.split("\r\n")))
        .filteredOn(l -> l.contains("34DC04"))
        .singleElement()
        .satisfies(l -> assertThat(l).contains("Belge yok"));
  }

  // --- yardımcılar

  private static List<String> labels(JsonNode array, String field) {
    List<String> result = new ArrayList<>();
    array.forEach(node -> result.add(node.get(field).asText()));
    return result;
  }

  private JsonNode call(Seed s, String token, Map<String, Object> params) throws Exception {
    var request = get(URL);
    params.forEach((k, v) -> request.param(k, v.toString()));
    return body(send(s.w().t(), token, request).andExpect(status().isOk()));
  }

  private byte[] export(Seed s, String token, String format, Map<String, Object> params)
      throws Exception {
    var request = get(URL + "/export").param("format", format);
    params.forEach((k, v) -> request.param(k, v.toString()));
    return send(s.w().t(), token, request)
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsByteArray();
  }

  private void compliance(
      World w, String subject, String id, String type, LocalDate expires, String number) {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("subject_type", subject);
    values.put("subject_id", java.util.UUID.fromString(id));
    values.put("doc_type", type);
    values.put("number", number);
    values.put("expires_on", expires);
    values.put("deleted", false);
    insert(w, "compliance_document", values);
  }

  private String driver(World w, String code, String branch) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("code", code);
    body.put("fullName", "Sürücü " + code);
    body.put("status", "ACTIVE");
    body.put("branchId", branch);
    return id(sendJson(w.t(), null, post("/api/v1/fleet/drivers"), body));
  }

  private String roleUser(World w, List<String> permissions, String branch) throws Exception {
    String code = "R" + System.nanoTime();
    String role =
        id(
            sendJson(
                w.t(),
                null,
                post("/api/v1/identity/roles"),
                Map.of(
                    "code",
                    code,
                    "name",
                    "Rol " + code,
                    "priority",
                    5,
                    "landingPath",
                    "/operations",
                    "permissions",
                    permissions)));
    String email = code.toLowerCase() + "@" + w.t() + ".test";
    sendJson(
            w.t(),
            null,
            post("/api/v1/identity/users"),
            Map.of("email", email, "fullName", "Rapor", "roleIds", List.of(role)))
        .andExpect(status().isCreated());
    String token = acceptInviteAndLogin(w.t(), email);
    if (branch != null) {
      String userId = null;
      for (JsonNode user :
          body(send(w.t(), null, get("/api/v1/identity/users").param("size", "100")))
              .get("content")) {
        if (email.equals(user.get("email").asText())) {
          userId = user.get("id").asText();
        }
      }
      Map<String, Object> scope = new HashMap<>();
      scope.put("scope", "LIMITED");
      scope.put("branchIds", List.of(branch));
      scope.put("defaultBranchId", branch);
      sendJson(w.t(), null, put("/api/v1/identity/users/" + userId + "/branch-scope"), scope)
          .andExpect(status().isOk());
    }
    return token;
  }
}
