package org.ece.blackrose.integration.tracking;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.fleet.domain.TrackingProvider.Kind;
import org.ece.blackrose.fleet.domain.TrackingProvider.PollStatus;

/** Araç takip sağlayıcısı ayar ekranı (DA-21a). */
public final class TrackingDtos {

  private TrackingDtos() {}

  /**
   * Kayıt isteği. {@code password}/{@code password2} (Arvento PIN1/PIN2) boşsa kayıtlı değer
   * korunur; {@code clearPassword} kayıtlı değeri siler.
   */
  public record SaveTrackingProviderRequest(
      @NotBlank @Size(max = 100) String name,
      @NotNull Kind kind,
      boolean enabled,
      @Size(max = 300) String endpointUrl,
      @Size(max = 100) String username,
      @Size(max = 200) String password,
      @Size(max = 200) String password2,
      boolean clearPassword,
      boolean pollingEnabled,
      @Min(1) @Max(1440) Integer pollMinutes) {}

  /** Gizli bilgi dönmez; yalnız kayıtlı olup olmadığı. */
  public record TrackingProviderAdminResponse(
      UUID id,
      String name,
      Kind kind,
      boolean enabled,
      String endpointUrl,
      String username,
      boolean hasPassword,
      boolean pollingEnabled,
      int pollMinutes,
      Instant lastPolledAt,
      PollStatus lastStatus,
      String lastMessage,
      Integer lastCount,
      long vehicleCount,
      long vehiclesWithDevice) {}

  /** Elle çekme ya da bağlantı denemesi sonucu. */
  public record TrackingPollResponse(
      boolean ok,
      String message,
      int received,
      int stored,
      int duplicates,
      int unknownVehicles,
      int events) {}

  /**
   * DA-21c tahmini varış. {@code status}: ON_TIME, DELAYED (eşik 1 sa), NO_PLAN, NO_POSITION,
   * NO_TARGET, NOT_ON_ROAD; tahmin alanları yalnız ilk üçte dolu.
   */
  @Schema(name = "ShipmentEtaResponse")
  public record ShipmentEtaResponse(
      UUID shipmentId,
      TrackingEtaService.EtaStatus status,
      UUID vehicleId,
      String plate,
      Instant positionAt,
      UUID stopId,
      String stopName,
      BigDecimal distanceKm,
      int speedKmh,
      Instant eta,
      Instant plannedAt,
      Long delayMinutes,
      int delayThresholdMinutes) {}

  /**
   * DA-21c takipten km: aralıktaki km sayacı farkı; sayaçlı konum ikiden azsa {@code distanceKm}
   * boş. Yalnız öneri; tur kartındaki Seyir km alanına elle uygulanır.
   */
  @Schema(name = "TrackingOdometerResponse")
  public record TrackingOdometerResponse(
      UUID vehicleId,
      LocalDate from,
      LocalDate to,
      BigDecimal startKm,
      BigDecimal endKm,
      BigDecimal distanceKm,
      long readings) {}
}
