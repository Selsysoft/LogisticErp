package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/**
 * P4b-B2a avans talebi: sürücü talebi → ilet → onay → öde zinciri, izinler, çift ödeme, eşik altı
 * doğrudan ödeme, ters kayıtta APPROVED'a dönüş, sürücü kilidi ve iş yeri kapsamı.
 */
class DriverAdvanceRequestIT extends DriverAdvanceSupport {

  private static final String DRIVER = "/api/v1/driver";
  private static final String FLEET = "/api/v1/fleet";
  private static final Set<String> FLEET_EDITOR = Set.of("FLEET_VIEW", "FLEET_EDIT");
  private static final Set<String> APPROVER = Set.of("FINANCE_VIEW", "FINANCE_APPROVE");
  private static final Set<String> PAYER = Set.of("FINANCE_VIEW", "FINANCE_PAYMENT_CREATE");

  @Test
  void driverRequestIsForwardedApprovedAndPaidOnceThenReversalReopensIt() throws Exception {
    World w = world("adv-chain");
    Drv d = linkedDriver(w, "S1");
    Drv other = linkedDriver(w, "S2");
    Instant start = Instant.now().plus(1, ChronoUnit.DAYS);
    String mine = trip(w, d.id(), "34AV01", start, start.plus(1, ChronoUnit.DAYS));
    String theirs =
        trip(
            w,
            other.id(),
            "34AV02",
            start.plus(3, ChronoUnit.DAYS),
            start.plus(4, ChronoUnit.DAYS));
    String fleet = userWith(w.t(), "filo", FLEET_EDITOR);
    String approver = userWith(w.t(), "onayci", APPROVER);
    String payer = userWith(w.t(), "odeyen", PAYER);

    // Sürücü talebi: kanal sunucuda DRIVER_WEB, istemcinin kanalı yok sayılır.
    String clientId = UUID.randomUUID().toString();
    Map<String, Object> request = new HashMap<>();
    request.put("kind", "TRIP");
    request.put("shipmentId", mine);
    request.put("money", money("500"));
    request.put("reason", "Yakıt");
    request.put("clientId", clientId);
    request.put("channel", "PHONE");
    JsonNode created =
        body(
            as(w.t(), d.token(), post(DRIVER + "/advance-requests"), request)
                .andExpect(status().isCreated()));
    String id = created.get("id").asText();
    assertThat(created.get("status").asText()).isEqualTo("SUBMITTED");
    assertThat(created.get("channel").asText()).isEqualTo("DRIVER_WEB");
    assertThat(created.get("requestNo").asText()).startsWith("AV-");

    // Aynı istemci anahtarı ikinci kayıt açmaz; aynı türde açık talep 409.
    JsonNode replay =
        body(
            as(w.t(), d.token(), post(DRIVER + "/advance-requests"), request)
                .andExpect(status().isCreated()));
    assertThat(replay.get("id").asText()).isEqualTo(id);
    request.put("clientId", UUID.randomUUID().toString());
    as(w.t(), d.token(), post(DRIVER + "/advance-requests"), request)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ADVANCE_REQUEST_OPEN"));
    // Başka sürücünün seferi 404; başka sürücünün anahtarı 409.
    Map<String, Object> foreign = new HashMap<>(request);
    foreign.put("kind", "SALARY");
    foreign.put("shipmentId", theirs);
    as(w.t(), d.token(), post(DRIVER + "/advance-requests"), foreign)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("TRIP_NOT_FOUND"));
    Map<String, Object> stolen = new HashMap<>(request);
    stolen.put("kind", "SALARY");
    stolen.remove("shipmentId");
    stolen.put("clientId", clientId);
    as(w.t(), other.token(), post(DRIVER + "/advance-requests"), stolen)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CLIENT_ID_CONFLICT"));

    // Ofis listesi ve sürücü listesi; diğer sürücü görmez.
    assertThat(
            body(as(w.t(), fleet, get(FLEET + "/advance-requests"), null)
                    .andExpect(status().isOk()))
                .get("content"))
        .hasSize(1);
    assertThat(body(as(w.t(), other.token(), get(DRIVER + "/advance-requests"), null))).isEmpty();
    as(w.t(), other.token(), post(DRIVER + "/advance-requests/" + id + "/cancel"), null)
        .andExpect(status().isNotFound());

    // İlet: filo; onay: finans onaycısı; öde: ödeme yetkilisi. Her adımda yanlış izin 403.
    as(w.t(), approver, post(FLEET + "/advance-requests/" + id + "/forward"), null)
        .andExpect(status().isForbidden());
    expectStatus(
        as(w.t(), fleet, post(FLEET + "/advance-requests/" + id + "/forward"), null),
        "SENT_TO_FINANCE");
    as(w.t(), fleet, post(FLEET + "/advance-requests/" + id + "/approve"), null)
        .andExpect(status().isForbidden());
    as(w.t(), payer, post(FLEET + "/advance-requests/" + id + "/approve"), null)
        .andExpect(status().isForbidden());
    expectStatus(
        as(w.t(), approver, post(FLEET + "/advance-requests/" + id + "/approve"), null),
        "APPROVED");
    Map<String, Object> pay =
        Map.of("fundAccountId", w.cash(), "date", TODAY.toString(), "note", "Finans notu");
    as(w.t(), fleet, post(FLEET + "/advance-requests/" + id + "/pay"), pay)
        .andExpect(status().isForbidden());
    as(w.t(), approver, post(FLEET + "/advance-requests/" + id + "/pay"), pay)
        .andExpect(status().isForbidden());
    JsonNode paid =
        body(
            as(w.t(), payer, post(FLEET + "/advance-requests/" + id + "/pay"), pay)
                .andExpect(status().isOk()));
    assertThat(paid.get("status").asText()).isEqualTo("PAID");
    String settlement = paid.get("settlementId").asText();
    assertThat(paid.get("paidByName").asText()).isEqualTo("Kullanıcı odeyen");

    // Çift ödeme tek settlement.
    as(w.t(), payer, post(FLEET + "/advance-requests/" + id + "/pay"), pay)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ADVANCE_ALREADY_PAID"));
    assertThat(balance(w, d.accountId())).isEqualByComparingTo("500");
    JsonNode settlementBody =
        body(mvc.perform(get("/api/v1/finance/settlements/" + settlement).with(asOwner(w.t()))));
    assertThat(settlementBody.get("item").get("description").asText())
        .contains("Sürücü avansı #" + created.get("requestNo").asText())
        .contains("Sürücü S1")
        .contains("ödeyen: Kullanıcı odeyen");

    // Sürücü yanıtında fon, ödeyen ve finans notu yok; özet açık avansı gösterir.
    JsonNode mineList = body(as(w.t(), d.token(), get(DRIVER + "/advance-requests"), null));
    assertThat(mineList).hasSize(1);
    assertThat(mineList.get(0).get("status").asText()).isEqualTo("PAID");
    assertThat(mineList.toString())
        .doesNotContain("fundAccountId")
        .doesNotContain("paidBy")
        .doesNotContain("Finans notu")
        .doesNotContain("settlementId");
    JsonNode summary = body(as(w.t(), d.token(), get(DRIVER + "/account-summary"), null));
    assertThat(summary.get("balances").get(0).get("amount").decimalValue())
        .isEqualByComparingTo("500");
    assertThat(summary.get("balances").get(0).get("tlAmount").decimalValue())
        .isEqualByComparingTo("500");
    // Şoför kendi talebinin geçmişini görür; işlemi yapanın adı verilmez (SFR-F06-004).
    JsonNode history =
        body(
            as(
                w.t(),
                d.token(),
                get(DRIVER + "/advance-requests/" + created.get("id").asText() + "/events"),
                null));
    assertThat(history.findValuesAsText("action")).startsWith("SUBMITTED").endsWith("PAID");
    assertThat(history.toString()).doesNotContain("userName");

    // Ters kayıt: talep APPROVED'a döner, bakiye eski; yeniden ödeme yeni settlement.
    owner(
            w.t(),
            post("/api/v1/finance/settlements/" + settlement + "/reverse"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());
    JsonNode reopened =
        body(
            as(w.t(), payer, get(FLEET + "/advance-requests/" + id), null)
                .andExpect(status().isOk()));
    assertThat(reopened.get("status").asText()).isEqualTo("APPROVED");
    assertThat(reopened.get("settlementId").isNull()).isTrue();
    assertThat(balance(w, d.accountId())).isEqualByComparingTo("0");
    JsonNode repaid =
        body(
            as(w.t(), payer, post(FLEET + "/advance-requests/" + id + "/pay"), pay)
                .andExpect(status().isOk()));
    assertThat(repaid.get("settlementId").asText()).isNotEqualTo(settlement);
    assertThat(balance(w, d.accountId())).isEqualByComparingTo("500");

    // Olay geçmişi
    JsonNode events =
        body(as(w.t(), fleet, get(FLEET + "/advance-requests/" + id + "/events"), null));
    assertThat(events.findValuesAsText("action"))
        .containsExactly("SUBMITTED", "FORWARDED", "APPROVED", "PAID", "PAYMENT_REVERSED", "PAID");
  }

  @Test
  void rejectCancelOfficeChannelAndUnlinkedUser() throws Exception {
    World w = world("adv-rej");
    Drv d = linkedDriver(w, "S1");
    String fleet = userWith(w.t(), "filo", FLEET_EDITOR);
    String approver = userWith(w.t(), "onayci", APPROVER);

    String salary = submit(w, d, "SALARY", "300");
    expectStatus(
        as(w.t(), d.token(), post(DRIVER + "/advance-requests/" + salary + "/cancel"), null),
        "CANCELLED");
    as(w.t(), d.token(), post(DRIVER + "/advance-requests/" + salary + "/cancel"), null)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ADVANCE_STATUS_INVALID"));

    String trip = submit(w, d, "TRIP", "200");
    as(w.t(), fleet, post(FLEET + "/advance-requests/" + trip + "/reject"), Map.of("reason", ""))
        .andExpect(status().isBadRequest());
    expectStatus(
        as(
            w.t(),
            fleet,
            post(FLEET + "/advance-requests/" + trip + "/reject"),
            Map.of("reason", "Sefer yok")),
        "REJECTED");
    JsonNode mine = body(as(w.t(), d.token(), get(DRIVER + "/advance-requests"), null));
    assertThat(mine.toString()).contains("Sefer yok");

    // Finansa iletilmiş talebi yalnız finans onaycısı reddeder.
    String second = submit(w, d, "TRIP", "250");
    as(w.t(), fleet, post(FLEET + "/advance-requests/" + second + "/forward"), null)
        .andExpect(status().isOk());
    as(w.t(), fleet, post(FLEET + "/advance-requests/" + second + "/reject"), Map.of("reason", "x"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ADVANCE_FINANCE_DECISION"));
    expectStatus(
        as(
            w.t(),
            approver,
            post(FLEET + "/advance-requests/" + second + "/reject"),
            Map.of("reason", "Bütçe")),
        "REJECTED");

    // Ofisten telefonla kayıt: kanal PHONE; sürücü kanalı ofisten girilemez.
    Map<String, Object> phone = new HashMap<>();
    phone.put("kind", "SALARY");
    phone.put("money", money("100"));
    phone.put("reason", "Acil");
    phone.put("channel", "PHONE");
    JsonNode byPhone =
        body(
            as(w.t(), fleet, post(FLEET + "/drivers/" + d.id() + "/advance-requests"), phone)
                .andExpect(status().isCreated()));
    assertThat(byPhone.get("channel").asText()).isEqualTo("PHONE");
    phone.put("channel", "DRIVER_WEB");
    as(w.t(), fleet, post(FLEET + "/drivers/" + d.id() + "/advance-requests"), phone)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CHANNEL_INVALID"));
    assertThat(
            body(as(w.t(), fleet, get(FLEET + "/drivers/" + d.id() + "/advance-requests"), null)))
        .hasSize(4);
    as(w.t(), d.token(), get(FLEET + "/advance-requests"), null).andExpect(status().isForbidden());

    // Sürücüye bağlı olmayan kullanıcı 403.
    owner(w.t(), get(DRIVER + "/advance-requests"), null)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("DRIVER_NOT_LINKED"));

    // Süzgeç ve facet.
    JsonNode rejected =
        body(as(w.t(), fleet, get(FLEET + "/advance-requests").param("status", "REJECTED"), null));
    assertThat(rejected.get("content")).hasSize(2);
    JsonNode facets =
        body(
            as(
                w.t(),
                fleet,
                get(FLEET + "/advance-requests/facets").param("facet", "status"),
                null));
    assertThat(facets.get(0).get("field").asText()).isEqualTo("status");
    assertThat(facets.get(0).get("values").findValuesAsText("value"))
        .contains("REJECTED", "CANCELLED", "SUBMITTED");
    as(w.t(), fleet, get(FLEET + "/advance-requests/facets").param("facet", "nope"), null)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("FACET_INVALID"));
  }

  @Test
  void directPaymentBelowLimitAboveNeedsApprovalAndLegacyEndpointUsesSameFlow() throws Exception {
    World w = world("adv-dir");
    Drv d = linkedDriver(w, "S1");
    String fleet = userWith(w.t(), "filo", FLEET_EDITOR);
    String payer = userWith(w.t(), "odeyen", PAYER);
    String company =
        body(mvc.perform(get("/api/v1/organization/branches/" + w.branch()).with(asOwner(w.t()))))
            .get("companyId")
            .asText();

    // Eşik ayarı yalnız finans onayıyla.
    Map<String, Object> limit = Map.of("autoLimit", "1000", "currency", "TRY");
    as(w.t(), payer, put(FLEET + "/advance-settings/" + company), limit)
        .andExpect(status().isForbidden());
    owner(w.t(), put(FLEET + "/advance-settings/" + company), limit).andExpect(status().isOk());

    Map<String, Object> pay = Map.of("fundAccountId", w.cash(), "date", TODAY.toString());
    String small = submit(w, d, "TRIP", "500");
    expectStatus(
        as(w.t(), payer, post(FLEET + "/advance-requests/" + small + "/pay"), pay), "PAID");
    String big = submit(w, d, "SALARY", "1500");
    as(w.t(), payer, post(FLEET + "/advance-requests/" + big + "/pay"), pay)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ADVANCE_APPROVAL_REQUIRED"));
    // Pasif fon 422; başka şirketin fonu 422.
    owner(w.t(), patch("/api/v1/finance/funds/" + w.cash() + "/active"), Map.of("active", false))
        .andExpect(status().isOk());
    owner(w.t(), post(FLEET + "/advance-requests/" + big + "/pay"), pay)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("FUND_INACTIVE"));
    owner(w.t(), patch("/api/v1/finance/funds/" + w.cash() + "/active"), Map.of("active", true))
        .andExpect(status().isOk());
    expectStatus(owner(w.t(), post(FLEET + "/advance-requests/" + big + "/pay"), pay), "PAID");
    assertThat(balance(w, d.accountId())).isEqualByComparingTo("2000");

    // Eski uç: aynı akış (OFFICE kanallı, PAID), yalnız ödeme izniyle.
    Map<String, Object> legacy =
        Map.of(
            "branchId",
            w.branch(),
            "fundAccountId",
            w.cash(),
            "money",
            money("70"),
            "date",
            TODAY.toString());
    as(w.t(), fleet, post(FLEET + "/drivers/" + d.id() + "/advances"), legacy)
        .andExpect(status().isForbidden());
    JsonNode given =
        body(
            as(w.t(), payer, post(FLEET + "/drivers/" + d.id() + "/advances"), legacy)
                .andExpect(status().isCreated()));
    assertThat(given.get("settlementId").asText()).isNotBlank();
    JsonNode office =
        body(
            as(
                w.t(),
                payer,
                get(FLEET + "/advance-requests/" + given.get("requestId").asText()),
                null));
    assertThat(office.get("channel").asText()).isEqualTo("OFFICE");
    assertThat(office.get("status").asText()).isEqualTo("PAID");

    // İş yeri sürücüden türetilir: farklı iş yeri 422.
    String second = newBranch(w.t(), "IKINCI");
    Map<String, Object> mismatch = new HashMap<>(legacy);
    mismatch.put("branchId", second);
    owner(w.t(), post(FLEET + "/drivers/" + d.id() + "/advances"), mismatch)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("DRIVER_BRANCH_MISMATCH"));
  }

  @Test
  void limitedUserSeesOnlyOwnBranchRequests() throws Exception {
    World w = world("adv-lim");
    String far = newBranch(w.t(), "UZAK");
    Drv near = linkedDriver(w, "S1");
    Drv away = linkedDriver(w, "S2", far);
    submit(w, near, "TRIP", "10");
    String farId = submit(w, away, "TRIP", "20");

    String limited = userWith(w.t(), "sinirli", FLEET_EDITOR);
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
    limited =
        login(w.t(), "sinirli@" + w.t() + ".test", PASSWORD, null).get("accessToken").asText();

    JsonNode list = body(as(w.t(), limited, get(FLEET + "/advance-requests"), null));
    assertThat(list.get("content")).hasSize(1);
    as(w.t(), limited, get(FLEET + "/advance-requests/" + farId), null)
        .andExpect(status().isForbidden());
    as(w.t(), limited, post(FLEET + "/advance-requests/" + farId + "/forward"), null)
        .andExpect(status().isForbidden());
    as(w.t(), limited, get(FLEET + "/drivers/" + away.id() + "/advance-requests"), null)
        .andExpect(status().isForbidden());
  }

  private String submit(World w, Drv d, String kind, String amount) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("kind", kind);
    body.put("money", money(amount));
    body.put("reason", "Gerekçe");
    return id(as(w.t(), d.token(), post(DRIVER + "/advance-requests"), body));
  }

  private void expectStatus(ResultActions actions, String expected) throws Exception {
    actions.andExpect(status().isOk()).andExpect(jsonPath("$.status").value(expected));
  }
}
