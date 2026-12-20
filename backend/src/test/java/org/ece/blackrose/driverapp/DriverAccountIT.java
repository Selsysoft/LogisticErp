package org.ece.blackrose.driverapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Şoför hesabı dar yolu (sofor.md SFR-005, A-10, SFR-F01-006): Filo Müdürü kullanıcı yönetimi izni
 * olmadan yalnız {@code DRIVER} rollü hesap açar ve kapatır.
 */
class DriverAccountIT extends AbstractIntegrationTest {

  private static final LocalDate FAR = tenantToday().plusDays(400);

  @Test
  void fleetManagerOpensDriverAccountWithoutUserManagement() throws Exception {
    String t = "dacc-open";
    createTenant(t);
    String fleet = staff(t, "filo@" + t + ".test", "FLEET_MANAGER");
    String driver = driverRecord(t, "S1");

    // Genel kullanıcı davetine yetkisi yok.
    mvc.perform(
            json(
                    post("/api/v1/identity/users"),
                    Map.of(
                        "email",
                        "x@" + t + ".test",
                        "fullName",
                        "X",
                        "roleIds",
                        List.of(UUID.randomUUID().toString())))
                .with(as(t, fleet)))
        .andExpect(status().isForbidden());

    String email = "surucu@" + t + ".test";
    JsonNode opened =
        body(
            mvc.perform(json(post(account(driver)), Map.of("email", email)).with(as(t, fleet)))
                .andExpect(status().isCreated()));
    assertThat(opened.get("email").asText()).isEqualTo(email);
    assertThat(opened.get("status").asText()).isEqualTo("INVITED");

    String token = acceptInviteAndLogin(t, email);
    JsonNode me = body(mvc.perform(get("/api/v1/driver/me").with(as(t, token))));
    assertThat(me.toString()).contains("Sürücü S1");
    JsonNode user = userByEmail(t, email);
    assertThat(user.get("roles").toString()).contains("DRIVER").doesNotContain("FLEET_MANAGER");

    // Bağlı kayda ikinci hesap açılmaz; kayıtlı e-posta da alınmaz.
    mvc.perform(
            json(post(account(driver)), Map.of("email", "iki@" + t + ".test")).with(as(t, fleet)))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("DRIVER_ALREADY_LINKED"));
    String other = driverRecord(t, "S2");
    mvc.perform(json(post(account(other)), Map.of("email", email)).with(as(t, fleet)))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("USER_EMAIL_TAKEN"));
  }

  @Test
  void fleetManagerClosesDriverAccountAndSessionEnds() throws Exception {
    String t = "dacc-close";
    createTenant(t);
    String fleet = staff(t, "filo@" + t + ".test", "FLEET_MANAGER");
    String driver = driverRecord(t, "S1");
    String email = "surucu@" + t + ".test";
    mvc.perform(json(post(account(driver)), Map.of("email", email)).with(as(t, fleet)))
        .andExpect(status().isCreated());
    String token = acceptInviteAndLogin(t, email);

    mvc.perform(delete(account(driver)).with(as(t, fleet))).andExpect(status().isNoContent());

    mvc.perform(get("/api/v1/driver/me").with(as(t, token))).andExpect(status().isUnauthorized());
    JsonNode link =
        body(mvc.perform(get("/api/v1/fleet/drivers/" + driver + "/user").with(asOwner(t))));
    assertThat(link.get("email").isNull()).isTrue();
    mvc.perform(delete(account(driver)).with(as(t, fleet)))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("DRIVER_NOT_LINKED"));
  }

  @Test
  void closingRefusesAccountsThatAreNotDriverOnly() throws Exception {
    String t = "dacc-wide";
    createTenant(t);
    String fleet = staff(t, "filo@" + t + ".test", "FLEET_MANAGER");
    mvc.perform(
            json(
                    post("/api/v1/identity/roles"),
                    Map.of(
                        "code",
                        "SOFOR_PLUS",
                        "name",
                        "Şoför ve filo",
                        "priority",
                        5,
                        "landingPath",
                        "/hesabim",
                        "permissions",
                        List.of("DRIVER_APP", "FLEET_VIEW")))
                .with(asOwner(t)))
        .andExpect(status().isCreated());
    String driver = driverRecord(t, "S1");
    String email = "genis@" + t + ".test";
    staff(t, email, "SOFOR_PLUS");
    mvc.perform(
            json(put("/api/v1/fleet/drivers/" + driver + "/user"), Map.of("email", email))
                .with(asOwner(t)))
        .andExpect(status().isOk());

    mvc.perform(delete(account(driver)).with(as(t, fleet)))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("USER_NOT_DRIVER_ONLY"));
  }

  @Test
  void rolesWithoutDriverAccountPermissionAreRefused() throws Exception {
    String t = "dacc-deny";
    createTenant(t);
    String ops = staff(t, "ops@" + t + ".test", "OPERATIONS");
    String driver = driverRecord(t, "S1");
    mvc.perform(json(post(account(driver)), Map.of("email", "s@" + t + ".test")).with(as(t, ops)))
        .andExpect(status().isForbidden());
    mvc.perform(delete(account(driver)).with(as(t, ops))).andExpect(status().isForbidden());
    // Patron her izni taşır.
    mvc.perform(json(post(account(driver)), Map.of("email", "s@" + t + ".test")).with(asOwner(t)))
        .andExpect(status().isCreated());
  }

  private static String account(String driverId) {
    return "/api/v1/fleet/drivers/" + driverId + "/account";
  }

  private String staff(String t, String email, String roleCode) throws Exception {
    String roleId = null;
    for (JsonNode role : body(mvc.perform(get("/api/v1/identity/roles").with(asOwner(t))))) {
      if (roleCode.equals(role.get("code").asText())) {
        roleId = role.get("id").asText();
      }
    }
    mvc.perform(
            json(
                    post("/api/v1/identity/users"),
                    Map.of("email", email, "fullName", "Test", "roleIds", List.of(roleId)))
                .with(asOwner(t)))
        .andExpect(status().isCreated());
    return acceptInviteAndLogin(t, email);
  }

  private JsonNode userByEmail(String t, String email) throws Exception {
    JsonNode page = body(mvc.perform(get("/api/v1/identity/users?size=100").with(asOwner(t))));
    for (JsonNode user : page.get("content")) {
      if (email.equals(user.get("email").asText())) {
        return user;
      }
    }
    throw new AssertionError("kullanıcı yok: " + email);
  }

  @Test
  void bulkOpensUsernameAccountsWithForcedPasswordChange() throws Exception {
    String t = "dacc-bulk";
    createTenant(t);
    String fleet = staff(t, "filo@" + t + ".test", "FLEET_MANAGER");
    mvc.perform(
            json(
                    post("/api/v1/fleet/drivers"),
                    Map.of(
                        "code",
                        "T1",
                        "fullName",
                        "Sürücü T1",
                        "phone",
                        "0532 123 45 67",
                        "status",
                        "ACTIVE",
                        "branchId",
                        anyBranch(t)))
                .with(asOwner(t)))
        .andExpect(status().isCreated());
    driverRecord(t, "T2"); // telefonsuz

    JsonNode result =
        body(
            mvc.perform(post("/api/v1/fleet/driver-accounts/bulk").with(as(t, fleet)))
                .andExpect(status().isOk()));
    assertThat(result.get("created").findValuesAsText("username"))
        .containsExactly("sofor5321234567");
    assertThat(result.get("skipped").findValuesAsText("code")).containsExactly("PHONE_INVALID");

    // Kullanıcı adı ve aynı şifreyle giriş; ilk girişte şifre değişimi zorunlu.
    String token = login(t, "sofor5321234567", "sofor5321234567", null).get("accessToken").asText();
    mvc.perform(get("/api/v1/auth/me").with(tenant(t)).with(bearer(token)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.mustChangePassword").value(true));

    // İkinci çalıştırma açılmış hesaba dokunmaz.
    JsonNode again =
        body(
            mvc.perform(post("/api/v1/fleet/driver-accounts/bulk").with(as(t, fleet)))
                .andExpect(status().isOk()));
    assertThat(again.get("created")).isEmpty();
  }

  private String driverRecord(String t, String code) throws Exception {
    String id =
        body(mvc.perform(
                    json(
                            post("/api/v1/fleet/drivers"),
                            Map.of(
                                "code",
                                code,
                                "fullName",
                                "Sürücü " + code,
                                "status",
                                "ACTIVE",
                                "branchId",
                                anyBranch(t)))
                        .with(asOwner(t)))
                .andExpect(status().isCreated()))
            .get("id")
            .asText();
    for (String type : List.of("LICENSE", "SRC", "PSYCHOTECHNIC")) {
      mvc.perform(
              json(
                      post("/api/v1/fleet/DRIVER/" + id + "/documents"),
                      Map.of("docType", type, "expiresOn", FAR.toString()))
                  .with(asOwner(t)))
          .andExpect(status().isCreated());
    }
    return id;
  }

  private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body)
      throws Exception {
    return request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
  }

  private static RequestPostProcessor as(String tenantCode, String token) {
    return request -> {
      tenant(tenantCode).postProcessRequest(request);
      bearer(token).postProcessRequest(request);
      return request;
    };
  }
}
