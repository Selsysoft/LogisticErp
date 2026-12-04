package org.ece.blackrose.reporting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.ThreadStatementCounter;
import org.ece.blackrose.finance.SettlementTestSupport;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.junit.jupiter.api.Test;

/**
 * P3 Paket 16b (14_SEFER_HESABI_KARSILASTIRMA): sürücüye yazılan pay kârdan düşmez (geri kazanım),
 * sefer bağlamlı kayıtlı masrafın müşteri payı sefer gelirine girer, AdBlue ayrı tür ve depo
 * hesabına girmez, etapsız gider / sefersiz döviz sürücü masrafı / V78 harcırahı R.24'te, km oranlı
 * yakıt payı sefer kârında ve sefere bağlı yakıtla çift sayılmaz, sorgu sayısı sabit.
 */
class TripProfitCorrectionsIT extends SettlementTestSupport {

  private static final String SHIPMENT = "/api/v1/shipment";
  private static final String SHARES = "/api/v1/costs/shares";
  private static final String FLEET_REPORTS = "/api/v1/reports/fleet";
  private static final Instant START =
      Instant.now().minus(5, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES);
  private static final LocalDate FROM = tenantToday().minusDays(30);
  private static final LocalDate TO = tenantToday().plusDays(1);
  private static final String FAR = tenantToday().plusDays(400).toString();

  // ------------------------------------------------------------------ (a) HATA 2 + (d) HATA 3

  @Test
  void surucuyeYazilanPayKardanDusmezEtapsizGiderVeGeriKazanimR24te() throws Exception {
    World w = world("tpc-a");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    String truck = truck(w, "34TPA01");
    String driver = driver(w, "TA1");
    JsonNode trip = shipment(w, customer, "1000");
    String id = trip.get("id").asText();
    assign(w, trip.get("legs").get(0).get("id").asText(), truck, driver);
    // Etapsız sefer gideri (legId yok).
    String cost = addCost(w, id, "OTHER", supplier, "400", null);
    JsonNode before = card(w, null, id);
    assertThat(before.get("costTl").decimalValue()).isEqualByComparingTo("400");
    assertThat(before.get("marginTl").decimalValue()).isEqualByComparingTo("600");
    assertThat(before.get("recoveredTl").decimalValue()).isEqualByComparingTo("0");

    // %100 sürücüye: şirket tutarı sürücüden geri alır, sefer marjı gider yokmuş gibidir.
    sendJson(
            w.t(),
            null,
            put(SHARES),
            Map.of(
                "sourceType",
                "TRIP_COST",
                "sourceId",
                cost,
                "shares",
                List.of(Map.of("party", "DRIVER", "driverId", driver, "percent", "100"))))
        .andExpect(status().isOk());
    JsonNode after = card(w, null, id);
    assertThat(after.get("costTl").decimalValue()).isEqualByComparingTo("0");
    assertThat(after.get("recoveredTl").decimalValue()).isEqualByComparingTo("400");
    assertThat(after.get("marginTl").decimalValue()).isEqualByComparingTo("1000");
    assertThat(kind(after, "RECOVERED")).isEqualByComparingTo("-400");
    assertThat(kind(after, "OTHER")).isEqualByComparingTo("400");
    // Kârlılık raporu teklif (QUOTED) seferini saymaz.
    move(w, id, "PLANNED");
    JsonNode bySefer = profitReport(w, "SHIPMENT");
    assertThat(bySefer.get("marginTl").decimalValue()).isEqualByComparingTo("1000");

    // R.24: etapsız gider seferin ilk etabının aracına; sürücü payı gideri azaltan geri kazanım.
    JsonNode row = r24Row(w, truck);
    assertThat(row.get("otherTl").decimalValue()).isEqualByComparingTo("400");
    assertThat(row.get("recoveredTl").decimalValue()).isEqualByComparingTo("400");
    assertThat(row.get("expenseTl").decimalValue())
        .isEqualByComparingTo(
            sum(row, "fuelTl", "maintenanceTl", "tyreTl", "policyTl", "fineTl", "otherTl")
                .subtract(row.get("recoveredTl").decimalValue()));
    assertThat(row.get("netProfitTl").decimalValue())
        .isEqualByComparingTo(
            row.get("revenueTl").decimalValue().subtract(row.get("expenseTl").decimalValue()));

    // Mali izin yoksa yeni alanlar da boş.
    sendJson(
            w.t(),
            null,
            post("/api/v1/identity/roles"),
            Map.of(
                "code", "NOFIN",
                "name", "NOFIN",
                "priority", 5,
                "landingPath", "/dashboard",
                "permissions", List.of("SHIPMENT_VIEW", "REPORT_VIEW")))
        .andExpect(status().isCreated());
    JsonNode masked = card(w, userWithRole(w, "nofin", "NOFIN"), id);
    assertThat(masked.get("recoveredTl").isNull()).isTrue();
    assertThat(masked.get("fuelAllocatedTl").isNull()).isTrue();
  }

  // ------------------------------------------------------------------------- (b) HATA 1

  @Test
  void kayitliMasrafinMusteriPayiOnceTahminiSonraFaturaliGelirMarjDegismez() throws Exception {
    World w = world("tpc-b");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    String item = expenseItem(w, "TPCB");
    JsonNode trip = shipment(w, customer, "1000");
    String id = trip.get("id").asText();
    assign(w, trip.get("legs").get(0).get("id").asText(), truck(w, "34TPB01"), driver(w, "TB1"));
    // Net 100 + %20 KDV = 120; sefer gideri KDV hariç 100.
    String expense = expense(w, item, supplier, id, "100");
    JsonNode base = card(w, null, id);
    assertThat(base.get("costTl").decimalValue()).isEqualByComparingTo("100");
    assertThat(base.get("marginTl").decimalValue()).isEqualByComparingTo("900");

    JsonNode set =
        body(
            sendJson(
                    w.t(),
                    null,
                    put(SHARES),
                    Map.of(
                        "sourceType",
                        "EXPENSE",
                        "sourceId",
                        expense,
                        "shares",
                        List.of(
                            Map.of(
                                "party", "CUSTOMER",
                                "accountId", customer.toString(),
                                "percent", "100"))))
                .andExpect(status().isOk()));
    assertThat(set.get("shipmentId").asText()).isEqualTo(id);
    assertThat(set.get("invoiceMode").asText()).isEqualTo("REFLECTION_INVOICE");
    String share = set.get("shares").get(0).get("id").asText();

    // Yansıtma faturasından önce: müşteri payı (KDV hariç) tahmini gelirde; marj = navlun.
    JsonNode open = card(w, null, id);
    assertThat(open.get("estimatedRevenueTl").decimalValue()).isEqualByComparingTo("1100");
    assertThat(open.get("billedRevenueTl").decimalValue()).isEqualByComparingTo("0");
    assertThat(open.get("marginTl").decimalValue()).isEqualByComparingTo("1000");

    // Yansıtma faturası kesilince faturalı gelire geçer; marj değişmez.
    sendJson(w.t(), null, post(SHARES + "/" + share + "/invoice"), Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());
    JsonNode reflected = card(w, null, id);
    assertThat(reflected.get("billedRevenueTl").decimalValue()).isEqualByComparingTo("100");
    assertThat(reflected.get("estimatedRevenueTl").decimalValue()).isEqualByComparingTo("1000");
    assertThat(reflected.get("marginTl").decimalValue()).isEqualByComparingTo("1000");

    // Sefer faturası kesilince navlun da faturalı; pay ikinci kez sayılmaz.
    move(w, id, "PLANNED", "LOADED", "IN_TRANSIT");
    deliverAndInvoice(w, id);
    JsonNode invoiced = card(w, null, id);
    assertThat(invoiced.get("billedRevenueTl").decimalValue()).isEqualByComparingTo("1100");
    assertThat(invoiced.get("estimatedRevenueTl").decimalValue()).isEqualByComparingTo("0");
    assertThat(invoiced.get("marginTl").decimalValue()).isEqualByComparingTo("1000");
  }

  // ------------------------------------------------------------------------------ (c) AdBlue

  @Test
  void adBlueAracMasrafiSeferKarindanDuserDepoHesabinaGirmez() throws Exception {
    World w = world("tpc-c");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    String truck = truck(w, "34TPC01");
    String driver = driver(w, "TC1");
    JsonNode trip = shipment(w, customer, "2000");
    String id = trip.get("id").asText();
    String leg = trip.get("legs").get(0).get("id").asText();
    assign(w, leg, truck, driver);
    odometer(w, leg, "50000", "51000", TODAY.minusDays(4));
    fill(w, truck, TODAY.minusDays(5), "50000", "50", "1500");
    fill(w, truck, TODAY.minusDays(2), "51000", "300", "9000");
    JsonNode fuelBefore = fuelSummary(w, truck);

    // AdBlue: litreli araç masrafı, kasadan ödenir (V95 gider kalemi), sefere bağlanır.
    Map<String, Object> adBlue = new HashMap<>();
    adBlue.put("kind", "ADBLUE");
    adBlue.put("date", TODAY.minusDays(3).toString());
    adBlue.put("branchId", w.a1());
    adBlue.put("fundAccountId", w.fundA1());
    adBlue.put("money", Map.of("amount", "500", "currency", "TRY"));
    adBlue.put("liters", "40");
    adBlue.put("odometerKm", "50500");
    adBlue.put("shipmentId", id);
    id(sendJson(w.t(), null, post("/api/v1/fleet/vehicles/" + truck + "/expenses"), adBlue));

    JsonNode fuelAfter = fuelSummary(w, truck);
    assertThat(fuelAfter.get("totalLiters").decimalValue())
        .isEqualByComparingTo(fuelBefore.get("totalLiters").decimalValue());
    assertThat(fuelAfter.get("litersPer100Km").decimalValue())
        .isEqualByComparingTo(fuelBefore.get("litersPer100Km").decimalValue());

    JsonNode card = card(w, null, id);
    assertThat(kind(card, "ADBLUE")).isEqualByComparingTo("500");
    // Km oranlı yakıt payı (depo 9000 TL, etap tüm depo) + AdBlue.
    assertThat(card.get("fuelAllocatedTl").decimalValue()).isEqualByComparingTo("9000");
    assertThat(card.get("costTl").decimalValue()).isEqualByComparingTo("9500");
    assertThat(card.get("marginTl").decimalValue()).isEqualByComparingTo("-7500");

    // R.24: AdBlue yakıt sütununda ("Yakıt + AdBlue").
    JsonNode row = r24Row(w, truck);
    assertThat(row.get("fuelTl").decimalValue()).isEqualByComparingTo("11000");
  }

  // ------------------------------------------------------ (e) HATA 4 + V78 harcırahı R.24'te

  @Test
  void sefersizDovizSurucuMasrafiR24teTlKarsiligiyla() throws Exception {
    World w = world("tpc-e");
    String truck = truck(w, "34TPE01");
    String driver = driver(w, "TE1");
    insert(
        w,
        "daily_rate_override",
        Map.of(
            "rate_date",
            TODAY,
            "currency",
            "RUB",
            "rate",
            new BigDecimal("0.40"),
            "set_by",
            "test",
            "set_at",
            Timestamp.from(Instant.now())));
    Map<String, Object> office = new HashMap<>();
    office.put("driverId", driver);
    office.put("vehicleId", truck);
    office.put("kind", "ADBLUE");
    office.put("money", Map.of("amount", "1000", "currency", "RUB"));
    office.put("date", TODAY.toString());
    office.put("channel", "OFFICE");
    String expense = id(sendJson(w.t(), null, post(SHIPMENT + "/driver-expenses"), office));
    sendJson(w.t(), null, post(SHIPMENT + "/driver-expenses/" + expense + "/approve"), null)
        .andExpect(status().isOk());

    // Onayda cariye yazılan TL (1000 × 0,40).
    assertThat(r24Row(w, truck).get("otherTl").decimalValue()).isEqualByComparingTo("400");

    // Saklı TL yoksa masraf tarihinin kuru (toplu kur okuması).
    update(
        w,
        "update %s.account_transaction set deleted = true"
            + " where source_type = 'DRIVER_EXPENSE' and source_id = ?::uuid",
        expense);
    assertThat(r24Row(w, truck).get("otherTl").decimalValue()).isEqualByComparingTo("400");
  }

  // ------------------------------------------- (f) sefere bağlı yakıt + paylaştırma çift sayılmaz

  @Test
  void sefereBagliYakitVePaylastirmaCiftSayilmazAyarlaKapanir() throws Exception {
    World w = world("tpc-f");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    String truck = truck(w, "34TPF01");
    String driver = driver(w, "TF1");
    JsonNode tripA = shipment(w, customer, "5000");
    JsonNode tripB = shipment(w, customer, "5000");
    String a = tripA.get("id").asText();
    String b = tripB.get("id").asText();
    String legA = tripA.get("legs").get(0).get("id").asText();
    String legB = tripB.get("legs").get(0).get("id").asText();
    // Etap aralıkları atamadan önce ayrılır (aynı araç/sürücü, çakışma 409 olmasın).
    odometer(w, legA, "10000", "10400", TODAY.minusDays(4));
    odometer(w, legB, "10400", "12000", TODAY.minusDays(3));
    assign(w, legA, truck, driver);
    assign(w, legB, truck, driver);
    fill(w, truck, TODAY.minusDays(4), "10000", "50", "1500");
    // Depo 1 (10000 → 11000) kapanış alımı A seferine doğrudan bağlı: 9000 TL A'nın gideri.
    Map<String, Object> linked = new HashMap<>();
    linked.put("kind", "FUEL");
    linked.put("date", TODAY.minusDays(3).toString());
    linked.put("branchId", w.a1());
    linked.put("fundAccountId", w.fundA1());
    linked.put("money", Map.of("amount", "9000", "currency", "TRY"));
    linked.put("liters", "300");
    linked.put("odometerKm", "11000");
    linked.put("shipmentId", a);
    id(sendJson(w.t(), null, post("/api/v1/fleet/vehicles/" + truck + "/expenses"), linked));
    // Depo 2 (11000 → 12000) bağsız: 1000 TL, tamamı B etabına düşer.
    fill(w, truck, TODAY.minusDays(2), "12000", "100", "1000");

    JsonNode cardA = card(w, null, a);
    JsonNode cardB = card(w, null, b);
    assertThat(kind(cardA, "FUEL")).isEqualByComparingTo("9000");
    assertThat(cardA.get("fuelAllocatedTl").decimalValue()).isEqualByComparingTo("0");
    assertThat(cardA.get("costTl").decimalValue()).isEqualByComparingTo("9000");
    assertThat(cardB.get("fuelAllocatedTl").decimalValue()).isEqualByComparingTo("1000");
    assertThat(cardB.get("costTl").decimalValue()).isEqualByComparingTo("1000");
    // Seferlerin yakıt gideri toplamı = iki deponun alımı (çift sayım yok).
    assertThat(cardA.get("costTl").decimalValue().add(cardB.get("costTl").decimalValue()))
        .isEqualByComparingTo("10000");

    // Ayar kapalı: yalnız sefere doğrudan bağlı yakıt.
    update(w, "update %s.fleet_settings set fuel_allocation_to_trips = false");
    assertThat(card(w, null, b).get("costTl").decimalValue()).isEqualByComparingTo("0");
    assertThat(card(w, null, a).get("costTl").decimalValue()).isEqualByComparingTo("9000");
  }

  // ------------------------------------------------------------- (g) sorgu sayısı sabit

  @Test
  void karlilikListesiSorguSayisiSeferSayisindanBagimsiz() throws Exception {
    World w = world("tpc-g");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    String truck = truck(w, "34TPG01");
    String driver = driver(w, "TG1");
    // Tüm seferler tek ayda: DA-22 tursuz sabit payı ay başına sabit sorgu ekler (sefer başına
    // değil); bugüne göre geriye sayılan günler ay sınırını aşınca sayı ay sayısıyla değişirdi.
    LocalDate day =
        TODAY.getDayOfMonth() >= 8 ? TODAY.minusDays(1) : TODAY.withDayOfMonth(1).minusDays(2);
    seededTrip(w, customer, supplier, truck, driver, "20000", "20500", day.minusDays(5));
    fill(w, truck, day.minusDays(6), "20000", "50", "1500");
    fill(w, truck, day.minusDays(1), "30000", "500", "15000");
    profitList(w); // ısınma
    ThreadStatementCounter.start();
    profitList(w);
    long one = ThreadStatementCounter.stop().total();

    for (int i = 0; i < 4; i++) {
      int start = 21000 + i * 1000;
      seededTrip(
          w,
          customer,
          supplier,
          truck,
          driver,
          String.valueOf(start),
          String.valueOf(start + 500),
          day.minusDays(4L - i));
    }
    ThreadStatementCounter.start();
    JsonNode rows = profitList(w);
    long five = ThreadStatementCounter.stop().total();
    assertThat(rows).hasSize(5);
    assertThat(five).as("sorgu sayısı sabit").isEqualTo(one);
  }

  // --- yardımcılar

  private void seededTrip(
      World w,
      UUID customer,
      UUID supplier,
      String truck,
      String driver,
      String startKm,
      String endKm,
      LocalDate day)
      throws Exception {
    JsonNode trip = shipment(w, customer, "1000");
    String id = trip.get("id").asText();
    String leg = trip.get("legs").get(0).get("id").asText();
    // Her sefer ayrı gün: aynı araç/sürücü ataması çakışmaz.
    odometer(w, leg, startKm, endKm, day);
    assign(w, leg, truck, driver);
    String cost = addCost(w, id, "TOLL", supplier, "100", null);
    sendJson(
            w.t(),
            null,
            put(SHARES),
            Map.of(
                "sourceType",
                "TRIP_COST",
                "sourceId",
                cost,
                "shares",
                List.of(
                    Map.of("party", "DRIVER", "driverId", driver, "percent", "50"),
                    Map.of("party", "OURS", "percent", "50"))))
        .andExpect(status().isOk());
  }

  private JsonNode profitList(World w) throws Exception {
    return body(
        send(
                w.t(),
                null,
                get(SHIPMENT + "/reports/profit")
                    .param("from", FROM.toString())
                    .param("to", TO.toString()))
            .andExpect(status().isOk()));
  }

  private static BigDecimal kind(JsonNode card, String kind) {
    for (JsonNode share : card.get("costBreakdown")) {
      if (kind.equals(share.get("kind").asText())) {
        return share.get("costTl").decimalValue();
      }
    }
    return BigDecimal.ZERO;
  }

  private static BigDecimal sum(JsonNode row, String... fields) {
    BigDecimal total = BigDecimal.ZERO;
    for (String field : fields) {
      total = total.add(row.get(field).decimalValue());
    }
    return total;
  }

  private JsonNode card(World w, String token, String id) throws Exception {
    return body(
        send(w.t(), token, get(SHIPMENT + "/shipments/" + id + "/profit"))
            .andExpect(status().isOk()));
  }

  private JsonNode profitReport(World w, String group) throws Exception {
    return body(
        send(
                w.t(),
                null,
                get("/api/v1/reports/profitability")
                    .param("group", group)
                    .param("from", FROM.toString())
                    .param("to", TO.toString()))
            .andExpect(status().isOk()));
  }

  private JsonNode r24Row(World w, String vehicle) throws Exception {
    JsonNode report =
        body(
            send(
                    w.t(),
                    null,
                    get(FLEET_REPORTS + "/vehicle-profitability")
                        .param("from", FROM.toString())
                        .param("to", TO.toString())
                        .param("vehicleId", vehicle))
                .andExpect(status().isOk()));
    for (JsonNode row : report.get("rows")) {
      if (vehicle.equals(row.get("vehicleId").asText())) {
        return row;
      }
    }
    throw new AssertionError("R.24 satırı yok: " + vehicle);
  }

  private JsonNode fuelSummary(World w, String vehicle) throws Exception {
    return body(send(
                w.t(),
                null,
                get("/api/v1/fleet/vehicles/" + vehicle + "/fuel-allocation")
                    .param("from", FROM.toString())
                    .param("to", TODAY.toString()))
            .andExpect(status().isOk()))
        .get("summary");
  }

  private JsonNode shipment(World w, UUID customer, String net) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer.toString());
    body.put("branchId", w.a1());
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", START.toString());
    body.put("plannedDelivery", START.plus(2, ChronoUnit.DAYS).toString());
    body.put("currency", "TRY");
    body.put("manualNet", net);
    body.put("cargo", List.of(Map.of("description", "Yük", "weightKg", "5000")));
    return body(
        sendJson(w.t(), null, post(SHIPMENT + "/shipments"), body).andExpect(status().isCreated()));
  }

  private void assign(World w, String leg, String vehicle, String driver) throws Exception {
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/legs/" + leg + "/assign"),
            Map.of("vehicleId", vehicle, "driverId", driver))
        .andExpect(status().isOk());
  }

  /** Etabın sayaç aralığı ve planlanan başlangıcı (yakıt paylaştırması için). */
  private void odometer(World w, String leg, String start, String end, LocalDate day) {
    update(
        w,
        "update %s.shipment_leg set start_odometer = ?, end_odometer = ?, planned_start = ?,"
            + " planned_end = ? where id = ?::uuid",
        new BigDecimal(start),
        new BigDecimal(end),
        Timestamp.from(day.atTime(8, 0).atZone(TENANT_ZONE).toInstant()),
        Timestamp.from(day.plusDays(1).atTime(8, 0).atZone(TENANT_ZONE).toInstant()),
        leg);
  }

  /** Bağsız tam dolum (UTTS: yalnız tüketim kaydı, cari/kasa yok). */
  private void fill(World w, String vehicle, LocalDate date, String km, String liters, String tl) {
    update(
        w,
        "insert into %s.vehicle_expense (id, vehicle_id, kind, expense_date, odometer_km, amount,"
            + " currency, tl_amount, branch_id, company_id, paid_by, liters, partial_fill,"
            + " created_by, created_at, updated_by, updated_at, deleted)"
            + " values (?, ?::uuid, 'FUEL', ?, ?, ?, 'TRY', ?, ?::uuid,"
            + " (select company_id from %s.branch where id = ?::uuid), 'UTTS', ?, false,"
            + " 'test', now(), 'test', now(), false)",
        UUID.randomUUID(),
        vehicle,
        date,
        new BigDecimal(km),
        new BigDecimal(tl),
        new BigDecimal(tl),
        w.a1(),
        w.a1(),
        new BigDecimal(liters));
  }

  private String addCost(
      World w, String id, String kind, UUID supplier, String amount, String legId)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("kind", kind);
    body.put("accountId", supplier.toString());
    body.put("money", Map.of("amount", amount, "currency", "TRY"));
    body.put("date", TODAY.toString());
    if (legId != null) {
      body.put("legId", legId);
    }
    return id(sendJson(w.t(), null, post(SHIPMENT + "/shipments/" + id + "/costs"), body));
  }

  private String expense(World w, String item, UUID supplier, String shipment, String net)
      throws Exception {
    Map<String, Object> line = new HashMap<>();
    line.put("description", "Satır");
    line.put("quantity", "1");
    line.put("unitPrice", net);
    line.put("vatRate", "20");
    Map<String, Object> body = new HashMap<>();
    body.put("branchId", w.a1());
    body.put("expenseItemId", item);
    body.put("contextType", "SHIPMENT");
    body.put("shipmentId", shipment);
    body.put("paymentMethod", "ACCOUNT");
    body.put("supplierAccountId", supplier.toString());
    body.put("invoiceNumber", "F-" + UUID.randomUUID().toString().substring(0, 6));
    body.put("invoiceDate", TODAY.toString());
    body.put("documentType", "ALIS_FATURASI");
    body.put("department", "ADMIN");
    body.put("currency", "TRY");
    body.put("lines", List.of(line));
    return id(sendJson(w.t(), null, post(FINANCE + "/expenses"), body));
  }

  private void move(World w, String id, String... targets) throws Exception {
    for (String target : targets) {
      sendJson(
              w.t(),
              null,
              post(SHIPMENT + "/shipments/" + id + "/status"),
              Map.of("status", target))
          .andExpect(status().isOk());
    }
  }

  private void deliverAndInvoice(World w, String id) throws Exception {
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/shipments/" + id + "/pod"),
            Map.of(
                "recipientName", "Alıcı", "deliveredAt", START.plus(2, ChronoUnit.DAYS).toString()))
        .andExpect(status().isOk());
    move(w, id, "DELIVERED");
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/shipments/" + id + "/invoice"),
            Map.of(
                "invoiceDate", TODAY.toString(),
                "dueDate", TODAY.plusDays(20).toString()))
        .andExpect(status().isCreated());
  }

  private String truck(World w, String plate) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", "TRUCK");
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    body.put("branchId", w.a1());
    String id = id(sendJson(w.t(), null, post("/api/v1/fleet/vehicles"), body));
    for (String type : List.of("INSPECTION", "TRAFFIC_INSURANCE")) {
      document(w, "VEHICLE", id, type);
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
}
