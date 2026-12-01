package org.ece.blackrose.fleet.asset;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.completeness.CompletenessTypes.MissingItem;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.fleet.asset.AssetTypes.AssetStatus;
import org.ece.blackrose.fleet.asset.AssetTypes.AssignmentStatus;

/** Demirbaş ve zimmet uçlarının istek/yanıtları (P7-B7). */
public final class AssetDtos {

  private AssetDtos() {}

  /**
   * Demirbaş kartı. Seri no verilirse kalem tektir (adet 1); verilmezse {@code quantity} stoktur.
   * Şirket iş yerinden türer. {@code endDate} garanti ya da kullanım bitişi.
   */
  @Schema(name = "SaveFleetAssetRequest")
  public record SaveAssetRequest(
      @Size(max = 50) String code,
      @NotBlank @Size(max = 200) String name,
      @NotBlank @Size(max = 100) String category,
      @Size(max = 100) String serialNo,
      @NotNull @Positive Integer quantity,
      @Valid Money value,
      LocalDate endDate,
      @NotNull UUID branchId,
      @Size(max = 500) String notes) {}

  /**
   * Zimmet ver: araç/dorse ({@code vehicleId}, sürücü isteğe bağlı) ya da sürücü; en az biri
   * gerekir. Adet boşsa 1.
   */
  @Schema(name = "AssignFleetAssetRequest")
  public record AssignAssetRequest(
      UUID vehicleId,
      UUID driverId,
      @Positive Integer quantity,
      @NotNull LocalDate date,
      @Size(max = 500) String notes) {}

  /**
   * Zimmet kapanışı: RETURNED, LOST ya da SCRAPPED; belge ayrıca dosya ucundan yüklenir. {@code
   * deduction} yalnız kayıp/hurdada verilir (kesinti tutarı); {@code chargeDriver} işaretliyse
   * tutar sürücü carisine borç yazılır (zimmette sürücü gerekir).
   */
  @Schema(name = "CloseFleetAssetAssignmentRequest")
  public record CloseAssignmentRequest(
      @NotNull AssignmentStatus outcome,
      @NotNull LocalDate date,
      @Size(max = 500) String note,
      @Valid Money deduction,
      Boolean chargeDriver) {}

  /** Sürücüye yazılmış kesintinin iptali (ters kayıt); tarih kapanış tarihinden önce olamaz. */
  @Schema(name = "FleetAssetDeductionReverseRequest")
  public record ReverseDeductionRequest(@NotNull LocalDate date, @Size(max = 500) String reason) {}

  /**
   * Demirbaş kartı. {@code quantity} elde + zimmette toplam stok, {@code assignedQuantity} etkin
   * zimmetler, {@code availableQuantity} eldeki. {@code value} {@code FINANCIAL_VIEW} yoksa null.
   */
  @Schema(name = "FleetAssetResponse")
  public record AssetResponse(
      UUID id,
      String code,
      String name,
      String category,
      String serialNo,
      int quantity,
      int assignedQuantity,
      int availableQuantity,
      Money value,
      LocalDate endDate,
      String notes,
      AssetStatus status,
      UUID companyId,
      UUID branchId) {}

  /**
   * Zimmet; {@code missing} eksik durumu (kapanmış zimmette kapanış belgesi). {@code deduction}
   * kayıp/hurda kesintisi ({@code FINANCIAL_VIEW} yoksa null), {@code chargeDriver} sürücü carisine
   * borç yazıldı mı, {@code deductionReversedOn} yazılan kesintinin iptal (ters kayıt) tarihi.
   */
  @Schema(name = "FleetAssetAssignmentResponse")
  public record AssignmentResponse(
      UUID id,
      UUID assetId,
      String assetName,
      String assetCategory,
      String serialNo,
      int quantity,
      UUID vehicleId,
      String plate,
      UUID driverId,
      String driverName,
      LocalDate assignedOn,
      String notes,
      AssignmentStatus status,
      LocalDate closedOn,
      String closureNote,
      Money deduction,
      boolean chargeDriver,
      LocalDate deductionReversedOn,
      UUID companyId,
      UUID branchId,
      List<MissingItem> missing) {}
}
