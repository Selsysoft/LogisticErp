package org.ece.blackrose.personnel.timesheet;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.personnel.timesheet.TimesheetGrid.Cell;
import org.ece.blackrose.personnel.timesheet.TimesheetGrid.Manual;
import org.ece.blackrose.personnel.timesheet.TimesheetGrid.Span;
import org.ece.blackrose.personnel.timesheet.TimesheetTypes.TimesheetCode;
import org.junit.jupiter.api.Test;

class TimesheetGridTest {

  private static final YearMonth NOV = YearMonth.of(2026, 11);

  @Test
  void seferIzinVeElleGirisOnceligi() {
    List<Span> trips = List.of(new Span(NOV.atDay(4), NOV.atDay(6)));
    List<Span> paid = List.of(new Span(NOV.atDay(6), NOV.atDay(8)));
    List<Span> unpaid = List.of(new Span(NOV.atDay(20), NOV.atDay(20)));
    Map<LocalDate, Manual> manual =
        Map.of(NOV.atDay(5), new Manual(TimesheetCode.WORKED, "ofiste", "u", null));

    List<Cell> cells = TimesheetGrid.cells(NOV, trips, paid, unpaid, manual);

    assertThat(cells).hasSize(30);
    assertThat(cells.get(3).code()).isEqualTo(TimesheetCode.ON_TRIP);
    assertThat(cells.get(4).code()).isEqualTo(TimesheetCode.WORKED);
    assertThat(cells.get(4).autoCode()).isEqualTo(TimesheetCode.ON_TRIP);
    assertThat(cells.get(4).manual()).isTrue();
    assertThat(cells.get(4).note()).isEqualTo("ofiste");
    // Sefer izinden önce gelir.
    assertThat(cells.get(5).code()).isEqualTo(TimesheetCode.ON_TRIP);
    assertThat(cells.get(6).code()).isEqualTo(TimesheetCode.PAID_LEAVE);
    assertThat(cells.get(19).code()).isEqualTo(TimesheetCode.UNPAID_LEAVE);
    assertThat(cells.get(0).code()).isNull();
    assertThat(cells.get(0).manual()).isFalse();
  }

  @Test
  void ayDisinaTasanAraliklarKirpilirToplamlarSayilir() {
    List<Span> trips = List.of(new Span(NOV.atDay(1).minusDays(3), NOV.atDay(2)));
    List<Cell> cells = TimesheetGrid.cells(NOV, trips, List.of(), List.of(), Map.of());
    assertThat(cells.get(0).code()).isEqualTo(TimesheetCode.ON_TRIP);
    assertThat(cells.get(1).code()).isEqualTo(TimesheetCode.ON_TRIP);
    assertThat(cells.get(2).code()).isNull();

    Map<TimesheetCode, Integer> totals = TimesheetGrid.totals(cells);
    assertThat(totals).containsEntry(TimesheetCode.ON_TRIP, 2);
    assertThat(totals).doesNotContainKey(TimesheetCode.SICK);
  }
}
