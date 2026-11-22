package org.ece.blackrose.fleet.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceChannel;
import org.ece.blackrose.fleet.domain.DriverLeaveTypes.LeaveStatus;
import org.ece.blackrose.fleet.domain.DriverLeaveTypes.LeaveType;

/** İzin talebi uçlarının istek/yanıtları (P4b-B2b). */
public final class DriverLeaveDtos {

  private DriverLeaveDtos() {}

  /**
   * Sürücünün kendi talebi. Kanal sunucuda {@code DRIVER_WEB}; {@code clientId} isteğe bağlı çift
   * gönderim anahtarı (aynı anahtar ilk talebi döner).
   */
  public record MyLeaveCreateRequest(
      @NotNull LeaveType leaveType,
      @NotNull LocalDate startDate,
      @NotNull LocalDate endDate,
      @Size(max = 500) String reason,
      @Size(max = 100) String clientId) {}

  /** Ofisin sürücü adına kaydı (karar 9); kanal yalnız {@code PHONE} ya da {@code OFFICE}. */
  public record OfficeLeaveCreateRequest(
      @NotNull LeaveType leaveType,
      @NotNull LocalDate startDate,
      @NotNull LocalDate endDate,
      @Size(max = 500) String reason,
      @NotNull AdvanceChannel channel) {}

  public record LeaveRejectRequest(@NotBlank @Size(max = 500) String reason) {}

  /** Sürücü yanıtı: karar verenin adı yok, ret nedeni var. */
  public record MyLeaveRequestResponse(
      UUID id,
      LeaveType leaveType,
      LocalDate startDate,
      LocalDate endDate,
      int days,
      String reason,
      LeaveStatus status,
      String rejectReason,
      AdvanceChannel channel,
      Instant requestedAt,
      Instant decidedAt) {}

  public record LeaveRequestResponse(
      UUID id,
      UUID driverId,
      String driverCode,
      String driverName,
      UUID companyId,
      UUID branchId,
      String branchName,
      LeaveType leaveType,
      LocalDate startDate,
      LocalDate endDate,
      int days,
      String reason,
      LeaveStatus status,
      String rejectReason,
      AdvanceChannel channel,
      Instant requestedAt,
      String requestedByName,
      Instant decidedAt,
      String decidedByName) {}

  @Schema(name = "DriverLeaveFacet")
  public record LeaveFacet(String field, List<LeaveFacetValue> values, boolean truncated) {}

  @Schema(name = "DriverLeaveFacetValue")
  public record LeaveFacetValue(String value, String label, long count) {}
}
