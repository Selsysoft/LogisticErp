package org.ece.blackrose.shipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * DA-1 1.14 (sunucu): sefer listesi çoklu değerli süzgeç, sunucu sıralaması ve kaskad süzgeç
 * adetleri ({@code GET /shipments/facets}); LIMITED kullanıcı başka iş yerinin seferini ve adedini
 * görmez.
 */
class ShipmentListFilterIT extends AbstractIntegrationTest {

  private static final String LIST = "/api/v1/shipment/shipments";
  private static final String FACETS = "/api/v1/shipment/shipments/facets";
  private static final LocalDate FAR = tenantToday().plusDays(400);
  private static final Instant DAY1 =
      Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS);

  private record World(
      String t,
      String branchA,
      String branchB,
      String c1,
      String c2,
      String truck1,
      String trailer1,
      String truck2,
      String driver1,
      String s1,
      String s2,
      String s3,
      String s4,
      String s5) {}

  @Test
  void listAppliesMultiValuedFiltersAndWhitelistedSort() throws Exception {
    World w = world("slf-list");

    assertThat(ids(w, null, "statusGroup=PLANNED")).containsExactlyInAnyOrder(w.s1, w.s3, w.s5);
    assertThat(ids(w, null, "statusGroup=IN_TRANSIT")).containsExactly(w.s2);
    assertThat(ids(w, null, "statusGroup=NOT_DELIVERED"))
        .containsExactlyInAnyOrder(w.s1, w.s2, w.s3, w.s5);
    assertThat(ids(w, null, "statusGroup=CANCELLED&statusGroup=IN_TRANSIT"))
        .containsExactlyInAnyOrder(w.s2, w.s4);
    assertThat(ids(w, null, "statusGroup=PLANNED&accountId=" + w.c1))
        .containsExactlyInAnyOrder(w.s1, w.s3);
    assertThat(ids(w, null, "accountId=" + w.c1 + "&accountId=" + w.c2 + "&branchId=" + w.branchB))
        .containsExactlyInAnyOrder(w.s4, w.s5);
    // Araç süzgeci dorseyi de kapsar; birden çok araç VEYA ile birleşir.
    assertThat(ids(w, null, "vehicleId=" + w.trailer1)).containsExactly(w.s1);
    assertThat(ids(w, null, "vehicleId=" + w.trailer1 + "&vehicleId=" + w.truck2))
        .containsExactlyInAnyOrder(w.s1, w.s2);
    assertThat(ids(w, null, "driverId=" + w.driver1)).containsExactly(w.s1);
    assertThat(ids(w, null, "ownership=SUBCONTRACTED")).containsExactly(w.s5);
    assertThat(ids(w, null, "ownership=OWN")).containsExactlyInAnyOrder(w.s1, w.s2, w.s3, w.s4);
    assertThat(ids(w, null, "source=QUOTE")).isEmpty();
    assertThat(ids(w, null, "source=MANUAL")).hasSize(5);
    // Tarih aralığı yükleme tarihine göre (kiracı günü); S5 on gün sonra.
    LocalDate day = tenantDate(DAY1);
    assertThat(ids(w, null, "from=" + day + "&to=" + day.plusDays(1)))
        .containsExactlyInAnyOrder(w.s1, w.s2, w.s3, w.s4);
    assertThat(ids(w, null, "from=" + day.plusDays(5))).containsExactly(w.s5);
    // Eski tek değerli parametreler çalışmaya devam eder.
    assertThat(ids(w, null, "status=CANCELLED")).containsExactly(w.s4);

    // Sunucu sıralaması ve sayfalama.
    JsonNode page = page(w, null, "sort=plannedPickup,desc&size=2&page=0");
    assertThat(page.get("totalElements").asInt()).isEqualTo(5);
    assertThat(page.get("content").get(0).get("id").asText()).isEqualTo(w.s5);
    assertThat(page.get("content")).hasSize(2);
    List<String> byNumber = ids(w, null, "sort=status,asc&sort=number,desc");
    assertThat(byNumber.get(0)).isEqualTo(w.s4);
    assertThat(ids(w, null, "search=sv-&statusGroup=DELIVERED")).isEmpty();
    send(w.t, null, get(LIST + "?sort=breakdown,asc")).andExpect(status().isBadRequest());
    send(w.t, null, get(LIST + "?statusGroup=YOLDA")).andExpect(status().isBadRequest());
  }

  @Test
  void facetsCountWithOtherFiltersAppliedAndSearchValues() throws Exception {
    World w = world("slf-facet");

    JsonNode facets = facets(w, null, "accountId=" + w.c1);
    // Durum grubu adetleri müşteri süzgeci uygulanmış (S1, S3, S4).
    assertThat(count(facets, "statusGroup", "PLANNED")).isEqualTo(2);
    assertThat(count(facets, "statusGroup", "IN_TRANSIT")).isZero();
    assertThat(count(facets, "statusGroup", "NOT_DELIVERED")).isEqualTo(2);
    assertThat(count(facets, "statusGroup", "CANCELLED")).isEqualTo(1);
    // Kendi alanı hariç tutulur: müşteri adetleri tüm müşterileri sayar.
    assertThat(count(facets, "account", w.c1)).isEqualTo(3);
    assertThat(count(facets, "account", w.c2)).isEqualTo(2);
    assertThat(label(facets, "account", w.c1)).isEqualTo("Müşteri 1");
    assertThat(count(facets, "branch", w.branchA)).isEqualTo(2);
    assertThat(count(facets, "plate", w.trailer1)).isEqualTo(1);
    assertThat(label(facets, "plate", w.truck1)).isEqualTo("34LST01");
    assertThat(count(facets, "ownership", "OWN")).isEqualTo(3);
    assertThat(count(facets, "ownership", "SUBCONTRACTED")).isZero();
    assertThat(count(facets, "source", "MANUAL")).isEqualTo(3);

    // İki süzgeç birlikte: durum grubu PLANNED + müşteri C1 → müşteri adetleri yalnız PLANNED'ı
    // sayar.
    JsonNode both = facets(w, null, "accountId=" + w.c1 + "&statusGroup=PLANNED");
    assertThat(count(both, "account", w.c1)).isEqualTo(2);
    assertThat(count(both, "account", w.c2)).isEqualTo(1);
    assertThat(count(both, "statusGroup", "CANCELLED")).isEqualTo(1);

    // Değer araması: yalnız istenen alan döner, plaka boşluksuz karşılaştırılır.
    JsonNode plates = facets(w, null, "facet=plate&q=34 lst");
    assertThat(plates).hasSize(1);
    assertThat(plates.get(0).get("field").asText()).isEqualTo("plate");
    assertThat(plates.get(0).get("values").findValuesAsText("label"))
        .containsExactlyInAnyOrder("34LST01", "34LST91");
    send(w.t, null, get(FACETS + "?facet=unknown")).andExpect(status().isBadRequest());
    // Ad araması veritabanında harf duyarsız; % joker olarak yorumlanmaz.
    JsonNode accounts = facets(w, null, "facet=account&q=MÜŞTERİ 2");
    assertThat(accounts.get(0).get("values").findValuesAsText("value")).containsExactly(w.c2);
    assertThat(facets(w, null, "facet=account&q=%25").get(0).get("values")).isEmpty();
    JsonNode drivers = facets(w, null, "facet=driver&q=d1&statusGroup=PLANNED");
    assertThat(drivers.get(0).get("values").findValuesAsText("value")).containsExactly(w.driver1);
    assertThat(drivers.get(0).get("truncated").asBoolean()).isFalse();
    JsonNode branches = facets(w, null, "facet=branch&ownership=OWN&source=MANUAL");
    assertThat(count(branches, "branch", w.branchB)).isEqualTo(1);
    // Taşeron/özmal ve kaynak adetleri kendi süzgeçleri hariç.
    JsonNode own = facets(w, null, "ownership=SUBCONTRACTED&source=QUOTE");
    assertThat(count(own, "ownership", "OWN")).isZero();
    assertThat(count(facets(w, null, "ownership=SUBCONTRACTED"), "ownership", "OWN")).isEqualTo(4);
    assertThat(count(facets(w, null, "source=QUOTE"), "source", "MANUAL")).isEqualTo(5);
    send(w.t, null, get(FACETS + "?from=2026-02-02&to=2026-02-01"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void limitedUserSeesOnlyOwnBranchRowsAndCounts() throws Exception {
    World w = world("slf-limit");
    String limited = limitedUser(w.t, w.branchA, List.of("SHIPMENT_VIEW", "BRANCH_VIEW"));

    assertThat(ids(w, limited, "")).containsExactlyInAnyOrder(w.s1, w.s2, w.s3);
    assertThat(ids(w, limited, "accountId=" + w.c2)).containsExactly(w.s2);
    send(w.t, limited, get(LIST + "?branchId=" + w.branchB)).andExpect(status().isForbidden());

    JsonNode facets = facets(w, limited, "");
    assertThat(count(facets, "account", w.c1)).isEqualTo(2);
    assertThat(count(facets, "account", w.c2)).isEqualTo(1);
    assertThat(count(facets, "statusGroup", "CANCELLED")).isZero();
    assertThat(values(facets, "branch")).containsExactly(w.branchA);
    assertThat(values(facets, "plate")).hasSize(3);
    send(w.t, limited, get(FACETS + "?branchId=" + w.branchB)).andExpect(status().isForbidden());

    // SHIPMENT_VIEW izni olmayan kullanıcı 403.
    String noView = limitedUser(w.t, w.branchA, List.of("FLEET_VIEW"));
    send(w.t, noView, get(FACETS)).andExpect(status().isForbidden());
    send(w.t, noView, get(LIST)).andExpect(status().isForbidden());
  }

  /**
   * P4-B1b (1.14 sunucu kalanı, D-16): açan kullanıcı ve taşeron plakası süzgeç + facet, fatura ve
   * irsaliye no araması, liste satırında araç tipi.
   */
  @Test
  void creatorCarrierPlateAndDocumentNumberFiltersWithCascadeCounts() throws Exception {
    World w = world("slf-more");
    String opener =
        limitedUser(w.t, w.branchA, List.of("SHIPMENT_VIEW", "SHIPMENT_DISPATCH", "BRANCH_VIEW"));
    String s6 = shipment(w.t, opener, w.c2, w.branchA, DAY1, DAY1.plus(1, ChronoUnit.DAYS), "Tır");

    // Açan kullanıcı facet'i: e-posta değeri, ad etiketi; kaskad (müşteri süzgeci uygulanır).
    JsonNode creators = facets(w, null, "facet=createdBy");
    List<String> emails = values(creators, "createdBy");
    assertThat(emails).hasSize(2);
    String openerEmail =
        emails.stream()
            .filter(e -> "Şube".equals(label(creators, "createdBy", e)))
            .findFirst()
            .orElseThrow();
    String ownerEmail =
        emails.stream().filter(e -> !e.equals(openerEmail)).findFirst().orElseThrow();
    assertThat(count(creators, "createdBy", ownerEmail)).isEqualTo(5);
    assertThat(count(creators, "createdBy", openerEmail)).isEqualTo(1);
    JsonNode c2Only = facets(w, null, "accountId=" + w.c2);
    assertThat(count(c2Only, "createdBy", ownerEmail)).isEqualTo(2);
    assertThat(count(c2Only, "createdBy", openerEmail)).isEqualTo(1);
    // Kendi alanı hariç: açan süzgeci seçiliyken adetleri tüm açanları sayar.
    JsonNode bySelf = facets(w, null, "createdBy=" + openerEmail);
    assertThat(count(bySelf, "createdBy", ownerEmail)).isEqualTo(5);
    assertThat(count(bySelf, "account", w.c2)).isEqualTo(1);
    assertThat(ids(w, null, "createdBy=" + openerEmail)).containsExactly(s6);
    assertThat(ids(w, null, "createdBy=" + openerEmail + "&createdBy=" + ownerEmail)).hasSize(6);
    assertThat(
            facets(w, null, "facet=createdBy&q=şUB").get(0).get("values").findValuesAsText("value"))
        .containsExactly(openerEmail);

    // Taşeron plakası (etapta girilen, boşluksuz büyük harf) süzgeci ve facet'i.
    JsonNode carrier = facets(w, null, "");
    assertThat(values(carrier, "carrierPlate")).containsExactly("34TSR55");
    assertThat(count(carrier, "carrierPlate", "34TSR55")).isEqualTo(1);
    assertThat(count(facets(w, null, "accountId=" + w.c1), "carrierPlate", "34TSR55")).isZero();
    assertThat(ids(w, null, "carrierPlate=34TSR55")).containsExactly(w.s5);
    assertThat(
            facets(w, null, "facet=carrierPlate&q=34 tsr")
                .get(0)
                .get("values")
                .findValuesAsText("value"))
        .containsExactly("34TSR55");
    // Genel arama taşeron plakasını da bulur.
    assertThat(ids(w, null, "search=34TSR")).containsExactly(w.s5);

    // İrsaliye no ve fatura no araması.
    String waybill =
        body(send(w.t, null, post(LIST + "/" + w.s1 + "/documents/WAYBILL"))
                .andExpect(status().isOk()))
            .get("number")
            .asText();
    assertThat(ids(w, null, "search=" + waybill.toLowerCase(Locale.ROOT))).containsExactly(w.s1);
    assign(
        w.t,
        s6,
        Map.of("vehicleId", vehicle(w.t, "34 LST 77", "TRUCK"), "driverId", driver(w.t, "D6")));
    String invoice = deliverAndInvoice(w, s6);
    assertThat(ids(w, null, "search=" + invoice)).containsExactly(s6);
    assertThat(ids(w, null, "search=" + invoice + "&accountId=" + w.c1)).isEmpty();

    // Liste satırında araç tipi.
    JsonNode row = rowOf(page(w, null, "createdBy=" + openerEmail), s6);
    assertThat(row.get("vehicleType").asText()).isEqualTo("Tır");

    // LIMITED: başka iş yerinin açanı ve taşeron plakası görünmez; süzgeçle de satır gelmez.
    JsonNode limited = facets(w, opener, "");
    assertThat(count(limited, "createdBy", ownerEmail)).isEqualTo(3);
    assertThat(count(limited, "createdBy", openerEmail)).isEqualTo(1);
    assertThat(values(limited, "carrierPlate")).isEmpty();
    assertThat(ids(w, opener, "carrierPlate=34TSR55")).isEmpty();
    assertThat(ids(w, opener, "search=" + waybill)).containsExactly(w.s1);
  }

  /** P4-B1b: süzgeç toplamı için gelir/gider/marj alt toplamı yalnız mali veri izniyle döner. */
  @Test
  void listTotalsMatchProfitAndNeedFinanceView() throws Exception {
    World w = world("slf-total");

    JsonNode totals = page(w, null, "size=2").get("totals");
    assertThat(totals).isNotNull();
    BigDecimal revenue = BigDecimal.ZERO;
    BigDecimal cost = BigDecimal.ZERO;
    for (String id : List.of(w.s1, w.s2, w.s3, w.s4, w.s5)) {
      JsonNode profit =
          body(send(w.t, null, get(LIST + "/" + id + "/profit")).andExpect(status().isOk()));
      revenue = revenue.add(profit.get("revenueTl").decimalValue());
      cost = cost.add(profit.get("costTl").decimalValue());
    }
    // Sayfa değil, süzgecin tamamı toplanır; iptal edilen sefer geliri 0 (tahmin yok).
    assertThat(totals.get("revenueTl").decimalValue()).isEqualByComparingTo(revenue);
    assertThat(totals.get("revenueTl").decimalValue()).isEqualByComparingTo("4000");
    assertThat(totals.get("costTl").decimalValue()).isEqualByComparingTo(cost);
    assertThat(cost).isEqualByComparingTo("3000");
    assertThat(totals.get("marginTl").decimalValue()).isEqualByComparingTo(revenue.subtract(cost));
    assertThat(totals.get("unpricedShipments").asLong()).isZero();
    JsonNode subcontracted = page(w, null, "ownership=SUBCONTRACTED").get("totals");
    assertThat(subcontracted.get("revenueTl").decimalValue()).isEqualByComparingTo("1000");
    assertThat(subcontracted.get("costTl").decimalValue()).isEqualByComparingTo("3000");

    // Mali veri izni (FINANCE_VIEW + P5-B1 FINANCIAL_VIEW) yoksa alan yok; LIMITED yalnız kendi
    // iş yerini toplar.
    String noFinance = limitedUser(w.t, w.branchA, List.of("SHIPMENT_VIEW", "BRANCH_VIEW"));
    assertThat(page(w, noFinance, "").has("totals")).isFalse();
    String finance =
        limitedUser(
            w.t,
            w.branchA,
            List.of("SHIPMENT_VIEW", "BRANCH_VIEW", "FINANCE_VIEW", "FINANCIAL_VIEW"));
    JsonNode limitedTotals = page(w, finance, "").get("totals");
    assertThat(limitedTotals.get("revenueTl").decimalValue()).isEqualByComparingTo("3000");
    assertThat(limitedTotals.get("costTl").decimalValue()).isZero();
  }

  /**
   * P13-B2: fatura durumu süzgeci dışa aktarımla aynı anlamda (faturalı = INVOICED/CLOSED,
   * faturasız = teslim edilmiş, bekleyen = teslim öncesi; iptal hiçbirine girmez); sayfalama,
   * toplamlar ve süzgeç adetleri süzülmüş kümeden.
   */
  @Test
  void invoiceStateFiltersListPagingTotalsAndFacets() throws Exception {
    World w = world("slf-inv");
    Instant end = DAY1.plus(1, ChronoUnit.DAYS);
    String s6 = shipment(w.t, w.c1, w.branchA, DAY1, end);
    assign(
        w.t,
        s6,
        Map.of("vehicleId", vehicle(w.t, "34 LST 66", "TRUCK"), "driverId", driver(w.t, "D6")));
    deliverAndInvoice(w, s6);
    String s7 = shipment(w.t, w.c2, w.branchA, DAY1, end);
    assign(
        w.t,
        s7,
        Map.of("vehicleId", vehicle(w.t, "34 LST 67", "TRUCK"), "driverId", driver(w.t, "D7")));
    deliver(w, s7);

    assertThat(ids(w, null, "invoiceState=INVOICED")).containsExactly(s6);
    assertThat(ids(w, null, "invoiceState=UNINVOICED")).containsExactly(s7);
    assertThat(ids(w, null, "invoiceState=PENDING"))
        .containsExactlyInAnyOrder(w.s1, w.s2, w.s3, w.s5);
    assertThat(ids(w, null, "invoiceState=PENDING&accountId=" + w.c1))
        .containsExactlyInAnyOrder(w.s1, w.s3);

    // Sayfa sayısı süzülmüş kümeden.
    JsonNode pending = page(w, null, "invoiceState=PENDING&size=3&page=1");
    assertThat(pending.get("totalElements").asInt()).isEqualTo(4);
    assertThat(pending.get("totalPages").asInt()).isEqualTo(2);
    assertThat(pending.get("content")).hasSize(1);

    // Toplamlar süzülmüş kümenin sefer kârıyla aynı.
    for (Map.Entry<String, String> e : Map.of("INVOICED", s6, "UNINVOICED", s7).entrySet()) {
      JsonNode totals = page(w, null, "invoiceState=" + e.getKey()).get("totals");
      JsonNode profit =
          body(
              send(w.t, null, get(LIST + "/" + e.getValue() + "/profit"))
                  .andExpect(status().isOk()));
      assertThat(totals.get("revenueTl").decimalValue())
          .isEqualByComparingTo(profit.get("revenueTl").decimalValue())
          .isEqualByComparingTo("1000");
      assertThat(totals.get("costTl").decimalValue())
          .isEqualByComparingTo(profit.get("costTl").decimalValue());
    }
    JsonNode pendingTotals = page(w, null, "invoiceState=PENDING").get("totals");
    assertThat(pendingTotals.get("revenueTl").decimalValue()).isEqualByComparingTo("4000");

    // Süzgeç adetleri de fatura durumuna göre.
    JsonNode facets = facets(w, null, "invoiceState=INVOICED");
    assertThat(count(facets, "account", w.c1)).isEqualTo(1);
    assertThat(count(facets, "account", w.c2)).isZero();

    send(w.t, null, get(LIST + "?invoiceState=KESILDI")).andExpect(status().isBadRequest());
  }

  // --- veri

  private World world(String t) throws Exception {
    createTenant(t);
    String branchA = branch(t);
    String branchB = branch(t);
    String c1 = account(t, "M1", "Müşteri 1", "CUSTOMER");
    String c2 = account(t, "M2", "Müşteri 2", "CUSTOMER");
    String carrier = account(t, "TS1", "Taşeron", "CARRIER");
    String truck1 = vehicle(t, "34 LST 01", "TRUCK");
    String trailer1 = vehicle(t, "34 LST 91", "TRAILER");
    String truck2 = vehicle(t, "06 LST 02", "TRUCK");
    String driver1 = driver(t, "D1");
    String driver2 = driver(t, "D2");
    Instant end = DAY1.plus(1, ChronoUnit.DAYS);

    String s1 = shipment(t, c1, branchA, DAY1, end);
    assign(t, s1, Map.of("vehicleId", truck1, "trailerId", trailer1, "driverId", driver1));
    moveTo(t, s1, "PLANNED");
    String s2 = shipment(t, c2, branchA, DAY1.plus(1, ChronoUnit.HOURS), end);
    assign(t, s2, Map.of("vehicleId", truck2, "driverId", driver2));
    moveTo(t, s2, "PLANNED");
    moveTo(t, s2, "LOADED");
    String s3 = shipment(t, c1, branchA, DAY1.plus(2, ChronoUnit.HOURS), end);
    String s4 = shipment(t, c1, branchB, DAY1.plus(3, ChronoUnit.HOURS), end);
    moveTo(t, s4, "CANCELLED");
    Instant later = DAY1.plus(10, ChronoUnit.DAYS);
    String s5 = shipment(t, c2, branchB, later, later.plus(1, ChronoUnit.DAYS));
    assign(
        t,
        s5,
        Map.of(
            "carrierAccountId",
            carrier,
            "carrierCost",
            Map.of("amount", "3000", "currency", "TRY"),
            "carrierPlate",
            "34 tsr 55"));
    return new World(
        t, branchA, branchB, c1, c2, truck1, trailer1, truck2, driver1, s1, s2, s3, s4, s5);
  }

  private String shipment(String t, String customer, String branch, Instant from, Instant to)
      throws Exception {
    return shipment(t, null, customer, branch, from, to, null);
  }

  @SuppressWarnings("java:S107")
  private String shipment(
      String t,
      String token,
      String customer,
      String branch,
      Instant from,
      Instant to,
      String vehicleType)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    if (vehicleType != null) {
      body.put("vehicleType", vehicleType);
    }
    body.put("accountId", customer);
    body.put("branchId", branch);
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", from.toString());
    body.put("plannedDelivery", to.toString());
    body.put("currency", "TRY");
    body.put("manualNet", "1000");
    // Aynı gün, müşteri ve güzergâhta başka iş yerindeki sefer bilinçli (P9-B5 uyarısı onaylı).
    body.put("confirmDuplicate", true);
    return id(sendJson(t, token, post(LIST), body).andExpect(status().isCreated()));
  }

  private void assign(String t, String shipment, Map<String, Object> body) throws Exception {
    JsonNode detail = body(send(t, null, get(LIST + "/" + shipment)));
    String leg = detail.get("legs").get(0).get("id").asText();
    sendJson(t, null, post("/api/v1/shipment/legs/" + leg + "/assign"), body)
        .andExpect(status().isOk());
  }

  /** Seferi teslim eder ve navlun faturası keser; fatura numarasını döner. */
  private String deliverAndInvoice(World w, String shipment) throws Exception {
    String base = LIST + "/" + shipment;
    deliver(w, shipment);
    LocalDate today = tenantToday();
    return body(sendJson(
                w.t,
                null,
                post(base + "/invoice"),
                Map.of("invoiceDate", today.toString(), "dueDate", today.plusDays(30).toString()))
            .andExpect(status().isCreated()))
        .get("number")
        .asText();
  }

  /** Seferi teslim edilmiş duruma getirir (faturasız). */
  private void deliver(World w, String shipment) throws Exception {
    for (String target : List.of("PLANNED", "LOADED", "IN_TRANSIT")) {
      moveTo(w.t, shipment, target);
    }
    sendJson(
            w.t,
            null,
            post(LIST + "/" + shipment + "/pod"),
            Map.of("recipientName", "Teslim Alan", "deliveredAt", DAY1.toString()))
        .andExpect(status().isOk());
    moveTo(w.t, shipment, "DELIVERED");
  }

  private static JsonNode rowOf(JsonNode page, String id) {
    for (JsonNode row : page.get("content")) {
      if (id.equals(row.get("id").asText())) {
        return row;
      }
    }
    throw new AssertionError("Satır yok: " + id);
  }

  private void moveTo(String t, String shipment, String target) throws Exception {
    sendJson(t, null, post(LIST + "/" + shipment + "/status"), Map.of("status", target))
        .andExpect(status().isOk());
  }

  private String vehicle(String t, String plate, String kind) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", kind);
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    String id = id(sendJson(t, null, post("/api/v1/fleet/vehicles"), body));
    document(t, "VEHICLE", id, "INSPECTION");
    if ("TRAILER".equals(kind)) {
      document(t, "VEHICLE", id, "KASKO");
      document(t, "VEHICLE", id, "CMR_INSURANCE");
    } else {
      document(t, "VEHICLE", id, "TRAFFIC_INSURANCE");
    }
    return id;
  }

  private String driver(String t, String code) throws Exception {
    String id =
        id(
            sendJson(
                t,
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
                    anyBranch(t))));
    document(t, "DRIVER", id, "LICENSE");
    document(t, "DRIVER", id, "SRC");
    document(t, "DRIVER", id, "PSYCHOTECHNIC");
    return id;
  }

  private void document(String t, String subject, String id, String type) throws Exception {
    sendJson(
            t,
            null,
            post("/api/v1/fleet/" + subject + "/" + id + "/documents"),
            Map.of("docType", type, "expiresOn", FAR.toString()))
        .andExpect(status().isCreated());
  }

  private String account(String t, String code, String name, String type) throws Exception {
    return id(
        sendJson(
            t,
            null,
            post("/api/v1/finance/accounts"),
            Map.of("code", code, "name", name, "type", type)));
  }

  private String branch(String t) throws Exception {
    return id(
        sendJson(
            t,
            null,
            post("/api/v1/organization/branches"),
            Map.of("code", "S" + System.nanoTime(), "name", "Şube")));
  }

  private String limitedUser(String t, String branch, List<String> permissions) throws Exception {
    String code = "R" + System.nanoTime();
    String role =
        id(
            sendJson(
                t,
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
    String email = code.toLowerCase() + "@" + t + ".test";
    sendJson(
            t,
            null,
            post("/api/v1/identity/users"),
            Map.of("email", email, "fullName", "Şube", "roleIds", List.of(role)))
        .andExpect(status().isCreated());
    String token = acceptInviteAndLogin(t, email);
    String userId = null;
    for (JsonNode user :
        body(send(t, null, get("/api/v1/identity/users").param("size", "100"))).get("content")) {
      if (email.equals(user.get("email").asText())) {
        userId = user.get("id").asText();
      }
    }
    Map<String, Object> scope = new HashMap<>();
    scope.put("scope", "LIMITED");
    scope.put("branchIds", List.of(branch));
    scope.put("defaultBranchId", branch);
    sendJson(t, null, put("/api/v1/identity/users/" + userId + "/branch-scope"), scope)
        .andExpect(status().isOk());
    return token;
  }

  // --- okuma

  private List<String> ids(World w, String token, String query) throws Exception {
    return page(w, token, query + "&size=50").get("content").findValuesAsText("id");
  }

  private JsonNode page(World w, String token, String query) throws Exception {
    return body(send(w.t, token, get(LIST + "?" + query)).andExpect(status().isOk()));
  }

  private JsonNode facets(World w, String token, String query) throws Exception {
    return body(send(w.t, token, get(FACETS + "?" + query)).andExpect(status().isOk()));
  }

  private static JsonNode field(JsonNode facets, String field) {
    for (JsonNode facet : facets) {
      if (field.equals(facet.get("field").asText())) {
        return facet.get("values");
      }
    }
    throw new AssertionError("Süzgeç alanı yok: " + field);
  }

  private static long count(JsonNode facets, String field, String value) {
    for (JsonNode item : field(facets, field)) {
      if (value.equals(item.get("value").asText())) {
        return item.get("count").asLong();
      }
    }
    return 0;
  }

  private static String label(JsonNode facets, String field, String value) {
    for (JsonNode item : field(facets, field)) {
      if (value.equals(item.get("value").asText())) {
        return item.get("label").asText();
      }
    }
    return null;
  }

  private static List<String> values(JsonNode facets, String field) {
    List<String> result = new ArrayList<>();
    field(facets, field).forEach(item -> result.add(item.get("value").asText()));
    return result;
  }

  private static LocalDate tenantDate(Instant instant) {
    return instant.atZone(TENANT_ZONE).toLocalDate();
  }

  private String id(ResultActions actions) throws Exception {
    return body(actions.andExpect(status().isCreated())).get("id").asText();
  }

  private ResultActions send(String t, String token, MockHttpServletRequestBuilder request)
      throws Exception {
    return mvc.perform(request.with(token == null ? asOwner(t) : bearer(token)).with(tenant(t)));
  }

  private ResultActions sendJson(
      String t, String token, MockHttpServletRequestBuilder request, Object body) throws Exception {
    return send(
        t,
        token,
        request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
  }
}
