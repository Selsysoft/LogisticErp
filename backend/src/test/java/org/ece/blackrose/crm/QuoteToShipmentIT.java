package org.ece.blackrose.crm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** DA-1 1.4 (teklif PDF'i e-postayla) ve 1.5 (kabul edilmiş tekliften tek eylemle sefer). */
class QuoteToShipmentIT extends AbstractIntegrationTest {

  private static final String CRM = "/api/v1/crm";
  private static final LocalDate TODAY = tenantToday();
  private static final Instant PICKUP =
      Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
  private static final Instant DELIVERY = PICKUP.plus(1, ChronoUnit.DAYS);

  private record Ctx(String t, String branch, String customer) {}

  // --- 1.4 e-posta

  @Test
  void draftQuoteIsEmailedWithPdfAttachmentAndDeliveryIsRecorded() throws Exception {
    Ctx c = ctx("eml");
    String quote = quoteWithLines(c, 1);
    String recipient = "satin.alma@musteri-" + c.t() + ".test";

    JsonNode deliveries =
        body(
            post(
                    c.t(),
                    CRM + "/quotes/" + quote + "/email",
                    Map.of(
                        "recipients", List.of(recipient),
                        "subject", "Teklifimiz",
                        "message", "Ekte teklifimizi bulabilirsiniz."))
                .andExpect(status().isOk()));
    assertThat(deliveries.size()).isEqualTo(1);
    assertThat(deliveries.get(0).get("recipient").asText()).isEqualTo(recipient);
    assertThat(deliveries.get(0).get("status").asText()).isEqualTo("SENT");

    Notice notice =
        SENT_NOTICES.stream().filter(n -> n.email().equals(recipient)).findFirst().orElseThrow();
    assertThat(notice.subject()).isEqualTo("Teklifimiz");
    assertThat(notice.text()).contains("Ekte teklifimizi bulabilirsiniz.");
    String number = body(send(c.t(), null, get(CRM + "/quotes/" + quote))).get("number").asText();
    assertThat(notice.attachment()).isNotNull();
    assertThat(notice.attachment().fileName()).isEqualTo(number + "-v1.pdf");
    assertThat(notice.attachment().contentType()).isEqualTo("application/pdf");
    assertThat(new String(notice.attachment().content(), 0, 4, StandardCharsets.US_ASCII))
        .isEqualTo("%PDF");

    // Taslak teklif e-postayla gönderilince gönderilmiş sayılır ve PDF donar.
    send(c.t(), null, get(CRM + "/quotes/" + quote)).andExpect(jsonPath("$.status").value("SENT"));
    JsonNode history =
        body(
            send(c.t(), null, get(CRM + "/quotes/" + quote + "/deliveries"))
                .andExpect(status().isOk()));
    assertThat(history.size()).isEqualTo(1);
    assertThat(history.get(0).get("sentBy").asText()).isEqualTo(ownerEmail(c.t()));

    // Gönderilmiş teklif yeniden gönderilebilir; geçersiz adres ve boş liste 400.
    post(c.t(), CRM + "/quotes/" + quote + "/email", Map.of("recipients", List.of(recipient)))
        .andExpect(status().isOk());
    assertThat(body(send(c.t(), null, get(CRM + "/quotes/" + quote + "/deliveries"))).size())
        .isEqualTo(2);
    post(c.t(), CRM + "/quotes/" + quote + "/email", Map.of("recipients", List.of("adres-degil")))
        .andExpect(status().isBadRequest());
    post(c.t(), CRM + "/quotes/" + quote + "/email", Map.of("recipients", List.of()))
        .andExpect(status().isBadRequest());

    // Reddedilmiş teklif gönderilmez.
    post(c.t(), CRM + "/quotes/" + quote + "/reject", null).andExpect(status().isOk());
    expect(
        post(c.t(), CRM + "/quotes/" + quote + "/email", Map.of("recipients", List.of(recipient))),
        409,
        "QUOTE_INVALID_STATE");
  }

  // --- 1.5 tekliften sefer

  @Test
  void acceptedQuoteBecomesShipmentsInOneActionAndOnlyOnce() throws Exception {
    Ctx c = ctx("cnv");
    String quote = quoteWithLines(c, 2);

    // Kabul edilmemiş teklif sefere dönmez.
    post(c.t(), CRM + "/quotes/" + quote + "/send", null).andExpect(status().isOk());
    expect(convert(c.t(), null, quote, c.branch()), 422, "QUOTE_NOT_ACCEPTED");

    accept(c.t(), quote);
    JsonNode result = body(convert(c.t(), null, quote, c.branch()).andExpect(status().isCreated()));
    JsonNode created = result.get("shipments");
    assertThat(created.size()).isEqualTo(2);

    JsonNode quoteBody = body(send(c.t(), null, get(CRM + "/quotes/" + quote)));
    JsonNode firstLine = quoteBody.get("lines").get(0);
    JsonNode first = null;
    for (JsonNode row : created) {
      if (row.get("quoteLineId").asText().equals(firstLine.get("id").asText())) {
        first = row;
      }
    }
    assertThat(first).isNotNull();
    assertThat(first.get("number").asText()).startsWith("SV-");

    JsonNode shipment =
        body(
            send(c.t(), null, get("/api/v1/shipment/shipments/" + first.get("id").asText()))
                .andExpect(status().isOk()));
    assertThat(shipment.get("accountId").asText()).isEqualTo(c.customer());
    assertThat(shipment.get("branchId").asText()).isEqualTo(c.branch());
    assertThat(shipment.get("status").asText()).isEqualTo("QUOTED");
    assertThat(shipment.get("origin").asText()).isEqualTo(firstLine.get("origin").asText());
    assertThat(shipment.get("destination").asText())
        .isEqualTo(firstLine.get("destination").asText());
    assertThat(shipment.get("vehicleType").asText()).isEqualTo("TIR");
    assertThat(shipment.get("distanceKm").decimalValue()).isEqualByComparingTo("450");
    assertThat(new BigDecimal(shipment.get("net").get("amount").asText()))
        .isEqualByComparingTo(new BigDecimal(firstLine.get("net").asText()))
        .isEqualByComparingTo("10000");
    assertThat(shipment.get("cargo").size()).isEqualTo(1);
    assertThat(shipment.get("cargo").get(0).get("description").asText()).isEqualTo("Yük 1");
    assertThat(shipment.get("tonnage").decimalValue()).isEqualByComparingTo("11");
    assertThat(Instant.parse(shipment.get("plannedPickup").asText())).isEqualTo(PICKUP);

    // Aynı teklif ikinci kez sefere dönmez.
    expect(convert(c.t(), null, quote, c.branch()), 409, "QUOTE_ALREADY_CONVERTED");
  }

  @Test
  void selectedLinesConvertSeparatelyAndEachOnlyOnce() throws Exception {
    Ctx c = ctx("sel");
    String quote = quoteWithLines(c, 2);
    post(c.t(), CRM + "/quotes/" + quote + "/send", null).andExpect(status().isOk());
    accept(c.t(), quote);
    JsonNode lines = body(send(c.t(), null, get(CRM + "/quotes/" + quote))).get("lines");
    String first = lines.get(0).get("id").asText();
    String second = lines.get(1).get("id").asText();

    expect(
        convertLines(c.t(), quote, c.branch(), List.of(java.util.UUID.randomUUID().toString())),
        404,
        "QUOTE_LINE_NOT_FOUND");
    JsonNode one =
        body(
            convertLines(c.t(), quote, c.branch(), List.of(first)).andExpect(status().isCreated()));
    assertThat(one.get("shipments").size()).isEqualTo(1);
    assertThat(one.get("shipments").get(0).get("quoteLineId").asText()).isEqualTo(first);
    // Tümü istenirse dönüştürülmüş satır yüzünden reddedilir; kalan satır ayrıca dönüşür.
    expect(convert(c.t(), null, quote, c.branch()), 409, "QUOTE_ALREADY_CONVERTED");
    convertLines(c.t(), quote, c.branch(), List.of(second)).andExpect(status().isCreated());
    expect(convertLines(c.t(), quote, c.branch(), List.of(second)), 409, "QUOTE_ALREADY_CONVERTED");
  }

  @Test
  void limitedUserConvertsOnlyIntoOwnBranch() throws Exception {
    Ctx c = ctx("lim");
    String otherBranch = branch(c.t());
    String quote = quoteWithLines(c, 1);
    post(c.t(), CRM + "/quotes/" + quote + "/send", null).andExpect(status().isOk());
    accept(c.t(), quote);
    String token =
        limitedUser(c, "SUBE_OPS", List.of("CRM_VIEW", "SHIPMENT_VIEW", "SHIPMENT_DISPATCH"));

    expect(convert(c.t(), token, quote, otherBranch), 403, "BRANCH_OUT_OF_SCOPE");
    JsonNode result =
        body(convert(c.t(), token, quote, c.branch()).andExpect(status().isCreated()));
    String id = result.get("shipments").get(0).get("id").asText();
    send(c.t(), token, get("/api/v1/shipment/shipments/" + id)).andExpect(status().isOk());

    // Sefer açma izni olmayan kullanıcı dönüştüremez.
    String viewer = limitedUser(c, "SUBE_SATIS", List.of("CRM_VIEW"));
    convert(c.t(), viewer, quote, c.branch()).andExpect(status().isForbidden());
  }

  // --- yardımcılar

  private Ctx ctx(String prefix) throws Exception {
    String t = "qts-" + prefix;
    createTenant(t);
    String customer =
        created(
            post(
                t,
                CRM + "/customers",
                Map.of("code", "M1", "name", "Müşteri A.Ş.", "type", "CUSTOMER")));
    return new Ctx(t, branch(t), customer);
  }

  private String branch(String t) throws Exception {
    return created(
        post(
            t,
            "/api/v1/organization/branches",
            Map.of("code", "S" + System.nanoTime(), "name", "Şube")));
  }

  private String quoteWithLines(Ctx c, int count) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", c.customer());
    body.put("currency", "TRY");
    body.put("validUntil", TODAY.plusDays(30).toString());
    String quote = created(post(c.t(), CRM + "/quotes", body));
    for (int i = 1; i <= count; i++) {
      Map<String, Object> line = new HashMap<>();
      line.put("origin", i == 1 ? "İstanbul" : "Bursa");
      line.put("destination", "Ankara");
      line.put("vehicleType", "TIR");
      line.put("weightTon", "11");
      line.put("pallets", 20);
      line.put("distanceKm", "450");
      line.put("description", "Yük " + i);
      line.put("manualNet", String.valueOf(10000 * i));
      post(c.t(), CRM + "/quotes/" + quote + "/lines", line).andExpect(status().isCreated());
    }
    return quote;
  }

  private void accept(String t, String quote) throws Exception {
    post(
            t,
            CRM + "/quotes/" + quote + "/accept",
            Map.of("startDate", TODAY.toString(), "endDate", TODAY.plusYears(1).toString()))
        .andExpect(status().isOk());
  }

  private ResultActions convert(String t, String token, String quote, String branch)
      throws Exception {
    return send(
        t,
        token,
        json(
            MockMvcRequestBuilders.post(CRM + "/quotes/" + quote + "/shipments"),
            Map.of(
                "branchId",
                branch,
                "plannedPickup",
                PICKUP.toString(),
                "plannedDelivery",
                DELIVERY.toString())));
  }

  private ResultActions convertLines(String t, String quote, String branch, List<String> lineIds)
      throws Exception {
    return post(
        t,
        CRM + "/quotes/" + quote + "/shipments",
        Map.of(
            "branchId",
            branch,
            "plannedPickup",
            PICKUP.toString(),
            "plannedDelivery",
            DELIVERY.toString(),
            "lineIds",
            lineIds));
  }

  /** Verilen izinlerle rol açar; kullanıcıyı ilk iş yerine (LIMITED) daraltır. */
  private String limitedUser(Ctx c, String roleCode, List<String> permissions) throws Exception {
    List<String> all = new ArrayList<>(permissions);
    all.add("BRANCH_VIEW");
    String role =
        created(
            post(
                c.t(),
                "/api/v1/identity/roles",
                Map.of(
                    "code", roleCode,
                    "name", roleCode,
                    "priority", 5,
                    "landingPath", "/operations",
                    "permissions", all)));
    String email = roleCode.toLowerCase() + "@" + c.t() + ".test";
    post(
            c.t(),
            "/api/v1/identity/users",
            Map.of("email", email, "fullName", "Şube", "roleIds", List.of(role)))
        .andExpect(status().isCreated());
    String token = acceptInviteAndLogin(c.t(), email);
    String userId = null;
    for (JsonNode user :
        body(send(c.t(), null, get("/api/v1/identity/users").param("size", "100")))
            .get("content")) {
      if (email.equals(user.get("email").asText())) {
        userId = user.get("id").asText();
      }
    }
    Map<String, Object> scope = new HashMap<>();
    scope.put("scope", "LIMITED");
    scope.put("branchIds", List.of(c.branch()));
    scope.put("defaultBranchId", c.branch());
    send(
            c.t(),
            null,
            json(
                MockMvcRequestBuilders.put("/api/v1/identity/users/" + userId + "/branch-scope"),
                scope))
        .andExpect(status().isOk());
    return token;
  }

  private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body)
      throws Exception {
    return request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
  }

  /** {@code token} null ise patron. */
  private ResultActions send(String t, String token, MockHttpServletRequestBuilder request)
      throws Exception {
    return mvc.perform(request.with(token == null ? asOwner(t) : bearer(token)).with(tenant(t)));
  }

  private ResultActions post(String t, String path, Object body) throws Exception {
    MockHttpServletRequestBuilder request = MockMvcRequestBuilders.post(path);
    return send(t, null, body == null ? request : json(request, body));
  }

  private String created(ResultActions actions) throws Exception {
    return body(actions.andExpect(status().isCreated())).get("id").asText();
  }

  private static void expect(ResultActions result, int status, String code) throws Exception {
    result.andExpect(status().is(status)).andExpect(jsonPath("$.code").value(code));
  }
}
