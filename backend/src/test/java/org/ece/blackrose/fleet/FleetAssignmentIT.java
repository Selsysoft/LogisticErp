package org.ece.blackrose.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** DA-2 2.1–2.2: geçerlilik tarihli araç–sürücü / çekici–dorse eşlemesi ve km kaydı. */
class FleetAssignmentIT extends AbstractIntegrationTest {

  private static final String FLEET = "/api/v1/fleet";
  private static final LocalDate TODAY = tenantToday();
  private static final LocalDate FAR = TODAY.plusDays(400);
  private static final Instant START =
      Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
  private static final Instant END = START.plus(2, ChronoUnit.DAYS);

  private record Ctx(String t, String branch) {}

  // --- Araç–sürücü eşlemesi

  @Test
  void driverChangeClosesPreviousAndKeepsHistory() throws Exception {
    Ctx c = ctx("asg");
    String truck = vehicle(c, "06AS01", "TRUCK", c.branch());
    String d1 = driver(c, "S1", c.branch());
    String d2 = driver(c, "S2", c.branch());

    JsonNode first =
        body(
            assignDriver(c.t(), null, truck, d1, "2026-01-10")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.validTo").doesNotExist()));
    assertThat(first.get("driverName").asText()).isEqualTo("Sürücü S1");
    assignDriver(c.t(), null, truck, d2, "2026-02-01").andExpect(status().isCreated());

    JsonNode history = body(send(c.t(), null, get(FLEET + "/vehicles/" + truck + "/drivers")));
    assertThat(history.size()).isEqualTo(2);
    assertThat(history.get(0).get("driverId").asText()).isEqualTo(d2);
    assertThat(history.get(0).get("validTo").isNull()).isTrue();
    assertThat(history.get(1).get("driverId").asText()).isEqualTo(d1);
    assertThat(history.get(1).get("validFrom").asText()).isEqualTo("2026-01-10");
    assertThat(history.get(1).get("validTo").asText()).isEqualTo("2026-01-31");

    JsonNode current =
        body(send(c.t(), null, get(FLEET + "/vehicles/" + truck + "/current-assignment")));
    assertThat(current.get("driverId").asText()).isEqualTo(d2);
    assertThat(current.get("driverName").asText()).isEqualTo("Sürücü S2");

    // Aynı sürücü aynı araca yeniden: değişiklik yok, güncel kayıt döner.
    assignDriver(c.t(), null, truck, d2, "2026-03-01")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.validFrom").value("2026-02-01"));

    // Sürücü başka araca geçince eski aracındaki eşleme kapanır.
    String van = vehicle(c, "06AS02", "VAN", c.branch());
    assignDriver(c.t(), null, van, d2, "2026-03-01").andExpect(status().isCreated());
    JsonNode truckHistory = body(send(c.t(), null, get(FLEET + "/vehicles/" + truck + "/drivers")));
    assertThat(truckHistory.get(0).get("validTo").asText()).isEqualTo("2026-02-28");
    JsonNode none =
        body(send(c.t(), null, get(FLEET + "/vehicles/" + truck + "/current-assignment")));
    assertThat(none.get("driverId").isNull()).isTrue();

    JsonNode byDriver = body(send(c.t(), null, get(FLEET + "/drivers/" + d2 + "/vehicles")));
    assertThat(byDriver.size()).isEqualTo(2);
    assertThat(byDriver.get(0).get("vehicleId").asText()).isEqualTo(van);
    assertThat(byDriver.get(0).get("vehiclePlate").asText()).isEqualTo("06AS02");
  }

  @Test
  void sameDayChangeReplacesPreviousAssignment() throws Exception {
    Ctx c = ctx("same");
    String truck = vehicle(c, "06SD01", "TRUCK", c.branch());
    String d1 = driver(c, "S1", c.branch());
    String d2 = driver(c, "S2", c.branch());
    assignDriver(c.t(), null, truck, d1, "2026-05-05").andExpect(status().isCreated());

    assignDriver(c.t(), null, truck, d2, "2026-05-05").andExpect(status().isCreated());

    JsonNode history = body(send(c.t(), null, get(FLEET + "/vehicles/" + truck + "/drivers")));
    assertThat(history.size()).isEqualTo(1);
    assertThat(history.get(0).get("driverId").asText()).isEqualTo(d2);
  }

  @Test
  void overlappingRangesAreRejected() throws Exception {
    Ctx c = ctx("ovl");
    String truck = vehicle(c, "06OV01", "TRUCK", c.branch());
    String d1 = driver(c, "S1", c.branch());
    String d2 = driver(c, "S2", c.branch());
    String d3 = driver(c, "S3", c.branch());
    assignDriver(c.t(), null, truck, d1, "2026-01-01").andExpect(status().isCreated());
    assignDriver(c.t(), null, truck, d2, "2026-02-01").andExpect(status().isCreated());

    // Güncel kaydın başlangıcından önce yeni eşleme.
    expect(assignDriver(c.t(), null, truck, d3, "2026-01-20"), 422, "ASSIGNMENT_OVERLAP");

    // Kapatılmış geçmiş kayıtla kesişen aralık (araç tarafı).
    close(c.t(), truck, "drivers", "2026-02-15").andExpect(status().isOk());
    expect(assignDriver(c.t(), null, truck, d3, "2026-02-10"), 422, "ASSIGNMENT_OVERLAP");
    assignDriver(c.t(), null, truck, d3, "2026-02-16").andExpect(status().isCreated());

    // Sürücü tarafı: S1'in 01.01–31.01 geçmişiyle kesişen başka araç eşlemesi.
    String van = vehicle(c, "06OV02", "VAN", c.branch());
    expect(assignDriver(c.t(), null, van, d1, "2026-01-15"), 422, "ASSIGNMENT_OVERLAP");

    // Kapatma başlangıçtan önce olamaz; güncel kayıt yoksa 404.
    expect(close(c.t(), truck, "drivers", "2026-02-01"), 422, "ASSIGNMENT_DATES_INVALID");
    expect(close(c.t(), van, "drivers", "2026-02-01"), 404, "ASSIGNMENT_NOT_FOUND");
  }

  @Test
  void driverAssignmentValidatesKindsAndRequest() throws Exception {
    Ctx c = ctx("val");
    String trailer = vehicle(c, "06VL01", "TRAILER", c.branch());
    String d1 = driver(c, "S1", c.branch());

    expect(assignDriver(c.t(), null, trailer, d1, "2026-01-01"), 422, "VEHICLE_IS_TRAILER");
    sendJson(
            c.t(),
            null,
            MockMvcRequestBuilders.post(FLEET + "/vehicles/" + trailer + "/drivers"),
            Map.of("validFrom", "2026-01-01"))
        .andExpect(status().isBadRequest());
  }

  // --- Çekici–dorse eşlemesi

  @Test
  void trailerAssignmentMovesTrailerBetweenTractors() throws Exception {
    Ctx c = ctx("trl");
    String tractor1 = vehicle(c, "06TR01", "TRACTOR", c.branch());
    String tractor2 = vehicle(c, "06TR02", "TRACTOR", c.branch());
    String trailer = vehicle(c, "06DR01", "TRAILER", c.branch());

    assignTrailer(c.t(), null, tractor1, trailer, "2026-03-01")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.trailerPlate").value("06DR01"));
    assignTrailer(c.t(), null, tractor2, trailer, "2026-04-01").andExpect(status().isCreated());

    JsonNode first = body(send(c.t(), null, get(FLEET + "/vehicles/" + tractor1 + "/trailers")));
    assertThat(first.get(0).get("validTo").asText()).isEqualTo("2026-03-31");
    // Dorse kartı, bağlandığı çekicilerin geçmişini görür.
    JsonNode ofTrailer = body(send(c.t(), null, get(FLEET + "/vehicles/" + trailer + "/trailers")));
    assertThat(ofTrailer.size()).isEqualTo(2);
    assertThat(ofTrailer.get(0).get("tractorPlate").asText()).isEqualTo("06TR02");

    JsonNode current =
        body(send(c.t(), null, get(FLEET + "/vehicles/" + tractor2 + "/current-assignment")));
    assertThat(current.get("trailerId").asText()).isEqualTo(trailer);
    assertThat(current.get("trailerPlate").asText()).isEqualTo("06DR01");

    expect(assignTrailer(c.t(), null, tractor1, tractor2, "2026-05-01"), 422, "TRAILER_INVALID");
    expect(assignTrailer(c.t(), null, trailer, trailer, "2026-05-01"), 422, "VEHICLE_IS_TRAILER");
    expect(assignTrailer(c.t(), null, tractor1, trailer, "2026-03-15"), 422, "ASSIGNMENT_OVERLAP");
    close(c.t(), tractor2, "trailers", "2026-04-10")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.validTo").value("2026-04-10"));
  }

  @Test
  void vehicleListCarriesCurrentPairingForTeamView() throws Exception {
    Ctx c = ctx("tak");
    String tractor = vehicle(c, "06TK01", "TRACTOR", c.branch());
    String trailer = vehicle(c, "06DK01", "TRAILER", c.branch());
    String alone = vehicle(c, "06TK02", "TRACTOR", c.branch());
    String driver = driver(c, "TK1", c.branch());
    assignTrailer(c.t(), null, tractor, trailer, TODAY.toString()).andExpect(status().isCreated());
    assignDriver(c.t(), null, tractor, driver, TODAY.toString()).andExpect(status().isCreated());

    JsonNode rows = body(send(c.t(), null, get(FLEET + "/vehicles?size=50"))).get("content");
    Map<String, JsonNode> byId = new HashMap<>();
    rows.forEach(row -> byId.put(row.get("id").asText(), row));
    JsonNode ofTractor = byId.get(tractor).get("pairing");
    assertThat(ofTractor.get("trailerId").asText()).isEqualTo(trailer);
    assertThat(ofTractor.get("trailerPlate").asText()).isEqualTo("06DK01");
    assertThat(ofTractor.get("driverId").asText()).isEqualTo(driver);
    assertThat(ofTractor.get("driverName").asText()).isEqualTo("Sürücü TK1");
    JsonNode ofTrailer = byId.get(trailer).get("pairing");
    assertThat(ofTrailer.get("tractorId").asText()).isEqualTo(tractor);
    assertThat(ofTrailer.get("tractorPlate").asText()).isEqualTo("06TK01");
    assertThat(byId.get(alone).get("pairing").isNull()).isTrue();

    // Eşleme kapanınca dorse yeniden "boşta" görünür.
    close(c.t(), tractor, "trailers", TODAY.toString()).andExpect(status().isOk());
    JsonNode after = body(send(c.t(), null, get(FLEET + "/vehicles?size=50"))).get("content");
    after.forEach(
        row -> {
          if (row.get("id").asText().equals(trailer)) {
            assertThat(row.get("pairing").isNull()).isTrue();
          }
        });
  }

  // --- Km kaydı

  @Test
  void odometerCannotGoBackwards() throws Exception {
    Ctx c = ctx("odo");
    String truck = vehicle(c, "06KM01", "TRUCK", c.branch());
    LocalDate d = TODAY.minusDays(10);

    reading(c.t(), null, truck, d, "1000").andExpect(status().isCreated());
    expect(reading(c.t(), null, truck, d.plusDays(1), "900"), 422, "ODOMETER_BACKWARDS");
    expect(reading(c.t(), null, truck, d, "999.5"), 422, "ODOMETER_BACKWARDS");
    reading(c.t(), null, truck, d.plusDays(5), "1500").andExpect(status().isCreated());
    // Araya giren geriye dönük kayıt sonraki kayıttan büyük olamaz.
    expect(reading(c.t(), null, truck, d.plusDays(2), "1600"), 422, "ODOMETER_BACKWARDS");
    reading(c.t(), null, truck, d.plusDays(2), "1200")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.source").value("MANUAL"));
    expect(reading(c.t(), null, truck, TODAY.plusDays(1), "2000"), 422, "ODOMETER_DATE_FUTURE");

    JsonNode history =
        body(send(c.t(), null, get(FLEET + "/vehicles/" + truck + "/odometer-readings")));
    assertThat(history.get("totalElements").asInt()).isEqualTo(3);
    assertThat(history.get("content").get(0).get("odometerKm").decimalValue())
        .isEqualByComparingTo("1500");
    assertThat(
            body(send(c.t(), null, get(FLEET + "/vehicles/" + truck)))
                .get("odometerKm")
                .decimalValue())
        .isEqualByComparingTo("1500");

    sendJson(
            c.t(),
            null,
            MockMvcRequestBuilders.post(FLEET + "/vehicles/" + truck + "/odometer-readings"),
            Map.of("readingDate", TODAY.toString(), "odometerKm", "-1"))
        .andExpect(status().isBadRequest());
  }

  // --- Etapta varsayılan ve etap km'si

  @Test
  void legAssignmentDefaultsDriverAndTrailerAndRecordsLegOdometer() throws Exception {
    Ctx c = ctx("leg");
    String tractor = compliantVehicle(c, "06LG01", "TRACTOR");
    String trailer = compliantVehicle(c, "06LG02", "TRAILER");
    String d1 = compliantDriver(c, "S1");
    String from = TODAY.minusDays(10).toString();
    assignDriver(c.t(), null, tractor, d1, from).andExpect(status().isCreated());
    assignTrailer(c.t(), null, tractor, trailer, from).andExpect(status().isCreated());

    String leg = leg(c);
    expect(legOdometer(c.t(), null, leg, "1", "2"), 422, "LEG_HAS_NO_VEHICLE");
    // Eşleme başlamadan önceki gün için varsayılan yok.
    JsonNode before =
        body(
            send(
                c.t(),
                null,
                get(FLEET + "/vehicles/" + tractor + "/current-assignment")
                    .param("date", TODAY.minusDays(11).toString())));
    assertThat(before.get("driverId").isNull()).isTrue();
    JsonNode assigned =
        body(assignLeg(c.t(), leg, Map.of("vehicleId", tractor)).andExpect(status().isOk()))
            .get("leg");
    assertThat(assigned.get("vehicleId").asText()).isEqualTo(tractor);
    assertThat(assigned.get("driverId").asText()).isEqualTo(d1);
    assertThat(assigned.get("trailerId").asText()).isEqualTo(trailer);

    // Etap km'si: bitiş başlangıçtan küçükse 422; gerçekleşen km hesaplanır.
    expect(legOdometer(c.t(), null, leg, "5000", "4990"), 422, "ODOMETER_RANGE_INVALID");
    legOdometer(c.t(), null, leg, "5000", "5450")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.actualKm").value(450.0));
    // Yeniden giriş önceki etap kayıtlarının yerine geçer.
    legOdometer(c.t(), null, leg, "5010", "5400")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.actualKm").value(390.0));
    JsonNode readings =
        body(send(c.t(), null, get(FLEET + "/vehicles/" + tractor + "/odometer-readings")));
    assertThat(readings.get("totalElements").asInt()).isEqualTo(2);
    List<String> sources = new ArrayList<>();
    readings.get("content").forEach(r -> sources.add(r.get("source").asText()));
    assertThat(sources).containsExactlyInAnyOrder("LEG_START", "LEG_END");
    assertThat(
            body(send(c.t(), null, get(FLEET + "/vehicles/" + tractor)))
                .get("odometerKm")
                .decimalValue())
        .isEqualByComparingTo("5400"); // düzeltilen etap km'si güncel sayacı yeniden hesaplar

    // İleri tarihli etabın sayaçları bugüne yazılır: bugüne daha küçük km yazılamaz.
    expect(reading(c.t(), null, tractor, TODAY, "5100"), 422, "ODOMETER_BACKWARDS");
    reading(c.t(), null, tractor, TODAY.minusDays(1), "4900").andExpect(status().isCreated());
    // Etap başı, önceki tarihli kayıttan küçük olamaz.
    expect(legOdometer(c.t(), null, leg, "4800", "5400"), 422, "ODOMETER_BACKWARDS");
  }

  @Test
  void explicitDriverInLegRequestIsKept() throws Exception {
    Ctx c = ctx("kep");
    String truck = compliantVehicle(c, "06KP01", "TRUCK");
    String d1 = compliantDriver(c, "S1");
    String d2 = compliantDriver(c, "S2");
    assignDriver(c.t(), null, truck, d1, TODAY.minusDays(3).toString())
        .andExpect(status().isCreated());

    JsonNode assigned =
        body(assignLeg(c.t(), leg(c), Map.of("vehicleId", truck, "driverId", d2))
                .andExpect(status().isOk()))
            .get("leg");
    assertThat(assigned.get("driverId").asText()).isEqualTo(d2);
    assertThat(assigned.get("trailerId").isNull()).isTrue();
  }

  // --- İnceleme düzeltmeleri (km)

  @Test
  void futureLegOdometerIsDatedTodayAndDoesNotBlockCurrentReading() throws Exception {
    Ctx c = ctx("fut");
    String truck = compliantVehicle(c, "06FT01", "TRUCK");
    String d1 = compliantDriver(c, "S1");
    String leg = leg(c);
    assignLeg(c.t(), leg, Map.of("vehicleId", truck, "driverId", d1)).andExpect(status().isOk());

    sendJson(
            c.t(),
            null,
            MockMvcRequestBuilders.put(FLEET + "/legs/" + leg + "/odometer"),
            Map.of("startOdometer", "100500"))
        .andExpect(status().isOk());
    JsonNode readings =
        body(send(c.t(), null, get(FLEET + "/vehicles/" + truck + "/odometer-readings")));
    assertThat(readings.get("content").get(0).get("readingDate").asText())
        .isEqualTo(TODAY.toString());
    reading(c.t(), null, truck, TODAY, "100800").andExpect(status().isCreated());
  }

  @Test
  void correctedLegOdometerLowersVehicleOdometer() throws Exception {
    Ctx c = ctx("cor");
    String truck = compliantVehicle(c, "06CR01", "TRUCK");
    String d1 = compliantDriver(c, "S1");
    String leg = leg(c);
    assignLeg(c.t(), leg, Map.of("vehicleId", truck, "driverId", d1)).andExpect(status().isOk());

    legOdometer(c.t(), null, leg, "1000500", "1000600").andExpect(status().isOk());
    legOdometer(c.t(), null, leg, "100500", "100600").andExpect(status().isOk());
    assertThat(odometerOf(c, truck)).isEqualByComparingTo("100600");
  }

  @Test
  void manualReadingCanBeCancelledAndVehicleOdometerRecomputed() throws Exception {
    Ctx c = ctx("can");
    String truck = vehicle(c, "06CN01", "TRUCK", c.branch());
    LocalDate d = TODAY.minusDays(10);
    reading(c.t(), null, truck, d, "125000").andExpect(status().isCreated());
    String wrong =
        body(reading(c.t(), null, truck, d.plusDays(1), "1250000").andExpect(status().isCreated()))
            .get("id")
            .asText();
    expect(reading(c.t(), null, truck, d.plusDays(2), "126000"), 422, "ODOMETER_BACKWARDS");

    String ops = inviteAndLogin(c.t(), "ops@" + c.t() + ".test", "OPERATIONS");
    send(
            c.t(),
            ops,
            MockMvcRequestBuilders.delete(
                FLEET + "/vehicles/" + truck + "/odometer-readings/" + wrong))
        .andExpect(status().isForbidden());
    send(
            c.t(),
            null,
            MockMvcRequestBuilders.delete(
                FLEET + "/vehicles/" + truck + "/odometer-readings/" + wrong))
        .andExpect(status().isNoContent());
    assertThat(odometerOf(c, truck)).isEqualByComparingTo("125000");
    reading(c.t(), null, truck, d.plusDays(2), "126000").andExpect(status().isCreated());
    JsonNode audit =
        body(send(c.t(), null, get("/api/v1/identity/audit-logs").param("size", "50")));
    assertThat(audit.get("content").findValuesAsText("eventType"))
        .contains("ODOMETER_READING_CANCELLED");
  }

  @Test
  void legOdometerReadingCannotBeCancelledDirectly() throws Exception {
    Ctx c = ctx("cnl");
    String truck = compliantVehicle(c, "06CL01", "TRUCK");
    String d1 = compliantDriver(c, "S1");
    String leg = leg(c);
    assignLeg(c.t(), leg, Map.of("vehicleId", truck, "driverId", d1)).andExpect(status().isOk());
    legOdometer(c.t(), null, leg, "500", "600").andExpect(status().isOk());
    String id =
        body(send(c.t(), null, get(FLEET + "/vehicles/" + truck + "/odometer-readings")))
            .get("content")
            .get(0)
            .get("id")
            .asText();
    expect(
        send(
            c.t(),
            null,
            MockMvcRequestBuilders.delete(
                FLEET + "/vehicles/" + truck + "/odometer-readings/" + id)),
        422,
        "ODOMETER_READING_FROM_LEG");
  }

  @Test
  void reassigningLegVehicleDropsLegOdometer() throws Exception {
    Ctx c = ctx("rea");
    String truckA = compliantVehicle(c, "06RA01", "TRUCK");
    String truckB = compliantVehicle(c, "06RA02", "TRUCK");
    String d1 = compliantDriver(c, "S1");
    String leg = leg(c);
    assignLeg(c.t(), leg, Map.of("vehicleId", truckA, "driverId", d1)).andExpect(status().isOk());
    legOdometer(c.t(), null, leg, "5000", "5100").andExpect(status().isOk());

    assignLeg(c.t(), leg, Map.of("vehicleId", truckB, "driverId", d1)).andExpect(status().isOk());
    JsonNode readings =
        body(send(c.t(), null, get(FLEET + "/vehicles/" + truckA + "/odometer-readings")));
    assertThat(readings.get("totalElements").asInt()).isZero();
    assertThat(
            body(send(c.t(), null, get(FLEET + "/vehicles/" + truckA))).get("odometerKm").isNull())
        .isTrue();
    // Aynı araçla yeniden atama km'yi korur.
    legOdometer(c.t(), null, leg, "7000", "7100").andExpect(status().isOk());
    assignLeg(c.t(), leg, Map.of("vehicleId", truckB, "driverId", d1)).andExpect(status().isOk());
    assertThat(odometerOf(c, truckB)).isEqualByComparingTo("7100");
  }

  // --- İnceleme düzeltmeleri (etap varsayılanı ve eşleme)

  @Test
  void unusableDefaultTrailerIsSkippedWithWarning() throws Exception {
    Ctx c = ctx("dft");
    String tractor = compliantVehicle(c, "06DF01", "TRACTOR");
    String trailer = vehicle(c, "06DF02", "TRAILER", c.branch()); // belgesiz: engelli
    String d1 = compliantDriver(c, "S1");
    assignTrailer(c.t(), null, tractor, trailer, TODAY.minusDays(3).toString())
        .andExpect(status().isCreated());

    JsonNode result =
        body(
            assignLeg(c.t(), leg(c), Map.of("vehicleId", tractor, "driverId", d1))
                .andExpect(status().isOk()));
    assertThat(result.get("leg").get("trailerId").isNull()).isTrue();
    assertThat(result.get("warnings").toString()).contains("06DF02");
  }

  @Test
  void legCanBeAssignedWithoutFleetDefaults() throws Exception {
    Ctx c = ctx("ndf");
    String tractor = compliantVehicle(c, "06ND01", "TRACTOR");
    String trailer = compliantVehicle(c, "06ND02", "TRAILER");
    String d1 = compliantDriver(c, "S1");
    assignTrailer(c.t(), null, tractor, trailer, TODAY.minusDays(3).toString())
        .andExpect(status().isCreated());

    Map<String, Object> body = new HashMap<>();
    body.put("vehicleId", tractor);
    body.put("driverId", d1);
    body.put("useFleetDefaults", false);
    JsonNode leg = body(assignLeg(c.t(), leg(c), body).andExpect(status().isOk())).get("leg");
    assertThat(leg.get("trailerId").isNull()).isTrue();
  }

  @Test
  void farFutureAssignmentIsRejectedAndCurrentCanBeCancelled() throws Exception {
    Ctx c = ctx("far");
    String truck = vehicle(c, "06FR01", "TRACTOR", c.branch());
    String trailer = vehicle(c, "06FR02", "TRAILER", c.branch());
    String d1 = driver(c, "S1", c.branch());
    String d2 = driver(c, "S2", c.branch());
    expect(
        assignDriver(c.t(), null, truck, d1, TODAY.plusDays(400).toString()),
        422,
        "ASSIGNMENT_DATE_TOO_FAR");

    assignDriver(c.t(), null, truck, d1, TODAY.plusDays(20).toString())
        .andExpect(status().isCreated());
    expect(assignDriver(c.t(), null, truck, d2, TODAY.toString()), 422, "ASSIGNMENT_OVERLAP");
    String ops = inviteAndLogin(c.t(), "ops@" + c.t() + ".test", "OPERATIONS");
    send(
            c.t(),
            ops,
            MockMvcRequestBuilders.delete(FLEET + "/vehicles/" + truck + "/drivers/current"))
        .andExpect(status().isForbidden());
    send(
            c.t(),
            null,
            MockMvcRequestBuilders.delete(FLEET + "/vehicles/" + truck + "/drivers/current"))
        .andExpect(status().isNoContent());
    assignDriver(c.t(), null, truck, d2, TODAY.toString()).andExpect(status().isCreated());

    assignTrailer(c.t(), null, truck, trailer, TODAY.plusDays(20).toString())
        .andExpect(status().isCreated());
    send(
            c.t(),
            null,
            MockMvcRequestBuilders.delete(FLEET + "/vehicles/" + truck + "/trailers/current"))
        .andExpect(status().isNoContent());
    assertThat(body(send(c.t(), null, get(FLEET + "/vehicles/" + truck + "/trailers"))).size())
        .isZero();
    expect(
        send(
            c.t(),
            null,
            MockMvcRequestBuilders.delete(FLEET + "/vehicles/" + truck + "/trailers/current")),
        404,
        "ASSIGNMENT_NOT_FOUND");
    JsonNode audit =
        body(send(c.t(), null, get("/api/v1/identity/audit-logs").param("size", "50")));
    assertThat(audit.get("content").findValuesAsText("eventType"))
        .contains("FLEET_ASSIGNMENT_CANCELLED");
  }

  @Test
  void limitedUserDoesNotSeeOutOfScopeDriverOrTrailerInOwnVehicleAssignment() throws Exception {
    Ctx c = ctx("hid");
    String a2 = branch(c.t());
    String ownTractor = vehicle(c, "06HD01", "TRACTOR", c.branch());
    String otherTrailer = vehicle(c, "06HD02", "TRAILER", a2);
    String otherDriver = driver(c, "S9", a2);
    String from = TODAY.minusDays(2).toString();
    assignDriver(c.t(), null, ownTractor, otherDriver, from).andExpect(status().isCreated());
    assignTrailer(c.t(), null, ownTractor, otherTrailer, from).andExpect(status().isCreated());
    String token = limitedUser(c, c.branch());

    JsonNode current =
        body(send(c.t(), token, get(FLEET + "/vehicles/" + ownTractor + "/current-assignment")));
    assertThat(current.get("driverName").isNull()).isTrue();
    assertThat(current.get("driverId").isNull()).isTrue();
    assertThat(current.get("trailerPlate").isNull()).isTrue();
    assertThat(current.get("trailerId").isNull()).isTrue();
    String drivers =
        body(send(c.t(), token, get(FLEET + "/vehicles/" + ownTractor + "/drivers"))).toString();
    assertThat(drivers).doesNotContain("Sürücü S9").doesNotContain(otherDriver);
    String trailers =
        body(send(c.t(), token, get(FLEET + "/vehicles/" + ownTractor + "/trailers"))).toString();
    assertThat(trailers).doesNotContain("06HD02").doesNotContain(otherTrailer);
    // Kapsamı tam kullanıcı görür.
    assertThat(
            body(send(c.t(), null, get(FLEET + "/vehicles/" + ownTractor + "/current-assignment")))
                .get("driverName")
                .asText())
        .isEqualTo("Sürücü S9");
  }

  private java.math.BigDecimal odometerOf(Ctx c, String vehicle) throws Exception {
    return body(send(c.t(), null, get(FLEET + "/vehicles/" + vehicle)))
        .get("odometerKm")
        .decimalValue();
  }

  // --- Yetki ve iş yeri kapsamı

  @Test
  void viewOnlyRoleCannotChangeAssignmentsOrOdometer() throws Exception {
    Ctx c = ctx("perm");
    String truck = vehicle(c, "06PR01", "TRUCK", c.branch());
    String d1 = driver(c, "S1", c.branch());
    String ops = inviteAndLogin(c.t(), "ops@" + c.t() + ".test", "OPERATIONS");

    send(c.t(), ops, get(FLEET + "/vehicles/" + truck + "/drivers")).andExpect(status().isOk());
    send(c.t(), ops, get(FLEET + "/vehicles/" + truck + "/odometer-readings"))
        .andExpect(status().isOk());
    assignDriver(c.t(), ops, truck, d1, "2026-01-01").andExpect(status().isForbidden());
    assignTrailer(c.t(), ops, truck, truck, "2026-01-01").andExpect(status().isForbidden());
    reading(c.t(), ops, truck, TODAY, "10").andExpect(status().isForbidden());
    sendJson(
            c.t(),
            ops,
            MockMvcRequestBuilders.post(FLEET + "/vehicles/" + truck + "/drivers/close"),
            Map.of("validTo", "2026-01-01"))
        .andExpect(status().isForbidden());
  }

  @Test
  void limitedUserCannotTouchOtherBranchVehicle() throws Exception {
    Ctx c = ctx("lim");
    String a1 = c.branch();
    String a2 = branch(c.t());
    String ownTruck = vehicle(c, "06LM01", "TRUCK", a1);
    String ownDriver = driver(c, "S1", a1);
    String otherTruck = vehicle(c, "06LM02", "TRUCK", a2);
    String otherTrailer = vehicle(c, "06LM03", "TRAILER", a2);
    String otherDriver = driver(c, "S2", a2);
    assignDriver(c.t(), null, otherTruck, otherDriver, "2026-01-01")
        .andExpect(status().isCreated());
    reading(c.t(), null, otherTruck, TODAY, "100").andExpect(status().isCreated());
    String token = limitedUser(c, a1);

    for (String path : List.of("/drivers", "/trailers", "/current-assignment")) {
      expect(
          send(c.t(), token, get(FLEET + "/vehicles/" + otherTruck + path)),
          403,
          "BRANCH_OUT_OF_SCOPE");
    }
    expect(
        send(c.t(), token, get(FLEET + "/vehicles/" + otherTruck + "/odometer-readings")),
        403,
        "BRANCH_OUT_OF_SCOPE");
    expect(
        send(c.t(), token, get(FLEET + "/drivers/" + otherDriver + "/vehicles")),
        403,
        "BRANCH_OUT_OF_SCOPE");
    expect(
        assignDriver(c.t(), token, otherTruck, ownDriver, "2026-02-01"),
        403,
        "BRANCH_OUT_OF_SCOPE");
    expect(
        assignDriver(c.t(), token, ownTruck, otherDriver, "2026-02-01"),
        403,
        "BRANCH_OUT_OF_SCOPE");
    expect(
        assignTrailer(c.t(), token, ownTruck, otherTrailer, "2026-02-01"),
        403,
        "BRANCH_OUT_OF_SCOPE");
    expect(reading(c.t(), token, otherTruck, TODAY, "200"), 403, "BRANCH_OUT_OF_SCOPE");
    expect(
        sendJson(
            c.t(),
            token,
            MockMvcRequestBuilders.post(FLEET + "/vehicles/" + otherTruck + "/drivers/close"),
            Map.of("validTo", "2026-03-01")),
        403,
        "BRANCH_OUT_OF_SCOPE");

    // Kendi iş yerinde çalışır.
    assignDriver(c.t(), token, ownTruck, ownDriver, "2026-02-01").andExpect(status().isCreated());
    reading(c.t(), token, ownTruck, TODAY, "50").andExpect(status().isCreated());
  }

  // --- yardımcılar

  private Ctx ctx(String prefix) throws Exception {
    String t = "fas-" + prefix;
    createTenant(t);
    return new Ctx(t, branch(t));
  }

  private String branch(String t) throws Exception {
    return created(
        sendJson(
            t,
            null,
            MockMvcRequestBuilders.post("/api/v1/organization/branches"),
            Map.of("code", "S" + System.nanoTime(), "name", "Şube")));
  }

  private String vehicle(Ctx c, String plate, String kind, String branch) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("plate", plate);
    body.put("kind", kind);
    body.put("ownership", "OWNED");
    body.put("status", "ACTIVE");
    body.put("branchId", branch);
    return created(sendJson(c.t(), null, MockMvcRequestBuilders.post(FLEET + "/vehicles"), body));
  }

  private String driver(Ctx c, String code, String branch) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("code", code);
    body.put("fullName", "Sürücü " + code);
    body.put("status", "ACTIVE");
    body.put("branchId", branch);
    return created(sendJson(c.t(), null, MockMvcRequestBuilders.post(FLEET + "/drivers"), body));
  }

  private String compliantVehicle(Ctx c, String plate, String kind) throws Exception {
    String id = vehicle(c, plate, kind, c.branch());
    document(c, "VEHICLE", id, "INSPECTION");
    if ("TRAILER".equals(kind)) {
      // V91: dorsenin zorunlu kümesi ayrı (muayene, kasko, CMR).
      document(c, "VEHICLE", id, "KASKO");
      document(c, "VEHICLE", id, "CMR_INSURANCE");
    } else {
      document(c, "VEHICLE", id, "TRAFFIC_INSURANCE");
    }
    return id;
  }

  private String compliantDriver(Ctx c, String code) throws Exception {
    String id = driver(c, code, c.branch());
    document(c, "DRIVER", id, "LICENSE");
    document(c, "DRIVER", id, "SRC");
    document(c, "DRIVER", id, "PSYCHOTECHNIC");
    return id;
  }

  private void document(Ctx c, String subject, String id, String type) throws Exception {
    sendJson(
            c.t(),
            null,
            MockMvcRequestBuilders.post(FLEET + "/" + subject + "/" + id + "/documents"),
            Map.of("docType", type, "expiresOn", FAR.toString()))
        .andExpect(status().isCreated());
  }

  /** Tek etaplı sefer açar, etabın kimliğini döner. */
  private String leg(Ctx c) throws Exception {
    String customer =
        created(
            sendJson(
                c.t(),
                null,
                MockMvcRequestBuilders.post("/api/v1/finance/accounts"),
                Map.of("code", "M" + System.nanoTime(), "name", "Müşteri", "type", "CUSTOMER")));
    Map<String, Object> body = new HashMap<>();
    body.put("accountId", customer);
    body.put("branchId", c.branch());
    body.put("shipperName", "Gönderici");
    body.put("consigneeName", "Alıcı");
    body.put("origin", "İstanbul");
    body.put("destination", "Ankara");
    body.put("plannedPickup", START.toString());
    body.put("plannedDelivery", END.toString());
    body.put("currency", "TRY");
    body.put("manualNet", "1000");
    body.put(
        "cargo",
        List.of(
            Map.of(
                "description",
                "Kumaş",
                "quantity",
                "10",
                "packaging",
                "Palet",
                "weightKg",
                "500")));
    JsonNode shipment =
        body(
            sendJson(c.t(), null, MockMvcRequestBuilders.post("/api/v1/shipment/shipments"), body)
                .andExpect(status().isCreated()));
    return shipment.get("legs").get(0).get("id").asText();
  }

  private ResultActions assignLeg(String t, String leg, Map<String, Object> body) throws Exception {
    return sendJson(
        t, null, MockMvcRequestBuilders.post("/api/v1/shipment/legs/" + leg + "/assign"), body);
  }

  private ResultActions assignDriver(
      String t, String token, String vehicle, String driver, String from) throws Exception {
    return sendJson(
        t,
        token,
        MockMvcRequestBuilders.post(FLEET + "/vehicles/" + vehicle + "/drivers"),
        Map.of("driverId", driver, "validFrom", from));
  }

  private ResultActions assignTrailer(
      String t, String token, String tractor, String trailer, String from) throws Exception {
    return sendJson(
        t,
        token,
        MockMvcRequestBuilders.post(FLEET + "/vehicles/" + tractor + "/trailers"),
        Map.of("trailerId", trailer, "validFrom", from));
  }

  private ResultActions close(String t, String vehicle, String kind, String to) throws Exception {
    return sendJson(
        t,
        null,
        MockMvcRequestBuilders.post(FLEET + "/vehicles/" + vehicle + "/" + kind + "/close"),
        Map.of("validTo", to));
  }

  private ResultActions reading(String t, String token, String vehicle, LocalDate date, String km)
      throws Exception {
    return sendJson(
        t,
        token,
        MockMvcRequestBuilders.post(FLEET + "/vehicles/" + vehicle + "/odometer-readings"),
        Map.of("readingDate", date.toString(), "odometerKm", km));
  }

  private ResultActions legOdometer(String t, String token, String leg, String start, String end)
      throws Exception {
    return sendJson(
        t,
        token,
        MockMvcRequestBuilders.put(FLEET + "/legs/" + leg + "/odometer"),
        Map.of("startOdometer", start, "endOdometer", end));
  }

  /** Tüm izinli rol, kapsamı verilen iş yerine daraltılmış kullanıcı. */
  private String limitedUser(Ctx c, String branch) throws Exception {
    String role =
        created(
            sendJson(
                c.t(),
                null,
                MockMvcRequestBuilders.post("/api/v1/identity/roles"),
                Map.of(
                    "code",
                    "SUBE_FILO",
                    "name",
                    "Şube filo",
                    "priority",
                    5,
                    "landingPath",
                    "/fleet",
                    "permissions",
                    List.of(
                        "FLEET_VIEW",
                        "FLEET_EDIT",
                        "SHIPMENT_VIEW",
                        "SHIPMENT_DISPATCH",
                        "BRANCH_VIEW"))));
    String email = "sube@" + c.t() + ".test";
    sendJson(
            c.t(),
            null,
            MockMvcRequestBuilders.post("/api/v1/identity/users"),
            Map.of("email", email, "fullName", "Şube", "roleIds", List.of(role)))
        .andExpect(status().isCreated());
    String token = acceptInviteAndLogin(c.t(), email);
    String userId = null;
    for (JsonNode user :
        body(send(c.t(), null, get("/api/v1/identity/users").param("size", "100")))
            .get("content")) {
      if (email.equals(user.get("email").asText())) {
        userId = user.get("id").asText();
      }
    }
    Map<String, Object> scope = new HashMap<>();
    scope.put("scope", "LIMITED");
    scope.put("branchIds", List.of(branch));
    scope.put("defaultBranchId", branch);
    sendJson(
            c.t(),
            null,
            MockMvcRequestBuilders.put("/api/v1/identity/users/" + userId + "/branch-scope"),
            scope)
        .andExpect(status().isOk());
    return token;
  }

  private String inviteAndLogin(String t, String email, String roleCode) throws Exception {
    String roleId = null;
    for (JsonNode role : body(send(t, null, get("/api/v1/identity/roles")))) {
      if (roleCode.equals(role.get("code").asText())) {
        roleId = role.get("id").asText();
      }
    }
    sendJson(
            t,
            null,
            MockMvcRequestBuilders.post("/api/v1/identity/users"),
            Map.of("email", email, "fullName", "Test", "roleIds", List.of(roleId)))
        .andExpect(status().isCreated());
    return acceptInviteAndLogin(t, email);
  }

  /** {@code token} null ise patron. */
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

  private String created(ResultActions actions) throws Exception {
    return body(actions.andExpect(status().isCreated())).get("id").asText();
  }

  private static void expect(ResultActions result, int status, String code) throws Exception {
    result.andExpect(status().is(status)).andExpect(jsonPath("$.code").value(code));
  }
}
