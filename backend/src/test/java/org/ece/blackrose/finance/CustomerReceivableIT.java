package org.ece.blackrose.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.junit.jupiter.api.Test;

/**
 * Müşteri Alacakları okuma ucu (P9-Z1, ZTO AccountCredits/Index): müşteri carisi ve para birimi
 * başına alacak kaydı sayısı, alacak/tahsilat toplamı, net alacak, ilk/son alacak tarihi. Ters
 * kayıt sayıyı ve toplamı düşürür; iş yeri ve şirket süzgeci, LIMITED kapsam ve yetki denetlenir.
 */
class CustomerReceivableIT extends SettlementTestSupport {

  private static final String URL = FINANCE + "/customer-receivables";

  @Test
  void musteriBazindaAlacakTahsilatVeNet() throws Exception {
    World w = world("cr1");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    manual(w, customer, w.a1(), Direction.DEBIT, "100", "TRY");
    manual(w, customer, w.a2(), Direction.DEBIT, "50", "TRY");
    UUID voided = manual(w, customer, w.a1(), Direction.DEBIT, "25", "TRY");
    sendJson(w.t(), null, post(FINANCE + "/accounts/transactions/" + voided + "/void"), Map.of())
        .andExpect(status().isOk());
    manual(w, customer, w.a1(), Direction.DEBIT, "10", "USD");
    collect(w, null, body("CASH", customer, w.a1(), w.fundA1(), "40"), null)
        .andExpect(status().isCreated());
    // Alacağı olmayan müşteri ve müşteri olmayan cari listede yok.
    UUID debtOnly = account(w, AccountType.CUSTOMER, null);
    manual(w, debtOnly, w.a1(), Direction.CREDIT, "30", "TRY");
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    manual(w, supplier, w.a1(), Direction.DEBIT, "20", "TRY");

    JsonNode rows = body(send(w.t(), null, get(URL)).andExpect(status().isOk()));

    assertThat(rows).hasSize(2);
    JsonNode tl = rows.get(0);
    assertThat(tl.get("accountId").asText()).isEqualTo(customer.toString());
    assertThat(tl.get("accountName").asText()).startsWith("Cari ");
    assertThat(tl.get("accountCode").asText()).isNotBlank();
    assertThat(tl.get("currency").asText()).isEqualTo("TRY");
    assertThat(tl.get("recordCount").asLong()).isEqualTo(2);
    assertThat(tl.get("receivableTotal").decimalValue()).isEqualByComparingTo("150");
    assertThat(tl.get("collectionTotal").decimalValue()).isEqualByComparingTo("40");
    assertThat(tl.get("netAmount").decimalValue()).isEqualByComparingTo("110");
    assertThat(tl.get("firstDate").asText()).isEqualTo(TODAY.toString());
    assertThat(tl.get("lastDate").asText()).isEqualTo(TODAY.toString());
    JsonNode usd = rows.get(1);
    assertThat(usd.get("currency").asText()).isEqualTo("USD");
    assertThat(usd.get("recordCount").asLong()).isEqualTo(1);
    assertThat(usd.get("collectionTotal").decimalValue()).isEqualByComparingTo("0");
    assertThat(usd.get("netAmount").decimalValue()).isEqualByComparingTo("10");

    // İş yeri süzgeci: yalnız A2.
    JsonNode a2 =
        body(send(w.t(), null, get(URL).param("branchIds", w.a2())).andExpect(status().isOk()));
    assertThat(a2).hasSize(1);
    assertThat(a2.get(0).get("receivableTotal").decimalValue()).isEqualByComparingTo("50");
    assertThat(a2.get(0).get("collectionTotal").decimalValue()).isEqualByComparingTo("0");
    assertThat(a2.get(0).get("recordCount").asLong()).isEqualTo(1);

    // Şirket süzgeci: B şirketinde hareket yok.
    JsonNode b =
        body(
            send(w.t(), null, get(URL).param("companyId", w.companyB()))
                .andExpect(status().isOk()));
    assertThat(b).isEmpty();
  }

  @Test
  void limitedKullaniciYalnizKendiIsYeriniGorur() throws Exception {
    World w = world("cr2");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    manual(w, customer, w.a1(), Direction.DEBIT, "100", "TRY");
    manual(w, customer, w.a2(), Direction.DEBIT, "50", "TRY");
    String a1User = limitedUser(w, "a1", "FINANCE", List.of(w.a1()));

    JsonNode rows = body(send(w.t(), a1User, get(URL)).andExpect(status().isOk()));
    assertThat(rows).hasSize(1);
    assertThat(rows.get(0).get("receivableTotal").decimalValue()).isEqualByComparingTo("100");

    send(w.t(), a1User, get(URL).param("branchIds", w.a2())).andExpect(status().isForbidden());
  }

  @Test
  void finansIzniOlmayanKullaniciReddedilir() throws Exception {
    World w = world("cr3");
    String driver = userWithRole(w, "drv", "DRIVER");
    send(w.t(), driver, get(URL)).andExpect(status().isForbidden());
  }
}
