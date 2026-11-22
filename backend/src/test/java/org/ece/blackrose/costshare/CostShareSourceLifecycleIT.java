package org.ece.blackrose.costshare;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/**
 * P4b inceleme düzeltmeleri: sefer giderini silen, ters çeviren, düzelten ya da tutarını değiştiren
 * her yol payları da günceller (cost_share tek doğru kaynak). Kısmi bedelle iptalde reddedilen
 * giderin sürücü borcu ters kaydedilir, onaylanan giderin payları yeni tutara göre kurulur; taşeron
 * giderinin düzeltmesi payları yeni satıra taşır, ters kaydı ve silinmesi kapatır. Bakiyeden düşme
 * yalnız henüz yazılmamış taşeron giderinde seçilir.
 */
class CostShareSourceLifecycleIT extends CostShareSupport {

  private static final String SHIPMENT = "/api/v1/shipment";

  private record Trip(String id, String leg, UUID carrier, String subcontractCost) {}

  @Test
  void kismiIptaldeReddedilenGiderinPayiKapanirOnaylananinkiYeniTutaraGoreKurulur()
      throws Exception {
    World w = world("csl1");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    Map<String, String> driver = driver(w, "SL1", w.a1());
    UUID driverAccount = UUID.fromString(driver.get("accountId"));

    Trip discarded = trip(w, customer);
    String fuel = cost(w, discarded, "FUEL", supplier, "1000");
    saveShares(
            w,
            fuel,
            List.of(share("DRIVER", "driverId", driver.get("id"), "percent", "50"), share("OURS")))
        .andExpect(status().isOk());
    assertThat(accountNet(w, driverAccount)).isEqualByComparingTo("500");
    cancelWithCosts(w, discarded, List.of(), List.of(fuel, discarded.subcontractCost()))
        .andExpect(status().isOk());
    assertThat(accountNet(w, driverAccount)).isEqualByComparingTo("0");
    assertThat(activeShares(w, fuel)).isZero();

    Trip approved = trip(w, customer);
    String toll = cost(w, approved, "TOLL", supplier, "1000");
    saveShares(
            w,
            toll,
            List.of(share("DRIVER", "driverId", driver.get("id"), "percent", "50"), share("OURS")))
        .andExpect(status().isOk());
    assertThat(accountNet(w, driverAccount)).isEqualByComparingTo("500");
    Map<String, Object> item = new HashMap<>();
    item.put("costId", toll);
    item.put("amount", "600");
    cancelWithCosts(w, approved, List.of(item), List.of(approved.subcontractCost()))
        .andExpect(status().isOk());
    // Σ pay = masraf: yeni tutarın yarısı sürücüde.
    assertThat(accountNet(w, driverAccount)).isEqualByComparingTo("300");
    assertThat(activeShares(w, toll)).isEqualTo(2);
  }

  @Test
  void tasheronGiderininTutarDegisimiDuzeltmesiTersKaydiVeSilinmesiPaylariIzler() throws Exception {
    World w = world("csl2");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    Trip trip = trip(w, customer);
    saveShares(w, trip.subcontractCost(), List.of(share("CUSTOMER", "accountId", customer)))
        .andExpect(status().isOk());
    assertThat(rebill(w, trip)).containsExactly(trip.subcontractCost() + "=400");

    // Açık giderin tutarı değişir: pay yeni tutarı izler.
    saveSubcontract(w, trip, "500").andExpect(status().isOk());
    assertThat(rebill(w, trip)).containsExactly(trip.subcontractCost() + "=500");

    // Yazılmış giderin düzeltmesi: pay yeni satıra taşınır.
    String corrected = costId(saveSubcontract(w, trip, "600").andExpect(status().isOk()));
    assertThat(corrected).isNotEqualTo(trip.subcontractCost());
    assertThat(rebill(w, trip)).containsExactly(corrected + "=600");
    assertThat(activeShares(w, trip.subcontractCost())).isZero();

    // Ters kayıt: pay kapanır, "Tahsil edilecekler"den düşer.
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/subcontract-costs/" + corrected + "/reverse"),
            Map.of("date", TODAY.toString(), "reason", "Hatalı giriş"))
        .andExpect(status().isNoContent());
    assertThat(rebill(w, trip)).isEmpty();
    assertThat(activeShares(w, corrected)).isZero();

    // Açık giderin silinmesi ve etabın başka taşerona atanması da payı kapatır.
    Trip removed = trip(w, customer);
    saveShares(w, removed.subcontractCost(), List.of(share("CUSTOMER", "accountId", customer)))
        .andExpect(status().isOk());
    send(w.t(), null, delete(SHIPMENT + "/subcontract-costs/" + removed.subcontractCost()))
        .andExpect(status().isNoContent());
    assertThat(activeShares(w, removed.subcontractCost())).isZero();

    Trip reassigned = trip(w, customer);
    saveShares(w, reassigned.subcontractCost(), List.of(share("CUSTOMER", "accountId", customer)))
        .andExpect(status().isOk());
    assign(w, reassigned.leg(), account(w, AccountType.CARRIER, null), "450");
    assertThat(activeShares(w, reassigned.subcontractCost())).isZero();
  }

  @Test
  void bakiyedenDusmeYalnizYazilmamisTasheronGiderindeSecilir() throws Exception {
    World w = world("csl3");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    Trip trip = trip(w, customer);
    String posted = costId(saveSubcontract(w, trip, "400").andExpect(status().isOk()));
    String fuel = cost(w, trip, "FUEL", supplier, "100");
    Map<String, Object> share = share("SUBCONTRACTOR", "accountId", trip.carrier());
    share.put("carrierMode", "DEDUCT");
    share.put("offsetCostId", posted);
    expect(saveShares(w, fuel, List.of(share)), 422, "OFFSET_COST_POSTED");
  }

  // --- yardımcılar

  private String costId(ResultActions result) throws Exception {
    return body(result).get("costId").asText();
  }

  private long activeShares(World w, String sourceId) {
    return count(
        w,
        "select count(*) from %s.cost_share where source_id = ?::uuid and status <> 'REVERSED'",
        sourceId);
  }

  /** Seferin "Tahsil edilecekler" satırları: giderKimliği=tutar. */
  private List<String> rebill(World w, Trip trip) throws Exception {
    JsonNode rows =
        body(send(w.t(), null, get(REBILL).param("shipmentId", trip.id()))).get("content");
    List<String> result = new java.util.ArrayList<>();
    for (JsonNode row : rows) {
      result.add(
          row.get("id").asText()
              + "="
              + new BigDecimal(row.get("money").get("amount").asText())
                  .stripTrailingZeros()
                  .toPlainString());
    }
    return result;
  }

  private ResultActions saveShares(World w, String tripCost, List<Map<String, Object>> shares)
      throws Exception {
    return sendJson(
        w.t(),
        null,
        put(SHARES),
        Map.of("sourceType", "TRIP_COST", "sourceId", tripCost, "shares", shares));
  }

  private ResultActions saveSubcontract(World w, Trip trip, String net) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("money", Map.of("amount", net, "currency", "TRY"));
    body.put("vatAmount", "0");
    body.put("withholdingAmount", "0");
    body.put("deductionAmount", "0");
    body.put("costDate", TODAY.toString());
    return sendJson(
        w.t(),
        null,
        put(SHIPMENT + "/shipments/" + trip.id() + "/legs/" + trip.leg() + "/subcontract-cost"),
        body);
  }

  private ResultActions cancelWithCosts(
      World w, Trip trip, List<Map<String, Object>> approvedCosts, List<String> discarded)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("reason", "Müşteri yükü iptal etti");
    body.put("date", TODAY.toString());
    body.put("dueDate", TODAY.plusDays(30).toString());
    body.put("approvedCosts", approvedCosts);
    body.put("discardedCostIds", discarded);
    return sendJson(
        w.t(), null, post(SHIPMENT + "/shipments/" + trip.id() + "/cancel-with-costs"), body);
  }

  private String cost(World w, Trip trip, String kind, UUID account, String amount)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("kind", kind);
    body.put("accountId", account.toString());
    body.put("money", Map.of("amount", amount, "currency", "TRY"));
    body.put("date", TODAY.toString());
    return id(sendJson(w.t(), null, post(SHIPMENT + "/shipments/" + trip.id() + "/costs"), body));
  }

  private void assign(World w, String leg, UUID carrier, String amount) throws Exception {
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/legs/" + leg + "/assign"),
            Map.of(
                "carrierAccountId",
                carrier.toString(),
                "carrierCost",
                Map.of("amount", amount, "currency", "TRY")))
        .andExpect(status().isOk());
  }

  /** Taşerona verilmiş (400 TL) etaplı, PLANNED sefer; taşeron gideri OPEN. */
  private Trip trip(World w, UUID customer) throws Exception {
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
    String id = shipment.get("id").asText();
    String leg = shipment.get("legs").get(0).get("id").asText();
    UUID carrier = account(w, AccountType.CARRIER, null);
    assign(w, leg, carrier, "400");
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/shipments/" + id + "/status"),
            Map.of("status", "PLANNED"))
        .andExpect(status().isOk());
    String subcontract = null;
    for (JsonNode cost : body(send(w.t(), null, get(SHIPMENT + "/shipments/" + id + "/costs")))) {
      if ("SUBCONTRACTOR".equals(cost.get("kind").asText())) {
        subcontract = cost.get("id").asText();
      }
    }
    return new Trip(id, leg, carrier, subcontract);
  }
}
