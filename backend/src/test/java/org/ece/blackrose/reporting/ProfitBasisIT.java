package org.ece.blackrose.reporting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.finance.SettlementTestSupport;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.junit.jupiter.api.Test;

/**
 * P8-B5 kârlılık hesap tabanı: sefer kartı, araç/müşteri/sürücü kârlılığı aynı rakamı verir; etap
 * payları km oranında ve toplamı sefere eşit; faturasız sefer "tahmini" sütunda, fatura kesilince
 * "faturalı" sütuna geçer; poliçe gideri araç kârlılığında bir kez ve aylara dağıtılmış görünür;
 * mali izin yoksa yeni sütunlar da boş.
 */
class ProfitBasisIT extends SettlementTestSupport {

  private static final String SHIPMENT = "/api/v1/shipment";
  private static final String REPORTS = "/api/v1/reports";
  private static final Instant START =
      Instant.now().minus(5, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES);
  private static final LocalDate FROM = tenantToday().minusDays(30);
  private static final LocalDate TO = tenantToday().plusDays(1);
  private static final String FAR = tenantToday().plusDays(400).toString();

  @Test
  void ayniSeferKartAracMusteriSurucuAyniKarEtapPaylariKmOranindaTahminiFaturaliyaGecer()
      throws Exception {
    World w = world("pb1");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    String v1 = truck(w, "34PB01");
    String v2 = truck(w, "34PB02");
    String trailer = trailer(w, "34PBD1");
    JsonNode trip = shipment(w, customer, "1000");
    String id = trip.get("id").asText();
    String leg1 = trip.get("legs").get(0).get("id").asText();
    assign(w, leg1, Map.of("vehicleId", v1, "driverId", driver(w, "D1")));
    String leg2 = addLeg(w, id);
    assign(w, leg2, Map.of("vehicleId", v2, "driverId", driver(w, "D2")));
    // Etap km'leri 300 / 100 → gelir ve gider %75 / %25.
    update(
        w,
        "update %s.shipment_leg set actual_km = 300, trailer_id = ?::uuid where id = ?::uuid",
        trailer,
        leg1);
    update(w, "update %s.shipment_leg set actual_km = 100 where id = ?::uuid", leg2);
    addCost(w, id, supplier, "400");
    move(w, id, "PLANNED");

    // Faturasız sefer: gelir tahmini sütunda.
    JsonNode card = card(w, null, id);
    assertThat(card.get("invoiced").asBoolean()).isFalse();
    assertThat(card.get("billedRevenueTl").decimalValue()).isEqualByComparingTo("0");
    assertThat(card.get("estimatedRevenueTl").decimalValue()).isEqualByComparingTo("1000");
    assertThat(card.get("revenueTl").decimalValue()).isEqualByComparingTo("1000");
    assertThat(card.get("costTl").decimalValue()).isEqualByComparingTo("400");
    BigDecimal margin = card.get("marginTl").decimalValue();
    assertThat(margin).isEqualByComparingTo("600");

    JsonNode bySefer = report(w, null, "SHIPMENT", FROM, TO);
    assertThat(bySefer.get("rows")).hasSize(1);
    JsonNode row = bySefer.get("rows").get(0);
    assertThat(row.get("billedRevenueTl").decimalValue()).isEqualByComparingTo("0");
    assertThat(row.get("estimatedRevenueTl").decimalValue()).isEqualByComparingTo("1000");
    assertThat(row.get("marginTl").decimalValue()).isEqualByComparingTo(margin);
    assertThat(bySefer.get("estimatedRevenueTl").decimalValue()).isEqualByComparingTo("1000");
    assertThat(bySefer.get("billedRevenueTl").decimalValue()).isEqualByComparingTo("0");
    assertThat(bySefer.get("revenueTl").decimalValue()).isEqualByComparingTo("1000");

    // Araç kırılımı: km oranında pay, dorse görünür; paylar toplamı sefere eşit.
    Map<String, JsonNode> vehicles = byKey(report(w, null, "VEHICLE", FROM, TO));
    assertThat(vehicles).hasSize(2);
    assertThat(vehicles.get(v1).get("revenueTl").decimalValue()).isEqualByComparingTo("750");
    assertThat(vehicles.get(v1).get("costTl").decimalValue()).isEqualByComparingTo("300");
    assertThat(vehicles.get(v1).get("trailerPlates").asText()).isEqualTo("34PBD1");
    assertThat(vehicles.get(v2).get("revenueTl").decimalValue()).isEqualByComparingTo("250");
    assertThat(vehicles.get(v2).get("costTl").decimalValue()).isEqualByComparingTo("100");
    assertThat(vehicles.get(v2).get("trailerPlates").isNull()).isTrue();
    assertThat(sum(vehicles, "marginTl")).isEqualByComparingTo(margin);
    assertThat(sum(vehicles, "revenueTl")).isEqualByComparingTo("1000");
    assertThat(sum(vehicles, "costTl")).isEqualByComparingTo("400");

    Map<String, JsonNode> customers = byKey(report(w, null, "CUSTOMER", FROM, TO));
    assertThat(customers.get(customer.toString()).get("marginTl").decimalValue())
        .isEqualByComparingTo(margin);

    JsonNode drivers = report(w, null, "DRIVER", FROM, TO);
    assertThat(drivers.get("rows")).hasSize(2);
    assertThat(drivers.get("marginTl").decimalValue()).isEqualByComparingTo(margin);
    assertThat(drivers.get("rows").findValuesAsText("label"))
        .containsExactlyInAnyOrder("Sürücü D1", "Sürücü D2");

    // Mali izin yoksa yeni sütunlar da boş; adetler kalır.
    sendJson(
            w.t(),
            null,
            post("/api/v1/identity/roles"),
            Map.of(
                "code", "NOFIN",
                "name", "NOFIN",
                "priority", 5,
                "landingPath", "/dashboard",
                "permissions", List.of("SHIPMENT_VIEW", "REPORT_VIEW")))
        .andExpect(status().isCreated());
    String noFin = userWithRole(w, "nofin", "NOFIN");
    JsonNode maskedCard = card(w, noFin, id);
    assertThat(maskedCard.get("billedRevenueTl").isNull()).isTrue();
    assertThat(maskedCard.get("estimatedRevenueTl").isNull()).isTrue();
    JsonNode masked = report(w, noFin, "VEHICLE", FROM, TO);
    assertThat(masked.get("rows")).hasSize(2);
    for (JsonNode maskedRow : masked.get("rows")) {
      for (String field :
          List.of("billedRevenueTl", "estimatedRevenueTl", "policyCostTl", "revenueTl")) {
        assertThat(maskedRow.get(field).isNull()).as(field).isTrue();
      }
    }
    for (String field : List.of("billedRevenueTl", "estimatedRevenueTl", "policyCostTl")) {
      assertThat(masked.get(field).isNull()).as(field).isTrue();
    }

    // Fatura kesilince tahmini sütun faturalıya geçer; kâr değişmez.
    move(w, id, "LOADED", "IN_TRANSIT");
    deliverAndInvoice(w, id);
    card = card(w, null, id);
    assertThat(card.get("invoiced").asBoolean()).isTrue();
    assertThat(card.get("billedRevenueTl").decimalValue()).isEqualByComparingTo("1000");
    assertThat(card.get("estimatedRevenueTl").decimalValue()).isEqualByComparingTo("0");
    assertThat(card.get("marginTl").decimalValue()).isEqualByComparingTo("600");
    bySefer = report(w, null, "SHIPMENT", FROM, TO);
    assertThat(bySefer.get("billedRevenueTl").decimalValue()).isEqualByComparingTo("1000");
    assertThat(bySefer.get("estimatedRevenueTl").decimalValue()).isEqualByComparingTo("0");
    vehicles = byKey(report(w, null, "VEHICLE", FROM, TO));
    assertThat(vehicles.get(v1).get("billedRevenueTl").decimalValue()).isEqualByComparingTo("750");
    assertThat(sum(vehicles, "marginTl")).isEqualByComparingTo("600");
  }

  @Test
  void policeliAractaYillikGiderBirKezVeAylaraDagitilmisGorunur() throws Exception {
    World w = world("pb2");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID insurer = account(w, AccountType.SUPPLIER, null);
    String truck = truck(w, "34PB10");
    LocalDate policyStart = YearMonth.from(START.atZone(TENANT_ZONE)).atDay(1);
    LocalDate policyEnd = policyStart.plusYears(1).minusDays(1);
    Map<String, Object> policy = new HashMap<>();
    policy.put("type", "MTV");
    policy.put("startDate", policyStart.toString());
    policy.put("endDate", policyEnd.toString());
    policy.put("paymentDate", TODAY.toString());
    policy.put("branchId", w.a1());
    policy.put("supplierAccountId", insurer.toString());
    policy.put("money", Map.of("amount", "12000", "currency", "TRY"));
    JsonNode created =
        body(
            sendJson(w.t(), null, post("/api/v1/fleet/vehicles/" + truck + "/policies"), policy)
                .andExpect(status().isCreated()));

    JsonNode trip = shipment(w, customer, "5000");
    String id = trip.get("id").asText();
    assign(
        w,
        trip.get("legs").get(0).get("id").asText(),
        Map.of("vehicleId", truck, "driverId", driver(w, "D9")));
    // Poliçe masrafı sefere bağlansa bile sefer giderine girmez (aylık dağıtımla sayılır).
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/shipments/" + id + "/costs"),
            Map.of("kind", "OTHER", "vehicleExpenseId", created.get("vehicleExpenseId").asText()))
        .andExpect(status().isCreated());
    move(w, id, "PLANNED", "LOADED", "IN_TRANSIT");
    deliverAndInvoice(w, id);

    // DA-22 (2026-12-04): tursuz sefere aracın o ayki sabit gider kalanı (MTV 12.000 / 12) sabit
    // pay olarak düşer; bağlanan poliçe masrafı ayrıca sayılmaz. Araç kırılımında sabit pay
    // giderden çıkarılır (poliçe sütununda aylık dağıtım; çift sayım yok).
    JsonNode card = card(w, null, id);
    BigDecimal fixedShare = BigDecimal.ZERO;
    for (JsonNode share : card.get("costBreakdown")) {
      assertThat(share.get("kind").asText()).isEqualTo("FIXED_SHARE");
      fixedShare = fixedShare.add(share.get("costTl").decimalValue());
    }
    assertThat(fixedShare).isEqualByComparingTo("1000");
    assertThat(card.get("costTl").decimalValue()).isEqualByComparingTo(fixedShare);
    assertThat(card.get("marginTl").decimalValue()).isEqualByComparingTo("4000");

    // Poliçe yılı: gider bir kez, tam tutar.
    JsonNode year = report(w, null, "VEHICLE", policyStart, policyEnd);
    JsonNode yearRow = byKey(year).get(truck);
    assertThat(yearRow.get("costTl").decimalValue()).isEqualByComparingTo("0");
    assertThat(yearRow.get("policyCostTl").decimalValue()).isEqualByComparingTo("12000");
    assertThat(yearRow.get("marginTl").decimalValue()).isEqualByComparingTo("-7000");
    assertThat(year.get("policyCostTl").decimalValue()).isEqualByComparingTo("12000");
    assertThat(year.get("costTl").decimalValue()).isEqualByComparingTo("0");
    assertThat(year.get("marginTl").decimalValue()).isEqualByComparingTo("-7000");

    // Tek ay: yalnız o ayın gün oranlı payı.
    LocalDate monthEnd = YearMonth.from(policyStart).atEndOfMonth();
    BigDecimal share =
        new BigDecimal("12000")
            .multiply(BigDecimal.valueOf(policyStart.lengthOfMonth()))
            .divide(
                BigDecimal.valueOf(ChronoUnit.DAYS.between(policyStart, policyEnd) + 1),
                2,
                RoundingMode.HALF_UP);
    JsonNode month = byKey(report(w, null, "VEHICLE", policyStart, monthEnd)).get(truck);
    assertThat(month.get("policyCostTl").decimalValue()).isEqualByComparingTo(share);

    // Araç dışı kırılımda poliçe sütunu sıfır; sefer kârı kartla aynı.
    JsonNode bySefer = report(w, null, "SHIPMENT", policyStart, policyEnd);
    assertThat(bySefer.get("policyCostTl").decimalValue()).isEqualByComparingTo("0");
    assertThat(bySefer.get("marginTl").decimalValue()).isEqualByComparingTo("4000");
  }

  // --- yardımcılar

  private static Map<String, JsonNode> byKey(JsonNode report) {
    Map<String, JsonNode> rows = new HashMap<>();
    report.get("rows").forEach(row -> rows.put(row.get("key").asText(), row));
    return rows;
  }

  private static BigDecimal sum(Map<String, JsonNode> rows, String field) {
    return rows.values().stream()
        .map(row -> row.get(field).decimalValue())
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  private JsonNode card(World w, String token, String id) throws Exception {
    return body(
        send(w.t(), token, get(SHIPMENT + "/shipments/" + id + "/profit"))
            .andExpect(status().isOk()));
  }

  private JsonNode report(World w, String token, String group, LocalDate from, LocalDate to)
      throws Exception {
    return body(
        send(
                w.t(),
                token,
                get(REPORTS + "/profitability")
                    .param("group", group)
                    .param("from", from.toString())
                    .param("to", to.toString()))
            .andExpect(status().isOk()));
  }

  private JsonNode shipment(World w, UUID customer, String net) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer.toString());
    body.put("branchId", w.a1());
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", START.toString());
    body.put("plannedDelivery", START.plus(2, ChronoUnit.DAYS).toString());
    body.put("currency", "TRY");
    body.put("manualNet", net);
    body.put("cargo", List.of(Map.of("description", "Yük", "weightKg", "5000")));
    return body(
        sendJson(w.t(), null, post(SHIPMENT + "/shipments"), body).andExpect(status().isCreated()));
  }

  private String addLeg(World w, String id) throws Exception {
    Instant start = START.plus(2, ChronoUnit.DAYS);
    return id(
        sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/shipments/" + id + "/legs"),
            Map.of(
                "origin",
                "Ankara",
                "destination",
                "Adana",
                "plannedStart",
                start.toString(),
                "plannedEnd",
                start.plus(1, ChronoUnit.HOURS).toString())));
  }

  private void assign(World w, String leg, Map<String, Object> body) throws Exception {
    sendJson(w.t(), null, post(SHIPMENT + "/legs/" + leg + "/assign"), body)
        .andExpect(status().isOk());
  }

  private void addCost(World w, String id, UUID supplier, String amount) throws Exception {
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/shipments/" + id + "/costs"),
            Map.of(
                "kind", "FUEL",
                "accountId", supplier.toString(),
                "money", Map.of("amount", amount, "currency", "TRY"),
                "date", TODAY.toString()))
        .andExpect(status().isCreated());
  }

  private void move(World w, String id, String... targets) throws Exception {
    for (String target : targets) {
      sendJson(
              w.t(),
              null,
              post(SHIPMENT + "/shipments/" + id + "/status"),
              Map.of("status", target))
          .andExpect(status().isOk());
    }
  }

  private void deliverAndInvoice(World w, String id) throws Exception {
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/shipments/" + id + "/pod"),
            Map.of(
                "recipientName", "Alıcı", "deliveredAt", START.plus(2, ChronoUnit.DAYS).toString()))
        .andExpect(status().isOk());
    move(w, id, "DELIVERED");
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/shipments/" + id + "/invoice"),
            Map.of(
                "invoiceDate", TODAY.toString(),
                "dueDate", TODAY.plusDays(20).toString()))
        .andExpect(status().isCreated());
  }

  private String truck(World w, String plate) throws Exception {
    String id = vehicleOf(w, plate, "TRUCK");
    for (String type : List.of("INSPECTION", "TRAFFIC_INSURANCE")) {
      document(w, "VEHICLE", id, type);
    }
    return id;
  }

  private String trailer(World w, String plate) throws Exception {
    return vehicleOf(w, plate, "TRAILER");
  }

  private String vehicleOf(World w, String plate, String kind) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", kind);
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    body.put("branchId", w.a1());
    return id(sendJson(w.t(), null, post("/api/v1/fleet/vehicles"), body));
  }

  private String driver(World w, String code) throws Exception {
    String id =
        id(
            sendJson(
                w.t(),
                null,
                post("/api/v1/fleet/drivers"),
                Map.of(
                    "code",
                    code,
                    "fullName",
                    "Sürücü " + code,
                    "status",
                    "ACTIVE",
                    "branchId",
                    w.a1())));
    for (String type : List.of("LICENSE", "SRC", "PSYCHOTECHNIC")) {
      document(w, "DRIVER", id, type);
    }
    return id;
  }

  private void document(World w, String subject, String id, String type) throws Exception {
    sendJson(
            w.t(),
            null,
            post("/api/v1/fleet/" + subject + "/" + id + "/documents"),
            Map.of("docType", type, "expiresOn", FAR))
        .andExpect(status().isCreated());
  }
}
