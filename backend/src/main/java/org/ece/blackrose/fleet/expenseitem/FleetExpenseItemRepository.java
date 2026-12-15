package org.ece.blackrose.fleet.expenseitem;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FleetExpenseItemRepository extends JpaRepository<FleetExpenseItem, UUID> {

  List<FleetExpenseItem> findAllByOrderByNameAsc();

  List<FleetExpenseItem> findByActiveTrueOrderByNameAsc();

  boolean existsByNameIgnoreCase(String name);

  boolean existsByNameIgnoreCaseAndIdNot(String name, UUID id);
}
