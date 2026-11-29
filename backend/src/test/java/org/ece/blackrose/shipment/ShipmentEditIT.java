package org.ece.blackrose.shipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * DA-1 1.1 (duruma göre düzenleme + alan düzeyi değişiklik günlüğü), 1.2 (yoldaki seferde
 * araç/sürücü değişimi ve iptal), 1.3/1.16 (çoklu yük kalemi, fiş/kantar no, tonaj).
 */
class ShipmentEditIT extends AbstractIntegrationTest {

  private static final String API = "/api/v1/shipment";
  private static final LocalDate FAR = tenantToday().plusDays(400);
  private static final String DATE = tenantToday().toString();
  private static final String DUE = tenantToday().plusDays(30).toString();
  private static final Instant FUTURE_START =
      Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
  private static final Instant FUTURE_END = FUTURE_START.plus(2, ChronoUnit.DAYS);

  private record Ctx(String t, String branch, String customer) {}

  @Autowired JdbcTemplate jdbc;

  // --- 1.3 / 1.16 yük kalemleri

  @Test
  void cargoItemsCarryTicketNumbersAndShipmentTonnageIsSummedFromItems() throws Exception {
    Ctx c = ctx("crg");
    Map<String, Object> body = shipmentBody(c, FUTURE_START, FUTURE_END);
    body.put(
        "cargo",
        List.of(
            cargo("Demir", "12000", null, null, "F-1", "K-1"),
            Map.of(
                "description", "Saç",
                "grossWeightKg", "20000",
                "tareWeightKg", "6500",
                "receiptNo", "F-2",
                "weighbridgeNo", "K-2")));
    JsonNode shipment = create(c.t(), body);
    String id = shipment.get("id").asText();
    assertThat(shipment.get("cargo").size()).isEqualTo(2);
    assertThat(shipment.get("totalWeightKg").decimalValue()).isEqualByComparingTo("25500");
    assertThat(shipment.get("tonnage").decimalValue()).isEqualByComparingTo("25.5");
    JsonNode sac = shipment.get("cargo").get(1);
    assertThat(sac.get("weightKg").decimalValue()).isEqualByComparingTo("13500");
    assertThat(sac.get("receiptNo").asText()).isEqualTo("F-2");
    assertThat(sac.get("weighbridgeNo").asText()).isEqualTo("K-2");

    // Kalem ekleme/düzenleme/silme tonajı değiştirir ve günlüğe yazılır.
    JsonNode added =
        body(
            post(
                    c.t(),
                    API + "/shipments/" + id + "/cargo",
                    cargo("Boru", "500", null, null, null, null))
                .andExpect(status().isCreated()));
    send(
            c.t(),
            null,
            json(
                MockMvcRequestBuilders.put(API + "/cargo/" + added.get("id").asText()),
                cargo("Boru", "1500", null, null, "F-3", "K-3")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.weighbridgeNo").value("K-3"));
    send(c.t(), null, MockMvcRequestBuilders.delete(API + "/cargo/" + sac.get("id").asText()))
        .andExpect(status().isNoContent());
    JsonNode after = detail(c.t(), null, id);
    assertThat(after.get("cargo").size()).isEqualTo(2);
    assertThat(after.get("tonnage").decimalValue()).isEqualByComparingTo("13.5");

    List<String> fields = new ArrayList<>();
    for (JsonNode row : changeLog(c.t(), id)) {
      fields.add(row.get("entity").asText() + "." + row.get("field").asText());
    }
    assertThat(fields)
        .contains("CARGO.added", "CARGO.weightKg", "CARGO.weighbridgeNo", "CARGO.removed");

    // Kantar: dara brütten büyük olamaz; verilen net brüt − dara ile çelişemez.
    expect(
        post(
            c.t(), API + "/shipments/" + id + "/cargo", cargo("X", null, "100", "200", null, null)),
        422,
        "CARGO_WEIGHT_INVALID");
    expect(
        post(
            c.t(), API + "/shipments/" + id + "/cargo", cargo("X", "50", "300", "200", null, null)),
        422,
        "CARGO_WEIGHT_INVALID");
  }

  // --- 1.1 düzenleme kuralı ve değişiklik günlüğü

  @Test
  void plannedShipmentDateAndPriceChangeAreLoggedWithOldAndNewValues() throws Exception {
    Ctx c = ctx("pln");
    String truck = compliantVehicle(c, "34ED01");
    String driver = compliantDriver(c, "E1");
    JsonNode shipment = create(c.t(), shipmentBody(c, FUTURE_START, FUTURE_END));
    String id = shipment.get("id").asText();
    assign(c.t(), legOf(shipment), Map.of("vehicleId", truck, "driverId", driver))
        .andExpect(status().isOk());
    moveTo(c.t(), id, "PLANNED", null).andExpect(status().isOk());

    Instant newDelivery = FUTURE_END.plus(1, ChronoUnit.DAYS);
    Map<String, Object> change = new HashMap<>();
    change.put("plannedDelivery", newDelivery.toString());
    change.put("price", Map.of("net", "1500"));
    change.put("consigneeAddress", "Yeni adres");
    change.put("reason", "Müşteri talebi");
    JsonNode updated = body(patch(c.t(), null, id, change).andExpect(status().isOk()));
    assertThat(new java.math.BigDecimal(updated.get("net").get("amount").asText()))
        .isEqualByComparingTo("1500");
    assertThat(updated.get("plannedDelivery").asText()).isEqualTo(newDelivery.toString());
    // Tek etaplı seferde etabın bitişi de ilerler.
    assertThat(updated.get("legs").get(0).get("plannedEnd").asText())
        .isEqualTo(newDelivery.toString());

    Map<String, JsonNode> byField = new HashMap<>();
    for (JsonNode row : changeLog(c.t(), id)) {
      byField.put(row.get("field").asText(), row);
    }
    assertThat(byField.get("plannedDelivery").get("oldValue").asText())
        .isEqualTo(FUTURE_END.toString());
    assertThat(byField.get("plannedDelivery").get("newValue").asText())
        .isEqualTo(newDelivery.toString());
    assertThat(byField.get("plannedDelivery").get("reason").asText()).isEqualTo("Müşteri talebi");
    assertThat(byField.get("price").get("oldValue").asText()).contains("1000");
    assertThat(byField.get("price").get("newValue").asText()).contains("1500");
    assertThat(byField.get("consigneeAddress").get("newValue").asText()).isEqualTo("Yeni adres");
    assertThat(byField.get("price").get("createdBy").asText()).isNotBlank();

    // Değişmeyen alan günlüğe yazılmaz.
    patch(c.t(), null, id, Map.of("consigneeAddress", "Yeni adres")).andExpect(status().isOk());
    assertThat(changeLog(c.t(), id).size()).isEqualTo(byField.size());

    expect(
        patch(
            c.t(),
            null,
            id,
            Map.of("plannedPickup", newDelivery.plus(1, ChronoUnit.DAYS).toString())),
        400,
        "SHIPMENT_DATES_INVALID");
  }

  @Test
  void loadedShipmentAllowsOnlyRestrictedFieldsAndDeliveredOnlyNotes() throws Exception {
    Ctx c = ctx("rst");
    String id = inTransitShipment(c, "34RS01", "R1", "LOADED");

    JsonNode refused =
        body(expect(patch(c.t(), null, id, Map.of("origin", "Bursa")), 422, "FIELD_NOT_EDITABLE"));
    assertThat(refused.get("details").toString()).contains("origin");
    expect(patch(c.t(), null, id, Map.of("accountId", c.customer())), 422, "FIELD_NOT_EDITABLE");
    patch(
            c.t(),
            null,
            id,
            Map.of(
                "plannedDelivery",
                Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString(),
                "consigneeName",
                "Yeni Alıcı",
                "notes",
                "Kapı 3"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.consigneeName").value("Yeni Alıcı"));
    // Yüklenmiş seferde kalem eklenemez; kantar bilgisi girilebilir.
    expect(
        post(c.t(), API + "/shipments/" + id + "/cargo", cargo("Ek", "10", null, null, null, null)),
        422,
        "FIELD_NOT_EDITABLE");
    String cargoId = detail(c.t(), null, id).get("cargo").get(0).get("id").asText();
    send(
            c.t(),
            null,
            json(
                MockMvcRequestBuilders.put(API + "/cargo/" + cargoId),
                cargo("Kumaş", "4800", null, null, "F-9", "K-9")))
        .andExpect(status().isOk());
    expect(
        send(
            c.t(),
            null,
            json(
                MockMvcRequestBuilders.put(API + "/cargo/" + cargoId),
                cargo("Başka yük", "4800", null, null, "F-9", "K-9"))),
        422,
        "FIELD_NOT_EDITABLE");

    moveTo(c.t(), id, "IN_TRANSIT", null).andExpect(status().isOk());
    pod(c.t(), id).andExpect(status().isOk());
    moveTo(c.t(), id, "DELIVERED", null).andExpect(status().isOk());
    expect(
        patch(c.t(), null, id, Map.of("consigneeName", "Bir başkası")), 422, "FIELD_NOT_EDITABLE");
    patch(c.t(), null, id, Map.of("notes", "Teslim sonrası not")).andExpect(status().isOk());
  }

  @Test
  void invoicedShipmentPriceChangeIsRejectedAndAllowedAgainAfterInvoiceCancel() throws Exception {
    Ctx c = ctx("inv");
    String id = inTransitShipment(c, "34IV01", "I1", "IN_TRANSIT");
    pod(c.t(), id).andExpect(status().isOk());
    moveTo(c.t(), id, "DELIVERED", null).andExpect(status().isOk());
    // Teslim edilmiş ama faturasız seferde fiyat düzeltilebilir (günlüğe).
    patch(c.t(), null, id, Map.of("price", Map.of("net", "1100"))).andExpect(status().isOk());

    JsonNode invoice =
        body(
            post(
                    c.t(),
                    API + "/shipments/" + id + "/invoice",
                    Map.of("invoiceDate", DATE, "dueDate", DUE))
                .andExpect(status().isCreated()));
    expect(
        patch(c.t(), null, id, Map.of("price", Map.of("net", "1200"))), 422, "SHIPMENT_INVOICED");
    JsonNode steps = body(send(c.t(), null, get(API + "/shipments/" + id + "/next-steps")));
    assertThat(steps.get(0).get("action").asText()).isEqualTo("CLOSE");

    post(c.t(), API + "/invoices/" + invoice.get("id").asText() + "/cancel", Map.of("date", DATE))
        .andExpect(status().isOk());
    patch(c.t(), null, id, Map.of("price", Map.of("net", "1200"), "reason", "Fiyat farkı"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.net.amount").value(org.hamcrest.Matchers.startsWith("1200")));
    long priceRows = 0;
    for (JsonNode row : changeLog(c.t(), id)) {
      if ("price".equals(row.get("field").asText())) {
        priceRows++;
      }
    }
    assertThat(priceRows).isEqualTo(2);
  }

  // --- 1.2 yoldaki seferde değişim ve iptal

  @Test
  void inTransitVehicleChangeClosesCurrentLegAndKeepsHistory() throws Exception {
    Ctx c = ctx("swp");
    String id = inTransitShipment(c, "34SW01", "W1", "IN_TRANSIT");
    String leg = detail(c.t(), null, id).get("legs").get(0).get("id").asText();
    String truckB = compliantVehicle(c, "34SW02");
    String driverB = compliantDriver(c, "W2");

    Map<String, Object> swap = new HashMap<>();
    swap.put("vehicleId", truckB);
    swap.put("driverId", driverB);
    swap.put("location", "Bolu");
    swap.put("reason", "Arıza");
    JsonNode result =
        body(post(c.t(), API + "/legs/" + leg + "/swap", swap).andExpect(status().isOk()));
    assertThat(result.get("leg").get("vehiclePlate").asText()).isEqualTo("34SW02");

    JsonNode legs = detail(c.t(), null, id).get("legs");
    assertThat(legs.size()).isEqualTo(2);
    assertThat(legs.get(0).get("vehiclePlate").asText()).isEqualTo("34SW01");
    assertThat(legs.get(0).get("destination").asText()).isEqualTo("Bolu");
    assertThat(legs.get(1).get("vehiclePlate").asText()).isEqualTo("34SW02");
    assertThat(legs.get(1).get("driverName").asText()).isEqualTo("Sürücü W2");
    assertThat(legs.get(1).get("origin").asText()).isEqualTo("Bolu");
    assertThat(legs.get(1).get("destination").asText()).isEqualTo("Ankara");
    assertThat(legs.get(0).has("startOdometer")).isTrue();
    assertThat(legs.get(0).has("actualKm")).isTrue();

    JsonNode vehicleRow = null;
    for (JsonNode row : changeLog(c.t(), id)) {
      if ("LEG".equals(row.get("entity").asText()) && "vehicle".equals(row.get("field").asText())) {
        vehicleRow = row;
      }
    }
    assertThat(vehicleRow).isNotNull();
    assertThat(vehicleRow.get("oldValue").asText()).isEqualTo("34SW01");
    assertThat(vehicleRow.get("newValue").asText()).isEqualTo("34SW02");
    assertThat(vehicleRow.get("reason").asText()).isEqualTo("Arıza");

    // Değişim yalnız yoldaki seferde; planlanmış seferde normal atama kullanılır.
    JsonNode planned = create(c.t(), shipmentBody(c, FUTURE_START, FUTURE_END));
    expect(
        post(c.t(), API + "/legs/" + legOf(planned) + "/swap", swap), 409, "SHIPMENT_NOT_ON_ROAD");
    expect(post(c.t(), API + "/legs/" + leg + "/swap", Map.of("vehicleId", truckB)), 400, null);
  }

  @Test
  void inTransitShipmentCanBeCancelledWithReason() throws Exception {
    Ctx c = ctx("cnl");
    String id = inTransitShipment(c, "34CL01", "C1", "IN_TRANSIT");
    JsonNode steps = body(send(c.t(), null, get(API + "/shipments/" + id + "/next-steps")));
    JsonNode deliver = steps.get(0);
    assertThat(deliver.get("target").asText()).isEqualTo("DELIVERED");
    assertThat(deliver.get("primary").asBoolean()).isTrue();
    assertThat(deliver.get("allowed").asBoolean()).isFalse();
    assertThat(deliver.get("reasonCode").asText()).isEqualTo("POD_REQUIRED");

    expect(moveTo(c.t(), id, "CANCELLED", null), 422, "CANCEL_REASON_REQUIRED");
    moveTo(c.t(), id, "CANCELLED", "Müşteri vazgeçti")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"))
        .andExpect(jsonPath("$.nextSteps.length()").value(0));
  }

  // --- yetki ve iş yeri kapsamı

  @Test
  void limitedUserCannotEditOrReadHistoryOfOtherBranchShipment() throws Exception {
    Ctx c = ctx("lim");
    String otherBranch = branch(c.t());
    Map<String, Object> otherBody = shipmentBody(c, FUTURE_START, FUTURE_END);
    otherBody.put("branchId", otherBranch);
    JsonNode other = create(c.t(), otherBody);
    String otherId = other.get("id").asText();
    String own = create(c.t(), shipmentBody(c, FUTURE_START, FUTURE_END)).get("id").asText();
    String token = limitedUser(c, "SUBE_SEFER", List.of("SHIPMENT_VIEW", "SHIPMENT_DISPATCH"));

    expect(patch(c.t(), token, otherId, Map.of("notes", "x")), 403, "BRANCH_OUT_OF_SCOPE");
    expect(
        send(c.t(), token, get(API + "/shipments/" + otherId + "/change-log")),
        403,
        "BRANCH_OUT_OF_SCOPE");
    expect(
        send(c.t(), token, get(API + "/shipments/" + otherId + "/next-steps")),
        403,
        "BRANCH_OUT_OF_SCOPE");
    expect(
        send(
            c.t(),
            token,
            json(
                MockMvcRequestBuilders.post(API + "/shipments/" + otherId + "/cargo"),
                cargo("X", "1", null, null, null, null))),
        403,
        "BRANCH_OUT_OF_SCOPE");
    expect(
        send(
            c.t(),
            token,
            json(
                MockMvcRequestBuilders.put(
                    API + "/cargo/" + other.get("cargo").get(0).get("id").asText()),
                cargo("X", "1", null, null, null, null))),
        403,
        "BRANCH_OUT_OF_SCOPE");
    expect(
        send(
            c.t(),
            token,
            json(
                MockMvcRequestBuilders.post(API + "/legs/" + legOf(other) + "/swap"),
                Map.of("vehicleId", c.customer(), "driverId", c.customer(), "reason", "x"))),
        403,
        "BRANCH_OUT_OF_SCOPE");

    patch(c.t(), token, own, Map.of("notes", "Kendi seferim")).andExpect(status().isOk());
    send(c.t(), token, get(API + "/shipments/" + own + "/change-log")).andExpect(status().isOk());

    // Yalnız görüntüleme izni olan kullanıcı düzenleyemez.
    String viewer = limitedUser(c, "SEFER_IZLE", List.of("SHIPMENT_VIEW"));
    patch(c.t(), viewer, own, Map.of("notes", "y")).andExpect(status().isForbidden());
    send(c.t(), viewer, get(API + "/shipments/" + own + "/change-log")).andExpect(status().isOk());
  }

  // --- Paket 3 inceleme düzeltmeleri

  @Test
  void repriceWithoutTaxRateUsesTenantRoundingAndRequiresRateWhenWithholdingExists()
      throws Exception {
    Ctx c = ctx("rpr");
    jdbc.update("update admin.tenant set money_scale = 0 where code = ?", c.t());
    String plain = taxRate(c.t(), "K20", "20", 0, 10);
    String withheld = taxRate(c.t(), "T20", "20", 2, 10);

    Map<String, Object> body = shipmentBody(c, FUTURE_START, FUTURE_END);
    body.put("taxRateId", plain);
    String id = create(c.t(), body).get("id").asText();
    JsonNode repriced =
        body(
            patch(c.t(), null, id, Map.of("price", Map.of("net", "1001")))
                .andExpect(status().isOk()));
    // Kiracı tam liraya yuvarlar: 1001 × %20 = 200 (200,20 değil).
    assertThat(new java.math.BigDecimal(repriced.get("total").get("amount").asText()))
        .isEqualByComparingTo("1201");

    Map<String, Object> second = shipmentBody(c, FUTURE_START, FUTURE_END);
    second.put("manualNet", "18333");
    second.put("taxRateId", withheld);
    String other = create(c.t(), second).get("id").asText();
    // Tevkifat oranı yuvarlanmış tutarlardan türetilmez: oran yeniden seçilmelidir.
    expect(
        patch(c.t(), null, other, Map.of("price", Map.of("net", "25000"))),
        422,
        "TAX_RATE_REQUIRED");
    JsonNode exact =
        body(
            patch(
                    c.t(),
                    null,
                    other,
                    Map.of("price", Map.of("net", "25000", "taxRateId", withheld)))
                .andExpect(status().isOk()));
    // 25000 + 5000 KDV − 1000 tevkifat
    assertThat(new java.math.BigDecimal(exact.get("total").get("amount").asText()))
        .isEqualByComparingTo("29000");
  }

  @Test
  void customerChangeOnCustomerPricedShipmentNeedsNewPrice() throws Exception {
    Ctx c = ctx("acc");
    String otherCustomer =
        created(
            post(
                c.t(),
                "/api/v1/finance/accounts",
                Map.of("code", "M2", "name", "Diğer", "type", "CUSTOMER")));
    Map<String, Object> tariff = new HashMap<>();
    tariff.put("code", "OZEL");
    tariff.put("name", "OZEL");
    tariff.put("currency", "TRY");
    tariff.put("validFrom", tenantToday().minusDays(1).toString());
    tariff.put("active", true);
    tariff.put("accountId", c.customer());
    String tariffId = created(post(c.t(), "/api/v1/crm/tariffs", tariff));
    post(
            c.t(),
            "/api/v1/crm/tariffs/" + tariffId + "/lines",
            Map.of(
                "kind", "ROUTE",
                "origin", "İstanbul",
                "destination", "Ankara",
                "unit", "TRIP",
                "unitPrice", "800"))
        .andExpect(status().isCreated());
    Map<String, Object> body = shipmentBody(c, FUTURE_START, FUTURE_END);
    body.remove("manualNet");
    String id = create(c.t(), body).get("id").asText();

    expect(patch(c.t(), null, id, Map.of("accountId", otherCustomer)), 422, "PRICE_REQUIRED");
    patch(
            c.t(),
            null,
            id,
            Map.of("accountId", otherCustomer, "price", Map.of("net", "950"), "reason", "Cari"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accountId").value(otherCustomer));
  }

  @Test
  void overdueSwapNeedsNewPlannedEndAndKeepsNewResourcesBusyUntilThen() throws Exception {
    Ctx c = ctx("ovd");
    String truck = compliantVehicle(c, "34OV01");
    String driver = compliantDriver(c, "O1");
    Instant start = Instant.now().minus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
    JsonNode shipment = create(c.t(), shipmentBody(c, start, start.plus(1, ChronoUnit.DAYS)));
    String id = shipment.get("id").asText();
    assign(c.t(), legOf(shipment), Map.of("vehicleId", truck, "driverId", driver))
        .andExpect(status().isOk());
    moveTo(c.t(), id, "PLANNED", null).andExpect(status().isOk());
    moveTo(c.t(), id, "LOADED", null).andExpect(status().isOk());
    moveTo(c.t(), id, "IN_TRANSIT", null).andExpect(status().isOk());
    String truckB = compliantVehicle(c, "34OV02");
    String driverB = compliantDriver(c, "O2");

    Map<String, Object> swap = new HashMap<>();
    swap.put("vehicleId", truckB);
    swap.put("driverId", driverB);
    swap.put("location", "Bolu");
    swap.put("reason", "A".repeat(500));
    expect(post(c.t(), API + "/legs/" + legOf(shipment) + "/swap", swap), 422, "SWAP_END_REQUIRED");

    Instant eta = Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
    swap.put("plannedEnd", eta.toString());
    post(c.t(), API + "/legs/" + legOf(shipment) + "/swap", swap).andExpect(status().isOk());
    JsonNode after = detail(c.t(), null, id);
    assertThat(after.get("legs").get(1).get("plannedEnd").asText()).isEqualTo(eta.toString());
    assertThat(after.get("plannedDelivery").asText()).isEqualTo(eta.toString());

    // Yeni araç tahmini varışa kadar dolu: başka sefere aynı aralıkta atanamaz.
    Instant soon = Instant.now().plus(2, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);
    JsonNode next = create(c.t(), shipmentBody(c, soon, soon.plus(3, ChronoUnit.HOURS)));
    expect(
        assign(c.t(), legOf(next), Map.of("vehicleId", truckB, "driverId", driverB)),
        409,
        "ASSIGNMENT_CONFLICT");
  }

  @Test
  void swapWithSameResourcesIsRejectedWithoutSplittingTheLeg() throws Exception {
    Ctx c = ctx("snc");
    String id = inTransitShipment(c, "34NC01", "N1", "IN_TRANSIT");
    JsonNode leg = detail(c.t(), null, id).get("legs").get(0);
    Map<String, Object> swap = new HashMap<>();
    swap.put("vehicleId", leg.get("vehicleId").asText());
    swap.put("driverId", leg.get("driverId").asText());
    swap.put("location", "Bolu");
    swap.put("reason", "Yanlış tık");
    expect(
        post(c.t(), API + "/legs/" + leg.get("id").asText() + "/swap", swap),
        422,
        "SWAP_NO_CHANGE");
    assertThat(detail(c.t(), null, id).get("legs").size()).isEqualTo(1);
  }

  @Test
  void inTransitCancelIsRefusedWhileAccountLinkedCostIsOpen() throws Exception {
    Ctx c = ctx("cco");
    String id = inTransitShipment(c, "34CO01", "K1", "IN_TRANSIT");
    String supplier =
        created(
            post(
                c.t(),
                "/api/v1/finance/accounts",
                Map.of("code", "T1", "name", "Akaryakıt", "type", "SUPPLIER")));
    String cost =
        created(
            post(
                c.t(),
                API + "/shipments/" + id + "/costs",
                Map.of(
                    "kind",
                    "FUEL",
                    "accountId",
                    supplier,
                    "money",
                    Map.of("amount", "500", "currency", "TRY"))));
    JsonNode steps = body(send(c.t(), null, get(API + "/shipments/" + id + "/next-steps")));
    assertThat(steps.get(1).get("target").asText()).isEqualTo("CANCELLED");
    assertThat(steps.get(1).get("reasonCode").asText()).isEqualTo("OPEN_COSTS_EXIST");
    expect(moveTo(c.t(), id, "CANCELLED", "Vazgeçildi"), 409, "OPEN_COSTS_EXIST");

    send(c.t(), null, MockMvcRequestBuilders.delete(API + "/costs/" + cost))
        .andExpect(status().is2xxSuccessful());
    moveTo(c.t(), id, "CANCELLED", "Vazgeçildi").andExpect(status().isOk());
  }

  @Test
  void dangerousCargoOrNewDatesRecheckAssignedResourceDocuments() throws Exception {
    Ctx c = ctx("cmp");
    String truck = compliantVehicle(c, "34CM01");
    String driver = compliantDriver(c, "M1");
    JsonNode shipment = create(c.t(), shipmentBody(c, FUTURE_START, FUTURE_END));
    String id = shipment.get("id").asText();
    assign(c.t(), legOf(shipment), Map.of("vehicleId", truck, "driverId", driver))
        .andExpect(status().isOk());
    moveTo(c.t(), id, "PLANNED", null).andExpect(status().isOk());

    // Araç/sürücüde ADR belgesi yok: ADR'li kalem BLOCK politikasında eklenemez.
    Map<String, Object> adr = cargo("Boya", "100", null, null, null, null);
    adr.put("adrClass", "3");
    expect(post(c.t(), API + "/shipments/" + id + "/cargo", adr), 422, "DOCUMENTS_INVALID");

    // Muayenesi yeni teslim tarihinden önce dolan araç atanmış kalamaz.
    Map<String, Object> inspection = new HashMap<>();
    inspection.put("docType", "INSPECTION");
    inspection.put("expiresOn", tenantToday().plusDays(5).toString());
    post(c.t(), "/api/v1/fleet/VEHICLE/" + truck + "/documents", inspection)
        .andExpect(status().isCreated());
    // Yalnız yeni belge kısa süreli: önceki uzun süreli kaydı kaldır.
    for (JsonNode doc :
        body(send(c.t(), null, get("/api/v1/fleet/VEHICLE/" + truck + "/documents")))) {
      if ("INSPECTION".equals(doc.get("docType").asText())
          && FAR.toString().equals(doc.get("expiresOn").asText())) {
        send(
                c.t(),
                null,
                MockMvcRequestBuilders.delete("/api/v1/fleet/documents/" + doc.get("id").asText()))
            .andExpect(status().is2xxSuccessful());
      }
    }
    expect(
        patch(
            c.t(),
            null,
            id,
            Map.of("plannedDelivery", FUTURE_START.plus(10, ChronoUnit.DAYS).toString())),
        422,
        "DOCUMENTS_INVALID");
  }

  private String taxRate(String t, String code, String vat, int numerator, int denominator)
      throws Exception {
    return created(
        post(
            t,
            "/api/v1/crm/tax-rates",
            Map.of(
                "code", code,
                "name", code,
                "vatPercent", vat,
                "withholdingNumerator", numerator,
                "withholdingDenominator", denominator)));
  }

  // --- yardımcılar

  /** Geçmişte başlamış (bölünebilir) etaplı, verilen duruma getirilmiş sefer. */
  private String inTransitShipment(Ctx c, String plate, String driverCode, String target)
      throws Exception {
    String truck = compliantVehicle(c, plate);
    String driver = compliantDriver(c, driverCode);
    Instant start = Instant.now().minus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
    JsonNode shipment = create(c.t(), shipmentBody(c, start, start.plus(2, ChronoUnit.DAYS)));
    String id = shipment.get("id").asText();
    assign(c.t(), legOf(shipment), Map.of("vehicleId", truck, "driverId", driver))
        .andExpect(status().isOk());
    moveTo(c.t(), id, "PLANNED", null).andExpect(status().isOk());
    moveTo(c.t(), id, "LOADED", null).andExpect(status().isOk());
    if ("IN_TRANSIT".equals(target)) {
      moveTo(c.t(), id, "IN_TRANSIT", null).andExpect(status().isOk());
    }
    return id;
  }

  private Ctx ctx(String prefix) throws Exception {
    String t = "sed-" + prefix;
    createTenant(t);
    String customer =
        created(
            post(
                t,
                "/api/v1/finance/accounts",
                Map.of("code", "M1", "name", "Müşteri", "type", "CUSTOMER")));
    return new Ctx(t, branch(t), customer);
  }

  private String branch(String t) throws Exception {
    return created(
        post(
            t,
            "/api/v1/organization/branches",
            Map.of("code", "S" + System.nanoTime(), "name", "Şube")));
  }

  private Map<String, Object> shipmentBody(Ctx c, Instant start, Instant end) {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", c.customer());
    body.put("branchId", c.branch());
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", start.toString());
    body.put("plannedDelivery", end.toString());
    body.put("currency", "TRY");
    body.put("manualNet", "1000");
    body.put("cargo", List.of(cargo("Kumaş", "5000", null, null, null, null)));
    return body;
  }

  private static Map<String, Object> cargo(
      String description,
      String weightKg,
      String grossKg,
      String tareKg,
      String receiptNo,
      String weighbridgeNo) {
    Map<String, Object> item = new HashMap<>();
    item.put("description", description);
    item.put("quantity", "1");
    item.put("weightKg", weightKg);
    item.put("grossWeightKg", grossKg);
    item.put("tareWeightKg", tareKg);
    item.put("receiptNo", receiptNo);
    item.put("weighbridgeNo", weighbridgeNo);
    return item;
  }

  private String compliantVehicle(Ctx c, String plate) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", "TRUCK");
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    body.put("branchId", c.branch());
    String id = created(post(c.t(), "/api/v1/fleet/vehicles", body));
    document(c, "VEHICLE", id, "INSPECTION");
    document(c, "VEHICLE", id, "TRAFFIC_INSURANCE");
    return id;
  }

  private String compliantDriver(Ctx c, String code) throws Exception {
    String id =
        created(
            post(
                c.t(),
                "/api/v1/fleet/drivers",
                Map.of(
                    "code",
                    code,
                    "fullName",
                    "Sürücü " + code,
                    "status",
                    "ACTIVE",
                    "branchId",
                    c.branch())));
    document(c, "DRIVER", id, "LICENSE");
    document(c, "DRIVER", id, "SRC");
    document(c, "DRIVER", id, "PSYCHOTECHNIC");
    return id;
  }

  private void document(Ctx c, String subject, String id, String type) throws Exception {
    post(
            c.t(),
            "/api/v1/fleet/" + subject + "/" + id + "/documents",
            Map.of("docType", type, "expiresOn", FAR.toString()))
        .andExpect(status().isCreated());
  }

  private JsonNode create(String t, Map<String, Object> body) throws Exception {
    // Başka iş yerindeki aynı gün/müşteri/güzergâh bilinçli (P9-B5 uyarısı onaylı).
    Map<String, Object> confirmed = new HashMap<>(body);
    confirmed.put("confirmDuplicate", true);
    return body(post(t, API + "/shipments", confirmed).andExpect(status().isCreated()));
  }

  private JsonNode detail(String t, String token, String id) throws Exception {
    return body(send(t, token, get(API + "/shipments/" + id)).andExpect(status().isOk()));
  }

  private JsonNode changeLog(String t, String id) throws Exception {
    return body(
        send(t, null, get(API + "/shipments/" + id + "/change-log")).andExpect(status().isOk()));
  }

  private static String legOf(JsonNode shipment) {
    return shipment.get("legs").get(0).get("id").asText();
  }

  private ResultActions assign(String t, String leg, Map<String, Object> body) throws Exception {
    return post(t, API + "/legs/" + leg + "/assign", body);
  }

  private ResultActions moveTo(String t, String id, String target, String message)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("status", target);
    body.put("message", message);
    return post(t, API + "/shipments/" + id + "/status", body);
  }

  private ResultActions pod(String t, String id) throws Exception {
    return post(
        t,
        API + "/shipments/" + id + "/pod",
        Map.of("recipientName", "Teslim Alan", "deliveredAt", Instant.now().toString()));
  }

  private ResultActions patch(String t, String token, String id, Map<String, Object> body)
      throws Exception {
    return send(t, token, json(MockMvcRequestBuilders.patch(API + "/shipments/" + id), body));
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
    return send(t, null, json(MockMvcRequestBuilders.post(path), body));
  }

  private String created(ResultActions actions) throws Exception {
    return body(actions.andExpect(status().isCreated())).get("id").asText();
  }

  private static ResultActions expect(ResultActions result, int status, String code)
      throws Exception {
    result.andExpect(status().is(status));
    if (code != null) {
      result.andExpect(jsonPath("$.code").value(code));
    }
    return result;
  }
}
