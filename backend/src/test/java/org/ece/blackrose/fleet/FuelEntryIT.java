package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/**
 * P7-B1 (7.21, 7.22, 7.23, 2.2): yakıt istasyonu kartı, yakıt ekstresi (tek işlemde araç giderleri
 * + istasyon carisinde tek toplam), çift satır 409, kısmi dolumlu tüketim, gider km'sinin km
 * geçmişine düşmesi, aynı gün iki etabın sayaç sırası, sürücü nakit / UTTS ödemesi, yetki ve
 * LIMITED kapsam.
 */
class FuelEntryIT extends DriverAdvanceSupport {

  private static final String FLEET = "/api/v1/fleet";
  private static final LocalDate FROM = TODAY.minusDays(30);

  @Test
  void ekstre20SatirTekIslemde20GiderVeIstasyonCarisindeTekToplam() throws Exception {
    World w = world("fuel-st");
    String account = supplier(w, "IST1");
    String station = station(w, "Shell Gebze", account);
    List<String> plates = List.of("34FS01", "34FS02", "34FS03", "34FS04");
    Map<String, String> vehicles = new HashMap<>();
    for (String plate : plates) {
      vehicles.put(plate, plainVehicle(w, plate, w.branch(), null));
    }
    // Depo kapasitesi 100 L olan araç: 150 L'lik satır uyarı verir, engellemez.
    String tanked = plainVehicle(w, "34FS05", w.branch(), "100");
    List<Map<String, Object>> lines = new ArrayList<>();
    BigDecimal total = BigDecimal.ZERO;
    for (int i = 0; i < 20; i++) {
      String plate = i == 19 ? "34 fs 05" : plates.get(i % 4).toLowerCase();
      String amount = String.valueOf(1000 + i);
      total = total.add(new BigDecimal(amount));
      Map<String, Object> line = line(plate, FROM.plusDays(1 + i), i == 19 ? "150" : "40", amount);
      line.put("odometerKm", String.valueOf(10000 + i * 500));
      line.put("receiptNo", "F-" + i);
      lines.add(line);
    }
    Map<String, Object> body = statement(w, station, lines);

    // Bulunamayan plaka: önizleme satır hatası, kayıt 422 ve hiçbir şey yazılmaz.
    List<Map<String, Object>> withUnknown = new ArrayList<>(lines);
    withUnknown.add(line("06XX999", TODAY, "10", "100"));
    Map<String, Object> bad = statement(w, station, withUnknown);
    JsonNode preview =
        body(
            owner(w.t(), post(FLEET + "/fuel-statements/preview"), bad).andExpect(status().isOk()));
    assertThat(preview.get("valid").asBoolean()).isFalse();
    assertThat(preview.get("lines")).hasSize(21);
    assertThat(preview.get("lines").get(20).get("error").asText()).contains("06XX999");
    assertThat(preview.get("lines").get(0).get("vehicleId").asText())
        .isEqualTo(vehicles.get("34FS01"));
    assertThat(preview.get("lines").get(19).get("warnings").get(0).asText()).contains("depo");
    expect(owner(w.t(), post(FLEET + "/fuel-statements"), bad), 422, "FUEL_STATEMENT_INVALID");
    assertThat(balance(w, account)).isEqualByComparingTo("0");

    JsonNode saved =
        body(owner(w.t(), post(FLEET + "/fuel-statements"), body).andExpect(status().isCreated()));
    assertThat(saved.get("lineCount").asInt()).isEqualTo(20);
    assertThat(saved.get("expenseIds")).hasSize(20);
    assertThat(saved.get("totalAmount").decimalValue()).isEqualByComparingTo(total);
    assertThat(saved.get("warnings").toString()).contains("depo");
    assertThat(balance(w, account)).isEqualByComparingTo(total.negate());
    assertThat(statementRows(w, account)).isEqualTo(1);

    JsonNode list =
        body(
            owner(
                w.t(), get(FLEET + "/expenses").param("vehicleId", vehicles.get("34FS01")), null));
    assertThat(list.get("totalElements").asInt()).isEqualTo(5);
    JsonNode first = list.get("content").get(0);
    assertThat(first.get("fuelStatementId").asText()).isEqualTo(saved.get("id").asText());
    assertThat(first.get("fuelStationId").asText()).isEqualTo(station);
    assertThat(first.get("supplierAccountId").asText()).isEqualTo(account);
    // Satır km'si km geçmişine EXPENSE kaynağıyla düşer.
    assertThat(readings(w, tanked).get(0).get("source").asText()).isEqualTo("EXPENSE");

    // Ekstre satırı tek başına ters çevrilemez (istasyon carisinde tek toplam vardır).
    expect(
        owner(
            w.t(),
            post(FLEET + "/expenses/" + saved.get("expenseIds").get(0).asText() + "/reverse"),
            Map.of("date", TODAY.toString())),
        422,
        "FUEL_STATEMENT_LINE");

    // Ekstre listesi (istasyona göre) ve ekstre iptali: istasyon carisi ters kayıtla sıfırlanır,
    // satır giderleri ve km kayıtları düşer; aynı ekstre yeniden girilebilir.
    String statementId = saved.get("id").asText();
    JsonNode statements =
        body(owner(w.t(), get(FLEET + "/fuel-statements").param("stationId", station), null));
    assertThat(statements.get("totalElements").asInt()).isEqualTo(1);
    JsonNode row = statements.get("content").get(0);
    assertThat(row.get("id").asText()).isEqualTo(statementId);
    assertThat(row.get("lineCount").asInt()).isEqualTo(20);
    assertThat(row.get("stationName").asText()).isEqualTo("Shell Gebze");
    assertThat(row.get("totalAmount").decimalValue()).isEqualByComparingTo(total);
    owner(
            w.t(),
            post(FLEET + "/fuel-statements/" + statementId + "/reverse"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isNoContent());
    assertThat(balance(w, account)).isEqualByComparingTo("0");
    assertThat(
            body(owner(
                    w.t(),
                    get(FLEET + "/expenses").param("vehicleId", vehicles.get("34FS01")),
                    null))
                .get("totalElements")
                .asInt())
        .isZero();
    assertThat(readings(w, tanked).findValuesAsText("source")).doesNotContain("EXPENSE");
    assertThat(
            body(owner(w.t(), get(FLEET + "/fuel-statements").param("stationId", station), null))
                .get("totalElements")
                .asInt())
        .isZero();
    expect(
        owner(
            w.t(),
            post(FLEET + "/fuel-statements/" + statementId + "/reverse"),
            Map.of("date", TODAY.toString())),
        404,
        "FUEL_STATEMENT_NOT_FOUND");
    owner(w.t(), post(FLEET + "/fuel-statements"), body).andExpect(status().isCreated());
    assertThat(balance(w, account)).isEqualByComparingTo(total.negate());
  }

  @Test
  void tekilVeresiyeIleAyniGunEkstreSatiriOlasiMukerrerUyarisiVerir() throws Exception {
    World w = world("fuel-dup2");
    String account = supplier(w, "IST6");
    String station = station(w, "BP Tuzla", account);
    String vehicle = plainVehicle(w, "34FW01", w.branch(), null);
    plainVehicle(w, "34FW02", w.branch(), null);
    Map<String, Object> single = fuelBody(w, TODAY.minusDays(3), "5000", "40", "2000");
    single.put("fuelStationId", station);
    owner(w.t(), post(FLEET + "/vehicles/" + vehicle + "/expenses"), single)
        .andExpect(status().isCreated());

    JsonNode preview =
        body(
            owner(
                    w.t(),
                    post(FLEET + "/fuel-statements/preview"),
                    statement(
                        w,
                        station,
                        List.of(
                            line("34FW01", TODAY.minusDays(3), "40.5", "2010"),
                            line("34FW02", TODAY.minusDays(3), "40", "2000"))))
                .andExpect(status().isOk()));
    assertThat(preview.get("valid").asBoolean()).isTrue();
    assertThat(preview.get("lines").get(0).get("warnings").toString()).contains("mükerrer");
    // Km'siz satır tüketim ve paylaştırmaya girmez: uyarılır.
    String second = preview.get("lines").get(1).get("warnings").toString();
    assertThat(second).contains("Km girilmedi").doesNotContain("mükerrer");
  }

  @Test
  void ayniSatirIkinciKezGirilemez409() throws Exception {
    World w = world("fuel-dup");
    String station = station(w, "Opet Kartal", supplier(w, "IST2"));
    plainVehicle(w, "34FD01", w.branch(), null);
    Map<String, Object> one = line("34FD01", TODAY.minusDays(2), "50", "2500");
    one.put("receiptNo", "R-1");
    owner(w.t(), post(FLEET + "/fuel-statements"), statement(w, station, List.of(one)))
        .andExpect(status().isCreated());

    // Aynı satır (istasyon + plaka + tarih + litre + tutar).
    Map<String, Object> same = line("34FD01", TODAY.minusDays(2), "50", "2500");
    expect(
        owner(w.t(), post(FLEET + "/fuel-statements"), statement(w, station, List.of(same))),
        409,
        "FUEL_STATEMENT_DUPLICATE_LINE");
    // Aynı fiş no, başka satır.
    Map<String, Object> sameReceipt = line("34FD01", TODAY.minusDays(1), "30", "1500");
    sameReceipt.put("receiptNo", " r-1 ");
    expect(
        owner(w.t(), post(FLEET + "/fuel-statements"), statement(w, station, List.of(sameReceipt))),
        409,
        "FUEL_STATEMENT_DUPLICATE_LINE");
    // Aynı istekte iki kez.
    Map<String, Object> twice = line("34FD01", TODAY, "20", "1000");
    JsonNode preview =
        body(
            owner(
                    w.t(),
                    post(FLEET + "/fuel-statements/preview"),
                    statement(w, station, List.of(twice, new HashMap<>(twice))))
                .andExpect(status().isOk()));
    assertThat(preview.get("lines").get(1).get("duplicate").asBoolean()).isTrue();
    assertThat(preview.get("lines").get(0).get("duplicate").asBoolean()).isFalse();
    expect(
        owner(
            w.t(),
            post(FLEET + "/fuel-statements"),
            statement(w, station, List.of(twice, new HashMap<>(twice)))),
        409,
        "FUEL_STATEMENT_DUPLICATE_LINE");

    // Dönem dışı tarih ve ters dönem 422; boş satır listesi 400.
    Map<String, Object> outside = line("34FD01", TODAY.minusDays(60), "20", "1000");
    expect(
        owner(w.t(), post(FLEET + "/fuel-statements"), statement(w, station, List.of(outside))),
        422,
        "FUEL_STATEMENT_INVALID");
    Map<String, Object> reversed = statement(w, station, List.of(twice));
    reversed.put("periodFrom", TODAY.toString());
    reversed.put("periodTo", TODAY.minusDays(1).toString());
    expect(owner(w.t(), post(FLEET + "/fuel-statements"), reversed), 422, "PERIOD_INVALID");
    owner(w.t(), post(FLEET + "/fuel-statements"), statement(w, station, List.of()))
        .andExpect(status().isBadRequest());

    // Carisi olmayan istasyon ekstre alamaz.
    String noAccount = station(w, "Petrol Ofisi", null);
    expect(
        owner(w.t(), post(FLEET + "/fuel-statements"), statement(w, noAccount, List.of(twice))),
        422,
        "FUEL_STATION_ACCOUNT_MISSING");
  }

  @Test
  void kismiDolumBirSonrakiTamDolumaKadarBirlesirEsikAyardan() throws Exception {
    World w = world("fuel-cons");
    String vehicle = plainVehicle(w, "34FC01", w.branch(), "600");
    String url = FLEET + "/vehicles/" + vehicle + "/expenses";
    fuel(w, url, TODAY.minusDays(10), "1000", "50", false);
    fuel(w, url, TODAY.minusDays(8), "1300", "40", true);
    fuel(w, url, TODAY.minusDays(6), "1600", "50", false);
    fuel(w, url, TODAY.minusDays(4), "2000", "80", false);

    JsonNode cons =
        body(owner(w.t(), get(FLEET + "/vehicles/" + vehicle + "/fuel-consumption"), null));
    JsonNode rows = cons.get("rows");
    assertThat(rows.get(1).get("partialFill").asBoolean()).isTrue();
    assertThat(rows.get(1).get("litersPer100Km").isNull()).isTrue();
    // Kısmi dolum (40 L) sonraki tam doluma eklenir: (40 + 50) / 600 km = 15.
    assertThat(rows.get(2).get("distanceKm").decimalValue()).isEqualByComparingTo("600");
    assertThat(rows.get(2).get("litersPer100Km").decimalValue()).isEqualByComparingTo("15");
    assertThat(rows.get(3).get("litersPer100Km").decimalValue()).isEqualByComparingTo("20");
    // Ortalama (90 + 80) / 1000 = 17; %25 eşikte (21,25) 20 anomali değil.
    assertThat(cons.get("averageLitersPer100Km").decimalValue()).isEqualByComparingTo("17");
    assertThat(rows.get(3).get("anomaly").asBoolean()).isFalse();

    JsonNode settings = body(owner(w.t(), get(FLEET + "/settings"), null));
    assertThat(settings.get("fuelAnomalyPct").decimalValue()).isEqualByComparingTo("25");
    owner(w.t(), put(FLEET + "/settings"), Map.of("reminderDays", 30, "fuelAnomalyPct", "10"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fuelAnomalyPct").value(10));
    cons = body(owner(w.t(), get(FLEET + "/vehicles/" + vehicle + "/fuel-consumption"), null));
    assertThat(cons.get("rows").get(3).get("anomaly").asBoolean()).isTrue();
    owner(w.t(), put(FLEET + "/settings"), Map.of("reminderDays", 30, "fuelAnomalyPct", "0"))
        .andExpect(status().isBadRequest());

    // Depo kapasitesi araç kartında; aşan giriş uyarı verir, kaydedilir.
    JsonNode card = body(owner(w.t(), get(FLEET + "/vehicles/" + vehicle), null));
    assertThat(card.get("tankCapacityLiters").decimalValue()).isEqualByComparingTo("600");
    JsonNode over = fuel(w, url, TODAY.minusDays(2), "2500", "700", false);
    assertThat(over.get("warnings").get(0).asText()).contains("depo");
  }

  @Test
  void giderKmGecmisindeGeriyeGidenKmUyariVerir() throws Exception {
    World w = world("fuel-km");
    String vehicle = plainVehicle(w, "34FK01", w.branch(), null);
    String url = FLEET + "/vehicles/" + vehicle + "/expenses";
    JsonNode first = fuel(w, url, TODAY.minusDays(1), "5000", "40", false);
    assertThat(first.get("warnings")).isEmpty();
    JsonNode history = readings(w, vehicle);
    assertThat(history).hasSize(1);
    assertThat(history.get(0).get("source").asText()).isEqualTo("EXPENSE");
    assertThat(history.get(0).get("odometerKm").decimalValue()).isEqualByComparingTo("5000");

    // Geriye giden km: kayıt yapılır, uyarı döner, km geçmişine yazılmaz.
    JsonNode back = fuel(w, url, TODAY, "4000", "40", false);
    assertThat(back.get("warnings").get(0).asText()).contains("km");
    assertThat(readings(w, vehicle)).hasSize(1);

    // Gider ters çevrilince km kaydı da düşer.
    owner(
            w.t(),
            post(FLEET + "/expenses/" + first.get("id").asText() + "/reverse"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isNoContent());
    assertThat(readings(w, vehicle)).isEmpty();
  }

  @Test
  void ayniGunIkiEtabinSayacSirasiEtapSaatineGore() throws Exception {
    World w = world("fuel-leg");
    Drv d = linkedDriver(w, "S1");
    String vehicle = vehicle(w, "34FL01");
    LocalDate day = TODAY.plusDays(3);
    String early = legOf(tripWith(w, vehicle, d.id(), at(day, 8), at(day, 10)));
    String late = legOf(tripWith(w, vehicle, d.id(), at(day, 12), at(day, 14)));
    // Önce öğleden sonraki etap, sonra sabahki (daha düşük sayaç) girilir.
    owner(
            w.t(),
            put(FLEET + "/legs/" + late + "/odometer"),
            Map.of("startOdometer", "1200", "endOdometer", "1400"))
        .andExpect(status().isOk());
    owner(
            w.t(),
            put(FLEET + "/legs/" + early + "/odometer"),
            Map.of("startOdometer", "1000", "endOdometer", "1200"))
        .andExpect(status().isOk());
    // Sabahki etabın bitişi öğleden sonraki etabın başlangıcını geçemez.
    expect(
        owner(
            w.t(),
            put(FLEET + "/legs/" + early + "/odometer"),
            Map.of("startOdometer", "1000", "endOdometer", "1300")),
        422,
        "ODOMETER_BACKWARDS");
  }

  @Test
  void surucuNakitOdemesiSurucuCarisineUttsYalnizTuketim() throws Exception {
    World w = world("fuel-pay");
    Drv d = linkedDriver(w, "S1");
    String account = supplier(w, "IST3");
    String station = station(w, "BP Tuzla", account);
    String vehicle = plainVehicle(w, "34FP01", w.branch(), null);
    String url = FLEET + "/vehicles/" + vehicle + "/expenses";

    Map<String, Object> cash = fuelBody(w, TODAY, "1000", "40", "2000");
    cash.put("paidBy", "DRIVER");
    cash.put("driverId", d.id());
    cash.put("fuelStationId", station);
    JsonNode paid = body(owner(w.t(), post(url), cash).andExpect(status().isCreated()));
    assertThat(paid.get("station").asText()).isEqualTo("BP Tuzla");
    // DA-20b P5b: ülke girilmezse istasyon kartının ülkesi (varsayılan TR).
    assertThat(paid.get("country").asText()).isEqualTo("TR");
    assertThat(balance(w, d.accountId())).isEqualByComparingTo("-2000");
    assertThat(balance(w, account)).isEqualByComparingTo("0");

    // Veresiye: istasyon seçilince istasyon carisine borç.
    Map<String, Object> credit = fuelBody(w, TODAY, "1100", "30", "1500");
    credit.put("paidBy", "SUPPLIER");
    credit.put("fuelStationId", station);
    credit.put("country", "de");
    JsonNode onCredit = body(owner(w.t(), post(url), credit).andExpect(status().isCreated()));
    assertThat(onCredit.get("country").asText()).isEqualTo("DE");
    assertThat(onCredit.get("supplierAccountId").asText()).isEqualTo(account);
    assertThat(balance(w, account)).isEqualByComparingTo("-1500");

    // UTTS: yalnız tüketim; cari ve kasa hareketi yok.
    Map<String, Object> utts = fuelBody(w, TODAY, "1200", "30", "1400");
    utts.put("paidBy", "UTTS");
    JsonNode u = body(owner(w.t(), post(url), utts).andExpect(status().isCreated()));
    assertThat(u.get("paidBy").asText()).isEqualTo("UTTS");
    assertThat(u.path("country").asText(null)).isNull();
    assertThat(balance(w, account)).isEqualByComparingTo("-1500");
    assertThat(balance(w, d.accountId())).isEqualByComparingTo("-2000");
    Map<String, Object> uttsToll = fuelBody(w, TODAY, null, null, "50");
    uttsToll.put("kind", "TOLL");
    uttsToll.put("paidBy", "UTTS");
    expect(owner(w.t(), post(url), uttsToll), 422, "UTTS_FUEL_ONLY");
    Map<String, Object> missingStation = fuelBody(w, TODAY, "1300", "10", "500");
    missingStation.put("paidBy", "SUPPLIER");
    missingStation.put("fuelStationId", java.util.UUID.randomUUID().toString());
    expect(owner(w.t(), post(url), missingStation), 404, "FUEL_STATION_NOT_FOUND");
  }

  @Test
  void istasyonKartiAramaGuncellemeVeYetki() throws Exception {
    World w = world("fuel-sta");
    String account = supplier(w, "IST4");
    Map<String, Object> body = new HashMap<>();
    body.put("name", "Shell Pendik");
    body.put("brand", "Shell");
    body.put("city", "İstanbul");
    body.put("district", "Pendik");
    body.put("accountId", account);
    body.put("discountRate", "3.5");
    body.put("agreementNote", "Litrede iskonto");
    String id = id(owner(w.t(), post(FLEET + "/fuel-stations"), body));
    station(w, "Opet Ankara", null);
    owner(w.t(), post(FLEET + "/fuel-stations"), body)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("FUEL_STATION_TAKEN"));

    JsonNode found =
        body(owner(w.t(), get(FLEET + "/fuel-stations").param("search", "pendik"), null));
    assertThat(found.get("content")).hasSize(1);
    assertThat(found.get("content").get(0).get("accountName").asText()).isEqualTo("Tedarikçi");
    assertThat(found.get("content").get(0).get("discountRate").decimalValue())
        .isEqualByComparingTo("3.5");

    body.put("discountRate", "4");
    body.put("active", false);
    owner(w.t(), put(FLEET + "/fuel-stations/" + id), body)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.discountRate").value(4))
        .andExpect(jsonPath("$.active").value(false));
    // Pasif istasyon varsayılan listede yok.
    assertThat(
            body(owner(w.t(), get(FLEET + "/fuel-stations").param("search", "pendik"), null))
                .get("content"))
        .isEmpty();
    owner(w.t(), put(FLEET + "/fuel-stations/" + java.util.UUID.randomUUID()), body)
        .andExpect(status().isNotFound());
    Map<String, Object> blank = new HashMap<>(body);
    blank.put("name", " ");
    owner(w.t(), post(FLEET + "/fuel-stations"), blank).andExpect(status().isBadRequest());
    Map<String, Object> badAccount = new HashMap<>(body);
    badAccount.put("name", "Başka");
    badAccount.put("accountId", java.util.UUID.randomUUID().toString());
    expect(owner(w.t(), post(FLEET + "/fuel-stations"), badAccount), 404, "ACCOUNT_NOT_FOUND");
    // R-SEC YÜKSEK-1: istasyon carisi etkin tedarikçi olmalı (müşteri ya da personel carisi 422).
    badAccount.put("accountId", w.customer());
    expect(
        owner(w.t(), post(FLEET + "/fuel-stations"), badAccount), 422, "FUEL_STATION_ACCOUNT_TYPE");
    String passive = supplier(w, "IST4P");
    owner(w.t(), patch("/api/v1/finance/accounts/" + passive + "/active"), Map.of("active", false))
        .andExpect(status().isOk());
    badAccount.put("accountId", passive);
    expect(owner(w.t(), post(FLEET + "/fuel-stations"), badAccount), 422, "ACCOUNT_INACTIVE");
    // Bağlandıktan sonra pasife alınan cariye ekstre ve veresiye masraf yazılmaz.
    String later = supplier(w, "IST4L");
    String laterStation = station(w, "Opet Pasif", later);
    owner(w.t(), patch("/api/v1/finance/accounts/" + later + "/active"), Map.of("active", false))
        .andExpect(status().isOk());
    String vehicle = plainVehicle(w, "34ST01", w.branch(), null);
    Map<String, Object> st0 = statement(w, laterStation, List.of(line("34ST01", TODAY, "1", "1")));
    expect(owner(w.t(), post(FLEET + "/fuel-statements/preview"), st0), 422, "ACCOUNT_INACTIVE");
    expect(owner(w.t(), post(FLEET + "/fuel-statements"), st0), 422, "ACCOUNT_INACTIVE");
    Map<String, Object> onCredit = fuelBody(w, TODAY, "1000", "10", "100");
    onCredit.put("paidBy", "SUPPLIER");
    onCredit.put("fuelStationId", laterStation);
    expect(
        owner(w.t(), post(FLEET + "/vehicles/" + vehicle + "/expenses"), onCredit),
        422,
        "ACCOUNT_INACTIVE");

    String viewer = userWith(w.t(), "izleyici", Set.of("FLEET_VIEW"));
    as(w.t(), viewer, get(FLEET + "/fuel-stations"), null).andExpect(status().isOk());
    as(w.t(), viewer, post(FLEET + "/fuel-stations"), body).andExpect(status().isForbidden());
    as(w.t(), viewer, put(FLEET + "/fuel-stations/" + id), body).andExpect(status().isForbidden());
    Map<String, Object> st = statement(w, id, List.of(line("34XX01", TODAY, "1", "1")));
    as(w.t(), viewer, post(FLEET + "/fuel-statements"), st).andExpect(status().isForbidden());
    as(w.t(), viewer, post(FLEET + "/fuel-statements/preview"), st)
        .andExpect(status().isForbidden());
    as(w.t(), viewer, get(FLEET + "/fuel-statements"), null).andExpect(status().isOk());
    as(
            w.t(),
            viewer,
            post(FLEET + "/fuel-statements/" + java.util.UUID.randomUUID() + "/reverse"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isForbidden());
  }

  @Test
  void limitedKullaniciBaskaIsYerininAraciniEkstredeBulamaz() throws Exception {
    World w = world("fuel-lim");
    String other = newBranch(w.t(), "B2");
    String station = station(w, "Shell Lim", supplier(w, "IST5"));
    plainVehicle(w, "34FM01", w.branch(), null);
    plainVehicle(w, "34FM02", other, null);
    String token = limitedUser(w, "sinirli", w.branch());

    JsonNode preview =
        body(
            as(
                    w.t(),
                    token,
                    post(FLEET + "/fuel-statements/preview"),
                    statement(
                        w,
                        station,
                        List.of(
                            line("34FM01", TODAY, "10", "500"),
                            line("34FM02", TODAY, "10", "500"))))
                .andExpect(status().isOk()));
    assertThat(preview.get("lines").get(0).get("error").isNull()).isTrue();
    assertThat(preview.get("lines").get(1).get("error").asText()).contains("34FM02");
    assertThat(preview.get("lines").get(1).get("vehicleId").isNull()).isTrue();

    // Kapsam dışı iş yerine ekstre yazılamaz.
    Map<String, Object> elsewhere = statement(w, station, List.of(line("34FM01", TODAY, "1", "1")));
    elsewhere.put("branchId", other);
    as(w.t(), token, post(FLEET + "/fuel-statements"), elsewhere).andExpect(status().isForbidden());
    // Başka iş yerinin ekstresi listede görünmez, iptal edilemez.
    String otherVehicle = "34FM02";
    Map<String, Object> foreign =
        statement(w, station, List.of(line(otherVehicle, TODAY, "5", "250")));
    foreign.put("branchId", other);
    String foreignId =
        body(owner(w.t(), post(FLEET + "/fuel-statements"), foreign)
                .andExpect(status().isCreated()))
            .get("id")
            .asText();
    assertThat(
            body(as(w.t(), token, get(FLEET + "/fuel-statements"), null).andExpect(status().isOk()))
                .get("totalElements")
                .asInt())
        .isZero();
    as(
            w.t(),
            token,
            post(FLEET + "/fuel-statements/" + foreignId + "/reverse"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isForbidden());
    // Kendi iş yerinde yalnız görünür araçla kaydedilir.
    as(
            w.t(),
            token,
            post(FLEET + "/fuel-statements"),
            statement(w, station, List.of(line("34FM01", TODAY, "10", "500"))))
        .andExpect(status().isCreated());
  }

  // --- yardımcılar

  private String limitedUser(World w, String name, String branch) throws Exception {
    String token =
        userWith(w.t(), name, Set.of("FLEET_VIEW", "FLEET_EDIT", "BRANCH_VIEW", "FINANCE_VIEW"));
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

  private String supplier(World w, String code) throws Exception {
    return id(
        owner(
            w.t(),
            post("/api/v1/finance/accounts"),
            Map.of("code", code, "name", "Tedarikçi", "type", "SUPPLIER")));
  }

  private String station(World w, String name, String account) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("name", name);
    body.put("accountId", account);
    return id(owner(w.t(), post(FLEET + "/fuel-stations"), body));
  }

  private String plainVehicle(World w, String plate, String branch, String tank) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", "TRUCK");
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    body.put("branchId", branch);
    body.put("tankCapacityLiters", tank);
    return id(owner(w.t(), post(FLEET + "/vehicles"), body));
  }

  private static Map<String, Object> line(String plate, LocalDate date, String liters, String amt) {
    Map<String, Object> line = new HashMap<>();
    line.put("plate", plate);
    line.put("date", date.toString());
    line.put("liters", liters);
    line.put("amount", amt);
    return line;
  }

  private static Map<String, Object> statement(
      World w, String station, List<Map<String, Object>> lines) {
    Map<String, Object> body = new HashMap<>();
    body.put("stationId", station);
    body.put("branchId", w.branch());
    body.put("periodFrom", FROM.toString());
    body.put("periodTo", TODAY.toString());
    body.put("currency", "TRY");
    body.put("lines", lines);
    return body;
  }

  private Map<String, Object> fuelBody(
      World w, LocalDate date, String km, String liters, String amount) {
    Map<String, Object> body = new HashMap<>();
    body.put("kind", "FUEL");
    body.put("date", date.toString());
    body.put("money", money(amount));
    body.put("branchId", w.branch());
    body.put("odometerKm", km);
    body.put("liters", liters);
    return body;
  }

  private JsonNode fuel(
      World w, String url, LocalDate date, String km, String liters, boolean partial)
      throws Exception {
    Map<String, Object> body = fuelBody(w, date, km, liters, "100");
    body.put("paidBy", "FUND");
    body.put("fundAccountId", w.cash());
    body.put("partialFill", partial);
    return body(owner(w.t(), post(url), body).andExpect(status().isCreated()));
  }

  private JsonNode readings(World w, String vehicle) throws Exception {
    return body(owner(w.t(), get(FLEET + "/vehicles/" + vehicle + "/odometer-readings"), null))
        .get("content");
  }

  private int statementRows(World w, String account) throws Exception {
    return body(owner(
            w.t(),
            get("/api/v1/finance/accounts/" + account + "/statement")
                .param("from", FROM.minusDays(1).toString())
                .param("to", TODAY.plusDays(1).toString())
                .param("size", "50"),
            null))
        .get("totalElements")
        .asInt();
  }

  private String tripWith(World w, String vehicle, String driver, Instant pickup, Instant delivery)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", w.customer());
    body.put("branchId", w.branch());
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İstanbul");
    body.put("destination", "İzmit");
    body.put("plannedPickup", pickup.toString());
    body.put("plannedDelivery", delivery.toString());
    body.put("currency", "TRY");
    body.put("manualNet", "1000");
    body.put("cargo", List.of(Map.of("description", "Yük", "weightKg", "1000")));
    JsonNode shipment =
        body(
            owner(w.t(), post("/api/v1/shipment/shipments"), body).andExpect(status().isCreated()));
    owner(
            w.t(),
            post("/api/v1/shipment/legs/" + legOf(shipment) + "/assign"),
            Map.of("vehicleId", vehicle, "driverId", driver))
        .andExpect(status().isOk());
    return shipment.toString();
  }

  private String legOf(String shipmentJson) throws Exception {
    return legOf(json.readTree(shipmentJson));
  }

  private static String legOf(JsonNode shipment) {
    return shipment.get("legs").get(0).get("id").asText();
  }

  private static Instant at(LocalDate day, int hour) {
    return day.atTime(hour, 0).atZone(TENANT_ZONE).toInstant();
  }

  private static void expect(ResultActions actions, int status, String code) throws Exception {
    actions.andExpect(status().is(status)).andExpect(jsonPath("$.code").value(code));
  }
}
