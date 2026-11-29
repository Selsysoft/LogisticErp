package org.ece.blackrose.common.changelog;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/** Kart günlüğü yanıtı. */
public final class EntityChangeLogDtos {

  private EntityChangeLogDtos() {}

  /**
   * Alan düzeyi değişiklik günlüğü satırı. {@code valueHidden}: kişisel alan ya da mali izni
   * olmayan okuyucu için mali alan; değerler null, ekranda yalnız "değişti" görünür.
   */
  @Schema(name = "EntityChangeLogResponse")
  public record EntityChangeLogResponse(
      UUID id,
      String field,
      String oldValue,
      String newValue,
      boolean valueHidden,
      String createdBy,
      Instant createdAt) {}
}
