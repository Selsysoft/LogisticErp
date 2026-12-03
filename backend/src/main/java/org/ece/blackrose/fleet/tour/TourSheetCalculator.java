package org.ece.blackrose.fleet.tour;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostAllocation;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostPeriod;

/**
 * "Sefer Hesabı" formülleri (14 §5.1–5.6), veri erişimsiz saf hesap. Tutarlar görüntü para
 * birimindedir; para 2, litre 2, litre fiyatı 6 haneye yuvarlanır (HALF_UP).
 *
 * <ul>
 *   <li>Net = girdiler − (çıktılar − müşteri/şoför payları) − mazot kartı − sabit paylar + depo
 *       farkı tutarı.
 *   <li>Depo farkı = (dönüş − gidiş litresi) × depo fiyatı; dönüşte fazlaysa kâra eklenir.
 *   <li>Yakıt mutabakatı: alınan = gidiş depo + kart litresi; tüketilen = alınan − dönüş depo;
 *       beklenen = Seyir + frigo (saat ya da gün × litre oranı) + Webasto; açık (öneri) = tüketilen
 *       − beklenen (sıfırın altı 0; tolerans yalnız bilgi); 100 km'de litre = tüketilen ÷ km × 100.
 *   <li>Sabit pay: YIL ÷ 12, AY aynen, TUR aynen; amortisman tanımı yoksa alış bedeli ÷ 60 (07
 *       9.6). Gün oranı ve tür başına tek pay {@link #allocate}.
 * </ul>
 */
public final class TourSheetCalculator {

  static final int MONEY = 2;
  static final int PRICE = 6;
  static final BigDecimal TWELVE = BigDecimal.valueOf(12);
  static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

  /** Varsayılan amortisman süresi (ay): 5 yıl eşit aylık pay. */
  public static final int DEPRECIATION_MONTHS = 60;

  private TourSheetCalculator() {}

  /** Litre ve tutar (görüntü para biriminde) çifti. */
  public record PricePoint(BigDecimal liters, BigDecimal amount) {}

  /** Mutabakat girdileri; boş alan "bilinmiyor"dur. */
  public record FuelInputs(
      BigDecimal startTank,
      BigDecimal endTank,
      BigDecimal cardLiters,
      BigDecimal telemetryLiters,
      BigDecimal telemetryKm,
      BigDecimal reeferHours,
      BigDecimal reeferDays,
      BigDecimal reeferLitersPerUnit,
      BigDecimal heaterLiters,
      BigDecimal toleranceLiters) {}

  /** Mutabakat sonucu; girdisi eksik alan boş. */
  public record FuelCheck(
      BigDecimal purchased,
      BigDecimal consumed,
      BigDecimal reeferLiters,
      BigDecimal expected,
      BigDecimal shortageLiters,
      BigDecimal litersPer100Km) {}

  public static BigDecimal money(BigDecimal value) {
    return value == null ? null : value.setScale(MONEY, RoundingMode.HALF_UP);
  }

  /** Tanım tutarının tura düşen payı. */
  public static BigDecimal tourShare(BigDecimal amount, FixedCostPeriod period) {
    return switch (period) {
      case YEAR -> amount.divide(TWELVE, MONEY, RoundingMode.HALF_UP);
      case MONTH, TOUR -> money(amount);
    };
  }

  /** Varsayılan aylık amortisman: alış bedeli ÷ 60. */
  public static BigDecimal monthlyDepreciation(BigDecimal purchasePrice) {
    return purchasePrice.divide(
        BigDecimal.valueOf(DEPRECIATION_MONTHS), MONEY, RoundingMode.HALF_UP);
  }

  /** Alış tarihi bilinmiyorsa amortisman sürüyor sayılır; 60. aydan sonra pay yok. */
  public static boolean depreciating(LocalDate purchaseDate, LocalDate on) {
    return purchaseDate == null || on.isBefore(purchaseDate.plusMonths(DEPRECIATION_MONTHS));
  }

  /** (dönüş − gidiş) × fiyat; herhangi biri boşsa boş. */
  public static BigDecimal tankAdjustment(BigDecimal start, BigDecimal end, BigDecimal price) {
    if (start == null || end == null || price == null) {
      return null;
    }
    return money(end.subtract(start).multiply(price));
  }

  /** Ağırlıklı litre fiyatı (Σ tutar ÷ Σ litre); litre yoksa boş. */
  public static BigDecimal weightedPrice(Collection<PricePoint> points) {
    BigDecimal liters = BigDecimal.ZERO;
    BigDecimal amount = BigDecimal.ZERO;
    for (PricePoint p : points) {
      if (p.liters() != null && p.liters().signum() > 0 && p.amount() != null) {
        liters = liters.add(p.liters());
        amount = amount.add(p.amount());
      }
    }
    return liters.signum() == 0 ? null : amount.divide(liters, PRICE, RoundingMode.HALF_UP);
  }

  /** En yüksek litre fiyatı; litre yoksa boş. */
  public static BigDecimal maxPrice(Collection<PricePoint> points) {
    BigDecimal max = null;
    for (PricePoint p : points) {
      if (p.liters() != null && p.liters().signum() > 0 && p.amount() != null) {
        BigDecimal price = p.amount().divide(p.liters(), PRICE, RoundingMode.HALF_UP);
        if (max == null || price.compareTo(max) > 0) {
          max = price;
        }
      }
    }
    return max;
  }

  public static FuelCheck reconcile(FuelInputs in) {
    BigDecimal card = nz(in.cardLiters());
    BigDecimal purchased = in.startTank() == null ? null : liters(in.startTank().add(card));
    BigDecimal consumed =
        purchased == null || in.endTank() == null ? null : liters(purchased.subtract(in.endTank()));
    BigDecimal perUnit = nz(in.reeferLitersPerUnit());
    BigDecimal reefer;
    if (in.reeferHours() != null && in.reeferHours().signum() > 0) {
      reefer = liters(in.reeferHours().multiply(perUnit));
    } else if (in.reeferDays() != null && in.reeferDays().signum() > 0) {
      reefer = liters(in.reeferDays().multiply(perUnit));
    } else {
      reefer = liters(BigDecimal.ZERO);
    }
    BigDecimal expected =
        in.telemetryLiters() == null
            ? null
            : liters(in.telemetryLiters().add(reefer).add(nz(in.heaterLiters())));
    BigDecimal shortage = null;
    if (consumed != null && expected != null) {
      // Tolerans yalnız bilgidir (14 §6, K12b): firma açığı kendisi değerlendirir.
      BigDecimal raw = consumed.subtract(expected);
      shortage = liters(raw.signum() > 0 ? raw : BigDecimal.ZERO);
    }
    BigDecimal per100 = null;
    if (consumed != null && in.telemetryKm() != null && in.telemetryKm().signum() > 0) {
      per100 = consumed.multiply(HUNDRED).divide(in.telemetryKm(), MONEY, RoundingMode.HALF_UP);
    }
    return new FuelCheck(purchased, consumed, reefer, expected, shortage, per100);
  }

  /** Açık tutarı = açık litre × fiyat; biri boşsa boş. */
  public static BigDecimal shortageAmount(BigDecimal shortageLiters, BigDecimal price) {
    if (shortageLiters == null || price == null) {
      return null;
    }
    return money(shortageLiters.multiply(price));
  }

  /** Net kâr (14 §5.1); depo farkı boşsa 0 sayılır. */
  public static BigDecimal net(
      BigDecimal inputs,
      BigDecimal outputs,
      BigDecimal recovered,
      BigDecimal fuelCard,
      BigDecimal fixedShares,
      BigDecimal tankAdjustment) {
    return money(
        nz(inputs)
            .subtract(nz(outputs).subtract(nz(recovered)))
            .subtract(nz(fuelCard))
            .subtract(nz(fixedShares))
            .add(nz(tankAdjustment)));
  }

  /** Şoföre ödenecek = hak ediş − kesintiler. */
  public static BigDecimal payable(BigDecimal entitlements, BigDecimal deductions) {
    return money(nz(entitlements).subtract(nz(deductions)));
  }

  /** Görüntü para birimine çeviri: tutar × (kaynak TL kuru ÷ hedef TL kuru). */
  public static BigDecimal convert(
      BigDecimal amount, BigDecimal sourceTlRate, BigDecimal targetTlRate) {
    return convert(amount, sourceTlRate, targetTlRate, MONEY);
  }

  /** {@link #convert} verilen ölçekle (litre fiyatı için {@link #PRICE}). */
  public static BigDecimal convert(
      BigDecimal amount, BigDecimal sourceTlRate, BigDecimal targetTlRate, int scale) {
    if (amount == null
        || sourceTlRate == null
        || targetTlRate == null
        || targetTlRate.signum() == 0) {
      return null;
    }
    return amount.multiply(sourceTlRate).divide(targetTlRate, scale, RoundingMode.HALF_UP);
  }

  // ------------------------------------------------------------------ sabit pay dağıtımı (K12b)

  static final BigDecimal DAYS_PER_YEAR = BigDecimal.valueOf(365);

  /**
   * Sabit pay girdisi: tanım ya da varsayılan amortisman ({@code ref} çağıranın kaydı). {@code
   * group} "tür başına tek pay" anahtarıdır (kapsam + araç/sürücü + tür); aynı gruptaki tanımlar
   * aynı gün için yarışır, kazanan en geç başlayan tanımdır. Boş geçerlilik ucu açık uçtur.
   */
  public record ShareInput<T>(
      T ref,
      String group,
      LocalDate validFrom,
      LocalDate validTo,
      BigDecimal amount,
      FixedCostPeriod period) {

    boolean validOn(LocalDate day) {
      return (validFrom == null || !day.isBefore(validFrom))
          && (validTo == null || !day.isAfter(validTo));
    }

    boolean overlaps(LocalDate from, LocalDate to) {
      return (validFrom == null || !validFrom.isAfter(to))
          && (validTo == null || !validTo.isBefore(from));
    }

    LocalDate startKey() {
      return validFrom == null ? LocalDate.MIN : validFrom;
    }
  }

  /**
   * Bir girdinin payı (girdinin para biriminde, 2 hane); {@code days} gün oranında tanımın
   * kazandığı gün sayısı, aylık payda boş.
   */
  public record ShareResult<T>(ShareInput<T> input, BigDecimal amount, Integer days) {}

  /** [from, to] kapalı aralığının gün sayısı. */
  public static int days(LocalDate from, LocalDate to) {
    return (int) ChronoUnit.DAYS.between(from, to) + 1;
  }

  /** İki kapalı aralığın kesişen gün sayısı (kesişmiyorsa 0). */
  public static int overlapDays(LocalDate aFrom, LocalDate aTo, LocalDate bFrom, LocalDate bTo) {
    LocalDate from = aFrom.isAfter(bFrom) ? aFrom : bFrom;
    LocalDate to = aTo.isBefore(bTo) ? aTo : bTo;
    return to.isBefore(from) ? 0 : days(from, to);
  }

  /**
   * Dinlenme kuralı (14 §7): aynı çekicinin önceki turunun bitişiyle bu turun başlangıcı arasındaki
   * boş gün sayısı {@code restGapDays}'ten azsa boş günler tura eklenir (başlangıç önceki bitişin
   * ertesi günü olur); değilse başlangıç aynen kalır (boş günler "boşta" sayılır).
   */
  public static LocalDate effectiveStart(LocalDate start, LocalDate previousEnd, int restGapDays) {
    if (previousEnd == null || !previousEnd.isBefore(start)) {
      return start;
    }
    long gap = ChronoUnit.DAYS.between(previousEnd, start) - 1;
    return gap > 0 && gap < restGapDays ? previousEnd.plusDays(1) : start;
  }

  /**
   * Turun sabit payları, tür başına tek pay.
   *
   * <ul>
   *   <li>TOUR_MONTHLY: her grupta tur bitişinde geçerli tanım (birden çoksa en geç başlayan;
   *       hiçbiri bitişte geçerli değilse turla kesişen en geç başlayan); pay {@link #tourShare}.
   *   <li>DAILY_PRORATA: [{@code effectiveStart}, {@code end}] günlerinin her biri gruptaki kazanan
   *       tanıma yazılır; pay = yıllık karşılık ÷ 365 × kazanılan gün (YIL aynen, AY × 12); TUR
   *       tanımı tutar × kazanılan gün ÷ tur günü (tek tanımsa aynen).
   * </ul>
   *
   * Sonuç girdi sırasındadır; payı olmayan girdi dönmez.
   */
  public static <T> List<ShareResult<T>> allocate(
      List<ShareInput<T>> inputs,
      LocalDate start,
      LocalDate end,
      LocalDate effectiveStart,
      FixedCostAllocation method) {
    List<ShareResult<T>> results = new ArrayList<>();
    if (method == FixedCostAllocation.DAILY_PRORATA) {
      LocalDate from = effectiveStart == null ? start : effectiveStart;
      int total = days(from, end);
      Map<ShareInput<T>, Integer> won = wonDays(inputs, from, end);
      for (ShareInput<T> in : inputs) {
        Integer days = won.get(in);
        if (days == null || days == 0) {
          continue;
        }
        BigDecimal amount =
            switch (in.period()) {
              case YEAR -> perDay(in.amount(), days);
              case MONTH -> perDay(in.amount().multiply(TWELVE), days);
              case TOUR ->
                  in.amount()
                      .multiply(BigDecimal.valueOf(days))
                      .divide(BigDecimal.valueOf(total), MONEY, RoundingMode.HALF_UP);
            };
        results.add(new ShareResult<>(in, amount, days));
      }
      return results;
    }
    Map<String, ShareInput<T>> chosen = new HashMap<>();
    for (ShareInput<T> in : inputs) {
      if (!in.overlaps(start, end)) {
        continue;
      }
      ShareInput<T> current = chosen.get(in.group());
      if (current == null || beats(in, current, end)) {
        chosen.put(in.group(), in);
      }
    }
    for (ShareInput<T> in : inputs) {
      if (chosen.get(in.group()) == in) {
        results.add(new ShareResult<>(in, tourShare(in.amount(), in.period()), null));
      }
    }
    return results;
  }

  /**
   * Araç-ay mutabakatının F'si: tanımın aylık karşılığı (YIL ÷ 12, AY aynen) × ayda kazandığı gün ÷
   * ayın günü; tür başına tek pay (gün gün kazanan). TUR dönemli tanımın aylık karşılığı yoktur,
   * dönmez (çağıran F'ye turlara yazılanı koyar).
   */
  public static <T> List<ShareResult<T>> monthCost(List<ShareInput<T>> inputs, YearMonth month) {
    LocalDate from = month.atDay(1);
    LocalDate to = month.atEndOfMonth();
    BigDecimal monthDays = BigDecimal.valueOf(month.lengthOfMonth());
    List<ShareInput<T>> periodic =
        inputs.stream().filter(i -> i.period() != FixedCostPeriod.TOUR).toList();
    Map<ShareInput<T>, Integer> won = wonDays(periodic, from, to);
    List<ShareResult<T>> results = new ArrayList<>();
    for (ShareInput<T> in : periodic) {
      Integer days = won.get(in);
      if (days == null || days == 0) {
        continue;
      }
      BigDecimal divisor =
          in.period() == FixedCostPeriod.YEAR ? TWELVE.multiply(monthDays) : monthDays;
      BigDecimal amount =
          in.amount()
              .multiply(BigDecimal.valueOf(days))
              .divide(divisor, MONEY, RoundingMode.HALF_UP);
      results.add(new ShareResult<>(in, amount, days));
    }
    return results;
  }

  /** Turun payının aya düşen kısmı: pay × gün(tur ∩ ay) ÷ gün(tur). */
  public static BigDecimal prorate(
      BigDecimal share, LocalDate start, LocalDate end, YearMonth month) {
    if (share == null) {
      return null;
    }
    int inMonth = overlapDays(start, end, month.atDay(1), month.atEndOfMonth());
    return share
        .multiply(BigDecimal.valueOf(inMonth))
        .divide(BigDecimal.valueOf(days(start, end)), MONEY, RoundingMode.HALF_UP);
  }

  private static BigDecimal perDay(BigDecimal annual, int days) {
    return annual
        .multiply(BigDecimal.valueOf(days))
        .divide(DAYS_PER_YEAR, MONEY, RoundingMode.HALF_UP);
  }

  /** TOUR_MONTHLY seçimi: bitişte geçerli olan önce, sonra en geç başlayan. */
  private static boolean beats(ShareInput<?> a, ShareInput<?> b, LocalDate end) {
    boolean aValid = a.validOn(end);
    boolean bValid = b.validOn(end);
    if (aValid != bValid) {
      return aValid;
    }
    return a.startKey().isAfter(b.startKey());
  }

  /** [from, to] günlerinin her birinde grubun kazananı (geçerli ve en geç başlayan). */
  private static <T> Map<ShareInput<T>, Integer> wonDays(
      List<ShareInput<T>> inputs, LocalDate from, LocalDate to) {
    Map<ShareInput<T>, Integer> won = new IdentityHashMap<>();
    Map<String, List<ShareInput<T>>> groups = new LinkedHashMap<>();
    for (ShareInput<T> in : inputs) {
      if (in.overlaps(from, to)) {
        groups.computeIfAbsent(in.group(), k -> new ArrayList<>()).add(in);
      }
    }
    for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
      for (List<ShareInput<T>> group : groups.values()) {
        ShareInput<T> winner = null;
        for (ShareInput<T> in : group) {
          if (in.validOn(day) && (winner == null || in.startKey().isAfter(winner.startKey()))) {
            winner = in;
          }
        }
        if (winner != null) {
          won.merge(winner, 1, Integer::sum);
        }
      }
    }
    return won;
  }

  static BigDecimal nz(BigDecimal value) {
    return value == null ? BigDecimal.ZERO : value;
  }

  private static BigDecimal liters(BigDecimal value) {
    return value.setScale(MONEY, RoundingMode.HALF_UP);
  }
}
