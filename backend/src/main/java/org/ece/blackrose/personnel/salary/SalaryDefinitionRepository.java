package org.ece.blackrose.personnel.salary;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.personnel.domain.Personnel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Maaş tanımı deposu (P8-B1). */
public interface SalaryDefinitionRepository extends JpaRepository<SalaryDefinition, UUID> {

  List<SalaryDefinition> findByPersonnelIdOrderByValidFrom(UUID personnelId);

  /** Aynı personelin tanımları sırayla yazılsın diye personel kartı satırını kilitler. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from Personnel p where p.id = :id")
  Optional<Personnel> lockPersonnel(@Param("id") UUID id);
}
