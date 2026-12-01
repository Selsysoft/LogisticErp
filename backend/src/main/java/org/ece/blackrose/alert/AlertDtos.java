package org.ece.blackrose.alert;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.alert.AlertTypes.AlertCategory;
import org.ece.blackrose.alert.AlertTypes.AlertSeverity;
import org.ece.blackrose.alert.AlertTypes.AlertSubjectType;

/** Uyarı merkezi yanıtları (Paket 15 K4). */
public final class AlertDtos {

  private AlertDtos() {}

  /**
   * Tek uyarı. {@code key} kararlıdır (kategori + konu + tür). {@code code}: belge türü, bakım türü
   * ({@code MAINTENANCE_DATE}/{@code MAINTENANCE_KM}), poliçe türü ya da {@code ASSET_END_DATE};
   * metni ön yüz çevirir. {@code label} yalnız firmanın tanımladığı türlerde (personel belge tipi
   * adı) dolu. Tarihli uyarıda {@code dueDate/daysLeft}, km uyarısında {@code dueKm/kmLeft} dolu;
   * eksik belgede ikisi de boş.
   */
  @Schema(name = "AlertItem")
  public record AlertItem(
      String key,
      AlertCategory category,
      AlertSeverity severity,
      AlertSubjectType subjectType,
      UUID subjectId,
      String subjectName,
      String code,
      String label,
      LocalDate dueDate,
      Integer daysLeft,
      BigDecimal dueKm,
      BigDecimal kmLeft,
      UUID branchId) {}

  /** Konu başına uyarılar; {@code worstSeverity} grubun en kötü seviyesi. */
  @Schema(name = "AlertGroup")
  public record AlertGroup(
      AlertSubjectType subjectType,
      UUID subjectId,
      String subjectName,
      AlertSeverity worstSeverity,
      List<AlertItem> items) {}

  /** Gruplar en kötü seviye, en erken tarih, ad sırasıyla; {@code itemCount} toplam uyarı. */
  @Schema(name = "AlertListResponse")
  public record AlertListResponse(List<AlertGroup> groups, int itemCount) {}

  @Schema(name = "AlertFacet")
  public record AlertFacet(String field, List<AlertFacetValue> values, boolean truncated) {}

  @Schema(name = "AlertFacetValue")
  public record AlertFacetValue(String value, String label, long count) {}

  /** Rozet: {@code badgeCount = overdue + critical} (eksik ve yaklaşanlar sayılmaz). */
  @Schema(name = "AlertSummaryResponse")
  public record AlertSummaryResponse(
      long overdue, long critical, long missing, long upcoming, long badgeCount) {}

  /** Liste satırı rozeti ve "soruna göre" sıralama anahtarı. */
  @Schema(name = "AlertSubjectBadge")
  public record AlertBadge(AlertSeverity worstSeverity, int alertCount, LocalDate earliestDue) {}

  /** Süzgeç; boş liste/null süzmez. {@code q} konu adında, kodda ya da etikette geçer. */
  @Schema(name = "AlertListFilter")
  public record AlertFilter(
      List<AlertSeverity> severity,
      List<AlertCategory> category,
      List<AlertSubjectType> subjectType,
      List<UUID> branchId,
      String q) {}
}
