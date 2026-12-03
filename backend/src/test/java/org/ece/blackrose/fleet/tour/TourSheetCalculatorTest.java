package org.ece.blackrose.fleet.tour;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.fleet.tour.TourSheetCalculator.FuelCheck;
import org.ece.blackrose.fleet.tour.TourSheetCalculator.FuelInputs;
import org.ece.blackrose.fleet.tour.TourSheetCalculator.PricePoint;
import org.ece.blackrose.fleet.tour.TourSheetCalculator.ShareInput;
import org.ece.blackrose.fleet.tour.TourSheetCalculator.ShareResult;
import org.ece.blackrose.fleet.tour.TourSheetService.Purchase;
import org.ece.blackrose.fleet.tour.TourSheetService.RawShare;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostAllocation;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostKind;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostPeriod;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostScope;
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
  void frigoSaatiOncelikliToleransYalnizBilgiAcikEksiOlmaz() {
    FuelCheck hours =
        TourSheetCalculator.reconcile(
            new FuelInputs(
                d("100"), d("0"), d("900"), d("800"), null, d("20"), d("5"), d("2"), null,
                d("50")));
    assertThat(hours.reeferLiters()).isEqualByComparingTo("40");
    assertThat(hours.expected()).isEqualByComparingTo("840");
    // Tolerans (50 L) yalnız bilgidir (K12b): açık 1000 − 840 = 160.
    assertThat(hours.shortageLiters()).isEqualByComparingTo("160");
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

  // ------------------------------------------------------------------ K12b sabit pay dağıtımı

  private static LocalDate day(String value) {
    return LocalDate.parse(value);
  }

  private static ShareInput<String> in(
      String ref, String group, String from, String to, String amount, FixedCostPeriod period) {
    return new ShareInput<>(
        ref,
        group,
        from == null ? null : day(from),
        to == null ? null : day(to),
        d(amount),
        period);
  }

  private static ShareResult<String> result(List<ShareResult<String>> results, String ref) {
    return results.stream().filter(r -> r.input().ref().equals(ref)).findFirst().orElseThrow();
  }

  @Test
  void gunOraniYillikAylikVeTurTanimi() {
    // 20 günlük tur: YIL 3.650 → 10/gün = 200; AY 300 → 3.600 ÷ 365 × 20 = 197,26; TUR aynen.
    List<ShareInput<String>> inputs =
        List.of(
            in("yil", "a", "2025-01-01", null, "3650", FixedCostPeriod.YEAR),
            in("ay", "b", "2025-01-01", null, "300", FixedCostPeriod.MONTH),
            in("tur", "c", "2025-01-01", null, "230", FixedCostPeriod.TOUR),
            in("gelecek", "d", "2026-06-01", null, "999", FixedCostPeriod.MONTH));
    List<ShareResult<String>> results =
        TourSheetCalculator.allocate(
            inputs,
            day("2026-01-01"),
            day("2026-01-20"),
            day("2026-01-01"),
            FixedCostAllocation.DAILY_PRORATA);
    assertThat(results).hasSize(3);
    assertThat(result(results, "yil").amount()).isEqualByComparingTo("200.00");
    assertThat(result(results, "yil").days()).isEqualTo(20);
    assertThat(result(results, "ay").amount()).isEqualByComparingTo("197.26");
    assertThat(result(results, "tur").amount()).isEqualByComparingTo("230.00");
    // Etkin başlangıç boşsa tur başlangıcı.
    assertThat(
            TourSheetCalculator.allocate(
                    inputs,
                    day("2026-01-01"),
                    day("2026-01-20"),
                    null,
                    FixedCostAllocation.DAILY_PRORATA)
                .get(0)
                .amount())
        .isEqualByComparingTo("200.00");
  }

  @Test
  void dinlenmeKuraliBoslukEsiktenKisaysaTuraEklenir() {
    LocalDate start = day("2026-01-10");
    // 7, 8, 9 Ocak boş (3 gün < 5): tur 7 Ocak'tan sayılır.
    assertThat(TourSheetCalculator.effectiveStart(start, day("2026-01-06"), 5))
        .isEqualTo(day("2026-01-07"));
    // 7 gün boşluk (≥ 5): boşta sayılır, başlangıç aynen.
    assertThat(TourSheetCalculator.effectiveStart(start, day("2026-01-02"), 5)).isEqualTo(start);
    // Tam eşik (5 gün) eklenmez; bitişik tur ve önceki tur yokken aynen.
    assertThat(TourSheetCalculator.effectiveStart(start, day("2026-01-04"), 5)).isEqualTo(start);
    assertThat(TourSheetCalculator.effectiveStart(start, day("2026-01-09"), 5)).isEqualTo(start);
    assertThat(TourSheetCalculator.effectiveStart(start, null, 5)).isEqualTo(start);
    assertThat(TourSheetCalculator.effectiveStart(start, day("2026-01-12"), 5)).isEqualTo(start);
    // Dinlenme günleri payı büyütür: 3 + 10 gün × 10 = 130.
    List<ShareResult<String>> results =
        TourSheetCalculator.allocate(
            List.of(in("yil", "a", null, null, "3650", FixedCostPeriod.YEAR)),
            start,
            day("2026-01-19"),
            TourSheetCalculator.effectiveStart(start, day("2026-01-06"), 5),
            FixedCostAllocation.DAILY_PRORATA);
    assertThat(results.get(0).days()).isEqualTo(13);
    assertThat(results.get(0).amount()).isEqualByComparingTo("130.00");
  }

  @Test
  void turBasinaAylikPaydaTurBitismdeGecerliTekTanim() {
    // Kasko tur ortasında yenilendi: yalnız bitişte geçerli olan (yeni) poliçe yazılır.
    List<ShareInput<String>> inputs =
        List.of(
            in("eski", "kasko", "2025-01-15", "2026-01-14", "269", FixedCostPeriod.MONTH),
            in("yeni", "kasko", "2026-01-15", null, "300", FixedCostPeriod.MONTH),
            in("bakim", "bakim", "2025-01-01", null, "230", FixedCostPeriod.TOUR),
            in("vergi", "vergi", "2025-01-01", null, "1560", FixedCostPeriod.YEAR));
    List<ShareResult<String>> results =
        TourSheetCalculator.allocate(
            inputs,
            day("2026-01-01"),
            day("2026-01-30"),
            day("2026-01-01"),
            FixedCostAllocation.TOUR_MONTHLY);
    assertThat(results).extracting(r -> r.input().ref()).containsExactly("yeni", "bakim", "vergi");
    assertThat(result(results, "yeni").amount()).isEqualByComparingTo("300");
    assertThat(result(results, "yeni").days()).isNull();
    assertThat(result(results, "vergi").amount()).isEqualByComparingTo("130");
    // Bitişte geçerli tanım yoksa turla kesişen en geç başlayan; ikisi de bitişte geçerliyse en
    // geç başlayan.
    List<ShareResult<String>> expired =
        TourSheetCalculator.allocate(
            List.of(
                in("ilk", "k", "2024-01-01", "2026-01-05", "100", FixedCostPeriod.MONTH),
                in("son", "k", "2025-01-01", "2026-01-10", "200", FixedCostPeriod.MONTH),
                in("uzak", "k", "2020-01-01", "2020-12-31", "999", FixedCostPeriod.MONTH)),
            day("2026-01-01"),
            day("2026-01-30"),
            day("2026-01-01"),
            FixedCostAllocation.TOUR_MONTHLY);
    assertThat(expired).extracting(r -> r.input().ref()).containsExactly("son");
    List<ShareResult<String>> both =
        TourSheetCalculator.allocate(
            List.of(
                in("genel", "k", null, null, "100", FixedCostPeriod.MONTH),
                in("ozel", "k", "2025-06-01", null, "150", FixedCostPeriod.MONTH)),
            day("2026-01-01"),
            day("2026-01-30"),
            day("2026-01-01"),
            FixedCostAllocation.TOUR_MONTHLY);
    assertThat(both).extracting(r -> r.input().ref()).containsExactly("ozel");
  }

  @Test
  void gunOranindaYenilemeCiftPayYazmaz() {
    // Eski poliçe açık uçlu kalmış, yenisi 15 Ocak'ta başlıyor: her gün tek kazanan.
    List<ShareInput<String>> inputs =
        List.of(
            in("eski", "kasko", "2025-01-01", null, "3650", FixedCostPeriod.YEAR),
            in("yeni", "kasko", "2026-01-15", null, "7300", FixedCostPeriod.YEAR),
            in("tur1", "tur", "2025-01-01", "2026-01-10", "300", FixedCostPeriod.TOUR),
            in("tur2", "tur", "2026-01-11", null, "600", FixedCostPeriod.TOUR));
    List<ShareResult<String>> results =
        TourSheetCalculator.allocate(
            inputs,
            day("2026-01-01"),
            day("2026-01-30"),
            day("2026-01-01"),
            FixedCostAllocation.DAILY_PRORATA);
    assertThat(result(results, "eski").days()).isEqualTo(14);
    assertThat(result(results, "eski").amount()).isEqualByComparingTo("140.00");
    assertThat(result(results, "yeni").days()).isEqualTo(16);
    assertThat(result(results, "yeni").amount()).isEqualByComparingTo("320.00");
    // TUR dönemli tanımlar gün oranıyla bölünür: 300 × 10/30 + 600 × 20/30.
    assertThat(result(results, "tur1").amount()).isEqualByComparingTo("100.00");
    assertThat(result(results, "tur2").amount()).isEqualByComparingTo("400.00");
  }

  @Test
  void aySiniriYediArtiYirmiUcGun() {
    LocalDate start = day("2026-01-25");
    LocalDate end = day("2026-02-23");
    assertThat(TourSheetCalculator.days(start, end)).isEqualTo(30);
    assertThat(TourSheetCalculator.overlapDays(start, end, day("2026-01-01"), day("2026-01-31")))
        .isEqualTo(7);
    assertThat(TourSheetCalculator.overlapDays(start, end, day("2026-02-01"), day("2026-02-28")))
        .isEqualTo(23);
    assertThat(TourSheetCalculator.overlapDays(start, end, day("2026-03-01"), day("2026-03-31")))
        .isZero();
    BigDecimal jan = TourSheetCalculator.prorate(d("869"), start, end, YearMonth.of(2026, 1));
    BigDecimal feb = TourSheetCalculator.prorate(d("869"), start, end, YearMonth.of(2026, 2));
    assertThat(jan).isEqualByComparingTo("202.77");
    assertThat(feb).isEqualByComparingTo("666.23");
    assertThat(jan.add(feb)).isEqualByComparingTo("869.00");
    assertThat(TourSheetCalculator.prorate(null, start, end, YearMonth.of(2026, 1))).isNull();
  }

  @Test
  void ayinSabitGideriGunOraniylaTurTanimiHaric() {
    List<ShareInput<String>> inputs =
        List.of(
            in("ay", "a", "2025-01-01", null, "300", FixedCostPeriod.MONTH),
            in("yil", "b", "2026-02-15", null, "1200", FixedCostPeriod.YEAR),
            in("tur", "c", "2025-01-01", null, "230", FixedCostPeriod.TOUR),
            in("bitti", "d", "2025-01-01", "2025-12-31", "50", FixedCostPeriod.MONTH));
    List<ShareResult<String>> results =
        TourSheetCalculator.monthCost(inputs, YearMonth.of(2026, 2));
    assertThat(results).extracting(r -> r.input().ref()).containsExactly("ay", "yil");
    assertThat(result(results, "ay").amount()).isEqualByComparingTo("300.00");
    assertThat(result(results, "ay").days()).isEqualTo(28);
    // 1.200 ÷ 12 × 14 ÷ 28 = 50.
    assertThat(result(results, "yil").amount()).isEqualByComparingTo("50.00");
  }

  @Test
  void payGirdileriAmortismanVeTurBasinaTekPayGrubu() {
    UUID truck = UUID.randomUUID();
    FixedCostDefinition kasko =
        definition(FixedCostScope.VEHICLE, truck, FixedCostKind.INSURANCE_KASKO, "Kasko", "269");
    FixedCostDefinition gps =
        definition(FixedCostScope.TENANT, null, FixedCostKind.OTHER, "GPS", "10");
    FixedCostDefinition phone =
        definition(FixedCostScope.TENANT, null, FixedCostKind.OTHER, " Telefon ", "20");
    assertThat(TourSheetService.group(gps)).isNotEqualTo(TourSheetService.group(phone));
    assertThat(TourSheetService.group(phone)).endsWith("|telefon");
    Purchase bought = new Purchase(truck, "34ABC01", d("600000"), "TRY", day("2021-01-15"));
    Purchase old = new Purchase(UUID.randomUUID(), "34OLD01", d("60000"), "TRY", day("2015-01-01"));
    LocalDate from = day("2026-01-01");
    LocalDate to = day("2026-01-10");
    // Alıştan 60 ay sonra (2026-01-14) amortisman biter: TOUR_MONTHLY'de bitişte sürüyorsa yazılır.
    List<ShareInput<RawShare>> monthly =
        TourSheetService.shareInputs(
            List.of(kasko, gps, phone), List.of(bought, old), from, to, true);
    assertThat(monthly).hasSize(4);
    ShareInput<RawShare> depreciation = monthly.get(3);
    assertThat(depreciation.ref().definitionId()).isNull();
    assertThat(depreciation.ref().label()).contains("34ABC01");
    assertThat(depreciation.amount()).isEqualByComparingTo("10000");
    assertThat(depreciation.validTo()).isEqualTo(day("2026-01-14"));
    // Gün oranında geçerlilik süresiyle girer (eski araç da girdi olur, gün yarışında elenir).
    assertThat(TourSheetService.shareInputs(List.of(kasko), List.of(bought, old), from, to, false))
        .hasSize(3);
    // Amortisman tanımı varsa varsayılan yazılmaz.
    FixedCostDefinition defined =
        definition(FixedCostScope.VEHICLE, truck, FixedCostKind.DEPRECIATION, "Amortisman", "100");
    assertThat(TourSheetService.shareInputs(List.of(defined), List.of(bought), from, to, true))
        .extracting(i -> i.ref().definitionId())
        .containsExactly(defined.getId());
  }

  private static FixedCostDefinition definition(
      FixedCostScope scope, UUID vehicle, FixedCostKind kind, String label, String amount) {
    return new FixedCostDefinition(
        new FixedCostDefinition.Fields(
            scope,
            vehicle,
            null,
            null,
            kind,
            label,
            d(amount),
            "USD",
            FixedCostPeriod.MONTH,
            day("2025-01-01"),
            null));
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
