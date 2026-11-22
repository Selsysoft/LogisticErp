package org.ece.blackrose.costshare.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.costshare.domain.CostShare;
import org.ece.blackrose.costshare.domain.CostShareTypes.SourceType;
import org.ece.blackrose.costshare.domain.CostShareTypes.Status;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Masraf paylaştırma depoları (P4b-B4). */
public final class CostShareRepositories {

  private CostShareRepositories() {}

  public interface CostShareRepository extends JpaRepository<CostShare, UUID> {

    /** Kaynağın geçerli (REVERSED olmayan) payları, kayıt sırasıyla. */
    @Query(
        "select s from CostShare s where s.sourceType = :type and s.sourceId = :id"
            + " and s.status <> org.ece.blackrose.costshare.domain.CostShareTypes.Status.REVERSED"
            + " order by s.createdAt, s.id")
    List<CostShare> findActive(@Param("type") SourceType type, @Param("id") UUID id);

    /** Verilen taşeron giderinden düşülen geçerli paylar (DEDUCT). */
    @Query(
        "select s from CostShare s where s.offsetCostId = :costId"
            + " and s.status <> org.ece.blackrose.costshare.domain.CostShareTypes.Status.REVERSED")
    List<CostShare> findActiveDeductions(@Param("costId") UUID costId);

    List<CostShare> findByIdInAndStatus(Collection<UUID> ids, Status status);
  }
}
