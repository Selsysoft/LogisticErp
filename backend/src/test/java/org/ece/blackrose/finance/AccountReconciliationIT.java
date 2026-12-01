package org.ece.blackrose.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.junit.jupiter.api.Test;

/**
 * P3 K8 (DA 11.11) cari mutabakat formu: bakiye şirket ve para birimi kırılımında yalnız cari
 * defterinden dondurulur; PDF, e-postayla gönderim (ekli), elle yanıt işareti, yetki ve şirket
 * kapsamı. Personel carisi mutabakata konmaz (elden tutarların bulunduğu hesap).
 */
class AccountReconciliationIT extends AccountTestSupport {

  @Test
  void olusturBakiyeSirketVeParaBirimiKirilimindaDogruHesaplanir() throws Exception {
    World w = world("rec1");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    manual(w, customer, w.a1(), Direction.DEBIT, "1000", "TRY");
    manual(w, customer, w.a1(), Direction.CREDIT, "300", "TRY");
    manual(w, customer, w.b1(), Direction.DEBIT, "50", "TRY");
    manual(w, customer, w.a1(), Direction.DEBIT, "20", "EUR");

    JsonNode created =
        body(
            sendJson(w.t(), null, post(url(customer)), request(w.companyA()))
                .andExpect(status().isCreated()));
    assertThat(created).hasSize(2);
    assertThat(amount(created, "TRY")).isEqualByComparingTo("700");
    assertThat(amount(created, "EUR")).isEqualByComparingTo("20");
    JsonNode tryRow = rowOf(created, "TRY");
    assertThat(tryRow.get("status").asText()).isEqualTo("DRAFT");
    assertThat(tryRow.get("balanceSide").asText()).isEqualTo("DEBIT");
    assertThat(tryRow.get("companyId").asText()).isEqualTo(w.companyA());

    // Tek para birimi + diğer şirket: yalnız B şirketinin TRY hareketi.
    Map<String, Object> onlyTry = request(w.companyB());
    onlyTry.put("currency", "TRY");
    JsonNode b =
        body(sendJson(w.t(), null, post(url(customer)), onlyTry).andExpect(status().isCreated()));
    assertThat(b).hasSize(1);
    assertThat(amount(b, "TRY")).isEqualByComparingTo("50");

    // Dondurulmuş: sonradan hareket gelse de kayıt değişmez; liste kaydı verir.
    manual(w, customer, w.a1(), Direction.DEBIT, "5", "TRY");
    JsonNode list = body(send(w.t(), null, get(url(customer))).andExpect(status().isOk()));
    assertThat(list).hasSize(3);
    assertThat(amount(list, "TRY", w.companyA())).isEqualByComparingTo("700");

    // Hareketsiz cari/şirket, gelecek tarih, personel carisi: 422.
    UUID empty = account(w, AccountType.CUSTOMER, null);
    expect(
        sendJson(w.t(), null, post(url(empty)), request(w.companyA())),
        422,
        "RECONCILIATION_NO_ACTIVITY");
    Map<String, Object> future = request(w.companyA());
    future.put("asOfDate", TODAY.plusDays(2).toString());
    expect(sendJson(w.t(), null, post(url(customer)), future), 422, "RECONCILIATION_DATE_FUTURE");
    UUID employee = account(w, AccountType.EMPLOYEE, null);
    manual(w, employee, w.a1(), Direction.CREDIT, "100", "TRY");
    expect(
        sendJson(w.t(), null, post(url(employee)), request(w.companyA())),
        422,
        "RECONCILIATION_EMPLOYEE_ACCOUNT");

    // Geçmiş tarih: o güne kadarki hareketler.
    Map<String, Object> past = request(w.companyA());
    past.put("asOfDate", TODAY.minusDays(1).toString());
    expect(sendJson(w.t(), null, post(url(customer)), past), 422, "RECONCILIATION_NO_ACTIVITY");
  }

  @Test
  void pdfGonderimYanitIsaretlemeAkisi() throws Exception {
    World w = world("rec2");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    manual(w, customer, w.a1(), Direction.CREDIT, "250", "TRY");
    String id =
        rowOf(
                body(
                    sendJson(w.t(), null, post(url(customer)), request(w.companyA()))
                        .andExpect(status().isCreated())),
                "TRY")
            .get("id")
            .asText();

    byte[] pdf =
        send(w.t(), null, get(FINANCE + "/reconciliations/" + id + "/pdf"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith("application/pdf"))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(new String(pdf, 0, 5, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");

    // Yanıt gönderimden önce işaretlenemez; cari e-postası yoksa gönderim 422.
    expect(
        sendJson(
            w.t(),
            null,
            post(FINANCE + "/reconciliations/" + id + "/response"),
            Map.of("status", "AGREED")),
        409,
        "RECONCILIATION_NOT_SENT");
    expect(
        send(w.t(), null, post(FINANCE + "/reconciliations/" + id + "/send")),
        422,
        "RECONCILIATION_EMAIL_REQUIRED");
    expect(
        sendJson(
            w.t(),
            null,
            post(FINANCE + "/reconciliations/" + id + "/send"),
            Map.of("email", "bozuk")),
        422,
        "RECONCILIATION_EMAIL_INVALID");

    // Carinin e-postasına gönderim: PDF ekli e-posta, durum SENT, denetim kaydı.
    jdbc.update(
        "update \"%s\".account set email = ? where id = ?".formatted(w.schema()),
        "cari@musteri.test",
        customer);
    int before = SENT_NOTICES.size();
    JsonNode sent =
        body(
            send(w.t(), null, post(FINANCE + "/reconciliations/" + id + "/send"))
                .andExpect(status().isOk()));
    assertThat(sent.get("status").asText()).isEqualTo("SENT");
    assertThat(sent.get("sentTo").asText()).isEqualTo("cari@musteri.test");
    assertThat(sent.get("sentAt").isNull()).isFalse();
    Notice notice = SENT_NOTICES.get(before);
    assertThat(notice.email()).isEqualTo("cari@musteri.test");
    assertThat(notice.attachment().contentType()).isEqualTo("application/pdf");
    assertThat(notice.attachment().fileName()).startsWith("mutabakat-").endsWith(".pdf");
    assertThat(new String(notice.attachment().content(), 0, 5, StandardCharsets.ISO_8859_1))
        .isEqualTo("%PDF-");
    assertThat(
            count(
                w,
                "select count(*) from %s.audit_log where event_type = 'ACCOUNT_RECONCILIATION_SENT'"
                    + " and target = ?",
                "ACCOUNT:" + customer))
        .isEqualTo(1);

    // Açık adres verilirse o kullanılır (yeniden gönderim serbest).
    JsonNode resent =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(FINANCE + "/reconciliations/" + id + "/send"),
                    Map.of("email", "muhasebe@musteri.test"))
                .andExpect(status().isOk()));
    assertThat(resent.get("sentTo").asText()).isEqualTo("muhasebe@musteri.test");

    // Mutabık değil: gerekçe zorunlu.
    expect(
        sendJson(
            w.t(),
            null,
            post(FINANCE + "/reconciliations/" + id + "/response"),
            Map.of("status", "DISAGREED")),
        422,
        "RECONCILIATION_NOTE_REQUIRED");
    JsonNode no =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(FINANCE + "/reconciliations/" + id + "/response"),
                    Map.of("status", "DISAGREED", "note", "Fatura 12 kayıtlarımızda yok"))
                .andExpect(status().isOk()));
    assertThat(no.get("status").asText()).isEqualTo("DISAGREED");
    assertThat(no.get("responseNote").asText()).contains("Fatura 12");
    assertThat(no.get("respondedAt").isNull()).isFalse();

    // Düzeltme: mutabık; yanıtlanmış belge yeniden gönderilemez; geçersiz durum 400.
    JsonNode yes =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(FINANCE + "/reconciliations/" + id + "/response"),
                    Map.of("status", "AGREED"))
                .andExpect(status().isOk()));
    assertThat(yes.get("status").asText()).isEqualTo("AGREED");
    expect(
        send(w.t(), null, post(FINANCE + "/reconciliations/" + id + "/send")),
        409,
        "RECONCILIATION_ALREADY_ANSWERED");
    sendJson(
            w.t(),
            null,
            post(FINANCE + "/reconciliations/" + id + "/response"),
            Map.of("status", "SENT"))
        .andExpect(status().isBadRequest());
    send(w.t(), null, get(FINANCE + "/reconciliations/" + UUID.randomUUID() + "/pdf"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("RECONCILIATION_NOT_FOUND"));
    assertThat(
            count(
                w,
                "select count(*) from %s.audit_log where event_type = 'ACCOUNT_RECONCILIATION_ANSWERED'"
                    + " and target = ?",
                "ACCOUNT:" + customer))
        .isEqualTo(2);
  }

  @Test
  void yetkisizVeKapsamDisiSirket403() throws Exception {
    World w = world("rec3");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    manual(w, customer, w.a1(), Direction.DEBIT, "10", "TRY");
    manual(w, customer, w.b1(), Direction.DEBIT, "20", "TRY");
    String idA =
        rowOf(
                body(
                    sendJson(w.t(), null, post(url(customer)), request(w.companyA()))
                        .andExpect(status().isCreated())),
                "TRY")
            .get("id")
            .asText();

    String viewer = userWith(w, "recgor", Set.of("FINANCE_VIEW", "FINANCIAL_VIEW"));
    send(w.t(), viewer, get(url(customer))).andExpect(status().isOk());
    send(w.t(), viewer, get(FINANCE + "/reconciliations/" + idA + "/pdf"))
        .andExpect(status().isOk());
    sendJson(w.t(), viewer, post(url(customer)), request(w.companyA()))
        .andExpect(status().isForbidden());
    send(w.t(), viewer, post(FINANCE + "/reconciliations/" + idA + "/send"))
        .andExpect(status().isForbidden());
    sendJson(
            w.t(),
            viewer,
            post(FINANCE + "/reconciliations/" + idA + "/response"),
            Map.of("status", "AGREED"))
        .andExpect(status().isForbidden());

    String blind = userWith(w, "recmask", Set.of("FINANCE_VIEW", "FINANCE_PAYMENT_CREATE"));
    send(w.t(), blind, get(FINANCE + "/reconciliations/" + idA + "/pdf"))
        .andExpect(status().isForbidden());
    sendJson(w.t(), blind, post(url(customer)), request(w.companyA()))
        .andExpect(status().isForbidden());
    JsonNode masked = body(send(w.t(), blind, get(url(customer))).andExpect(status().isOk()));
    assertThat(masked.get(0).get("balance").isNull()).isTrue();

    String limited =
        limitedUser(
            w,
            "reclim",
            role(w, "R_RECLIM", Set.of("FINANCE_VIEW", "FINANCE_PAYMENT_CREATE", "FINANCIAL_VIEW")),
            List.of(w.b1()));
    sendJson(w.t(), limited, post(url(customer)), request(w.companyA()))
        .andExpect(status().isForbidden());
    send(w.t(), limited, get(FINANCE + "/reconciliations/" + idA + "/pdf"))
        .andExpect(status().isForbidden());
    assertThat(body(send(w.t(), limited, get(url(customer))).andExpect(status().isOk()))).isEmpty();
    JsonNode own =
        body(
            sendJson(w.t(), limited, post(url(customer)), request(w.companyB()))
                .andExpect(status().isCreated()));
    assertThat(amount(own, "TRY")).isEqualByComparingTo("20");
    assertThat(body(send(w.t(), limited, get(url(customer))).andExpect(status().isOk())))
        .hasSize(1);
  }

  // --- yardımcılar

  private static String url(UUID account) {
    return FINANCE + "/accounts/" + account + "/reconciliations";
  }

  private static Map<String, Object> request(String company) {
    Map<String, Object> body = new HashMap<>();
    body.put("companyId", company);
    return body;
  }

  private static JsonNode rowOf(JsonNode rows, String currency) {
    for (JsonNode row : rows) {
      if (currency.equals(row.get("currency").asText())) {
        return row;
      }
    }
    throw new AssertionError("Para birimi yok: " + currency);
  }

  private static BigDecimal amount(JsonNode rows, String currency) {
    return new BigDecimal(rowOf(rows, currency).get("balance").asText());
  }

  private static BigDecimal amount(JsonNode rows, String currency, String company) {
    for (JsonNode row : rows) {
      if (currency.equals(row.get("currency").asText())
          && company.equals(row.get("companyId").asText())
          && "DRAFT".equals(row.get("status").asText())) {
        return new BigDecimal(row.get("balance").asText());
      }
    }
    throw new AssertionError("Satır yok");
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

  private long count(World w, String sql, Object... args) {
    Long value = jdbc.queryForObject(sql.replace("%s", "\"" + w.schema() + "\""), Long.class, args);
    return value == null ? 0 : value;
  }
}
