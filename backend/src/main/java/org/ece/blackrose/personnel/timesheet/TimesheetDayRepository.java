package org.ece.blackrose.personnel.timesheet;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TimesheetDayRepository extends JpaRepository<TimesheetDay, UUID> {

  List<TimesheetDay> findByDriverIdInAndWorkDateBetweenAndDeletedFalse(
      Collection<UUID> driverIds, LocalDate from, LocalDate to);

  Optional<TimesheetDay> findByDriverIdAndWorkDateAndDeletedFalse(UUID driverId, LocalDate date);
}
