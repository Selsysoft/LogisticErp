package org.ece.blackrose.fleet.web;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Sürücü özet kartları (P8-B4, 9.25, 9.27): personel carisi ekstresinin dönem toplamları. Para
 * birimi başına bir satır; hiçbir sonuç saklanmaz. Ofis ucunda maaş alanları (resmi, elden, ödenen,
 * kalan) {@code PAYROLL_VIEW}, diğer personel finansı alanları personel cari izinleri olmadan null
 * döner; sürücü kendi uçunda hepsini görür.
 */
public final class DriverEarningsDtos {

  private DriverEarningsDtos() {}

  /**
   * {@code officialSalary}/{@code cashSalary} Ana ödeme/Ek ödeme tahakkukları; {@code deductions}
   * kesinti ve devri (pozitif); {@code paid} avans dışı ödemeler; {@code advancesPaid} verilen
   * avans; {@code other} diğer cari satırlarının net alacağı; {@code remaining} = alacak − borç
   * (ekstre bakiyesinin dönem değişimi, ters kayıtlar dahil). {@code openAdvance}/{@code openDebt}
   * tüm zamanlar: mahsup edilmemiş avans ve devreden borç.
   */
  @Schema(name = "DriverEarningsLine")
  public record DriverEarningsLine(
      String currency,
      BigDecimal officialSalary,
      BigDecimal cashSalary,
      BigDecimal perDiem,
      BigDecimal bonus,
      BigDecimal deductions,
      BigDecimal paid,
      BigDecimal advancesPaid,
      BigDecimal other,
      BigDecimal remaining,
      /**
       * {@code remaining}'in "TL karşılığı": dönem hareketlerinin işlem günü kuruyla TL tutarı
       * (finans carisindeki {@code tlBalance} ile aynı kaynak; bugünkü kurla değerleme değildir).
       */
      BigDecimal tlRemaining,
      BigDecimal openAdvance,
      BigDecimal openDebt,
      /**
       * DA-20b P4: sefer ücreti, tam tutar (sefer ücretli şoför). Resmi maaş burada düşülmez; DA-23
       * gereği ödeme gününün kuruyla sefer hak edişinden mahsup edilir
       * (PayrollService.feeObligation).
       */
      BigDecimal tripFee,
      /** Şirket adına yapılan, onaylı sürücü masrafları (sürücüye borcumuz). */
      BigDecimal expenses,
      /** Şahsi kesinti: sürücü payı (ceza, hasar, şahsi masraf), haciz/icra, zimmet kaybı. */
      BigDecimal charges,
      /** Aylık hak ediş = resmi + elden + sefer ücreti + harcırah + prim + masraf − kesintiler. */
      BigDecimal earned) {}

  @Schema(name = "DriverEarningsResponse")
  public record DriverEarningsResponse(
      UUID driverId,
      String driverName,
      LocalDate from,
      LocalDate to,
      List<DriverEarningsLine> lines) {}
}
