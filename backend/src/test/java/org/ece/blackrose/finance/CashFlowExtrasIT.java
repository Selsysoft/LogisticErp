package org.ece.blackrose.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * K10 (11.4) nakit akışı ek kalemleri ({@code extended=true}, ZTO Nakit Akış): ödenmemiş maaş
 * tahakkuku (resmi + elden; yalnız PAYROLL_VIEW), poliçe yenilemesi (yenilenmemiş, feshedilmemiş
 * poliçenin bitişinin ertesi günü) ve ödemesiz sürücü kesintisi. Ödenmiş/değiştirilmiş/ters kayıtlı
 * olan girmez; {@code extended} olmadan yanıt eskisiyle aynıdır (MUI raporu).
 */
class CashFlowExtrasIT extends SettlementTestSupport {

  private static final String FLOW = FINANCE + "/reports/cash-flow";

  @Test
  void ekKalemlerHaftalaraDagilirOdenmisVeYenilenmisGirmez() throws Exception {
    World w = world("cfx");
    String prev = YearMonth.from(TODAY).minusMonths(1).toString();
    String older = YearMonth.from(TODAY).minusMonths(2).toString();

    UUID personA = personnel(w, w.companyA(), w.a1());
    accrual(w, personA, w.companyA(), w.a1(), prev, "OFFICIAL", "1000", "ACTIVE");
    accrual(w, personA, w.companyA(), w.a1(), prev, "CASH", "400", "ACTIVE");
    UUID paid = accrual(w, personA, w.companyA(), w.a1(), older, "OFFICIAL", "900", "ACTIVE");
    salaryPayment(w, paid, personA, w.companyA(), w.a1(), older, "POSTED");
    UUID reversedPay = accrual(w, personA, w.companyA(), w.a1(), older, "CASH", "70", "ACTIVE");
    salaryPayment(w, reversedPay, personA, w.companyA(), w.a1(), older, "REVERSED");
    accrual(w, personA, w.companyA(), w.a1(), older, "OFFICIAL", "555", "REPLACED");
    UUID personB = personnel(w, w.companyB(), w.b1());
    accrual(w, personB, w.companyB(), w.b1(), prev, "OFFICIAL", "300", "ACTIVE");

    UUID vehicle = UUID.fromString(vehicle(w, "34CFX" + (System.nanoTime() % 1000)));
    policy(w, vehicle, "TRAFFIC_INSURANCE", TODAY.minusDays(355), TODAY.plusDays(9), "2000");
    // Yenilenmiş kasko: eski poliçe girmez; yenisinin bitişi pencere dışında.
    policy(w, vehicle, "CASCO", TODAY.minusDays(360), TODAY.plusDays(3), "800");
    policy(w, vehicle, "CASCO", TODAY.plusDays(4), TODAY.plusDays(368), "900");
    // Feshedilmiş MTV girmez.
    UUID mtv = policy(w, vehicle, "MTV", TODAY.minusDays(100), TODAY.plusDays(5), "150");
    update(
        w, "update %s.vehicle_policy set terminated_on = ? where id = ?", TODAY.minusDays(50), mtv);

    UUID driver = driver(w);
    deduction(w, driver, "250", TODAY.plusDays(15), "POSTED");
    deduction(w, driver, "90", TODAY.plusDays(15), "REVERSED");

    JsonNode flow = flow(w, null, get(FLOW).param("extended", "true"));
    assertThat(flow.get("extended").asBoolean()).isTrue();
    assertThat(flow.get("payrollIncluded").asBoolean()).isTrue();
    JsonNode week1 = flow.get("rows").get(0);
    // Resmi: A 1000 + B 300; elden: 400 + ödemesi ters çevrilmiş 70 (ödenmemiş sayılır).
    assertThat(dec(week1.get("salaryOfficial"))).isEqualByComparingTo("1300");
    assertThat(dec(week1.get("salaryCash"))).isEqualByComparingTo("470");
    assertThat(dec(week1.get("net"))).isEqualByComparingTo("-1770");
    JsonNode week2 = flow.get("rows").get(1);
    assertThat(dec(week2.get("policyRenewal"))).isEqualByComparingTo("2000");
    assertThat(dec(week2.get("net"))).isEqualByComparingTo("-2000");
    JsonNode week3 = flow.get("rows").get(2);
    assertThat(dec(week3.get("driverDeductions"))).isEqualByComparingTo("250");
    assertThat(dec(flow.get("rows").get(7).get("cumulative"))).isEqualByComparingTo("-4020");
    BigDecimal policies = BigDecimal.ZERO;
    for (JsonNode row : flow.get("rows")) {
      policies = policies.add(dec(row.get("policyRenewal")));
    }
    assertThat(policies).isEqualByComparingTo("2000");

    // Şirket süzgeci: B'nin maaşı A'da yok.
    JsonNode onlyA =
        flow(w, null, get(FLOW).param("extended", "true").param("companyId", w.companyA()));
    assertThat(dec(onlyA.get("rows").get(0).get("salaryOfficial"))).isEqualByComparingTo("1000");
    JsonNode onlyB =
        flow(w, null, get(FLOW).param("extended", "true").param("companyId", w.companyB()));
    assertThat(dec(onlyB.get("rows").get(0).get("salaryOfficial"))).isEqualByComparingTo("300");
    assertThat(dec(onlyB.get("rows").get(1).get("policyRenewal"))).isEqualByComparingTo("0");
    assertThat(dec(onlyB.get("rows").get(2).get("driverDeductions"))).isEqualByComparingTo("0");

    // Para birimi kipi: yalnız o birimin tutarları.
    JsonNode euro = flow(w, null, get(FLOW).param("extended", "true").param("currency", "EUR"));
    assertThat(dec(euro.get("rows").get(0).get("salaryOfficial"))).isEqualByComparingTo("0");
    assertThat(dec(euro.get("rows").get(1).get("policyRenewal"))).isEqualByComparingTo("0");

    // extended yoksa (MUI): ek kalemler sıfır, Net eskisi gibi.
    JsonNode plain = flow(w, null, get(FLOW));
    assertThat(plain.get("extended").asBoolean()).isFalse();
    assertThat(dec(plain.get("rows").get(0).get("salaryOfficial"))).isEqualByComparingTo("0");
    assertThat(dec(plain.get("rows").get(1).get("policyRenewal"))).isEqualByComparingTo("0");
    assertThat(dec(plain.get("rows").get(0).get("net"))).isEqualByComparingTo("0");

    // PAYROLL_VIEW yoksa maaş görünmez ve Net'e girmez; diğer kalemler kalır.
    String finance = userWithRole(w, "fin", "FINANCE");
    JsonNode masked = flow(w, finance, get(FLOW).param("extended", "true"));
    assertThat(masked.get("payrollIncluded").asBoolean()).isFalse();
    assertThat(dec(masked.get("rows").get(0).get("salaryOfficial"))).isEqualByComparingTo("0");
    assertThat(dec(masked.get("rows").get(0).get("salaryCash"))).isEqualByComparingTo("0");
    assertThat(dec(masked.get("rows").get(0).get("net"))).isEqualByComparingTo("0");
    assertThat(dec(masked.get("rows").get(1).get("policyRenewal"))).isEqualByComparingTo("2000");
  }

  private JsonNode flow(World w, String token, MockHttpServletRequestBuilder request)
      throws Exception {
    return body(send(w.t(), token, request).andExpect(status().isOk()));
  }

  private UUID personnel(World w, String company, String branch) throws Exception {
    UUID account = account(w, AccountType.EMPLOYEE, null);
    // Personel carisi personelin şirketine bağlıdır (bileşik FK).
    update(
        w, "update %s.account set company_id = ? where id = ?", UUID.fromString(company), account);
    return insert(
        w,
        "personnel",
        Map.of(
            "full_name",
            "Personel " + account,
            "company_id",
            UUID.fromString(company),
            "branch_id",
            UUID.fromString(branch),
            "account_id",
            account,
            "status",
            "ACTIVE"));
  }

  private UUID accrual(
      World w,
      UUID person,
      String company,
      String branch,
      String period,
      String part,
      String amount,
      String status) {
    return insert(
        w,
        "salary_accrual",
        Map.of(
            "personnel_id",
            person,
            "company_id",
            UUID.fromString(company),
            "branch_id",
            UUID.fromString(branch),
            "period",
            period,
            "part",
            part,
            "amount",
            new BigDecimal(amount),
            "currency",
            "TRY",
            "status",
            status));
  }

  private void salaryPayment(
      World w,
      UUID accrual,
      UUID person,
      String company,
      String branch,
      String period,
      String status) {
    Map<String, Object> row = new HashMap<>();
    row.put("accrual_id", accrual);
    row.put("personnel_id", person);
    row.put("company_id", UUID.fromString(company));
    row.put("branch_id", UUID.fromString(branch));
    row.put("period", period);
    row.put("part", "OFFICIAL");
    row.put("payment_date", TODAY);
    row.put("amount", BigDecimal.TEN);
    row.put("currency", "TRY");
    row.put("status", status);
    insert(w, "salary_payment", row);
  }

  private UUID policy(
      World w, UUID vehicle, String type, LocalDate start, LocalDate end, String amount) {
    Map<String, Object> cost = new HashMap<>();
    cost.put("vehicle_id", vehicle);
    cost.put("kind", "INSURANCE");
    cost.put("expense_date", start);
    cost.put("amount", new BigDecimal(amount));
    cost.put("currency", "TRY");
    cost.put("tl_amount", new BigDecimal(amount));
    cost.put("branch_id", UUID.fromString(w.a1()));
    cost.put("company_id", w.companyAId());
    cost.put("paid_by", "SUPPLIER");
    UUID expense = insert(w, "vehicle_expense", cost);
    Map<String, Object> row = new HashMap<>();
    row.put("company_id", w.companyAId());
    row.put("branch_id", UUID.fromString(w.a1()));
    row.put("vehicle_id", vehicle);
    row.put("policy_type", type);
    row.put("start_date", start);
    row.put("end_date", end);
    row.put("amount", new BigDecimal(amount));
    row.put("currency", "TRY");
    row.put("tl_amount", new BigDecimal(amount));
    row.put("payment_date", start);
    row.put("vehicle_expense_id", expense);
    row.put("status", "ACTIVE");
    return insert(w, "vehicle_policy", row);
  }

  private UUID driver(World w) throws Exception {
    UUID account = account(w, AccountType.EMPLOYEE, null);
    return insert(
        w,
        "driver",
        Map.of(
            "code",
            "D" + (System.nanoTime() % 100000),
            "full_name",
            "Sürücü",
            "status",
            "ACTIVE",
            "account_id",
            account,
            "branch_id",
            UUID.fromString(w.a1())));
  }

  private void deduction(World w, UUID driver, String amount, LocalDate date, String status) {
    UUID account =
        jdbc.queryForObject(
            "select account_id from \"%s\".driver where id = ?".formatted(w.schema()),
            UUID.class,
            driver);
    Map<String, Object> row = new HashMap<>();
    row.put("driver_id", driver);
    row.put("company_id", w.companyAId());
    row.put("branch_id", UUID.fromString(w.a1()));
    row.put("account_id", account);
    row.put("kind", "GARNISHMENT");
    row.put("amount", new BigDecimal(amount));
    row.put("currency", "TRY");
    row.put("deduction_date", date);
    row.put("description", "İcra");
    row.put("status", status);
    if ("REVERSED".equals(status)) {
      row.put("reversed_on", TODAY);
    }
    insert(w, "driver_deduction", row);
  }

  private static BigDecimal dec(JsonNode node) {
    return new BigDecimal(node.asText());
  }
}
