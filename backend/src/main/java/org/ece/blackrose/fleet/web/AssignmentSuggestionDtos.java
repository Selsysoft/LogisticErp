package org.ece.blackrose.fleet.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.fleet.web.FleetDtos.VehicleOperationResponse;

/** Sefer kaydedilmeden takım (araç + dorse + sürücü) önerisi sözleşmesi (P6-B9). */
public final class AssignmentSuggestionDtos {

  private AssignmentSuggestionDtos() {}

  /** Güzergâh, tarih aralığı (gün dahil) ve yük; öneri hiçbir kaydı değiştirmez. */
  @Schema(name = "AssignmentSuggestionRequest")
  public record SuggestionRequest(
      @NotNull LocalDate from,
      @NotNull LocalDate to,
      @Size(max = 200) String origin,
      @Size(max = 200) String destination,
      /** Toplam yük ağırlığı (kg); boşsa kapasite denetlenmez. */
      @PositiveOrZero BigDecimal weightKg,
      boolean dangerousGoods) {}

  @Schema(name = "SuggestionVehicleRef")
  public record VehicleRef(UUID id, String plate) {}

  @Schema(name = "SuggestionDriverRef")
  public record DriverRef(UUID id, String fullName) {}

  /** {@code subject}: VEHICLE | TRAILER | DRIVER. */
  @Schema(name = "SuggestionReason")
  public record Reason(String subject, String code, String message) {}

  /**
   * Önerilen takım. {@code eligible} yanlışsa {@code reasons} atanamama nedenidir; doğruysa (belge
   * politikası WARN iken) yalnız uyarıdır. {@code readyTeam}: sürücü aracın sabit sürücüsüdür.
   * {@code score} P10'a ayrılmıştır, şimdilik boştur. {@code operation}: aracın operasyon durumu
   * (P6-B10): müsait araçta son teslim yeri, yoldaki araçta planlanan teslim saati/yeri.
   */
  @Schema(name = "AssignmentSuggestionResponse")
  public record SuggestionResponse(
      VehicleRef vehicle,
      VehicleRef trailer,
      DriverRef driver,
      boolean eligible,
      boolean readyTeam,
      List<Reason> reasons,
      String note,
      BigDecimal score,
      VehicleOperationResponse operation) {}
}
