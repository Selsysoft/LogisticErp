package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.finance.SettlementTestSupport;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.junit.jupiter.api.Test;

/**
 * P7-B6 (7.13): poliçe, MTV ve aylara dağıtım. Kayıt tek araç masrafı üretir (ödeme tarihinde tek
 * cari/kasa hareketi), ilgili araç belgesinin bitişini günceller; yıllık gider sorguda gün oranıyla
 * aylara dağılır (yuvarlama son aya), fesihte kalan dönem ayrı gösterilir; defter kaydı dağıtımdan
 * etkilenmez; yetki ve iş yeri kapsamı.
 */
class VehiclePolicyIT extends SettlementTestSupport {

  private static final String POLICIES = "/api/v1/fleet/policies";
  private static final String FIXED = "/api/v1/fleet/fixed-costs";

  @Test
  void tamYilPoliceOnIkiAyaDagilirBelgeBitisiGuncellenirDefterTekKayit() throws Exception {
    World w = world("pol1");
    UUID insurer = account(w, AccountType.SUPPLIER, null);
    String vehicle = vehicle(w, "34PL01");

    Map<String, Object> request = policy(w, "TRAFFIC_INSURANCE", "2026-01-01", "2026-12-31");
    request.put("supplierAccountId", insurer.toString());
    request.put("policyNo", "TRF-2026-1");
    JsonNode created =
        body(
            sendJson(w.t(), null, post(vehicles(vehicle) + "/policies"), request)
                .andExpect(status().isCreated()));
    assertThat(created.get("type").asText()).isEqualTo("TRAFFIC_INSURANCE");
    assertThat(created.get("status").asText()).isEqualTo("ACTIVE");
    assertThat(created.get("plate").asText()).isEqualTo("34PL01");
    assertThat(created.get("vehicleExpenseId").isNull()).isFalse();
    assertThat(created.get("complianceDocumentId").isNull()).isFalse();

    // Tek cari hareketi, ödeme tarihinde, masrafın kaynağıyla.
    assertThat(accountNet(w, insurer)).isEqualByComparingTo("-1000");
    assertThat(
            count(
                w,
                "select count(*) from %s.account_transaction where account_id = ?"
                    + " and source_type = 'VEHICLE_EXPENSE' and transaction_date = '2026-01-05'",
                insurer))
        .isEqualTo(1);
    assertThat(
            count(
                w,
                "select count(*) from %s.vehicle_expense where id = ?::uuid"
                    + " and expense_date = '2026-01-05' and amount = 1000",
                created.get("vehicleExpenseId").asText()))
        .isEqualTo(1);

    // Aynı araç + tür + poliçe no (büyük/küçük harf, boşluk duyarsız) ya da aynı dönem ikinci kez
    // girilemez; cariye ikinci alacak yazılmaz.
    Map<String, Object> again = new java.util.HashMap<>(request);
    again.put("policyNo", " trf-2026-1 ");
    again.put("startDate", "2026-02-01");
    expect(
        sendJson(w.t(), null, post(vehicles(vehicle) + "/policies"), again),
        409,
        "POLICY_DUPLICATE");
    Map<String, Object> samePeriod = new java.util.HashMap<>(request);
    samePeriod.remove("policyNo");
    expect(
        sendJson(w.t(), null, post(vehicles(vehicle) + "/policies"), samePeriod),
        409,
        "POLICY_DUPLICATE");
    assertThat(accountNet(w, insurer)).isEqualByComparingTo("-1000");

    // Belge bitişi güncellendi.
    JsonNode documents =
        body(
            send(w.t(), null, get("/api/v1/fleet/VEHICLE/" + vehicle + "/documents"))
                .andExpect(status().isOk()));
    assertThat(documents).hasSize(1);
    assertThat(documents.get(0).get("docType").asText()).isEqualTo("TRAFFIC_INSURANCE");
    assertThat(documents.get(0).get("expiresOn").asText()).isEqualTo("2026-12-31");
    assertThat(documents.get(0).get("number").asText()).isEqualTo("TRF-2026-1");

    // 12 aya gün oranıyla; toplam gidere eşit, yuvarlama son aya.
    JsonNode allocation = allocation(w, null, vehicle, 2026);
    JsonNode months = allocation.get("months");
    assertThat(months).hasSize(12);
    assertThat(months.get(0).get("amount").decimalValue()).isEqualByComparingTo("84.93");
    assertThat(months.get(1).get("amount").decimalValue()).isEqualByComparingTo("76.71");
    assertThat(months.get(3).get("amount").decimalValue()).isEqualByComparingTo("82.19");
    assertThat(months.get(11).get("amount").decimalValue()).isEqualByComparingTo("84.95");
    BigDecimal sum = BigDecimal.ZERO;
    for (JsonNode month : months) {
      sum = sum.add(month.get("amount").decimalValue());
    }
    assertThat(sum).isEqualByComparingTo("1000");
    assertThat(allocation.get("total").decimalValue()).isEqualByComparingTo("1000");
    assertThat(allocation.get("remainingTotal").decimalValue()).isEqualByComparingTo("0");
    assertThat(allocation.get("policies")).hasSize(1);
    assertThat(allocation.get("policies").get(0).get("allocatedInYear").decimalValue())
        .isEqualByComparingTo("1000");
    assertThat(allocation(w, null, vehicle, 2025).get("total").decimalValue())
        .isEqualByComparingTo("0");

    // Defter kaydı dağıtımdan etkilenmez.
    assertThat(accountNet(w, insurer)).isEqualByComparingTo("-1000");
    assertThat(
            count(w, "select count(*) from %s.account_transaction where account_id = ?", insurer))
        .isEqualTo(1);

    // Liste.
    JsonNode list =
        body(send(w.t(), null, get(vehicles(vehicle) + "/policies")).andExpect(status().isOk()));
    assertThat(list).hasSize(1);

    // Masraf poliçeden bağımsız ters çevrilemez; poliçe iptali masrafı ve belgeyi kapatır.
    String policyId = created.get("id").asText();
    expect(
        sendJson(
            w.t(),
            null,
            post("/api/v1/fleet/expenses/" + created.get("vehicleExpenseId").asText() + "/reverse"),
            Map.of("date", TODAY.toString())),
        422,
        "POLICY_EXPENSE");
    JsonNode reversed =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(POLICIES + "/" + policyId + "/reverse"),
                    Map.of("date", TODAY.toString()))
                .andExpect(status().isOk()));
    assertThat(reversed.get("status").asText()).isEqualTo("REVERSED");
    assertThat(audits(w, "EXPENSE_REVERSED", "VEHICLE_POLICY:" + policyId)).isEqualTo(1);
    assertThat(accountNet(w, insurer)).isEqualByComparingTo("0");
    assertThat(
            body(send(w.t(), null, get("/api/v1/fleet/VEHICLE/" + vehicle + "/documents"))
                    .andExpect(status().isOk()))
                .size())
        .isZero();
    assertThat(allocation(w, null, vehicle, 2026).get("total").decimalValue())
        .isEqualByComparingTo("0");
    expect(
        sendJson(
            w.t(),
            null,
            post(POLICIES + "/" + policyId + "/reverse"),
            Map.of("date", "2026-11-01")),
        409,
        "POLICY_REVERSED");
  }

  @Test
  void yilOrtasindaSatilanAractaKalanDonemAyriGosterilir() throws Exception {
    World w = world("pol2");
    String vehicle = vehicle(w, "34PL02");
    Map<String, Object> request = policy(w, "CASCO", "2026-01-01", "2026-12-31");
    request.put("money", Map.of("amount", "1200", "currency", "TRY"));
    request.put("fundAccountId", w.fundA1());
    request.put("insurerName", "Örnek Sigorta");
    JsonNode created =
        body(
            sendJson(w.t(), null, post(vehicles(vehicle) + "/policies"), request)
                .andExpect(status().isCreated()));
    assertThat(fundNet(w, w.fundA1())).isEqualByComparingTo("-1200");
    JsonNode documents =
        body(
            send(w.t(), null, get("/api/v1/fleet/VEHICLE/" + vehicle + "/documents"))
                .andExpect(status().isOk()));
    assertThat(documents.get(0).get("docType").asText()).isEqualTo("KASKO");

    String id = created.get("id").asText();
    expect(
        sendJson(
            w.t(), null, post(POLICIES + "/" + id + "/terminate"), Map.of("date", "2027-02-01")),
        422,
        "POLICY_TERMINATION_INVALID");
    JsonNode terminated =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(POLICIES + "/" + id + "/terminate"),
                    Map.of("date", "2026-06-30"))
                .andExpect(status().isOk()));
    assertThat(terminated.get("terminatedOn").asText()).isEqualTo("2026-06-30");

    JsonNode allocation = allocation(w, null, vehicle, 2026);
    JsonNode months = allocation.get("months");
    assertThat(months.get(0).get("amount").decimalValue()).isEqualByComparingTo("101.92");
    assertThat(months.get(1).get("amount").decimalValue()).isEqualByComparingTo("92.05");
    assertThat(months.get(5).get("amount").decimalValue()).isEqualByComparingTo("98.63");
    for (int m = 6; m < 12; m++) {
      assertThat(months.get(m).get("amount").decimalValue()).isEqualByComparingTo("0");
    }
    assertThat(allocation.get("total").decimalValue()).isEqualByComparingTo("595.07");
    assertThat(allocation.get("remainingTotal").decimalValue()).isEqualByComparingTo("604.93");
    JsonNode row = allocation.get("policies").get(0);
    assertThat(row.get("remainingFrom").asText()).isEqualTo("2026-07-01");
    assertThat(row.get("remainingTo").asText()).isEqualTo("2026-12-31");
    assertThat(row.get("remainingAmount").decimalValue()).isEqualByComparingTo("604.93");
    // Fesih finans yazmaz.
    assertThat(fundNet(w, w.fundA1())).isEqualByComparingTo("-1200");
  }

  /** Paket 15 K3: CMR sigortası poliçesi dorsenin CMR belgesini yeniler. */
  @Test
  void cmrPolicesiDorseninCmrBelgesiniYeniler() throws Exception {
    World w = world("pol4");
    UUID insurer = account(w, AccountType.SUPPLIER, null);
    String trailer =
        id(
            sendJson(
                w.t(),
                null,
                post("/api/v1/fleet/vehicles"),
                Map.of(
                    "plate",
                    "34PL04",
                    "kind",
                    "TRAILER",
                    "ownership",
                    "OWNED",
                    "status",
                    "ACTIVE")));
    Map<String, Object> request = policy(w, "CMR_INSURANCE", "2026-01-01", "2026-12-31");
    request.put("supplierAccountId", insurer.toString());
    request.put("policyNo", "CMR-1");
    JsonNode created =
        body(
            sendJson(w.t(), null, post(vehicles(trailer) + "/policies"), request)
                .andExpect(status().isCreated()));
    assertThat(created.get("type").asText()).isEqualTo("CMR_INSURANCE");
    assertThat(created.get("complianceDocumentId").isNull()).isFalse();
    JsonNode documents =
        body(
            send(w.t(), null, get("/api/v1/fleet/VEHICLE/" + trailer + "/documents"))
                .andExpect(status().isOk()));
    assertThat(documents).hasSize(1);
    assertThat(documents.get(0).get("docType").asText()).isEqualTo("CMR_INSURANCE");
    assertThat(documents.get(0).get("expiresOn").asText()).isEqualTo("2026-12-31");
    assertThat(documents.get(0).get("number").asText()).isEqualTo("CMR-1");
  }

  @Test
  void mtvBelgeUretmezYillaraBolunur() throws Exception {
    World w = world("pol3");
    String vehicle = vehicle(w, "34PL03");
    Map<String, Object> request = policy(w, "MTV", "2026-07-01", "2027-06-30");
    request.put("money", Map.of("amount", "730", "currency", "TRY"));
    request.put("fundAccountId", w.fundA1());
    JsonNode created =
        body(
            sendJson(w.t(), null, post(vehicles(vehicle) + "/policies"), request)
                .andExpect(status().isCreated()));
    assertThat(created.get("complianceDocumentId").isNull()).isTrue();
    assertThat(
            body(send(w.t(), null, get("/api/v1/fleet/VEHICLE/" + vehicle + "/documents"))
                    .andExpect(status().isOk()))
                .size())
        .isZero();
    BigDecimal first = allocation(w, null, vehicle, 2026).get("total").decimalValue();
    BigDecimal second = allocation(w, null, vehicle, 2027).get("total").decimalValue();
    assertThat(first).isEqualByComparingTo("368");
    assertThat(first.add(second)).isEqualByComparingTo("730");
  }

  @Test
  void yetkiKapsamVeDogrulama() throws Exception {
    World w = world("pol4");
    UUID insurer = account(w, AccountType.SUPPLIER, null);
    String vehicle = vehicle(w, "34PL04");
    Map<String, Object> request = policy(w, "TRAFFIC_INSURANCE", "2026-01-01", "2026-12-31");
    request.put("supplierAccountId", insurer.toString());
    String id = id(sendJson(w.t(), null, post(vehicles(vehicle) + "/policies"), request));

    String warehouse = userWithRole(w, "depo", "WAREHOUSE");
    send(w.t(), warehouse, get(vehicles(vehicle) + "/policies")).andExpect(status().isForbidden());
    send(w.t(), warehouse, get(vehicles(vehicle) + "/policy-allocation").param("year", "2026"))
        .andExpect(status().isForbidden());
    sendJson(w.t(), warehouse, post(vehicles(vehicle) + "/policies"), request)
        .andExpect(status().isForbidden());
    sendJson(
            w.t(),
            warehouse,
            post(POLICIES + "/" + id + "/terminate"),
            Map.of("date", "2026-06-01"))
        .andExpect(status().isForbidden());
    sendJson(w.t(), warehouse, post(POLICIES + "/" + id + "/reverse"), Map.of())
        .andExpect(status().isForbidden());

    String limited = limitedUser(w, "filo", "FLEET_MANAGER", List.of(w.a2()));
    expect(
        sendJson(w.t(), limited, post(vehicles(vehicle) + "/policies"), request),
        403,
        "BRANCH_OUT_OF_SCOPE");
    expect(
        sendJson(
            w.t(), limited, post(POLICIES + "/" + id + "/terminate"), Map.of("date", "2026-06-01")),
        403,
        "BRANCH_OUT_OF_SCOPE");
    assertThat(body(send(w.t(), limited, get(vehicles(vehicle) + "/policies")))).isEmpty();
    assertThat(allocation(w, limited, vehicle, 2026).get("total").decimalValue())
        .isEqualByComparingTo("0");

    Map<String, Object> reversedDates = policy(w, "CASCO", "2026-12-31", "2026-01-01");
    reversedDates.put("supplierAccountId", insurer.toString());
    expect(
        sendJson(w.t(), null, post(vehicles(vehicle) + "/policies"), reversedDates),
        422,
        "POLICY_DATES_INVALID");
    Map<String, Object> noInsurer = policy(w, "CASCO", "2026-01-01", "2026-12-31");
    noInsurer.put("fundAccountId", w.fundA1());
    expect(
        sendJson(w.t(), null, post(vehicles(vehicle) + "/policies"), noInsurer),
        422,
        "POLICY_INSURER_REQUIRED");
    Map<String, Object> noType = policy(w, "CASCO", "2026-01-01", "2026-12-31");
    noType.remove("type");
    sendJson(w.t(), null, post(vehicles(vehicle) + "/policies"), noType)
        .andExpect(status().isBadRequest());
    expect(
        send(w.t(), null, get(vehicles(vehicle) + "/policy-allocation").param("year", "1900")),
        400,
        "YEAR_INVALID");
    expect(
        send(
            w.t(),
            null,
            get(vehicles(UUID.randomUUID().toString()) + "/policy-allocation")
                .param("year", "2026")),
        404,
        "VEHICLE_NOT_FOUND");
    expect(
        sendJson(
            w.t(),
            null,
            post(POLICIES + "/" + UUID.randomUUID() + "/terminate"),
            Map.of("date", "2026-06-01")),
        404,
        "POLICY_NOT_FOUND");
  }

  /**
   * DA-20b P1: poliçe sabit giderin tek kaynağıdır. Poliçe araç kapsamlı yıllık tanım üretir (salt
   * okunur; düzenleme/silme 409), aynı türde kesişen elle tanım 409; fesihte tanım biter, iptalde
   * silinir. Muayene sigortacı istemez ve HGS/MTV/muayene türünde tanım üretir.
   */
  @Test
  void policeSabitGiderTanimininTekKaynagidir() throws Exception {
    World w = world("pol-fx");
    UUID insurer = account(w, AccountType.SUPPLIER, null);
    String vehicle = vehicle(w, "34PL09");
    Map<String, Object> casco = policy(w, "CASCO", "2026-01-01", "2026-12-31");
    casco.put("supplierAccountId", insurer.toString());
    String policyId =
        id(
            sendJson(w.t(), null, post(vehicles(vehicle) + "/policies"), casco)
                .andExpect(status().isCreated()));
    JsonNode defs = fixedCosts(w, vehicle);
    assertThat(defs).hasSize(1);
    JsonNode def = defs.get(0);
    assertThat(def.get("source").asText()).isEqualTo("POLICY");
    assertThat(def.get("vehiclePolicyId").asText()).isEqualTo(policyId);
    assertThat(def.get("kind").asText()).isEqualTo("INSURANCE_KASKO");
    assertThat(def.get("period").asText()).isEqualTo("YEAR");
    assertThat(def.get("amount").decimalValue()).isEqualByComparingTo("1000");
    String defId = def.get("id").asText();

    Map<String, Object> manual = new HashMap<>();
    manual.put("scope", "VEHICLE");
    manual.put("vehicleId", vehicle);
    manual.put("kind", "INSURANCE_KASKO");
    manual.put("label", "Elle kasko");
    manual.put("money", Map.of("amount", "100", "currency", "TRY"));
    manual.put("period", "MONTH");
    manual.put("validFrom", "2026-03-01");
    expect(sendJson(w.t(), null, post(FIXED), manual), 409, "FIXED_COST_POLICY_OVERLAP");
    expect(sendJson(w.t(), null, put(FIXED + "/" + defId), manual), 409, "FIXED_COST_FROM_POLICY");
    expect(send(w.t(), null, delete(FIXED + "/" + defId)), 409, "FIXED_COST_FROM_POLICY");
    // Poliçeden önce biten elle tanım çakışmaz.
    manual.put("validFrom", "2025-01-01");
    manual.put("validTo", "2025-12-31");
    sendJson(w.t(), null, post(FIXED), manual).andExpect(status().isCreated());

    sendJson(
            w.t(),
            null,
            post(POLICIES + "/" + policyId + "/terminate"),
            Map.of("date", "2026-06-30"))
        .andExpect(status().isOk());
    assertThat(policyDef(fixedCosts(w, vehicle)).get("validTo").asText()).isEqualTo("2026-06-30");

    // Muayene: sigortacı istemez, HGS/MTV/muayene tanımı üretir.
    Map<String, Object> inspection = policy(w, "INSPECTION", "2026-01-01", "2026-12-31");
    inspection.put("fundAccountId", w.fundA1());
    String inspectionId =
        id(
            sendJson(w.t(), null, post(vehicles(vehicle) + "/policies"), inspection)
                .andExpect(status().isCreated()));
    boolean found = false;
    for (JsonNode row : fixedCosts(w, vehicle)) {
      if (inspectionId.equals(row.path("vehiclePolicyId").asText())) {
        found = "TOLL_TAX_INSPECTION".equals(row.get("kind").asText());
      }
    }
    assertThat(found).isTrue();

    sendJson(w.t(), null, post(POLICIES + "/" + policyId + "/reverse"), Map.of())
        .andExpect(status().isOk());
    for (JsonNode row : fixedCosts(w, vehicle)) {
      assertThat(row.path("vehiclePolicyId").asText()).isNotEqualTo(policyId);
    }
  }

  private JsonNode fixedCosts(World w, String vehicle) throws Exception {
    return body(
        send(w.t(), null, get(FIXED).param("vehicleId", vehicle)).andExpect(status().isOk()));
  }

  private static JsonNode policyDef(JsonNode defs) {
    for (JsonNode row : defs) {
      if ("POLICY".equals(row.get("source").asText())) {
        return row;
      }
    }
    throw new AssertionError("poliçe tanımı yok");
  }

  // --- yardımcılar

  private static String vehicles(String vehicle) {
    return "/api/v1/fleet/vehicles/" + vehicle;
  }

  private static Map<String, Object> policy(World w, String type, String start, String end) {
    Map<String, Object> body = new HashMap<>();
    body.put("type", type);
    body.put("startDate", start);
    body.put("endDate", end);
    body.put("paymentDate", "2026-01-05");
    body.put("branchId", w.a1());
    body.put("money", Map.of("amount", "1000", "currency", "TRY"));
    return body;
  }

  private JsonNode allocation(World w, String token, String vehicle, int year) throws Exception {
    return body(
        send(
                w.t(),
                token,
                get(vehicles(vehicle) + "/policy-allocation").param("year", String.valueOf(year)))
            .andExpect(status().isOk()));
  }
}
