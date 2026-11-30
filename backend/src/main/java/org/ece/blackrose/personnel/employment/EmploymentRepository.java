package org.ece.blackrose.personnel.employment;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.personnel.domain.Personnel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** İstihdam dönemi deposu (P11-B3). */
public interface EmploymentRepository extends JpaRepository<PersonnelEmployment, UUID> {

  List<PersonnelEmployment> findByPersonnelIdOrderByStartDateAscIdAsc(UUID personnelId);

  /** Aynı kişinin dönemleri sırayla yazılsın diye personel kartı satırını kilitler. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from Personnel p where p.id = :id")
  Optional<Personnel> lockPersonnel(@Param("id") UUID id);

  /** Aynı kişi + şirkette verilen aralıkla kesişen diğer dönemler. */
  @Query(
      """
      select e from PersonnelEmployment e
      where e.personnelId = :person and e.companyId = :company and e.id <> :self
        and e.startDate <= :end and (e.endDate is null or e.endDate >= :start)
      """)
  List<PersonnelEmployment> overlapping(
      @Param("person") UUID personnelId,
      @Param("company") UUID companyId,
      @Param("self") UUID self,
      @Param("start") LocalDate start,
      @Param("end") LocalDate end);
}
