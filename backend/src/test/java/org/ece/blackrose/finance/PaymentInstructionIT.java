package org.ece.blackrose.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.junit.jupiter.api.Test;

/**
 * DA 13.4 ödeme talimat listesi: onaylı ve ödenmemiş talepler seçilen banka hesabının şirketi ve
 * para birimiyle; ön izlemede IBAN maskeli, dosyada düz (denetime yazılır); nötr biçim xlsx/csv;
 * kasa 422, bilinmeyen/kapsam dışı hesap 404, yetkisiz 403, hatalı biçim 400.
 */
class PaymentInstructionIT extends SettlementTestSupport {

  private static final String INSTRUCTIONS = FINANCE + "/payment-instructions";
  private static final String INBOX = FINANCE + "/approvals";
  private static final String IBAN = "TR33 0006 1005 1978 6457 8413 26";

  @Test
  void onayliTaleplerBankaHesabininSirketiVeParaBirimiyleListelenirDosyadaIbanDuz()
      throws Exception {
    World w = world("pin");
    String bank = bankFund(w, "BANKA-A1", w.a1(), "TRY");
    String bankB = bankFund(w, "BANKA-B1", w.b1(), "TRY");
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    String approver = userWith(w, "pinonay", Set.of("FINANCE_VIEW", "FINANCE_APPROVE"));

    UUID instructed = manualPlan(w, supplier, w.a1(), "1500");
    approve(w, approver, instructed);
    Map<String, Object> instruction = new HashMap<>();
    instruction.put("iban", IBAN);
    instruction.put("holder", "Tedarikçi A");
    instruction.put("note", "Kasım hizmet bedeli");
    sendJson(
            w.t(),
            approver,
            post(INBOX + "/PAYMENT_REQUEST/" + instructed + "/instruct"),
            instruction)
        .andExpect(status().isOk());
    UUID approvedOnly = manualPlan(w, supplier, w.a1(), "700");
    approve(w, approver, approvedOnly);
    UUID pending = manualPlan(w, supplier, w.a1(), "300");
    UUID otherCompany = manualPlan(w, supplier, w.b1(), "900");
    approve(w, approver, otherCompany);

    JsonNode preview =
        body(
            send(w.t(), approver, get(INSTRUCTIONS).param("bankAccountId", bank))
                .andExpect(status().isOk()));
    assertThat(preview.get("currency").asText()).isEqualTo("TRY");
    assertThat(preview.get("companyId").asText()).isEqualTo(w.companyA());
    assertThat(preview.get("lines")).hasSize(2);
    assertThat(preview.get("total").decimalValue()).isEqualByComparingTo("2200");
    assertThat(preview.get("missingIbanCount").asLong()).isEqualTo(1);
    JsonNode first = preview.get("lines").get(0);
    assertThat(first.get("sourceId").asText()).isEqualTo(instructed.toString());
    assertThat(first.get("status").asText()).isEqualTo("INSTRUCTED");
    assertThat(first.get("iban").asText()).isEqualTo("TR33 **** 1326");
    assertThat(first.get("holder").asText()).isEqualTo("Tedarikçi A");
    assertThat(first.get("description").asText()).isEqualTo("Kasım hizmet bedeli");
    assertThat(first.get("dueDate").asText()).isEqualTo(TODAY.plusDays(10).toString());
    JsonNode second = preview.get("lines").get(1);
    assertThat(second.get("sourceId").asText()).isEqualTo(approvedOnly.toString());
    assertThat(second.get("iban").isNull()).isTrue();
    assertThat(preview.toString())
        .doesNotContain(pending.toString())
        .doesNotContain(otherCompany.toString())
        .doesNotContain("TR330006");

    // Diğer şirketin bankası yalnız kendi şirketinin talebini görür.
    JsonNode previewB =
        body(send(w.t(), approver, get(INSTRUCTIONS).param("bankAccountId", bankB)));
    assertThat(previewB.get("lines")).hasSize(1);
    assertThat(previewB.get("lines").get(0).get("sourceId").asText())
        .isEqualTo(otherCompany.toString());

    // Dosya: nötr CSV'de düz IBAN, talimatsız satırda "IBAN YOK"; dışa aktarım denetime yazılır.
    byte[] csv =
        send(
                w.t(),
                approver,
                get(INSTRUCTIONS + "/export").param("bankAccountId", bank).param("format", "csv"))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", containsString("text/csv")))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    String text = new String(csv, StandardCharsets.UTF_8);
    assertThat(text)
        .contains("Alıcı IBAN")
        .contains("TR330006100519786457841326")
        .contains("IBAN YOK")
        .contains("Tedarikçi A");
    send(
            w.t(),
            approver,
            get(INSTRUCTIONS + "/export")
                .param("bankAccountId", bank)
                .param("from", TODAY.toString()))
        .andExpect(status().isOk())
        .andExpect(header().string("Content-Type", containsString("spreadsheetml")));
    assertThat(audits(w, "PAYMENT_INSTRUCTIONS_EXPORTED", "PAYMENT_INSTRUCTIONS:" + bank))
        .isEqualTo(2);

    // Dönem süzgeci: yarından sonraki talepler yok.
    JsonNode future =
        body(
            send(
                w.t(),
                approver,
                get(INSTRUCTIONS)
                    .param("bankAccountId", bank)
                    .param("from", TODAY.plusDays(1).toString())));
    assertThat(future.get("lines")).isEmpty();
  }

  @Test
  void hataYollariKasaBilinmeyenKapsamDisiYetkisizVeBicim() throws Exception {
    World w = world("pie");
    String bank = bankFund(w, "BANKA-A1", w.a1(), "TRY");
    expect(
        send(w.t(), null, get(INSTRUCTIONS).param("bankAccountId", w.fundA1())),
        422,
        "INSTRUCTION_BANK_REQUIRED");
    expect(
        send(w.t(), null, get(INSTRUCTIONS).param("bankAccountId", UUID.randomUUID().toString())),
        404,
        "FUND_NOT_FOUND");
    expect(
        send(
            w.t(),
            null,
            get(INSTRUCTIONS)
                .param("bankAccountId", bank)
                .param("from", TODAY.toString())
                .param("to", TODAY.minusDays(1).toString())),
        400,
        "PERIOD_INVALID");
    expect(
        send(
            w.t(),
            null,
            get(INSTRUCTIONS + "/export").param("bankAccountId", bank).param("format", "pdf")),
        400,
        "EXPORT_FORMAT_INVALID");
    expect(
        send(
            w.t(),
            null,
            get(INSTRUCTIONS + "/export").param("bankAccountId", bank).param("layout", "GARANTI")),
        400,
        "INSTRUCTION_LAYOUT_INVALID");

    String viewer = userWith(w, "piegor", Set.of("FINANCE_VIEW"));
    send(w.t(), viewer, get(INSTRUCTIONS).param("bankAccountId", bank))
        .andExpect(status().isForbidden());
    send(w.t(), viewer, get(INSTRUCTIONS + "/export").param("bankAccountId", bank))
        .andExpect(status().isForbidden());

    roleWith(w, "R_PIELIM", Set.of("FINANCE_VIEW", "FINANCE_APPROVE"));
    String limited = limitedUser(w, "pielim", "R_PIELIM", List.of(w.b1()));
    expect(
        send(w.t(), limited, get(INSTRUCTIONS).param("bankAccountId", bank)),
        404,
        "FUND_NOT_FOUND");
  }

  // --- yardımcılar

  private void approve(World w, String approver, UUID plan) throws Exception {
    sendJson(w.t(), approver, post(INBOX + "/PAYMENT_REQUEST/" + plan + "/approve"), Map.of())
        .andExpect(status().isOk());
  }

  private String roleWith(World w, String code, Set<String> permissions) throws Exception {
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
        w, name, roleWith(w, "R_" + name.toUpperCase(java.util.Locale.ROOT), permissions));
  }
}
