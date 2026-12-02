package org.ece.blackrose.fleet.tour;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Collection;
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
 *       beklenen = Seyir + frigo (saat ya da gün × litre oranı) + Webasto; açık = tüketilen −
 *       beklenen − tolerans (sıfırın altı 0); 100 km'de litre = tüketilen ÷ km × 100.
 *   <li>Sabit pay: YIL ÷ 12, AY aynen, TUR aynen; amortisman tanımı yoksa alış bedeli ÷ 60 (07
 *       9.6).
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
      BigDecimal raw = consumed.subtract(expected).subtract(nz(in.toleranceLiters()));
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

  static BigDecimal nz(BigDecimal value) {
    return value == null ? BigDecimal.ZERO : value;
  }

  private static BigDecimal liters(BigDecimal value) {
    return value.setScale(MONEY, RoundingMode.HALF_UP);
  }
}
