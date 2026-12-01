package org.ece.blackrose.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.finance.domain.ApprovalTypes.RiskSubject;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.ece.blackrose.finance.service.RiskLimitService;
import org.ece.blackrose.finance.service.RiskLimitService.Operation;
import org.ece.blackrose.finance.web.RiskLimitDtos.RiskLimitSummary;
import org.ece.blackrose.tenant.TenantContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * P3 K7 (DA 11.7 + 11.33) risk limitinin işlem etkisi: limit tüm şirketlerin toplam bakiyesiyle
 * denetlenir; aşımda sefer açılışı ve fatura kesimi ENGELLENMEZ (201), yanıtta {@code riskWarning}
 * döner ve kaynak başına tek onay kaydı birleşik onay kutusuna {@code RISK_LIMIT} olarak düşer.
 * Onay/ret {@code FINANCE_APPROVE}; ret yalnız kayıt düşer. Bilgi ucu, maske ve iş yeri kapsamı.
 */
class RiskLimitIT extends SettlementTestSupport {

  private static final String SHIPMENTS = "/api/v1/shipment/shipments";
  private static final String INBOX = FINANCE + "/approvals";
  private static final Instant START = Instant.now().plus(1, ChronoUnit.DAYS);

  @Autowired RiskLimitService risks;

  @Test
  void seferAcilisiVeFaturaKesimiEngellenmezUyariVeTekOnayKaydiAcar() throws Exception {
    World w = world("rsk");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    cardLimit(w, customer, "1000");
    manual(w, customer, w.a1(), Direction.DEBIT, "600", "TRY");
    manual(w, customer, w.b1(), Direction.DEBIT, "300", "TRY");

    // Sefer açılışı: 900 + sefer toplamı > 1000 → kaydedilir, uyarı + onay kaydı.
    JsonNode shipment =
        body(
            sendJson(w.t(), null, post(SHIPMENTS), shipmentBody(customer, w.a1(), "Ankara"))
                .andExpect(status().isCreated()));
    BigDecimal tripTotal = dec(shipment.get("total").get("amount"));
    JsonNode warning = shipment.get("riskWarning");
    assertThat(warning.get("exceeded").asBoolean()).isTrue();
    assertThat(warning.get("limited").asBoolean()).isTrue();
    assertThat(warning.get("currency").asText()).isEqualTo("TRY");
    JsonNode total = warning.get("checks").get(0);
    assertThat(total.get("scope").asText()).isEqualTo("TOTAL");
    assertThat(dec(total.get("limit"))).isEqualByComparingTo("1000");
    assertThat(dec(total.get("currentBalance"))).isEqualByComparingTo("900");
    assertThat(dec(total.get("projected")))
        .isEqualByComparingTo(tripTotal.add(new BigDecimal("900")));
    assertThat(dec(total.get("excess")))
        .isEqualByComparingTo(tripTotal.subtract(new BigDecimal("100")));
    String shipmentApproval = warning.get("approvalId").asText();
    assertThat(approvals(w, "SHIPMENT", shipment.get("id").asText())).isEqualTo(1);

    // Aynı sefer için ikinci denetim ikinci kayıt açmaz (kaynak kimliği tekil).
    RiskLimitSummary again =
        inTenant(
            w,
            () ->
                risks.guard(
                    new Operation(
                        RiskSubject.SHIPMENT,
                        UUID.fromString(shipment.get("id").asText()),
                        shipment.get("number").asText(),
                        customer,
                        UUID.fromString(w.a1()),
                        new Money(tripTotal, "TRY"),
                        null)));
    assertThat(again.approvalId().toString()).isEqualTo(shipmentApproval);
    assertThat(approvals(w, "SHIPMENT", shipment.get("id").asText())).isEqualTo(1);

    // Fatura kesimi: faturanın kendi defter satırı bakiyeye girmez, tutarı eklenir.
    String id = shipment.get("id").asText();
    update(w, "update %s.shipment set status = 'DELIVERED' where id = ?::uuid", id);
    JsonNode invoice =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(SHIPMENTS + "/" + id + "/invoice"),
                    Map.of(
                        "invoiceDate", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString()))
                .andExpect(status().isCreated()));
    JsonNode invoiceWarning = invoice.get("riskWarning");
    assertThat(invoiceWarning.get("exceeded").asBoolean()).isTrue();
    assertThat(dec(invoiceWarning.get("checks").get(0).get("currentBalance")))
        .isEqualByComparingTo("900");
    String invoiceApproval = invoiceWarning.get("approvalId").asText();
    assertThat(invoiceApproval).isNotEqualTo(shipmentApproval);
    assertThat(approvals(w, "FREIGHT_INVOICE", invoice.get("id").asText())).isEqualTo(1);
    assertThat(invoice.get("status").asText()).isEqualTo("ISSUED");

    // Limitsiz cari: uyarı yok, kayıt yok.
    UUID free = account(w, AccountType.CUSTOMER, null);
    JsonNode plain =
        body(
            sendJson(w.t(), null, post(SHIPMENTS), shipmentBody(free, w.a1(), "İzmir"))
                .andExpect(status().isCreated()));
    assertThat(plain.path("riskWarning").isNull() || plain.path("riskWarning").isMissingNode())
        .isTrue();
    assertThat(count(w, "select count(*) from %s.risk_limit_approval where account_id = ?", free))
        .isZero();

    // Onay kutusu: iki RISK_LIMIT satırı "Onay Bekliyor".
    String approver = userWith(w, "rskonay", Set.of("FINANCE_VIEW", "FINANCE_APPROVE"));
    JsonNode page =
        body(
            send(w.t(), approver, get(INBOX).param("sourceType", "RISK_LIMIT"))
                .andExpect(status().isOk()));
    assertThat(page.get("totalElements").asInt()).isEqualTo(2);
    JsonNode row = rowOf(page, shipmentApproval);
    assertThat(row.get("status").asText()).isEqualTo("AWAITING_APPROVAL");
    assertThat(row.get("referenceNo").asText()).isEqualTo(shipment.get("number").asText());
    assertThat(row.get("subjectName").asText()).startsWith("Cari ");
    assertThat(row.get("description").asText()).contains("Risk limiti aşıldı");

    // Yetki: onay yalnız FINANCE_APPROVE; sefer açan kullanıcı onaylayamaz.
    String dispatcher = userWith(w, "rsksefer", Set.of("SHIPMENT_VIEW", "SHIPMENT_DISPATCH"));
    send(w.t(), dispatcher, post(INBOX + "/RISK_LIMIT/" + shipmentApproval + "/approve"))
        .andExpect(status().isForbidden());

    // Onay: "Tamamlandı"; ikinci karar 409; ödeme/talimat yok.
    JsonNode approved =
        body(
            send(w.t(), approver, post(INBOX + "/RISK_LIMIT/" + shipmentApproval + "/approve"))
                .andExpect(status().isOk()));
    assertThat(approved.get("status").asText()).isEqualTo("COMPLETED");
    assertThat(approved.get("approvedByName").asText()).isEqualTo("rskonay");
    expect(
        send(w.t(), approver, post(INBOX + "/RISK_LIMIT/" + shipmentApproval + "/approve")),
        409,
        "APPROVAL_STATE_INVALID");
    String payer = userWith(w, "rskode", Set.of("FINANCE_VIEW", "FINANCE_PAYMENT_CREATE"));
    expect(
        sendJson(
            w.t(),
            payer,
            post(INBOX + "/RISK_LIMIT/" + invoiceApproval + "/pay"),
            Map.of("fundAccountId", w.fundA1(), "date", TODAY.toString())),
        409,
        "APPROVAL_STATE_INVALID");
    expect(
        sendJson(
            w.t(),
            approver,
            post(INBOX + "/RISK_LIMIT/" + invoiceApproval + "/instruct"),
            Map.of("self", true)),
        409,
        "APPROVAL_STATE_INVALID");

    // Ret gerekçe ister; yalnız kayıt düşer, fatura kesik kalır.
    sendJson(w.t(), approver, post(INBOX + "/RISK_LIMIT/" + invoiceApproval + "/reject"), Map.of())
        .andExpect(status().isBadRequest());
    JsonNode rejected =
        body(
            sendJson(
                    w.t(),
                    approver,
                    post(INBOX + "/RISK_LIMIT/" + invoiceApproval + "/reject"),
                    Map.of("reason", "Teminat yok"))
                .andExpect(status().isOk()));
    assertThat(rejected.get("status").asText()).isEqualTo("REJECTED");
    Map<String, Object> stored =
        row(
            w,
            "select status, decision_note from %s.risk_limit_approval where id = ?::uuid",
            invoiceApproval);
    assertThat(stored.get("status")).isEqualTo("REJECTED");
    assertThat(stored.get("decision_note")).isEqualTo("Teminat yok");
    assertThat(
            body(send(w.t(), null, get(SHIPMENTS + "/" + id + "/invoice"))).get("status").asText())
        .isEqualTo("ISSUED");
    assertThat(audits(w, "APPROVAL_REJECTED", "APPROVAL:RISK_LIMIT:" + invoiceApproval))
        .isEqualTo(1);
    // Bilinmeyen kayıt 404.
    send(w.t(), approver, get(INBOX + "/RISK_LIMIT/" + UUID.randomUUID()))
        .andExpect(status().isNotFound());
  }

  @Test
  void bilgiUcuOzetMaskeVeYetki() throws Exception {
    World w = world("rsi");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    cardLimit(w, customer, "1000");
    companyLimit(w, customer, w.companyB(), "50");
    manual(w, customer, w.a1(), Direction.DEBIT, "400", "TRY");
    manual(w, customer, w.b1(), Direction.DEBIT, "40", "TRY");
    String risk = FINANCE + "/accounts/" + customer + "/risk";

    // Patron: toplam 440 + 100 ≤ 1000; B şirketi 40 + 100 > 50.
    JsonNode summary =
        body(
            send(w.t(), null, get(risk).param("companyId", w.companyB()).param("amount", "100"))
                .andExpect(status().isOk()));
    assertThat(summary.get("exceeded").asBoolean()).isTrue();
    assertThat(summary.get("rateMissing").asBoolean()).isFalse();
    assertThat(dec(summary.get("amount"))).isEqualByComparingTo("100");
    JsonNode total = summary.get("checks").get(0);
    assertThat(total.get("scope").asText()).isEqualTo("TOTAL");
    assertThat(dec(total.get("currentBalance"))).isEqualByComparingTo("440");
    assertThat(total.get("exceeded").asBoolean()).isFalse();
    JsonNode company = summary.get("checks").get(1);
    assertThat(company.get("scope").asText()).isEqualTo("COMPANY");
    assertThat(company.get("companyId").asText()).isEqualTo(w.companyB());
    assertThat(dec(company.get("currentBalance"))).isEqualByComparingTo("40");
    assertThat(dec(company.get("excess"))).isEqualByComparingTo("90");
    assertThat(company.get("exceeded").asBoolean()).isTrue();

    // Kur yok: hesap bilinmiyor, aşım sayılmaz.
    JsonNode unknown =
        body(
            send(w.t(), null, get(risk).param("amount", "10").param("currency", "XAU"))
                .andExpect(status().isOk()));
    assertThat(unknown.get("rateMissing").asBoolean()).isTrue();
    assertThat(unknown.get("exceeded").asBoolean()).isFalse();
    assertThat(unknown.get("missingCurrencies").get(0).asText()).isEqualTo("XAU");

    // FINANCIAL_VIEW yok: aşım bilgisi kalır, tutarlar boş. Sefer açılış yanıtı da maskeli.
    String dispatcher = userWith(w, "rsdisp", Set.of("SHIPMENT_VIEW", "SHIPMENT_DISPATCH"));
    JsonNode masked =
        body(
            send(
                    w.t(),
                    dispatcher,
                    get(risk).param("companyId", w.companyB()).param("amount", "100"))
                .andExpect(status().isOk()));
    assertThat(masked.get("exceeded").asBoolean()).isTrue();
    assertThat(masked.get("amount").isNull()).isTrue();
    assertThat(masked.get("checks").get(1).get("limit").isNull()).isTrue();
    assertThat(masked.get("checks").get(1).get("currentBalance").isNull()).isTrue();
    assertThat(masked.get("checks").get(1).get("exceeded").asBoolean()).isTrue();
    JsonNode trip =
        body(
            sendJson(w.t(), dispatcher, post(SHIPMENTS), shipmentBody(customer, w.b1(), "Bursa"))
                .andExpect(status().isCreated()));
    assertThat(trip.get("riskWarning").get("exceeded").asBoolean()).isTrue();
    assertThat(trip.get("riskWarning").get("amount").isNull()).isTrue();
    assertThat(trip.get("riskWarning").get("checks").get(1).get("limit").isNull()).isTrue();
    assertThat(trip.get("riskWarning").get("approvalId").isNull()).isFalse();

    // Yetkisiz 403; doğrulama 400; bilinmeyen cari 404.
    String fleet = userWith(w, "rsfilo", Set.of("FLEET_VIEW"));
    send(w.t(), fleet, get(risk)).andExpect(status().isForbidden());
    send(w.t(), null, get(risk).param("amount", "-5")).andExpect(status().isBadRequest());
    send(w.t(), null, get(risk).param("amount", "1").param("currency", "tl"))
        .andExpect(status().isBadRequest());
    send(w.t(), null, get(FINANCE + "/accounts/" + UUID.randomUUID() + "/risk"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
  }

  @Test
  void limitedKullaniciKapsamDisiSirketVeOnayKaydiniGormez() throws Exception {
    World w = world("rsl");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    cardLimit(w, customer, "10");
    JsonNode tripA =
        body(
            sendJson(w.t(), null, post(SHIPMENTS), shipmentBody(customer, w.a1(), "Ankara"))
                .andExpect(status().isCreated()));
    String approvalA = tripA.get("riskWarning").get("approvalId").asText();

    String code =
        role(
            w,
            "RSK_LIMITED",
            Set.of(
                "FINANCE_VIEW",
                "FINANCE_APPROVE",
                "FINANCIAL_VIEW",
                "SHIPMENT_VIEW",
                "SHIPMENT_DISPATCH"));
    String limited = limitedUser(w, "rsklim", code, List.of(w.b1()));
    String risk = FINANCE + "/accounts/" + customer + "/risk";

    send(w.t(), limited, get(risk).param("companyId", w.companyA()))
        .andExpect(status().isForbidden());
    send(w.t(), limited, get(risk).param("companyId", w.companyB()).param("amount", "50"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.exceeded").value(true));

    // Kapsam dışı iş yerinin onay kaydı kutuda görünmez ve onaylanamaz.
    JsonNode page =
        body(
            send(w.t(), limited, get(INBOX).param("sourceType", "RISK_LIMIT"))
                .andExpect(status().isOk()));
    assertThat(page.get("totalElements").asInt()).isZero();
    send(w.t(), limited, post(INBOX + "/RISK_LIMIT/" + approvalA + "/approve"))
        .andExpect(status().isForbidden());

    // Kendi iş yerindeki sefer: kaydı görür ve onaylar.
    JsonNode tripB =
        body(
            sendJson(w.t(), limited, post(SHIPMENTS), shipmentBody(customer, w.b1(), "Bursa"))
                .andExpect(status().isCreated()));
    String approvalB = tripB.get("riskWarning").get("approvalId").asText();
    JsonNode own =
        body(
            send(w.t(), limited, get(INBOX).param("sourceType", "RISK_LIMIT"))
                .andExpect(status().isOk()));
    assertThat(own.get("totalElements").asInt()).isEqualTo(1);
    assertThat(own.get("content").get(0).get("sourceId").asText()).isEqualTo(approvalB);
    send(w.t(), limited, post(INBOX + "/RISK_LIMIT/" + approvalB + "/approve"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"));
  }

  // --- yardımcılar

  private void cardLimit(World w, UUID account, String riskLimit) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("companyId", null);
    body.put("creditLimit", null);
    body.put("riskLimit", riskLimit);
    sendJson(w.t(), null, put(FINANCE + "/accounts/" + account + "/limits"), body)
        .andExpect(status().isOk());
  }

  private void companyLimit(World w, UUID account, String company, String riskLimit)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("companyId", company);
    body.put("creditLimit", null);
    body.put("riskLimit", riskLimit);
    sendJson(w.t(), null, put(FINANCE + "/accounts/" + account + "/limits"), body)
        .andExpect(status().isOk());
  }

  private static Map<String, Object> shipmentBody(UUID customer, String branch, String to) {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer.toString());
    body.put("branchId", branch);
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İstanbul");
    body.put("destination", to);
    body.put("plannedPickup", START.toString());
    body.put("plannedDelivery", START.plus(1, ChronoUnit.DAYS).toString());
    body.put("currency", "TRY");
    body.put("manualNet", "500");
    body.put(
        "cargo",
        List.of(
            Map.of(
                "description", "Kumaş",
                "quantity", "10",
                "packaging", "Palet",
                "weightKg", "5000")));
    return body;
  }

  private String role(World w, String code, Set<String> permissions) throws Exception {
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
    return code;
  }

  private String userWith(World w, String name, Set<String> permissions) throws Exception {
    return userWithRole(
        w, name, role(w, "R_" + name.toUpperCase(java.util.Locale.ROOT), permissions));
  }

  private long approvals(World w, String sourceType, String sourceId) {
    return count(
        w,
        "select count(*) from %s.risk_limit_approval where source_type = ? and source_id = ?::uuid",
        sourceType,
        sourceId);
  }

  private static BigDecimal dec(JsonNode node) {
    return new BigDecimal(node.asText());
  }

  private static JsonNode rowOf(JsonNode page, String sourceId) {
    for (JsonNode row : page.get("content")) {
      if (sourceId.equals(row.get("sourceId").asText())) {
        return row;
      }
    }
    throw new AssertionError("Satır yok: " + sourceId);
  }

  private <T> T inTenant(World w, java.util.function.Supplier<T> call) {
    TenantContext.set(w.t(), w.schema());
    try {
      return call.get();
    } finally {
      TenantContext.clear();
    }
  }
}
