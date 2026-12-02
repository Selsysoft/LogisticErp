package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * K9 (Paket 17) 9.10 aylık puantaj: seferde olunan günler sefer etabından, izinli günler onaylı
 * izin talebinden otomatik; elle değişiklik otomatiği ezer, kaldırılınca otomatiğe döner ve sürücü
 * kartı günlüğüne iz yazar. Ay toplamları ve Excel dökümü; iş yeri kapsamı sunucuda.
 */
class TimesheetIT extends PersonnelFinanceSupport {

  private static final String TIMESHEET = PERSONNEL + "/timesheet";
  private static final YearMonth MONTH = YearMonth.from(TODAY);

  @Test
  void seferVeIzinGunleriOtomatikElleDegisiklikIzliToplamlarVeDokum() throws Exception {
    World w = world("pnt1");
    String driver = driverRecord(w.t(), "PA", w.branch());
    trip(
        w,
        driver,
        "34 PNT 01",
        MONTH.atDay(5).atTime(12, 0).toInstant(ZoneOffset.UTC),
        MONTH.atDay(6).atTime(12, 0).toInstant(ZoneOffset.UTC));
    leave(w, driver, "PAID", MONTH.atDay(10), MONTH.atDay(10));

    JsonNode row = row(w, driver);
    assertThat(code(row, 5)).isEqualTo("ON_TRIP");
    assertThat(code(row, 6)).isEqualTo("ON_TRIP");
    assertThat(code(row, 10)).isEqualTo("PAID_LEAVE");
    assertThat(code(row, 3)).isNull();
    assertThat(row.get("totals").get("ON_TRIP").asInt()).isEqualTo(2);
    assertThat(row.get("totals").get("PAID_LEAVE").asInt()).isEqualTo(1);
    assertThat(row.get("days")).hasSize(MONTH.lengthOfMonth());

    // Yetki ve doğrulama.
    String viewer = userWith(w.t(), "pgoren", Set.of("PERSONNEL_VIEW"));
    String stranger = userWith(w.t(), "yabanci", Set.of("CRM_VIEW"));
    as(w.t(), stranger, get(TIMESHEET).param("month", MONTH.toString()), null)
        .andExpect(status().isForbidden());
    as(w.t(), viewer, put(cell(driver, 3)), Map.of("code", "SICK"))
        .andExpect(status().isForbidden());
    owner(w.t(), put(cell(driver, 3)), Map.of("code", "NOPE")).andExpect(status().isBadRequest());
    owner(w.t(), get(TIMESHEET).param("month", "2026-13"), null)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("PERIOD_INVALID"));

    owner(
            w.t(),
            put(TIMESHEET + "/" + java.util.UUID.randomUUID() + "/" + MONTH.atDay(3)),
            Map.of("code", "SICK"))
        .andExpect(status().isNotFound());

    // Elle giriş ve otomatiği ezme.
    owner(w.t(), put(cell(driver, 3)), Map.of("code", "SICK", "note", "Rapor"))
        .andExpect(status().isOk());
    owner(w.t(), put(cell(driver, 5)), Map.of("code", "WORKED")).andExpect(status().isOk());
    JsonNode edited = row(w, driver);
    assertThat(code(edited, 3)).isEqualTo("SICK");
    assertThat(day(edited, 3).get("manual").asBoolean()).isTrue();
    assertThat(day(edited, 3).get("note").asText()).isEqualTo("Rapor");
    assertThat(code(edited, 5)).isEqualTo("WORKED");
    assertThat(day(edited, 5).get("autoCode").asText()).isEqualTo("ON_TRIP");
    assertThat(edited.get("totals").get("ON_TRIP").asInt()).isEqualTo(1);
    assertThat(edited.get("totals").get("SICK").asInt()).isEqualTo(1);

    // Kaldırınca otomatiğe döner; değişiklik izi sürücü kartı günlüğünde.
    owner(w.t(), delete(cell(driver, 5)), null).andExpect(status().isNoContent());
    assertThat(code(row(w, driver), 5)).isEqualTo("ON_TRIP");
    JsonNode log = body(owner(w.t(), get("/api/v1/fleet/drivers/" + driver + "/change-log"), null));
    List<String> fields = new ArrayList<>();
    log.forEach(n -> fields.add(n.get("field").asText()));
    assertThat(fields).contains("timesheet:" + MONTH.atDay(3), "timesheet:" + MONTH.atDay(5));

    // Arama süzgeci ve Excel dökümü.
    JsonNode none =
        body(
            owner(
                    w.t(),
                    get(TIMESHEET).param("month", MONTH.toString()).param("search", "zzz"),
                    null)
                .andExpect(status().isOk()));
    assertThat(none.get("rows")).isEmpty();
    as(
            w.t(),
            viewer,
            get(TIMESHEET + "/export").param("month", MONTH.toString()).param("format", "xlsx"),
            null)
        .andExpect(status().isOk())
        .andExpect(
            header()
                .string("Content-Disposition", org.hamcrest.Matchers.containsString("puantaj")));
    owner(
            w.t(),
            get(TIMESHEET + "/export").param("month", MONTH.toString()).param("format", "doc"),
            null)
        .andExpect(status().isBadRequest());
  }

  @Test
  void sinirliKullaniciYalnizKendiIsYerininSurucusunuGorurVeDegistirir() throws Exception {
    World w = world("pnt2");
    String own = driverRecord(w.t(), "OW", w.branch());
    String other = newBranch(w.t(), "B2");
    String foreign = driverRecord(w.t(), "FR", other);
    String limited = limitedUser(w, "sinirli", Set.of("PERSONNEL_VIEW", "PERSONNEL_EDIT"));

    JsonNode sheet =
        body(
            as(w.t(), limited, get(TIMESHEET).param("month", MONTH.toString()), null)
                .andExpect(status().isOk()));
    List<String> ids = new ArrayList<>();
    sheet.get("rows").forEach(r -> ids.add(r.get("driverId").asText()));
    assertThat(ids).contains(own).doesNotContain(foreign);
    as(w.t(), limited, put(cell(foreign, 2)), Map.of("code", "ABSENT"))
        .andExpect(status().isForbidden());
    as(w.t(), limited, put(cell(own, 2)), Map.of("code", "ABSENT")).andExpect(status().isOk());

    // Sahip iş yeri süzgeciyle daraltır.
    JsonNode filtered =
        body(
            owner(
                    w.t(),
                    get(TIMESHEET).param("month", MONTH.toString()).param("branchId", other),
                    null)
                .andExpect(status().isOk()));
    assertThat(filtered.get("rows")).hasSize(1);
    assertThat(filtered.get("rows").get(0).get("driverId").asText()).isEqualTo(foreign);
  }

  // --- yardımcılar

  private static String cell(String driver, int day) {
    return TIMESHEET + "/" + driver + "/" + MONTH.atDay(day);
  }

  private JsonNode row(World w, String driver) throws Exception {
    JsonNode sheet =
        body(
            owner(w.t(), get(TIMESHEET).param("month", MONTH.toString()), null)
                .andExpect(status().isOk()));
    for (JsonNode r : sheet.get("rows")) {
      if (driver.equals(r.get("driverId").asText())) {
        return r;
      }
    }
    throw new IllegalStateException("satır yok: " + driver);
  }

  private static JsonNode day(JsonNode row, int day) {
    return row.get("days").get(day - 1);
  }

  private static String code(JsonNode row, int day) {
    JsonNode code = day(row, day).get("code");
    return code == null || code.isNull() ? null : code.asText();
  }
}
