package org.ece.blackrose.personnel.timesheet;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.personnel.timesheet.TimesheetTypes.TimesheetCode;

/**
 * Puantajda elle girilen gün (K9, 9.10). Otomatik günler saklanmaz; kaldırılan elle kayıt silinmiş
 * işaretlenir ve gün otomatiğe döner. {@code autoCode} girişte hesaplanan otomatik koddur (iz).
 */
@Entity
@Table(name = "driver_timesheet_day")
public class TimesheetDay extends AuditableEntity {

  @Id private UUID id;
  private UUID driverId;
  private LocalDate workDate;

  @Enumerated(EnumType.STRING)
  private TimesheetCode code;

  @Enumerated(EnumType.STRING)
  private TimesheetCode autoCode;

  private String note;

  protected TimesheetDay() {}

  public TimesheetDay(UUID driverId, LocalDate workDate) {
    this.id = UUID.randomUUID();
    this.driverId = driverId;
    this.workDate = workDate;
  }

  public void set(TimesheetCode code, TimesheetCode autoCode, String note) {
    this.code = code;
    this.autoCode = autoCode;
    this.note = note;
  }

  public UUID getId() {
    return id;
  }

  public UUID getDriverId() {
    return driverId;
  }

  public LocalDate getWorkDate() {
    return workDate;
  }

  public TimesheetCode getCode() {
    return code;
  }

  public TimesheetCode getAutoCode() {
    return autoCode;
  }

  public String getNote() {
    return note;
  }
}
