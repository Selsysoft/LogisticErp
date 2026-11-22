package org.ece.blackrose.costshare;

import static org.assertj.core.api.Assertions.assertThat;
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
 * P4b-B4 (4b kararı 2): taşerona yansıtılan pay. İki kipte de yansıtma faturası kesilir (taşeron
 * carisine BORÇ). DEDUCT: pay taşeron giderine bağlanır, kapanışta ödeme planı "ödenecek − pay";
 * SEPARATE: plan değişmez. Taşeron bakiyesi bir kez düşer; plan açıldıktan sonra düşülen pay
 * değiştirilemez. Sefere bağlı müşteri payı navlun faturasına pay tutarıyla kalem olur.
 */
class CostShareCarrierIT extends CostShareSupport {

  private static final String SHIPMENT = "/api/v1/shipment";

  private record Trip(String id, String leg, UUID carrier, String subcontractCost) {}

  @Test
  void dusulenPayPlaniAzaltirAyriSatirPlaniDegistirmez() throws Exception {
    World w = world("csc1");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID supplier = account(w, AccountType.SUPPLIER, null);

    // DEDUCT: 100 TL yakıt taşerona yansıtılır, 400 TL taşeron giderinden düşülür.
    Trip deduct = trip(w, customer);
    String fuel = cost(w, deduct, "FUEL", supplier, "100");
    Map<String, Object> share = share("SUBCONTRACTOR", "accountId", deduct.carrier());
    share.put("carrierMode", "DEDUCT");
    share.put("offsetCostId", deduct.subcontractCost());
    JsonNode set = body(save(w, fuel, List.of(share)).andExpect(status().isOk()));
    JsonNode carrierShare = partyOf(set.get("shares"), "SUBCONTRACTOR");
    assertThat(carrierShare.get("status").asText()).isEqualTo("INVOICED");
    assertThat(carrierShare.get("carrierMode").asText()).isEqualTo("DEDUCT");
    assertThat(carrierShare.get("accountDocumentId").isNull()).isFalse();
    assertThat(accountNet(w, deduct.carrier())).isEqualByComparingTo("100");

    // Başka carinin gideri düşülemez.
    Map<String, Object> wrong = share("SUBCONTRACTOR", "accountId", deduct.carrier());
    wrong.put("carrierMode", "DEDUCT");
    wrong.put("offsetCostId", fuel);
    expect(save(w, fuel, List.of(wrong)), 422, "OFFSET_COST_MISMATCH");

    closeTrip(w, deduct);
    assertThat(planAmounts(w, deduct.carrier())).containsExactly(new BigDecimal("300.0000"));
    // Taşeron: 400 alacak + 100 yansıtma borcu → 300 (bir kez düşer).
    assertThat(accountNet(w, deduct.carrier())).isEqualByComparingTo("-300");
    // Plan açıldıktan sonra düşülen pay değiştirilemez.
    expect(save(w, fuel, List.of(share("OURS"))), 409, "OFFSET_PLAN_OPEN");
    // Plan (300) cari hareketinden (400) farklı tutarda: ters kayıt yine açık planı görür.
    expect(
        sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/costs/" + deduct.subcontractCost() + "/reverse"),
            Map.of("date", TODAY.toString(), "reason", "Hatalı giriş")),
        409,
        "COST_PLAN_OPEN");
    assertThat(accountNet(w, deduct.carrier())).isEqualByComparingTo("-300");

    // SEPARATE: plan taşeron giderinin tamamı, yansıtma ayrı açık kalem.
    Trip separate = trip(w, customer);
    String toll = cost(w, separate, "TOLL", supplier, "100");
    Map<String, Object> apart = share("SUBCONTRACTOR", "accountId", separate.carrier());
    apart.put("carrierMode", "SEPARATE");
    save(w, toll, List.of(apart)).andExpect(status().isOk());
    closeTrip(w, separate);
    assertThat(planAmounts(w, separate.carrier())).containsExactly(new BigDecimal("400.0000"));
    assertThat(accountNet(w, separate.carrier())).isEqualByComparingTo("-300");
  }

  @Test
  void seferdekiMusteriPayiNavlunFaturasinaPayTutariylaEklenir() throws Exception {
    World w = world("csc2");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    Trip trip = trip(w, customer);
    String fuel = cost(w, trip, "FUEL", supplier, "200");
    save(w, fuel, List.of(share("CUSTOMER", "accountId", customer, "percent", "25"), share("OURS")))
        .andExpect(status().isOk());

    JsonNode rows =
        body(send(w.t(), null, get(SHIPMENT + "/rebill-costs").param("shipmentId", trip.id())));
    assertThat(rows.get("totalElements").asLong()).isEqualTo(1);
    JsonNode row = rows.get("content").get(0);
    assertThat(row.get("id").asText()).isEqualTo(fuel);
    assertThat(row.get("invoiceMode").asText()).isEqualTo("FREIGHT_INVOICE");
    assertThat(new BigDecimal(row.get("money").get("amount").asText())).isEqualByComparingTo("50");
    // Sefere bağlı müşteri payı yansıtma faturasıyla kesilmez.
    expect(
        sendJson(
            w.t(),
            null,
            post(SHARES + "/" + row.get("shareId").asText() + "/invoice"),
            Map.of("date", TODAY.toString())),
        409,
        "SHARE_ON_TRIP");

    deliver(w, trip);
    Map<String, Object> invoice = new HashMap<>();
    invoice.put("invoiceDate", TODAY.toString());
    invoice.put("dueDate", TODAY.plusDays(30).toString());
    invoice.put("rebillCostIds", List.of(row.get("shareId").asText()));
    JsonNode issued =
        body(
            sendJson(w.t(), null, post(SHIPMENT + "/shipments/" + trip.id() + "/invoice"), invoice)
                .andExpect(status().isCreated()));
    // Navlun 1000 + pay 50 (KDV'siz sefer).
    assertThat(new BigDecimal(issued.get("net").get("amount").asText()))
        .isEqualByComparingTo("1050");
    assertThat(
            count(
                w,
                "select count(*) from %s.freight_invoice_line fl join %s.cost_share cs"
                    + " on cs.id = fl.cost_share_id where cs.status = 'INVOICED'"))
        .isEqualTo(1);
  }

  // --- yardımcılar

  private ResultActions save(World w, String tripCost, List<Map<String, Object>> shares)
      throws Exception {
    return sendJson(
        w.t(),
        null,
        put(SHARES),
        Map.of("sourceType", "TRIP_COST", "sourceId", tripCost, "shares", shares));
  }

  private List<BigDecimal> planAmounts(World w, UUID account) {
    return jdbc.queryForList(
        "select amount from \"%s\".payment_plan where account_id = ? and deleted = false"
            .formatted(w.schema()),
        BigDecimal.class,
        account);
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

  private void closeTrip(World w, Trip trip) throws Exception {
    deliver(w, trip);
    Map<String, Object> invoice = new HashMap<>();
    invoice.put("invoiceDate", TODAY.toString());
    invoice.put("dueDate", TODAY.plusDays(30).toString());
    sendJson(w.t(), null, post(SHIPMENT + "/shipments/" + trip.id() + "/invoice"), invoice)
        .andExpect(status().isCreated());
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/shipments/" + trip.id() + "/close"),
            Map.of("date", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString()))
        .andExpect(status().isOk());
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

  /** Taşerona verilmiş (400 TL) etaplı sefer; taşeron gideri OPEN. */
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
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/legs/" + leg + "/assign"),
            Map.of(
                "carrierAccountId",
                carrier.toString(),
                "carrierCost",
                Map.of("amount", "400", "currency", "TRY")))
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
