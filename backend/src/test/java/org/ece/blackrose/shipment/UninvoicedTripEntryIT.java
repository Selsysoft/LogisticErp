package org.ece.blackrose.shipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.finance.SettlementTestSupport;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/**
 * P9-B5 (1.31, 1.37, 1.36): iptal edilmemiş (faturalı ya da kapanmış olsa da) sefere gider eklenir;
 * fatura önizlemesi yazmaz; başka iş yerindeki mükerrer sefer uyarısı onayla geçer; kısıtlı
 * kullanıcı denetim günlüğünde ve CRM'de yalnız kendi iş yerini görür.
 */
class UninvoicedTripEntryIT extends SettlementTestSupport {

  private static final String SHIPMENT = "/api/v1/shipment";

  private record Trip(String id, String leg) {}

  @Test
  void kapaliFaturasizSefereGiderEklenirFaturaliyaEklenmez() throws Exception {
    World w = world("p9b5a");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID fuel = account(w, AccountType.SUPPLIER, null);
    Trip trip = trip(w, customer, w.a1(), Instant.now().plus(1, ChronoUnit.DAYS));
    deliver(w, trip);
    invoice(w, trip).andExpect(status().isCreated());

    // Faturalı (INVOICED) sefere gider eklenir; kapanışta cariye yazılır.
    addCost(w, trip, fuel).andExpect(status().isCreated());
    close(w, trip).andExpect(status().isOk());
    assertThat(accountNet(w, fuel)).isEqualByComparingTo("-300");
    // Kapanmış sefere de eklenir (1.31); cariye bağlı gider açık kalır, onay kutusundan onaylanır.
    addCost(w, trip, fuel).andExpect(status().isCreated());
    assertThat(
            count(
                w,
                "select count(*) from %s.trip_cost where shipment_id = ?::uuid and kind = 'FUEL'",
                trip.id()))
        .isEqualTo(2);
    assertThat(
            count(
                w,
                "select count(*) from %s.trip_cost where shipment_id = ?::uuid and status = 'OPEN'",
                trip.id()))
        .isEqualTo(1);
    assertThat(accountNet(w, fuel)).isEqualByComparingTo("-300");
  }

  @Test
  void faturaOnizlemesiYazmaz() throws Exception {
    World w = world("p9b5b");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    Trip trip = trip(w, customer, w.a1(), Instant.now().plus(1, ChronoUnit.DAYS));
    // Teslim edilmemiş sefer önizlenmez (fatura kuralıyla aynı).
    expect(preview(w, null, trip), 409, "INVOICE_NOT_ALLOWED");
    deliver(w, trip);
    sendJson(
            w.t(),
            null,
            put(SHIPMENT + "/shipments/" + trip.id() + "/waiting"),
            Map.of("hours", "2", "hourlyRate", "50"))
        .andExpect(status().isOk());

    JsonNode body = body(preview(w, null, trip).andExpect(status().isOk()));
    assertThat(body.get("shipmentId").asText()).isEqualTo(trip.id());
    assertThat(body.get("currency").asText()).isEqualTo("TRY");
    List<String> kinds = new ArrayList<>();
    body.get("lines").forEach(line -> kinds.add(line.get("kind").asText()));
    assertThat(kinds).containsExactly("FREIGHT", "CHARGE");
    assertThat(amount(body.get("lines").get(0), "net")).isEqualByComparingTo("1000");
    assertThat(amount(body.get("lines").get(1), "net")).isEqualByComparingTo("100");
    assertThat(amount(body, "net")).isEqualByComparingTo("1100");
    assertThat(amount(body, "total"))
        .isEqualByComparingTo(
            amount(body, "net").add(amount(body, "vat")).subtract(amount(body, "withholding")));

    // Hiçbir şey yazılmadı: fatura, cari hareketi yok; sefer teslimde.
    assertThat(
            count(
                w,
                "select count(*) from %s.freight_invoice where shipment_id = ?::uuid",
                trip.id()))
        .isZero();
    assertThat(accountNet(w, customer)).isEqualByComparingTo("0");
    assertThat(tripStatus(w, trip)).isEqualTo("DELIVERED");

    // Doğrulama ve yetki.
    expect(
        sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/shipments/" + trip.id() + "/invoice/preview"),
            Map.of("invoiceDate", TODAY.toString(), "dueDate", TODAY.minusDays(1).toString())),
        400,
        "INVOICE_DATES_INVALID");
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/shipments/" + trip.id() + "/invoice/preview"),
            Map.of("dueDate", TODAY.toString()))
        .andExpect(status().isBadRequest());
    String viewer = customRoleUser(w, "ONZ_VIEW", List.of("SHIPMENT_VIEW"), null);
    preview(w, viewer, trip).andExpect(status().isForbidden());
    // Mali izni olmayan faturacı kalemleri görür, tutarları görmez.
    String invoicer =
        customRoleUser(w, "ONZ_INV", List.of("SHIPMENT_VIEW", "SHIPMENT_INVOICE"), null);
    JsonNode masked = body(preview(w, invoicer, trip).andExpect(status().isOk()));
    assertThat(masked.get("lines")).hasSize(2);
    assertThat(masked.get("total").isNull()).isTrue();
    assertThat(masked.get("lines").get(0).get("net").isNull()).isTrue();
    // Başka iş yerinin kısıtlı kullanıcısı önizleyemez.
    String other =
        customRoleUser(w, "ONZ_LIM", List.of("SHIPMENT_VIEW", "SHIPMENT_INVOICE"), w.a2());
    expect(preview(w, other, trip), 403, "BRANCH_OUT_OF_SCOPE");
  }

  @Test
  void baskaIsYerindeMukerrerSeferUyarisiOnaylaGecer() throws Exception {
    World w = world("p9b5c");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    Instant day = Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
    createTrip(w, null, tripBody(customer, w.a1(), day, null)).andExpect(status().isCreated());

    // Aynı iş yerinde aynı gün aynı müşteri + güzergâh uyarı vermez.
    createTrip(w, null, tripBody(customer, w.a1(), day, null)).andExpect(status().isCreated());

    // Başka iş yerinde: 409, ayrıntıda iş yeri adı; kayıt açılmaz.
    ResultActions warned = createTrip(w, null, tripBody(customer, w.a2(), day, null));
    expect(warned, 409, "DUPLICATE_TRIP_OTHER_BRANCH");
    JsonNode error = body(warned);
    assertThat(error.get("details").get(0).asText()).isEqualTo("branch=A1 Merkez");
    assertThat(trips(w, w.a2())).isZero();
    // Onayla tekrar: geçer.
    createTrip(w, null, tripBody(customer, w.a2(), day, true)).andExpect(status().isCreated());
    assertThat(trips(w, w.a2())).isEqualTo(1);

    // Farklı gün, farklı güzergâh ya da iptal edilmiş sefer uyarı vermez.
    createTrip(w, null, tripBody(customer, w.b1(), day.plus(2, ChronoUnit.DAYS), null))
        .andExpect(status().isCreated());
    Map<String, Object> reversed = tripBody(customer, w.b1(), day, null);
    reversed.put("origin", "Ankara");
    reversed.put("destination", "İstanbul");
    createTrip(w, null, reversed).andExpect(status().isCreated());
    // Büyük/küçük harf ve boşluk farkı aynı şehirdir.
    Map<String, Object> spaced = tripBody(customer, w.b1(), day, null);
    spaced.put("origin", " istanbul ");
    expect(createTrip(w, null, spaced), 409, "DUPLICATE_TRIP_OTHER_BRANCH");
    update(w, "update %s.shipment set status = 'CANCELLED' where branch_id <> ?::uuid", w.b1());
    createTrip(w, null, tripBody(customer, w.b1(), day, null)).andExpect(status().isCreated());
  }

  @Test
  void kisitliKullaniciDenetimVeCrmdeKendiIsYeriniGorur() throws Exception {
    World w = world("p9b5d");
    List<String> permissions = List.of("AUDIT_VIEW", "CRM_VIEW");
    String own = customRoleUser(w, "DNT_A1", permissions, w.a1());
    String other = customRoleUser(w, "DNT_A2", permissions, w.a2());
    String ownEmail = "dnt_a1@" + w.t() + ".test";
    String otherEmail = "dnt_a2@" + w.t() + ".test";

    // Denetim günlüğü: kendi iş yerindeki kullanıcıların kayıtları; patron ve A2 görünmez.
    List<String> actors = new ArrayList<>();
    for (JsonNode row :
        body(send(w.t(), own, get("/api/v1/identity/audit-logs").param("size", "200"))
                .andExpect(status().isOk()))
            .get("content")) {
      actors.add(row.path("actorEmail").asText(null));
    }
    assertThat(actors).isNotEmpty().allMatch(ownEmail::equals);
    JsonNode facets =
        body(
            send(w.t(), own, get("/api/v1/identity/audit-logs/facets")).andExpect(status().isOk()));
    for (JsonNode facet : facets) {
      if ("actor".equals(facet.get("field").asText())) {
        assertThat(facet.get("values")).hasSize(1);
        assertThat(facet.get("values").get(0).get("value").asText()).isEqualTo(ownEmail);
      }
    }
    // Patron (ALL) hepsini görür.
    List<String> all = new ArrayList<>();
    for (JsonNode row :
        body(send(w.t(), null, get("/api/v1/identity/audit-logs").param("size", "200"))
                .andExpect(status().isOk()))
            .get("content")) {
      all.add(row.path("actorEmail").asText(null));
    }
    assertThat(all).contains(ownEmail, otherEmail);

    // CRM: şubesiz (ortak) ve kendi iş yerinin carisi görünür, başka iş yerininki görünmez.
    UUID shared = account(w, AccountType.CUSTOMER, null);
    UUID mine = account(w, AccountType.CUSTOMER, null);
    UUID theirs = account(w, AccountType.CUSTOMER, null);
    update(w, "update %s.account set branch_id = ?::uuid where id = ?", w.a1(), mine);
    update(w, "update %s.account set branch_id = ?::uuid where id = ?", w.a2(), theirs);
    List<String> visible = customers(w, own, null);
    assertThat(visible).contains(shared.toString(), mine.toString());
    assertThat(visible).doesNotContain(theirs.toString());
    // Segment süzgeçli yolda da aynı kapsam.
    assertThat(customers(w, own, "YOK")).isEmpty();
    send(w.t(), own, get("/api/v1/crm/customers/" + mine)).andExpect(status().isOk());
    expect(send(w.t(), own, get("/api/v1/crm/customers/" + theirs)), 404, "ACCOUNT_NOT_FOUND");
    send(w.t(), other, get("/api/v1/crm/customers/" + theirs)).andExpect(status().isOk());
    assertThat(customers(w, null, null))
        .contains(shared.toString(), mine.toString(), theirs.toString());

    // Cari kimliği alan CRM uçları da aynı kapsamda: kişiler, etkinlikler, fırsatlar.
    for (UUID account : List.of(mine, theirs)) {
      sendJson(
              w.t(),
              null,
              post("/api/v1/crm/customers/" + account + "/contacts"),
              Map.of("fullName", "Kişi " + account, "phone", "5550000000"))
          .andExpect(status().isCreated());
      sendJson(
              w.t(),
              null,
              post("/api/v1/crm/activities"),
              Map.of("accountId", account.toString(), "type", "NOTE", "subject", "Not"))
          .andExpect(status().isCreated());
      sendJson(
              w.t(),
              null,
              post("/api/v1/crm/opportunities"),
              Map.of(
                  "accountId",
                  account.toString(),
                  "title",
                  "Fırsat " + account,
                  "money",
                  Map.of("amount", "100", "currency", "TRY")))
          .andExpect(status().isCreated());
    }
    String theirOpportunity =
        (String)
            row(w, "select id::text as id from %s.opportunity where account_id = ?", theirs)
                .get("id");
    send(w.t(), own, get("/api/v1/crm/customers/" + mine + "/contacts")).andExpect(status().isOk());
    expect(
        send(w.t(), own, get("/api/v1/crm/customers/" + theirs + "/contacts")),
        404,
        "ACCOUNT_NOT_FOUND");
    expect(
        send(w.t(), own, get("/api/v1/crm/customers/" + theirs + "/activities")),
        404,
        "ACCOUNT_NOT_FOUND");
    expect(
        send(w.t(), own, get("/api/v1/crm/opportunities/" + theirOpportunity + "/history")),
        404,
        "OPPORTUNITY_NOT_FOUND");
    List<String> ownOpportunities = new ArrayList<>();
    for (JsonNode row :
        body(send(w.t(), own, get("/api/v1/crm/opportunities").param("size", "200"))
                .andExpect(status().isOk()))
            .get("content")) {
      ownOpportunities.add(row.get("accountId").asText());
    }
    assertThat(ownOpportunities).containsExactly(mine.toString());
    // Patron hepsini görür.
    assertThat(
            body(send(w.t(), null, get("/api/v1/crm/opportunities").param("size", "200"))
                    .andExpect(status().isOk()))
                .get("content"))
        .hasSize(2);
    send(w.t(), other, get("/api/v1/crm/customers/" + theirs + "/contacts"))
        .andExpect(status().isOk());
  }

  // --- yardımcılar

  private static BigDecimal amount(JsonNode node, String field) {
    return new BigDecimal(node.get(field).get("amount").asText());
  }

  private List<String> customers(World w, String token, String segment) throws Exception {
    var request = get("/api/v1/crm/customers").param("size", "200");
    if (segment != null) {
      request.param("segment", segment);
    }
    List<String> ids = new ArrayList<>();
    for (JsonNode row :
        body(send(w.t(), token, request).andExpect(status().isOk())).get("content")) {
      ids.add(row.get("id").asText());
    }
    return ids;
  }

  /** Özel rol + kullanıcı; {@code branch} doluysa LIMITED kapsam. Token döner. */
  private String customRoleUser(World w, String code, List<String> permissions, String branch)
      throws Exception {
    id(
        sendJson(
            w.t(),
            null,
            post("/api/v1/identity/roles"),
            Map.of(
                "code",
                code,
                "name",
                "Rol " + code,
                "priority",
                5,
                "landingPath",
                "/operations",
                "permissions",
                permissions)));
    return branch == null
        ? userWithRole(w, code.toLowerCase(), code)
        : limitedUser(w, code.toLowerCase(), code, List.of(branch));
  }

  private long trips(World w, String branch) {
    return count(w, "select count(*) from %s.shipment where branch_id = ?::uuid", branch);
  }

  private String tripStatus(World w, Trip trip) {
    return (String)
        row(w, "select status from %s.shipment where id = ?::uuid", trip.id()).get("status");
  }

  private ResultActions preview(World w, String token, Trip trip) throws Exception {
    return sendJson(
        w.t(),
        token,
        post(SHIPMENT + "/shipments/" + trip.id() + "/invoice/preview"),
        Map.of("invoiceDate", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString()));
  }

  private ResultActions invoice(World w, Trip trip) throws Exception {
    return sendJson(
        w.t(),
        null,
        post(SHIPMENT + "/shipments/" + trip.id() + "/invoice"),
        Map.of("invoiceDate", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString()));
  }

  private ResultActions close(World w, Trip trip) throws Exception {
    return sendJson(
        w.t(),
        null,
        post(SHIPMENT + "/shipments/" + trip.id() + "/close"),
        Map.of("date", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString()));
  }

  private ResultActions addCost(World w, Trip trip, UUID account) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("kind", "FUEL");
    body.put("accountId", account.toString());
    body.put("money", Map.of("amount", "300", "currency", "TRY"));
    body.put("date", TODAY.toString());
    return sendJson(w.t(), null, post(SHIPMENT + "/shipments/" + trip.id() + "/costs"), body);
  }

  private void deliver(World w, Trip trip) throws Exception {
    String base = SHIPMENT + "/shipments/" + trip.id();
    for (String target : List.of("PLANNED", "LOADED", "IN_TRANSIT")) {
      sendJson(w.t(), null, post(base + "/status"), Map.of("status", target))
          .andExpect(status().isOk());
    }
    sendJson(
            w.t(),
            null,
            post(base + "/pod"),
            Map.of("recipientName", "Teslim Alan", "deliveredAt", Instant.now().toString()))
        .andExpect(status().isOk());
    sendJson(w.t(), null, post(base + "/status"), Map.of("status", "DELIVERED"))
        .andExpect(status().isOk());
  }

  private Map<String, Object> tripBody(
      UUID customer, String branch, Instant start, Boolean confirmDuplicate) {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer.toString());
    body.put("branchId", branch);
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", start.toString());
    body.put("plannedDelivery", start.plus(2, ChronoUnit.DAYS).toString());
    body.put("manualNet", "1000");
    body.put("currency", "TRY");
    body.put("cargo", List.of(Map.of("description", "Kumaş", "weightKg", "500")));
    if (confirmDuplicate != null) {
      body.put("confirmDuplicate", confirmDuplicate);
    }
    return body;
  }

  private ResultActions createTrip(World w, String token, Map<String, Object> body)
      throws Exception {
    return sendJson(w.t(), token, post(SHIPMENT + "/shipments"), body);
  }

  private Trip trip(World w, UUID customer, String branch, Instant start) throws Exception {
    JsonNode shipment =
        body(
            createTrip(
                    w,
                    null,
                    tripBody(customer, branch, start.truncatedTo(ChronoUnit.SECONDS), null))
                .andExpect(status().isCreated()));
    Trip trip =
        new Trip(shipment.get("id").asText(), shipment.get("legs").get(0).get("id").asText());
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/legs/" + trip.leg() + "/assign"),
            Map.of(
                "carrierAccountId",
                account(w, AccountType.CARRIER, null).toString(),
                "carrierCost",
                Map.of("amount", "600", "currency", "TRY")))
        .andExpect(status().isOk());
    return trip;
  }
}
