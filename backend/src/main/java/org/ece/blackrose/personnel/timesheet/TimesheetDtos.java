package org.ece.blackrose.personnel.timesheet;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.personnel.timesheet.TimesheetTypes.TimesheetCode;

/** Aylık puantaj uçlarının istek/yanıtları (K9, 9.10). */
public final class TimesheetDtos {

  private TimesheetDtos() {}

  @Schema(name = "TimesheetDayRequest")
  public record TimesheetDayRequest(@NotNull TimesheetCode code, @Size(max = 200) String note) {}

  /** Gün; {@code manual} elle girilmiş, {@code autoCode} kayıtlardan hesaplanan kod. */
  @Schema(name = "TimesheetDayResponse")
  public record TimesheetDayResponse(
      LocalDate date,
      TimesheetCode code,
      TimesheetCode autoCode,
      boolean manual,
      String note,
      String updatedBy,
      Instant updatedAt) {}

  @Schema(name = "TimesheetRowResponse")
  public record TimesheetRowResponse(
      UUID driverId,
      String driverCode,
      String driverName,
      UUID branchId,
      String branchName,
      List<TimesheetDayResponse> days,
      Map<TimesheetCode, Integer> totals) {}

  @Schema(name = "TimesheetResponse")
  public record TimesheetResponse(String month, int dayCount, List<TimesheetRowResponse> rows) {}
}
