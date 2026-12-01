package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.ThreadStatementCounter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * P7-B3 (7.1, 7.2, 7.5, 7.6): araç ve sürücü dökümü. Başlık rakamları yakıt paylaştırmasıyla
 * (P7-B2) aynı, kronolojik tek liste, tür/gider süzgeci, sayfalama, dorse, araç × sürücü kırılımı,
 * mali maske, yetki ve iş yeri kapsamı.
 */
class VehicleDriverLedgerIT extends DriverAdvanceSupport {

  private static final String FLEET = "/api/v1/fleet";
  private static final LocalDate FROM = TODAY.minusDays(60);

  @Autowired JdbcTemplate jdbc;

  @Test
  void aracDokumuKronolojikBaslikYakitPaylastirmasiyla_AyniRakamlar() throws Exception {
    World w = world("vl-main");
    String vehicle = vehicle(w, "34VL01");
    String a = driverRecord(w.t(), "VL1", w.branch());
    fill(w, vehicle, FROM.plusDays(1), "10000", "50", "1500");
    fill(w, vehicle, FROM.plusDays(5), "11000", "300", "9000");
    leg(w, shipment(w), vehicle, null, a, FROM.plusDays(2), "10000", "11000");
    expense(w, vehicle, a, "MAINTENANCE", FROM.plusDays(6), "500");

    JsonNode ledger = ok(owner(w.t(), ledger(vehicle, null), null));
    JsonNode alloc =
        ok(
            owner(
                w.t(),
                get(FLEET + "/vehicles/" + vehicle + "/fuel-allocation")
                    .param("from", FROM.toString())
                    .param("to", TODAY.toString()),
                null));

    JsonNode summary = ledger.get("summary");
    JsonNode fuel = alloc.get("summary");
    assertThat(summary.get("totalKm").decimalValue())
        .isEqualByComparingTo(fuel.get("totalKm").decimalValue());
    assertThat(summary.get("totalLiters").decimalValue())
        .isEqualByComparingTo(fuel.get("totalLiters").decimalValue());
    assertThat(summary.get("litersPer100Km").decimalValue())
        .isEqualByComparingTo(fuel.get("litersPer100Km").decimalValue());
    assertThat(summary.get("fuelTlPerKm").decimalValue())
        .isEqualByComparingTo(fuel.get("tlPerKm").decimalValue());
    assertThat(summary.get("totalKm").decimalValue()).isEqualByComparingTo("1000");
    assertThat(summary.get("tripCount").asInt()).isEqualTo(1);
    // Gider: iki yakıt (1500 + 9000) + bakım 500; gelir: tek sefer 1000 TL.
    assertThat(summary.get("expenseTl").decimalValue()).isEqualByComparingTo("11000");
    assertThat(summary.get("revenueTl").decimalValue()).isEqualByComparingTo("1000");
    assertThat(summary.get("netProfitTl").decimalValue()).isEqualByComparingTo("-10000");
    assertThat(summary.get("costPerKm").decimalValue()).isEqualByComparingTo("11");

    JsonNode rows = ledger.get("content");
    assertThat(rows).hasSize(4);
    // En yeni önce: bakım, yakıt (+5), sefer (+2), yakıt (+1).
    assertThat(rows.get(0).get("type").asText()).isEqualTo("MAINTENANCE");
    assertThat(rows.get(0).get("expense").asBoolean()).isTrue();
    assertThat(rows.get(1).get("type").asText()).isEqualTo("FUEL");
    assertThat(rows.get(2).get("type").asText()).isEqualTo("TRIP");
    assertThat(rows.get(2).get("expense").asBoolean()).isFalse();
    assertThat(rows.get(2).get("km").decimalValue()).isEqualByComparingTo("1000");
    assertThat(rows.get(2).get("driverName").asText()).isEqualTo("Sürücü VL1");
    assertThat(rows.get(2).get("reference").asText()).isNotBlank();
    assertThat(rows.get(3).get("type").asText()).isEqualTo("FUEL");

    // Yalnız giderler ve tek tür süzgeci; başlık süzgeçten etkilenmez.
    JsonNode only = ok(owner(w.t(), ledger(vehicle, "EXPENSE"), null));
    assertThat(only.get("content")).hasSize(3);
    assertThat(only.get("summary").get("expenseTl").decimalValue()).isEqualByComparingTo("11000");
    JsonNode trips = ok(owner(w.t(), ledger(vehicle, "trip"), null));
    assertThat(trips.get("content")).hasSize(1);
    owner(w.t(), ledger(vehicle, "BILINMEYEN"), null)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("LEDGER_TYPE_INVALID"));

    // Sayfalı.
    JsonNode page =
        ok(owner(w.t(), ledger(vehicle, null).param("size", "3").param("page", "1"), null));
    assertThat(page.get("content")).hasSize(1);
    assertThat(page.get("totalElements").asInt()).isEqualTo(4);
    assertThat(page.get("totalPages").asInt()).isEqualTo(2);

    // Tarih süzgeci: yalnız bakım gününe kadar değil, sonrası.
    JsonNode ranged =
        ok(
            owner(
                w.t(),
                get(FLEET + "/vehicles/" + vehicle + "/ledger")
                    .param("from", FROM.plusDays(6).toString())
                    .param("to", TODAY.toString()),
                null));
    assertThat(ranged.get("content")).hasSize(1);

    owner(
            w.t(),
            get(FLEET + "/vehicles/" + vehicle + "/ledger")
                .param("from", TODAY.toString())
                .param("to", TODAY.minusDays(1).toString()),
            null)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("PERIOD_INVALID"));
  }

  /** D-28: kiracı ayarı (saat dilimi, yuvarlama) satır başına değil, istek başına okunur. */
  @Test
  void aracDokumuKiraciKaydiSorgusuSatirSayisindanBagimsiz() throws Exception {
    World w = world("vl-query");
    String small = vehicle(w, "34VQ01");
    String big = vehicle(w, "34VQ02");
    String a = driverRecord(w.t(), "VQ1", w.branch());
    fill(w, small, FROM.plusDays(1), "10000", "50", "1500");
    for (int i = 0; i < 30; i++) {
      fill(w, big, FROM.plusDays(1L + i), String.valueOf(10000 + i * 100), "50", "1500");
      expense(w, big, a, "MAINTENANCE", FROM.plusDays(1L + i), "100");
    }

    ok(owner(w.t(), ledger(small, null), null)); // ısınma
    ThreadStatementCounter.start();
    ok(owner(w.t(), ledger(small, null).param("size", "100"), null));
    ThreadStatementCounter.Counts one = ThreadStatementCounter.stop();
    ThreadStatementCounter.start();
    JsonNode body = ok(owner(w.t(), ledger(big, null).param("size", "100"), null));
    ThreadStatementCounter.Counts many = ThreadStatementCounter.stop();

    assertThat(body.get("content")).hasSize(60);
    assertThat(many.tenantRows()).as("kiracı kaydı sorgusu").isEqualTo(one.tenantRows());
    assertThat(many.tenantRows()).isLessThanOrEqualTo(2);
  }

  @Test
  void maliIzniOlmayandaTutarVeKarNullKmLitreGorunur() throws Exception {
    World w = world("vl-mask");
    String vehicle = vehicle(w, "34VL02");
    String a = driverRecord(w.t(), "VM1", w.branch());
    fill(w, vehicle, FROM.plusDays(1), "10000", "50", "1500");
    fill(w, vehicle, FROM.plusDays(5), "11000", "300", "9000");
    leg(w, shipment(w), vehicle, null, a, FROM.plusDays(2), "10000", "11000");

    String noFinance = userWith(w.t(), "filo", Set.of("FLEET_VIEW"));
    JsonNode body =
        body(as(w.t(), noFinance, ledger(vehicle, null), null).andExpect(status().isOk()));
    JsonNode summary = body.get("summary");
    assertThat(summary.get("totalLiters").decimalValue()).isEqualByComparingTo("300");
    assertThat(summary.get("totalKm").decimalValue()).isEqualByComparingTo("1000");
    for (String field :
        List.of("fuelTlPerKm", "costPerKm", "revenueTl", "expenseTl", "netProfitTl")) {
      assertThat(summary.get(field).isNull()).as(field).isTrue();
    }
    for (JsonNode row : body.get("content")) {
      assertThat(row.get("amountTl").isNull()).isTrue();
    }
    JsonNode breakdown =
        body(
            as(w.t(), noFinance, get(FLEET + "/vehicles/" + vehicle + "/driver-breakdown"), null)
                .andExpect(status().isOk()));
    assertThat(breakdown.get(0).get("fuelAmountTl").isNull()).isTrue();
    assertThat(breakdown.get(0).get("liters").decimalValue()).isEqualByComparingTo("300");
  }

  @Test
  void dorseSecilinceAyniUcCalisirVeSurucuKirilimiVar() throws Exception {
    World w = world("vl-trl");
    String tractor = vehicle(w, "34VL03");
    String trailer = vehicle(w, "34VT03");
    String a = driverRecord(w.t(), "VT1", w.branch());
    String b = driverRecord(w.t(), "VT2", w.branch());
    fill(w, tractor, FROM.plusDays(1), "10000", "50", "1500");
    fill(w, tractor, FROM.plusDays(5), "11000", "300", "9000");
    leg(w, shipment(w), tractor, trailer, a, FROM.plusDays(2), "10000", "10400");
    leg(w, shipment(w), tractor, trailer, b, FROM.plusDays(3), "10400", "11000");
    expense(w, trailer, a, "TIRE", FROM.plusDays(4), "700");

    JsonNode trailerLedger = ok(owner(w.t(), ledger(trailer, null), null));
    assertThat(trailerLedger.get("summary").get("plate").asText()).isEqualTo("34VT03");
    assertThat(trailerLedger.get("summary").get("tripCount").asInt()).isEqualTo(2);
    List<String> types = new ArrayList<>();
    trailerLedger.get("content").forEach(r -> types.add(r.get("type").asText()));
    assertThat(types).containsExactlyInAnyOrder("TIRE", "TRIP", "TRIP");

    // Araç × sürücü: A 400 km (120 L), B 600 km (180 L).
    JsonNode rows =
        body(
            owner(
                    w.t(),
                    get(FLEET + "/vehicles/" + tractor + "/driver-breakdown")
                        .param("from", FROM.toString())
                        .param("to", TODAY.toString()),
                    null)
                .andExpect(status().isOk()));
    assertThat(rows).hasSize(2);
    Map<String, JsonNode> byName = new HashMap<>();
    rows.forEach(r -> byName.put(r.get("driverName").asText(), r));
    JsonNode rowA = byName.get("Sürücü VT1");
    assertThat(rowA.get("tripCount").asInt()).isEqualTo(1);
    assertThat(rowA.get("km").decimalValue()).isEqualByComparingTo("400");
    assertThat(rowA.get("liters").decimalValue()).isEqualByComparingTo("120");
    assertThat(rowA.get("litersPer100Km").decimalValue()).isEqualByComparingTo("30");
    assertThat(rowA.get("fuelAmountTl").decimalValue()).isEqualByComparingTo("3600");
    assertThat(byName.get("Sürücü VT2").get("liters").decimalValue()).isEqualByComparingTo("180");
  }

  @Test
  void surucuDokumuSeferMasrafAvansPrimVeBaslik() throws Exception {
    World w = world("vl-drv");
    String vehicle = vehicle(w, "34VL04");
    String a = driverRecord(w.t(), "VD1", w.branch());
    fill(w, vehicle, FROM.plusDays(1), "10000", "50", "1500");
    fill(w, vehicle, FROM.plusDays(5), "11000", "300", "9000");
    leg(w, shipment(w), vehicle, null, a, FROM.plusDays(2), "10000", "10400");
    leg(w, shipment(w), vehicle, null, a, FROM.plusDays(3), "10400", "11000");
    bonus(w, a, "BONUS", FROM.plusDays(8), "250");
    bonus(w, a, "PER_DIEM", FROM.plusDays(9), "150");
    bonus(w, a, "SALARY_CASH", FROM.plusDays(10), "9999"); // maaş döküme girmez

    JsonNode ledger = ok(owner(w.t(), driverLedger(a, null), null));
    JsonNode summary = ledger.get("summary");
    assertThat(summary.get("tripCount").asInt()).isEqualTo(2);
    assertThat(summary.get("totalKm").decimalValue()).isEqualByComparingTo("1000");
    assertThat(summary.get("averageKmPerTrip").decimalValue()).isEqualByComparingTo("500");
    assertThat(summary.get("litersPer100Km").decimalValue()).isEqualByComparingTo("30");
    assertThat(summary.get("expenseTl").decimalValue()).isEqualByComparingTo("400");
    assertThat(summary.get("expensePerTripTl").decimalValue()).isEqualByComparingTo("200");
    // Liste ekranındaki ortalama ile aynı rakam (P7-B2).
    JsonNode detail =
        body(owner(w.t(), get(FLEET + "/drivers/" + a), null).andExpect(status().isOk()));
    assertThat(summary.get("litersPer100Km").decimalValue())
        .isEqualByComparingTo(detail.get("fuelLitersPer100Km").decimalValue());

    List<String> types = new ArrayList<>();
    ledger.get("content").forEach(r -> types.add(r.get("type").asText()));
    assertThat(types).containsExactly("PER_DIEM", "BONUS", "TRIP", "TRIP");

    JsonNode bonusOnly = ok(owner(w.t(), driverLedger(a, "BONUS"), null));
    assertThat(bonusOnly.get("content")).hasSize(1);
    assertThat(bonusOnly.get("content").get(0).get("amountTl").decimalValue())
        .isEqualByComparingTo("250");
    JsonNode expenses = ok(owner(w.t(), driverLedger(a, "EXPENSE"), null));
    assertThat(expenses.get("content")).hasSize(2);

    String noFinance = userWith(w.t(), "filo2", Set.of("FLEET_VIEW"));
    JsonNode masked =
        body(as(w.t(), noFinance, driverLedger(a, null), null).andExpect(status().isOk()));
    assertThat(masked.get("summary").get("expenseTl").isNull()).isTrue();
    assertThat(masked.get("summary").get("totalKm").decimalValue()).isEqualByComparingTo("1000");
    assertThat(masked.get("content").get(0).get("amountTl").isNull()).isTrue();
    // Avans, harcırah ve prim personel finansı ya da avans izni ister; yoksa hiç sorgulanmaz.
    List<String> maskedTypes = new ArrayList<>();
    masked.get("content").forEach(r -> maskedTypes.add(r.get("type").asText()));
    assertThat(maskedTypes).containsExactly("TRIP", "TRIP");
    String personnel = userWith(w.t(), "pers2", Set.of("FLEET_VIEW", "FINANCE_EMPLOYEE_VIEW"));
    JsonNode withPersonnel =
        body(as(w.t(), personnel, driverLedger(a, null), null).andExpect(status().isOk()));
    List<String> personnelTypes = new ArrayList<>();
    withPersonnel.get("content").forEach(r -> personnelTypes.add(r.get("type").asText()));
    assertThat(personnelTypes).containsExactly("PER_DIEM", "BONUS", "TRIP", "TRIP");
  }

  @Test
  void yetkiKapsamVeBulunamadi() throws Exception {
    World w = world("vl-sec");
    String other = newBranch(w.t(), "B2");
    String mine = vehicleIn(w, "34VL05", w.branch());
    String foreign = vehicleIn(w, "34VL06", other);
    String myDriver = driverRecord(w.t(), "VS1", w.branch());
    String foreignDriver = driverRecord(w.t(), "VS2", other);

    String noFleet = userWith(w.t(), "yetkisiz", Set.of("BRANCH_VIEW"));
    as(w.t(), noFleet, ledger(mine, null), null).andExpect(status().isForbidden());
    as(w.t(), noFleet, get(FLEET + "/vehicles/" + mine + "/driver-breakdown"), null)
        .andExpect(status().isForbidden());
    as(w.t(), noFleet, driverLedger(myDriver, null), null).andExpect(status().isForbidden());

    owner(w.t(), ledger(UUID.randomUUID().toString(), null), null)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("VEHICLE_NOT_FOUND"));
    owner(w.t(), driverLedger(UUID.randomUUID().toString(), null), null)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("DRIVER_NOT_FOUND"));
    owner(w.t(), driverLedger(myDriver, "XYZ"), null).andExpect(status().isBadRequest());

    JsonNode empty = ok(owner(w.t(), ledger(mine, null), null));
    assertThat(empty.get("content")).isEmpty();
    assertThat(empty.get("summary").get("costPerKm").isNull()).isTrue();
    JsonNode emptyDriver = ok(owner(w.t(), driverLedger(myDriver, null), null));
    assertThat(emptyDriver.get("summary").get("averageKmPerTrip").isNull()).isTrue();
    assertThat(emptyDriver.get("summary").get("expensePerTripTl").isNull()).isTrue();

    String limited = limitedUser(w, "sinirli", w.branch());
    as(w.t(), limited, ledger(mine, null), null).andExpect(status().isOk());
    as(w.t(), limited, driverLedger(myDriver, null), null).andExpect(status().isOk());
    as(w.t(), limited, ledger(foreign, null), null)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("BRANCH_OUT_OF_SCOPE"));
    as(w.t(), limited, get(FLEET + "/vehicles/" + foreign + "/driver-breakdown"), null)
        .andExpect(status().isForbidden());
    as(w.t(), limited, driverLedger(foreignDriver, null), null)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("BRANCH_OUT_OF_SCOPE"));
  }

  @Test
  void surucuDokumuDisaAktarimiEkranlaAyniSatirlariVerir() throws Exception {
    World w = world("vl-exp");
    String vehicle = vehicle(w, "34VL09");
    String a = driverRecord(w.t(), "VE1", w.branch());
    leg(w, shipment(w), vehicle, null, a, FROM.plusDays(2), "10000", "10400");
    bonus(w, a, "BONUS", FROM.plusDays(8), "250");
    bonus(w, a, "PER_DIEM", FROM.plusDays(9), "150");

    JsonNode ledger = ok(owner(w.t(), driverLedger(a, null), null));
    int shown = ledger.get("content").size();
    assertThat(shown).isEqualTo(3);
    assertThat(exportRows(owner(w.t(), driverExport(a, "xlsx"), null))).isEqualTo(shown);
    // Tür süzgeci dosyaya da geçer.
    assertThat(exportRows(owner(w.t(), driverExport(a, "xlsx").param("type", "BONUS"), null)))
        .isEqualTo(1);

    // Avans/harcırah/prim izni yoksa bu satırlar dosyada da yoktur, mali sütun da yoktur.
    String plain = userWith(w.t(), "exp1", Set.of("FLEET_VIEW", "REPORT_VIEW"));
    var masked = as(w.t(), plain, driverExport(a, "xlsx"), null).andExpect(status().isOk());
    try (var book =
        new org.apache.poi.xssf.usermodel.XSSFWorkbook(
            new java.io.ByteArrayInputStream(
                masked.andReturn().getResponse().getContentAsByteArray()))) {
      var sheet = book.getSheetAt(0);
      StringBuilder all = new StringBuilder();
      sheet.forEach(r -> r.forEach(c -> all.append(c.toString()).append('|')));
      assertThat(all.toString()).doesNotContain("PER_DIEM").doesNotContain("BONUS");
      assertThat(all.toString()).doesNotContain("Tutar");
      assertThat(all.toString()).contains("TRIP");
    }

    // Sürücü seçilmeden, bilinmeyen sürücü, izinsiz kullanıcı.
    owner(
            w.t(),
            get("/api/v1/reports/fleet/export")
                .param("report", "DRIVER_LEDGER")
                .param("format", "csv"),
            null)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("DRIVER_REQUIRED"));
    owner(w.t(), driverExport(UUID.randomUUID().toString(), "csv"), null)
        .andExpect(status().isNotFound());
    String noReport = userWith(w.t(), "exp2", Set.of("FLEET_VIEW"));
    as(w.t(), noReport, driverExport(a, "csv"), null).andExpect(status().isForbidden());
  }

  private static MockHttpServletRequestBuilder driverExport(String driver, String format) {
    return get("/api/v1/reports/fleet/export")
        .param("report", "DRIVER_LEDGER")
        .param("format", format)
        .param("driverId", driver)
        .param("from", FROM.toString())
        .param("to", TODAY.toString());
  }

  /** Dosyadaki veri satırı sayısı: başlık bloğu ve sütun başlığı satırı düşülür. */
  private static int exportRows(ResultActions actions) throws Exception {
    byte[] bytes =
        actions.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
    try (var book =
        new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(bytes))) {
      int count = 0;
      for (var row : book.getSheetAt(0)) {
        var first = row.getCell(0);
        String type =
            row.getLastCellNum() > 1 && row.getCell(1) != null ? row.getCell(1).toString() : "";
        if (first != null
            && java.util.Set.of("TRIP", "BONUS", "PER_DIEM", "EXPENSE", "DRIVER_ADVANCE")
                .contains(type)) {
          count++;
        }
      }
      return count;
    }
  }

  // --- yardımcılar

  private JsonNode ok(ResultActions actions) throws Exception {
    return body(actions.andExpect(status().isOk()));
  }

  private static MockHttpServletRequestBuilder ledger(String vehicle, String type) {
    MockHttpServletRequestBuilder request =
        get(FLEET + "/vehicles/" + vehicle + "/ledger")
            .param("from", FROM.toString())
            .param("to", TODAY.toString());
    return type == null ? request : request.param("type", type);
  }

  private static MockHttpServletRequestBuilder driverLedger(String driver, String type) {
    MockHttpServletRequestBuilder request =
        get(FLEET + "/drivers/" + driver + "/ledger")
            .param("from", FROM.toString())
            .param("to", TODAY.toString());
    return type == null ? request : request.param("type", type);
  }

  private String schema(World w) {
    return "tenant_" + w.t().replace('-', '_');
  }

  private void fill(World w, String vehicle, LocalDate date, String km, String liters, String tl) {
    String s = schema(w);
    jdbc.update(
        ("insert into %s.vehicle_expense (id, vehicle_id, kind, expense_date, odometer_km, amount,"
                + " currency, tl_amount, branch_id, company_id, paid_by, liters, partial_fill,"
                + " created_by, created_at, updated_by, updated_at, deleted)"
                + " values (?, ?, 'FUEL', ?, ?, ?, 'TRY', ?, ?,"
                + " (select company_id from %s.branch where id = ?), 'UTTS', ?, false,"
                + " 'test', now(), 'test', now(), false)")
            .formatted(s, s),
        UUID.randomUUID(),
        UUID.fromString(vehicle),
        date,
        new BigDecimal(km),
        new BigDecimal(tl),
        new BigDecimal(tl),
        UUID.fromString(w.branch()),
        UUID.fromString(w.branch()),
        new BigDecimal(liters));
  }

  private void expense(
      World w, String vehicle, String driver, String kind, LocalDate date, String tl) {
    String s = schema(w);
    jdbc.update(
        ("insert into %s.vehicle_expense (id, vehicle_id, kind, expense_date, amount, currency,"
                + " tl_amount, branch_id, company_id, paid_by, driver_id, created_by, created_at, updated_by,"
                + " updated_at, deleted)"
                + " values (?, ?, ?, ?, ?, 'TRY', ?, ?,"
                + " (select company_id from %s.branch where id = ?), 'DRIVER', ?,"
                + " 'test', now(), 'test', now(), false)")
            .formatted(s, s),
        UUID.randomUUID(),
        UUID.fromString(vehicle),
        kind,
        date,
        new BigDecimal(tl),
        new BigDecimal(tl),
        UUID.fromString(w.branch()),
        UUID.fromString(w.branch()),
        UUID.fromString(driver));
  }

  private void bonus(World w, String driver, String kind, LocalDate date, String amount) {
    String s = schema(w);
    jdbc.update(
        ("insert into %s.driver_payment (id, driver_id, company_id, branch_id, kind, amount,"
                + " currency, payment_date, status, created_by, created_at, updated_by,"
                + " updated_at, deleted)"
                + " values (?, ?, (select company_id from %s.branch where id = ?), ?, ?, ?, 'TRY',"
                + " ?, 'POSTED', 'test', now(), 'test', now(), false)")
            .formatted(s, s),
        UUID.randomUUID(),
        UUID.fromString(driver),
        UUID.fromString(w.branch()),
        UUID.fromString(w.branch()),
        kind,
        new BigDecimal(amount),
        date);
  }

  /** Yeni sefer; dönen değer ilk etabın kimliği. */
  private String shipment(World w) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", w.customer());
    body.put("branchId", w.branch());
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", at(FROM).toString());
    body.put("plannedDelivery", at(FROM.plusDays(1)).toString());
    body.put("currency", "TRY");
    body.put("manualNet", "1000");
    body.put("cargo", List.of(Map.of("description", "Yük", "weightKg", "1000")));
    JsonNode shipment =
        body(
            owner(w.t(), post("/api/v1/shipment/shipments"), body).andExpect(status().isCreated()));
    return shipment.get("legs").get(0).get("id").asText();
  }

  private void leg(
      World w,
      String legId,
      String vehicle,
      String trailer,
      String driver,
      LocalDate day,
      String start,
      String end) {
    jdbc.update(
        ("update %s.shipment_leg set vehicle_id = ?, trailer_id = ?, driver_id = ?,"
                + " planned_start = ?, planned_end = ?, start_odometer = ?, end_odometer = ?"
                + " where id = ?")
            .formatted(schema(w)),
        UUID.fromString(vehicle),
        trailer == null ? null : UUID.fromString(trailer),
        UUID.fromString(driver),
        Timestamp.from(at(day)),
        Timestamp.from(at(day.plusDays(1))),
        new BigDecimal(start),
        new BigDecimal(end),
        UUID.fromString(legId));
  }

  private String vehicleIn(World w, String plate, String branch) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", "TRUCK");
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    body.put("branchId", branch);
    return id(owner(w.t(), post(FLEET + "/vehicles"), body));
  }

  private String limitedUser(World w, String name, String branch) throws Exception {
    String token = userWith(w.t(), name, Set.of("FLEET_VIEW", "BRANCH_VIEW"));
    String email = name + "@" + w.t() + ".test";
    String userId = null;
    for (JsonNode u :
        body(owner(w.t(), get("/api/v1/identity/users").param("size", "100"), null))
            .get("content")) {
      if (email.equals(u.get("email").asText())) {
        userId = u.get("id").asText();
      }
    }
    Map<String, Object> scope = new HashMap<>();
    scope.put("scope", "LIMITED");
    scope.put("branchIds", List.of(branch));
    scope.put("defaultBranchId", branch);
    owner(w.t(), put("/api/v1/identity/users/" + userId + "/branch-scope"), scope)
        .andExpect(status().isOk());
    return token;
  }

  private static Instant at(LocalDate day) {
    return day.atTime(8, 0).atZone(TENANT_ZONE).toInstant();
  }
}
