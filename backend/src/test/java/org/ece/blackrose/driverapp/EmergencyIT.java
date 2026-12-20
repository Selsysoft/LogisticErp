package org.ece.blackrose.driverapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Acil konum (sofor.md §16, SFR-040…042, SFR-F05). */
class EmergencyIT extends AbstractIntegrationTest {

  @Test
  void emergencyReachesChatAndResponderOnceAndApproximateIsLabelled() throws Exception {
    String t = "emg-send";
    createTenant(t);
    String driver = driverRecord(t, "S1");
    String token = driverToken(t, driver, "s1@" + t + ".test");
    String ops = staff(t, "ops@" + t + ".test", "OPERATIONS");
    String sales = staff(t, "sales@" + t + ".test", "SALES");
    SENT_NOTICES.clear();

    UUID key = UUID.randomUUID();
    JsonNode sent =
        body(
            mvc.perform(
                    emergency(key, "40", Instant.now(), "Lastik patladı, otoban kenarı")
                        .with(as(t, token)))
                .andExpect(status().isCreated()));
    assertThat(sent.get("label").asText()).isEqualTo("NORMAL");
    assertThat(sent.get("duplicate").asBoolean()).isFalse();
    // Aynı anahtar ikinci kayıt ve ikinci uyarı üretmez.
    JsonNode again =
        body(mvc.perform(emergency(key, "40", Instant.now(), null).with(as(t, token))));
    assertThat(again.get("duplicate").asBoolean()).isTrue();
    assertThat(again.get("id").asText()).isEqualTo(sent.get("id").asText());

    JsonNode chat =
        body(mvc.perform(get("/api/v1/fleet/drivers/" + driver + "/messages").with(as(t, ops))));
    assertThat(chat).hasSize(1);
    assertThat(chat.get(0).get("kind").asText()).isEqualTo("EMERGENCY");
    assertThat(chat.get(0).get("body").asText())
        .contains("Lastik patladı")
        .contains("https://www.openstreetmap.org/?mlat=41.008200&mlon=28.978400");
    JsonNode desk =
        body(mvc.perform(get("/api/v1/fleet/driver-messages/conversations").with(as(t, ops))));
    assertThat(desk.get(0).get("emergency").asBoolean()).isTrue();

    JsonNode opsInbox = body(mvc.perform(get("/api/v1/notifications/inbox").with(as(t, ops))));
    assertThat(opsInbox.get("content")).hasSize(1);
    assertThat(opsInbox.get("content").get(0).get("urgent").asBoolean()).isTrue();
    assertThat(opsInbox.get("content").get(0).get("kind").asText()).isEqualTo("EMERGENCY");
    JsonNode salesInbox = body(mvc.perform(get("/api/v1/notifications/inbox").with(as(t, sales))));
    assertThat(salesInbox.get("content")).isEmpty();
    assertThat(SENT_NOTICES.stream().filter(n -> n.subject().startsWith("ACİL KONUM")))
        .extracting(Notice::email)
        .contains("ops@" + t + ".test")
        .doesNotContain("sales@" + t + ".test");

    // Eşik dışı konum reddedilmez, "yaklaşık" etiketlenir; kuyruktan gelen "gecikmeli".
    JsonNode rough =
        body(
            mvc.perform(emergency(UUID.randomUUID(), "850", Instant.now(), null).with(as(t, token)))
                .andExpect(status().isCreated()));
    assertThat(rough.get("label").asText()).isEqualTo("APPROXIMATE");
    JsonNode stale =
        body(
            mvc.perform(
                emergency(UUID.randomUUID(), "30", Instant.now().minus(Duration.ofMinutes(5)), null)
                    .with(as(t, token))));
    assertThat(stale.get("label").asText()).isEqualTo("APPROXIMATE");
    Map<String, Object> queued = body(UUID.randomUUID(), "30", Instant.now(), null);
    queued.put("queued", true);
    JsonNode delayed =
        body(mvc.perform(json(post("/api/v1/driver/emergency"), queued).with(as(t, token))));
    assertThat(delayed.get("label").asText()).isEqualTo("DELAYED");

    mvc.perform(
            emergency(UUID.randomUUID(), "30", Instant.now().plus(Duration.ofMinutes(10)), null)
                .with(as(t, token)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("LOCATION_TIME_INVALID"));
    mvc.perform(emergency(UUID.randomUUID(), "30", Instant.now(), null).with(as(t, ops)))
        .andExpect(status().isForbidden());
  }

  // --- yardımcılar

  private MockHttpServletRequestBuilder emergency(
      UUID key, String accuracy, Instant capturedAt, String note) throws Exception {
    return json(post("/api/v1/driver/emergency"), body(key, accuracy, capturedAt, note));
  }

  private static Map<String, Object> body(
      UUID key, String accuracy, Instant capturedAt, String note) {
    Map<String, Object> body = new HashMap<>();
    body.put("clientId", key.toString());
    body.put("latitude", "41.0082");
    body.put("longitude", "28.9784");
    body.put("accuracy", accuracy);
    body.put("capturedAt", capturedAt.toString());
    if (note != null) {
      body.put("note", note);
    }
    return body;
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
                    Map.of("email", email, "fullName", "Ofis", "roleIds", List.of(roleId)))
                .with(asOwner(t)))
        .andExpect(status().isCreated());
    return acceptInviteAndLogin(t, email);
  }

  private String driverToken(String t, String driverId, String email) throws Exception {
    mvc.perform(
            json(post("/api/v1/fleet/drivers/" + driverId + "/account"), Map.of("email", email))
                .with(asOwner(t)))
        .andExpect(status().isCreated());
    return acceptInviteAndLogin(t, email);
  }

  private String driverRecord(String t, String code) throws Exception {
    return body(mvc.perform(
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
