package org.ece.blackrose.shipment.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

/** Sefer dosyası türleri ve türlü dosya yanıtları (P6-B2). */
public final class ShipmentFileDtos {

  private ShipmentFileDtos() {}

  @Schema(name = "ShipmentFileTypeResponse")
  public record FileTypeResponse(
      UUID id, String code, String name, boolean builtin, boolean active) {}

  @Schema(name = "CreateShipmentFileTypeRequest")
  public record CreateFileTypeRequest(
      @NotBlank @Pattern(regexp = "^[A-Z0-9_]{1,30}$") String code,
      @NotBlank @Size(max = 100) String name) {}

  /** Türsüz eski dosyada tür alanları boştur; {@code previewable}: görsel ve PDF. */
  @Schema(name = "ShipmentFileResponse")
  public record ShipmentFileResponse(
      UUID id,
      String fileName,
      String contentType,
      long sizeBytes,
      boolean previewable,
      UUID documentTypeId,
      String documentTypeCode,
      String documentTypeName,
      String documentNo,
      String description,
      String createdBy,
      String createdByName,
      Instant createdAt) {}
}
