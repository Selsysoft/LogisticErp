package org.ece.blackrose.shipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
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
 * P9-B2 (DA-1 1.17, R.15): durak sınırı (en çok 3), durakta müşteriye yazılacak masraf ve bekleme
 * (saat × saat ücreti). Bekleme ve durak masrafı sefer alacağına eklenir, kârlılık gelirine girer,
 * tek seferli ve toplu faturada ayrı kalem olur; cariye yine fatura başına tek kayıt yazılır.
 */
class StopChargeWaitingIT extends SettlementTestSupport {

  private static final String SHIPMENT = "/api/v1/shipment";
  private static final String BULK = SHIPMENT + "/freight-invoices/bulk";

  @Test
  void enCokUcDurakDorduncuDurak422() throws Exception {
    World w = world("sc1");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    Map<String, Object> body = tripBody(w, customer, w.a1());
    body.remove("origin");
    body.remove("destination");
    body.put(
        "stops",
        List.of(
            stop("PICKUP", "Gebze", null),
            stop("DELIVERY", "Ankara", null),
            stop("DELIVERY", "Konya", null),
            stop("DELIVERY", "Kayseri", null)));
    expect(sendJson(w.t(), null, post(SHIPMENT + "/shipments"), body), 422, "STOP_LIMIT_EXCEEDED");

    body.put(
        "stops",
        List.of(
            stop("PICKUP", "Gebze", null),
            stop("DELIVERY", "Ankara", "150"),
            stop("DELIVERY", "Konya", null)));
    JsonNode created =
        body(
            sendJson(w.t(), null, post(SHIPMENT + "/shipments"), body)
                .andExpect(status().isCreated()));
    String id = created.get("id").asText();
    JsonNode charged = created.get("stops").get(1);
    assertThat(new BigDecimal(charged.get("charge").get("amount").asText()))
        .isEqualByComparingTo("150");
    assertThat(charged.get("charge").get("currency").asText()).isEqualTo("TRY");
    assertThat(charged.get("chargeDescription").asText()).isEqualTo("Hamaliye");
    assertThat(created.get("stops").get(0).get("charge").isNull()).isTrue();
    assertThat(new BigDecimal(created.get("stopCharges").get("amount").asText()))
        .isEqualByComparingTo("150");
    assertThat(new BigDecimal(created.get("receivable").get("amount").asText()))
        .isEqualByComparingTo("1150");

    expect(
        sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/shipments/" + id + "/stops"),
            stop("DELIVERY", "Sivas", null)),
        422,
        "STOP_LIMIT_EXCEEDED");

    // Para birimi seferinkinden farklı: 422; negatif tutar: 400.
    Map<String, Object> foreign = stop("DELIVERY", "Sivas", "50");
    foreign.put("chargeCurrency", "EUR");
    String stopId = created.get("stops").get(2).get("id").asText();
    expect(
        sendJson(w.t(), null, put(SHIPMENT + "/stops/" + stopId), foreign),
        422,
        "STOP_CHARGE_CURRENCY_MISMATCH");
    sendJson(
            w.t(),
            null,
            put(SHIPMENT + "/stops/" + stopId + "/charge"),
            Map.of("amount", "-5", "currency", "TRY"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void beklemeSeferAlacaginaVeToplucFaturayaKalemOlarakEklenir() throws Exception {
    World w = world("sc2");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    String trip = trip(w, customer, w.a1(), "150");
    String other = trip(w, customer, w.a1(), null);

    // Saat ya da ücret tek başına verilemez.
    expect(
        sendJson(
            w.t(), null, put(SHIPMENT + "/shipments/" + trip + "/waiting"), Map.of("hours", "5")),
        400,
        "WAITING_INCOMPLETE");
    JsonNode detail =
        body(
            sendJson(
                    w.t(),
                    null,
                    put(SHIPMENT + "/shipments/" + trip + "/waiting"),
                    Map.of("hours", "5", "hourlyRate", "400"))
                .andExpect(status().isOk()));
    assertThat(detail.get("waitingHours").decimalValue()).isEqualByComparingTo("5");
    assertThat(new BigDecimal(detail.get("waitingHourlyRate").get("amount").asText()))
        .isEqualByComparingTo("400");
    assertThat(new BigDecimal(detail.get("waitingAmount").get("amount").asText()))
        .isEqualByComparingTo("2000");
    // Sefer alacağı = navlun 1000 + bekleme 2000 + durak masrafı 150.
    assertThat(new BigDecimal(detail.get("receivable").get("amount").asText()))
        .isEqualByComparingTo("3150");
    assertThat(changeLogFields(w, trip)).contains("waitingHours");

    // Kârlılık (tahmini): bekleme ve durak masrafı gelirdir.
    assertThat(profit(w, trip).get("revenueTl").decimalValue()).isEqualByComparingTo("3150");

    // R.15 sefer raporu (teklif aşamasındaki sefer rapora girmez): saat, ücret ve tutar görünür.
    plan(w, trip);
    JsonNode row = reportRow(w, null, trip);
    assertThat(row.get("waitingHours").decimalValue()).isEqualByComparingTo("5");
    assertThat(row.get("waitingHourlyRate").decimalValue()).isEqualByComparingTo("400");
    assertThat(row.get("waitingAmount").decimalValue()).isEqualByComparingTo("2000");
    assertThat(row.get("stopCharges").decimalValue()).isEqualByComparingTo("150");
    assertThat(row.get("currency").asText()).isEqualTo("TRY");

    deliver(w, trip);
    deliver(w, other);
    JsonNode candidates =
        body(
            send(
                    w.t(),
                    null,
                    get(SHIPMENT + "/shipments/uninvoiced")
                        .param("accountId", customer.toString())
                        .param("companyId", w.companyA())
                        .param("currency", "TRY"))
                .andExpect(status().isOk()));
    for (JsonNode candidate : candidates.get("shipments")) {
      if (trip.equals(candidate.get("id").asText())) {
        assertThat(new BigDecimal(candidate.get("charges").get("amount").asText()))
            .isEqualByComparingTo("2150");
      }
    }

    // Teslimden sonra da bekleme düzeltilir (fatura kesilene kadar).
    sendJson(
            w.t(),
            null,
            put(SHIPMENT + "/shipments/" + trip + "/waiting"),
            Map.of("hours", "5", "hourlyRate", "400"))
        .andExpect(status().isOk());

    Map<String, Object> request = new HashMap<>();
    request.put("accountId", customer.toString());
    request.put("companyId", w.companyA());
    request.put("currency", "TRY");
    request.put("number", "BK-0001");
    request.put("invoiceDate", TODAY.toString());
    request.put("dueDate", TODAY.plusDays(30).toString());
    request.put("shipmentIds", List.of(trip, other));
    request.put("rebillShareIds", List.of());
    JsonNode invoice =
        body(sendJson(w.t(), null, post(BULK), request).andExpect(status().isCreated()));
    // 2 × 1000 navlun + 2000 bekleme + 150 durak masrafı.
    assertThat(new BigDecimal(invoice.get("net").get("amount").asText()))
        .isEqualByComparingTo("4150");
    assertThat(accountNet(w, customer)).isEqualByComparingTo("4150");
    assertThat(
            count(
                w,
                "select count(*) from %s.account_transaction where account_id = ?"
                    + " and deleted = false",
                customer))
        .isEqualTo(1);

    JsonNode lines =
        body(
            send(w.t(), null, get(SHIPMENT + "/invoices/" + invoice.get("id").asText() + "/lines"))
                .andExpect(status().isOk()));
    assertThat(lines).hasSize(4);
    List<String> kinds = new ArrayList<>();
    for (JsonNode line : lines) {
      if (!line.get("chargeKind").isNull()) {
        kinds.add(line.get("chargeKind").asText());
        assertThat(line.get("chargeShipmentId").asText()).isEqualTo(trip);
        if ("WAITING".equals(line.get("chargeKind").asText())) {
          assertThat(new BigDecimal(line.get("net").get("amount").asText()))
              .isEqualByComparingTo("2000");
          // Saat ücreti açıklamada yok (FINANCIAL_VIEW'siz kullanıcıya sızmaz); tutar alanında.
          assertThat(line.get("description").asText()).contains("5 saat").doesNotContain("400");
        } else {
          assertThat(new BigDecimal(line.get("net").get("amount").asText()))
              .isEqualByComparingTo("150");
          assertThat(line.get("description").asText()).contains("Hamaliye");
        }
      }
    }
    assertThat(kinds).containsExactlyInAnyOrder("WAITING", "STOP_CHARGE");
    // Faturalı gelir aynı kalır; fatura sonrası bekleme değişmez.
    assertThat(profit(w, trip).get("revenueTl").decimalValue()).isEqualByComparingTo("3150");
    assertThat(profit(w, trip).get("invoiced").asBoolean()).isTrue();
    expect(
        sendJson(
            w.t(),
            null,
            put(SHIPMENT + "/shipments/" + trip + "/waiting"),
            Map.of("hours", "1", "hourlyRate", "1")),
        422,
        "CHARGE_NOT_EDITABLE");

    // İptal: kalemler serbest kalır, sefer yeniden faturalanabilir ve tutarlar korunur.
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/invoices/" + invoice.get("id").asText() + "/cancel"),
            Map.of("date", TODAY.toString()))
        .andExpect(status().isOk());
    assertThat(accountNet(w, customer)).isEqualByComparingTo("0");
    assertThat(profit(w, trip).get("revenueTl").decimalValue()).isEqualByComparingTo("3150");
  }

  @Test
  void tekSeferliFaturadaBeklemeVeDurakMasrafiKalemOlur() throws Exception {
    World w = world("sc3");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    String trip = trip(w, customer, w.a1(), "150");
    sendJson(
            w.t(),
            null,
            put(SHIPMENT + "/shipments/" + trip + "/waiting"),
            Map.of("hours", "5", "hourlyRate", "400"))
        .andExpect(status().isOk());
    deliver(w, trip);
    JsonNode invoice =
        body(
            sendJson(
                    w.t(),
                    null,
                    post(SHIPMENT + "/shipments/" + trip + "/invoice"),
                    Map.of(
                        "invoiceDate", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString()))
                .andExpect(status().isCreated()));
    assertThat(new BigDecimal(invoice.get("net").get("amount").asText()))
        .isEqualByComparingTo("3150");
    assertThat(accountNet(w, customer)).isEqualByComparingTo("3150");
    JsonNode lines =
        body(
            send(w.t(), null, get(SHIPMENT + "/invoices/" + invoice.get("id").asText() + "/lines"))
                .andExpect(status().isOk()));
    assertThat(lines.findValuesAsText("chargeKind"))
        .containsExactlyInAnyOrder("WAITING", "STOP_CHARGE");
    assertThat(profit(w, trip).get("revenueTl").decimalValue()).isEqualByComparingTo("3150");
  }

  @Test
  void yetkiMaliMaskeVeKapsam() throws Exception {
    World w = world("sc4");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    String a1Trip = trip(w, customer, w.a1(), "150");
    String a2Trip = trip(w, customer, w.a2(), null);
    sendJson(
            w.t(),
            null,
            put(SHIPMENT + "/shipments/" + a1Trip + "/waiting"),
            Map.of("hours", "5", "hourlyRate", "400"))
        .andExpect(status().isOk());

    role(w, "GOREN", List.of("SHIPMENT_VIEW", "REPORT_VIEW"));
    role(w, "SEVKMALSIZ", List.of("SHIPMENT_VIEW", "SHIPMENT_DISPATCH", "REPORT_VIEW"));
    String viewer = userWithRole(w, "goren", "GOREN");
    String blind = userWithRole(w, "malsiz", "SEVKMALSIZ");
    String limited = limitedUser(w, "sube", "OPERATIONS", List.of(w.a2()));

    // Sevk izni yok: 403.
    sendJson(
            w.t(),
            viewer,
            put(SHIPMENT + "/shipments/" + a1Trip + "/waiting"),
            Map.of("hours", "1", "hourlyRate", "1"))
        .andExpect(status().isForbidden());
    String stopId = stopIdOf(w, a1Trip, 2);
    sendJson(
            w.t(),
            viewer,
            put(SHIPMENT + "/stops/" + stopId + "/charge"),
            Map.of("amount", "10", "currency", "TRY"))
        .andExpect(status().isForbidden());

    // FINANCIAL_VIEW yok: saat görünür, tutarlar boş.
    JsonNode masked =
        body(send(w.t(), blind, get(SHIPMENT + "/shipments/" + a1Trip)).andExpect(status().isOk()));
    assertThat(masked.get("waitingHours").decimalValue()).isEqualByComparingTo("5");
    assertThat(masked.get("waitingHourlyRate").isNull()).isTrue();
    assertThat(masked.get("waitingAmount").isNull()).isTrue();
    assertThat(masked.get("stopCharges").isNull()).isTrue();
    assertThat(masked.get("receivable").isNull()).isTrue();
    assertThat(masked.get("stops").get(1).get("charge").isNull()).isTrue();
    plan(w, a1Trip);
    JsonNode blindRow = reportRow(w, blind, a1Trip);
    assertThat(blindRow.get("waitingHours").decimalValue()).isEqualByComparingTo("5");
    assertThat(blindRow.get("waitingHourlyRate").isNull()).isTrue();
    assertThat(blindRow.get("waitingAmount").isNull()).isTrue();
    assertThat(blindRow.get("stopCharges").isNull()).isTrue();
    // Maskeli kullanıcı yazabilir; yanıt yine maskeli.
    JsonNode written =
        body(
            sendJson(
                    w.t(),
                    blind,
                    put(SHIPMENT + "/stops/" + stopId + "/charge"),
                    Map.of("amount", "200", "currency", "TRY", "description", "Hamaliye 2"))
                .andExpect(status().isOk()));
    assertThat(written.get("charge").isNull()).isTrue();
    assertThat(written.get("chargeDescription").asText()).isEqualTo("Hamaliye 2");
    // Maskeli kullanıcının durak formu (masraf alanı boş) mevcut masrafı silmez.
    sendJson(w.t(), blind, put(SHIPMENT + "/stops/" + stopId), stop("DELIVERY", "Ankara 2", null))
        .andExpect(status().isOk());
    JsonNode kept =
        body(send(w.t(), null, get(SHIPMENT + "/shipments/" + a1Trip)).andExpect(status().isOk()));
    assertThat(kept.get("stops").get(1).get("name").asText()).isEqualTo("Ankara 2");
    assertThat(new BigDecimal(kept.get("stops").get(1).get("charge").get("amount").asText()))
        .isEqualByComparingTo("200");

    // LIMITED (yalnız A2): A1 seferine yazamaz, kendi seferine yazar.
    expect(
        sendJson(
            w.t(),
            limited,
            put(SHIPMENT + "/shipments/" + a1Trip + "/waiting"),
            Map.of("hours", "1", "hourlyRate", "1")),
        403,
        "BRANCH_OUT_OF_SCOPE");
    expect(
        sendJson(
            w.t(),
            limited,
            put(SHIPMENT + "/stops/" + stopId + "/charge"),
            Map.of("amount", "10", "currency", "TRY")),
        403,
        "BRANCH_OUT_OF_SCOPE");
    JsonNode own =
        body(
            sendJson(
                    w.t(),
                    limited,
                    put(SHIPMENT + "/shipments/" + a2Trip + "/waiting"),
                    Map.of("hours", "2", "hourlyRate", "100"))
                .andExpect(status().isOk()));
    assertThat(new BigDecimal(own.get("waitingAmount").get("amount").asText()))
        .isEqualByComparingTo("200");
    // Temizleme: ikisi de boş.
    JsonNode cleared =
        body(
            sendJson(
                    w.t(),
                    limited,
                    put(SHIPMENT + "/shipments/" + a2Trip + "/waiting"),
                    new HashMap<>())
                .andExpect(status().isOk()));
    assertThat(cleared.get("waitingHours").isNull()).isTrue();
    assertThat(cleared.get("waitingAmount").isNull()).isTrue();
  }

  /**
   * Bekleme tek kaynaktan alacağa girer: tarife saat ücretiyle fiyatlanmış (navlunda WAITING
   * bileşeni olan) sefere ayrıca saat × ücret beklemesi girilemez (409); bileşensiz sefere girilir.
   */
  @Test
  void tarifeBeklemesiFiyattaysaAyriBeklemeGirilmez() throws Exception {
    World w = world("sc5");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    Map<String, Object> tariffBody = new HashMap<>();
    tariffBody.put("code", "TB1");
    tariffBody.put("name", "Bekleme tarifesi");
    tariffBody.put("currency", "TRY");
    tariffBody.put("validFrom", TODAY.minusDays(10).toString());
    tariffBody.put("active", true);
    tariffBody.put("waitingHourlyFee", "100");
    String tariff = id(sendJson(w.t(), null, post("/api/v1/crm/tariffs"), tariffBody));
    sendJson(
            w.t(),
            null,
            post("/api/v1/crm/tariffs/" + tariff + "/lines"),
            Map.of(
                "kind",
                "ROUTE",
                "origin",
                "İstanbul",
                "destination",
                "Ankara",
                "unit",
                "TRIP",
                "unitPrice",
                "5000"))
        .andExpect(status().isCreated());

    Map<String, Object> priced = tripBody(w, customer, w.a1());
    priced.remove("manualNet");
    priced.put("tariffId", tariff);
    priced.put("waitingHours", "3");
    JsonNode created =
        body(
            sendJson(w.t(), null, post(SHIPMENT + "/shipments"), priced)
                .andExpect(status().isCreated()));
    List<String> codes = created.get("breakdown").get("components").findValuesAsText("code");
    assertThat(codes).contains("WAITING");
    String trip = created.get("id").asText();
    expect(
        sendJson(
            w.t(),
            null,
            put(SHIPMENT + "/shipments/" + trip + "/waiting"),
            Map.of("hours", "3", "hourlyRate", "100")),
        409,
        "WAITING_ALREADY_PRICED");
    // Temizleme her zaman serbest.
    sendJson(w.t(), null, put(SHIPMENT + "/shipments/" + trip + "/waiting"), new HashMap<>())
        .andExpect(status().isOk());

    // Bekleme fiyata girmemişse (saat gönderilmeden fiyatlanan sefer) ayrı kalem girilir.
    Map<String, Object> plain = tripBody(w, customer, w.a1());
    plain.remove("manualNet");
    plain.put("tariffId", tariff);
    String other =
        body(sendJson(w.t(), null, post(SHIPMENT + "/shipments"), plain)
                .andExpect(status().isCreated()))
            .get("id")
            .asText();
    JsonNode detail =
        body(
            sendJson(
                    w.t(),
                    null,
                    put(SHIPMENT + "/shipments/" + other + "/waiting"),
                    Map.of("hours", "3", "hourlyRate", "100"))
                .andExpect(status().isOk()));
    assertThat(new BigDecimal(detail.get("waitingAmount").get("amount").asText()))
        .isEqualByComparingTo("300");
  }

  // --- yardımcılar

  private void role(World w, String code, List<String> permissions) throws Exception {
    sendJson(
            w.t(),
            null,
            post("/api/v1/identity/roles"),
            Map.of(
                "code",
                code,
                "name",
                code,
                "priority",
                5,
                "landingPath",
                "/dashboard",
                "permissions",
                permissions))
        .andExpect(status().isCreated());
  }

  private String stopIdOf(World w, String trip, int sequence) throws Exception {
    JsonNode detail =
        body(send(w.t(), null, get(SHIPMENT + "/shipments/" + trip)).andExpect(status().isOk()));
    return detail.get("stops").get(sequence - 1).get("id").asText();
  }

  private List<String> changeLogFields(World w, String trip) throws Exception {
    return body(send(w.t(), null, get(SHIPMENT + "/shipments/" + trip + "/change-log"))
            .andExpect(status().isOk()))
        .findValuesAsText("field");
  }

  private JsonNode profit(World w, String trip) throws Exception {
    return body(
        send(w.t(), null, get(SHIPMENT + "/shipments/" + trip + "/profit"))
            .andExpect(status().isOk()));
  }

  private JsonNode reportRow(World w, String token, String trip) throws Exception {
    JsonNode report =
        body(
            send(
                    w.t(),
                    token,
                    get("/api/v1/reports/trips")
                        .param("from", TODAY.minusDays(10).toString())
                        .param("to", TODAY.plusDays(10).toString()))
                .andExpect(status().isOk()));
    for (JsonNode row : report.get("rows")) {
      if (trip.equals(row.get("shipmentId").asText())) {
        return row;
      }
    }
    throw new AssertionError("Satır yok: " + trip);
  }

  private void plan(World w, String trip) throws Exception {
    sendJson(
            w.t(),
            null,
            post(SHIPMENT + "/shipments/" + trip + "/status"),
            Map.of("status", "PLANNED"))
        .andExpect(status().isOk());
  }

  private void deliver(World w, String trip) throws Exception {
    String base = SHIPMENT + "/shipments/" + trip;
    String current =
        body(send(w.t(), null, get(base)).andExpect(status().isOk())).get("status").asText();
    List<String> path = List.of("PLANNED", "LOADED", "IN_TRANSIT");
    for (String target : path.subList(path.indexOf(current) + 1, path.size())) {
      sendJson(w.t(), null, post(base + "/status"), Map.of("status", target))
          .andExpect(status().isOk());
    }
    sendJson(
            w.t(),
            null,
            post(base + "/pod"),
            Map.of("recipientName", "Teslim Alan", "deliveredAt", Instant.now().toString()))
        .andExpect(status().isOk());
    sendJson(w.t(), null, post(base + "/status"), Map.of("status", "DELIVERED"))
        .andExpect(status().isOk());
  }

  private static Map<String, Object> stop(String kind, String name, String charge) {
    Map<String, Object> stop = new HashMap<>();
    stop.put("kind", kind);
    stop.put("name", name);
    stop.put("city", name);
    if (charge != null) {
      stop.put("chargeAmount", charge);
      stop.put("chargeDescription", "Hamaliye");
    }
    return stop;
  }

  private Map<String, Object> tripBody(World w, UUID customer, String branch) {
    Instant start = Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer.toString());
    body.put("branchId", branch);
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", start.toString());
    body.put("plannedDelivery", start.plus(2, ChronoUnit.DAYS).toString());
    body.put("manualNet", "1000");
    body.put("currency", "TRY");
    body.put("cargo", List.of(Map.of("description", "Kumaş", "weightKg", "500")));
    // Başka iş yerindeki aynı gün/müşteri/güzergâh bilinçli (P9-B5 uyarısı onaylı).
    body.put("confirmDuplicate", true);
    return body;
  }

  /** Taşeronlu sefer; {@code charge} doluysa 2. durakta müşteriye yazılacak masraf. */
  private String trip(World w, UUID customer, String branch, String charge) throws Exception {
    Map<String, Object> body = tripBody(w, customer, branch);
    body.put(
        "stops",
        List.of(
            stop("PICKUP", "İstanbul", null),
            stop("DELIVERY", "Ankara", charge),
            stop("DELIVERY", "Konya", null)));
    JsonNode shipment =
        body(
            sendJson(w.t(), null, post(SHIPMENT + "/shipments"), body)
                .andExpect(status().isCreated()));
    String leg = shipment.get("legs").get(0).get("id").asText();
    Map<String, Object> assign = new HashMap<>();
    assign.put("carrierAccountId", account(w, AccountType.CARRIER, null).toString());
    assign.put("carrierCost", Map.of("amount", "400", "currency", "TRY"));
    assign.put("carrierPlate", "34SC" + Long.toString(System.nanoTime() % 1000));
    sendJson(w.t(), null, post(SHIPMENT + "/legs/" + leg + "/assign"), assign)
        .andExpect(status().isOk());
    return shipment.get("id").asText();
  }
}
