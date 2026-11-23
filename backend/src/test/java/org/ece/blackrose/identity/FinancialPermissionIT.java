package org.ece.blackrose.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.ece.blackrose.finance.AccountTestSupport;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.junit.jupiter.api.Test;

/**
 * P5-B1 (1.25, R.5, 9.23): V60 izin atamaları, korumalı maaş izinleri ve mali alan maskesi. Mali
 * alanlar {@code FINANCIAL_VIEW} izni olmayan kullanıcıya sefer listesi, detayı, kârlılık ve dışa
 * aktarımda hiç verilmez (alan adı taraması).
 */
class FinancialPermissionIT extends AccountTestSupport {

  private static final String SHIPMENT = "/api/v1/shipment";
  private static final String ROLES = "/api/v1/identity/roles";
  private static final Instant START =
      Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

  /** Tutar taşıyan alan adları; değerleri null olmalı. */
  private static final Pattern MONEY =
      Pattern.compile(
          "(?i)net|total|totals|.*(price|cost|profit|margin|amount|revenue|freight|vat"
              + "|withholding|breakdown|rebill).*");

  @Test
  void v60IzinleriRollereDagitilir() throws Exception {
    World w = world("fp-mig");

    assertThat(rolesWith(w, "FINANCIAL_VIEW"))
        .containsExactlyInAnyOrder(
            "FINANCE_SUPER",
            "FINANCE",
            "ACCOUNTING",
            "OPERATIONS",
            "SALES",
            "FLEET_MANAGER",
            "WAREHOUSE",
            "CUSTOMS");
    assertThat(rolesWith(w, "FINANCIAL_VIEW")).doesNotContain("DRIVER", "PATRON");
    assertThat(rolesWith(w, "PERSONNEL_VIEW")).containsExactly("FLEET_MANAGER");
    // Düz T.C./IBAN açan düzenleme izni filo rolüne verilmez (KVKK asgarileştirme).
    assertThat(rolesWith(w, "PERSONNEL_EDIT")).isEmpty();
    // Maaş izinleri satırla verilmez: PATRON tüm izinleri koddan alır.
    assertThat(rolesWith(w, "PAYROLL_VIEW")).isEmpty();
    assertThat(rolesWith(w, "PAYROLL_MANAGE")).isEmpty();
    JsonNode owner = role(w, "PATRON");
    assertThat(texts(owner.get("permissions")))
        .contains("PAYROLL_VIEW", "PAYROLL_MANAGE", "FINANCIAL_VIEW", "PERSONNEL_EDIT");
  }

  @Test
  void maasIzniniYalnizSahipVerir() throws Exception {
    World w = world("fp-prot");
    String roleAdmin =
        id(
            sendJson(
                w.t(),
                null,
                post(ROLES),
                roleBody("ROLE_ADMIN", List.of("USER_VIEW", "USER_MANAGE", "ROLE_MANAGE"))));
    String admin = userWithRole(w, "ik", "ROLE_ADMIN");

    expect(
        sendJson(
            w.t(), admin, post(ROLES), roleBody("BORDRO", List.of("USER_VIEW", "PAYROLL_VIEW"))),
        403,
        "PROTECTED_PERMISSION");
    expect(
        sendJson(
            w.t(),
            admin,
            put(ROLES + "/" + roleAdmin),
            roleBody("ROLE_ADMIN", List.of("USER_VIEW", "ROLE_MANAGE", "PAYROLL_MANAGE"))),
        403,
        "PROTECTED_PERMISSION");

    // Sahip verebilir; sahip olmayan bu rolü kimseye atayamaz.
    String payroll =
        id(sendJson(w.t(), null, post(ROLES), roleBody("BORDRO", List.of("PAYROLL_VIEW"))));
    expect(
        sendJson(
            w.t(),
            admin,
            post("/api/v1/identity/users"),
            Map.of(
                "email",
                "maas@" + w.t() + ".test",
                "fullName",
                "Maaş",
                "roleIds",
                List.of(payroll))),
        403,
        "PROTECTED_PERMISSION");
    String payrollUser =
        id(
            sendJson(
                w.t(),
                null,
                post("/api/v1/identity/users"),
                Map.of(
                    "email",
                    "maas@" + w.t() + ".test",
                    "fullName",
                    "Maaş",
                    "roleIds",
                    List.of(payroll))));

    // Rolü zaten taşıyan kullanıcının adı, sahip olmayan (ama maaş iznini taşıyan) yöneticiyle
    // değişebilir: korumalı denetim yalnız yeni eklenen rollere uygulanır.
    sendJson(
            w.t(),
            null,
            post(ROLES),
            roleBody("IK_MAAS", List.of("USER_VIEW", "USER_MANAGE", "PAYROLL_VIEW")))
        .andExpect(status().isCreated());
    String payrollAdmin = userWithRole(w, "ikmaas", "IK_MAAS");
    sendJson(
            w.t(),
            payrollAdmin,
            put("/api/v1/identity/users/" + payrollUser),
            Map.of("fullName", "Maaş Yeni", "roleIds", List.of(payroll), "enabled", true))
        .andExpect(status().isOk());
  }

  @Test
  void maliIzniOlmayanKullaniciTutarAlmaz() throws Exception {
    World w = world("fp-mask");
    String trip = trip(w);
    sendJson(
            w.t(),
            null,
            post(ROLES),
            roleBody(
                "NOFIN",
                List.of(
                    "SHIPMENT_VIEW", "REPORT_VIEW", "BRANCH_VIEW", "FINANCE_VIEW", "FLEET_VIEW")))
        .andExpect(status().isCreated());
    String noFin = userWithRole(w, "nofin", "NOFIN");
    String operations = userWithRole(w, "ops", "OPERATIONS");

    // Fatura, fatura kalemleri ve sefer giderleri: tutarlar null; fatura PDF'i ve taşeron/araç
    // maliyet raporları (tamamen mali ekranlar) 403.
    JsonNode invoice =
        body(
            send(w.t(), noFin, get(SHIPMENT + "/shipments/" + trip + "/invoice"))
                .andExpect(status().isOk()));
    assertThat(invoice.get("number").asText()).isNotBlank();
    assertNoMoney(invoice);
    String invoiceId = invoice.get("id").asText();
    assertNoMoney(
        body(
            send(w.t(), noFin, get(SHIPMENT + "/shipments/" + trip + "/invoices"))
                .andExpect(status().isOk())));
    assertNoMoney(
        body(
            send(w.t(), noFin, get(SHIPMENT + "/invoices/" + invoiceId + "/lines"))
                .andExpect(status().isOk())));
    send(w.t(), noFin, get(SHIPMENT + "/invoices/" + invoiceId + "/pdf"))
        .andExpect(status().isForbidden());
    JsonNode costs =
        body(
            send(w.t(), noFin, get(SHIPMENT + "/shipments/" + trip + "/costs"))
                .andExpect(status().isOk()));
    assertThat(costs).isNotEmpty();
    assertNullFields(
        costs,
        "money",
        "tlAmount",
        "vatAmount",
        "withholdingAmount",
        "deductionAmount",
        "payableAmount");
    send(w.t(), noFin, get(SHIPMENT + "/subcontract-costs/summary"))
        .andExpect(status().isForbidden());
    send(
            w.t(),
            noFin,
            get(SHIPMENT + "/subcontract-costs")
                .param("carrierAccountId", costs.get(0).get("accountId").asText()))
        .andExpect(status().isForbidden());
    String vehicle =
        id(
            sendJson(
                w.t(),
                null,
                post("/api/v1/fleet/vehicles"),
                Map.of(
                    "plate", "34FP01", "kind", "TRUCK", "ownership", "OWNED", "status", "ACTIVE")));
    Map<String, Object> expense = new HashMap<>();
    expense.put("kind", "MAINTENANCE");
    expense.put("date", TODAY.toString());
    expense.put("money", Map.of("amount", "300", "currency", "TRY"));
    expense.put("branchId", w.a1());
    expense.put("supplierAccountId", account(w, AccountType.SUPPLIER, null).toString());
    sendJson(w.t(), null, post("/api/v1/fleet/vehicles/" + vehicle + "/expenses"), expense)
        .andExpect(status().isCreated());
    JsonNode expenses =
        body(send(w.t(), noFin, get("/api/v1/fleet/expenses")).andExpect(status().isOk()));
    assertThat(expenses.get("content")).hasSize(1);
    assertNullFields(expenses.get("content"), "money", "tlAmount", "netAmount");
    send(w.t(), noFin, get("/api/v1/fleet/reports/vehicle-costs").params(period()))
        .andExpect(status().isForbidden());
    JsonNode visibleExpenses =
        body(send(w.t(), null, get("/api/v1/fleet/expenses")).andExpect(status().isOk()));
    assertThat(visibleExpenses.get("content").get(0).get("money").isNull()).isFalse();
    assertThat(
            body(send(w.t(), operations, get(SHIPMENT + "/shipments/" + trip + "/costs"))
                    .andExpect(status().isOk()))
                .get(0)
                .get("money")
                .isNull())
        .isFalse();

    // Sefer listesi: satır tutarları null, alt toplam yok; mali alana göre sıralama yok sayılır.
    JsonNode list =
        body(
            send(w.t(), noFin, get(SHIPMENT + "/shipments").param("sort", "total,desc"))
                .andExpect(status().isOk()));
    assertThat(list.get("content")).hasSize(1);
    assertThat(list.has("totals")).isFalse();
    assertNoMoney(list.get("content"));

    JsonNode detail =
        body(send(w.t(), noFin, get(SHIPMENT + "/shipments/" + trip)).andExpect(status().isOk()));
    assertThat(detail.get("number").asText()).isNotBlank();
    assertNoMoney(detail);

    assertNoMoney(
        body(
            send(w.t(), noFin, get(SHIPMENT + "/shipments/" + trip + "/profit"))
                .andExpect(status().isOk())));
    assertNoMoney(
        body(
            send(w.t(), noFin, get(SHIPMENT + "/reports/profit").params(period()))
                .andExpect(status().isOk())));
    JsonNode profitability =
        body(
            send(
                    w.t(),
                    noFin,
                    get("/api/v1/reports/profitability")
                        .param("group", "SHIPMENT")
                        .params(period()))
                .andExpect(status().isOk()));
    assertThat(profitability.get("rows")).hasSize(1);
    assertThat(profitability.get("rows").get(0).get("shipments").asLong()).isEqualTo(1);
    assertNoMoney(profitability);
    assertNoMoney(
        body(
            send(w.t(), noFin, get("/api/v1/reports/kpi").params(period()))
                .andExpect(status().isOk())));
    assertThat(exportHeader(w, noFin)).containsExactly("Kırılım", "Sefer");

    // Göçten sonra mevcut operasyon rolü tutarları görmeye devam eder.
    JsonNode visible =
        body(send(w.t(), operations, get(SHIPMENT + "/shipments")).andExpect(status().isOk()));
    assertThat(new BigDecimal(visible.get("content").get(0).get("net").get("amount").asText()))
        .isEqualByComparingTo("1000");
    JsonNode visibleDetail =
        body(
            send(w.t(), operations, get(SHIPMENT + "/shipments/" + trip))
                .andExpect(status().isOk()));
    assertThat(visibleDetail.get("total").isNull()).isFalse();
    JsonNode visibleReport =
        body(
            send(
                    w.t(),
                    operations,
                    get("/api/v1/reports/profitability")
                        .param("group", "SHIPMENT")
                        .params(period()))
                .andExpect(status().isOk()));
    assertThat(new BigDecimal(visibleReport.get("revenueTl").asText()))
        .isEqualByComparingTo("1000");
    assertThat(exportHeader(w, operations)).contains("Gelir (TL)", "Kâr (TL)");
    // Patron (FINANCE_VIEW + FINANCIAL_VIEW) alt toplamı alır.
    assertThat(
            body(send(w.t(), null, get(SHIPMENT + "/shipments")).andExpect(status().isOk()))
                .has("totals"))
        .isTrue();
  }

  private List<String> exportHeader(World w, String token) throws Exception {
    byte[] content =
        send(
                w.t(),
                token,
                get("/api/v1/reports/export")
                    .param("report", "PROFITABILITY")
                    .param("format", "XLSX")
                    .params(period()))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(content))) {
      Sheet sheet = book.getSheetAt(0);
      for (Row row : sheet) {
        if (row.getCell(0) != null && "Kırılım".equals(row.getCell(0).getStringCellValue())) {
          List<String> header = new ArrayList<>();
          row.forEach(cell -> header.add(cell.getStringCellValue()));
          return header;
        }
      }
    }
    throw new AssertionError("Başlık satırı yok");
  }

  private static org.springframework.util.MultiValueMap<String, String> period() {
    org.springframework.util.LinkedMultiValueMap<String, String> params =
        new org.springframework.util.LinkedMultiValueMap<>();
    params.add("from", TODAY.toString());
    params.add("to", TODAY.plusDays(5).toString());
    return params;
  }

  private static void assertNullFields(JsonNode rows, String... fields) {
    for (JsonNode row : rows) {
      for (String field : fields) {
        assertThat(row.has(field)).as(field).isTrue();
        assertThat(row.get(field).isNull()).as(field).isTrue();
      }
    }
  }

  private static void assertNoMoney(JsonNode node) {
    assertNoMoney(node, "$");
  }

  private static void assertNoMoney(JsonNode node, String path) {
    if (node.isArray()) {
      for (int i = 0; i < node.size(); i++) {
        assertNoMoney(node.get(i), path + "[" + i + "]");
      }
    } else if (node.isObject()) {
      node.fields()
          .forEachRemaining(
              field -> {
                String at = path + "." + field.getKey();
                if (MONEY.matcher(field.getKey()).matches()) {
                  assertThat(field.getValue().isNull()).as(at).isTrue();
                } else {
                  assertNoMoney(field.getValue(), at);
                }
              });
    }
  }

  @Test
  void maskeliKarlilikGelireGoreSiralanmaz() throws Exception {
    World w = world("fp-order");
    trip(w, "1000");
    trip(w, "2000");
    sendJson(w.t(), null, post(ROLES), roleBody("NOFIN", List.of("SHIPMENT_VIEW", "REPORT_VIEW")))
        .andExpect(status().isCreated());
    String noFin = userWithRole(w, "nofin", "NOFIN");

    JsonNode visible =
        body(
            send(
                    w.t(),
                    null,
                    get("/api/v1/reports/profitability")
                        .param("group", "SHIPMENT")
                        .params(period()))
                .andExpect(status().isOk()));
    assertThat(new BigDecimal(visible.get("rows").get(0).get("revenueTl").asText()))
        .isEqualByComparingTo("2000");
    JsonNode masked =
        body(
            send(
                    w.t(),
                    noFin,
                    get("/api/v1/reports/profitability")
                        .param("group", "SHIPMENT")
                        .params(period()))
                .andExpect(status().isOk()));
    List<String> labels = new ArrayList<>();
    masked.get("rows").forEach(row -> labels.add(row.get("label").asText()));
    assertThat(labels).hasSize(2).isSorted();
    // Gelir sırası (2000 önce) ad sırasıyla aynı olmamalı ki test anlamlı olsun.
    assertThat(labels.get(0)).isNotEqualTo(visible.get("rows").get(0).get("label").asText());
  }

  /**
   * P6-B6 (P5 devreden D-22): CRM teklif, tarife ve fiyat hesabı yanıtlarındaki tutarlar {@code
   * FINANCIAL_VIEW} yoksa null; teklif PDF'i (tutarlı belge) 403. İzinli kullanıcı aynen görür.
   */
  @Test
  void crmTeklifVeTarifeTutarlariMaliIzinsizNull() throws Exception {
    World w = world("fp-crm");
    sendJson(w.t(), null, post(ROLES), roleBody("CRMNOFIN", List.of("CRM_VIEW", "CRM_EDIT")))
        .andExpect(status().isCreated());
    String noFin = userWithRole(w, "crmnofin", "CRMNOFIN");
    String customer = account(w, AccountType.CUSTOMER, null).toString();

    Map<String, Object> tariffBody = new HashMap<>();
    tariffBody.put("code", "T1");
    tariffBody.put("name", "Tarife");
    tariffBody.put("currency", "TRY");
    tariffBody.put("validFrom", TODAY.minusDays(10).toString());
    tariffBody.put("active", true);
    tariffBody.put("fuelSurchargePercent", "10");
    tariffBody.put("waitingHourlyFee", "100");
    tariffBody.put("extraStopFee", "250");
    tariffBody.put("adrPercent", "5");
    tariffBody.put("insurancePercent", "1");
    String tariff = id(sendJson(w.t(), null, post("/api/v1/crm/tariffs"), tariffBody));
    sendJson(
            w.t(),
            null,
            post("/api/v1/crm/tariffs/" + tariff + "/lines"),
            Map.of(
                "kind",
                "ROUTE",
                "origin",
                "A",
                "destination",
                "B",
                "unit",
                "TRIP",
                "unitPrice",
                "5000",
                "minAmount",
                "1000"))
        .andExpect(status().isCreated());
    Map<String, Object> quoteBody = new HashMap<>();
    quoteBody.put("accountId", customer);
    quoteBody.put("tariffId", tariff);
    quoteBody.put("currency", "TRY");
    quoteBody.put("validUntil", TODAY.plusDays(30).toString());
    String quote = id(sendJson(w.t(), null, post("/api/v1/crm/quotes"), quoteBody));
    JsonNode added =
        body(
            sendJson(
                    w.t(),
                    noFin,
                    post("/api/v1/crm/quotes/" + quote + "/lines"),
                    Map.of("origin", "A", "destination", "B"))
                .andExpect(status().isCreated()));
    assertNoMoney(added);
    assertThat(added.get("lines")).hasSize(1);

    String[] tariffMoney = {
      "fuelSurchargePercent", "waitingHourlyFee", "extraStopFee", "adrPercent", "insurancePercent"
    };
    JsonNode tariffs =
        body(send(w.t(), noFin, get("/api/v1/crm/tariffs")).andExpect(status().isOk()));
    assertThat(tariffs.get(0).get("code").asText()).isEqualTo("T1");
    assertNullFields(tariffs, tariffMoney);
    assertNullFields(
        body(
            send(w.t(), noFin, get("/api/v1/crm/tariffs/" + tariff + "/lines"))
                .andExpect(status().isOk())),
        "unitPrice",
        "minAmount");
    JsonNode quotes =
        body(send(w.t(), noFin, get("/api/v1/crm/quotes")).andExpect(status().isOk()));
    assertThat(quotes.get("content")).hasSize(1);
    assertNoMoney(quotes.get("content"));
    JsonNode detail =
        body(send(w.t(), noFin, get("/api/v1/crm/quotes/" + quote)).andExpect(status().isOk()));
    assertThat(detail.get("number").asText()).isNotBlank();
    assertNoMoney(detail);
    assertNoMoney(
        body(
            send(w.t(), noFin, get("/api/v1/crm/quotes/" + quote + "/versions"))
                .andExpect(status().isOk())));
    Map<String, Object> price = new HashMap<>();
    price.put("accountId", customer);
    price.put("tariffId", tariff);
    price.put("date", TODAY.toString());
    price.put("origin", "A");
    price.put("destination", "B");
    JsonNode calculated =
        body(
            sendJson(w.t(), noFin, post("/api/v1/crm/pricing/calculate"), price)
                .andExpect(status().isOk()));
    assertThat(calculated.get("components")).isNotEmpty();
    assertNoMoney(calculated);
    send(w.t(), noFin, get("/api/v1/crm/quotes/" + quote + "/pdf"))
        .andExpect(status().isForbidden());
    sendJson(
            w.t(),
            noFin,
            post("/api/v1/crm/quotes/" + quote + "/email"),
            Map.of("recipients", List.of("musteri@example.com")))
        .andExpect(status().isForbidden());

    // Patron tutarları görür.
    JsonNode visible =
        body(send(w.t(), null, get("/api/v1/crm/quotes/" + quote)).andExpect(status().isOk()));
    assertThat(new BigDecimal(visible.get("net").get("amount").asText()))
        // 5000 + %10 yakıt + %1 sigorta.
        .isEqualByComparingTo("5550");
    assertThat(
            body(send(w.t(), null, get("/api/v1/crm/tariffs")).andExpect(status().isOk()))
                .get(0)
                .get("waitingHourlyFee")
                .decimalValue())
        .isEqualByComparingTo("100");
    assertThat(
            body(send(w.t(), null, get("/api/v1/crm/tariffs/" + tariff + "/lines"))
                    .andExpect(status().isOk()))
                .get(0)
                .get("unitPrice")
                .decimalValue())
        .isEqualByComparingTo("5000");
  }

  private String trip(World w) throws Exception {
    return trip(w, "1000");
  }

  private String trip(World w, String net) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", account(w, AccountType.CUSTOMER, null).toString());
    body.put("branchId", w.a1());
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", START.toString());
    body.put("plannedDelivery", START.plus(2, ChronoUnit.DAYS).toString());
    body.put("manualNet", net);
    body.put("currency", "TRY");
    body.put("cargo", List.of(Map.of("description", "Kumaş", "weightKg", "500")));
    String trip = id(sendJson(w.t(), null, post(SHIPMENT + "/shipments"), body));
    invoice(w, trip);
    return trip;
  }

  /** Kârlılık yalnız faturalı seferleri sayar: taşeron ata, teslim et, faturala. */
  private void invoice(World w, String trip) throws Exception {
    String base = SHIPMENT + "/shipments/" + trip;
    String leg =
        body(send(w.t(), null, get(base)).andExpect(status().isOk()))
            .get("legs")
            .get(0)
            .get("id")
            .asText();
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/legs/" + leg + "/assign"),
            Map.of(
                "carrierAccountId",
                account(w, AccountType.CARRIER, null).toString(),
                "carrierCost",
                Map.of("amount", "300", "currency", "TRY")))
        .andExpect(status().isOk());
    for (String target : List.of("PLANNED", "LOADED", "IN_TRANSIT")) {
      sendJson(w.t(), null, post(base + "/status"), Map.of("status", target))
          .andExpect(status().isOk());
    }
    sendJson(
            w.t(),
            null,
            post(base + "/pod"),
            Map.of(
                "recipientName",
                "Teslim Alan",
                "deliveredAt",
                START.plus(1, ChronoUnit.DAYS).toString()))
        .andExpect(status().isOk());
    sendJson(w.t(), null, post(base + "/status"), Map.of("status", "DELIVERED"))
        .andExpect(status().isOk());
    sendJson(
            w.t(),
            null,
            post(base + "/invoice"),
            Map.of("invoiceDate", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString()))
        .andExpect(status().isCreated());
  }

  private List<String> rolesWith(World w, String permission) {
    return jdbc.queryForList(
        ("select r.code from \"%1$s\".role_permission p join \"%1$s\".role r"
                + " on r.id = p.role_id where p.permission = ?")
            .formatted(w.schema()),
        String.class,
        permission);
  }

  private JsonNode role(World w, String code) throws Exception {
    for (JsonNode role : body(send(w.t(), null, get(ROLES)).andExpect(status().isOk()))) {
      if (code.equals(role.get("code").asText())) {
        return role;
      }
    }
    throw new AssertionError("Rol yok: " + code);
  }

  private static List<String> texts(JsonNode array) {
    List<String> result = new ArrayList<>();
    array.forEach(node -> result.add(node.asText()));
    return result;
  }

  private static Map<String, Object> roleBody(String code, List<String> permissions) {
    return Map.of(
        "code", code,
        "name", code,
        "priority", 5,
        "landingPath", "/dashboard",
        "permissions", permissions);
  }
}
