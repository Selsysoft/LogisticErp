package org.ece.blackrose.reporting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.ece.blackrose.finance.SettlementTestSupport;
import org.ece.blackrose.reporting.subscription.ReportSubscriptionService;
import org.ece.blackrose.tenant.TenantContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * DA R.86 zamanlanmış rapor e-postası: kullanıcının kendi abonelikleri (CRUD, doğrulama, yetki,
 * başkasının aboneliği 404); işin elle tetiklenmesiyle rapor ekli e-posta; aynı gün ikinci gönderim
 * yok; izni düşen kullanıcının raporu gönderilmez, abonelik pasif + bildirim.
 */
class ReportSubscriptionIT extends SettlementTestSupport {

  private static final String SUBS = "/api/v1/me/report-subscriptions";

  @Autowired ReportSubscriptionService service;

  @Test
  void abonelikCrudDogrulamaVeYetki() throws Exception {
    World w = world("rsc");
    List<String> reports = new ArrayList<>();
    body(send(w.t(), null, get(SUBS + "/reports")).andExpect(status().isOk()))
        .forEach(r -> reports.add(r.get("key").asText()));
    assertThat(reports).contains("FINANCE_TREASURY", "TRIP_PROFITABILITY");

    String id = id(sendJson(w.t(), null, post(SUBS), request("FINANCE_TREASURY", "DAILY")));
    Map<String, Object> weekly = request("FINANCE_ALL_EXPENSES", "WEEKLY");
    expect(sendJson(w.t(), null, post(SUBS), weekly), 422, "SCHEDULE_INVALID");
    weekly.put("dayOfWeek", 1);
    weekly.put("params", Map.of("companyId", w.companyA(), "periodDays", 7));
    JsonNode created =
        body(sendJson(w.t(), null, post(SUBS), weekly).andExpect(status().isCreated()));
    assertThat(created.get("params").get("periodDays").asInt()).isEqualTo(7);
    assertThat(created.get("reportTitle").asText()).isEqualTo("Tüm masraflar");
    Map<String, Object> csv = request("FINANCE_TREASURY", "DAILY");
    csv.put("format", "csv");
    expect(sendJson(w.t(), null, post(SUBS), csv), 400, "VALIDATION_ERROR");

    Map<String, Object> change = request("FINANCE_TREASURY", "MONTHLY");
    change.put("dayOfMonth", 31);
    change.put("format", "pdf");
    JsonNode updated =
        body(sendJson(w.t(), null, put(SUBS + "/" + id), change).andExpect(status().isOk()));
    assertThat(updated.get("frequency").asText()).isEqualTo("MONTHLY");
    assertThat(updated.get("format").asText()).isEqualTo("pdf");
    assertThat(body(send(w.t(), null, get(SUBS)))).hasSize(2);

    // Başka kullanıcı: kendi listesi boş, sahibin aboneliği 404; rapor izni yoksa 403.
    String fleet = userWith(w, "rscfilo", Set.of("REPORT_VIEW", "FLEET_VIEW"));
    assertThat(body(send(w.t(), fleet, get(SUBS)).andExpect(status().isOk()))).isEmpty();
    expect(sendJson(w.t(), fleet, put(SUBS + "/" + id), change), 404, "SUBSCRIPTION_NOT_FOUND");
    expect(send(w.t(), fleet, delete(SUBS + "/" + id)), 404, "SUBSCRIPTION_NOT_FOUND");
    expect(
        sendJson(w.t(), fleet, post(SUBS), request("FINANCE_TREASURY", "DAILY")),
        403,
        "REPORT_NOT_ALLOWED");
    String none = userWith(w, "rscyok", Set.of("SHIPMENT_VIEW"));
    send(w.t(), none, get(SUBS)).andExpect(status().isForbidden());

    // LIMITED kullanıcı kapsamı dışındaki şirketi seçemez.
    roleWith(w, "R_RSCLIM", Set.of("FINANCE_VIEW"));
    String limited = limitedUser(w, "rsclim", "R_RSCLIM", List.of(w.b1()));
    Map<String, Object> outOfScope = request("FINANCE_TREASURY", "DAILY");
    outOfScope.put("params", Map.of("companyId", w.companyA()));
    sendJson(w.t(), limited, post(SUBS), outOfScope).andExpect(status().isForbidden());

    send(w.t(), null, delete(SUBS + "/" + id)).andExpect(status().isNoContent());
    assertThat(body(send(w.t(), null, get(SUBS)))).hasSize(1);
  }

  @Test
  void elleTetiklenenIsRaporuEkliGonderirYetkisiDusenPasifOlur() throws Exception {
    World w = world("rsj");
    Map<String, Object> owner = request("FINANCE_TREASURY", "DAILY");
    owner.put("params", Map.of("companyId", w.companyA()));
    String ownerSub = id(sendJson(w.t(), null, post(SUBS), owner));
    String userToken = userWith(w, "rsjfin", Set.of("FINANCE_VIEW", "REPORT_VIEW"));
    Map<String, Object> position = request("FINANCE_POSITION", "DAILY");
    position.put("format", "pdf");
    String userSub = id(sendJson(w.t(), userToken, post(SUBS), position));
    String userEmail = "rsjfin@" + w.t() + ".test";
    // İzin düşer (rolden FINANCE_VIEW alınır).
    update(
        w,
        "delete from %s.role_permission where permission = 'FINANCE_VIEW'"
            + " and role_id = (select id from %s.role where code = 'R_RSJFIN')");

    LocalDateTime now = LocalDateTime.of(TODAY, LocalTime.of(23, 0));
    int sent = inTenant(w, () -> service.sendDue(now));
    assertThat(sent).isEqualTo(1);
    Notice mail =
        SENT_NOTICES.stream()
            .filter(n -> n.email().equals(ownerEmail(w.t())) && n.attachment() != null)
            .filter(n -> n.subject().contains("Hızlı bakiye özeti"))
            .findFirst()
            .orElseThrow();
    assertThat(mail.attachment().fileName()).isEqualTo("rapor-finance-treasury-" + TODAY + ".xlsx");
    assertThat(mail.attachment().content()).isNotEmpty();
    assertThat(
            SENT_NOTICES.stream()
                .filter(n -> n.email().equals(userEmail))
                .anyMatch(n -> n.attachment() != null))
        .isFalse();
    assertThat(
            SENT_NOTICES.stream()
                .filter(n -> n.email().equals(userEmail))
                .anyMatch(n -> n.subject().startsWith("Rapor aboneliğiniz durduruldu")))
        .isTrue();
    JsonNode mine = body(send(w.t(), userToken, get(SUBS)).andExpect(status().isOk()));
    assertThat(mine.get(0).get("id").asText()).isEqualTo(userSub);
    assertThat(mine.get(0).get("active").asBoolean()).isFalse();
    assertThat(mine.get(0).get("deactivatedReason").asText()).isNotBlank();

    // Aynı gün ikinci tetikleme gönderim yapmaz; son gönderim zamanı yanıtta.
    assertThat(inTenant(w, () -> service.sendDue(now))).isZero();
    JsonNode ownerList = body(send(w.t(), null, get(SUBS)));
    assertThat(ownerList.get(0).get("id").asText()).isEqualTo(ownerSub);
    assertThat(ownerList.get(0).get("lastSentAt").isNull()).isFalse();
    // Saati gelmemişse gönderilmez (ertesi gün 06:00, saat 07).
    Map<String, Object> later = request("FINANCE_TREASURY", "DAILY");
    later.put("hour", 7);
    sendJson(w.t(), null, put(SUBS + "/" + ownerSub), later).andExpect(status().isOk());
    assertThat(
            inTenant(
                w, () -> service.sendDue(LocalDateTime.of(TODAY.plusDays(1), LocalTime.of(6, 0)))))
        .isZero();
  }

  // --- yardımcılar

  private static Map<String, Object> request(String report, String frequency) {
    Map<String, Object> body = new HashMap<>();
    body.put("reportKey", report);
    body.put("format", "xlsx");
    body.put("frequency", frequency);
    body.put("hour", 0);
    return body;
  }

  private <T> T inTenant(World w, java.util.function.Supplier<T> call) {
    TenantContext.set(w.t(), w.schema());
    try {
      return call.get();
    } finally {
      TenantContext.clear();
    }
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
