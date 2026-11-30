package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * P11-B3 istihdam dönemi (9.13): aynı şirkette çakışan dönem 422, farklı şirkette eşzamanlı dönem
 * serbest, çıkış nedeni yalnız bitişli dönemde, yetkisiz 403, LIMITED kapsam.
 */
class PersonnelEmploymentIT extends DriverAdvanceSupport {

  private static final String PERSONNEL = "/api/v1/personnel";

  @Test
  void overlapRuleAppliesPerCompanyOnly() throws Exception {
    World w = world("emp1");
    String person = office(w, "Dönemli Kişi", w.branch());
    String otherCompanyBranch = otherCompanyBranch(w);
    LocalDate jan = TODAY.minusMonths(10).withDayOfMonth(1);
    LocalDate jun = TODAY.minusMonths(4).withDayOfMonth(1);

    JsonNode first =
        body(
            owner(
                    w.t(),
                    post(PERSONNEL + "/" + person + "/employments"),
                    period(w.branch(), "Operasyon", jan, jun.minusDays(1), "Sözleşme bitti"))
                .andExpect(status().isCreated()));
    assertThat(first.get("companyId").asText()).isNotBlank();
    assertThat(first.get("department").asText()).isEqualTo("Operasyon");
    assertThat(first.get("exitReason").asText()).isEqualTo("Sözleşme bitti");

    // Aynı şirkette çakışan dönem 422.
    owner(
            w.t(),
            post(PERSONNEL + "/" + person + "/employments"),
            period(w.branch(), "Muhasebe", jun.minusMonths(1), null, null))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("EMPLOYMENT_OVERLAP"));
    // Bitişik (ertesi gün) dönem serbest; açık uçlu.
    String second =
        id(
            owner(
                w.t(),
                post(PERSONNEL + "/" + person + "/employments"),
                period(w.branch(), "Muhasebe", jun, null, null)));
    // Açık uçlu dönem varken yeni açık uçlu dönem çakışır.
    owner(
            w.t(),
            post(PERSONNEL + "/" + person + "/employments"),
            period(w.branch(), "Depo", TODAY, null, null))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("EMPLOYMENT_OVERLAP"));
    // Farklı şirkette eşzamanlı dönem serbest.
    JsonNode concurrent =
        body(
            owner(
                    w.t(),
                    post(PERSONNEL + "/" + person + "/employments"),
                    period(otherCompanyBranch, "Satış", jun, null, null))
                .andExpect(status().isCreated()));
    assertThat(concurrent.get("companyId").asText()).isNotEqualTo(first.get("companyId").asText());

    // Güncelleme: kendisiyle çakışmaz; kapatma + çıkış nedeni.
    owner(
            w.t(),
            put(PERSONNEL + "/employments/" + second),
            period(w.branch(), "Muhasebe", jun, TODAY, "İstifa"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.exitReason").value("İstifa"));
    // Önceki dönemle kesişecek şekilde uzatma çakışır.
    owner(
            w.t(),
            put(PERSONNEL + "/employments/" + second),
            period(w.branch(), "Muhasebe", jun.minusMonths(2), TODAY, null))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("EMPLOYMENT_OVERLAP"));

    // Doğrulama.
    owner(
            w.t(),
            post(PERSONNEL + "/" + person + "/employments"),
            period(w.branch(), "X", TODAY, TODAY.minusDays(1), null))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("EMPLOYMENT_RANGE_INVALID"));
    owner(
            w.t(),
            post(PERSONNEL + "/" + person + "/employments"),
            period(otherCompanyBranch, "X", TODAY.plusYears(2), null, "Neden"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("EMPLOYMENT_EXIT_REASON_WITHOUT_END"));
    Map<String, Object> noStart = period(w.branch(), "X", TODAY, null, null);
    noStart.remove("startDate");
    owner(w.t(), post(PERSONNEL + "/" + person + "/employments"), noStart)
        .andExpect(status().isBadRequest());
    owner(
            w.t(),
            post(PERSONNEL + "/" + UUID.randomUUID() + "/employments"),
            period(w.branch(), "X", TODAY, null, null))
        .andExpect(status().isNotFound());
    owner(
            w.t(),
            put(PERSONNEL + "/employments/" + UUID.randomUUID()),
            period(w.branch(), "X", TODAY, null, null))
        .andExpect(status().isNotFound());

    // Liste: başlangıç sırası.
    JsonNode list =
        body(
            owner(w.t(), get(PERSONNEL + "/" + person + "/employments"), null)
                .andExpect(status().isOk()));
    assertThat(list).hasSize(3);
    assertThat(list.get(0).get("startDate").asText()).isEqualTo(jan.toString());
  }

  @Test
  void permissionsAndBranchScopeAreEnforced() throws Exception {
    World w = world("emp2");
    String far = newBranch(w.t(), "UZAK");
    String near = office(w, "Yakın", w.branch());
    String farPerson = office(w, "Uzak", far);
    owner(
            w.t(),
            post(PERSONNEL + "/" + farPerson + "/employments"),
            period(far, "Depo", TODAY.minusMonths(1), null, null))
        .andExpect(status().isCreated());

    String viewer = userWith(w.t(), "gorur", Set.of("PERSONNEL_VIEW"));
    as(w.t(), viewer, get(PERSONNEL + "/" + near + "/employments"), null)
        .andExpect(status().isOk());
    as(
            w.t(),
            viewer,
            post(PERSONNEL + "/" + near + "/employments"),
            period(w.branch(), "X", TODAY, null, null))
        .andExpect(status().isForbidden());
    String none = userWith(w.t(), "yetkisiz", Set.of("FLEET_VIEW"));
    as(w.t(), none, get(PERSONNEL + "/" + near + "/employments"), null)
        .andExpect(status().isForbidden());

    String limited = limitedUser(w, Set.of("PERSONNEL_VIEW", "PERSONNEL_EDIT"));
    as(w.t(), limited, get(PERSONNEL + "/" + farPerson + "/employments"), null)
        .andExpect(status().isForbidden());
    as(
            w.t(),
            limited,
            post(PERSONNEL + "/" + near + "/employments"),
            period(far, "X", TODAY, null, null))
        .andExpect(status().isForbidden());
    as(
            w.t(),
            limited,
            post(PERSONNEL + "/" + near + "/employments"),
            period(w.branch(), "X", TODAY, null, null))
        .andExpect(status().isCreated());
  }

  // --- yardımcılar

  static Map<String, Object> period(
      String branch, String department, LocalDate start, LocalDate end, String reason) {
    Map<String, Object> body = new HashMap<>();
    body.put("branchId", branch);
    body.put("department", department);
    body.put("startDate", start.toString());
    if (end != null) {
      body.put("endDate", end.toString());
    }
    if (reason != null) {
      body.put("exitReason", reason);
    }
    return body;
  }

  private String office(World w, String name, String branch) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("fullName", name);
    body.put("position", "Muhasebe");
    body.put("branchId", branch);
    return id(owner(w.t(), post(PERSONNEL), body));
  }

  /** İkinci tüzel kişi + onun iş yeri. */
  private String otherCompanyBranch(World w) throws Exception {
    Map<String, Object> company = new HashMap<>();
    company.put("code", "SIR2");
    company.put("title", "Beta Lojistik AS");
    company.put("shortName", "Beta");
    company.put("taxIdType", "VKN");
    String companyId = id(owner(w.t(), post("/api/v1/organization/companies"), company));
    return id(
        owner(
            w.t(),
            post("/api/v1/organization/branches"),
            Map.of("code", "B2", "name", "Beta Merkez", "companyId", companyId)));
  }

  private String limitedUser(World w, Set<String> permissions) throws Exception {
    userWith(w.t(), "sinirli", permissions);
    String userId = null;
    for (JsonNode u :
        body(owner(w.t(), get("/api/v1/identity/users").param("size", "100"), null))
            .get("content")) {
      if (u.get("email").asText().startsWith("sinirli@")) {
        userId = u.get("id").asText();
      }
    }
    owner(
            w.t(),
            put("/api/v1/identity/users/" + userId + "/branch-scope"),
            Map.of(
                "scope",
                "LIMITED",
                "branchIds",
                List.of(w.branch()),
                "defaultBranchId",
                w.branch()))
        .andExpect(status().isOk());
    return login(w.t(), "sinirli@" + w.t() + ".test", PASSWORD, null).get("accessToken").asText();
  }
}
