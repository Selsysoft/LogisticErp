package org.ece.blackrose.shipment.web;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Kârlılık sekmesinin detay yanıtı (2026-12-04): her tutar TL ve USD olarak. USD, kalem USD
 * girildiyse kendi tutarı; değilse kalemin gününün kuruyla (elle günlük kur → TCMB) TL'den
 * çevrilir. Gelirin günü fatura tarihi, faturasızsa seferin açıldığı gündür.
 */
public final class ProfitDetailDtos {

  private ProfitDetailDtos() {}

  /** Tutar çifti; kur bulunamazsa {@code usd} boş. */
  @Schema(name = "ProfitAmount")
  public record Amount(BigDecimal tl, BigDecimal usd) {}

  /** Sol özet satırı: {@code kind} gider türü (kârlılık kırılımı ile aynı). */
  @Schema(name = "ProfitSummaryRow")
  public record SummaryRow(String kind, Amount amount) {}

  /**
   * Detay satırı. {@code info}: bilgi satırı, toplama girmez (ör. ücretin resmi maaş mahsubu /
   * elden kısmı, sefere özel avans). {@code label} boşsa ekran {@code kind}'ı çevirir.
   */
  @Schema(name = "ProfitDetailLine")
  public record DetailLine(
      String kind,
      String label,
      Amount amount,
      String currency,
      BigDecimal originalAmount,
      LocalDate date,
      BigDecimal usdRate,
      boolean info,
      /** DA-22: sefer giderinde TRIP_COST / VEHICLE_EXPENSE; diğerlerinde boş. */
      String source,
      UUID sourceId) {}

  /**
   * Panel grubu: DRIVER (şoför hak edişi), FIXED_TRACTOR, FIXED_TRAILER, FIXED_DRIVER,
   * FIXED_GENERAL (sabit paylar), OPERATION (sefer giderleri; harcırah dahil). Toplam, gruptaki
   * bilgi dışı satırların toplamıdır; üç ana bölüm (hak ediş + sabit + sefer giderleri) gidere
   * eşittir.
   */
  @Schema(name = "ProfitDetailGroup")
  public record DetailGroup(String key, List<DetailLine> lines, Amount total) {}

  public record ProfitDetailResponse(
      UUID shipmentId,
      boolean invoiced,
      Amount revenue,
      LocalDate revenueDate,
      BigDecimal revenueUsdRate,
      List<DetailLine> revenueLines,
      List<SummaryRow> costs,
      /**
       * DA-22: özetin üç bölümü (DRIVER şoför hak edişi, FIXED turun sabit payları, OPERATION sefer
       * giderleri); toplamları {@code cost}'a eşittir.
       */
      List<SummaryRow> sections,
      Amount cost,
      Amount margin,
      BigDecimal marginPercentTl,
      BigDecimal marginPercentUsd,
      List<DetailGroup> groups,
      int usdMissing) {}
}
