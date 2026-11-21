package org.ece.blackrose.shipment.web;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Yükleme/teslim noktası kartı (DA-1 1.18, P4-B2a). */
public final class LocationPointDtos {

  private LocationPointDtos() {}

  /**
   * Nokta kaydı. Enlem ve boylam isteğe bağlıdır ama birlikte verilir (400 {@code
   * COORDINATES_INCOMPLETE}). {@code branchId} boşsa nokta tüm iş yerlerinde geçerlidir; LIMITED
   * kullanıcı yalnız kendi iş yerine nokta açar. {@code active} boşsa etkin.
   */
  public record SaveLocationPointRequest(
      @NotBlank @Size(max = 200) String name,
      @Size(max = 500) String address,
      @Size(max = 100) String city,
      @Size(max = 100) String district,
      @DecimalMin("-90") @DecimalMax("90") @Digits(integer = 3, fraction = 6) BigDecimal latitude,
      @DecimalMin("-180") @DecimalMax("180") @Digits(integer = 3, fraction = 6)
          BigDecimal longitude,
      UUID accountId,
      @Size(max = 200) String contactName,
      @Size(max = 50) String contactPhone,
      UUID branchId,
      Boolean active) {}

  public record LocationPointResponse(
      UUID id,
      String name,
      String address,
      String city,
      String district,
      BigDecimal latitude,
      BigDecimal longitude,
      UUID accountId,
      String accountName,
      String contactName,
      String contactPhone,
      UUID branchId,
      String branchName,
      boolean active,
      Instant updatedAt) {}

  /** Nokta listesi süzgeç alanı (city, account, branch); adetler alanın kendi süzgeci hariç. */
  public record LocationPointFacet(
      String field, java.util.List<ShipmentDtos.FacetValue> values, boolean truncated) {}
}
