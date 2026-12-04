package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.finance.SettlementTestSupport;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.junit.jupiter.api.Test;

/**
 * K12 (Paket 17) "Sefer Hesabı" tur kartı (14 §5): müşterinin Soner Fansa turu (net 6.849,20 $,
 * şoföre ödenecek 676 $) ve Emrah Kasım turu (yakıt açığı 125 L, 115,38 $ şoföre kesinti); sabit
 * gider tanımları ve 9.6 amortisman (alış ÷ 60); yetki 403, mali maske, LIMITED iş yeri kapsamı,
 * dışa aktarım. Kur: tenant günlük elle kuru USD = 40 TL (tur boyunca sabit). K12b: liste/ayrıntı
 * neti, T1 etiketi, çakışan tur 409, kapanış anlık görüntüsü, elle yakıt açığı (tolerans yalnız
 * bilgi).
 */
class VehicleTourIT extends SettlementTestSupport {

  private static final String TOURS = "/api/v1/fleet/tours";
  private static final String FIXED = "/api/v1/fleet/fixed-costs";
  private static final String SHIPMENT = "/api/v1/shipment";
  private static final LocalDate START = TODAY.minusDays(30);
  private static final LocalDate END = TODAY.minusDays(2);
  private static final String FAR = TODAY.plusDays(400).toString();

  @Test
  void sonerFansaTuruNetKarVeSoforeOdenecekMusteriTablosuylaAyni() throws Exception {
    World w = world("tour-a");
    usdRate(w);
    UUID customer = account(w, AccountType.CUSTOMER, null);
    String truck = vehicle(w, "34TUR01", "TRUCK", w.a1());
    String trailer = vehicle(w, "34TUR02", "TRAILER", w.a1());
    String driver = driver(w, "SF1");
    String out = shipment(w, customer, "11000", START.plusDays(1), truck, driver);
    String back = shipment(w, customer, "3800", START.plusDays(15), truck, driver);
    String loose = shipment(w, customer, "500", START.plusDays(20), truck, driver);

    // Yetki: filo görüntüleyen tur açamaz.
    sendJson(
            w.t(),
            null,
            post("/api/v1/identity/roles"),
            Map.of(
                "code", "FLEETVIEW",
                "name", "FLEETVIEW",
                "priority", 5,
                "landingPath", "/dashboard",
                "permissions", List.of("FLEET_VIEW")))
        .andExpect(status().isCreated());
    String viewer = userWithRole(w, "izleyici", "FLEETVIEW");
    Map<String, Object> tourBody = tour(w.a1(), truck, trailer, driver);
    tourBody.put("startTankLiters", "1120");
    tourBody.put("endTankLiters", "0");
    tourBody.put("tankPrice", "0.69");
    sendJson(w.t(), viewer, post(TOURS), tourBody).andExpect(status().isForbidden());
    sendJson(w.t(), null, post(TOURS), Map.of("branchId", w.a1()))
        .andExpect(status().isBadRequest());
    Map<String, Object> badDates = new HashMap<>(tourBody);
    badDates.put("endDate", START.minusDays(1).toString());
    expect(sendJson(w.t(), null, post(TOURS), badDates), 400, "TOUR_DATES_INVALID");

    JsonNode created =
        body(sendJson(w.t(), null, post(TOURS), tourBody).andExpect(status().isCreated()));
    String id = created.get("id").asText();
    assertThat(created.get("tourNo").asText()).startsWith("TUR-");
    assertThat(created.get("displayCurrency").asText()).isEqualTo("USD");
    assertThat(created.get("tractorPlate").asText()).isEqualTo("34TUR01");
    assertThat(created.get("status").asText()).isEqualTo("DRAFT");

    // Aday seferler: aynı çekici, tur tarihleri; bağla, sonra aday listesinde kalmaz.
    JsonNode candidates =
        body(send(w.t(), null, get(TOURS + "/" + id + "/candidates")).andExpect(status().isOk()));
    assertThat(ids(candidates, "shipmentId")).contains(out, back, loose);
    JsonNode linked =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(TOURS + "/" + id + "/shipments"),
                    Map.of("shipmentIds", List.of(out, back)))
                .andExpect(status().isOk()));
    assertThat(ids(linked, "shipmentId")).containsExactlyInAnyOrder(out, back);
    assertThat(ids(body(send(w.t(), null, get(TOURS + "/" + id + "/candidates"))), "shipmentId"))
        .containsExactly(loose);

    // Şoför hak edişi: sefer ücreti + yemek; T1 şirketçe ödenir (ödenecekten düşer).
    entitlement(w, id, "TRIP_FEE", "3000", false);
    entitlement(w, id, "MEAL", "500", false);
    entitlement(w, id, "T1", "60", true);
    // Onaylı şoför masrafları: 100 USD (sefere bağlı) + 3.040 TL sefersiz (40 TL = 76 USD).
    driverExpense(w, driver, out, START.plusDays(3), "100", "USD", "Otoban");
    driverExpense(w, driver, null, START.plusDays(10), "3040", "TRY", "Doktor");
    // Mazot kartı: E100 3.575 L / 2.482 USD, AdBlue 200 L / 91 USD.
    fuel(w, truck, "FUEL", START.plusDays(5), "3575", "2482", "USD", "E100");
    fuel(w, truck, "ADBLUE", START.plusDays(6), "200", "91", "USD", "E100");
    // Sabit paylar: kasko 269/ay, şoför sigortası 240/ay, bakım 230/tur, HGS+MTV+muayene 1.560/yıl.
    String kasko = fixedCost(w, "VEHICLE", truck, null, "INSURANCE_KASKO", "269", "MONTH");
    fixedCost(w, "DRIVER", null, driver, "DRIVER_INSURANCE", "240", "MONTH");
    fixedCost(w, "VEHICLE", trailer, null, "MAINTENANCE_SHARE", "230", "TOUR");
    String tenantWide = fixedCost(w, "TENANT", null, null, "TOLL_TAX_INSPECTION", "1560", "YEAR");
    // Avanslar 2.000 + 1.000 USD (tur içinde ödenmiş).
    String bank = bankFund(w, "USD-BANKA", w.a1(), "USD");
    advance(w, driver, bank, "2000", START.plusDays(1));
    advance(w, driver, bank, "1000", START.plusDays(12));

    JsonNode sheet = sheet(w, null, id);
    assertThat(dec(sheet, "inputsTotal")).isEqualByComparingTo("14800");
    assertThat(sheet.get("inputs")).hasSize(2);
    assertThat(dec(sheet, "outputsTotal")).isEqualByComparingTo("3736");
    assertThat(dec(sheet, "outputsRecovered")).isEqualByComparingTo("0");
    assertThat(dec(sheet, "fuelCardTotal")).isEqualByComparingTo("2573");
    assertThat(dec(sheet, "fuelCardLiters")).isEqualByComparingTo("3575");
    assertThat(dec(sheet, "fixedTotal")).isEqualByComparingTo("869");
    assertThat(sheet.get("tank").get("priceSource").asText()).isEqualTo("MANUAL");
    assertThat(dec(sheet.get("tank"), "adjustment")).isEqualByComparingTo("-772.80");
    assertThat(dec(sheet, "net")).isEqualByComparingTo("6849.20");
    assertThat(dec(sheet, "payableTotal")).isEqualByComparingTo("676");
    assertThat(sheet.get("fuelCheck").get("purchased").decimalValue()).isEqualByComparingTo("4695");
    List<String> warnings = ids(sheet.get("warnings"), "code");
    assertThat(warnings).contains("TELEMETRY_MISSING", "UNLINKED_SHIPMENTS");
    assertThat(warnings).doesNotContain("RATE_MISSING", "TANK_PRICE_MISSING");
    BigDecimal tlExpense = BigDecimal.ZERO;
    for (JsonNode o : sheet.get("outputs")) {
      if ("TRY".equals(o.get("originalCurrency").asText())) {
        tlExpense = o.get("amount").decimalValue();
      }
    }
    assertThat(tlExpense).isEqualByComparingTo("76");
    assertThat(sheet.get("fixedAllocation").asText()).isEqualTo("TOUR_MONTHLY");
    assertThat(sheet.get("fixedFromSnapshot").asBoolean()).isFalse();

    // K12b: liste ve ayrıntıda net (açık turda anlık hesap); mali izin yoksa boş.
    JsonNode listed =
        body(send(w.t(), null, get(TOURS).param("search", "34tur01")).andExpect(status().isOk()));
    JsonNode row = listed.get("content").get(0);
    assertThat(dec(row, "net")).isEqualByComparingTo("6849.20");
    assertThat(row.get("displayCurrency").asText()).isEqualTo("USD");
    assertThat(dec(body(send(w.t(), null, get(TOURS + "/" + id))), "net"))
        .isEqualByComparingTo("6849.20");
    JsonNode viewerList = body(send(w.t(), viewer, get(TOURS)).andExpect(status().isOk()));
    assertThat(viewerList.get("content").get(0).get("net").isNull()).isTrue();
    // T1 etiketi: sınır geçiş ücreti.
    JsonNode rights =
        body(send(w.t(), null, get(TOURS + "/" + id + "/entitlements")).andExpect(status().isOk()));
    assertThat(ids(rights, "label")).contains("Sınır geçiş ücreti (T1)", "Sefer ücreti");
    assertThat(ids(sheet.get("outputs"), "description")).contains("Sınır geçiş ücreti (T1)");

    // Mali maske: tutarlar boş, litreler görünür; dışa aktarım mali izin ister.
    JsonNode masked = sheet(w, viewer, id);
    assertThat(masked.get("net").isNull()).isTrue();
    assertThat(masked.get("inputsTotal").isNull()).isTrue();
    assertThat(masked.get("inputs").get(0).get("amount").isNull()).isTrue();
    assertThat(dec(masked, "fuelCardLiters")).isEqualByComparingTo("3575");
    send(w.t(), viewer, get(TOURS + "/" + id + "/sheet/export").param("format", "xlsx"))
        .andExpect(status().isForbidden());
    assertThat(body(send(w.t(), viewer, get(TOURS + "/" + id))).get("tankPrice").isNull()).isTrue();
    send(w.t(), viewer, get(FIXED)).andExpect(status().isForbidden());

    // Dışa aktarım (müşteri tablosu düzeni).
    send(w.t(), null, get(TOURS + "/" + id + "/sheet/export").param("format", "xlsx"))
        .andExpect(status().isOk())
        .andExpect(
            header()
                .string(
                    "Content-Disposition", org.hamcrest.Matchers.containsString("sefer-hesabi-")));
    send(w.t(), null, get(TOURS + "/" + id + "/sheet/export").param("format", "pdf"))
        .andExpect(status().isOk());
    expect(
        send(w.t(), null, get(TOURS + "/" + id + "/sheet/export").param("format", "doc")),
        400,
        "EXPORT_FORMAT_INVALID");

    // 9.6: alış bedeli 600.000 TL → aylık amortisman 10.000 TL = 250 USD; tanım varsa o kullanılır.
    JsonNode purchase =
        body(
            sendJson(
                    w.t(),
                    null,
                    put(FIXED + "/vehicles/" + truck + "/purchase"),
                    Map.of(
                        "price", Map.of("amount", "600000", "currency", "TRY"),
                        "purchaseDate", TODAY.minusDays(100).toString()))
                .andExpect(status().isOk()));
    assertThat(dec(purchase, "monthlyDepreciation")).isEqualByComparingTo("10000");
    JsonNode depreciated = sheet(w, null, id);
    assertThat(dec(depreciated, "fixedTotal")).isEqualByComparingTo("1119");
    assertThat(dec(depreciated, "net")).isEqualByComparingTo("6599.20");
    fixedCost(w, "VEHICLE", truck, null, "DEPRECIATION", "100", "MONTH");
    assertThat(dec(sheet(w, null, id), "fixedTotal")).isEqualByComparingTo("969");

    // Sabit gider tanımı güncelleme ve silme (deleted); liste süzgeci.
    Map<String, Object> update =
        fixedBody("TENANT", null, null, "TOLL_TAX_INSPECTION", "2400", "YEAR");
    assertThat(
            dec(
                body(
                    sendJson(w.t(), null, put(FIXED + "/" + tenantWide), update)
                        .andExpect(status().isOk())),
                "amount"))
        .isEqualByComparingTo("2400");
    send(w.t(), null, delete(FIXED + "/" + tenantWide)).andExpect(status().isNoContent());
    JsonNode defs =
        body(send(w.t(), null, get(FIXED).param("scope", "VEHICLE")).andExpect(status().isOk()));
    assertThat(defs).hasSize(3);
    assertThat(dec(sheet(w, null, id), "fixedTotal")).isEqualByComparingTo("839");

    // Kapalı tur kilitli; yeniden açılır. Sefer başka tura bağlanamaz.
    send(w.t(), null, post(TOURS + "/" + id + "/close"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CLOSED"));
    // K12b anlık görüntü: kapanıştaki paylar (kasko, sürücü sigortası, bakım, amortisman) ve net
    // saklanır; tanım değişse de kapalı tur değişmez.
    String shares =
        "select count(*) from %s.vehicle_tour_fixed_share where tour_id = ?::uuid"
            + " and deleted = false";
    assertThat(count(w, shares, id)).isEqualTo(4);
    JsonNode closedSheet = sheet(w, null, id);
    assertThat(closedSheet.get("fixedFromSnapshot").asBoolean()).isTrue();
    assertThat(dec(closedSheet, "fixedTotal")).isEqualByComparingTo("839");
    assertThat(dec(closedSheet, "net")).isEqualByComparingTo("6879.20");
    sendJson(
            w.t(),
            null,
            put(FIXED + "/" + kasko),
            fixedBody("VEHICLE", truck, null, "INSURANCE_KASKO", "500", "MONTH"))
        .andExpect(status().isOk());
    assertThat(dec(sheet(w, null, id), "fixedTotal")).isEqualByComparingTo("839");
    assertThat(dec(body(send(w.t(), null, get(TOURS + "/" + id))), "net"))
        .isEqualByComparingTo("6879.20");
    JsonNode closedList =
        body(send(w.t(), null, get(TOURS).param("status", "CLOSED")).andExpect(status().isOk()));
    assertThat(dec(closedList.get("content").get(0), "net")).isEqualByComparingTo("6879.20");
    expect(sendJson(w.t(), null, put(TOURS + "/" + id), tourBody), 409, "TOUR_CLOSED");
    expect(
        sendJson(
            w.t(),
            null,
            post(TOURS + "/" + id + "/entitlements"),
            Map.of("kind", "OTHER", "money", Map.of("amount", "1", "currency", "USD"))),
        409,
        "TOUR_CLOSED");
    send(w.t(), null, post(TOURS + "/" + id + "/reopen"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("DRAFT"));
    // Yeniden açınca anlık görüntü silinir; güncel tanım (kasko 500) hesaba girer.
    assertThat(count(w, shares, id)).isZero();
    JsonNode reopened = sheet(w, null, id);
    assertThat(reopened.get("fixedFromSnapshot").asBoolean()).isFalse();
    assertThat(dec(reopened, "fixedTotal")).isEqualByComparingTo("1070");
    tourBody.put("note", "Rusya dönüşü");
    sendJson(w.t(), null, put(TOURS + "/" + id), tourBody)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.note").value("Rusya dönüşü"));
    // K12b: aynı çekicide tarihleri çakışan tur açılamaz (uçlar dahil); çakışmayan serbest.
    Map<String, Object> clash = tour(w.a1(), truck, null, driver);
    clash.put("startDate", END.toString());
    clash.put("endDate", TODAY.toString());
    expect(sendJson(w.t(), null, post(TOURS), clash), 409, "TOUR_OVERLAP");
    Map<String, Object> next = tour(w.a1(), truck, null, driver);
    next.put("startDate", END.plusDays(1).toString());
    next.put("endDate", TODAY.toString());
    String other =
        body(sendJson(w.t(), null, post(TOURS), next).andExpect(status().isCreated()))
            .get("id")
            .asText();
    Map<String, Object> moved = new HashMap<>(next);
    moved.put("startDate", END.minusDays(3).toString());
    expect(sendJson(w.t(), null, put(TOURS + "/" + other), moved), 409, "TOUR_OVERLAP");
    expect(
        sendJson(
            w.t(),
            null,
            post(TOURS + "/" + other + "/shipments"),
            Map.of("shipmentIds", List.of(out))),
        409,
        "SHIPMENT_IN_OTHER_TOUR");
    send(w.t(), null, delete(TOURS + "/" + id + "/shipments/" + back)).andExpect(status().isOk());
    assertThat(dec(sheet(w, null, id), "inputsTotal")).isEqualByComparingTo("11000");

    // Liste: arama (plaka, sürücü) ve süzgeç.
    JsonNode list =
        body(
            send(w.t(), null, get(TOURS).param("search", "34tur01").param("status", "DRAFT"))
                .andExpect(status().isOk()));
    assertThat(list.get("totalElements").asLong()).isEqualTo(2);
    JsonNode none =
        body(send(w.t(), null, get(TOURS).param("search", "yok-boyle")).andExpect(status().isOk()));
    assertThat(none.get("totalElements").asLong()).isZero();
    send(w.t(), null, delete(TOURS + "/" + other)).andExpect(status().isNoContent());
    send(w.t(), null, get(TOURS + "/" + other)).andExpect(status().isNotFound());
    for (String event : List.of("VEHICLE_TOUR_CLOSED", "VEHICLE_TOUR_REOPENED")) {
      assertThat(audits(w, event, "VEHICLE_TOUR:" + id)).isEqualTo(1);
    }
    assertThat(audits(w, "VEHICLE_TOUR_DELETED", "VEHICLE_TOUR:" + other)).isEqualTo(1);
  }

  @Test
  void emrahKasimTuruYakitAcigiSofereKesilirTekKayitTersKayitlaIptal() throws Exception {
    World w = world("tour-b");
    usdRate(w);
    String truck = vehicle(w, "34EMR01", "TRUCK", w.a1());
    String driver = driver(w, "EK1");
    Map<String, Object> body = tour(w.a1(), truck, null, driver);
    body.put("startTankLiters", "1053");
    body.put("endTankLiters", "260");
    body.put("telemetryLiters", "3049");
    body.put("telemetryKm", "12553");
    body.put("reeferDays", "10");
    body.put("reeferLitersPerUnit", "50");
    body.put("heaterLiters", "290");
    String id = body(sendJson(w.t(), null, post(TOURS), body)).get("id").asText();
    // Kart: Lukoil 1.000 L × 0,923 + E100 2.171 L × 0,69 = 3.171 L.
    fuel(w, truck, "FUEL", START.plusDays(4), "1000", "923", "USD", "Lukoil");
    fuel(w, truck, "FUEL", START.plusDays(8), "2171", "1497.99", "USD", "E100");

    JsonNode sheet = sheet(w, null, id);
    JsonNode check = sheet.get("fuelCheck");
    assertThat(dec(check, "purchased")).isEqualByComparingTo("4224");
    assertThat(dec(check, "consumed")).isEqualByComparingTo("3964");
    assertThat(dec(check, "expected")).isEqualByComparingTo("3839");
    assertThat(dec(check, "shortageLiters")).isEqualByComparingTo("125");
    assertThat(dec(check, "shortagePrice")).isEqualByComparingTo("0.923");
    assertThat(dec(check, "shortageAmount")).isEqualByComparingTo("115.38");
    assertThat(dec(check, "litersPer100Km")).isEqualByComparingTo("31.58");
    assertThat(sheet.get("tank").get("priceSource").asText()).isEqualTo("WEIGHTED_ABROAD");
    assertThat(ids(sheet.get("warnings"), "code")).contains("TOUR_NO_SHIPMENTS");
    JsonNode proposal = payableLine(sheet, "FUEL_SHORTAGE");
    assertThat(proposal.get("proposed").asBoolean()).isTrue();
    assertThat(dec(sheet, "payableTotal")).isEqualByComparingTo("-115.38");

    // Kesinti: K9 sürücü kesintisi (sürücü carisine borç), tur başına tek.
    String url = TOURS + "/" + id + "/fuel-shortage";
    JsonNode charged =
        body(
            sendJson(w.t(), null, post(url + "/charge"), Map.of("date", END.toString()))
                .andExpect(status().isOk()));
    assertThat(dec(charged, "amount")).isEqualByComparingTo("115.38");
    assertThat(charged.get("currency").asText()).isEqualTo("USD");
    assertThat(charged.get("status").asText()).isEqualTo("POSTED");
    JsonNode again =
        body(
            sendJson(w.t(), null, post(url + "/charge"), Map.of("date", END.toString()))
                .andExpect(status().isOk()));
    assertThat(again.get("deductionId").asText()).isEqualTo(charged.get("deductionId").asText());
    assertThat(
            count(
                w,
                "select count(*) from %s.account_transaction where source_type = 'DRIVER_DEDUCTION'"
                    + " and source_id = ?::uuid and deleted = false",
                charged.get("deductionId").asText()))
        .isEqualTo(1);
    JsonNode after = sheet(w, null, id);
    assertThat(after.get("fuelCheck").get("chargedDeductionId").asText())
        .isEqualTo(charged.get("deductionId").asText());
    JsonNode line = payableLine(after, "FUEL_SHORTAGE");
    assertThat(line.get("proposed").asBoolean()).isFalse();
    assertThat(dec(line, "amount")).isEqualByComparingTo("115.38");

    // İptal: ters kayıt; iptal edilen kesinti yeniden kesilmez.
    sendJson(w.t(), null, post(url + "/reverse"), Map.of("date", END.toString(), "reason", "Hata"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("REVERSED"));
    expect(
        sendJson(w.t(), null, post(url + "/charge"), Map.of("date", END.toString())),
        409,
        "TOUR_FUEL_CHARGE_REVERSED");
    assertThat(payableLines(sheet(w, null, id), "FUEL_SHORTAGE")).isEmpty();

    // Açık yoksa kesinti istenemez; şoförsüz turda kesinti yok.
    String spare = vehicle(w, "34EMR02", "TRUCK", w.a1());
    Map<String, Object> noDriver = tour(w.a1(), spare, null, null);
    String bare = body(sendJson(w.t(), null, post(TOURS), noDriver)).get("id").asText();
    expect(
        sendJson(
            w.t(),
            null,
            post(TOURS + "/" + bare + "/fuel-shortage/charge"),
            Map.of("date", END.toString())),
        422,
        "TOUR_DRIVER_REQUIRED");
    expect(
        sendJson(
            w.t(),
            null,
            post(TOURS + "/" + bare + "/fuel-shortage/reverse"),
            Map.of("date", END.toString())),
        404,
        "TOUR_FUEL_CHARGE_NOT_FOUND");
    send(w.t(), null, get(TOURS + "/" + UUID.randomUUID())).andExpect(status().isNotFound());
  }

  @Test
  void sinirliKullaniciYalnizKendiIsYerininTurunuGorur() throws Exception {
    World w = world("tour-c");
    usdRate(w);
    String truck = vehicle(w, "34LIM01", "TRUCK", w.a1());
    String otherTruck = vehicle(w, "34LIM02", "TRUCK", w.a1());
    String driver = driver(w, "LM1");
    String mine =
        body(sendJson(w.t(), null, post(TOURS), tour(w.a1(), truck, null, driver)))
            .get("id")
            .asText();
    String foreign =
        body(sendJson(w.t(), null, post(TOURS), tour(w.a2(), otherTruck, null, driver)))
            .get("id")
            .asText();
    sendJson(
            w.t(),
            null,
            post("/api/v1/identity/roles"),
            Map.of(
                "code", "FLEETFULL",
                "name", "FLEETFULL",
                "priority", 5,
                "landingPath", "/dashboard",
                "permissions", List.of("FLEET_VIEW", "FLEET_EDIT", "FINANCIAL_VIEW")))
        .andExpect(status().isCreated());
    String limited = limitedUser(w, "sinirli", "FLEETFULL", List.of(w.a1()));
    send(w.t(), limited, get(TOURS + "/" + mine)).andExpect(status().isOk());
    send(w.t(), limited, get(TOURS + "/" + foreign)).andExpect(status().isForbidden());
    send(w.t(), limited, get(TOURS + "/" + foreign + "/sheet")).andExpect(status().isForbidden());
    JsonNode list = body(send(w.t(), limited, get(TOURS)).andExpect(status().isOk()));
    assertThat(ids(list.get("content"), "id")).containsExactly(mine);
    sendJson(w.t(), limited, post(TOURS), tour(w.a2(), truck, null, driver))
        .andExpect(status().isForbidden());
    // Kiracı geneli sabit gider yalnız tüm iş yerlerini gören kullanıcıya.
    sendJson(w.t(), limited, post(FIXED), fixedBody("TENANT", null, null, "OTHER", "10", "MONTH"))
        .andExpect(status().isForbidden());
    sendJson(w.t(), limited, post(FIXED), fixedBody("VEHICLE", truck, null, "OTHER", "10", "MONTH"))
        .andExpect(status().isCreated());
    expect(
        sendJson(
            w.t(), null, post(FIXED), fixedBody("VEHICLE", null, null, "OTHER", "10", "MONTH")),
        400,
        "FIXED_COST_SCOPE_INVALID");
  }

  @Test
  void elleYakitAcigiOneriYanindaKalirToleransYalnizBilgi() throws Exception {
    World w = world("tour-d");
    usdRate(w);
    String truck = vehicle(w, "34ELL01", "TRUCK", w.a1());
    String driver = driver(w, "EL1");
    Map<String, Object> body = tour(w.a1(), truck, null, driver);
    body.put("startTankLiters", "1053");
    body.put("endTankLiters", "260");
    body.put("telemetryLiters", "3049");
    body.put("telemetryKm", "12553");
    body.put("reeferDays", "10");
    body.put("reeferLitersPerUnit", "50");
    body.put("heaterLiters", "290");
    body.put("shortageToleranceLiters", "50");
    String id = body(sendJson(w.t(), null, post(TOURS), body)).get("id").asText();
    fuel(w, truck, "FUEL", START.plusDays(4), "1000", "923", "USD", "Lukoil");
    fuel(w, truck, "FUEL", START.plusDays(8), "2171", "1497.99", "USD", "E100");

    // Öneri: tolerans (50 L) düşülmez, açık 125 L × 0,923 = 115,38.
    JsonNode check = sheet(w, null, id).get("fuelCheck");
    assertThat(dec(check, "shortageLiters")).isEqualByComparingTo("125");
    assertThat(dec(check, "toleranceLiters")).isEqualByComparingTo("50");
    assertThat(check.get("manual").asBoolean()).isFalse();
    assertThat(dec(check, "suggestedAmount")).isEqualByComparingTo("115.38");
    assertThat(dec(check, "shortageAmount")).isEqualByComparingTo("115.38");

    // Elle: 100 L × 36,92 TL (tur bitiş kuru 40 → 0,923 USD) = 92,30 USD; turda saklanır.
    JsonNode charged =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(TOURS + "/" + id + "/fuel-shortage/charge"),
                    Map.of(
                        "liters", "100",
                        "unitPrice", "36.92",
                        "currency", "TRY",
                        "date", END.toString()))
                .andExpect(status().isOk()));
    assertThat(dec(charged, "amount")).isEqualByComparingTo("92.30");
    JsonNode after = sheet(w, null, id).get("fuelCheck");
    assertThat(after.get("manual").asBoolean()).isTrue();
    assertThat(dec(after, "manualLiters")).isEqualByComparingTo("100");
    assertThat(dec(after, "manualPrice")).isEqualByComparingTo("36.92");
    assertThat(after.get("manualPriceCurrency").asText()).isEqualTo("TRY");
    assertThat(dec(after, "manualPriceDisplay")).isEqualByComparingTo("0.923");
    assertThat(dec(after, "shortageAmount")).isEqualByComparingTo("92.30");
    assertThat(dec(after, "shortageLiters")).isEqualByComparingTo("125");
    assertThat(dec(after, "suggestedAmount")).isEqualByComparingTo("115.38");
    assertThat(dec(after, "telemetryLiters")).isEqualByComparingTo("3049");
    assertThat(dec(after, "litersPer100Km")).isEqualByComparingTo("31.58");
    assertThat(dec(after, "chargedAmount")).isEqualByComparingTo("92.30");
    JsonNode saved = body(send(w.t(), null, get(TOURS + "/" + id)).andExpect(status().isOk()));
    assertThat(dec(saved, "shortageLitersManual")).isEqualByComparingTo("100");
    assertThat(saved.get("shortagePriceCurrency").asText()).isEqualTo("TRY");

    // Tutar verilirse o kesilir; yalnız litre de saklanır.
    String second = vehicle(w, "34ELL02", "TRUCK", w.a1());
    String plain =
        body(sendJson(w.t(), null, post(TOURS), tour(w.a1(), second, null, driver)))
            .get("id")
            .asText();
    JsonNode fixedAmount =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(TOURS + "/" + plain + "/fuel-shortage/charge"),
                    Map.of("liters", "40", "amount", "50", "date", END.toString()))
                .andExpect(status().isOk()));
    assertThat(dec(fixedAmount, "amount")).isEqualByComparingTo("50");
    JsonNode plainCheck = sheet(w, null, plain).get("fuelCheck");
    assertThat(plainCheck.get("manual").asBoolean()).isTrue();
    assertThat(dec(plainCheck, "manualLiters")).isEqualByComparingTo("40");
    assertThat(plainCheck.get("manualPrice").isNull()).isTrue();
  }

  // ------------------------------------------------------------------ yardımcılar

  private JsonNode sheet(World w, String token, String id) throws Exception {
    return body(send(w.t(), token, get(TOURS + "/" + id + "/sheet")).andExpect(status().isOk()));
  }

  private static BigDecimal dec(JsonNode node, String field) {
    return node.get(field).decimalValue();
  }

  private static List<String> ids(JsonNode array, String field) {
    List<String> values = new ArrayList<>();
    array.forEach(n -> values.add(n.get(field).asText()));
    return values;
  }

  private static List<JsonNode> payableLines(JsonNode sheet, String kind) {
    List<JsonNode> lines = new ArrayList<>();
    sheet
        .get("payable")
        .forEach(
            l -> {
              if (kind.equals(l.get("kind").asText())) {
                lines.add(l);
              }
            });
    return lines;
  }

  private static JsonNode payableLine(JsonNode sheet, String kind) {
    List<JsonNode> lines = payableLines(sheet, kind);
    assertThat(lines).hasSize(1);
    return lines.get(0);
  }

  private static Map<String, Object> tour(
      String branch, String truck, String trailer, String driver) {
    Map<String, Object> body = new HashMap<>();
    body.put("branchId", branch);
    body.put("tractorId", truck);
    if (trailer != null) {
      body.put("trailerId", trailer);
    }
    if (driver != null) {
      body.put("driverId", driver);
    }
    body.put("startDate", START.toString());
    body.put("endDate", END.toString());
    return body;
  }

  /**
   * 2026-12-03: tur hak edişleri (sefer ücreti, yemek) sefer kârına gelir oranında dağıtılır;
   * paylar toplamı hak edişlerin TL'sidir. Harcırahı olan seferde yemek sayılmaz. Seferin turu
   * by-shipment ucundan bulunur; turda olmayan sefer 204.
   */
  @Test
  void turHakEdisleriSeferKarinaGelirOranindaGirer() throws Exception {
    World w = world("tour-e");
    usdRate(w);
    UUID customer = account(w, AccountType.CUSTOMER, null);
    String truck = vehicle(w, "34TUE01", "TRUCK", w.a1());
    String trailer = vehicle(w, "34TUE02", "TRAILER", w.a1());
    String driver = driver(w, "SE1");
    String out = shipment(w, customer, "11000", START.plusDays(1), truck, driver);
    String back = shipment(w, customer, "3800", START.plusDays(15), truck, driver);
    String loose = shipment(w, customer, "500", START.plusDays(20), truck, driver);
    String id =
        body(sendJson(w.t(), null, post(TOURS), tour(w.a1(), truck, trailer, driver))
                .andExpect(status().isCreated()))
            .get("id")
            .asText();
    sendJson(
            w.t(),
            null,
            post(TOURS + "/" + id + "/shipments"),
            Map.of("shipmentIds", List.of(out, back)))
        .andExpect(status().isOk());
    BigDecimal before = entitlementTl(w, out);
    assertThat(before).isEqualByComparingTo("0");
    entitlement(w, id, "TRIP_FEE", "3000", false);
    entitlement(w, id, "MEAL", "500", false);

    BigDecimal outShare = entitlementTl(w, out);
    BigDecimal backShare = entitlementTl(w, back);
    // 3.500 USD × 40 = 140.000 TL; gelir oranı 11.000 : 3.800.
    assertThat(outShare.add(backShare)).isEqualByComparingTo("140000");
    assertThat(outShare).isEqualByComparingTo("104054.05");
    assertThat(entitlementTl(w, loose)).isEqualByComparingTo("0");
    // Liste raporu aynı tabandan.
    JsonNode report =
        body(
            send(
                    w.t(),
                    null,
                    get(SHIPMENT + "/reports/profit")
                        .param("from", START.toString())
                        .param("to", TODAY.toString()))
                .andExpect(status().isOk()));
    for (JsonNode row : report) {
      if (row.get("shipmentId").asText().equals(back)) {
        assertThat(kindTl(row, "DRIVER_ENTITLEMENT")).isEqualByComparingTo(backShare);
      }
    }

    // Seferin turu: by-shipment ucu; turda olmayan sefer 204.
    JsonNode found =
        body(send(w.t(), null, get(TOURS + "/by-shipment/" + out)).andExpect(status().isOk()));
    assertThat(found.get("id").asText()).isEqualTo(id);
    send(w.t(), null, get(TOURS + "/by-shipment/" + loose)).andExpect(status().isNoContent());
  }

  /**
   * DA-20b P2: turun sabit payları (kasko, sürücü sigortası) TL'ye çevrilip turun seferlerine gelir
   * oranında FIXED_SHARE olarak gidere girer; turda olmayan sefere düşmez. Araç kârlılığı raporu
   * poliçeleri aylık dağıttığından orada sabit pay giderden düşülür (çift sayım yok).
   */
  @Test
  void turSabitPaylariSeferKarinaGirerAracRaporundaCiftSayilmaz() throws Exception {
    World w = world("tour-f");
    usdRate(w);
    UUID customer = account(w, AccountType.CUSTOMER, null);
    String truck = vehicle(w, "34TUF01", "TRUCK", w.a1());
    String trailer = vehicle(w, "34TUF02", "TRAILER", w.a1());
    String driver = driver(w, "SF1");
    String out = shipment(w, customer, "11000", START.plusDays(1), truck, driver);
    String back = shipment(w, customer, "3800", START.plusDays(15), truck, driver);
    String loose = shipment(w, customer, "500", START.plusDays(20), truck, driver);
    String id =
        body(sendJson(w.t(), null, post(TOURS), tour(w.a1(), truck, trailer, driver))
                .andExpect(status().isCreated()))
            .get("id")
            .asText();
    sendJson(
            w.t(),
            null,
            post(TOURS + "/" + id + "/shipments"),
            Map.of("shipmentIds", List.of(out, back)))
        .andExpect(status().isOk());
    assertThat(fixedTl(w, out)).isEqualByComparingTo("0");
    fixedCost(w, "VEHICLE", truck, null, "INSURANCE_KASKO", "269", "MONTH");
    fixedCost(w, "DRIVER", null, driver, "DRIVER_INSURANCE", "240", "MONTH");

    JsonNode sheet = sheet(w, null, id);
    assertThat(sheet.get("displayCurrency").asText()).isEqualTo("USD");
    BigDecimal expected = dec(sheet, "fixedTotal").multiply(new BigDecimal("40"));
    assertThat(expected.signum()).isPositive();
    BigDecimal outShare = fixedTl(w, out);
    BigDecimal backShare = fixedTl(w, back);
    assertThat(outShare.add(backShare)).isEqualByComparingTo(expected);
    // Gelir oranı 11.000 : 3.800.
    assertThat(outShare)
        .isEqualByComparingTo(
            expected
                .multiply(new BigDecimal("11000"))
                .divide(new BigDecimal("14800"), 2, java.math.RoundingMode.HALF_UP));
    // DA-22: tursuz sefere aracın o ayki kalanı (F − Y) düşer; mutabakattaki "tursuz seferlere"
    // ile aynı rakam (çekici kaskosu; sürücü tanımı tursuz sefere girmez).
    JsonNode reconciliation =
        body(
            send(
                    w.t(),
                    null,
                    get(TOURS + "/fixed-cost-reconciliation")
                        .param("month", java.time.YearMonth.from(START.plusDays(20)).toString())
                        .param("currency", "TRY")
                        .param("vehicleId", truck))
                .andExpect(status().isOk()));
    JsonNode truckRow = reconciliation.get("rows").get(0);
    assertThat(truckRow.get("idleShipments").asInt()).isEqualTo(1);
    BigDecimal looseShare = fixedTl(w, loose);
    assertThat(looseShare).isEqualByComparingTo(dec(truckRow, "shipmentAllocated"));
    assertThat(dec(truckRow, "difference"))
        .isEqualByComparingTo(
            dec(truckRow, "fixedCost").subtract(dec(truckRow, "allocated")).subtract(looseShare));

    // Araç kırılımı: sefer giderleri toplamı − sabit paylar (poliçe aylık dağıtımı ayrı). Rapor
    // teklif (QUOTED) seferleri saymaz.
    for (String shipment : List.of(out, back, loose)) {
      update(w, "update %s.shipment set status = 'PLANNED' where id = ?::uuid", shipment);
    }
    BigDecimal withoutFixed = BigDecimal.ZERO;
    for (String shipment : List.of(out, back, loose)) {
      JsonNode profit = profit(w, shipment);
      withoutFixed =
          withoutFixed.add(dec(profit, "costTl")).subtract(kindTl(profit, "FIXED_SHARE"));
    }
    JsonNode report =
        body(
            send(
                    w.t(),
                    null,
                    get("/api/v1/reports/profitability")
                        .param("group", "VEHICLE")
                        .param("from", START.toString())
                        .param("to", TODAY.toString()))
                .andExpect(status().isOk()));
    boolean found = false;
    for (JsonNode row : report.get("rows")) {
      if (row.get("key").asText().equals(truck)) {
        found = true;
        assertThat(dec(row, "costTl")).isEqualByComparingTo(withoutFixed);
      }
    }
    assertThat(found).isTrue();
  }

  /**
   * DA-22: "Yeni tur" sefer seçimi — taslak çekici/şoför/tarih/güzergâhı seferden verir; kayıtta
   * sefer aynı işlemde tura bağlanır; başka tura bağlı sefer ile açılan tur hiç oluşmaz.
   */
  @Test
  void seferdenTurAcilirTaslakDolarSeferAyniIslemdeBaglanir() throws Exception {
    World w = world("tour-s");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    String truck = vehicle(w, "34TUS01", "TRUCK", w.a1());
    String other = vehicle(w, "34TUS02", "TRUCK", w.a1());
    String driver = driver(w, "SS1");
    String trip = shipment(w, customer, "1000", START.plusDays(1), truck, driver);

    JsonNode drafts =
        body(
            send(w.t(), null, get(TOURS + "/shipment-drafts").param("shipmentId", trip))
                .andExpect(status().isOk()));
    assertThat(drafts).hasSize(1);
    JsonNode draft = drafts.get(0);
    assertThat(draft.get("tractorId").asText()).isEqualTo(truck);
    assertThat(draft.get("tractorPlate").asText()).isEqualTo("34TUS01");
    assertThat(draft.get("driverId").asText()).isEqualTo(driver);
    assertThat(draft.get("origin").asText()).isEqualTo("İstanbul");
    assertThat(draft.get("destination").asText()).isEqualTo("Moskova");
    assertThat(draft.get("branchId").asText()).isEqualTo(w.a1());
    assertThat(draft.get("startDate").asText()).isEqualTo(START.plusDays(1).toString());
    JsonNode searched =
        body(
            send(w.t(), null, get(TOURS + "/shipment-drafts").param("search", "34tus01"))
                .andExpect(status().isOk()));
    assertThat(searched.findValuesAsText("shipmentId")).contains(trip);

    Map<String, Object> request = tour(w.a1(), truck, null, driver);
    request.put("shipmentId", trip);
    String id =
        body(sendJson(w.t(), null, post(TOURS), request).andExpect(status().isCreated()))
            .get("id")
            .asText();
    JsonNode found =
        body(send(w.t(), null, get(TOURS + "/by-shipment/" + trip)).andExpect(status().isOk()));
    assertThat(found.get("id").asText()).isEqualTo(id);
    assertThat(
            body(
                send(w.t(), null, get(TOURS + "/shipment-drafts").param("shipmentId", trip))
                    .andExpect(status().isOk())))
        .isEmpty();

    Map<String, Object> again = tour(w.a1(), other, null, null);
    again.put("shipmentId", trip);
    expect(sendJson(w.t(), null, post(TOURS), again), 409, "SHIPMENT_IN_OTHER_TOUR");
    assertThat(count(w, "select count(*) from %s.vehicle_tour where tractor_id = ?::uuid", other))
        .isZero();
  }

  private JsonNode profit(World w, String shipment) throws Exception {
    return body(
        send(w.t(), null, get(SHIPMENT + "/shipments/" + shipment + "/profit"))
            .andExpect(status().isOk()));
  }

  private BigDecimal fixedTl(World w, String shipment) throws Exception {
    return kindTl(profit(w, shipment), "FIXED_SHARE");
  }

  private BigDecimal entitlementTl(World w, String shipment) throws Exception {
    JsonNode profit =
        body(
            send(w.t(), null, get(SHIPMENT + "/shipments/" + shipment + "/profit"))
                .andExpect(status().isOk()));
    return kindTl(profit, "DRIVER_ENTITLEMENT");
  }

  private static BigDecimal kindTl(JsonNode profit, String kind) {
    JsonNode breakdown = profit.get("costBreakdown");
    if (breakdown != null) {
      for (JsonNode share : breakdown) {
        if (share.get("kind").asText().equals(kind)) {
          return share.get("costTl").decimalValue();
        }
      }
    }
    return BigDecimal.ZERO;
  }

  /** Tur boyunca (ve bugüne dek) USD = 40 TL günlük elle kur. */
  private void usdRate(World w) {
    update(
        w,
        "insert into %s.daily_rate_override (id, rate_date, currency, rate, set_by, set_at,"
            + " created_by, created_at, updated_by, updated_at, deleted)"
            + " select gen_random_uuid(), d::date, 'USD', 40, 'test', now(), 'test', now(), 'test',"
            + " now(), false from generate_series(?::date, ?::date, interval '1 day') d",
        TODAY.minusDays(70).toString(),
        TODAY.plusDays(2).toString());
  }

  private String vehicle(World w, String plate, String kind, String branch) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", kind);
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    body.put("branchId", branch);
    String id = id(sendJson(w.t(), null, post("/api/v1/fleet/vehicles"), body));
    if (!"TRAILER".equals(kind)) {
      for (String type : List.of("INSPECTION", "TRAFFIC_INSURANCE")) {
        document(w, "VEHICLE", id, type);
      }
    }
    return id;
  }

  private String driver(World w, String code) throws Exception {
    String id =
        id(
            sendJson(
                w.t(),
                null,
                post("/api/v1/fleet/drivers"),
                Map.of(
                    "code",
                    code,
                    "fullName",
                    "Sürücü " + code,
                    "status",
                    "ACTIVE",
                    "branchId",
                    w.a1())));
    for (String type : List.of("LICENSE", "SRC", "PSYCHOTECHNIC")) {
      document(w, "DRIVER", id, type);
    }
    return id;
  }

  private void document(World w, String subject, String id, String type) throws Exception {
    sendJson(
            w.t(),
            null,
            post("/api/v1/fleet/" + subject + "/" + id + "/documents"),
            Map.of("docType", type, "expiresOn", FAR))
        .andExpect(status().isCreated());
  }

  /** USD navlunlu sefer; ilk etap çekici + şoföre atanır. */
  private String shipment(
      World w, UUID customer, String net, LocalDate pickup, String truck, String driver)
      throws Exception {
    Instant at = pickup.atTime(9, 0).atZone(TENANT_ZONE).toInstant();
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer.toString());
    body.put("branchId", w.a1());
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İstanbul");
    body.put("destination", "Moskova");
    body.put("plannedPickup", at.toString());
    body.put("plannedDelivery", at.plus(2, ChronoUnit.DAYS).toString());
    body.put("currency", "USD");
    body.put("manualNet", net);
    body.put("cargo", List.of(Map.of("description", "Yük", "weightKg", "5000")));
    JsonNode trip =
        body(
            sendJson(w.t(), null, post(SHIPMENT + "/shipments"), body)
                .andExpect(status().isCreated()));
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/legs/" + trip.get("legs").get(0).get("id").asText() + "/assign"),
            Map.of("vehicleId", truck, "driverId", driver))
        .andExpect(status().isOk());
    return trip.get("id").asText();
  }

  private void entitlement(World w, String tour, String kind, String amount, boolean company)
      throws Exception {
    sendJson(
            w.t(),
            null,
            post(TOURS + "/" + tour + "/entitlements"),
            Map.of(
                "kind", kind,
                "money", Map.of("amount", amount, "currency", "USD"),
                "paidByCompany", company))
        .andExpect(status().isCreated());
  }

  private void driverExpense(
      World w,
      String driver,
      String shipment,
      LocalDate date,
      String amount,
      String currency,
      String text) {
    Map<String, Object> row = new HashMap<>();
    row.put("driver_id", UUID.fromString(driver));
    if (shipment != null) {
      row.put("shipment_id", UUID.fromString(shipment));
    }
    row.put("kind", "OTHER");
    row.put("amount", new BigDecimal(amount));
    row.put("currency", currency);
    row.put("expense_date", date);
    row.put("description", text);
    row.put("status", "APPROVED");
    row.put("channel", "OFFICE");
    row.put("branch_id", UUID.fromString(w.a1()));
    row.put("company_id", w.companyAId());
    insert(w, "driver_expense", row);
  }

  private void fuel(
      World w,
      String vehicle,
      String kind,
      LocalDate date,
      String liters,
      String amount,
      String currency,
      String station) {
    Map<String, Object> row = new HashMap<>();
    row.put("vehicle_id", UUID.fromString(vehicle));
    row.put("kind", kind);
    row.put("expense_date", date);
    row.put("amount", new BigDecimal(amount));
    row.put("currency", currency);
    row.put("tl_amount", new BigDecimal(amount).multiply(new BigDecimal("40")));
    row.put("branch_id", UUID.fromString(w.a1()));
    row.put("company_id", w.companyAId());
    // UTTS kartı yalnız FUEL (vehicle_expense_utts_ck); AdBlue kasadan.
    row.put("paid_by", "FUEL".equals(kind) ? "UTTS" : "FUND");
    row.put("liters", new BigDecimal(liters));
    row.put("station", station);
    row.put("partial_fill", false);
    row.put("created_at", Timestamp.from(Instant.now()));
    insert(w, "vehicle_expense", row);
  }

  private Map<String, Object> fixedBody(
      String scope, String vehicle, String driver, String kind, String amount, String period) {
    Map<String, Object> body = new HashMap<>();
    body.put("scope", scope);
    if (vehicle != null) {
      body.put("vehicleId", vehicle);
    }
    if (driver != null) {
      body.put("driverId", driver);
    }
    body.put("kind", kind);
    body.put("label", kind + " payı");
    body.put("money", Map.of("amount", amount, "currency", "USD"));
    body.put("period", period);
    body.put("validFrom", TODAY.minusDays(365).toString());
    return body;
  }

  private String fixedCost(
      World w,
      String scope,
      String vehicle,
      String driver,
      String kind,
      String amount,
      String period)
      throws Exception {
    return id(
        sendJson(
            w.t(), null, post(FIXED), fixedBody(scope, vehicle, driver, kind, amount, period)));
  }

  /** Ofisten USD avans; ödeme anı tur içine çekilir. */
  private void advance(World w, String driver, String fund, String amount, LocalDate paidOn)
      throws Exception {
    JsonNode given =
        body(
            sendJson(
                    w.t(),
                    null,
                    post("/api/v1/fleet/drivers/" + driver + "/advances"),
                    Map.of(
                        "branchId", w.a1(),
                        "fundAccountId", fund,
                        "money", Map.of("amount", amount, "currency", "USD"),
                        "date", paidOn.toString()))
                .andExpect(status().isCreated()));
    update(
        w,
        "update %s.driver_advance_request set paid_at = ? where id = ?::uuid",
        Timestamp.from(paidOn.atTime(10, 0).atZone(TENANT_ZONE).toInstant()),
        given.get("requestId").asText());
  }
}
