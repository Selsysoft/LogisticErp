package org.ece.blackrose.shipment.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.shipment.domain.ShipmentLeg;
import org.ece.blackrose.shipment.service.ProfitBasis.LegShare;
import org.ece.blackrose.shipment.service.ProfitBasis.ShipmentProfit;
import org.junit.jupiter.api.Test;

class ProfitBasisTest {

  private static ShipmentLeg leg(int sequence, BigDecimal start, BigDecimal end, BigDecimal km) {
    ShipmentLeg leg =
        new ShipmentLeg(UUID.randomUUID(), sequence, "A", "B", Instant.EPOCH, Instant.EPOCH);
    leg.recordOdometer(start, end, km);
    return leg;
  }

  private static BigDecimal d(String value) {
    return new BigDecimal(value);
  }

  @Test
  void kmGercekKmYoksaSayacFarki() {
    assertThat(ProfitBasis.km(leg(1, null, null, d("120")))).isEqualByComparingTo("120");
    assertThat(ProfitBasis.km(leg(1, d("1000"), d("1250"), null))).isEqualByComparingTo("250");
    assertThat(ProfitBasis.km(leg(1, d("1000"), d("1250"), BigDecimal.ZERO)))
        .isEqualByComparingTo("250");
    assertThat(ProfitBasis.km(leg(1, d("1000"), d("1000"), null))).isNull();
    assertThat(ProfitBasis.km(leg(1, d("1000"), null, null))).isNull();
    assertThat(ProfitBasis.km(leg(1, null, null, null))).isNull();
  }

  @Test
  void bolusturmeKmOranindaYoksaEsitToplamTutaraEsit() {
    List<BigDecimal> byKm =
        ProfitBasis.weights(List.of(leg(1, null, null, d("200")), leg(2, null, null, d("100"))));
    assertThat(ProfitBasis.split(d("100.00"), byKm)).containsExactly(d("66.67"), d("33.33"));

    List<BigDecimal> equal =
        ProfitBasis.weights(
            List.of(
                leg(1, null, null, d("200")), leg(2, null, null, null), leg(3, null, null, null)));
    List<BigDecimal> shares = ProfitBasis.split(d("100.00"), equal);
    assertThat(shares).containsExactly(d("33.33"), d("33.33"), d("33.34"));
    assertThat(shares.stream().reduce(BigDecimal.ZERO, BigDecimal::add))
        .isEqualByComparingTo("100");

    assertThat(ProfitBasis.split(null, equal)).hasSize(3).containsOnlyNulls();
  }

  @Test
  void etapsizSeferTekAtanmamisPayEtapliSeferPaylarToplamiSefere() {
    List<LegShare> none = ProfitBasis.legShares(List.of(), d("10"), null, d("4"));
    assertThat(none).hasSize(1);
    assertThat(none.get(0).vehicleId()).isNull();
    assertThat(none.get(0).billedRevenueTl()).isEqualByComparingTo("10");
    assertThat(none.get(0).estimatedRevenueTl()).isNull();

    ShipmentLeg first = leg(1, null, null, d("300"));
    first.assignOwnFleet(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
    ShipmentLeg second = leg(2, null, null, d("100"));
    second.assignCarrier(UUID.randomUUID());
    List<LegShare> shares =
        ProfitBasis.legShares(List.of(first, second), d("0.00"), d("1000.00"), d("400.00"));
    assertThat(shares.get(0).vehicleId()).isEqualTo(first.getVehicleId());
    assertThat(shares.get(0).trailerId()).isEqualTo(first.getTrailerId());
    assertThat(shares.get(0).estimatedRevenueTl()).isEqualByComparingTo("750");
    assertThat(shares.get(0).costTl()).isEqualByComparingTo("300");
    assertThat(shares.get(1).carrierAccountId()).isEqualTo(second.getCarrierAccountId());
    assertThat(shares.get(1).estimatedRevenueTl()).isEqualByComparingTo("250");
    assertThat(shares.get(1).billedRevenueTl()).isEqualByComparingTo("0");
  }

  @Test
  void gelirFaturaliArtiTahminiTahminYoksaBos() {
    ShipmentProfit known =
        new ShipmentProfit(
            UUID.randomUUID(),
            "S1",
            null,
            "A",
            "B",
            null,
            d("100"),
            d("50"),
            d("30"),
            false,
            false,
            List.of());
    assertThat(known.revenueTl()).isEqualByComparingTo("150");
    assertThat(known.marginTl()).isEqualByComparingTo("120");
    ShipmentProfit unknown =
        new ShipmentProfit(
            UUID.randomUUID(),
            "S2",
            null,
            "A",
            "B",
            null,
            d("100"),
            null,
            d("30"),
            false,
            false,
            List.of());
    assertThat(unknown.revenueTl()).isNull();
    assertThat(unknown.marginTl()).isNull();
    assertThat(unknown.costBreakdown()).isEmpty();
  }

  // --- P9-B3 (1.20): gider türü kırılımı; kırılım toplamı = gider (taban değişmez)

  @Test
  void kirilimYuvarlanirFarkEnBuyugeToplamGidereEsit() {
    java.util.Map<String, BigDecimal> raw = new java.util.LinkedHashMap<>();
    raw.put("FUEL", d("100.3333"));
    raw.put("COMMISSION", d("50.3333"));
    raw.put("EXPENSE", d("0.3334"));
    List<ProfitBasis.CostKindShare> shares = ProfitBasis.breakdown(raw, d("151.00"));
    assertThat(shares)
        .extracting(ProfitBasis.CostKindShare::kind)
        .containsExactly("FUEL", "COMMISSION", "EXPENSE");
    assertThat(shares.get(0).costTl()).isEqualByComparingTo("100.34");
    assertThat(shares.get(1).costTl()).isEqualByComparingTo("50.33");
    assertThat(shares.get(2).costTl()).isEqualByComparingTo("0.33");
    assertThat(
            shares.stream()
                .map(ProfitBasis.CostKindShare::costTl)
                .reduce(BigDecimal.ZERO, BigDecimal::add))
        .isEqualByComparingTo("151.00");
  }

  @Test
  void geriKazanimVeYakitPayiKirilimdanOkunur() {
    ShipmentProfit profit =
        new ShipmentProfit(
            UUID.randomUUID(),
            "S3",
            null,
            "A",
            "B",
            null,
            d("1000"),
            d("0"),
            d("250.00"),
            true,
            false,
            List.of(),
            List.of(
                new ProfitBasis.CostKindShare("FUEL", d("300.00")),
                new ProfitBasis.CostKindShare(ProfitBasis.FUEL_ALLOCATED_KIND, d("50.00")),
                new ProfitBasis.CostKindShare(ProfitBasis.RECOVERED_KIND, d("-100.00"))));
    assertThat(profit.recoveredTl()).isEqualByComparingTo("100");
    assertThat(profit.fuelAllocatedTl()).isEqualByComparingTo("50");
    assertThat(profit.marginTl()).isEqualByComparingTo("750");
    ShipmentProfit plain =
        new ShipmentProfit(
            UUID.randomUUID(),
            "S4",
            null,
            "A",
            "B",
            null,
            d("1"),
            d("0"),
            d("0"),
            false,
            false,
            List.of());
    assertThat(plain.recoveredTl()).isEqualByComparingTo("0");
    assertThat(plain.fuelAllocatedTl()).isEqualByComparingTo("0");
  }

  @Test
  void kirilimEksiGeriKazanimlaToplamGidereEsit() {
    java.util.Map<String, BigDecimal> raw = new java.util.LinkedHashMap<>();
    raw.put("FUEL", d("400"));
    raw.put(ProfitBasis.RECOVERED_KIND, d("-400"));
    raw.put("TOLL", d("100"));
    List<ProfitBasis.CostKindShare> shares = ProfitBasis.breakdown(raw, d("100.00"));
    assertThat(shares).hasSize(3);
    assertThat(shares.get(1).costTl()).isEqualByComparingTo("-400");
  }

  @Test
  void kirilimSifirKalemleriAtlarBosGiderBosListe() {
    java.util.Map<String, BigDecimal> raw = new java.util.LinkedHashMap<>();
    raw.put("TOLL", d("0"));
    assertThat(ProfitBasis.breakdown(raw, d("0.00"))).isEmpty();
    assertThat(ProfitBasis.breakdown(java.util.Map.of(), d("0.00"))).isEmpty();
  }
}
