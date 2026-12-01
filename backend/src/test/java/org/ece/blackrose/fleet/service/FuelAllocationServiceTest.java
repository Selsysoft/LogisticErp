package org.ece.blackrose.fleet.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.fleet.service.FuelAllocationService.Fill;
import org.ece.blackrose.fleet.service.FuelAllocationService.Share;
import org.ece.blackrose.fleet.service.FuelAllocationService.Tank;
import org.ece.blackrose.fleet.service.VehicleExpenseTripLink.LegOdometer;
import org.junit.jupiter.api.Test;

/** P7-B2 (7.2, 7.3): depo → sefer paylaştırmasının saf hesabı. */
class FuelAllocationServiceTest {

  private static final UUID VEHICLE = UUID.randomUUID();
  private static final UUID DRIVER_A = UUID.randomUUID();
  private static final UUID DRIVER_B = UUID.randomUUID();
  private static final LocalDate D0 = LocalDate.of(2026, 1, 1);
  private static final LocalDate FROM = LocalDate.of(2025, 1, 1);
  private static final LocalDate TO = LocalDate.of(2027, 1, 1);

  @Test
  void ikiSefereYayilanDepoKmOranindaPaylasilirToplamDepoyaEsit() {
    List<Fill> fills =
        List.of(fill(0, "0", "50", false, "0"), fill(5, "1000", "300", false, "9000"));
    List<LegOdometer> legs = List.of(leg(DRIVER_A, "0", "400"), leg(DRIVER_B, "400", "1000"));

    List<Tank> tanks = FuelAllocationService.tanks(fills, legs, FROM, TO);

    assertThat(tanks).hasSize(1);
    Tank tank = tanks.get(0);
    assertThat(tank.km()).isEqualByComparingTo("1000");
    assertThat(tank.liters()).isEqualByComparingTo("300");
    assertThat(tank.shares()).hasSize(2);
    assertThat(tank.shares().get(0).liters()).isEqualByComparingTo("120");
    assertThat(tank.shares().get(0).tl()).isEqualByComparingTo("3600");
    assertThat(tank.shares().get(1).liters()).isEqualByComparingTo("180");
    assertThat(tank.shares().get(1).tl()).isEqualByComparingTo("5400");
    assertThat(sumLiters(tank)).isEqualByComparingTo(tank.liters());
  }

  @Test
  void yuvarlamaFarkiSonPayaYazilir() {
    List<Fill> fills = List.of(fill(0, "0", "10", false, "0"), fill(3, "900", "100", false, "100"));
    List<LegOdometer> legs =
        List.of(
            leg(DRIVER_A, "0", "300"), leg(DRIVER_A, "300", "600"), leg(DRIVER_B, "600", "900"));

    Tank tank = FuelAllocationService.tanks(fills, legs, FROM, TO).get(0);

    assertThat(tank.shares())
        .extracting(Share::liters)
        .map(BigDecimal::toPlainString)
        .containsExactly("33.33", "33.33", "33.34");
    assertThat(tank.shares())
        .extracting(Share::tl)
        .map(BigDecimal::toPlainString)
        .containsExactly("33.33", "33.33", "33.34");
    assertThat(sumLiters(tank)).isEqualByComparingTo("100");
  }

  @Test
  void seferDisiKmAractaKalirSonPaydir() {
    List<Fill> fills =
        List.of(fill(0, "1000", "40", false, "0"), fill(4, "2000", "250", false, "10000"));
    // Etap deponun ortasında başlar, sonrasına taşar: yalnız örtüşen 500 km paylaşır.
    List<LegOdometer> legs = List.of(leg(DRIVER_A, "1500", "2500"));

    Tank tank = FuelAllocationService.tanks(fills, legs, FROM, TO).get(0);

    assertThat(tank.shares()).hasSize(2);
    assertThat(tank.shares().get(0).leg()).isNotNull();
    assertThat(tank.shares().get(0).km()).isEqualByComparingTo("500");
    assertThat(tank.shares().get(0).liters()).isEqualByComparingTo("125");
    Share nonTrip = tank.shares().get(1);
    assertThat(nonTrip.leg()).isNull();
    assertThat(nonTrip.km()).isEqualByComparingTo("500");
    assertThat(nonTrip.liters()).isEqualByComparingTo("125");
    assertThat(nonTrip.tl()).isEqualByComparingTo("5000");
  }

  @Test
  void kismiDolumlarSonrakiTamDolumaEklenirIlkTamDolumOncesiSayilmaz() {
    List<Fill> fills =
        List.of(
            fill(0, "100", "30", true, "900"), // ilk tam dolumdan önce: sayılmaz
            fill(1, "200", "60", false, "1800"), // çapa
            fill(2, "500", "40", true, "1200"),
            fill(3, "1200", "160", false, "4800"),
            fill(4, "1300", "20", true, "600")); // kapanmamış depo
    Tank tank = FuelAllocationService.tanks(fills, List.of(), FROM, TO).get(0);

    assertThat(FuelAllocationService.tanks(fills, List.of(), FROM, TO)).hasSize(1);
    assertThat(tank.startKm()).isEqualByComparingTo("200");
    assertThat(tank.endKm()).isEqualByComparingTo("1200");
    assertThat(tank.liters()).isEqualByComparingTo("200");
    assertThat(tank.tl()).isEqualByComparingTo("6000");
    assertThat(tank.startDate()).isEqualTo(D0.plusDays(1));
    assertThat(tank.endDate()).isEqualTo(D0.plusDays(3));
    assertThat(tank.shares()).singleElement().satisfies(s -> assertThat(s.leg()).isNull());
  }

  @Test
  void donemDisiVeKmsizDepoAtlanir() {
    List<Fill> fills =
        List.of(
            fill(0, "0", "10", false, "0"),
            fill(1, "0", "10", false, "100"), // 0 km: atlanır
            fill(2, "500", "50", false, "500"),
            fill(40, "1000", "50", false, "500")); // dönem dışı kapanış
    List<Tank> tanks = FuelAllocationService.tanks(fills, List.of(), D0, D0.plusDays(10));

    assertThat(tanks)
        .singleElement()
        .satisfies(t -> assertThat(t.km()).isEqualByComparingTo("500"));
  }

  @Test
  void ustUsteBinenEtaplarDepoKmsiniAsamaz() {
    List<Fill> fills = List.of(fill(0, "0", "10", false, "0"), fill(1, "100", "20", false, "200"));
    List<LegOdometer> legs = List.of(leg(DRIVER_A, "0", "100"), leg(DRIVER_B, "0", "100"));

    Tank tank = FuelAllocationService.tanks(fills, legs, FROM, TO).get(0);

    assertThat(tank.shares()).hasSize(2);
    assertThat(tank.shares())
        .extracting(Share::liters)
        .map(BigDecimal::toPlainString)
        .containsExactly("10.00", "10.00");
  }

  @Test
  void suruculerinOrtalamasiYalnizSeferPaylarindan() {
    List<Fill> fills =
        List.of(
            fill(0, "0", "10", false, "0"),
            fill(1, "1000", "300", false, "0"),
            fill(2, "2000", "500", false, "0")); // ikinci depo seferi yok
    List<LegOdometer> legs = List.of(leg(DRIVER_A, "0", "1000"));
    List<Tank> tanks = FuelAllocationService.tanks(fills, legs, FROM, TO);

    Map<UUID, BigDecimal[]> totals = FuelAllocationService.driverTotals(tanks);

    assertThat(totals).containsOnlyKeys(DRIVER_A);
    assertThat(FuelAllocationService.per100(totals.get(DRIVER_A)[0], totals.get(DRIVER_A)[1]))
        .isEqualByComparingTo("30");
    assertThat(FuelAllocationService.per100(BigDecimal.ONE, BigDecimal.ZERO)).isNull();
  }

  @Test
  void kdvAyristirilmisDolumNetTlIleSayilirBosSurucuListesiSorgusuz() {
    assertThat(
            FuelAllocationService.netTl(
                new BigDecimal("1200"), new BigDecimal("1000"), new BigDecimal("1200")))
        .isEqualByComparingTo("1000");
    assertThat(FuelAllocationService.netTl(new BigDecimal("500"), null, new BigDecimal("500")))
        .isEqualByComparingTo("500");
    assertThat(new FuelAllocationService(null, null, null, null, null).driverAverages(List.of()))
        .isEmpty();
  }

  private static BigDecimal sumLiters(Tank tank) {
    BigDecimal sum = BigDecimal.ZERO;
    for (Share share : tank.shares()) {
      sum = sum.add(share.liters());
    }
    return sum;
  }

  private static final List<Integer> SEQ = new ArrayList<>();

  @Test
  void seferePaylarTlEtapBasinaToplanirSefereBagliAlimHavuzdaSifirdir() {
    // Paket 16b: sefere doğrudan bağlı alımın TL'si havuzda 0 (poolFills); litre/km aynı kalır.
    List<Fill> fills =
        List.of(
            fill(0, "0", "50", false, "0"),
            fill(2, "500", "100", true, "0"),
            fill(5, "1000", "200", false, "6000"));
    LegOdometer a = leg(DRIVER_A, "0", "500");
    LegOdometer b = leg(DRIVER_B, "500", "1000");
    List<Tank> tanks = FuelAllocationService.tanks(fills, List.of(a, b), FROM, TO);

    Map<UUID, BigDecimal> tl = FuelAllocationService.legTl(tanks);
    assertThat(tl.get(a.legId())).isEqualByComparingTo("3000");
    assertThat(tl.get(b.legId())).isEqualByComparingTo("3000");
    assertThat(tanks.get(0).liters()).isEqualByComparingTo("300");
    assertThat(FuelAllocationService.per100(tanks.get(0).liters(), tanks.get(0).km()))
        .isEqualByComparingTo("30");
    assertThat(FuelAllocationService.legTl(List.of())).isEmpty();
  }

  @Test
  void seferDisiPayTlHaritasinaGirmez() {
    List<Fill> fills =
        List.of(fill(0, "0", "10", false, "0"), fill(3, "1000", "100", false, "1000"));
    LegOdometer a = leg(DRIVER_A, "0", "250");
    Map<UUID, BigDecimal> tl =
        FuelAllocationService.legTl(FuelAllocationService.tanks(fills, List.of(a), FROM, TO));
    assertThat(tl).containsOnlyKeys(a.legId());
    assertThat(tl.get(a.legId())).isEqualByComparingTo("250");
  }

  @Test
  void bosAracKumesiSorgusuzBos() {
    FuelAllocationService service = new FuelAllocationService(null, null, null, null, null);
    assertThat(service.tripFuelTl(List.of(), FROM, TO)).isEmpty();
    assertThat(service.tripFuelTl(List.of(VEHICLE), TO, FROM)).isEmpty();
  }

  private static Fill fill(int day, String km, String liters, boolean partial, String tl) {
    return new Fill(
        VEHICLE,
        UUID.randomUUID(),
        D0.plusDays(day),
        new BigDecimal(km),
        new BigDecimal(liters),
        partial,
        new BigDecimal(tl));
  }

  private static LegOdometer leg(UUID driver, String start, String end) {
    SEQ.add(SEQ.size());
    return new LegOdometer(
        UUID.randomUUID(),
        UUID.randomUUID(),
        "S-" + SEQ.size(),
        VEHICLE,
        driver,
        Instant.parse("2026-01-01T08:00:00Z"),
        new BigDecimal(start),
        new BigDecimal(end));
  }
}
