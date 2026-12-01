package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.ece.blackrose.ThreadStatementCounter;
import org.ece.blackrose.notification.DailyDigestMailer;
import org.ece.blackrose.tenant.TenantContext;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Paket 15 K4 uyarı merkezi: seviyeler (eksik, gecikmiş, kritik, yaklaşan), dorse kümesi, kritik
 * eşik ayarı, özet ve facet, "soruna göre" liste sıralaması, iş yeri kapsamı, yetki, sabit sorgu
 * sayısı ve günlük özetle aynı kalemler.
 */
class AlertIT extends DriverAdvanceSupport {

  private static final String ALERTS = "/api/v1/alerts";
  private static final String FLEET = "/api/v1/fleet";

  @Autowired DailyDigestMailer digest;
  @Autowired TenantRepository tenants;

  @Test
  void seviyelerDorseKumesiKritikEsikOzetVeFacet() throws Exception {
    World w = world("alr1");
    settings(
        w,
        Map.of("requiredVehicleDocuments", List.of("INSPECTION", "TRAFFIC_INSURANCE", "EXHAUST")));
    String truck = rawVehicle(w, "34AL01", "TRUCK", "ACTIVE", null);
    document(w, "VEHICLE", truck, "INSPECTION", TODAY.minusDays(2));
    document(w, "VEHICLE", truck, "TRAFFIC_INSURANCE", TODAY.plusDays(3));
    document(w, "VEHICLE", truck, "EXHAUST", TODAY.plusDays(20));
    // Dorse kendi kümesine bakar: egzoz yok ama zorunlu değil; CMR yok ve zorunlu.
    String trailer = rawVehicle(w, "34AL02", "TRAILER", "ACTIVE", null);
    document(w, "VEHICLE", trailer, "INSPECTION", FAR);
    document(w, "VEHICLE", trailer, "KASKO", FAR);
    // Hizmet dışı araç uyarı üretmez.
    String passive = rawVehicle(w, "34AL03", "TRUCK", "OUT_OF_SERVICE", null);
    document(w, "VEHICLE", passive, "INSPECTION", TODAY.minusDays(9));

    JsonNode list = alerts(w, get(ALERTS));
    JsonNode groups = list.get("groups");
    assertThat(subjects(list, "subjectName")).containsExactly("34AL02", "34AL01");
    assertThat(list.get("itemCount").asInt()).isEqualTo(4);
    JsonNode trailerGroup = groups.get(0);
    assertThat(trailerGroup.get("subjectType").asText()).isEqualTo("TRAILER");
    assertThat(trailerGroup.get("worstSeverity").asText()).isEqualTo("MISSING");
    assertThat(trailerGroup.get("items").findValuesAsText("code")).containsExactly("CMR_INSURANCE");
    JsonNode truckGroup = groups.get(1);
    assertThat(truckGroup.get("subjectType").asText()).isEqualTo("VEHICLE");
    assertThat(truckGroup.get("items").findValuesAsText("severity"))
        .containsExactly("OVERDUE", "CRITICAL", "UPCOMING");
    JsonNode overdue = truckGroup.get("items").get(0);
    assertThat(overdue.get("key").asText()).isEqualTo("VEHICLE_DOCUMENT:" + truck + ":INSPECTION");
    assertThat(overdue.get("category").asText()).isEqualTo("VEHICLE_DOCUMENT");
    assertThat(overdue.get("daysLeft").asInt()).isEqualTo(-2);
    assertThat(overdue.get("dueDate").asText()).isEqualTo(TODAY.minusDays(2).toString());
    assertThat(overdue.hasNonNull("branchId")).isFalse();

    JsonNode summary = alerts(w, get(ALERTS + "/summary"));
    assertThat(summary.get("overdue").asLong()).isEqualTo(1);
    assertThat(summary.get("critical").asLong()).isEqualTo(1);
    assertThat(summary.get("missing").asLong()).isEqualTo(1);
    assertThat(summary.get("upcoming").asLong()).isEqualTo(1);
    // Yaklaşan rozet sayısına girmez.
    assertThat(summary.get("badgeCount").asLong()).isEqualTo(2);

    // Süzgeçler.
    assertThat(alerts(w, get(ALERTS).param("severity", "MISSING")).get("groups").size())
        .isEqualTo(1);
    assertThat(
            alerts(w, get(ALERTS).param("subjectType", "VEHICLE").param("q", "al01"))
                .get("itemCount")
                .asInt())
        .isEqualTo(3);
    assertThat(alerts(w, get(ALERTS).param("q", "yok")).get("groups").size()).isZero();
    assertThat(alerts(w, get(ALERTS).param("category", "MAINTENANCE")).get("itemCount").asInt())
        .isZero();

    // Facet: kendi alanı hariç süzgeçlerle sayılır.
    Map<String, Map<String, Long>> facets =
        facets(alerts(w, get(ALERTS + "/facets").param("severity", "OVERDUE")));
    assertThat(facets.get("severity"))
        .containsEntry("MISSING", 1L)
        .containsEntry("OVERDUE", 1L)
        .containsEntry("CRITICAL", 1L)
        .containsEntry("UPCOMING", 1L);
    assertThat(facets.get("category")).isEqualTo(Map.of("VEHICLE_DOCUMENT", 1L));
    assertThat(facets.get("subjectType")).isEqualTo(Map.of("VEHICLE", 1L));
    assertThat(facets.get("branch")).isEmpty();

    // Kritik eşik ayarı değişince seviye değişir.
    settings(w, Map.of("criticalDays", 25));
    summary = alerts(w, get(ALERTS + "/summary"));
    assertThat(summary.get("critical").asLong()).isEqualTo(2);
    assertThat(summary.get("upcoming").asLong()).isZero();
    assertThat(summary.get("badgeCount").asLong()).isEqualTo(3);

    // Eski hatırlatma ucu aynı kaynaktan, eski biçimde (eksik belge yok, gecikmiş önce).
    JsonNode reminders = alerts(w, get(FLEET + "/reminders"));
    assertThat(reminders.findValuesAsText("docType"))
        .containsExactly("INSPECTION", "TRAFFIC_INSURANCE", "EXHAUST");
    assertThat(reminders.get(0).get("overdue").asBoolean()).isTrue();
    assertThat(reminders.get(0).get("subjectType").asText()).isEqualTo("VEHICLE");
    assertThat(alerts(w, get(FLEET + "/reminders").param("days", "5")).size()).isEqualTo(2);
  }

  @Test
  void soruneGoreSiralamaUcuncuSayfadakiniBasaAlirVeSorguSayisiSabit() throws Exception {
    World w = world("alr2");
    dropSeededPersonnelTypes(w);
    Map<String, String> plates = new HashMap<>();
    for (int i = 1; i <= 22; i++) {
      String plate = "34SR%02d".formatted(i);
      plates.put(plate, vehicle(w, plate));
    }
    document(w, "VEHICLE", plates.get("34SR22"), "KASKO", TODAY.minusDays(1));
    document(w, "VEHICLE", plates.get("34SR20"), "KASKO", TODAY.plusDays(15));

    JsonNode third =
        alerts(
            w,
            get(FLEET + "/vehicles").param("size", "10").param("page", "2").param("sort", "plate"));
    assertThat(third.get("content").findValuesAsText("plate")).contains("34SR22");

    JsonNode first = alerts(w, get(FLEET + "/vehicles").param("size", "10").param("sort", "issue"));
    assertThat(first.get("totalElements").asInt()).isEqualTo(22);
    JsonNode rows = first.get("content");
    assertThat(rows.get(0).get("plate").asText()).isEqualTo("34SR22");
    assertThat(rows.get(0).get("worstSeverity").asText()).isEqualTo("OVERDUE");
    assertThat(rows.get(0).get("alertCount").asInt()).isEqualTo(1);
    assertThat(rows.get(1).get("plate").asText()).isEqualTo("34SR20");
    assertThat(rows.get(1).get("worstSeverity").asText()).isEqualTo("UPCOMING");
    assertThat(rows.get(2).get("plate").asText()).isEqualTo("34SR01");
    assertThat(rows.get(2).hasNonNull("worstSeverity")).isFalse();
    assertThat(rows.get(2).get("alertCount").asInt()).isZero();
    JsonNode second =
        alerts(
            w,
            get(FLEET + "/vehicles").param("size", "10").param("page", "1").param("sort", "issue"));
    assertThat(second.get("content").get(0).get("plate").asText()).isEqualTo("34SR09");
    // Satır rozeti varsayılan sıralamada da dolu.
    JsonNode plain = alerts(w, get(FLEET + "/vehicles").param("size", "30"));
    for (JsonNode row : plain.get("content")) {
      assertThat(row.get("alertCount").asInt())
          .isEqualTo(Set.of("34SR22", "34SR20").contains(row.get("plate").asText()) ? 1 : 0);
    }

    // Sürücü listesi: belgesiz sürücü (3 eksik) üçüncü sayfadan başa gelir.
    driverRecord(w.t(), "S01", w.branch());
    driverRecord(w.t(), "S02", w.branch());
    String missing = rawDriver(w, "S03", w.branch());
    JsonNode drivers = alerts(w, get(FLEET + "/drivers").param("size", "1").param("sort", "issue"));
    JsonNode top = drivers.get("content").get(0);
    assertThat(top.get("id").asText()).isEqualTo(missing);
    assertThat(top.get("worstSeverity").asText()).isEqualTo("MISSING");
    assertThat(top.get("alertCount").asInt()).isEqualTo(3);
    assertThat(drivers.get("totalElements").asInt()).isEqualTo(3);
    JsonNode byName = alerts(w, get(FLEET + "/drivers").param("size", "1").param("page", "2"));
    assertThat(byName.get("content").get(0).get("id").asText()).isEqualTo(missing);
    assertThat(alerts(w, get(FLEET + "/drivers/" + missing)).get("alertCount").asInt())
        .isEqualTo(3);

    // Sorgu sayısı araç sayısından bağımsız (plan sınırı 25 araç).
    long before = statements(w, get(ALERTS));
    long listBefore = statements(w, get(FLEET + "/vehicles").param("sort", "issue"));
    for (int i = 23; i <= 25; i++) {
      String id = rawVehicle(w, "34SR%02d".formatted(i), "TRUCK", "ACTIVE", null);
      document(w, "VEHICLE", id, "INSPECTION", TODAY.minusDays(i));
    }
    assertThat(statements(w, get(ALERTS))).isEqualTo(before);
    assertThat(statements(w, get(FLEET + "/vehicles").param("sort", "issue")))
        .isEqualTo(listBefore);
  }

  @Test
  void isYeriKapsamiVeYetki() throws Exception {
    World w = world("alr3");
    String other = newBranch(w.t(), "B2");
    String mine = rawVehicle(w, "34KP01", "TRUCK", "ACTIVE", w.branch());
    String theirs = rawVehicle(w, "34KP02", "TRUCK", "ACTIVE", other);
    document(w, "VEHICLE", mine, "INSPECTION", TODAY.minusDays(1));
    document(w, "VEHICLE", theirs, "INSPECTION", TODAY.minusDays(1));

    JsonNode all = alerts(w, get(ALERTS));
    assertThat(subjects(all, "subjectId")).contains(mine, theirs);
    Map<String, Map<String, Long>> facets = facets(alerts(w, get(ALERTS + "/facets")));
    assertThat(facets.get("branch")).containsKeys(w.branch(), other);
    assertThat(subjects(alerts(w, get(ALERTS).param("branchId", other)), "subjectId"))
        .containsExactly(theirs);

    String limited = limitedUser(w, "alrlim", Set.of("FLEET_VIEW"));
    JsonNode scoped = body(as(w.t(), limited, get(ALERTS), null).andExpect(status().isOk()));
    assertThat(subjects(scoped, "subjectId")).contains(mine).doesNotContain(theirs);
    JsonNode scopedSummary =
        body(as(w.t(), limited, get(ALERTS + "/summary"), null).andExpect(status().isOk()));
    assertThat(scopedSummary.get("overdue").asLong())
        .isEqualTo(alerts(w, get(ALERTS + "/summary")).get("overdue").asLong() - 1);
    JsonNode scopedFacets =
        body(as(w.t(), limited, get(ALERTS + "/facets"), null).andExpect(status().isOk()));
    assertThat(facets(scopedFacets).get("branch")).doesNotContainKey(other);
    JsonNode scopedVehicles =
        body(
            as(w.t(), limited, get(FLEET + "/vehicles").param("sort", "issue"), null)
                .andExpect(status().isOk()));
    assertThat(scopedVehicles.get("content").findValuesAsText("id")).doesNotContain(theirs);

    String outsider = userWith(w.t(), "alrout", Set.of("SHIPMENT_VIEW"));
    for (String path : List.of(ALERTS, ALERTS + "/facets", ALERTS + "/summary")) {
      as(w.t(), outsider, get(path), null).andExpect(status().isForbidden());
    }
    // Geçersiz süzgeç değeri 400.
    owner(w.t(), get(ALERTS).param("severity", "NOPE"), null).andExpect(status().isBadRequest());
  }

  @Test
  void gunlukOzetUyariMerkeziyleAyniKalemleriIcerir() throws Exception {
    World w = world("alr4");
    dropSeededPersonnelTypes(w);
    String truck = vehicle(w, "34DG01");
    document(w, "VEHICLE", truck, "KASKO", TODAY.minusDays(1));
    // Bakım planı: tarih (10 gün, yaklaşan) ve km (500 km, kritik).
    Map<String, Object> plan = new HashMap<>();
    plan.put("kind", "MAINTENANCE");
    plan.put("date", TODAY.toString());
    plan.put("branchId", w.branch());
    plan.put("money", money("100"));
    plan.put("fundAccountId", w.cash());
    plan.put("odometerKm", "99500");
    plan.put("nextDueKm", "100000");
    plan.put("nextDueDate", TODAY.plusDays(10).toString());
    owner(w.t(), post(FLEET + "/vehicles/" + truck + "/expenses"), plan)
        .andExpect(status().isCreated());
    // MTV belge üretmez; poliçe uyarısı olarak gelir.
    Map<String, Object> mtv = new HashMap<>();
    mtv.put("type", "MTV");
    mtv.put("startDate", TODAY.minusDays(300).toString());
    mtv.put("endDate", TODAY.plusDays(5).toString());
    mtv.put("paymentDate", TODAY.toString());
    mtv.put("branchId", w.branch());
    mtv.put("fundAccountId", w.cash());
    mtv.put("money", money("730"));
    owner(w.t(), post(FLEET + "/vehicles/" + truck + "/policies"), mtv)
        .andExpect(status().isCreated());
    // Personel belge tipi: süreli belge kritik, belgesiz zorunlu tip eksik (e-postaya girmez).
    String driver = driverRecord(w.t(), "S1", w.branch());
    String hygiene = personnelType(w, "HIJYEN", "Hijyen belgesi");
    personnelType(w, "ISG", "İş güvenliği eğitimi");
    owner(
            w.t(),
            post(FLEET + "/drivers/" + driver + "/personnel-documents"),
            Map.of("documentTypeId", hygiene, "expiresOn", TODAY.plusDays(4).toString()))
        .andExpect(status().isCreated());
    // Süreli demirbaş kalemi.
    Map<String, Object> asset = new HashMap<>();
    asset.put("name", "Yangın tüpü");
    asset.put("category", "Ekipman");
    asset.put("quantity", 2);
    asset.put("branchId", w.branch());
    asset.put("endDate", TODAY.plusDays(6).toString());
    owner(w.t(), post(FLEET + "/assets"), asset).andExpect(status().isCreated());

    JsonNode list = alerts(w, get(ALERTS));
    List<String> keys = new ArrayList<>();
    Set<String> categories = new HashSet<>();
    for (JsonNode group : list.get("groups")) {
      for (JsonNode item : group.get("items")) {
        keys.add(item.get("severity").asText() + ":" + item.get("code").asText());
        categories.add(item.get("category").asText());
      }
    }
    assertThat(keys)
        .containsExactlyInAnyOrder(
            "OVERDUE:KASKO",
            "UPCOMING:MAINTENANCE_DATE",
            "CRITICAL:MAINTENANCE_KM",
            "CRITICAL:MTV",
            "CRITICAL:HIJYEN",
            "MISSING:ISG",
            "CRITICAL:ASSET_END_DATE");
    assertThat(categories)
        .containsExactlyInAnyOrder(
            "VEHICLE_DOCUMENT", "MAINTENANCE", "POLICY", "PERSONNEL_DOCUMENT", "ASSET_ITEM");
    JsonNode km = find(list, "MAINTENANCE_KM");
    assertThat(km.get("dueKm").decimalValue()).isEqualByComparingTo("100000");
    assertThat(km.get("kmLeft").decimalValue()).isEqualByComparingTo("500");
    assertThat(km.hasNonNull("dueDate")).isFalse();
    assertThat(find(list, "HIJYEN").get("label").asText()).isEqualTo("Hijyen belgesi");
    assertThat(find(list, "HIJYEN").get("subjectType").asText()).isEqualTo("DRIVER");
    assertThat(find(list, "ASSET_END_DATE").get("subjectType").asText()).isEqualTo("ASSET");

    JsonNode reminders = alerts(w, get(FLEET + "/reminders"));
    assertThat(reminders.findValuesAsText("type"))
        .containsExactlyInAnyOrder("DOCUMENT", "MAINTENANCE_DATE", "MAINTENANCE_KM");
    for (JsonNode reminder : reminders) {
      if ("MAINTENANCE_KM".equals(reminder.get("type").asText())) {
        assertThat(reminder.get("currentKm").decimalValue()).isEqualByComparingTo("99500");
      }
    }

    int before = SENT_NOTICES.size();
    TenantContext.set(w.t(), tenants.findByCode(w.t()).orElseThrow().getSchemaName());
    try {
      assertThat(digest.sendForCurrentTenant(TODAY)).isPositive();
    } finally {
      TenantContext.clear();
    }
    Notice mail =
        SENT_NOTICES.subList(before, SENT_NOTICES.size()).stream()
            .filter(n -> n.email().equals(ownerEmail(w.t())))
            .reduce((a, b) -> b)
            .orElseThrow();
    assertThat(mail.subject())
        .contains("Filo hatırlatması: 5 kayıt, 1 tanesinin süresi geçti")
        .contains("1 demirbaş kaleminin tarihi yaklaşıyor");
    assertThat(mail.text())
        .contains(
            "34DG01 — Kasko, bitiş",
            "(SÜRESİ GEÇTİ)",
            "34DG01 — Bakım, tarih",
            "34DG01 — Bakım, 100000.0 km (şu an 99500.0 km)",
            "34DG01 — MTV, bitiş",
            "Sürücü S1 — Hijyen belgesi, bitiş",
            "Yangın tüpü — demirbaş, bitiş")
        .doesNotContain("İş güvenliği", "ISG");
  }

  // --- yardımcılar

  /** Grup düzeyindeki alan (öğelerdeki aynı adlı alanlar hariç). */
  private static List<String> subjects(JsonNode list, String field) {
    List<String> values = new ArrayList<>();
    list.get("groups").forEach(group -> values.add(group.get(field).asText()));
    return values;
  }

  /** Kiracıyla gelen zorunlu personel belge tipleri her sürücüye eksik üretmesin. */
  private void dropSeededPersonnelTypes(World w) throws Exception {
    for (JsonNode type :
        body(
            owner(w.t(), get(FLEET + "/personnel-document-types"), null)
                .andExpect(status().isOk()))) {
      owner(w.t(), delete(FLEET + "/personnel-document-types/" + type.get("id").asText()), null)
          .andExpect(status().isNoContent());
    }
  }

  private JsonNode alerts(World w, MockHttpServletRequestBuilder request) throws Exception {
    return body(owner(w.t(), request, null).andExpect(status().isOk()));
  }

  private long statements(World w, MockHttpServletRequestBuilder request) throws Exception {
    ThreadStatementCounter.start();
    owner(w.t(), request, null).andExpect(status().isOk());
    return ThreadStatementCounter.stop().total();
  }

  private static Map<String, Map<String, Long>> facets(JsonNode facets) {
    Map<String, Map<String, Long>> result = new HashMap<>();
    for (JsonNode facet : facets) {
      Map<String, Long> values = new HashMap<>();
      facet
          .get("values")
          .forEach(v -> values.put(v.get("value").asText(), v.get("count").asLong()));
      result.put(facet.get("field").asText(), values);
    }
    return result;
  }

  private static JsonNode find(JsonNode list, String code) {
    for (JsonNode group : list.get("groups")) {
      for (JsonNode item : group.get("items")) {
        if (code.equals(item.get("code").asText())) {
          return item;
        }
      }
    }
    throw new IllegalStateException("uyarı yok: " + code);
  }

  private void settings(World w, Map<String, Object> changes) throws Exception {
    Map<String, Object> body = new HashMap<>(changes);
    body.put("reminderDays", 30);
    owner(w.t(), put(FLEET + "/settings"), body).andExpect(status().isOk());
  }

  private String rawVehicle(World w, String plate, String kind, String state, String branch)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", kind);
    body.put("ownership", "OWNED");
    body.put("status", state);
    if (branch != null) {
      body.put("branchId", branch);
    }
    return id(owner(w.t(), post(FLEET + "/vehicles"), body));
  }

  private String rawDriver(World w, String code, String branch) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("code", code);
    body.put("fullName", "Sürücü " + code);
    body.put("status", "ACTIVE");
    body.put("branchId", branch);
    return id(owner(w.t(), post(FLEET + "/drivers"), body));
  }

  private void document(World w, String subject, String id, String type, LocalDate expires)
      throws Exception {
    owner(
            w.t(),
            post(FLEET + "/" + subject + "/" + id + "/documents"),
            Map.of("docType", type, "expiresOn", expires.toString()))
        .andExpect(status().isCreated());
  }

  private String personnelType(World w, String code, String name) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("code", code);
    body.put("name", name);
    body.put("hasExpiry", true);
    body.put("warningDays", 0);
    body.put("required", true);
    body.put("driverOnly", true);
    return id(owner(w.t(), post(FLEET + "/personnel-document-types"), body));
  }

  private String limitedUser(World w, String name, Set<String> permissions) throws Exception {
    Set<String> all = new HashSet<>(permissions);
    all.add("BRANCH_VIEW");
    String token = userWith(w.t(), name, all);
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
    scope.put("branchIds", List.of(w.branch()));
    scope.put("defaultBranchId", w.branch());
    owner(w.t(), put("/api/v1/identity/users/" + userId + "/branch-scope"), scope)
        .andExpect(status().isOk());
    return token;
  }
}
