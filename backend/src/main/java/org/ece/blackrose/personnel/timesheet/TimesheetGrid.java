package org.ece.blackrose.personnel.timesheet;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.personnel.timesheet.TimesheetTypes.TimesheetCode;

/**
 * Aylık puantaj ızgarası (K9, 9.10). Saf hesap: gün başına otomatik kod (öncelik: sefer → ücretli
 * izin → ücretsiz izin; yoksa boş) ve elle girilen kod (her zaman kazanır). Aralıklar ay dışına
 * taşabilir, ay sınırında kırpılır.
 */
public final class TimesheetGrid {

  private TimesheetGrid() {}

  /** Uçları dahil gün aralığı. */
  public record Span(LocalDate from, LocalDate to) {}

  /** Elle girilen gün. */
  public record Manual(TimesheetCode code, String note, String updatedBy, Instant updatedAt) {}

  /** Bir günün sonucu; {@code autoCode} kayıtlardan hesaplanan koddur. */
  public record Cell(
      LocalDate date,
      TimesheetCode code,
      TimesheetCode autoCode,
      boolean manual,
      String note,
      String updatedBy,
      Instant updatedAt) {}

  public static List<Cell> cells(
      YearMonth month,
      List<Span> trips,
      List<Span> paidLeaves,
      List<Span> unpaidLeaves,
      Map<LocalDate, Manual> manual) {
    List<Cell> cells = new ArrayList<>();
    for (int day = 1; day <= month.lengthOfMonth(); day++) {
      LocalDate date = month.atDay(day);
      TimesheetCode auto =
          covers(trips, date)
              ? TimesheetCode.ON_TRIP
              : covers(paidLeaves, date)
                  ? TimesheetCode.PAID_LEAVE
                  : covers(unpaidLeaves, date) ? TimesheetCode.UNPAID_LEAVE : null;
      Manual entry = manual.get(date);
      cells.add(
          entry == null
              ? new Cell(date, auto, auto, false, null, null, null)
              : new Cell(
                  date,
                  entry.code(),
                  auto,
                  true,
                  entry.note(),
                  entry.updatedBy(),
                  entry.updatedAt()));
    }
    return cells;
  }

  /** Kod başına gün sayısı; hiç geçmeyen kod haritada yoktur. */
  public static Map<TimesheetCode, Integer> totals(List<Cell> cells) {
    Map<TimesheetCode, Integer> totals = new EnumMap<>(TimesheetCode.class);
    for (Cell cell : cells) {
      if (cell.code() != null) {
        totals.merge(cell.code(), 1, Integer::sum);
      }
    }
    return totals;
  }

  private static boolean covers(List<Span> spans, LocalDate date) {
    for (Span span : spans) {
      if (!date.isBefore(span.from()) && !date.isAfter(span.to())) {
        return true;
      }
    }
    return false;
  }
}
