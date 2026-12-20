package org.ece.blackrose.driverapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.AbstractIntegrationTest;
import org.ece.blackrose.files.FakeFileScannerConfig;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Şoför sohbeti (sofor.md §15, SFR-020, SFR-030…034, SFR-F04). */
@Import(FakeFileScannerConfig.class)
class DriverChatIT extends AbstractIntegrationTest {

  private static final byte[] PDF = {'%', 'P', 'D', 'F', '-', '1', '.', '4'};

  @Test
  void oneRecordShowsInGeneralAndContextViewsWithReadReceipts() throws Exception {
    String t = "chat-one";
    createTenant(t);
    String driver = driverRecord(t, "S1");
    String token = driverToken(t, driver, "s1@" + t + ".test");
    String ops = staff(t, "ops@" + t + ".test", "OPERATIONS");
    String advance = advance(t, token);

    UUID key = UUID.randomUUID();
    JsonNode sent =
        body(
            mvc.perform(
                    send(null)
                        .param("clientId", key.toString())
                        .param("body", "Avans için fiş ekleyeceğim")
                        .param("contextType", "DRIVER_ADVANCE")
                        .param("contextId", advance)
                        .with(as(t, token)))
                .andExpect(status().isCreated()));
    String id = sent.get("id").asText();
    // Aynı istemci anahtarı ikinci satır açmaz.
    JsonNode again =
        body(
            mvc.perform(
                send(null)
                    .param("clientId", key.toString())
                    .param("body", "Avans için fiş ekleyeceğim")
                    .with(as(t, token))));
    assertThat(again.get("id").asText()).isEqualTo(id);

    JsonNode general = body(mvc.perform(get("/api/v1/driver/messages").with(as(t, token))));
    JsonNode inContext =
        body(
            mvc.perform(
                get("/api/v1/driver/messages?contextType=DRIVER_ADVANCE&contextId=" + advance)
                    .with(as(t, token))));
    assertThat(general).hasSize(1);
    assertThat(inContext).hasSize(1);
    assertThat(inContext.get(0).get("id").asText()).isEqualTo(id);

    JsonNode conversations =
        body(mvc.perform(get("/api/v1/fleet/driver-messages/conversations").with(as(t, ops))));
    assertThat(conversations.get(0).get("driverId").asText()).isEqualTo(driver);
    assertThat(conversations.get(0).get("unread").asLong()).isEqualTo(1);
    assertThat(sent.get("seen").asBoolean()).isFalse();
    mvc.perform(post("/api/v1/fleet/drivers/" + driver + "/messages/read").with(as(t, ops)))
        .andExpect(status().isNoContent());
    assertThat(
            body(mvc.perform(get("/api/v1/fleet/driver-messages/conversations").with(as(t, ops))))
                .get(0)
                .get("unread")
                .asLong())
        .isZero();
    assertThat(
            body(mvc.perform(get("/api/v1/driver/messages").with(as(t, token))))
                .get(0)
                .get("seen")
                .asBoolean())
        .isTrue();

    // Ofis yanıtı: şoförde okunmamış ve uygulama içi bildirim.
    mvc.perform(
            send(driver)
                .param("body", "Tamam, bekliyoruz")
                .param("contextType", "DRIVER_ADVANCE")
                .param("contextId", advance)
                .with(as(t, ops)))
        .andExpect(status().isCreated());
    assertThat(
            body(mvc.perform(get("/api/v1/driver/messages/unread-count").with(as(t, token))))
                .get("count")
                .asLong())
        .isEqualTo(1);
    JsonNode inbox = body(mvc.perform(get("/api/v1/notifications/inbox").with(as(t, token))));
    assertThat(inbox.get("content").get(0).get("kind").asText()).isEqualTo("MESSAGE");
  }

  @Test
  void editKeepsVersionRetractHidesOnlyForDriverAndBoundariesHold() throws Exception {
    String t = "chat-edit";
    createTenant(t);
    String driver = driverRecord(t, "S1");
    String token = driverToken(t, driver, "s1@" + t + ".test");
    String other = driverToken(t, driverRecord(t, "S2"), "s2@" + t + ".test");
    String ops = staff(t, "ops@" + t + ".test", "OPERATIONS");

    String id =
        body(mvc.perform(send(null).param("body", "Yanlış yazdım").with(as(t, token))))
            .get("id")
            .asText();
    JsonNode edited =
        body(
            mvc.perform(
                    json(put("/api/v1/messages/" + id), Map.of("body", "Doğrusu bu"))
                        .with(as(t, token)))
                .andExpect(status().isOk()));
    assertThat(edited.get("body").asText()).isEqualTo("Doğrusu bu");
    assertThat(edited.get("editedAt").isNull()).isFalse();
    mvc.perform(json(put("/api/v1/messages/" + id), Map.of("body", "x")).with(as(t, ops)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("MESSAGE_NOT_OWN"));
    JsonNode versions =
        body(
            mvc.perform(get("/api/v1/fleet/driver-messages/" + id + "/versions").with(as(t, ops))));
    assertThat(versions.get(0).get("body").asText()).isEqualTo("Yanlış yazdım");

    mvc.perform(post("/api/v1/messages/" + id + "/retract").with(as(t, token)))
        .andExpect(status().isOk());
    JsonNode driverView = body(mvc.perform(get("/api/v1/driver/messages").with(as(t, token))));
    assertThat(driverView.get(0).get("retracted").asBoolean()).isTrue();
    assertThat(driverView.get(0).get("body").isNull()).isTrue();
    JsonNode officeView =
        body(mvc.perform(get("/api/v1/fleet/drivers/" + driver + "/messages").with(as(t, ops))));
    assertThat(officeView.get(0).get("body").asText()).isEqualTo("Doğrusu bu");

    // Sınırlar: şoför ofis uçlarını, başka şoför bu konuşmayı göremez.
    mvc.perform(get("/api/v1/fleet/driver-messages/conversations").with(as(t, token)))
        .andExpect(status().isForbidden());
    assertThat(body(mvc.perform(get("/api/v1/driver/messages").with(as(t, other))))).isEmpty();
    mvc.perform(post("/api/v1/messages/" + id + "/retract").with(as(t, other)))
        .andExpect(status().isForbidden());
  }

  @Test
  void attachmentsAcceptOnlyPhotoOrPdfAndOpenOnlyForParticipants() throws Exception {
    String t = "chat-file";
    createTenant(t);
    String driver = driverRecord(t, "S1");
    String token = driverToken(t, driver, "s1@" + t + ".test");
    String other = driverToken(t, driverRecord(t, "S2"), "s2@" + t + ".test");
    String ops = staff(t, "ops@" + t + ".test", "OPERATIONS");

    mvc.perform(
            send(null)
                .file(
                    new MockMultipartFile(
                        "file", "x.exe", "application/octet-stream", new byte[] {'M', 'Z', 1, 2}))
                .with(as(t, token)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("FILE_TYPE_INVALID"));
    JsonNode sent =
        body(
            mvc.perform(
                    send(null)
                        .file(new MockMultipartFile("file", "irsaliye.pdf", "application/pdf", PDF))
                        .with(as(t, token)))
                .andExpect(status().isCreated()));
    assertThat(sent.get("fileType").asText()).isEqualTo("application/pdf");
    String id = sent.get("id").asText();
    mvc.perform(get("/api/v1/messages/" + id + "/file").with(as(t, ops)))
        .andExpect(status().isOk());
    mvc.perform(get("/api/v1/messages/" + id + "/file").with(as(t, other)))
        .andExpect(status().isForbidden());
    // Genel dosya uçları mesaj ekini açmaz.
    mvc.perform(get("/api/v1/files/" + UUID.randomUUID()).with(as(t, ops)))
        .andExpect(status().is4xxClientError());
  }

  @Test
  void announcementReachesEveryLinkedDriver() throws Exception {
    String t = "chat-ann";
    createTenant(t);
    String first = driverToken(t, driverRecord(t, "S1"), "s1@" + t + ".test");
    String second = driverToken(t, driverRecord(t, "S2"), "s2@" + t + ".test");
    driverRecord(t, "S3"); // hesabı yok: alıcı değil
    String ops = staff(t, "ops@" + t + ".test", "OPERATIONS");

    JsonNode sent =
        body(
            mvc.perform(
                    json(
                            post("/api/v1/fleet/driver-messages/announcements"),
                            Map.of("body", "Yarın bakım günü"))
                        .with(as(t, ops)))
                .andExpect(status().isCreated()));
    assertThat(sent.get("recipients").asInt()).isEqualTo(2);
    for (String token : List.of(first, second)) {
      JsonNode mine = body(mvc.perform(get("/api/v1/driver/messages").with(as(t, token))));
      assertThat(mine.get(0).get("kind").asText()).isEqualTo("ANNOUNCEMENT");
      assertThat(mine.get(0).get("body").asText()).isEqualTo("Yarın bakım günü");
    }
  }

  @Test
  void officeUserLimitedToAnotherBranchStillSeesEveryDriver() throws Exception {
    // A-5: Şoför Masası ve duyuruda iş yeri kapsamı yok; tüm ofis kullanıcıları tüm şoförleri
    // görür.
    String t = "chat-scope";
    createTenant(t);
    String driver = driverRecord(t, "S1");
    String token = driverToken(t, driver, "s1@" + t + ".test");
    mvc.perform(send(null).param("body", "Merhaba").with(as(t, token)))
        .andExpect(status().isCreated());
    createBranch(t, "IY-UZAK");
    String far = null;
    for (JsonNode b :
        body(mvc.perform(get("/api/v1/organization/branches").with(asOwner(t)).param("size", "50")))
            .get("content")) {
      if ("IY-UZAK".equals(b.get("code").asText())) {
        far = b.get("id").asText();
      }
    }
    String email = "uzak@" + t + ".test";
    String ops = staff(t, email, "OPERATIONS");
    String userId = null;
    for (JsonNode u :
        body(mvc.perform(get("/api/v1/identity/users").with(asOwner(t)).param("size", "100")))
            .get("content")) {
      if (email.equals(u.get("email").asText())) {
        userId = u.get("id").asText();
      }
    }
    Map<String, Object> scope = new java.util.HashMap<>();
    scope.put("scope", "LIMITED");
    scope.put("branchIds", List.of(far));
    scope.put("defaultBranchId", far);
    mvc.perform(
            json(put("/api/v1/identity/users/" + userId + "/branch-scope"), scope).with(asOwner(t)))
        .andExpect(status().isOk());

    JsonNode conversations =
        body(mvc.perform(get("/api/v1/fleet/driver-messages/conversations").with(as(t, ops))));
    assertThat(conversations.findValuesAsText("driverId")).contains(driver);
    mvc.perform(get("/api/v1/fleet/drivers/" + driver + "/messages").with(as(t, ops)))
        .andExpect(status().isOk());
    mvc.perform(send(driver).param("body", "Gördüm").with(as(t, ops)))
        .andExpect(status().isCreated());
    JsonNode sent =
        body(
            mvc.perform(
                    json(
                            post("/api/v1/fleet/driver-messages/announcements"),
                            Map.of("body", "Herkese duyuru"))
                        .with(as(t, ops)))
                .andExpect(status().isCreated()));
    assertThat(sent.get("recipients").asInt()).isEqualTo(1);
  }

  // --- yardımcılar

  private MockMultipartHttpServletRequestBuilder send(String driverId) {
    return multipart(
        driverId == null
            ? "/api/v1/driver/messages"
            : "/api/v1/fleet/drivers/" + driverId + "/messages");
  }

  private String advance(String t, String token) throws Exception {
    return body(mvc.perform(
                json(
                        post("/api/v1/driver/advance-requests"),
                        Map.of(
                            "kind",
                            "SALARY",
                            "money",
                            Map.of("amount", "250", "currency", "TRY"),
                            "reason",
                            "Test"))
                    .with(as(t, token)))
            .andExpect(status().isCreated()))
        .get("id")
        .asText();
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
