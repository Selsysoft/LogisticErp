package org.ece.blackrose.fleet.tour;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.ece.blackrose.fleet.tour.TourSheetCalculator.FuelCheck;
import org.ece.blackrose.fleet.tour.TourSheetCalculator.FuelInputs;
import org.ece.blackrose.fleet.tour.TourSheetCalculator.PricePoint;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostPeriod;
import org.junit.jupiter.api.Test;

/** 14 §5 formülleri; rakamlar müşterinin tur tablolarından (Soner Fansa, Emrah Ekim/Kasım). */
class TourSheetCalculatorTest {

  private static BigDecimal d(String value) {
    return new BigDecimal(value);
  }

  @Test
  void sonerFansaNetKarVeOdenecek() {
    BigDecimal tank = TourSheetCalculator.tankAdjustment(d("1120"), d("0"), d("0.69"));
    assertThat(tank).isEqualByComparingTo("-772.80");
    BigDecimal net =
        TourSheetCalculator.net(d("14800"), d("3736"), d("0"), d("2573"), d("869"), tank);
    assertThat(net).isEqualByComparingTo("6849.20");
    // Ödenecek = (masraf 176 + sefer 3000 + yemek 500; T1 şirketçe ödendi) − avanslar 3000.
    assertThat(TourSheetCalculator.payable(d("3676"), d("3000"))).isEqualByComparingTo("676");
  }

  @Test
  void musteriVeSoforPayiKardanDusmezDepoFarkiBossaSifir() {
    assertThat(TourSheetCalculator.net(d("1000"), d("300"), d("100"), d("200"), d("50"), null))
        .isEqualByComparingTo("550");
    assertThat(TourSheetCalculator.net(null, null, null, null, null, null))
        .isEqualByComparingTo("0");
    assertThat(TourSheetCalculator.payable(null, d("10"))).isEqualByComparingTo("-10");
  }

  @Test
  void depoFarkiIsaretiyleKaraEklenir() {
    // Emrah Ekim +55 L, Kasım −793 L (0,69 $/L).
    assertThat(TourSheetCalculator.tankAdjustment(d("1000"), d("1055"), d("0.69")))
        .isEqualByComparingTo("37.95");
    assertThat(TourSheetCalculator.tankAdjustment(d("1053"), d("260"), d("0.69")))
        .isEqualByComparingTo("-547.17");
    assertThat(TourSheetCalculator.tankAdjustment(null, d("1"), d("1"))).isNull();
    assertThat(TourSheetCalculator.tankAdjustment(d("1"), null, d("1"))).isNull();
    assertThat(TourSheetCalculator.tankAdjustment(d("1"), d("1"), null)).isNull();
  }

  @Test
  void emrahKasimYakitAcigi125Litre() {
    FuelCheck check =
        TourSheetCalculator.reconcile(
            new FuelInputs(
                d("1053"),
                d("260"),
                d("3171"),
                d("3049"),
                d("12553"),
                null,
                d("10"),
                d("50"),
                d("290"),
                null));
    assertThat(check.purchased()).isEqualByComparingTo("4224");
    assertThat(check.consumed()).isEqualByComparingTo("3964");
    assertThat(check.reeferLiters()).isEqualByComparingTo("500");
    assertThat(check.expected()).isEqualByComparingTo("3839");
    assertThat(check.shortageLiters()).isEqualByComparingTo("125");
    assertThat(check.litersPer100Km()).isEqualByComparingTo("31.58");
    assertThat(TourSheetCalculator.shortageAmount(check.shortageLiters(), d("0.923")))
        .isEqualByComparingTo("115.38");
  }

  @Test
  void frigoSaatiOncelikliToleransDuserAcikEksiOlmaz() {
    FuelCheck hours =
        TourSheetCalculator.reconcile(
            new FuelInputs(
                d("100"), d("0"), d("900"), d("800"), null, d("20"), d("5"), d("2"), null,
                d("50")));
    assertThat(hours.reeferLiters()).isEqualByComparingTo("40");
    assertThat(hours.expected()).isEqualByComparingTo("840");
    assertThat(hours.shortageLiters()).isEqualByComparingTo("110");
    assertThat(hours.litersPer100Km()).isNull();

    FuelCheck surplus =
        TourSheetCalculator.reconcile(
            new FuelInputs(
                d("0"), d("0"), d("100"), d("200"), d("0"), null, null, null, null, null));
    assertThat(surplus.reeferLiters()).isEqualByComparingTo("0");
    assertThat(surplus.shortageLiters()).isEqualByComparingTo("0");
    assertThat(surplus.litersPer100Km()).isNull();
  }

  @Test
  void eksikGirdideMutabakatBos() {
    FuelCheck noTank =
        TourSheetCalculator.reconcile(
            new FuelInputs(null, d("10"), d("100"), d("50"), null, null, null, null, null, null));
    assertThat(noTank.purchased()).isNull();
    assertThat(noTank.consumed()).isNull();
    assertThat(noTank.shortageLiters()).isNull();
    FuelCheck noTelemetry =
        TourSheetCalculator.reconcile(
            new FuelInputs(d("10"), null, null, null, null, null, null, null, null, null));
    assertThat(noTelemetry.purchased()).isEqualByComparingTo("10");
    assertThat(noTelemetry.consumed()).isNull();
    assertThat(noTelemetry.expected()).isNull();
    assertThat(TourSheetCalculator.shortageAmount(null, d("1"))).isNull();
    assertThat(TourSheetCalculator.shortageAmount(d("1"), null)).isNull();
  }

  @Test
  void sabitPayDonemeGoreVeAmortismanAlisBoluAltmis() {
    assertThat(TourSheetCalculator.tourShare(d("1560"), FixedCostPeriod.YEAR))
        .isEqualByComparingTo("130");
    assertThat(TourSheetCalculator.tourShare(d("269"), FixedCostPeriod.MONTH))
        .isEqualByComparingTo("269");
    assertThat(TourSheetCalculator.tourShare(d("230"), FixedCostPeriod.TOUR))
        .isEqualByComparingTo("230");
    assertThat(TourSheetCalculator.monthlyDepreciation(d("600000"))).isEqualByComparingTo("10000");
    LocalDate bought = LocalDate.of(2021, 1, 15);
    assertThat(TourSheetCalculator.depreciating(bought, LocalDate.of(2026, 1, 14))).isTrue();
    assertThat(TourSheetCalculator.depreciating(bought, LocalDate.of(2026, 1, 15))).isFalse();
    assertThat(TourSheetCalculator.depreciating(null, LocalDate.of(2040, 1, 1))).isTrue();
  }

  @Test
  void agirlikliVeEnYuksekLitreFiyati() {
    List<PricePoint> points =
        List.of(
            new PricePoint(d("3575"), d("2482")),
            new PricePoint(d("1000"), d("923")),
            new PricePoint(null, d("5")),
            new PricePoint(d("0"), d("5")));
    assertThat(TourSheetCalculator.weightedPrice(points)).isEqualByComparingTo("0.744262");
    assertThat(TourSheetCalculator.maxPrice(points)).isEqualByComparingTo("0.923");
    assertThat(TourSheetCalculator.weightedPrice(List.of())).isNull();
    assertThat(TourSheetCalculator.maxPrice(List.of())).isNull();
  }

  @Test
  void gorunumParaBirimineCeviri() {
    assertThat(TourSheetCalculator.convert(d("3040"), BigDecimal.ONE, d("40")))
        .isEqualByComparingTo("76.00");
    assertThat(TourSheetCalculator.convert(d("1"), d("40"), d("40"), TourSheetCalculator.PRICE))
        .isEqualByComparingTo("1");
    assertThat(TourSheetCalculator.convert(null, d("1"), d("1"))).isNull();
    assertThat(TourSheetCalculator.convert(d("1"), null, d("1"))).isNull();
    assertThat(TourSheetCalculator.convert(d("1"), d("1"), null)).isNull();
    assertThat(TourSheetCalculator.convert(d("1"), d("1"), d("0"))).isNull();
    assertThat(TourSheetCalculator.money(null)).isNull();
  }
}
