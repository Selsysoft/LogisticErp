package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

/**
 * P6-B5 birleşik onay kutusu: sürücünün avans talebi ve masrafı ile elle girilen ödeme talebi aynı
 * kutuda; ödeme planı satırı yok. Onaysız ödeme 409, eşik altı doğrudan; dekontsuz ödeme eksik
 * kuralını yakar; açıklamada ödeyen, kayıtta onaylayan; eşzamanlı iki onay tek sonuç; izin ve iş
 * yeri kapsamı.
 */
class ApprovalInboxIT extends DriverAdvanceSupport {

  private static final String INBOX = "/api/v1/finance/approvals";
  private static final String SETTINGS = "/api/v1/finance/approval-settings";
  private static final Set<String> APPROVER =
      Set.of("FINANCE_VIEW", "FINANCE_APPROVE", "FINANCE_PAYMENT_CREATE");
  private static final Set<String> PAYER = Set.of("FINANCE_VIEW", "FINANCE_PAYMENT_CREATE");
  private static final Set<String> FLEET_EDITOR = Set.of("FLEET_VIEW", "FLEET_EDIT");

  @Test
  void driverAdvanceAndExpenseShareTheInboxWhilePlanLinesStayOut() throws Exception {
    World w = world("apx-box");
    Drv d = linkedDriver(w, "S1");
    Instant start = Instant.now().plus(1, ChronoUnit.DAYS);
    String trip = trip(w, d.id(), "34AP01", start, start.plus(1, ChronoUnit.DAYS));
    String approver = userWith(w.t(), "onayci", APPROVER);
    String payer = userWith(w.t(), "odeyen", PAYER);
    String fleet = userWith(w.t(), "filo", FLEET_EDITOR);

    String advance = submitAdvance(w, d, "TRIP", "500");
    mvc.perform(
            multipart("/api/v1/driver/trips/" + trip + "/expenses")
                .param("clientId", UUID.randomUUID().toString())
                .param("kind", "FUEL")
                .param("amount", "250")
                .param("currency", "TRY")
                .param("date", TODAY.toString())
                .param("description", "Mazot")
                .with(user(w.t(), d.token())))
        .andExpect(status().isOk());
    // Sefersiz ofis masrafı eski uçtan onaylanınca türetilmiş plan satırı açar; kutuda görünmez.
    Map<String, Object> office = new HashMap<>();
    office.put("driverId", d.id());
    office.put("channel", "OFFICE");
    office.put("kind", "TOLL");
    office.put("money", money("40"));
    office.put("date", TODAY.toString());
    String officeExpense = id(owner(w.t(), post("/api/v1/shipment/driver-expenses"), office));
    owner(w.t(), post("/api/v1/shipment/driver-expenses/" + officeExpense + "/approve"), Map.of())
        .andExpect(status().isOk());
    String request = manualPlan(w, null, "900", "Kira ödemesi");

    JsonNode page = body(as(w.t(), approver, get(INBOX), null).andExpect(status().isOk()));
    List<String> types = page.get("content").findValuesAsText("sourceType");
    assertThat(types)
        .containsExactlyInAnyOrder(
            "ADVANCE_REQUEST", "DRIVER_EXPENSE", "DRIVER_EXPENSE", "PAYMENT_REQUEST");
    JsonNode adv = row(page, advance);
    assertThat(adv.get("status").asText()).isEqualTo("PENDING");
    assertThat(adv.get("requesterName").asText()).isEqualTo("Sürücü S1");
    assertThat(adv.get("branchName").isNull()).isFalse();
    assertThat(adv.get("companyName").isNull()).isFalse();
    assertThat(adv.get("hasReceipt").asBoolean()).isFalse();
    JsonNode expense = null;
    for (JsonNode r : page.get("content")) {
      if ("DRIVER_EXPENSE".equals(r.get("sourceType").asText())
          && "AWAITING_APPROVAL".equals(r.get("status").asText())) {
        expense = r;
      }
    }
    assertThat(expense).isNotNull();
    assertThat(expense.get("description").asText()).isEqualTo("Mazot");
    assertThat(expense.get("requesterName").asText()).isEqualTo("Sürücü S1");
    assertThat(row(page, officeExpense).get("status").asText()).isEqualTo("APPROVED");
    assertThat(row(page, request).get("status").asText()).isEqualTo("PENDING");

    // Süzgeç ve facet.
    JsonNode onlyExpenses =
        body(as(w.t(), approver, get(INBOX).param("sourceType", "DRIVER_EXPENSE"), null));
    assertThat(onlyExpenses.get("totalElements").asInt()).isEqualTo(2);
    JsonNode awaiting =
        body(as(w.t(), approver, get(INBOX).param("status", "AWAITING_APPROVAL"), null));
    assertThat(awaiting.get("totalElements").asInt()).isEqualTo(1);
    JsonNode searched = body(as(w.t(), approver, get(INBOX).param("search", "kira"), null));
    assertThat(searched.get("totalElements").asInt()).isEqualTo(1);
    JsonNode facets = body(as(w.t(), approver, get(INBOX + "/facets"), null));
    assertThat(facets.findValuesAsText("field"))
        .contains("sourceType", "status", "branch", "company");
    as(w.t(), approver, get(INBOX + "/facets").param("facet", "nope"), null)
        .andExpect(status().isBadRequest());
    as(w.t(), approver, get(INBOX).param("sort", "nope,asc"), null)
        .andExpect(status().isBadRequest());

    // İzin: kutu yalnız finans onay/ödeme yetkisiyle; onay yalnız FINANCE_APPROVE ile.
    as(w.t(), fleet, get(INBOX), null).andExpect(status().isForbidden());
    as(w.t(), payer, post(INBOX + "/ADVANCE_REQUEST/" + advance + "/approve"), Map.of())
        .andExpect(status().isForbidden());
    as(w.t(), d.token(), get(INBOX), null).andExpect(status().isForbidden());

    // Ret kaynağa gider; nedeni zorunlu.
    as(w.t(), approver, post(INBOX + "/PAYMENT_REQUEST/" + request + "/reject"), Map.of())
        .andExpect(status().isBadRequest());
    JsonNode rejected =
        body(
            as(
                    w.t(),
                    approver,
                    post(INBOX + "/PAYMENT_REQUEST/" + request + "/reject"),
                    Map.of("reason", "Bütçe yok"))
                .andExpect(status().isOk()));
    assertThat(rejected.get("status").asText()).isEqualTo("REJECTED");
    owner(w.t(), get("/api/v1/finance/payment-plans/" + request + "/events"), null)
        .andExpect(jsonPath("$[*].eventType", org.hamcrest.Matchers.hasItem("REJECTED")));
    // Bilinmeyen kaynak 404.
    as(w.t(), approver, get(INBOX + "/PAYMENT_REQUEST/" + UUID.randomUUID()), null)
        .andExpect(status().isNotFound());
  }

  @Test
  void unapprovedPaymentIsRefusedBelowThresholdPaysDirectlyAndReceiptClearsTheMissingRule()
      throws Exception {
    World w = world("apx-pay");
    String payer = userWith(w.t(), "odeyen", PAYER);
    String approver = userWith(w.t(), "onayci", APPROVER);
    String supplier = supplier(w);
    String request = manualPlan(w, supplier, "1500", "Lastik");
    Map<String, Object> pay = Map.of("fundAccountId", w.cash(), "date", TODAY.toString());

    // Onaysız ödeme denemesi 409; eşik yok.
    as(w.t(), payer, post(INBOX + "/PAYMENT_REQUEST/" + request + "/pay"), pay)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PAYMENT_APPROVAL_REQUIRED"));
    as(w.t(), approver, post(INBOX + "/PAYMENT_REQUEST/" + request + "/pay"), Map.of())
        .andExpect(status().isBadRequest());

    // Eşik ayarı: finans yöneticisi yazar; ödeyen de yalnız onaycı da yazamaz.
    JsonNode settings = body(as(w.t(), payer, get(SETTINGS), null).andExpect(status().isOk()));
    String company = settings.get(0).get("companyId").asText();
    assertThat(settings.get(0).get("secondApproval").asBoolean()).isFalse();
    Map<String, Object> limit = new HashMap<>();
    limit.put("autoLimit", "2000");
    limit.put("currency", "TRY");
    limit.put("secondApproval", false);
    as(w.t(), payer, put(SETTINGS + "/" + company), limit).andExpect(status().isForbidden());
    as(w.t(), approver, put(SETTINGS + "/" + company), limit).andExpect(status().isForbidden());
    Map<String, Object> noCurrency = new HashMap<>(limit);
    noCurrency.remove("currency");
    owner(w.t(), put(SETTINGS + "/" + company), noCurrency)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CURRENCY_REQUIRED"));
    JsonNode saved =
        body(owner(w.t(), put(SETTINGS + "/" + company), limit).andExpect(status().isOk()));
    assertThat(saved.get("autoLimit").decimalValue()).isEqualByComparingTo("2000");

    // Eşik altı: onaysız doğrudan ödenir; onaylayan yok, ödeyen var.
    JsonNode paid =
        body(
            as(w.t(), payer, post(INBOX + "/PAYMENT_REQUEST/" + request + "/pay"), pay)
                .andExpect(status().isOk()));
    assertThat(paid.get("status").asText()).isEqualTo("COMPLETED");
    assertThat(paid.get("paidByName").asText()).isEqualTo("Kullanıcı odeyen");
    assertThat(paid.get("approvedByName").isNull()).isTrue();
    assertThat(paid.get("hasReceipt").asBoolean()).isFalse();
    assertThat(paid.get("missing").findValuesAsText("code")).contains("PAYMENT_EVIDENCE_MISSING");
    as(w.t(), payer, post(INBOX + "/PAYMENT_REQUEST/" + request + "/pay"), pay)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("APPROVAL_ALREADY_PAID"));
    JsonNode settlement =
        body(
            owner(
                w.t(),
                get("/api/v1/finance/settlements/" + paid.get("settlementId").asText()),
                null));
    assertThat(settlement.get("item").get("description").asText())
        .contains("Lastik")
        .contains("ödeyen: Kullanıcı odeyen");
    assertThat(balance(w, supplier)).isEqualByComparingTo("1500");

    // Eksikler raporunda da görünür; dekont yüklenince düşer.
    JsonNode report =
        body(
            owner(
                w.t(),
                get("/api/v1/reports/completeness").param("subject", "PAYMENT_EVIDENCE"),
                null));
    assertThat(report.get(0).get("total").asInt()).isEqualTo(1);
    String evidence = paid.get("evidenceId").asText();
    mvc.perform(
            multipart("/api/v1/files")
                .file(new MockMultipartFile("file", "dekont.pdf", "application/pdf", PDF))
                .param("ownerType", "PAYMENT_EVIDENCE")
                .param("ownerId", evidence)
                .with(user(w.t(), payer)))
        .andExpect(status().isCreated());
    JsonNode after = body(as(w.t(), payer, get(INBOX + "/PAYMENT_REQUEST/" + request), null));
    assertThat(after.get("hasReceipt").asBoolean()).isTrue();
    assertThat(after.get("missing")).isEmpty();
    // Dekont dosyasını yalnız ödeme yetkilisi yükler.
    String fleet = userWith(w.t(), "filo", Set.of("FLEET_VIEW", "FINANCE_VIEW"));
    mvc.perform(
            multipart("/api/v1/files")
                .file(new MockMultipartFile("file", "dekont.pdf", "application/pdf", PDF))
                .param("ownerType", "PAYMENT_EVIDENCE")
                .param("ownerId", evidence)
                .with(user(w.t(), fleet)))
        .andExpect(status().isForbidden());

    // Eşik üstü, patronun kendi girdiği talep: doğrudan öder, onaylayan = ödeyen.
    String own = manualPlan(w, supplier, "5000", "Büyük alım");
    JsonNode ownPaid =
        body(
            owner(w.t(), post(INBOX + "/PAYMENT_REQUEST/" + own + "/pay"), pay)
                .andExpect(status().isOk()));
    assertThat(ownPaid.get("status").asText()).isEqualTo("COMPLETED");
    assertThat(ownPaid.get("approvedByName").asText())
        .isEqualTo(ownPaid.get("paidByName").asText());
    // Eşik üstü, başkasının talebi: ödeme yetkilisi onaysız ödeyemez.
    String big = manualPlan(w, supplier, "6000", "Başka alım");
    as(w.t(), payer, post(INBOX + "/PAYMENT_REQUEST/" + big + "/pay"), pay)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PAYMENT_APPROVAL_REQUIRED"));
  }

  @Test
  void approvalInstructionAndPaymentCarryNamesAndSecondApprovalNeedsAnotherPerson()
      throws Exception {
    World w = world("apx-flow");
    Drv d = linkedDriver(w, "S1");
    String approver = userWith(w.t(), "onayci", APPROVER);
    String second = userWith(w.t(), "ikinci", APPROVER);
    String payer = userWith(w.t(), "odeyen", PAYER);

    String advance = submitAdvance(w, d, "TRIP", "700");
    JsonNode approved =
        body(
            as(w.t(), approver, post(INBOX + "/ADVANCE_REQUEST/" + advance + "/approve"), Map.of())
                .andExpect(status().isOk()));
    assertThat(approved.get("status").asText()).isEqualTo("APPROVED");
    assertThat(approved.get("approvedByName").asText()).isEqualTo("Kullanıcı onayci");
    as(w.t(), approver, post(INBOX + "/ADVANCE_REQUEST/" + advance + "/approve"), Map.of())
        .andExpect(status().isConflict());

    // Talimat: geçersiz IBAN 400, alıcı hesap ya da "kendim gireceğim" zorunlu.
    as(
            w.t(),
            approver,
            post(INBOX + "/ADVANCE_REQUEST/" + advance + "/instruct"),
            Map.of("iban", "TR00"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("IBAN_INVALID"));
    as(w.t(), approver, post(INBOX + "/ADVANCE_REQUEST/" + advance + "/instruct"), Map.of())
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INSTRUCTION_TARGET_REQUIRED"));
    Map<String, Object> instruction = new HashMap<>();
    instruction.put("iban", "TR33 0006 1005 1978 6457 8413 26");
    instruction.put("holder", "Sürücü S1");
    instruction.put("note", "Havale");
    JsonNode instructed =
        body(
            as(
                    w.t(),
                    approver,
                    post(INBOX + "/ADVANCE_REQUEST/" + advance + "/instruct"),
                    instruction)
                .andExpect(status().isOk()));
    assertThat(instructed.get("status").asText()).isEqualTo("INSTRUCTED");
    assertThat(instructed.get("instructionIbanMasked").asText()).isEqualTo("TR33 **** 1326");
    assertThat(instructed.toString()).doesNotContain("TR330006");

    JsonNode paid =
        body(
            as(
                    w.t(),
                    payer,
                    post(INBOX + "/ADVANCE_REQUEST/" + advance + "/pay"),
                    Map.of("fundAccountId", w.cash(), "date", TODAY.toString()))
                .andExpect(status().isOk()));
    assertThat(paid.get("status").asText()).isEqualTo("COMPLETED");
    assertThat(paid.get("approvedByName").asText()).isEqualTo("Kullanıcı onayci");
    assertThat(paid.get("paidByName").asText()).isEqualTo("Kullanıcı odeyen");
    // P6-B7: kutudaki avans ödemesi de normal ödemeyle aynı uyarıyı verir (borcu aşıyor).
    assertThat(paid.get("warnings").findValuesAsText("code"))
        .contains("COMPANY_ALLOCATION_EXCEEDED");
    JsonNode settlement =
        body(
            owner(
                w.t(),
                get("/api/v1/finance/settlements/" + paid.get("settlementId").asText()),
                null));
    assertThat(settlement.get("item").get("description").asText())
        .contains("ödeyen: Kullanıcı odeyen");
    // Ödeme ters çevrilince iz temizlenir, talep yeniden onaylı.
    owner(
            w.t(),
            post("/api/v1/finance/settlements/" + paid.get("settlementId").asText() + "/reverse"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());
    JsonNode reopened = body(as(w.t(), payer, get(INBOX + "/ADVANCE_REQUEST/" + advance), null));
    assertThat(reopened.get("status").asText()).isIn("APPROVED", "INSTRUCTED");
    assertThat(reopened.get("paidByName").isNull()).isTrue();

    // İkinci onay düzeyi: aynı kişi iki kez onaylayamaz, ikinci kişi tamamlar.
    String company =
        body(as(w.t(), approver, get(SETTINGS), null)).get(0).get("companyId").asText();
    Map<String, Object> setting = new HashMap<>();
    setting.put("secondApproval", true);
    owner(w.t(), put(SETTINGS + "/" + company), setting).andExpect(status().isOk());
    String request = manualPlan(w, null, "300", "Kırtasiye");
    // Talep eden (patron) ilk onaycı olamaz; eşik üstü kendi talebini de onaysız ödeyemez.
    owner(w.t(), post(INBOX + "/PAYMENT_REQUEST/" + request + "/approve"), Map.of())
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("APPROVER_IS_REQUESTER"));
    owner(
            w.t(),
            post(INBOX + "/PAYMENT_REQUEST/" + request + "/pay"),
            Map.of("fundAccountId", w.cash(), "date", TODAY.toString()))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PAYMENT_APPROVAL_REQUIRED"));
    // Eski tek kişilik onay uçları kutuya yönlendirir.
    String legacyAdvance = submitAdvance(w, d, "SALARY", "50");
    owner(w.t(), post("/api/v1/fleet/advance-requests/" + legacyAdvance + "/approve"), null)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("APPROVAL_INBOX_REQUIRED"));
    owner(
            w.t(),
            post("/api/v1/fleet/advance-requests/" + legacyAdvance + "/pay"),
            Map.of("fundAccountId", w.cash(), "date", TODAY.toString()))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("APPROVAL_INBOX_REQUIRED"));
    String legacyPlan = manualPlan(w, null, "80", "Eski uç");
    owner(w.t(), post("/api/v1/finance/payment-plans/" + legacyPlan + "/submit"), null)
        .andExpect(status().isOk());
    owner(
            w.t(),
            post("/api/v1/finance/payment-plans/" + legacyPlan + "/approve"),
            Map.of("note", "tamam"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("APPROVAL_INBOX_REQUIRED"));
    Map<String, Object> office = new HashMap<>();
    office.put("driverId", d.id());
    office.put("channel", "OFFICE");
    office.put("kind", "TOLL");
    office.put("money", money("40"));
    office.put("date", TODAY.toString());
    String officeExpense = id(owner(w.t(), post("/api/v1/shipment/driver-expenses"), office));
    owner(w.t(), post("/api/v1/shipment/driver-expenses/" + officeExpense + "/approve"), null)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("APPROVAL_INBOX_REQUIRED"));
    JsonNode first =
        body(
            as(w.t(), approver, post(INBOX + "/PAYMENT_REQUEST/" + request + "/approve"), Map.of())
                .andExpect(status().isOk()));
    assertThat(first.get("status").asText()).isEqualTo("AWAITING_APPROVAL");
    assertThat(first.get("firstApprovedByName").asText()).isEqualTo("Kullanıcı onayci");
    as(w.t(), approver, post(INBOX + "/PAYMENT_REQUEST/" + request + "/approve"), Map.of())
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("SECOND_APPROVER_REQUIRED"));
    JsonNode done =
        body(
            as(w.t(), second, post(INBOX + "/PAYMENT_REQUEST/" + request + "/approve"), Map.of())
                .andExpect(status().isOk()));
    assertThat(done.get("status").asText()).isEqualTo("APPROVED");
    assertThat(done.get("approvedByName").asText()).isEqualTo("Kullanıcı ikinci");
  }

  @Test
  void tripExpensePlanIsLinkedSoItIsPaidOnlyOnce() throws Exception {
    World w = world("apx-once");
    Drv d = linkedDriver(w, "S1");
    Instant start = Instant.now().plus(1, ChronoUnit.DAYS);
    String trip = trip(w, d.id(), "34AP02", start, start.plus(1, ChronoUnit.DAYS));
    String approver = userWith(w.t(), "onayci", APPROVER);
    Map<String, Object> pay = Map.of("fundAccountId", w.cash(), "date", TODAY.toString());

    // (a) Kutudan ödenen seferli masrafın sürücü planı iptal olur; plan ekranından ödenemez.
    String first = tripExpense(w, d, trip, "250");
    as(w.t(), approver, post(INBOX + "/DRIVER_EXPENSE/" + first + "/approve"), Map.of())
        .andExpect(status().isOk());
    String firstPlan = driverPlan(w, d, "DRAFT");
    as(w.t(), approver, post(INBOX + "/DRIVER_EXPENSE/" + first + "/pay"), pay)
        .andExpect(status().isOk());
    assertThat(planStatus(w, firstPlan)).isEqualTo("CANCELLED");

    // Eski masraf onay ucundan onaylanan masrafın kutudaki onaycı adı boş kalmaz.
    String legacy = tripExpense(w, d, trip, "40");
    owner(w.t(), post("/api/v1/shipment/driver-expenses/" + legacy + "/approve"), null)
        .andExpect(status().isOk());
    JsonNode legacyRow = body(as(w.t(), approver, get(INBOX + "/DRIVER_EXPENSE/" + legacy), null));
    assertThat(legacyRow.get("status").asText()).isEqualTo("APPROVED");
    assertThat(legacyRow.get("approvedByName").isNull()).isFalse();
    String legacyPlan = driverPlan(w, d, "DRAFT");
    as(w.t(), approver, post(INBOX + "/DRIVER_EXPENSE/" + legacy + "/pay"), pay)
        .andExpect(status().isOk());
    assertThat(planStatus(w, legacyPlan)).isEqualTo("CANCELLED");

    // (b) Plan ekranından önce ödenen masraf kutuda tamamlanmış görünür; ikinci ödeme 409.
    String second = tripExpense(w, d, trip, "90");
    as(w.t(), approver, post(INBOX + "/DRIVER_EXPENSE/" + second + "/approve"), Map.of())
        .andExpect(status().isOk());
    String secondPlan = driverPlan(w, d, "DRAFT");
    owner(w.t(), post("/api/v1/finance/payment-plans/" + secondPlan + "/submit"), null)
        .andExpect(status().isOk());
    owner(
            w.t(),
            post("/api/v1/finance/payment-plans/" + secondPlan + "/approve"),
            Map.of("note", "tamam"))
        .andExpect(status().isOk());
    owner(
            w.t(),
            post("/api/v1/finance/payment-plans/" + secondPlan + "/pay"),
            Map.of("method", "CASH", "fundAccountId", w.cash(), "date", TODAY.toString()))
        .andExpect(status().isOk());
    JsonNode row = body(as(w.t(), approver, get(INBOX + "/DRIVER_EXPENSE/" + second), null));
    assertThat(row.get("status").asText()).isEqualTo("COMPLETED");
    as(w.t(), approver, post(INBOX + "/DRIVER_EXPENSE/" + second + "/pay"), pay)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("APPROVAL_ALREADY_PAID"));
  }

  @Test
  void twoConcurrentApprovalsProduceOneResult() throws Exception {
    World w = world("apx-race");
    Drv d = linkedDriver(w, "S1");
    String a = userWith(w.t(), "onayci", APPROVER);
    String b = userWith(w.t(), "ikinci", APPROVER);
    String advance = submitAdvance(w, d, "TRIP", "100");
    String path = INBOX + "/ADVANCE_REQUEST/" + advance + "/approve";
    List<Integer> codes =
        concurrently(
            () -> as(w.t(), a, post(path), Map.of()).andReturn().getResponse().getStatus(),
            () -> as(w.t(), b, post(path), Map.of()).andReturn().getResponse().getStatus());
    assertThat(codes).containsExactlyInAnyOrder(200, 409);
  }

  @Test
  void limitedUserDoesNotSeeAnotherBranchRequest() throws Exception {
    World w = world("apx-lim");
    String far = newBranch(w.t(), "UZAK");
    Drv near = linkedDriver(w, "S1");
    Drv away = linkedDriver(w, "S2", far);
    submitAdvance(w, near, "TRIP", "10");
    String farId = submitAdvance(w, away, "TRIP", "20");

    String limited = userWith(w.t(), "sinirli", APPROVER);
    String userId = null;
    for (JsonNode u :
        body(owner(w.t(), get("/api/v1/identity/users").param("size", "100"), null))
            .get("content")) {
      if (u.get("email").asText().startsWith("sinirli@")) {
        userId = u.get("id").asText();
      }
    }
    owner(
            w.t(),
            put("/api/v1/identity/users/" + userId + "/branch-scope"),
            Map.of(
                "scope",
                "LIMITED",
                "branchIds",
                List.of(w.branch()),
                "defaultBranchId",
                w.branch()))
        .andExpect(status().isOk());
    limited =
        login(w.t(), "sinirli@" + w.t() + ".test", PASSWORD, null).get("accessToken").asText();

    JsonNode page = body(as(w.t(), limited, get(INBOX), null).andExpect(status().isOk()));
    assertThat(page.get("totalElements").asInt()).isEqualTo(1);
    assertThat(page.toString()).doesNotContain(farId);
    JsonNode facets = body(as(w.t(), limited, get(INBOX + "/facets"), null));
    assertThat(facets.toString()).doesNotContain(far);
    as(w.t(), limited, get(INBOX + "/ADVANCE_REQUEST/" + farId), null)
        .andExpect(status().isForbidden());
    as(w.t(), limited, post(INBOX + "/ADVANCE_REQUEST/" + farId + "/approve"), Map.of())
        .andExpect(status().isForbidden());
    // Owner her ikisini görür.
    assertThat(body(owner(w.t(), get(INBOX), null)).get("totalElements").asInt()).isEqualTo(2);
  }

  // --- yardımcılar

  private static final byte[] PDF = "%PDF-1.4\n%%EOF\n".getBytes();

  private String submitAdvance(World w, Drv d, String kind, String amount) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("kind", kind);
    body.put("money", money(amount));
    body.put("reason", "Gerekçe");
    return id(as(w.t(), d.token(), post("/api/v1/driver/advance-requests"), body));
  }

  private String tripExpense(World w, Drv d, String trip, String amount) throws Exception {
    mvc.perform(
            multipart("/api/v1/driver/trips/" + trip + "/expenses")
                .param("clientId", UUID.randomUUID().toString())
                .param("kind", "FUEL")
                .param("amount", amount)
                .param("currency", "TRY")
                .param("date", TODAY.toString())
                .param("description", "Mazot " + amount)
                .with(user(w.t(), d.token())))
        .andExpect(status().isOk());
    JsonNode page =
        body(
            owner(
                w.t(),
                get(INBOX)
                    .param("sourceType", "DRIVER_EXPENSE")
                    .param("status", "AWAITING_APPROVAL"),
                null));
    assertThat(page.get("totalElements").asInt()).isEqualTo(1);
    return page.get("content").get(0).get("sourceId").asText();
  }

  /** Sürücü carisinin verilen durumdaki tek ödeme planı. */
  private String driverPlan(World w, Drv d, String status) throws Exception {
    JsonNode plans =
        body(
            owner(
                w.t(),
                get("/api/v1/finance/payment-plans")
                    .param("accountId", d.accountId())
                    .param("status", status),
                null));
    assertThat(plans.get("content")).hasSize(1);
    return plans.get("content").get(0).get("id").asText();
  }

  private String planStatus(World w, String planId) throws Exception {
    JsonNode plans =
        body(owner(w.t(), get("/api/v1/finance/payment-plans").param("size", "200"), null));
    for (JsonNode plan : plans.get("content")) {
      if (planId.equals(plan.get("id").asText())) {
        return plan.get("status").asText();
      }
    }
    throw new AssertionError("plan yok: " + planId);
  }

  private String supplier(World w) throws Exception {
    return id(
        owner(
            w.t(),
            post("/api/v1/finance/accounts"),
            Map.of("code", "T1", "name", "Tedarikçi", "type", "SUPPLIER")));
  }

  /** Patronun elle girdiği ödeme talebi (taslak plan). */
  private String manualPlan(World w, String account, String amount, String description)
      throws Exception {
    String target = account == null ? w.customer() : account;
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", target);
    body.put("branchId", w.branch());
    body.put("money", money(amount));
    body.put("dueDate", TODAY.toString());
    body.put("description", description);
    return id(owner(w.t(), post("/api/v1/finance/payment-plans"), body));
  }

  private static JsonNode row(JsonNode page, String sourceId) {
    for (JsonNode r : page.get("content")) {
      if (sourceId.equals(r.get("sourceId").asText())) {
        return r;
      }
    }
    throw new AssertionError("kutuda yok: " + sourceId);
  }

  @SafeVarargs
  private static <T> List<T> concurrently(Callable<T>... calls) throws Exception {
    CyclicBarrier start = new CyclicBarrier(calls.length);
    ExecutorService pool = Executors.newFixedThreadPool(calls.length);
    try {
      List<Future<T>> futures = new ArrayList<>();
      for (Callable<T> call : calls) {
        futures.add(
            pool.submit(
                () -> {
                  start.await(1, TimeUnit.MINUTES);
                  return call.call();
                }));
      }
      List<T> results = new ArrayList<>();
      for (Future<T> future : futures) {
        results.add(future.get(2, TimeUnit.MINUTES));
      }
      return results;
    } finally {
      pool.shutdownNow();
    }
  }
}
