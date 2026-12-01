package org.ece.blackrose.reporting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.ece.blackrose.ThreadStatementCounter;
import org.ece.blackrose.ThreadStatementCounter.Counts;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.tenant.TenantClock;
import org.ece.blackrose.tenant.TenantContext;
import org.ece.blackrose.tenant.TenantSettings;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * D-28 (yük düzeltmesi): kiracı ayarları (saat dilimi, para yuvarlaması) istek/işlem başına bir kez
 * okunur. Sefer listesi ve R.39'da kiracı kaydı sorgusu satır sayısından bağımsızdır; sefer listesi
 * sayfası sabit ve az sayıda sorguyla dolar; önbellek kiracı kodu anahtarlıdır (kiracılar arası
 * sızıntı yok) ve işlem bitince düşer.
 */
class TenantSettingsQueryIT extends ManagementReportTestSupport {

  private static final LocalDate DAY = LocalDate.of(2026, 1, 1);

  @Autowired TenantClock clock;
  @Autowired ExchangeRateService rates;
  @Autowired PlatformTransactionManager transactions;
  @Autowired TenantSettings settings;

  @Test
  void seferListesiSorguSayisiSatirSayisindanBagimsizVeSabit() throws Exception {
    World w = world("tsq-list");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    String vehicle = docVehicle(w, "34TQ01", w.a1(), "TRUCK");
    String driver = driver(w, "Q1");
    trip(w, customer, vehicle, driver, 0, false);
    // Döviz seferi: alt toplamda kur sefer günü başına değil, para birimi başına okunur.
    foreignTrip(w, customer, 0);

    list(w, 2); // ısınma
    Counts one = listCounts(w, 2);
    for (int i = 1; i < 12; i++) {
      trip(w, customer, vehicle, driver, i, i % 5 == 0);
      foreignTrip(w, customer, i);
    }
    Counts many = listCounts(w, 24);

    assertThat(many.tenantRows()).as("kiracı kaydı sorgusu").isEqualTo(one.tenantRows());
    assertThat(many.tenantRows()).isLessThanOrEqualTo(2);
    assertThat(many.total()).as("sayfa sorgu sayısı").isEqualTo(one.total());
    assertThat(many.total()).isLessThanOrEqualTo(30);
  }

  @Test
  void r39KiraciKaydiSorgusuSurucuSayisindanBagimsiz() throws Exception {
    World w = world("tsq-r39");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    List<String> drivers = new ArrayList<>();
    for (int i = 1; i <= 4; i++) {
      String driver = driver(w, "R" + i);
      String vehicle = docVehicle(w, "34TR0" + i, w.a1(), "TRUCK");
      drivers.add(driver);
      for (int k = 0; k < i; k++) {
        trip(w, customer, vehicle, driver, k, k == 0);
      }
    }

    report(w, null, "/driver-ledger", Map.of()); // ısınma
    ThreadStatementCounter.start();
    JsonNode single = report(w, null, "/driver-ledger", Map.of("driverId", drivers.get(0)));
    Counts one = ThreadStatementCounter.stop();
    ThreadStatementCounter.start();
    JsonNode all = report(w, null, "/driver-ledger", Map.of());
    Counts four = ThreadStatementCounter.stop();

    assertThat(single.get("rows")).hasSize(1);
    assertThat(all.get("rows")).hasSize(4);
    assertThat(four.tenantRows()).as("kiracı kaydı sorgusu").isEqualTo(one.tenantRows());
    assertThat(four.tenantRows()).isLessThanOrEqualTo(2);
  }

  @Test
  void onbellekKiraciKoduAnahtarliSizintiYokIslemBitinceDuser() throws Exception {
    World a = world("tsq-a");
    World b = world("tsq-b");
    jdbc.update(
        "update admin.tenant set time_zone = 'Pacific/Kiritimati', money_scale = 0 where code = ?",
        b.t());
    TenantContext.Current previous = TenantContext.current().orElse(null);
    try {
      // Tek işlemde iki kiracı arasında gidip gelme: her biri kendi ayarını görür, her kiracı bir
      // kez okunur.
      TenantContext.set(a.t(), a.schema());
      Counts counts =
          inTransaction(
              () -> {
                for (int i = 0; i < 3; i++) {
                  TenantContext.set(a.t(), a.schema());
                  assertSettings("Europe/Istanbul", "10.50");
                  TenantContext.set(b.t(), b.schema());
                  assertSettings("Pacific/Kiritimati", "11");
                }
              });
      assertThat(counts.tenantRows()).isEqualTo(2);

      // Ayarı değiştiren kod önbelleği düşürür (test iş parçacığının istek bağlamı dahil).
      jdbc.update("update admin.tenant set time_zone = 'Asia/Tokyo' where code = ?", b.t());
      settings.evict(b.t());
      TenantContext.set(b.t(), b.schema());
      inTransaction(() -> assertSettings("Asia/Tokyo", "11"));
      TenantContext.set(a.t(), a.schema());
      inTransaction(() -> assertSettings("Europe/Istanbul", "10.50"));

      // İstek bağlamı olmayan iş parçacığı (zamanlanmış iş): işlemsiz adım önbelleksiz okur;
      // işlem içinde bir kez okunur ve işlem bitince önbellek düşer.
      Counts[] background =
          CompletableFuture.supplyAsync(
                  () -> {
                    TenantContext.set(b.t(), b.schema());
                    try {
                      ThreadStatementCounter.start();
                      assertSettings("Asia/Tokyo", "11");
                      assertSettings("Asia/Tokyo", "11");
                      Counts bare = ThreadStatementCounter.stop();
                      Counts first = inTransaction(() -> assertSettings("Asia/Tokyo", "11"));
                      jdbc.update(
                          "update admin.tenant set time_zone = 'Asia/Dubai' where code = ?", b.t());
                      Counts second = inTransaction(() -> assertSettings("Asia/Dubai", "11"));
                      return new Counts[] {bare, first, second};
                    } finally {
                      TenantContext.clear();
                    }
                  })
              .get();
      assertThat(background[0].tenantRows()).isEqualTo(6);
      assertThat(background[1].tenantRows()).isEqualTo(1);
      assertThat(background[2].tenantRows()).isEqualTo(1);
    } finally {
      TenantContext.restore(previous);
    }
  }

  private void assertSettings(String zone, String rounded) {
    assertThat(clock.startOf(DAY)).isEqualTo(DAY.atStartOfDay(ZoneId.of(zone)).toInstant());
    assertThat(rates.tlAt(new BigDecimal("10.5"), BigDecimal.ONE)).isEqualByComparingTo(rounded);
    assertThat(rates.tlAt(new BigDecimal("10.5"), BigDecimal.ONE).toPlainString())
        .isEqualTo(rounded);
  }

  private Counts inTransaction(Runnable work) {
    TransactionTemplate tx = new TransactionTemplate(transactions);
    tx.setReadOnly(true);
    return tx.execute(
        status -> {
          ThreadStatementCounter.start();
          work.run();
          return ThreadStatementCounter.stop();
        });
  }

  private Counts listCounts(World w, int expected) throws Exception {
    ThreadStatementCounter.start();
    JsonNode page = list(w, expected);
    Counts counts = ThreadStatementCounter.stop();
    assertThat(page.get("totals").get("revenueTl").decimalValue()).isPositive();
    return counts;
  }

  private JsonNode list(World w, int expected) throws Exception {
    JsonNode page =
        body(
            send(w.t(), null, get("/api/v1/shipment/shipments").param("size", "50"))
                .andExpect(status().isOk()));
    assertThat(page.get("content")).hasSize(expected);
    return page;
  }

  /** Atanmamış EUR seferi; her biri ayrı günde. */
  private void foreignTrip(World w, UUID customer, int offset) throws Exception {
    Instant start = START.minus(3L * offset + 1, ChronoUnit.DAYS);
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer.toString());
    body.put("branchId", w.a1());
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İzmir");
    body.put("destination", "Bursa");
    body.put("plannedPickup", start.toString());
    body.put("plannedDelivery", start.plus(1, ChronoUnit.DAYS).toString());
    body.put("currency", "EUR");
    body.put("manualNet", String.valueOf(100 + offset));
    sendJson(w.t(), null, post("/api/v1/shipment/shipments"), body).andExpect(status().isCreated());
  }

  /** Araç ve sürücüye atanmış sefer; {@code invoiced} ise teslim edilip faturalanır. */
  private void trip(
      World w, UUID customer, String vehicle, String driver, int offset, boolean invoiced)
      throws Exception {
    Instant start = START.minus(3L * offset, ChronoUnit.DAYS);
    JsonNode shipment = shipment(w, w.a1(), customer, String.valueOf(1000 + offset), start);
    assign(w, shipment, Map.of("vehicleId", vehicle, "driverId", driver));
    if (invoiced) {
      deliverAndInvoice(w, shipment.get("id").asText(), start.plus(1, ChronoUnit.DAYS));
    }
  }
}
