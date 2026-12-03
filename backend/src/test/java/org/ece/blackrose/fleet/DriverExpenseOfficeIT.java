package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

/**
 * P4b-B3: ofisten (telefon/ofis kanalı) sürücü masrafı, onayda sürücü carisine anında yazım (sefer
 * kapanışı yeniden yazmaz), sefersiz ve kapalı/iptal seferde "sefersiz onay", süzgeçli inceleme
 * listesi ve LIMITED kapsam.
 */
class DriverExpenseOfficeIT extends DriverAdvanceSupport {

  private static final String EXPENSES = "/api/v1/shipment/driver-expenses";
  private static final String SHIPMENTS = "/api/v1/shipment/shipments/";
  private static final Instant START = Instant.now().plus(2, ChronoUnit.DAYS);

  @Autowired JdbcTemplate jdbc;
  @Autowired TenantRepository tenants;

  @Test
  void ofisKaydiOnaydaCariyeHemenYazilirKapanisIkinciKayitUretmez() throws Exception {
    World w = world("dxo-post");
    Drv d = linkedDriver(w, "S1");
    String trip = trip(w, d.id(), "34DX01", START, START.plus(1, ChronoUnit.DAYS));

    Map<String, Object> body = office(d, "FUEL", "300", "PHONE");
    body.put("shipmentId", trip);
    body.put("receiptNo", "TEL-1");
    JsonNode saved = body(owner(w.t(), post(EXPENSES), body).andExpect(status().isCreated()));
    assertThat(saved.get("status").asText()).isEqualTo("PENDING");
    assertThat(saved.get("channel").asText()).isEqualTo("PHONE");
    assertThat(saved.get("receiptNo").asText()).isEqualTo("TEL-1");
    assertThat(saved.get("driverId").asText()).isEqualTo(d.id());
    assertThat(saved.get("shipmentNumber").isNull()).isFalse();
    assertThat(balance(w, d.accountId())).isEqualByComparingTo("0");

    expect(
        owner(w.t(), post(EXPENSES), office(d, "FUEL", "1", "DRIVER_PWA")), 400, "CHANNEL_INVALID");

    JsonNode approved =
        body(
            owner(w.t(), post(EXPENSES + "/" + saved.get("id").asText() + "/approve"), null)
                .andExpect(status().isOk()));
    assertThat(approved.get("status").asText()).isEqualTo("APPROVED");
    assertThat(approved.get("tripCostId").isNull()).isFalse();
    // Onay anında sürücü carisi ALACAK.
    assertThat(balance(w, d.accountId())).isEqualByComparingTo("-300");
    JsonNode cost = body(owner(w.t(), get(SHIPMENTS + trip + "/costs"), null)).get(0);
    assertThat(cost.get("status").asText()).isEqualTo("POSTED");

    // Sefer faturalanıp kapanınca ikinci kayıt oluşmaz.
    for (String next : List.of("LOADED", "IN_TRANSIT")) {
      owner(w.t(), post(SHIPMENTS + trip + "/status"), Map.of("status", next))
          .andExpect(status().isOk());
    }
    owner(
            w.t(),
            post(SHIPMENTS + trip + "/pod"),
            Map.of("recipientName", "Teslim Alan", "deliveredAt", Instant.now().toString()))
        .andExpect(status().isOk());
    owner(w.t(), post(SHIPMENTS + trip + "/status"), Map.of("status", "DELIVERED"))
        .andExpect(status().isOk());
    owner(
            w.t(),
            post(SHIPMENTS + trip + "/invoice"),
            Map.of("invoiceDate", TODAY.toString(), "dueDate", TODAY.plusDays(20).toString()))
        .andExpect(status().isCreated());
    owner(
            w.t(),
            post(SHIPMENTS + trip + "/close"),
            Map.of("date", TODAY.toString(), "dueDate", TODAY.plusDays(20).toString()))
        .andExpect(status().isOk());
    assertThat(balance(w, d.accountId())).isEqualByComparingTo("-300");

    // Sefersiz ofis masrafı (araçla) onayda DRIVER_EXPENSE kaynağıyla yazılır.
    Map<String, Object> plain = office(d, "TOLL", "80", "OFFICE");
    plain.put("vehicleId", vehicle(w, "34DX02"));
    String plainId = id(owner(w.t(), post(EXPENSES), plain));
    JsonNode plainApproved =
        body(
            owner(w.t(), post(EXPENSES + "/" + plainId + "/approve"), null)
                .andExpect(status().isOk()));
    assertThat(plainApproved.get("tripCostId").isNull()).isTrue();
    assertThat(plainApproved.get("vehiclePlate").asText()).isEqualTo("34DX02");
    assertThat(balance(w, d.accountId())).isEqualByComparingTo("-380");
  }

  /**
   * 2026-12-03 operasyondan hızlı masraf: {@code approve=true} kayıtla birlikte onaylar, {@code
   * shares} aynı işlemde paylaştırır (sürücü payı sürücü carisine borç, müşteri payı açık). Pay
   * toplamı tutmazsa masraf da kaydedilmez; onaysız pay 400.
   */
  @Test
  void hizliMasrafOnayVePaylaTekIslemde() throws Exception {
    World w = world("dxo-quick");
    Drv d = linkedDriver(w, "S1");
    String trip = trip(w, d.id(), "34DX09", START, START.plus(1, ChronoUnit.DAYS));

    Map<String, Object> unapproved = office(d, "OTHER", "300", "PHONE");
    unapproved.put("shipmentId", trip);
    unapproved.put("shares", List.of(Map.of("party", "DRIVER", "driverId", d.id(), "amount", 100)));
    expect(owner(w.t(), post(EXPENSES), unapproved), 400, "SHARES_REQUIRE_APPROVAL");

    Map<String, Object> tooMuch = office(d, "OTHER", "300", "PHONE");
    tooMuch.put("shipmentId", trip);
    tooMuch.put("approve", true);
    tooMuch.put("shares", List.of(Map.of("party", "DRIVER", "driverId", d.id(), "amount", 400)));
    owner(w.t(), post(EXPENSES), tooMuch).andExpect(status().is4xxClientError());
    assertThat(balance(w, d.accountId())).isEqualByComparingTo("0");
    assertThat(body(owner(w.t(), get(SHIPMENTS + trip + "/costs"), null))).isEmpty();

    Map<String, Object> quick = office(d, "OTHER", "300", "PHONE");
    quick.put("shipmentId", trip);
    quick.put("approve", true);
    quick.put(
        "shares",
        List.of(
            Map.of("party", "DRIVER", "driverId", d.id(), "amount", 100),
            Map.of("party", "CUSTOMER")));
    JsonNode saved = body(owner(w.t(), post(EXPENSES), quick).andExpect(status().isCreated()));
    assertThat(saved.get("status").asText()).isEqualTo("APPROVED");
    String tripCost = saved.get("tripCostId").asText();
    // Masraf sürücüye 300 alacak, sürücü payı 100 borç.
    assertThat(balance(w, d.accountId())).isEqualByComparingTo("-200");
    JsonNode set =
        body(
            owner(
                    w.t(),
                    get("/api/v1/costs/shares")
                        .param("sourceType", "TRIP_COST")
                        .param("sourceId", tripCost),
                    null)
                .andExpect(status().isOk()));
    assertThat(set.get("shares")).hasSize(2);
    // Sürücü payı kârdan düşer (geri kazanım), müşteri payı tahmini gelirdir.
    JsonNode profit = body(owner(w.t(), get(SHIPMENTS + trip + "/profit"), null));
    boolean recovered = false;
    for (JsonNode share : profit.get("costBreakdown")) {
      if (share.get("kind").asText().equals("RECOVERED")) {
        recovered = share.get("costTl").decimalValue().compareTo(new BigDecimal("-100")) == 0;
      }
    }
    assertThat(recovered).isTrue();
  }

  /**
   * Kabul 4: sürücü masrafı sürücünün şirketinde kalır. Sefersiz onay sürücünün iş yeriyle yazılır;
   * başka şirketin seferine bağlı masraf onayı 422 COMPANY_MISMATCH.
   */
  @Test
  void baskaSirketMasrafiSurucununSirketindeKalirYaDa422() throws Exception {
    World w = world("dxo-co");
    String companyB =
        id(
            owner(
                w.t(),
                post("/api/v1/organization/companies"),
                Map.of(
                    "code",
                    "SIR2",
                    "title",
                    "Beta Lojistik AS",
                    "shortName",
                    "Beta",
                    "taxIdType",
                    "VKN")));
    String branchB =
        id(
            owner(
                w.t(),
                post("/api/v1/organization/branches"),
                Map.of("code", "B1", "name", "B1 Merkez", "companyId", companyB)));
    Drv d = linkedDriver(w, "S1");
    String s = "\"" + tenants.findByCode(w.t()).orElseThrow().getSchemaName() + "\"";
    String companyA =
        jdbc.queryForObject(
            "select company_id::text from " + s + ".branch where id = ?::uuid",
            String.class,
            w.branch());

    // Kapalı seferin (B şirketi iş yeri) masrafı sefersiz onaylanınca A'da yazılır.
    String trip = trip(w, d.id(), "34DX09", START, START.plus(1, ChronoUnit.DAYS));
    String locked = pwaExpense(w, d, trip, "40");
    owner(w.t(), post(SHIPMENTS + trip + "/status"), Map.of("status", "CANCELLED"))
        .andExpect(status().isOk());
    jdbc.update(
        "update "
            + s
            + ".driver_expense set branch_id = ?::uuid, company_id = ?::uuid"
            + " where id = ?::uuid",
        branchB,
        companyB,
        locked);
    owner(w.t(), post(EXPENSES + "/" + locked + "/approve"), Map.of("withoutTrip", true))
        .andExpect(status().isOk());
    assertThat(
            jdbc.queryForList(
                "select company_id::text from "
                    + s
                    + ".account_transaction where account_id = ?::uuid",
                String.class,
                d.accountId()))
        .containsOnly(companyA);

    // Açık sefere bağlı masraf: sürücü B şirketine taşınmışsa onay reddedilir, hiçbir şey yazılmaz.
    String open = trip(w, d.id(), "34DX10", START, START.plus(1, ChronoUnit.DAYS));
    String onTrip = pwaExpense(w, d, open, "60");
    jdbc.update(
        "update " + s + ".driver set branch_id = ?::uuid where id = ?::uuid", branchB, d.id());
    expect(owner(w.t(), post(EXPENSES + "/" + onTrip + "/approve"), null), 422, "COMPANY_MISMATCH");
    assertThat(body(owner(w.t(), get(SHIPMENTS + open + "/costs"), null))).isEmpty();
    assertThat(balance(w, d.accountId())).isEqualByComparingTo("-40");
  }

  @Test
  void iptalSefereOnay409SefersizOnaylaYoluyla() throws Exception {
    World w = world("dxo-cancel");
    Drv d = linkedDriver(w, "S1");
    String trip = trip(w, d.id(), "34DX03", START, START.plus(1, ChronoUnit.DAYS));
    String expenseId = pwaExpense(w, d, trip, "150");
    owner(w.t(), post(SHIPMENTS + trip + "/status"), Map.of("status", "CANCELLED"))
        .andExpect(status().isOk());

    expect(
        owner(w.t(), post(EXPENSES + "/" + expenseId + "/approve"), null),
        409,
        "SHIPMENT_NOT_EDITABLE");
    JsonNode approved =
        body(
            owner(w.t(), post(EXPENSES + "/" + expenseId + "/approve"), Map.of("withoutTrip", true))
                .andExpect(status().isOk()));
    assertThat(approved.get("status").asText()).isEqualTo("APPROVED");
    assertThat(approved.get("tripCostId").isNull()).isTrue();
    assertThat(approved.get("channel").asText()).isEqualTo("DRIVER_PWA");
    assertThat(balance(w, d.accountId())).isEqualByComparingTo("-150");
    assertThat(body(owner(w.t(), get(SHIPMENTS + trip + "/costs"), null))).isEmpty();
  }

  @Test
  void incelemeListesiSuzgeclerFacetVeKapsam() throws Exception {
    World w = world("dxo-list");
    String far = newBranch(w.t(), "UZAK");
    Drv near = linkedDriver(w, "S1");
    Drv away = linkedDriver(w, "S2", far);
    String trip = trip(w, near.id(), "34DX04", START, START.plus(1, ChronoUnit.DAYS));
    String onTrip = pwaExpense(w, near, trip, "100");
    String nearToll = id(owner(w.t(), post(EXPENSES), office(near, "TOLL", "20", "OFFICE")));
    String farToll = id(owner(w.t(), post(EXPENSES), office(away, "TOLL", "30", "PHONE")));
    owner(w.t(), post(EXPENSES + "/" + nearToll + "/approve"), null).andExpect(status().isOk());

    assertThat(ids(list(w, null, Map.of()))).containsExactlyInAnyOrder(onTrip, farToll);
    assertThat(ids(list(w, null, Map.of("status", List.of("PENDING", "APPROVED")))))
        .containsExactlyInAnyOrder(onTrip, nearToll, farToll);
    assertThat(ids(list(w, null, Map.of("status", List.of("PENDING", "APPROVED"), "kind", "TOLL"))))
        .containsExactlyInAnyOrder(nearToll, farToll);
    assertThat(
            ids(
                list(
                    w,
                    null,
                    Map.of("status", List.of("APPROVED", "PENDING"), "driverId", near.id()))))
        .containsExactlyInAnyOrder(onTrip, nearToll);
    assertThat(ids(list(w, null, Map.of("shipmentId", trip)))).containsExactly(onTrip);
    assertThat(ids(list(w, null, Map.of("search", "sürücü s2")))).containsExactly(farToll);
    assertThat(
            ids(
                list(
                    w,
                    null,
                    Map.of(
                        "from", TODAY.plusDays(1).toString(),
                        "status", List.of("PENDING", "APPROVED")))))
        .isEmpty();
    owner(w.t(), get(EXPENSES).param("sort", "amount,desc"), null)
        .andExpect(status().isBadRequest());

    JsonNode facets =
        body(owner(w.t(), get(EXPENSES + "/facets").param("status", "PENDING"), null));
    JsonNode kind = facet(facets, "kind");
    assertThat(kind.get("values")).hasSize(2);
    JsonNode statusFacet = facet(facets, "status");
    assertThat(statusFacet.get("values")).hasSize(2); // kendi alanı hariç sayılır
    expect(
        owner(w.t(), get(EXPENSES + "/facets").param("facet", "yok"), null), 400, "FACET_INVALID");

    // LIMITED kullanıcı yalnız kendi iş yerinin (sefersiz: sürücünün iş yerinin) masrafını görür.
    String limited = limitedUser(w, "sinirli", Set.of("SHIPMENT_VIEW", "SHIPMENT_DISPATCH"));
    JsonNode scoped =
        body(as(w.t(), limited, get(EXPENSES).param("status", "PENDING", "APPROVED"), null));
    assertThat(ids(scoped)).containsExactlyInAnyOrder(onTrip, nearToll);
    as(w.t(), limited, post(EXPENSES + "/" + farToll + "/approve"), null)
        .andExpect(status().isForbidden());
    as(w.t(), limited, post(EXPENSES), office(away, "TOLL", "5", "OFFICE"))
        .andExpect(status().isForbidden());

    // İzinsiz kullanıcı ofis kaydı yapamaz.
    String viewer = userWith(w.t(), "izleyici", Set.of("SHIPMENT_VIEW"));
    as(w.t(), viewer, post(EXPENSES), office(near, "TOLL", "5", "OFFICE"))
        .andExpect(status().isForbidden());
  }

  // --- yardımcılar

  private static Map<String, Object> office(Drv d, String kind, String amount, String channel) {
    Map<String, Object> body = new HashMap<>();
    body.put("driverId", d.id());
    body.put("kind", kind);
    body.put("money", money(amount));
    body.put("date", TODAY.toString());
    body.put("channel", channel);
    return body;
  }

  private String pwaExpense(World w, Drv d, String trip, String amount) throws Exception {
    return body(mvc.perform(
                multipart("/api/v1/driver/trips/" + trip + "/expenses")
                    .param("clientId", UUID.randomUUID().toString())
                    .param("kind", "FUEL")
                    .param("amount", amount)
                    .param("currency", "TRY")
                    .param("date", TODAY.toString())
                    .with(user(w.t(), d.token())))
            .andExpect(status().isOk()))
        .get("id")
        .asText();
  }

  private JsonNode list(World w, String token, Map<String, Object> params) throws Exception {
    var request = get(EXPENSES).param("size", "50");
    params.forEach(
        (key, value) -> {
          if (value instanceof List<?> values) {
            request.param(key, values.stream().map(Object::toString).toArray(String[]::new));
          } else {
            request.param(key, value.toString());
          }
        });
    ResultActions result =
        token == null ? owner(w.t(), request, null) : as(w.t(), token, request, null);
    return body(result.andExpect(status().isOk()));
  }

  private static List<String> ids(JsonNode page) {
    List<String> ids = new ArrayList<>();
    page.get("content").forEach(row -> ids.add(row.get("id").asText()));
    return ids;
  }

  private static JsonNode facet(JsonNode facets, String field) {
    for (JsonNode facet : facets) {
      if (field.equals(facet.get("field").asText())) {
        return facet;
      }
    }
    throw new IllegalStateException("facet yok: " + field);
  }

  /** Verilen izinlerle ve yalnız varsayılan iş yeri kapsamıyla kullanıcı. */
  private String limitedUser(World w, String name, Set<String> permissions) throws Exception {
    userWith(w.t(), name, permissions);
    String userId = null;
    for (JsonNode u :
        body(owner(w.t(), get("/api/v1/identity/users").param("size", "100"), null))
            .get("content")) {
      if (u.get("email").asText().startsWith(name + "@")) {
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
    return login(w.t(), name + "@" + w.t() + ".test", PASSWORD, null).get("accessToken").asText();
  }

  private static void expect(ResultActions actions, int status, String code) throws Exception {
    actions.andExpect(status().is(status)).andExpect(jsonPath("$.code").value(code));
  }
}
