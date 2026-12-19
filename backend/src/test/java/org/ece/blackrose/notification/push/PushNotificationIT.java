package org.ece.blackrose.notification.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Uygulama içi bildirim ve Web Push (sofor.md SFR-F02): avans kararı şoföre bildirim yazar ve
 * abonelik adresine şifreli push gider; süresi dolan abonelik (410) iptal edilir.
 */
@Import(PushNotificationIT.FakePush.class)
@TestPropertySource(
    properties = {
      // RFC 8291 örnek anahtarları; yalnız testte.
      "app.push.vapid-public-key="
          + "BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8",
      "app.push.vapid-private-key=yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw",
      "app.push.subject=mailto:test@blackrose.test"
    })
class PushNotificationIT extends AbstractIntegrationTest {

  private static final String UA_PUBLIC =
      "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4";
  private static final String AUTH = "BTBZMqHH6r4Tts7J_aSIgg";

  record Post(String endpoint, Map<String, String> headers, int size) {}

  static final List<Post> POSTS = new CopyOnWriteArrayList<>();
  static final Map<String, Integer> STATUS = new ConcurrentHashMap<>();

  @TestConfiguration
  static class FakePush {
    @Bean
    @Primary
    PushGateway fakePushGateway() {
      return (endpoint, headers, body) -> {
        POSTS.add(new Post(endpoint, Map.copyOf(headers), body.length));
        return STATUS.getOrDefault(endpoint, 201);
      };
    }
  }

  @BeforeEach
  void reset() {
    POSTS.clear();
    STATUS.clear();
  }

  @Test
  void subscriptionAcceptsOnlyKnownPushServicesAndValidKeys() throws Exception {
    String t = "push-sub";
    createTenant(t);
    String token = driverToken(t, driverRecord(t, "S1"), "s1@" + t + ".test");

    JsonNode config =
        body(mvc.perform(get("/api/v1/notifications/push/config").with(as(t, token))));
    assertThat(config.get("enabled").asBoolean()).isTrue();
    assertThat(config.get("publicKey").asText()).startsWith("BP4z9");

    mvc.perform(
            subscribe("http://fcm.googleapis.com/fcm/send/x", UA_PUBLIC, AUTH).with(as(t, token)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("PUSH_ENDPOINT_INVALID"));
    mvc.perform(subscribe("https://169.254.169.254/latest", UA_PUBLIC, AUTH).with(as(t, token)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("PUSH_ENDPOINT_INVALID"));
    mvc.perform(subscribe("https://fcm.googleapis.com/fcm/send/x", "AAAA", AUTH).with(as(t, token)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("PUSH_KEYS_INVALID"));
    mvc.perform(
            subscribe("https://fcm.googleapis.com/fcm/send/x", UA_PUBLIC, AUTH).with(as(t, token)))
        .andExpect(status().isNoContent());
    // Aynı adres ikinci kez: hata yok, eski kayıt iptal edilip yenisi yazılır.
    mvc.perform(
            subscribe("https://fcm.googleapis.com/fcm/send/x", UA_PUBLIC, AUTH).with(as(t, token)))
        .andExpect(status().isNoContent());
  }

  @Test
  void advanceDecisionsReachDriverInboxAndPush() throws Exception {
    String t = "push-adv";
    createTenant(t);
    String token = driverToken(t, driverRecord(t, "S1"), "s1@" + t + ".test");
    String endpoint = "https://fcm.googleapis.com/fcm/send/adv";
    mvc.perform(subscribe(endpoint, UA_PUBLIC, AUTH).with(as(t, token)))
        .andExpect(status().isNoContent());

    String first = advance(t, token, "SALARY");
    mvc.perform(post("/api/v1/fleet/advance-requests/" + first + "/approve").with(asOwner(t)))
        .andExpect(status().isOk());
    await(() -> POSTS.size() == 1);
    Post sent = POSTS.get(0);
    assertThat(sent.endpoint()).isEqualTo(endpoint);
    assertThat(sent.headers())
        .containsEntry("Content-Encoding", "aes128gcm")
        .containsEntry("Urgency", "normal");
    assertThat(sent.headers().get("Authorization")).startsWith("vapid t=").contains(", k=BP4z9");
    assertThat(sent.size()).isGreaterThan(86 + 17);

    String second = advance(t, token, "EXPENSE");
    mvc.perform(
            json(
                    post("/api/v1/fleet/advance-requests/" + second + "/reject"),
                    Map.of("reason", "Belge eksik"))
                .with(asOwner(t)))
        .andExpect(status().isOk());

    JsonNode inbox = body(mvc.perform(get("/api/v1/notifications/inbox").with(as(t, token))));
    assertThat(inbox.get("content")).hasSize(2);
    JsonNode latest = inbox.get("content").get(0);
    assertThat(latest.get("kind").asText()).isEqualTo("ADVANCE_DECISION");
    assertThat(latest.get("title").asText()).startsWith("Avans talebiniz reddedildi");
    assertThat(latest.get("body").asText()).isEqualTo("Ret gerekçesi: Belge eksik");
    assertThat(latest.get("link").asText()).isEqualTo("/hesabim/avanslar");
    assertThat(unread(t, token)).isEqualTo(2);

    // Başkası benim bildirimimi okuyamaz; ben okurum.
    String other = driverToken(t, driverRecord(t, "S2"), "s2@" + t + ".test");
    mvc.perform(
            post("/api/v1/notifications/inbox/" + latest.get("id").asText() + "/read")
                .with(as(t, other)))
        .andExpect(status().isNotFound());
    mvc.perform(
            post("/api/v1/notifications/inbox/" + latest.get("id").asText() + "/read")
                .with(as(t, token)))
        .andExpect(status().isNoContent());
    assertThat(unread(t, token)).isEqualTo(1);
    mvc.perform(post("/api/v1/notifications/inbox/read-all").with(as(t, token)))
        .andExpect(status().isNoContent());
    assertThat(unread(t, token)).isZero();
  }

  @Test
  void goneSubscriptionIsRevokedAndNotUsedAgain() throws Exception {
    String t = "push-gone";
    createTenant(t);
    String token = driverToken(t, driverRecord(t, "S1"), "s1@" + t + ".test");
    String endpoint = "https://updates.push.services.mozilla.com/wpush/v2/gone";
    STATUS.put(endpoint, 410);
    mvc.perform(subscribe(endpoint, UA_PUBLIC, AUTH).with(as(t, token)))
        .andExpect(status().isNoContent());

    String first = advance(t, token, "SALARY");
    mvc.perform(post("/api/v1/fleet/advance-requests/" + first + "/approve").with(asOwner(t)))
        .andExpect(status().isOk());
    await(() -> POSTS.size() == 1);
    // İptal ayrı iş parçacığında yazılır; ikinci karar artık push üretmemeli.
    Thread.sleep(500);
    String second = advance(t, token, "EXPENSE");
    mvc.perform(post("/api/v1/fleet/advance-requests/" + second + "/approve").with(asOwner(t)))
        .andExpect(status().isOk());
    Thread.sleep(1000);
    assertThat(POSTS).hasSize(1);
    assertThat(unread(t, token)).isEqualTo(2);
  }

  private long unread(String t, String token) throws Exception {
    return body(mvc.perform(get("/api/v1/notifications/inbox/unread-count").with(as(t, token))))
        .get("count")
        .asLong();
  }

  private String advance(String t, String token, String kind) throws Exception {
    return body(mvc.perform(
                json(
                        post("/api/v1/driver/advance-requests"),
                        Map.of(
                            "kind",
                            kind,
                            "money",
                            Map.of("amount", "250", "currency", "TRY"),
                            "reason",
                            "Test"))
                    .with(as(t, token)))
            .andExpect(status().isCreated()))
        .get("id")
        .asText();
  }

  private MockHttpServletRequestBuilder subscribe(String endpoint, String p256dh, String auth)
      throws Exception {
    return json(
        post("/api/v1/notifications/push/subscribe"),
        Map.of("endpoint", endpoint, "keys", Map.of("p256dh", p256dh, "auth", auth)));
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

  private static void await(BooleanSupplier condition) throws InterruptedException {
    Instant until = Instant.now().plus(Duration.ofSeconds(10));
    while (!condition.getAsBoolean()) {
      if (Instant.now().isAfter(until)) {
        throw new AssertionError("Beklenen push gelmedi; gelenler: " + POSTS);
      }
      Thread.sleep(50);
    }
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
