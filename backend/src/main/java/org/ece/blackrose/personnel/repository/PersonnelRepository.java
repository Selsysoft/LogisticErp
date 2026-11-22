package org.ece.blackrose.personnel.repository;

import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.personnel.domain.Personnel;
import org.springframework.data.jpa.repository.JpaRepository;

/** Personel kartı deposu (P5-B4). */
public interface PersonnelRepository extends JpaRepository<Personnel, UUID> {

  Optional<Personnel> findByDriverId(UUID driverId);

  Optional<Personnel> findByUserId(UUID userId);

  Optional<Personnel> findByNationalIdHash(String nationalIdHash);
}
