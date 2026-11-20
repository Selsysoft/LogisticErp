package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** DA-2 2.7 (araç kısmı): araç listesi tür ve durum süzgeci; iş yeri kapsamı korunur. */
class FleetVehicleFilterIT extends AbstractIntegrationTest {

  private static final String VEHICLES = "/api/v1/fleet/vehicles";

  @Test
  void vehicleListFiltersByKindAndStatusWithinBranchScope() throws Exception {
    String t = "fvf-list";
    createTenant(t);
    String own = branch(t);
    String other = branch(t);
    vehicle(t, "34 FLT 01", "TRACTOR", "ACTIVE", own);
    vehicle(t, "34 FLT 02", "TRAILER", "ACTIVE", own);
    vehicle(t, "34 FLT 03", "TRAILER", "MAINTENANCE", own);
    vehicle(t, "34 FLT 04", "TRAILER", "ACTIVE", other);

    assertThat(plates(t, null, "kind=TRAILER")).containsExactly("34FLT02", "34FLT03", "34FLT04");
    assertThat(plates(t, null, "status=MAINTENANCE")).containsExactly("34FLT03");
    assertThat(plates(t, null, "kind=TRAILER&status=ACTIVE")).containsExactly("34FLT02", "34FLT04");
    assertThat(plates(t, null, "kind=TRAILER&search=03")).containsExactly("34FLT03");
    assertThat(plates(t, null, "")).hasSize(4);

    // LIMITED kullanıcı süzgeçle de başka iş yerinin aracını görmez.
    String limited = limitedUser(t, own);
    assertThat(plates(t, limited, "kind=TRAILER&status=ACTIVE")).containsExactly("34FLT02");

    // Geçersiz değer 400.
    send(t, null, get(VEHICLES + "?kind=SHIP")).andExpect(status().isBadRequest());
  }

  private List<String> plates(String t, String token, String query) throws Exception {
    JsonNode page =
        body(
            send(t, token, get(VEHICLES + "?sort=plate&size=50&" + query))
                .andExpect(status().isOk()));
    return page.get("content").findValuesAsText("plate");
  }

  private void vehicle(String t, String plate, String kind, String status, String branch)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", kind);
    body.put("ownership", "OWNED");
    body.put("status", status);
    body.put("branchId", branch);
    sendJson(t, null, post(VEHICLES), body).andExpect(status().isCreated());
  }

  private String branch(String t) throws Exception {
    return body(sendJson(
                t,
                null,
                post("/api/v1/organization/branches"),
                Map.of("code", "S" + System.nanoTime(), "name", "Şube"))
            .andExpect(status().isCreated()))
        .get("id")
        .asText();
  }

  private String limitedUser(String t, String branch) throws Exception {
    String role =
        body(sendJson(
                    t,
                    null,
                    post("/api/v1/identity/roles"),
                    Map.of(
                        "code",
                        "SUBE_FILO",
                        "name",
                        "Şube filo",
                        "priority",
                        5,
                        "landingPath",
                        "/fleet",
                        "permissions",
                        List.of("FLEET_VIEW", "BRANCH_VIEW")))
                .andExpect(status().isCreated()))
            .get("id")
            .asText();
    String email = "sube@" + t + ".test";
    sendJson(
            t,
            null,
            post("/api/v1/identity/users"),
            Map.of("email", email, "fullName", "Şube", "roleIds", List.of(role)))
        .andExpect(status().isCreated());
    String token = acceptInviteAndLogin(t, email);
    String userId = null;
    for (JsonNode user :
        body(send(t, null, get("/api/v1/identity/users").param("size", "100"))).get("content")) {
      if (email.equals(user.get("email").asText())) {
        userId = user.get("id").asText();
      }
    }
    Map<String, Object> scope = new HashMap<>();
    scope.put("scope", "LIMITED");
    scope.put("branchIds", List.of(branch));
    scope.put("defaultBranchId", branch);
    sendJson(t, null, put("/api/v1/identity/users/" + userId + "/branch-scope"), scope)
        .andExpect(status().isOk());
    return token;
  }

  private ResultActions send(String t, String token, MockHttpServletRequestBuilder request)
      throws Exception {
    return mvc.perform(request.with(token == null ? asOwner(t) : bearer(token)).with(tenant(t)));
  }

  private ResultActions sendJson(
      String t, String token, MockHttpServletRequestBuilder request, Object body) throws Exception {
    return send(
        t,
        token,
        request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
  }
}
