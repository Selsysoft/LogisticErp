package org.ece.blackrose.personnel.timesheet;

public final class TimesheetTypes {
  private TimesheetTypes() {}

  public enum TimesheetCode {
    WORKED,
    ON_TRIP,
    PAID_LEAVE,
    UNPAID_LEAVE,
    SICK,
    ABSENT,
    OFF
  }
}
