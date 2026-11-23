package org.ece.blackrose.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import javax.sql.DataSource;
import org.ece.blackrose.common.completeness.CountingStatementInspector;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;

/**
 * P6-B6 (11.25, 11.26) finans tutarlılığı: çek önizlemesinde kaydı etkilemeyen alanlar zorunlu
 * değil, eşzamanlı ödeme cari kilidiyle sıraya girer (500 yok), Türkçe İ/ı aramada eşleşir, kur
 * farkı raporu satır sayısından bağımsız sabit sorgu sayısıyla çalışır ve V68 etap başına tek etkin
 * taşeron satırını zorlar (dolu kiracıda çift satır varsa açık hata).
 */
@TestPropertySource(
    properties =
        "spring.jpa.properties.hibernate.session_factory.statement_inspector="
            + "org.ece.blackrose.common.completeness.CountingStatementInspector")
class FinanceConsistencyIT extends AccountTestSupport {

  private static final String AUDIT = "'mig', now(), 'mig', now()";
  private static final Instant START =
      Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

  @Autowired DataSource dataSource;

  // --- çek önizlemesi

  @Test
  void onizlemedeCekNumarasiVeVadeZorunluDegilKayittaZorunlu() throws Exception {
    World w = world("p6c");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    Map<String, Object> body = new HashMap<>();
    body.put("method", "CHECK");
    body.put("accountId", customer.toString());
    body.put("branchId", w.a1());
    body.put("money", Map.of("amount", "100", "currency", "TRY"));
    body.put("date", TODAY.toString());
    Map<String, Object> partial = new HashMap<>();
    partial.put("kind", "CHECK");
    body.put("instrument", partial);

    sendJson(w.t(), null, post(FINANCE + "/settlements/check").param("type", "COLLECTION"), body)
        .andExpect(status().isOk());
    // Türü de henüz seçilmemiş çek bilgisiyle önizleme çalışır.
    body.put("instrument", Map.of());
    sendJson(w.t(), null, post(FINANCE + "/settlements/check").param("type", "COLLECTION"), body)
        .andExpect(status().isOk());

    body.put("instrument", partial);
    expect(sendJson(w.t(), null, post(FINANCE + "/collections"), body), 400, "VALIDATION_ERROR");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from \"%s\".settlement".formatted(w.schema()), Long.class))
        .isZero();
  }

  // --- eşzamanlı ödeme

  @Test
  void eszamanliOdemelerSirayaGirerAyniAnahtarTekKayit() throws Exception {
    World w = world("p6l");
    UUID supplier = account(w, AccountType.SUPPLIER, null);
    String key = "p6-" + UUID.randomUUID();
    List<Callable<MvcResult>> calls = new ArrayList<>();
    // Test havuzu 5 bağlantı: iki aynı anahtarlı + bir anahtarsız istek.
    calls.add(() -> pay(w, supplier, key));
    calls.add(() -> pay(w, supplier, key));
    calls.add(() -> pay(w, supplier, null));
    @SuppressWarnings("unchecked")
    Callable<MvcResult>[] all = calls.toArray(new Callable[0]);
    List<MvcResult> results = concurrently(all);

    Set<String> sameKeyIds = new HashSet<>();
    for (int i = 0; i < results.size(); i++) {
      MvcResult result = results.get(i);
      assertThat(result.getResponse().getStatus())
          .as(result.getResponse().getContentAsString())
          .isEqualTo(201);
      if (i < 2) {
        sameKeyIds.add(json.readTree(result.getResponse().getContentAsString()).get("id").asText());
      }
    }
    assertThat(sameKeyIds).hasSize(1);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from \"%s\".settlement".formatted(w.schema()), Long.class))
        .isEqualTo(2);
  }

  private MvcResult pay(World w, UUID supplier, String key) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("method", "CASH");
    body.put("accountId", supplier.toString());
    body.put("branchId", w.a1());
    body.put("fundAccountId", w.fundA1());
    body.put("money", Map.of("amount", "10", "currency", "TRY"));
    body.put("date", TODAY.toString());
    body.put("confirmWarnings", true);
    var request =
        post(FINANCE + "/payments")
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(body));
    if (key != null) {
      request.header("Idempotency-Key", key);
    }
    return send(w.t(), null, request).andReturn();
  }

  // --- Türkçe arama

  @Test
  void cariVeSeferAramasiTurkceIHarfindeEslesir() throws Exception {
    World w = world("p6tr");
    String account =
        id(
            sendJson(
                w.t(),
                null,
                post(FINANCE + "/accounts"),
                Map.of("code", "TR-1", "name", "IŞIK İNŞAAT", "type", "CUSTOMER")));
    for (String search : List.of("ışık", "IŞIK", "işık", "İNŞAAT", "inşaat")) {
      JsonNode page =
          body(
              send(w.t(), null, get(FINANCE + "/accounts").param("search", search))
                  .andExpect(status().isOk()));
      assertThat(page.get("content").findValuesAsText("id")).as(search).contains(account);
    }

    Map<String, Object> trip = new HashMap<>();
    trip.put("accountId", account);
    trip.put("branchId", w.a1());
    trip.put("origin", "Isparta");
    trip.put("destination", "İzmir");
    trip.put("plannedPickup", START.toString());
    trip.put("plannedDelivery", START.plus(2, ChronoUnit.DAYS).toString());
    trip.put("manualNet", "1000");
    trip.put("currency", "TRY");
    trip.put("cargo", List.of(Map.of("description", "Kumaş", "weightKg", "500")));
    String shipment = id(sendJson(w.t(), null, post("/api/v1/shipment/shipments"), trip));
    for (String search : List.of("ıspar", "ISPARTA", "İZMİR", "izmir")) {
      JsonNode page =
          body(
              send(w.t(), null, get("/api/v1/shipment/shipments").param("search", search))
                  .andExpect(status().isOk()));
      assertThat(page.get("content").findValuesAsText("id")).as(search).contains(shipment);
    }
  }

  // --- kur farkı raporu

  @Test
  void kurFarkiRaporuSabitSorguSayisiyla() throws Exception {
    World w = world("p6fx");
    jdbc.update(
        "insert into admin.exchange_rate (id, currency, rate_date, rate, source, created_at)"
            + " values (gen_random_uuid(), 'JPY', ?, 0.25, 'TEST', now()) on conflict do nothing",
        TODAY.minusDays(1));
    UUID customer = account(w, AccountType.CUSTOMER, null);
    jpy(w, customer, Direction.DEBIT, "1000");
    long one = reportStatements(w, 1);
    jpy(w, customer, Direction.DEBIT, "2000");
    jpy(w, customer, Direction.CREDIT, "500");
    jpy(w, account(w, AccountType.SUPPLIER, null), Direction.CREDIT, "700");
    long four = reportStatements(w, 4);
    assertThat(four).isEqualTo(one);
  }

  private long reportStatements(World w, int expectedRows) throws Exception {
    CountingStatementInspector.start();
    JsonNode report =
        body(
            send(
                    w.t(),
                    null,
                    get(FINANCE + "/reports/fx-differences")
                        .param("withRates", "true")
                        .param("valuationDate", TODAY.toString()))
                .andExpect(status().isOk()));
    long count = CountingStatementInspector.stop();
    assertThat(report.get("rows")).hasSize(expectedRows);
    return count;
  }

  private void jpy(World w, UUID account, Direction direction, String amount) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("branchId", w.a1());
    body.put("direction", direction.name());
    body.put("money", Map.of("amount", amount, "currency", "JPY"));
    body.put("date", TODAY.minusDays(3).toString());
    body.put("description", "JPY " + direction);
    body.put("exchangeRate", "0.20");
    id(sendJson(w.t(), null, post(FINANCE + "/accounts/" + account + "/transactions"), body));
  }

  // --- V68 göçü

  @Test
  void v68DoluKiracidaCiftEtkinTaseronSatiriVarsaAcikHataVerir() {
    String schema = "p6mig_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    flyway(schema, "67").migrate();
    UUID shipment = shipment(schema);
    UUID duplicated = leg(schema, shipment, 1);
    UUID single = leg(schema, shipment, 2);
    UUID carrier = carrier(schema);
    subcontract(schema, shipment, duplicated, carrier, false);
    subcontract(schema, shipment, duplicated, carrier, false);
    subcontract(schema, shipment, single, carrier, false);
    // Ters çevrilmiş (silinmiş) satır sayılmaz.
    subcontract(schema, shipment, single, carrier, true);

    assertThatThrownBy(() -> flyway(schema, "68").migrate())
        .hasMessageContaining(duplicated.toString())
        .hasMessageNotContaining(single.toString());
  }

  @Test
  void v68EtapBasinaTekEtkinTaseronSatiriVeTasimaSatiriDizini() {
    String schema = "p6mig_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    flyway(schema, "67").migrate();
    UUID shipment = shipment(schema);
    UUID leg = leg(schema, shipment, 1);
    UUID carrier = carrier(schema);
    subcontract(schema, shipment, leg, carrier, true);
    subcontract(schema, shipment, leg, carrier, false);

    flyway(schema, "68").migrate();

    assertThat(
            jdbc.queryForList(
                "select indexname from pg_indexes where schemaname = ?", String.class, schema))
        .contains("trip_cost_leg_subcontract_uq", "account_transfer_line_tx_idx");
    assertThatThrownBy(() -> subcontract(schema, shipment, leg, carrier, false))
        .hasMessageContaining("trip_cost_leg_subcontract_uq");
    // Silinmiş satır ve başka türde gider serbest.
    subcontract(schema, shipment, leg, carrier, true);
  }

  private UUID shipment(String schema) {
    String company =
        jdbc.queryForObject(
            "select id::text from " + schema + ".company where is_default", String.class);
    UUID branch = UUID.randomUUID();
    jdbc.update(
        ("insert into %s.branch (id, company_id, code, name, created_by, created_at, updated_by,"
                + " updated_at) values (?, ?::uuid, 'B1', 'Merkez', "
                + AUDIT
                + ")")
            .formatted(schema),
        branch,
        company);
    UUID customer = UUID.randomUUID();
    jdbc.update(
        ("insert into %s.account (id, code, name, type, sub_group, created_by, created_at,"
                + " updated_by, updated_at) values (?, 'M1', 'Müşteri', 'CUSTOMER', (select code"
                + " from %s.account_group where account_type = 'CUSTOMER' limit 1), "
                + AUDIT
                + ")")
            .formatted(schema, schema),
        customer);
    UUID shipment = UUID.randomUUID();
    jdbc.update(
        ("insert into %s.shipment (id, number, status, branch_id, account_id, origin, destination,"
                + " planned_pickup, planned_delivery, currency, net_amount, vat_amount,"
                + " withholding_amount, total_amount, breakdown, created_by, created_at,"
                + " updated_by, updated_at) values (?, 'S-1', 'PLANNED', ?, ?, 'A', 'B', now(),"
                + " now(), 'TRY', 1000, 0, 0, 1000, '[]', "
                + AUDIT
                + ")")
            .formatted(schema),
        shipment,
        branch,
        customer);
    return shipment;
  }

  private UUID carrier(String schema) {
    UUID carrier = UUID.randomUUID();
    jdbc.update(
        ("insert into %s.account (id, code, name, type, sub_group, created_by, created_at,"
                + " updated_by, updated_at) values (?, ?, 'Taşeron', 'SUPPLIER', (select code"
                + " from %s.account_group where account_type = 'SUPPLIER' limit 1), "
                + AUDIT
                + ")")
            .formatted(schema, schema),
        carrier,
        "T-" + carrier.toString().substring(0, 8));
    return carrier;
  }

  private UUID leg(String schema, UUID shipment, int sequence) {
    UUID leg = UUID.randomUUID();
    jdbc.update(
        ("insert into %s.shipment_leg (id, shipment_id, sequence_no, origin, destination,"
                + " planned_start, planned_end, created_by, created_at, updated_by, updated_at)"
                + " values (?, ?, ?, 'A', 'B', now(), now(), "
                + AUDIT
                + ")")
            .formatted(schema),
        leg,
        shipment,
        sequence);
    return leg;
  }

  private void subcontract(String schema, UUID shipment, UUID leg, UUID carrier, boolean reversed) {
    jdbc.update(
        ("insert into %s.trip_cost (id, shipment_id, leg_id, kind, account_id, amount, currency,"
                + " tl_amount, cost_date, status, reversed_on, deleted, created_by, created_at,"
                + " updated_by, updated_at) values (?, ?, ?, 'SUBCONTRACTOR', ?, 100, 'TRY', 100,"
                + " current_date, ?, "
                + (reversed ? "current_date, true, " : "null, false, ")
                + AUDIT
                + ")")
            .formatted(schema),
        UUID.randomUUID(),
        shipment,
        leg,
        carrier,
        reversed ? "REVERSED" : "POSTED");
  }

  private Flyway flyway(String schema, String target) {
    return Flyway.configure()
        .dataSource(dataSource)
        .schemas(schema)
        .defaultSchema(schema)
        .locations("classpath:db/migration/tenant")
        .target(target)
        .load();
  }
}
