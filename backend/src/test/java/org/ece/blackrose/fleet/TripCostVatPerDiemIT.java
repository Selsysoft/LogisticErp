package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * P9-B3 (1.20): sefer giderinde net + KDV ayrı (brüt = net + KDV; kâr net üzerinden, cariye brüt),
 * komisyon gider türü ve kâr kartında gider türü kırılımı (toplamı = gider); harcırah türlü giderde
 * etap sürücüsünün carisi kendiliğinden; onaylı harcırahla (P8-B3) çift sayım yok.
 */
class TripCostVatPerDiemIT extends DriverAdvanceSupport {

  private static final String SHIPMENTS = "/api/v1/shipment/shipments/";
  private static final String COSTS = "/api/v1/shipment/costs/";

  @Autowired JdbcTemplate jdbc;
  @Autowired TenantRepository tenants;

  @Test
  void netKdvSaklanirKarNettenKomisyonKirilimiToplamaEsit() throws Exception {
    World w = world("vat1");
    String driver = driverRecord(w.t(), "VD", w.branch());
    String supplier = supplier(w, "T1");
    String trip = trip(w, driver, "34 VT 01", noon(TODAY), noon(TODAY.plusDays(1)));

    // Oranla: 1000 net + %20 KDV = 1200 brüt; TL karşılığı net.
    JsonNode fuel =
        body(
            owner(
                    w.t(),
                    post(SHIPMENTS + trip + "/costs"),
                    cost("FUEL", supplier, "1000", "20", null))
                .andExpect(status().isCreated()));
    assertThat(new BigDecimal(fuel.get("vatRate").asText())).isEqualByComparingTo("20");
    assertThat(new BigDecimal(fuel.get("vatAmount").asText())).isEqualByComparingTo("200");
    assertThat(new BigDecimal(fuel.get("grossAmount").asText())).isEqualByComparingTo("1200");
    assertThat(new BigDecimal(fuel.get("money").get("amount").asText()))
        .isEqualByComparingTo("1000");
    assertThat(new BigDecimal(fuel.get("tlAmount").asText())).isEqualByComparingTo("1000");

    // Tutarla: komisyon 300 net + 60 KDV; oran tutardan.
    JsonNode commission =
        body(
            owner(
                    w.t(),
                    post(SHIPMENTS + trip + "/costs"),
                    cost("COMMISSION", supplier, "300", null, "60"))
                .andExpect(status().isCreated()));
    assertThat(commission.get("kind").asText()).isEqualTo("COMMISSION");
    assertThat(new BigDecimal(commission.get("vatRate").asText())).isEqualByComparingTo("20");
    assertThat(new BigDecimal(commission.get("grossAmount").asText())).isEqualByComparingTo("360");

    // KDV'siz eski davranış: net = tutar, KDV 0.
    JsonNode toll =
        body(
            owner(
                    w.t(),
                    post(SHIPMENTS + trip + "/costs"),
                    cost("TOLL", supplier, "50.5", null, null))
                .andExpect(status().isCreated()));
    assertThat(new BigDecimal(toll.get("vatRate").asText())).isEqualByComparingTo("0");
    assertThat(new BigDecimal(toll.get("vatAmount").asText())).isEqualByComparingTo("0");
    assertThat(new BigDecimal(toll.get("grossAmount").asText())).isEqualByComparingTo("50.5");

    // Doğrulama: oran 0–100.
    owner(w.t(), post(SHIPMENTS + trip + "/costs"), cost("FUEL", supplier, "10", "150", null))
        .andExpect(status().isBadRequest());
    owner(w.t(), post(SHIPMENTS + trip + "/costs"), cost("FUEL", supplier, "10", null, "-1"))
        .andExpect(status().isBadRequest());
    // Yetki: izinsiz kullanıcı gider ekleyemez.
    String viewer = userWith(w.t(), "goren", Set.of("SHIPMENT_VIEW", "FINANCIAL_VIEW"));
    as(w.t(), viewer, post(SHIPMENTS + trip + "/costs"), cost("FUEL", supplier, "10", "20", null))
        .andExpect(status().isForbidden());

    // Saklanan kolonlar.
    assertThat(
            jdbc.queryForObject(
                ("select vat_rate from \"%s\".trip_cost where id = ?::uuid").formatted(schema(w)),
                BigDecimal.class,
                fuel.get("id").asText()))
        .isEqualByComparingTo("20");

    // Kâr net üzerinden; kırılım toplamı = toplam gider.
    JsonNode profit = profit(w, trip);
    assertThat(profit.get("costTl").decimalValue()).isEqualByComparingTo("1350.50");
    Map<String, BigDecimal> byKind = breakdown(profit);
    assertThat(byKind)
        .containsOnlyKeys("FUEL", "COMMISSION", "TOLL")
        .satisfies(
            m -> {
              assertThat(m.get("FUEL")).isEqualByComparingTo("1000");
              assertThat(m.get("COMMISSION")).isEqualByComparingTo("300");
              assertThat(m.get("TOLL")).isEqualByComparingTo("50.5");
            });
    assertThat(byKind.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add))
        .isEqualByComparingTo(profit.get("costTl").decimalValue());

    // Mali izni olmayan kullanıcıda kırılım da boş.
    String blind = userWith(w.t(), "kor", Set.of("SHIPMENT_VIEW"));
    JsonNode masked =
        body(as(w.t(), blind, get(SHIPMENTS + trip + "/profit"), null).andExpect(status().isOk()));
    assertThat(masked.get("costBreakdown").isNull()).isTrue();

    // Onay: cariye brüt (net + KDV) yazılır.
    owner(
            w.t(),
            post(COSTS + fuel.get("id").asText() + "/approve"),
            Map.of("date", TODAY.toString(), "dueDate", TODAY.plusDays(30).toString()))
        .andExpect(status().isOk());
    assertThat(
            jdbc.queryForObject(
                ("select amount from \"%s\".account_transaction where source_type = 'TRIP_COST'"
                        + " and source_id = ?::uuid and deleted = false")
                    .formatted(schema(w)),
                BigDecimal.class,
                fuel.get("id").asText()))
        .isEqualByComparingTo("1200");
  }

  @Test
  void harcirahEtapSurucusununCarisiVeOnayliHarcirahlaCiftSayimYok() throws Exception {
    World w = world("vat2");
    String driver = driverRecord(w.t(), "HD", w.branch());
    String account =
        body(owner(w.t(), get("/api/v1/fleet/drivers/" + driver), null)).get("accountId").asText();
    String trip = trip(w, driver, "34 HR 01", noon(TODAY.minusDays(3)), noon(TODAY.minusDays(2)));

    // Cari verilmeden harcırah: tek etabın sürücüsünün carisi seçilir.
    JsonNode perDiemCost =
        body(
            owner(
                    w.t(),
                    post(SHIPMENTS + trip + "/costs"),
                    cost("PER_DIEM", null, "400", null, null))
                .andExpect(status().isCreated()));
    assertThat(perDiemCost.get("accountId").asText()).isEqualTo(account);
    assertThat(profit(w, trip).get("costTl").decimalValue()).isEqualByComparingTo("400");

    // Sürücüsüz etapta cari kendiliğinden seçilemez.
    String empty = unassignedTrip(w);
    owner(w.t(), post(SHIPMENTS + empty + "/costs"), cost("PER_DIEM", null, "400", null, null))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("PER_DIEM_DRIVER_MISSING"));
    // Harcırah dışı türde cari zorunlu kalır.
    owner(w.t(), post(SHIPMENTS + empty + "/costs"), cost("FUEL", null, "400", null, null))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COST_TARGET_REQUIRED"));
    // Başka seferin etabı verilirse 404; cari elle verilirse o cari kalır.
    Map<String, Object> foreignLeg = cost("PER_DIEM", null, "400", null, null);
    foreignLeg.put("legId", java.util.UUID.randomUUID().toString());
    owner(w.t(), post(SHIPMENTS + trip + "/costs"), foreignLeg)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("LEG_NOT_FOUND"));
    JsonNode manual =
        body(
            owner(
                    w.t(),
                    post(SHIPMENTS + trip + "/costs"),
                    cost("PER_DIEM", w.customer(), "10", null, null))
                .andExpect(status().isCreated()));
    assertThat(manual.get("accountId").asText()).isEqualTo(w.customer());
    owner(w.t(), delete(COSTS + manual.get("id").asText()), null).andExpect(status().isNoContent());

    // Harcırah modülünden onay (P8-B3): aynı sürücünün carisine harcırah gideri varken onay 409;
    // aynı harcırah sürücü carisine iki kez yazılmaz (ters sıra).
    deliver(w, trip);
    Map<String, Object> approve = new HashMap<>();
    approve.put("driverId", driver);
    approve.put("amount", "500");
    approve.put("currency", "TRY");
    approve.put("date", TODAY.toString());
    owner(w.t(), post(SHIPMENTS + trip + "/per-diem/approve"), approve)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PER_DIEM_COST_EXISTS"));
    assertThat(perDiemRows(w, trip)).isZero();
    // Gider kaldırılınca onay geçer; kâr harcırahı bir kez sayar.
    owner(w.t(), delete(COSTS + perDiemCost.get("id").asText()), null)
        .andExpect(status().isNoContent());
    owner(w.t(), post(SHIPMENTS + trip + "/per-diem/approve"), approve)
        .andExpect(status().isCreated());
    JsonNode profit = profit(w, trip);
    assertThat(profit.get("costTl").decimalValue()).isEqualByComparingTo("500");
    Map<String, BigDecimal> byKind = breakdown(profit);
    assertThat(byKind).containsOnlyKeys("PER_DIEM");
    assertThat(byKind.get("PER_DIEM")).isEqualByComparingTo("500");

    // Onaylı harcırahı olan sürücünün carisine yeni harcırah gideri girilemez.
    owner(w.t(), post(SHIPMENTS + trip + "/costs"), cost("PER_DIEM", null, "100", null, null))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("PER_DIEM_ALREADY_APPROVED"));
    // Başka cariye (sürücü/cari bazında) harcırah gideri girilir ve kârda sayılır.
    owner(
            w.t(),
            post(SHIPMENTS + trip + "/costs"),
            cost("PER_DIEM", w.customer(), "10", null, null))
        .andExpect(status().isCreated());
    assertThat(profit(w, trip).get("costTl").decimalValue()).isEqualByComparingTo("510");
  }

  private long perDiemRows(World w, String trip) {
    return jdbc.queryForObject(
        ("select count(*) from \"%s\".per_diem where shipment_id = ?::uuid").formatted(schema(w)),
        Long.class,
        trip);
  }

  // --- yardımcılar

  private static Map<String, Object> cost(
      String kind, String account, String amount, String vatRate, String vatAmount) {
    Map<String, Object> body = new HashMap<>();
    body.put("kind", kind);
    if (account != null) {
      body.put("accountId", account);
    }
    body.put("money", money(amount));
    body.put("date", TODAY.toString());
    if (vatRate != null) {
      body.put("vatRate", vatRate);
    }
    if (vatAmount != null) {
      body.put("vatAmount", vatAmount);
    }
    return body;
  }

  private String supplier(World w, String code) throws Exception {
    return id(
        owner(
            w.t(),
            post("/api/v1/finance/accounts"),
            Map.of("code", code, "name", "Tedarikçi " + code, "type", "SUPPLIER")));
  }

  private String unassignedTrip(World w) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", w.customer());
    body.put("branchId", w.branch());
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", noon(TODAY).toString());
    body.put("plannedDelivery", noon(TODAY.plusDays(1)).toString());
    body.put("currency", "TRY");
    body.put("manualNet", "1000");
    body.put("cargo", List.of(Map.of("description", "Yük", "weightKg", "1000")));
    return id(owner(w.t(), post("/api/v1/shipment/shipments"), body));
  }

  private JsonNode profit(World w, String trip) throws Exception {
    return body(owner(w.t(), get(SHIPMENTS + trip + "/profit"), null).andExpect(status().isOk()));
  }

  private static Map<String, BigDecimal> breakdown(JsonNode profit) {
    Map<String, BigDecimal> result = new HashMap<>();
    for (JsonNode row : profit.get("costBreakdown")) {
      result.put(row.get("kind").asText(), row.get("costTl").decimalValue());
    }
    return result;
  }

  private void deliver(World w, String trip) throws Exception {
    for (String target : List.of("LOADED", "IN_TRANSIT")) {
      owner(w.t(), post(SHIPMENTS + trip + "/status"), Map.of("status", target))
          .andExpect(status().isOk());
    }
    owner(
            w.t(),
            post(SHIPMENTS + trip + "/pod"),
            Map.of("recipientName", "Teslim Alan", "deliveredAt", Instant.now().toString()))
        .andExpect(status().isOk());
    owner(w.t(), post(SHIPMENTS + trip + "/status"), Map.of("status", "DELIVERED"))
        .andExpect(status().isOk());
  }

  private static Instant noon(LocalDate day) {
    return day.atTime(12, 0).toInstant(ZoneOffset.UTC);
  }

  private String schema(World w) {
    return tenants.findByCode(w.t()).orElseThrow().getSchemaName();
  }
}
