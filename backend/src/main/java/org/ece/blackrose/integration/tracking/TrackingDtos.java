package org.ece.blackrose.integration.tracking;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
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
}
