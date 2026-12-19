package org.ece.blackrose.shipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.ece.blackrose.finance.SettlementTestSupport;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.shipment.service.TripFinanceService;
import org.ece.blackrose.tenant.TenantContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * P5-B6 (DA 1.10): sefer gideri ONAYLANDIĞI ANDA tedarikçi/taşeron carisine yazılır; müşteri
 * faturası ya da kapanış beklenmez. Kapanış aynı gideri ikinci kez yazmaz, eksikleri listeler ama
 * engellemez; ret/iptal ters kayıttır.
 */
class TripCostApprovalIT extends SettlementTestSupport {

  private static final String SHIPMENT = "/api/v1/shipment";

  private record Trip(String id, String leg) {}

  @Test
  void onaylananTaseronBedeliFaturasizCaridedirKapanisIkinciKezYazmazEksikleriListeler()
      throws Exception {
    World w = world("tca1");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID carrier = account(w, AccountType.CARRIER, null);
    UUID fuel = account(w, AccountType.SUPPLIER, null);
    Trip trip = carrierTrip(w, customer, carrier);
    String subcontract = openCostOf(w, trip, "SUBCONTRACTOR");
    String fuelCost = addCost(w, trip, "FUEL", fuel, "500");
    // Girilen ama onaylanmamış gider cariye yazılmaz.
    assertThat(accountNet(w, carrier)).isEqualByComparingTo("0");
    assertThat(accountNet(w, fuel)).isEqualByComparingTo("0");

    // (1) Onay anında taşeron carisinde; sefer faturasız (teklif durumunda).
    JsonNode approved = body(approve(w, null, subcontract).andExpect(status().isOk()));
    assertThat(approved.get("status").asText()).isEqualTo("POSTED");
    assertThat(accountNet(w, carrier)).isEqualByComparingTo("-1000");
    assertThat(
            count(
                w,
                "select count(*) from %s.freight_invoice where shipment_id = ?::uuid",
                trip.id()))
        .isZero();
    assertThat(plans(w, carrier)).isEqualTo(1);
    // Tekrar onay çift kayıt üretmez.
    approve(w, null, subcontract).andExpect(status().isOk());
    assertThat(ledgerRows(w, subcontract)).isEqualTo(1);
    assertThat(plans(w, carrier)).isEqualTo(1);
    approve(w, null, fuelCost).andExpect(status().isOk());
    assertThat(accountNet(w, fuel)).isEqualByComparingTo("-500");

    // (2) Kapanış onaylanmış gideri ikinci kez yazmaz; ödeme planı da yinelenmez.
    deliver(w, trip);
    invoice(w, trip).andExpect(status().isCreated());
    JsonNode closed = body(close(w, trip).andExpect(status().isOk()));
    // (4) Eksikler kapanışı engellemez, kapanış kaydında listelenir.
    assertThat(closed.get("status").asText()).isEqualTo("CLOSED");
    assertThat(ledgerRows(w, subcontract)).isEqualTo(1);
    assertThat(ledgerRows(w, fuelCost)).isEqualTo(1);
    assertThat(accountNet(w, carrier)).isEqualByComparingTo("-1000");
    assertThat(accountNet(w, fuel)).isEqualByComparingTo("-500");
    assertThat(plans(w, carrier)).isEqualTo(1);
    assertThat(plans(w, fuel)).isEqualTo(1);
    String note = closeNote(w, trip);
    assertThat(note).startsWith("Eksiklerle kapandı:").contains("Fatura belgesi yok");
  }

  @Test
  void kapanisOnaylanmamisGideriYazarEksikYoksaNotBos() throws Exception {
    World w = world("tca2");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID carrier = account(w, AccountType.CARRIER, null);
    Trip trip = carrierTrip(w, customer, carrier);
    String subcontract = openCostOf(w, trip, "SUBCONTRACTOR");
    deliver(w, trip);
    invoice(w, trip).andExpect(status().isCreated());
    // Teslim ve fatura belgesi kuralları kapalı: eksik kalmaz.
    sendJson(
            w.t(),
            null,
            put("/api/v1/settings/completeness-rules"),
            Map.of(
                "rules",
                List.of(
                    Map.of("code", "INVOICE_DOCUMENT_MISSING", "enabled", false),
                    Map.of("code", "POD_MISSING", "enabled", false))))
        .andExpect(status().isOk());
    close(w, trip).andExpect(status().isOk());
    // Kapanışa kadar onaylanmamış gider kapanışta bir kez yazılır (eski akış korunur).
    assertThat(ledgerRows(w, subcontract)).isEqualTo(1);
    assertThat(accountNet(w, carrier)).isEqualByComparingTo("-1000");
    assertThat(closeNote(w, trip)).isNull();
    // Kapanmış sefer yeniden kapatılınca bir şey yazılmaz; onay da çift kayıt üretmez.
    close(w, trip).andExpect(status().isOk());
    approve(w, null, subcontract).andExpect(status().isOk());
    assertThat(ledgerRows(w, subcontract)).isEqualTo(1);
  }

  @Test
  void onaylananGiderTersKayitlaIptalOnaysizGiderRetEdilir() throws Exception {
    World w = world("tca3");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID fuel = account(w, AccountType.SUPPLIER, null);
    UUID toll = account(w, AccountType.SUPPLIER, null);
    Trip trip = carrierTrip(w, customer, account(w, AccountType.CARRIER, null));
    String fuelCost = addCost(w, trip, "FUEL", fuel, "500");
    String tollCost = addCost(w, trip, "TOLL", toll, "200");
    approve(w, null, fuelCost).andExpect(status().isOk());

    // (3) Açık ödeme planı varken ters kayıt yapılmaz; plan iptal edilince ters kayıt.
    expect(reverse(w, null, fuelCost), 409, "COST_PLAN_OPEN");
    String plan =
        (String)
            row(w, "select id::text as id from %s.payment_plan where account_id = ?", fuel)
                .get("id");
    sendJson(w.t(), null, post("/api/v1/finance/payment-plans/" + plan + "/cancel"), Map.of())
        .andExpect(status().isOk());
    reverse(w, null, fuelCost).andExpect(status().isNoContent());
    assertThat(accountNet(w, fuel)).isEqualByComparingTo("0");
    assertThat(ledgerRows(w, fuelCost)).isEqualTo(1);
    assertThat(reversals(w, fuelCost)).isEqualTo(1);
    Map<String, Object> reversed =
        row(w, "select status, deleted from %s.trip_cost where id = ?::uuid", fuelCost);
    assertThat(reversed.get("status")).isEqualTo("REVERSED");
    assertThat(reversed.get("deleted")).isEqualTo(true);
    assertThat(audits(w, "TRIP_COST_REVERSED", "TRIP_COST:" + fuelCost)).isEqualTo(1);
    // Tekrar iptal bir şey yazmaz; ters çevrilmiş gider onaylanamaz.
    reverse(w, null, fuelCost).andExpect(status().isNoContent());
    assertThat(ledgerRows(w, fuelCost)).isEqualTo(1);
    assertThat(reversals(w, fuelCost)).isEqualTo(1);
    expect(approve(w, null, fuelCost), 404, "COST_NOT_FOUND");

    // Onaylanmamış gider reddi: defter etkisi yok, satır silinmiş işaretlenir + denetim.
    reverse(w, null, tollCost).andExpect(status().isNoContent());
    assertThat(ledgerRows(w, tollCost)).isZero();
    Map<String, Object> discarded =
        row(w, "select status, deleted from %s.trip_cost where id = ?::uuid", tollCost);
    assertThat(discarded.get("status")).isEqualTo("OPEN");
    assertThat(discarded.get("deleted")).isEqualTo(true);
    assertThat(audits(w, "TRIP_COST_DISCARDED", tollCost)).isEqualTo(1);
    expect(reverse(w, null, UUID.randomUUID().toString()), 404, "COST_NOT_FOUND");
  }

  @Test
  void dogrulamaAracGideriVeYetki() throws Exception {
    World w = world("tca4");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID fuel = account(w, AccountType.SUPPLIER, null);
    Trip trip = carrierTrip(w, customer, account(w, AccountType.CARRIER, null));
    String fuelCost = addCost(w, trip, "FUEL", fuel, "500");

    // Vade kayıt tarihinden önce olamaz; tarih zorunlu.
    expect(
        sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/costs/" + fuelCost + "/approve"),
            Map.of("date", TODAY.toString(), "dueDate", TODAY.minusDays(1).toString())),
        400,
        "INVOICE_DATES_INVALID");
    sendJson(w.t(), null, post(SHIPMENT + "/costs/" + fuelCost + "/approve"), Map.of())
        .andExpect(status().isBadRequest());
    sendJson(w.t(), null, post(SHIPMENT + "/costs/" + fuelCost + "/reverse"), Map.of())
        .andExpect(status().isBadRequest());

    // Araç giderine bağlı satır zaten finanstadır: onaylanmaz, buradan ters çevrilmez.
    String vehicle = vehicle(w, "34TCA4");
    String expense = vehicleExpense(w, vehicle, w.a1(), w.fundA1(), "300");
    String linked =
        id(
            sendJson(
                w.t(),
                null,
                post(SHIPMENT + "/shipments/" + trip.id() + "/costs"),
                Map.of("kind", "OTHER", "vehicleExpenseId", expense)));
    expect(approve(w, null, linked), 409, "COST_NOT_ACCOUNT");
    expect(reverse(w, null, linked), 409, "COST_NOT_ACCOUNT");

    // Yetkisiz rol 403; başka iş yerinin kullanıcısı kapsam dışı.
    String operations = userWithRole(w, "ops", "OPERATIONS");
    approve(w, operations, fuelCost).andExpect(status().isForbidden());
    reverse(w, operations, fuelCost).andExpect(status().isForbidden());
    String limited = limitedUser(w, "sube", "FINANCE", List.of(w.a2()));
    expect(approve(w, limited, fuelCost), 403, "BRANCH_OUT_OF_SCOPE");
    expect(reverse(w, limited, fuelCost), 403, "BRANCH_OUT_OF_SCOPE");
    assertThat(accountNet(w, fuel)).isEqualByComparingTo("0");
  }

  /**
   * Hemen yazım ({@code postCostNow}) gideri sefer kilidinden SONRA okur: kilidi tutan başka işlem
   * gideri yazıp commit edince bekleyen çağrı onu yazılmış görür; ikinci ödeme planı açılmaz (cari
   * hareketi kaynak anahtarıyla zaten tektir, plan değildir).
   */
  @Test
  void hemenYazimKilittenSonraOkurIkinciPlanAcilmaz() throws Exception {
    World w = world("tca5");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID fuel = account(w, AccountType.SUPPLIER, null);
    Trip trip = carrierTrip(w, customer, account(w, AccountType.CARRIER, null));
    UUID cost = UUID.fromString(addCost(w, trip, "FUEL", fuel, "500"));

    CountDownLatch posted = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      // Tutucu: gideri yazar, sefer kilidini commit etmeden tutar.
      Future<UUID> holder =
          pool.submit(
              () ->
                  inTenant(
                      w,
                      () -> {
                        UUID plan = tripFinance.postCostNow(cost, TODAY);
                        posted.countDown();
                        release.await(1, TimeUnit.MINUTES);
                        return plan;
                      }));
      assertThat(posted.await(1, TimeUnit.MINUTES)).isTrue();

      // Yarışan: aynı gideri yazmaya çalışır; sefer kilidinde bekler.
      Future<UUID> racer =
          pool.submit(() -> inTenant(w, () -> tripFinance.postCostNow(cost, TODAY)));
      awaitLockWait(racer);

      release.countDown();
      assertThat(holder.get(1, TimeUnit.MINUTES)).isNotNull();
      assertThat(racer.get(1, TimeUnit.MINUTES)).as("yazılmış gider yeniden yazılmaz").isNull();
    } finally {
      release.countDown();
      pool.shutdownNow();
    }
    assertThat(ledgerRows(w, cost.toString())).isEqualTo(1);
    assertThat(plans(w, fuel)).isEqualTo(1);
    assertThat(accountNet(w, fuel)).isEqualByComparingTo("-500");
  }

  // --- yardımcılar

  @Autowired private TripFinanceService tripFinance;
  @Autowired private PlatformTransactionManager transactionManager;

  /** Çağrıyı kiracı bağlamında tek bir işlemde çalıştırır. */
  private <T> T inTenant(World w, Callable<T> call) {
    TenantContext.set(w.t(), w.schema());
    try {
      return new TransactionTemplate(transactionManager)
          .execute(
              status -> {
                try {
                  return call.call();
                } catch (Exception ex) {
                  throw new IllegalStateException(ex);
                }
              });
    } finally {
      TenantContext.clear();
    }
  }

  /** Bekleyen satır kilidi görünene kadar yoklar (uyku yok). */
  private void awaitLockWait(Future<?> waiter) {
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
    boolean waiting = false;
    while (!waiting && System.nanoTime() < deadline) {
      Integer count =
          jdbc.queryForObject(
              "select count(*) from pg_stat_activity where wait_event_type = 'Lock'"
                  + " and query ilike '%shipment%'",
              Integer.class);
      waiting = count != null && count > 0;
      if (!waiting) {
        Thread.onSpinWait();
      }
    }
    assertThat(waiting).as("yarışan çağrı sefer kilidini beklemeli").isTrue();
    assertThat(waiter.isDone()).isFalse();
  }

  private ResultActions approve(World w, String token, String cost) throws Exception {
    return sendJson(
        w.t(),
        token,
        post(SHIPMENT + "/costs/" + cost + "/approve"),
        Map.of("date", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString()));
  }

  private ResultActions reverse(World w, String token, String cost) throws Exception {
    return sendJson(
        w.t(),
        token,
        post(SHIPMENT + "/costs/" + cost + "/reverse"),
        Map.of("date", TODAY.toString(), "reason", "Hatalı giriş"));
  }

  private ResultActions close(World w, Trip trip) throws Exception {
    return sendJson(
        w.t(),
        null,
        post(SHIPMENT + "/shipments/" + trip.id() + "/close"),
        Map.of("date", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString()));
  }

  private ResultActions invoice(World w, Trip trip) throws Exception {
    return sendJson(
        w.t(),
        null,
        post(SHIPMENT + "/shipments/" + trip.id() + "/invoice"),
        Map.of("invoiceDate", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString()));
  }

  private long ledgerRows(World w, String cost) {
    return count(
        w,
        "select count(*) from %s.account_transaction where source_type = 'TRIP_COST'"
            + " and source_id = ?::uuid",
        cost);
  }

  /** Giderin cari hareketinin ters kayıtları (kaynak REVERSAL/özgün hareket). */
  private long reversals(World w, String cost) {
    return count(
        w,
        "select count(*) from %s.account_transaction r join %s.account_transaction t"
            + " on r.source_type = 'REVERSAL' and r.source_id = t.id"
            + " where t.source_type = 'TRIP_COST' and t.source_id = ?::uuid",
        cost);
  }

  private long plans(World w, UUID account) {
    return count(
        w,
        "select count(*) from %s.payment_plan where account_id = ? and deleted = false",
        account);
  }

  /** Kapanış durum kaydının notu (eksikler). */
  private String closeNote(World w, Trip trip) throws Exception {
    for (JsonNode event :
        body(
            send(w.t(), null, get(SHIPMENT + "/shipments/" + trip.id() + "/timeline"))
                .andExpect(status().isOk()))) {
      if ("CLOSED".equals(event.path("toStatus").asText())) {
        JsonNode message = event.get("message");
        return message == null || message.isNull() ? null : message.asText();
      }
    }
    throw new AssertionError("Kapanış kaydı yok");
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

  private Trip carrierTrip(World w, UUID customer, UUID carrier) throws Exception {
    Instant start = Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer.toString());
    body.put("branchId", w.a1());
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", start.toString());
    body.put("plannedDelivery", start.plus(2, ChronoUnit.DAYS).toString());
    body.put("manualNet", "1000");
    body.put("currency", "TRY");
    body.put("cargo", List.of(Map.of("description", "Kumaş", "weightKg", "500")));
    JsonNode shipment =
        body(
            sendJson(w.t(), null, post(SHIPMENT + "/shipments"), body)
                .andExpect(status().isCreated()));
    Trip trip =
        new Trip(shipment.get("id").asText(), shipment.get("legs").get(0).get("id").asText());
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/legs/" + trip.leg() + "/assign"),
            Map.of(
                "carrierAccountId",
                carrier.toString(),
                "carrierCost",
                Map.of("amount", "1000", "currency", "TRY")))
        .andExpect(status().isOk());
    return trip;
  }

  private String addCost(World w, Trip trip, String kind, UUID account, String amount)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("kind", kind);
    body.put("accountId", account.toString());
    body.put("money", Map.of("amount", amount, "currency", "TRY"));
    body.put("date", TODAY.toString());
    return id(sendJson(w.t(), null, post(SHIPMENT + "/shipments/" + trip.id() + "/costs"), body));
  }

  private String openCostOf(World w, Trip trip, String kind) throws Exception {
    for (JsonNode cost :
        body(send(w.t(), null, get(SHIPMENT + "/shipments/" + trip.id() + "/costs")))) {
      if (kind.equals(cost.get("kind").asText()) && "OPEN".equals(cost.get("status").asText())) {
        return cost.get("id").asText();
      }
    }
    throw new AssertionError("Açık gider yok: " + kind);
  }
}
