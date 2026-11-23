package org.ece.blackrose.fleet.maintenance;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import org.ece.blackrose.fleet.maintenance.MaintenanceTypes.MaintenanceState;

/** Servis/lastik/arıza hesaplarının saf kuralları (P7-B5). */
final class MaintenanceRules {

  /** Sonraki bakıma bu kadar km kala "yaklaşıyor". */
  static final BigDecimal KM_THRESHOLD = new BigDecimal("1000");

  /** Sonraki bakıma bu kadar gün kala "yaklaşıyor". */
  static final int DAY_THRESHOLD = 15;

  private MaintenanceRules() {}

  /** Parça garanti bitişi boşsa servis tarihinden bir yıl sonra. */
  static LocalDate warrantyOrDefault(LocalDate given, LocalDate serviceDate) {
    return given != null ? given : serviceDate.plusYears(1);
  }

  /**
   * Sonraki bakım km önerisi: önceki bakımın planlanan aralığı (sonraki km − km), yoksa iki bakım
   * arası gerçekleşen km. Önceki bakım yoksa ya da aralık pozitif değilse öneri yok.
   */
  static BigDecimal suggestNextKm(BigDecimal km, BigDecimal previousKm, BigDecimal previousNextKm) {
    if (previousKm == null) {
      return null;
    }
    BigDecimal interval =
        previousNextKm != null ? previousNextKm.subtract(previousKm) : km.subtract(previousKm);
    return interval.signum() > 0 ? km.add(interval) : null;
  }

  /** Bakım durumu: km ya da tarih geçildiyse gecikti; 1.000 km ya da 15 gün kaldıysa yaklaşıyor. */
  static MaintenanceState state(
      BigDecimal nextKm, LocalDate nextDate, BigDecimal currentKm, LocalDate today) {
    if (nextKm == null && nextDate == null) {
      return MaintenanceState.NONE;
    }
    BigDecimal remaining = kmRemaining(nextKm, currentKm);
    if ((remaining != null && remaining.signum() <= 0)
        || (nextDate != null && nextDate.isBefore(today))) {
      return MaintenanceState.OVERDUE;
    }
    if ((remaining != null && remaining.compareTo(KM_THRESHOLD) <= 0)
        || (nextDate != null && !nextDate.isAfter(today.plusDays(DAY_THRESHOLD)))) {
      return MaintenanceState.DUE_SOON;
    }
    return MaintenanceState.OK;
  }

  static BigDecimal kmRemaining(BigDecimal nextKm, BigDecimal currentKm) {
    return nextKm == null || currentKm == null ? null : nextKm.subtract(currentKm);
  }

  /** Lastiğin bir takmada kat ettiği km: sökme km − takma km; takılıysa güncel km (eksi olmaz). */
  static BigDecimal tyreKm(BigDecimal mountKm, BigDecimal removeKm, BigDecimal currentKm) {
    BigDecimal end = removeKm != null ? removeKm : currentKm;
    if (end == null) {
      return BigDecimal.ZERO;
    }
    BigDecimal used = end.subtract(mountKm);
    return used.signum() < 0 ? BigDecimal.ZERO : used;
  }

  /** Duruş süresi (dakika): olaydan servisten çıkışa, sürüyorsa şimdiye. */
  static long minutes(Instant from, Instant to, Instant now) {
    Instant end = to != null ? to : now;
    return end.isBefore(from) ? 0 : Duration.between(from, end).toMinutes();
  }
}
