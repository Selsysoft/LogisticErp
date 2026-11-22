package org.ece.blackrose.costshare;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/**
 * P4b-B4 (4b kararı 1): masraf payları tutar ya da yüzdeyle; Σ pay = masraf; sürücü payı sürücü
 * carisine hemen BORÇ (kaynak COST_SHARE); değişiklik eski payları ters kayıtla kapatır; sefersiz
 * müşteri payı yansıtma faturasıyla faturalanır ve iptal edilir. Yetki ve iş yeri kapsamı.
 */
class CostShareIT extends CostShareSupport {

  @Test
  void paylarKaydedilirSurucuBorclanirDegisiklikTersKayitSefersizMusteriPayiFaturalanir()
      throws Exception {
    World w = world("cs1");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    String vehicle = vehicle(w, "34CS01");
    String expense = vehicleExpense(w, vehicle, w.a1(), w.fundA1(), "1000");
    Map<String, String> driver = driver(w, "S1", w.a1());

    // 1000 TL: %40 müşteri, 200 TL sürücü, kalan bize → 400 / 200 / 400.
    JsonNode set =
        body(
            save(
                    w,
                    null,
                    expense,
                    List.of(
                        share("CUSTOMER", "accountId", customer, "percent", "40"),
                        share("DRIVER", "driverId", driver.get("id"), "amount", "200"),
                        share("OURS")))
                .andExpect(status().isOk()));
    assertThat(set.get("sourceType").asText()).isEqualTo("VEHICLE_EXPENSE");
    assertThat(new BigDecimal(set.get("money").get("amount").asText()))
        .isEqualByComparingTo("1000");
    JsonNode shares = set.get("shares");
    assertThat(shares).hasSize(3);
    assertThat(amountOf(shares, "CUSTOMER")).isEqualByComparingTo("400");
    assertThat(amountOf(shares, "DRIVER")).isEqualByComparingTo("200");
    assertThat(amountOf(shares, "OURS")).isEqualByComparingTo("400");
    assertThat(partyOf(shares, "CUSTOMER").get("status").asText()).isEqualTo("OPEN");
    assertThat(partyOf(shares, "DRIVER").get("status").asText()).isEqualTo("POSTED");
    assertThat(partyOf(shares, "DRIVER").get("accountId").asText())
        .isEqualTo(driver.get("accountId"));
    UUID driverAccount = UUID.fromString(driver.get("accountId"));
    assertThat(accountNet(w, driverAccount)).isEqualByComparingTo("200");
    assertThat(ledgerRows(w, driverAccount)).isEqualTo(1);

    // Aynı takım yeniden gönderilir: kayıt ve cari değişmez.
    save(
            w,
            null,
            expense,
            List.of(
                share("CUSTOMER", "accountId", customer, "percent", "40"),
                share("DRIVER", "driverId", driver.get("id"), "amount", "200"),
                share("OURS")))
        .andExpect(status().isOk());
    assertThat(count(w, "select count(*) from %s.cost_share")).isEqualTo(3);
    assertThat(ledgerRows(w, driverAccount)).isEqualTo(1);

    // Σ pay ≠ masraf → 422, hiçbir şey yazılmaz.
    expect(
        save(
            w,
            null,
            expense,
            List.of(
                share("CUSTOMER", "accountId", customer, "amount", "300"),
                share("OURS", "amount", "600"))),
        422,
        "SHARES_SUM_MISMATCH");
    assertThat(count(w, "select count(*) from %s.cost_share")).isEqualTo(3);

    // Değişiklik: eski satırlar REVERSED, sürücü kaydı ters çevrilir, yeni takım açılır.
    JsonNode changed =
        body(
            save(
                    w,
                    null,
                    expense,
                    List.of(
                        share("CUSTOMER", "accountId", customer, "percent", "50"), share("OURS")))
                .andExpect(status().isOk()));
    assertThat(changed.get("shares")).hasSize(2);
    assertThat(
            count(
                w,
                "select count(*) from %s.cost_share where status = 'REVERSED'"
                    + " and replaced_by_id is not null"))
        .isEqualTo(3);
    assertThat(accountNet(w, driverAccount)).isEqualByComparingTo("0");
    assertThat(audits(w, "COST_SHARES_REPLACED", "COST_SHARE_SOURCE:VEHICLE_EXPENSE:" + expense))
        .isEqualTo(1);
    JsonNode read =
        body(
            send(
                    w.t(),
                    null,
                    get(SHARES).param("sourceType", "VEHICLE_EXPENSE").param("sourceId", expense))
                .andExpect(status().isOk()));
    assertThat(read.get("shares")).hasSize(2);

    // Sefersiz müşteri payı "tahsil edilecekler"de; yansıtma faturasıyla kesilir.
    JsonNode rows = body(send(w.t(), null, get(REBILL).param("vehicleId", vehicle)));
    assertThat(rows.get("totalElements").asLong()).isEqualTo(1);
    JsonNode row = rows.get("content").get(0);
    assertThat(row.get("id").asText()).isEqualTo(expense);
    assertThat(row.get("invoiceMode").asText()).isEqualTo("REFLECTION_INVOICE");
    assertThat(new BigDecimal(row.get("money").get("amount").asText())).isEqualByComparingTo("500");
    String shareId = row.get("shareId").asText();
    JsonNode invoiced =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(SHARES + "/" + shareId + "/invoice"),
                    Map.of("date", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString()))
                .andExpect(status().isOk()));
    assertThat(invoiced.get("status").asText()).isEqualTo("INVOICED");
    assertThat(invoiced.get("accountDocumentId").isNull()).isFalse();
    assertThat(accountNet(w, customer)).isEqualByComparingTo("500");
    assertThat(
            count(
                w,
                "select count(*) from %s.account_document where document_type ="
                    + " 'YANSITMA_FATURASI' and side = 'RECEIVABLE' and account_id = ?",
                customer))
        .isEqualTo(1);
    assertThat(
            body(send(w.t(), null, get(REBILL).param("vehicleId", vehicle)))
                .get("totalElements")
                .asLong())
        .isZero();
    // Faturalanmış pay değiştirilemez; ikinci fatura 409.
    expect(save(w, null, expense, List.of(share("OURS"))), 409, "SHARE_INVOICED");
    expect(
        sendJson(
            w.t(),
            null,
            post(SHARES + "/" + shareId + "/invoice"),
            Map.of("date", TODAY.toString())),
        409,
        "SHARE_NOT_OPEN");

    // İptal: ters kayıt, pay yeniden açık ve listede.
    JsonNode cancelled =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(SHARES + "/" + shareId + "/invoice/cancel"),
                    Map.of("date", TODAY.toString(), "reason", "Hatalı"))
                .andExpect(status().isOk()));
    assertThat(cancelled.get("status").asText()).isEqualTo("OPEN");
    assertThat(accountNet(w, customer)).isEqualByComparingTo("0");
    assertThat(
            body(send(w.t(), null, get(REBILL).param("vehicleId", vehicle)))
                .get("totalElements")
                .asLong())
        .isEqualTo(1);
  }

  @Test
  void yetkiKapsamVeDogrulama() throws Exception {
    World w = world("cs2");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID carrier = account(w, AccountType.CARRIER, null);
    String vehicle = vehicle(w, "34CS02");
    String expense = vehicleExpense(w, vehicle, w.a1(), w.fundA1(), "100");
    Map<String, String> foreignDriver = driver(w, "S2", w.b1());
    List<Map<String, Object>> valid = List.of(share("CUSTOMER", "accountId", customer));

    String warehouse = userWithRole(w, "depo", "WAREHOUSE");
    save(w, warehouse, expense, valid).andExpect(status().isForbidden());
    String fleetOther = limitedUser(w, "filo", "FLEET_MANAGER", List.of(w.a2()));
    expect(save(w, fleetOther, expense, valid), 403, "BRANCH_OUT_OF_SCOPE");
    expect(
        send(
            w.t(),
            fleetOther,
            get(SHARES).param("sourceType", "VEHICLE_EXPENSE").param("sourceId", expense)),
        403,
        "BRANCH_OUT_OF_SCOPE");
    String fleetHere = limitedUser(w, "filo2", "FLEET_MANAGER", List.of(w.a1()));
    save(w, fleetHere, expense, valid).andExpect(status().isOk());

    expect(
        save(
            w,
            null,
            expense,
            List.of(share("DRIVER", "driverId", foreignDriver.get("id"), "amount", "100"))),
        422,
        "DRIVER_COMPANY_MISMATCH");
    expect(
        save(w, null, expense, List.of(share("SUBCONTRACTOR", "accountId", carrier))),
        400,
        "CARRIER_MODE_REQUIRED");
    Map<String, Object> deductWithoutOffset = share("SUBCONTRACTOR", "accountId", carrier);
    deductWithoutOffset.put("carrierMode", "DEDUCT");
    expect(save(w, null, expense, List.of(deductWithoutOffset)), 400, "OFFSET_COST_REQUIRED");
    expect(
        save(w, null, expense, List.of(share("OURS", "amount", "40"), share("OURS"))),
        400,
        "SHARE_DUPLICATED");
    expect(
        save(w, null, UUID.randomUUID().toString(), List.of(share("OURS"))),
        404,
        "SOURCE_NOT_FOUND");
  }

  /**
   * Yüzde yuvarlama farkı bize ait paya; sefersiz onaylı sürücü masrafı paylaştırılır (onaysız
   * 409); kaynak araç masrafı ters çevrilince payların cari etkisi de ters kayıtla kapanır.
   */
  @Test
  void yuvarlamaSurucuMasrafiKaynagiVeMasrafIptalindePaylarKapanir() throws Exception {
    World w = world("cs3");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID other = account(w, AccountType.CUSTOMER, null);
    String vehicle = vehicle(w, "34CS03");
    String expense = vehicleExpense(w, vehicle, w.a1(), w.fundA1(), "100");
    Map<String, String> driver = driver(w, "S3", w.a1());

    // 3 × %33,3333 = 99,99 → fark (0,01) bize ait paya.
    JsonNode set =
        body(
            save(
                    w,
                    null,
                    expense,
                    List.of(
                        share("CUSTOMER", "accountId", customer, "percent", "33.3333"),
                        share("CUSTOMER", "accountId", other, "percent", "33.3333"),
                        share("OURS", "percent", "33.3333")))
                .andExpect(status().isOk()));
    assertThat(amountOf(set.get("shares"), "OURS")).isEqualByComparingTo("33.34");
    // Kalan pay eksiye düşemez; tutar ve yüzde birlikte verilemez.
    expect(
        save(
            w,
            null,
            expense,
            List.of(share("CUSTOMER", "accountId", customer, "amount", "150"), share("OURS"))),
        422,
        "SHARES_SUM_MISMATCH");
    Map<String, Object> both = share("CUSTOMER", "accountId", customer, "amount", "50");
    both.put("percent", "50");
    expect(save(w, null, expense, List.of(both, share("OURS"))), 400, "SHARE_VALUE_INVALID");

    // Sürücü payı + masraf iptali: sürücü borcu ters çevrilir, paylar kapanır.
    save(w, null, expense, List.of(share("DRIVER", "driverId", driver.get("id"), "amount", "100")))
        .andExpect(status().isOk());
    UUID driverAccount = UUID.fromString(driver.get("accountId"));
    assertThat(accountNet(w, driverAccount)).isEqualByComparingTo("100");
    String driverShare =
        body(send(
                w.t(),
                null,
                get(SHARES).param("sourceType", "VEHICLE_EXPENSE").param("sourceId", expense)))
            .get("shares")
            .get(0)
            .get("id")
            .asText();
    expect(
        sendJson(
            w.t(),
            null,
            post(SHARES + "/" + driverShare + "/invoice"),
            Map.of("date", TODAY.toString())),
        409,
        "SHARE_NOT_INVOICEABLE");
    expect(
        sendJson(
            w.t(),
            null,
            post(SHARES + "/" + driverShare + "/invoice/cancel"),
            Map.of("date", TODAY.toString())),
        409,
        "SHARE_NOT_INVOICED");
    sendJson(
            w.t(),
            null,
            post("/api/v1/fleet/expenses/" + expense + "/reverse"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isNoContent());
    assertThat(accountNet(w, driverAccount)).isEqualByComparingTo("0");
    assertThat(
            count(
                w,
                "select count(*) from %s.cost_share where source_id = ?::uuid"
                    + " and status <> 'REVERSED'",
                expense))
        .isZero();

    // Sefersiz sürücü masrafı: onaysızken 409, onaydan sonra müşteri payı yansıtma faturasıyla.
    Map<String, Object> office = new java.util.HashMap<>();
    office.put("driverId", driver.get("id"));
    office.put("kind", "OTHER");
    office.put("money", Map.of("amount", "80", "currency", "TRY"));
    office.put("date", TODAY.toString());
    office.put("channel", "OFFICE");
    String driverExpense =
        id(sendJson(w.t(), null, post("/api/v1/shipment/driver-expenses"), office));
    List<Map<String, Object>> toCustomer = List.of(share("CUSTOMER", "accountId", customer));
    expect(
        sendJson(
            w.t(),
            null,
            put(SHARES),
            Map.of(
                "sourceType", "DRIVER_EXPENSE", "sourceId", driverExpense, "shares", toCustomer)),
        409,
        "SOURCE_NOT_APPROVED");
    sendJson(
            w.t(),
            null,
            post("/api/v1/shipment/driver-expenses/" + driverExpense + "/approve"),
            null)
        .andExpect(status().isOk());
    JsonNode driverSet =
        body(
            sendJson(
                    w.t(),
                    null,
                    put(SHARES),
                    Map.of(
                        "sourceType",
                        "DRIVER_EXPENSE",
                        "sourceId",
                        driverExpense,
                        "shares",
                        toCustomer))
                .andExpect(status().isOk()));
    assertThat(driverSet.get("invoiceMode").asText()).isEqualTo("REFLECTION_INVOICE");
    assertThat(amountOf(driverSet.get("shares"), "CUSTOMER")).isEqualByComparingTo("80");
  }

  // --- yardımcılar

  private ResultActions save(
      World w, String token, String expense, List<Map<String, Object>> shares) throws Exception {
    return sendJson(
        w.t(),
        token,
        put(SHARES),
        Map.of("sourceType", "VEHICLE_EXPENSE", "sourceId", expense, "shares", shares));
  }

  private long ledgerRows(World w, UUID account) {
    return count(
        w,
        "select count(*) from %s.account_transaction where account_id = ?"
            + " and source_type = 'COST_SHARE'",
        account);
  }
}
