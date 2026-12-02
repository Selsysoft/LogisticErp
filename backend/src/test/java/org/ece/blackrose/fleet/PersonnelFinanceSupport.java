package org.ece.blackrose.fleet;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** K9 (Paket 17) testlerinin ortak yardımcıları: personel kartı, maaş tanımı, avans, izin. */
abstract class PersonnelFinanceSupport extends DriverAdvanceSupport {

  static final String PERSONNEL = "/api/v1/personnel";
  static final String PAYROLL = PERSONNEL + "/payroll";

  @Autowired JdbcTemplate jdbc;
  @Autowired TenantRepository tenants;

  /** Sürücünün personel kartı (yoksa "sürücülerden aç" ile açılır). */
  String cardOfDriver(World w, String driverId) throws Exception {
    owner(w.t(), post(PERSONNEL + "/from-drivers"), null).andExpect(status().isOk());
    for (JsonNode row :
        body(owner(w.t(), get(PERSONNEL).param("size", "100"), null).andExpect(status().isOk()))
            .get("content")) {
      if (driverId.equals(row.path("driverId").asText())) {
        return row.get("id").asText();
      }
    }
    throw new IllegalStateException("kart yok: " + driverId);
  }

  void define(World w, String card, String official, String cash, YearMonth from) throws Exception {
    owner(
            w.t(),
            put(PERSONNEL + "/" + card + "/salary-definition"),
            Map.of("officialNet", official, "cashNet", cash, "validFrom", from.atDay(1).toString()))
        .andExpect(status().isOk());
  }

  /** Ofisten doğrudan ödenmiş avans; dönen değer avans talebinin kimliği. */
  String advance(World w, String driver, String amount) throws Exception {
    return body(owner(
                w.t(),
                post("/api/v1/fleet/drivers/" + driver + "/advances"),
                Map.of(
                    "branchId",
                    w.branch(),
                    "fundAccountId",
                    w.cash(),
                    "money",
                    money(amount),
                    "date",
                    TODAY.toString()))
            .andExpect(status().isCreated()))
        .get("requestId")
        .asText();
  }

  void leave(World w, String driver, String type, LocalDate from, LocalDate to) {
    String s = schema(w);
    jdbc.update(
        ("insert into \"%s\".driver_leave_request (id, driver_id, company_id, branch_id,"
                + " leave_type, start_date, end_date, channel, status, requested_at, created_by,"
                + " created_at, updated_by, updated_at, deleted)"
                + " select ?, d.id, b.company_id, d.branch_id, ?, ?, ?, 'OFFICE', 'APPROVED', now(),"
                + " 'test', now(), 'test', now(), false"
                + " from \"%s\".driver d join \"%s\".branch b on b.id = d.branch_id where d.id = ?")
            .formatted(s, s, s),
        UUID.randomUUID(),
        type,
        from,
        to,
        UUID.fromString(driver));
  }

  /** Carinin silinmemiş defter satırları: "KAYNAK:YÖN:TUTAR". */
  List<String> ledger(World w, String account) {
    return jdbc.query(
        ("select source_type, direction, amount from \"%s\".account_transaction"
                + " where account_id = ?::uuid and deleted = false")
            .formatted(schema(w)),
        (rs, i) ->
            rs.getString(1)
                + ":"
                + rs.getString(2)
                + ":"
                + rs.getBigDecimal(3).stripTrailingZeros().toPlainString(),
        account);
  }

  String accountOf(World w, String driver) throws Exception {
    return body(owner(w.t(), get("/api/v1/fleet/drivers/" + driver), null))
        .get("accountId")
        .asText();
  }

  /** Yalnız verilen iş yerinde, verilen izinlerle (LIMITED) kullanıcı. */
  String limitedUser(World w, String name, Set<String> permissions) throws Exception {
    userWith(w.t(), name, permissions);
    String userId = null;
    for (JsonNode u :
        body(owner(w.t(), get("/api/v1/identity/users").param("size", "100"), null))
            .get("content")) {
      if (u.get("email").asText().startsWith(name + "@")) {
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
    return login(w.t(), name + "@" + w.t() + ".test", PASSWORD, null).get("accessToken").asText();
  }

  String schema(World w) {
    return tenants.findByCode(w.t()).orElseThrow().getSchemaName();
  }
}
