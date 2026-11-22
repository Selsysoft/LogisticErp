package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/**
 * P4b-B3: araç masrafı girişinde sürücü + sefer + "sürücü ödedi" tek kayıtta; yeni türler, fiş no,
 * KDV/net ve mükerrer fiş denetimi (araç masrafı + sürücü masrafı).
 */
class VehicleExpenseEntryIT extends DriverAdvanceSupport {

  private static final String FLEET = "/api/v1/fleet";
  private static final Instant START = Instant.now().plus(2, ChronoUnit.DAYS);

  @Test
  void aracSurucuSeferTekIstekteSurucuOdediCariAlacakKasaHareketiYok() throws Exception {
    World w = world("vee-one");
    Drv d = linkedDriver(w, "S1");
    String trip = trip(w, d.id(), "34VE01", START, START.plus(1, ChronoUnit.DAYS));
    String vehicle = vehicleOf(w, trip);

    Map<String, Object> body = expense(w, "TOLL", "120");
    body.put("paidBy", "DRIVER");
    body.put("driverId", d.id());
    body.put("shipmentId", trip);
    body.put("receiptNo", "HGS-1");
    body.put("vatRate", "20");
    JsonNode saved =
        body(
            owner(w.t(), post(FLEET + "/vehicles/" + vehicle + "/expenses"), body)
                .andExpect(status().isCreated()));
    assertThat(saved.get("paidBy").asText()).isEqualTo("DRIVER");
    assertThat(saved.get("driverId").asText()).isEqualTo(d.id());
    assertThat(saved.get("receiptNo").asText()).isEqualTo("HGS-1");
    assertThat(saved.get("vatRate").decimalValue()).isEqualByComparingTo("20");
    assertThat(saved.get("netAmount").decimalValue()).isEqualByComparingTo("100");
    assertThat(saved.get("settlementId").isNull()).isTrue();
    assertThat(saved.get("tripCostId").isNull()).isFalse();
    String expenseId = saved.get("id").asText();

    // Tek trip_cost bağı; sürücü carisi ALACAK; kasa hareketsiz.
    JsonNode costs = costs(w, trip);
    assertThat(costs).hasSize(1);
    assertThat(costs.get(0).get("vehicleExpenseId").asText()).isEqualTo(expenseId);
    assertThat(costs.get(0).get("kind").asText()).isEqualTo("TOLL");
    assertThat(balance(w, d.accountId())).isEqualByComparingTo("-120");
    assertThat(fundBalance(w)).isEqualByComparingTo("0");

    // Ters kayıt: cari sıfırlanır, sefer maliyetinden düşer.
    owner(
            w.t(),
            post(FLEET + "/expenses/" + expenseId + "/reverse"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isNoContent());
    assertThat(balance(w, d.accountId())).isEqualByComparingTo("0");
    assertThat(costs(w, trip)).isEmpty();
  }

  @Test
  void dogrulamalarVeGeriyeUyumluluk() throws Exception {
    World w = world("vee-val");
    Drv d = linkedDriver(w, "S1");
    String vehicle = vehicle(w, "34VE02");
    String supplier = supplier(w);
    String url = FLEET + "/vehicles/" + vehicle + "/expenses";

    Map<String, Object> noDriver = expense(w, "FUEL", "100");
    noDriver.put("paidBy", "DRIVER");
    noDriver.put("liters", "10");
    noDriver.put("odometerKm", "1000");
    expect(owner(w.t(), post(url), noDriver), 400, "EXPENSE_DRIVER_REQUIRED");

    Map<String, Object> both = expense(w, "PARKING", "50");
    both.put("paidBy", "DRIVER");
    both.put("driverId", d.id());
    both.put("supplierAccountId", supplier);
    expect(owner(w.t(), post(url), both), 400, "EXPENSE_TARGET_REQUIRED");

    Map<String, Object> fundMissing = expense(w, "WASH", "50");
    fundMissing.put("paidBy", "FUND");
    expect(owner(w.t(), post(url), fundMissing), 400, "EXPENSE_TARGET_REQUIRED");

    // Eski istek (paidBy yok, tedarikçi) ve eski tür aynen çalışır.
    Map<String, Object> legacy = expense(w, "MAINTENANCE", "300");
    legacy.put("supplierAccountId", supplier);
    JsonNode old = body(owner(w.t(), post(url), legacy).andExpect(status().isCreated()));
    assertThat(old.get("paidBy").asText()).isEqualTo("SUPPLIER");
    assertThat(old.get("netAmount").isNull()).isTrue();

    // Yeni türler kasadan doğrudan ödenebilir (gider kalemi eşlemesi).
    for (String kind : new String[] {"TOLL", "FINE", "WASH", "PARKING", "OTHER"}) {
      Map<String, Object> direct = expense(w, kind, "10");
      direct.put("paidBy", "FUND");
      direct.put("fundAccountId", w.cash());
      JsonNode row = body(owner(w.t(), post(url), direct).andExpect(status().isCreated()));
      assertThat(row.get("kind").asText()).isEqualTo(kind);
      assertThat(row.get("settlementId").isNull()).isFalse();
    }
    assertThat(fundBalance(w)).isEqualByComparingTo("-50");

    // Kapalı/iptal sefere bağlanamaz; masraf da yazılmaz.
    String trip = trip(w, d.id(), "34VE03", START, START.plus(1, ChronoUnit.DAYS));
    owner(
            w.t(),
            post("/api/v1/shipment/shipments/" + trip + "/status"),
            Map.of("status", "CANCELLED", "message", "iptal"))
        .andExpect(status().isOk());
    Map<String, Object> toCancelled = expense(w, "TOLL", "40");
    toCancelled.put("paidBy", "DRIVER");
    toCancelled.put("driverId", d.id());
    toCancelled.put("shipmentId", trip);
    expect(
        owner(w.t(), post(FLEET + "/vehicles/" + vehicleOf(w, trip) + "/expenses"), toCancelled),
        409,
        "SHIPMENT_NOT_EDITABLE");
    assertThat(balance(w, d.accountId())).isEqualByComparingTo("0");

    // Yetkisiz kullanıcı 403.
    String viewer = userWith(w.t(), "izleyici", Set.of("FLEET_VIEW"));
    Map<String, Object> plain = expense(w, "WASH", "10");
    plain.put("paidBy", "FUND");
    plain.put("fundAccountId", w.cash());
    as(w.t(), viewer, post(url), plain).andExpect(status().isForbidden());
  }

  @Test
  void surucuBaskaSirketteyse422() throws Exception {
    World w = world("vee-co");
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
    String driverB = driverRecord(w.t(), "SB", branchB);
    Map<String, Object> body = expense(w, "TOLL", "30");
    body.put("paidBy", "DRIVER");
    body.put("driverId", driverB);
    expect(
        owner(w.t(), post(FLEET + "/vehicles/" + vehicle(w, "34VE04") + "/expenses"), body),
        422,
        "DRIVER_COMPANY_MISMATCH");
  }

  @Test
  void ayniFisIkinciKaynaktan409AllowDuplicateIleAsilir() throws Exception {
    World w = world("vee-dup");
    Drv d = linkedDriver(w, "S1");
    String trip = trip(w, d.id(), "34VE05", START, START.plus(1, ChronoUnit.DAYS));
    String vehicle = vehicleOf(w, trip);
    String url = FLEET + "/vehicles/" + vehicle + "/expenses";

    Map<String, Object> first = expense(w, "FUEL", "500");
    first.put("paidBy", "FUND");
    first.put("fundAccountId", w.cash());
    first.put("liters", "20");
    first.put("odometerKm", "1000");
    first.put("station", "Shell Gebze");
    first.put("receiptNo", "FIS-9");
    owner(w.t(), post(url), first).andExpect(status().isCreated());

    Map<String, Object> again = new HashMap<>(first);
    again.put("receiptNo", " fis-9 ");
    again.put("odometerKm", "1001");
    expect(owner(w.t(), post(url), again), 409, "DUPLICATE_RECEIPT");
    // Başka istasyon aynı fiş no ile mükerrer sayılmaz.
    Map<String, Object> otherStation = new HashMap<>(again);
    otherStation.put("station", "Opet Kartal");
    otherStation.put("odometerKm", "1002");
    owner(w.t(), post(url), otherStation).andExpect(status().isCreated());
    again.put("allowDuplicate", true);
    again.put("odometerKm", "1003");
    owner(w.t(), post(url), again).andExpect(status().isCreated());

    // Sürücünün PWA'dan girdiği aynı fiş 409; PWA'da mükerrer onayı olmadığından ileti ofise
    // yönlendirir (sürücü işlemi kuyruktan kaldırabilir).
    mvc.perform(
            multipart("/api/v1/driver/trips/" + trip + "/expenses")
                .param("clientId", UUID.randomUUID().toString())
                .param("kind", "FUEL")
                .param("amount", "500")
                .param("currency", "TRY")
                .param("date", TODAY.toString())
                .param("receiptNo", "FIS-9")
                .with(user(w.t(), d.token())))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("DUPLICATE_RECEIPT"))
        .andExpect(
            jsonPath("$.message").value(org.hamcrest.Matchers.containsString("ofisle görüşün")));

    // Ofisten girilen sürücü masrafı da aynı denetimden geçer.
    Map<String, Object> office = new HashMap<>();
    office.put("driverId", d.id());
    office.put("kind", "FUEL");
    office.put("money", money("500"));
    office.put("date", TODAY.toString());
    office.put("channel", "PHONE");
    office.put("receiptNo", "FIS-9");
    expect(
        owner(w.t(), post("/api/v1/shipment/driver-expenses"), office), 409, "DUPLICATE_RECEIPT");
    office.put("allowDuplicate", true);
    owner(w.t(), post("/api/v1/shipment/driver-expenses"), office).andExpect(status().isCreated());

    // Sürücü masrafındaki fiş, araç masrafında da yakalanır.
    office.put("receiptNo", "FIS-10");
    office.put("allowDuplicate", false);
    owner(w.t(), post("/api/v1/shipment/driver-expenses"), office).andExpect(status().isCreated());
    Map<String, Object> fromVehicle = expense(w, "TOLL", "10");
    fromVehicle.put("paidBy", "FUND");
    fromVehicle.put("fundAccountId", w.cash());
    fromVehicle.put("receiptNo", "FIS-10");
    expect(owner(w.t(), post(url), fromVehicle), 409, "DUPLICATE_RECEIPT");
  }

  // --- yardımcılar

  private Map<String, Object> expense(World w, String kind, String amount) {
    Map<String, Object> body = new HashMap<>();
    body.put("kind", kind);
    body.put("date", TODAY.toString());
    body.put("money", money(amount));
    body.put("branchId", w.branch());
    return body;
  }

  private String supplier(World w) throws Exception {
    return id(
        owner(
            w.t(),
            post("/api/v1/finance/accounts"),
            Map.of("code", "T1", "name", "Tedarikçi", "type", "SUPPLIER")));
  }

  private String vehicleOf(World w, String trip) throws Exception {
    return body(owner(w.t(), get("/api/v1/shipment/shipments/" + trip), null))
        .get("legs")
        .get(0)
        .get("vehicleId")
        .asText();
  }

  private JsonNode costs(World w, String trip) throws Exception {
    return body(owner(w.t(), get("/api/v1/shipment/shipments/" + trip + "/costs"), null));
  }

  private java.math.BigDecimal fundBalance(World w) throws Exception {
    for (JsonNode fund : body(owner(w.t(), get("/api/v1/finance/funds"), null))) {
      if (w.cash().equals(fund.get("id").asText())) {
        return fund.get("balance").decimalValue();
      }
    }
    throw new IllegalStateException("kasa yok");
  }

  private static void expect(ResultActions actions, int status, String code) throws Exception {
    actions.andExpect(status().is(status)).andExpect(jsonPath("$.code").value(code));
  }
}
