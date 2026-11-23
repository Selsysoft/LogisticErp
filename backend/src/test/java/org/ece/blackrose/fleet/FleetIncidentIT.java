package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.finance.SettlementTestSupport;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.notification.DailyDigestMailer;
import org.ece.blackrose.tenant.TenantContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/**
 * P7-B4 (7.8, 9.26): ceza ve hasar/kaza kaydı. Olay bir araç masrafı üretir ve ona bağlanır (ayrı
 * defter yolu yok); "sürücüye yaz" masraf payı (DRIVER) açar, iptali ters kayıttır; sürücü o
 * tarihteki eşlemeden önerilir; indirimli ödeme günü yaklaşınca günlük özetin filo bölümüne düşer;
 * dökümde ceza/hasar satırı; yetki ve iş yeri kapsamı.
 */
class FleetIncidentIT extends SettlementTestSupport {

  private static final String INCIDENTS = "/api/v1/fleet/incidents";

  @Autowired DailyDigestMailer digest;

  @Test
  void olayMasrafUretirSurucuPayiTersKayitlaKapanirDokumdeGorunur() throws Exception {
    World w = world("inc1");
    UUID authority = account(w, AccountType.SUPPLIER, null);
    String vehicle = vehicle(w, "34IN01");
    Map<String, String> driver = driver(w, "IN1", w.a1());
    UUID driverAccount = UUID.fromString(driver.get("accountId"));

    Map<String, Object> request = incident(w, vehicle, "TRAFFIC_FINE", "1000");
    request.put("driverId", driver.get("id"));
    request.put("paidBy", "SUPPLIER");
    request.put("supplierAccountId", authority.toString());
    request.put("discountDeadline", TODAY.plusDays(10).toString());
    request.put("location", "Gebze gişeleri");
    request.put("documentNo", "TC-0001");
    JsonNode created =
        body(sendJson(w.t(), null, post(INCIDENTS), request).andExpect(status().isCreated()));
    String id = created.get("id").asText();
    String expense = created.get("vehicleExpenseId").asText();
    assertThat(created.get("type").asText()).isEqualTo("TRAFFIC_FINE");
    assertThat(created.get("expenseKind").asText()).isEqualTo("FINE");
    assertThat(created.get("paid").asBoolean()).isFalse();
    assertThat(created.get("plate").asText()).isEqualTo("34IN01");
    assertThat(created.get("driverName").asText()).isEqualTo("Sürücü IN1");
    assertThat(created.get("driverShare").isNull()).isTrue();

    // (1) Tek kaynak: olay masrafa bağlı; cari hareketi yalnız masrafın kaynağıyla yazılır.
    assertThat(
            count(
                w,
                "select count(*) from %s.fleet_incident where id = ?::uuid"
                    + " and vehicle_expense_id = ?::uuid",
                id,
                expense))
        .isEqualTo(1);
    assertThat(
            count(
                w,
                "select count(*) from %s.vehicle_expense where id = ?::uuid and kind = 'FINE'"
                    + " and driver_id = ?::uuid and amount = 1000",
                expense,
                driver.get("id")))
        .isEqualTo(1);
    assertThat(accountNet(w, authority)).isEqualByComparingTo("-1000");
    assertThat(
            count(
                w,
                "select count(*) from %s.account_transaction where source_type not in"
                    + " ('VEHICLE_EXPENSE', 'COST_SHARE')"))
        .isZero();

    // Sürücüye kısmi yaz: 400 sürücü, 600 bize ait; sürücü carisine BORÇ (kaynak COST_SHARE).
    JsonNode partial =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(INCIDENTS + "/" + id + "/driver-share"),
                    Map.of("amount", "400", "date", TODAY.toString()))
                .andExpect(status().isOk()));
    assertThat(new BigDecimal(partial.get("driverShare").get("amount").asText()))
        .isEqualByComparingTo("400");
    assertThat(accountNet(w, driverAccount)).isEqualByComparingTo("400");
    assertThat(
            count(
                w,
                "select count(*) from %s.cost_share where source_type = 'VEHICLE_EXPENSE'"
                    + " and source_id = ?::uuid and status <> 'REVERSED'",
                expense))
        .isEqualTo(2);

    // Tam tutar: eski takım ters kayıtla kapanır, yeni pay 1000.
    sendJson(
            w.t(),
            null,
            post(INCIDENTS + "/" + id + "/driver-share"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());
    assertThat(accountNet(w, driverAccount)).isEqualByComparingTo("1000");
    expect(
        sendJson(
            w.t(),
            null,
            post(INCIDENTS + "/" + id + "/driver-share"),
            Map.of("amount", "1500", "date", TODAY.toString())),
        422,
        "DRIVER_SHARE_EXCEEDS");

    // Dökümde ceza/hasar satırı (araç masrafı satırı ikinci kez sayılmaz).
    JsonNode ledger =
        body(
            send(w.t(), null, get("/api/v1/fleet/vehicles/" + vehicle + "/ledger"))
                .andExpect(status().isOk()));
    JsonNode rows = ledger.get("content");
    assertThat(types(rows)).contains("INCIDENT", "COST_SHARE").doesNotContain("FINE");
    JsonNode row = ofType(rows, "INCIDENT");
    assertThat(row.get("amountTl").decimalValue()).isEqualByComparingTo("1000");
    assertThat(row.get("expense").asBoolean()).isTrue();
    assertThat(row.get("reference").asText()).isEqualTo("TC-0001");
    JsonNode driverLedger =
        body(
            send(w.t(), null, get("/api/v1/fleet/drivers/" + driver.get("id") + "/ledger"))
                .andExpect(status().isOk()));
    assertThat(types(driverLedger.get("content"))).containsExactly("INCIDENT");
    assertThat(
            body(send(
                        w.t(),
                        null,
                        get("/api/v1/fleet/vehicles/" + vehicle + "/ledger")
                            .param("type", "INCIDENT"))
                    .andExpect(status().isOk()))
                .get("content"))
        .hasSize(1);

    // (4) İptal ters kayıttır: sürücü bakiyesi sıfır, satırlar silinmez.
    JsonNode cancelled =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(INCIDENTS + "/" + id + "/driver-share/cancel"),
                    Map.of("date", TODAY.toString()))
                .andExpect(status().isOk()));
    assertThat(cancelled.get("driverShare").isNull()).isTrue();
    assertThat(accountNet(w, driverAccount)).isEqualByComparingTo("0");
    assertThat(
            count(
                w,
                "select count(*) from %s.account_transaction where account_id = ?"
                    + " and source_type = 'COST_SHARE'",
                driverAccount))
        .isEqualTo(2);
    // İki pay yazımı + iki ters kayıt; satır silinmez.
    assertThat(
            count(
                w,
                "select count(*) from %s.account_transaction where account_id = ?"
                    + " and deleted = false",
                driverAccount))
        .isEqualTo(4);
    assertThat(
            count(
                w,
                "select count(*) from %s.cost_share where source_id = ?::uuid"
                    + " and status <> 'REVERSED'",
                expense))
        .isZero();
    expect(
        sendJson(
            w.t(),
            null,
            post(INCIDENTS + "/" + id + "/driver-share/cancel"),
            Map.of("date", TODAY.toString())),
        409,
        "DRIVER_SHARE_NOT_FOUND");

    // Ödendi işareti (finans yazımı yok) ve olay iptali: masraf ters kayıtla kapanır.
    JsonNode paid =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(INCIDENTS + "/" + id + "/paid"),
                    Map.of("date", TODAY.toString()))
                .andExpect(status().isOk()));
    assertThat(paid.get("paid").asBoolean()).isTrue();
    assertThat(paid.get("paidOn").asText()).isEqualTo(TODAY.toString());
    // Etkin olayın masrafı tek başına ters çevrilemez; iptal olay kaydından yapılır.
    expect(
        sendJson(
            w.t(),
            null,
            post("/api/v1/fleet/expenses/" + expense + "/reverse"),
            Map.of("date", TODAY.toString())),
        422,
        "INCIDENT_EXPENSE");
    sendJson(w.t(), null, post(INCIDENTS + "/" + id + "/reverse"), Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());
    assertThat(accountNet(w, authority)).isEqualByComparingTo("0");
    JsonNode reversed =
        body(send(w.t(), null, get(INCIDENTS + "/" + id)).andExpect(status().isOk()));
    assertThat(reversed.get("status").asText()).isEqualTo("REVERSED");
    expect(
        sendJson(
            w.t(),
            null,
            post(INCIDENTS + "/" + id + "/driver-share"),
            Map.of("date", TODAY.toString())),
        409,
        "INCIDENT_REVERSED");
    expect(
        sendJson(
            w.t(), null, post(INCIDENTS + "/" + id + "/reverse"), Map.of("date", TODAY.toString())),
        409,
        "INCIDENT_REVERSED");

    // Kasadan ödenen hasar: ödendi sayılır, tür onarım; sürücüsüz olayda pay 422.
    Map<String, Object> damage = incident(w, vehicle, "DAMAGE", "250");
    damage.put("paidBy", "FUND");
    damage.put("fundAccountId", w.fundA1());
    JsonNode dmg =
        body(sendJson(w.t(), null, post(INCIDENTS), damage).andExpect(status().isCreated()));
    assertThat(dmg.get("paid").asBoolean()).isTrue();
    assertThat(dmg.get("expenseKind").asText()).isEqualTo("REPAIR");
    assertThat(fundNet(w, w.fundA1())).isEqualByComparingTo("-250");
    expect(
        sendJson(
            w.t(),
            null,
            post(INCIDENTS + "/" + dmg.get("id").asText() + "/driver-share"),
            Map.of("date", TODAY.toString())),
        422,
        "INCIDENT_DRIVER_REQUIRED");

    // Liste: aramalı süzgeç (plaka, belge no, yer) ve tür süzgeci.
    JsonNode list =
        body(
            send(w.t(), null, get(INCIDENTS).param("search", "tc-0001"))
                .andExpect(status().isOk()));
    assertThat(list.get("totalElements").asLong()).isEqualTo(1);
    assertThat(
            body(send(w.t(), null, get(INCIDENTS).param("type", "DAMAGE")))
                .get("totalElements")
                .asLong())
        .isEqualTo(1);
    assertThat(
            body(send(w.t(), null, get(INCIDENTS).param("search", "34in01")))
                .get("totalElements")
                .asLong())
        .isEqualTo(2);
    assertThat(
            body(send(w.t(), null, get(INCIDENTS).param("paid", "false")))
                .get("totalElements")
                .asLong())
        .isZero();
  }

  @Test
  void surucuTariheGoreDogruEslemedenOnerilir() throws Exception {
    World w = world("inc2");
    String vehicle = vehicle(w, "34IN02");
    Map<String, String> first = driver(w, "IN2A", w.a1());
    Map<String, String> second = driver(w, "IN2B", w.a1());
    assign(w, vehicle, first.get("id"), TODAY.minusDays(30));
    sendJson(
            w.t(),
            null,
            post("/api/v1/fleet/vehicles/" + vehicle + "/drivers/close"),
            Map.of("validTo", TODAY.minusDays(11).toString()))
        .andExpect(status().isOk());
    assign(w, vehicle, second.get("id"), TODAY.minusDays(10));

    assertThat(suggest(w, vehicle, TODAY.minusDays(20)).get("driverId").asText())
        .isEqualTo(first.get("id"));
    assertThat(suggest(w, vehicle, TODAY.minusDays(11)).get("driverId").asText())
        .isEqualTo(first.get("id"));
    JsonNode current = suggest(w, vehicle, TODAY.minusDays(5));
    assertThat(current.get("driverId").asText()).isEqualTo(second.get("id"));
    assertThat(current.get("driverName").asText()).isEqualTo("Sürücü IN2B");
    assertThat(current.get("validFrom").asText()).isEqualTo(TODAY.minusDays(10).toString());
    assertThat(suggest(w, vehicle, TODAY.minusDays(40)).get("driverId").isNull()).isTrue();
    expect(
        send(
            w.t(),
            null,
            get(INCIDENTS + "/suggest-driver")
                .param("vehicleId", UUID.randomUUID().toString())
                .param("date", TODAY.toString())),
        404,
        "VEHICLE_NOT_FOUND");
  }

  @Test
  void indirimliOdemeGunuYaklasincaGunlukOzetteFiloBolumunde() throws Exception {
    World w = world("inc3");
    UUID authority = account(w, AccountType.SUPPLIER, null);
    String vehicle = vehicle(w, "34IN03");
    String other = vehicle(w, "34IN33");
    String paidVehicle = vehicle(w, "34IN34");
    fine(w, vehicle, authority, TODAY.plusDays(3));
    fine(w, other, authority, TODAY.plusDays(5));
    String paid = fine(w, paidVehicle, authority, TODAY.plusDays(1));
    sendJson(w.t(), null, post(INCIDENTS + "/" + paid + "/paid"), Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());

    TenantContext.set(w.t(), w.schema());
    try {
      assertThat(digest.sendForCurrentTenant(TODAY)).isPositive();
    } finally {
      TenantContext.clear();
    }
    List<Notice> mine =
        SENT_NOTICES.stream().filter(n -> n.email().equals(ownerEmail(w.t()))).toList();
    assertThat(mine).isNotEmpty();
    Notice mail = mine.get(mine.size() - 1);
    assertThat(mail.subject()).contains("indirimli ödeme");
    assertThat(mail.text())
        .contains("34IN03 — Trafik cezası", TODAY.plusDays(3).format(DATE_TR))
        .doesNotContain("34IN33", "34IN34");
  }

  @Test
  void yetkiKapsamVeDogrulama() throws Exception {
    World w = world("inc4");
    UUID authority = account(w, AccountType.SUPPLIER, null);
    String vehicle = vehicle(w, "34IN04");
    String a1 = fine(w, vehicle, authority, null);

    String warehouse = userWithRole(w, "depo", "WAREHOUSE");
    send(w.t(), warehouse, get(INCIDENTS)).andExpect(status().isForbidden());
    sendJson(w.t(), warehouse, post(INCIDENTS), incident(w, vehicle, "TRAFFIC_FINE", "10"))
        .andExpect(status().isForbidden());
    send(
            w.t(),
            warehouse,
            get(INCIDENTS + "/suggest-driver")
                .param("vehicleId", vehicle)
                .param("date", TODAY.toString()))
        .andExpect(status().isForbidden());
    sendJson(
            w.t(),
            warehouse,
            post(INCIDENTS + "/" + a1 + "/driver-share"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isForbidden());

    String limited = limitedUser(w, "filo", "FLEET_MANAGER", List.of(w.a2()));
    expect(send(w.t(), limited, get(INCIDENTS + "/" + a1)), 403, "BRANCH_OUT_OF_SCOPE");
    assertThat(body(send(w.t(), limited, get(INCIDENTS))).get("totalElements").asLong()).isZero();
    Map<String, Object> foreign = incident(w, vehicle, "TRAFFIC_FINE", "10");
    foreign.put("paidBy", "SUPPLIER");
    foreign.put("supplierAccountId", authority.toString());
    expect(sendJson(w.t(), limited, post(INCIDENTS), foreign), 403, "BRANCH_OUT_OF_SCOPE");
    expect(
        sendJson(
            w.t(), limited, post(INCIDENTS + "/" + a1 + "/paid"), Map.of("date", TODAY.toString())),
        403,
        "BRANCH_OUT_OF_SCOPE");
    // Belge (tutanak): olayın iş yeri kapsamıyla.
    send(
            w.t(),
            null,
            multipart("/api/v1/files")
                .file(
                    new MockMultipartFile(
                        "file",
                        "tutanak.pdf",
                        "application/pdf",
                        "%PDF-1.4 tutanak".getBytes(StandardCharsets.UTF_8)))
                .param("ownerType", "FLEET_INCIDENT")
                .param("ownerId", a1))
        .andExpect(status().is2xxSuccessful());
    assertThat(
            body(send(
                        w.t(),
                        null,
                        get("/api/v1/files")
                            .param("ownerType", "FLEET_INCIDENT")
                            .param("ownerId", a1))
                    .andExpect(status().isOk()))
                .size())
        .isEqualTo(1);
    expect(
        send(
            w.t(),
            limited,
            get("/api/v1/files").param("ownerType", "FLEET_INCIDENT").param("ownerId", a1)),
        403,
        "BRANCH_OUT_OF_SCOPE");
    Map<String, Object> own = new HashMap<>(foreign);
    own.put("branchId", w.a2());
    sendJson(w.t(), limited, post(INCIDENTS), own).andExpect(status().isCreated());
    assertThat(body(send(w.t(), limited, get(INCIDENTS))).get("totalElements").asLong())
        .isEqualTo(1);

    Map<String, Object> noVehicle = incident(w, vehicle, "TRAFFIC_FINE", "10");
    noVehicle.remove("vehicleId");
    sendJson(w.t(), null, post(INCIDENTS), noVehicle).andExpect(status().isBadRequest());
    Map<String, Object> zero = incident(w, vehicle, "ACCIDENT", "0");
    zero.put("paidBy", "SUPPLIER");
    zero.put("supplierAccountId", authority.toString());
    sendJson(w.t(), null, post(INCIDENTS), zero).andExpect(status().isBadRequest());
    Map<String, Object> early = incident(w, vehicle, "TOLL_EVASION", "10");
    early.put("paidBy", "SUPPLIER");
    early.put("supplierAccountId", authority.toString());
    early.put("discountDeadline", TODAY.minusDays(1).toString());
    expect(sendJson(w.t(), null, post(INCIDENTS), early), 400, "DISCOUNT_DEADLINE_INVALID");
    expect(send(w.t(), null, get(INCIDENTS + "/" + UUID.randomUUID())), 404, "INCIDENT_NOT_FOUND");
  }

  // --- yardımcılar

  private static final java.time.format.DateTimeFormatter DATE_TR =
      java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy");

  private static Map<String, Object> incident(World w, String vehicle, String type, String amount) {
    Map<String, Object> body = new HashMap<>();
    body.put("type", type);
    body.put("date", TODAY.toString());
    body.put("vehicleId", vehicle);
    body.put("branchId", w.a1());
    body.put("money", Map.of("amount", amount, "currency", "TRY"));
    return body;
  }

  private String fine(World w, String vehicle, UUID authority, LocalDate deadline)
      throws Exception {
    Map<String, Object> body = incident(w, vehicle, "TRAFFIC_FINE", "500");
    body.put("paidBy", "SUPPLIER");
    body.put("supplierAccountId", authority.toString());
    if (deadline != null) {
      body.put("discountDeadline", deadline.toString());
    }
    return id(sendJson(w.t(), null, post(INCIDENTS), body));
  }

  private Map<String, String> driver(World w, String code, String branch) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("code", code);
    body.put("fullName", "Sürücü " + code);
    body.put("status", "ACTIVE");
    body.put("branchId", branch);
    String id = id(sendJson(w.t(), null, post("/api/v1/fleet/drivers"), body));
    String account =
        body(send(w.t(), null, get("/api/v1/fleet/drivers/" + id)).andExpect(status().isOk()))
            .get("accountId")
            .asText();
    return Map.of("id", id, "accountId", account);
  }

  private void assign(World w, String vehicle, String driver, LocalDate from) throws Exception {
    sendJson(
            w.t(),
            null,
            post("/api/v1/fleet/vehicles/" + vehicle + "/drivers"),
            Map.of("driverId", driver, "validFrom", from.toString()))
        .andExpect(status().isCreated());
  }

  private JsonNode suggest(World w, String vehicle, LocalDate date) throws Exception {
    ResultActions result =
        send(
            w.t(),
            null,
            get(INCIDENTS + "/suggest-driver")
                .param("vehicleId", vehicle)
                .param("date", date.toString()));
    return body(result.andExpect(status().isOk()));
  }

  private static List<String> types(JsonNode rows) {
    return java.util.stream.StreamSupport.stream(rows.spliterator(), false)
        .map(r -> r.get("type").asText())
        .toList();
  }

  private static JsonNode ofType(JsonNode rows, String type) {
    for (JsonNode row : rows) {
      if (type.equals(row.get("type").asText())) {
        return row;
      }
    }
    throw new AssertionError("satır yok: " + type);
  }
}
