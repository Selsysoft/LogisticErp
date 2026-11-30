package org.ece.blackrose.reporting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/**
 * D-27 · R.39 şoför dökümü toplu yolu: her sürücünün satırı, sürücü ekstresinin başlığıyla (tekil
 * uç) aynı rakamı verir; sorgu sayısı sürücü sayısından bağımsızdır.
 */
@TestPropertySource(
    properties =
        "spring.jpa.properties.hibernate.session_factory.statement_inspector="
            + "org.ece.blackrose.reporting.DriverLedgerBatchIT$NonTenantInspector")
class DriverLedgerBatchIT extends ManagementReportTestSupport {

  @Test
  void batchRowsEqualPerDriverLedgerSummariesWithConstantQueries() throws Exception {
    World w = world("dlb");
    UUID customer = account(w, AccountType.CUSTOMER, null);
    List<String> drivers = new ArrayList<>();
    for (int i = 1; i <= 4; i++) {
      String code = "B" + i;
      String driver = driver(w, code);
      String vehicle = docVehicle(w, "34DB0" + i, w.a1(), "TRUCK");
      drivers.add(driver);
      if (i == 4) {
        continue; // sefersiz sürücü: satırı sıfırlarla görünür.
      }
      JsonNode shipment = shipment(w, w.a1(), customer, "10000", START);
      assign(w, shipment, Map.of("vehicleId", vehicle, "driverId", driver));
      deliverAndInvoice(w, shipment.get("id").asText(), START.plus(2, ChronoUnit.DAYS));
      update(
          w,
          "update %s.shipment_leg set actual_km = ? where shipment_id = ?",
          100 * i,
          uuid(shipment.get("id").asText()));
      // Ceza sürücüye yansıtılır: gider toplamı sıfırdan farklı olur.
      JsonNode fine =
          incident(w, vehicle, "TRAFFIC_FINE", String.valueOf(500 + i), TODAY.minusDays(2), driver);
      sendJson(
              w.t(),
              null,
              post("/api/v1/fleet/incidents/" + fine.get("id").asText() + "/driver-share"),
              Map.of("amount", String.valueOf(100 * i), "date", TODAY.toString()))
          .andExpect(status().isOk());
    }

    report(w, null, "/driver-ledger", Map.of()); // ısınma
    long one = statements(w, Map.of("driverId", drivers.get(0)), 1);
    long four = statements(w, Map.of(), 4);
    assertThat(four).isEqualTo(one);

    JsonNode grid = report(w, null, "/driver-ledger", Map.of());
    for (int i = 0; i < drivers.size(); i++) {
      String name = "Sürücü B" + (i + 1);
      JsonNode summary =
          body(send(
                      w.t(),
                      null,
                      get("/api/v1/fleet/drivers/" + drivers.get(i) + "/ledger")
                          .param("from", FROM.toString())
                          .param("to", TO.toString()))
                  .andExpect(status().isOk()))
              .get("summary");
      assertThat(cell(grid, "driver", name, "trips").asInt())
          .isEqualTo(summary.get("tripCount").asInt());
      assertThat(cell(grid, "driver", name, "km").decimalValue())
          .isEqualByComparingTo(summary.get("totalKm").decimalValue());
      assertThat(cell(grid, "driver", name, "expense").decimalValue())
          .isEqualByComparingTo(summary.get("expenseTl").decimalValue());
      JsonNode avg = cell(grid, "driver", name, "avgKm");
      if (summary.get("averageKmPerTrip").isNull()) {
        assertThat(avg.isNull()).isTrue();
      } else {
        assertThat(avg.decimalValue())
            .isEqualByComparingTo(summary.get("averageKmPerTrip").decimalValue());
      }
    }
    assertThat(cell(grid, "driver", "Sürücü B1", "trips").asInt()).isEqualTo(1);
    assertThat(cell(grid, "driver", "Sürücü B4", "trips").asInt()).isZero();
  }

  private long statements(World w, Map<String, Object> params, int expectedRows) throws Exception {
    NonTenantInspector.start();
    JsonNode grid = report(w, null, "/driver-ledger", params);
    long count = NonTenantInspector.stop();
    assertThat(grid.get("rows")).hasSize(expectedRows);
    return count;
  }

  /**
   * Çağıran iş parçacığının SQL deyimlerini sayar; kiracı kaydı okumaları (TenantClock'un satır
   * başına saat dilimi okuması, tüm döküm yollarında ortak) sürücü sayısıyla ilgisiz olduğundan
   * sayılmaz.
   */
  public static class NonTenantInspector implements StatementInspector {
    private static final ThreadLocal<long[]> COUNTER = new ThreadLocal<>();

    static void start() {
      COUNTER.set(new long[1]);
    }

    static long stop() {
      long[] counter = COUNTER.get();
      COUNTER.remove();
      return counter == null ? 0 : counter[0];
    }

    @Override
    public String inspect(String sql) {
      long[] counter = COUNTER.get();
      if (counter != null && !sql.contains(" from admin.tenant ")) {
        counter[0]++;
      }
      return sql;
    }
  }
}
