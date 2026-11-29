package org.ece.blackrose.shipment.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.TurkishText;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Başka iş yerinde mükerrer sefer uyarısı (P9-B5, 1.37). Yeni teklif/sefer kaydında aynı gün
 * (kiracı saat dilimiyle yükleme günü), aynı müşteri ve aynı çıkış–varış (büyük/küçük harf, Türkçe
 * I/İ/ı ve kenar boşluğu yok sayılır; {@link TurkishText#fold}) başka iş yerinde iptal edilmemiş
 * bir sefer varsa 409 {@code DUPLICATE_TRIP_OTHER_BRANCH}; ayrıntıda o iş yerlerinin adları ({@code
 * branch=<ad>}). İstek {@code confirmDuplicate=true} ile tekrarlanınca geçer. Uyarı iş yeri
 * kapsamını aşar: kısıtlı kullanıcı yalnız iş yerinin adını görür, kaydın kendisini görmez.
 */
@Component
public class DuplicateTripGuard {

  private static final String SQL =
      """
      select distinct b.name from shipment s join branch b on b.id = s.branch_id
      where s.deleted = false and s.status <> 'CANCELLED'
        and s.account_id = :accountId and s.branch_id <> :branchId
        and s.planned_pickup >= :from and s.planned_pickup < :to
        and lower(replace(replace(replace(trim(s.origin), 'İ', 'i'), 'I', 'i'), 'ı', 'i')) = :origin
        and lower(replace(replace(replace(trim(s.destination), 'İ', 'i'), 'I', 'i'), 'ı', 'i'))
            = :destination
      order by b.name
      """;

  private final TenantClock clock;

  @PersistenceContext private EntityManager entityManager;

  public DuplicateTripGuard(TenantClock clock) {
    this.clock = clock;
  }

  /** Onaylanmamış mükerrer kayıtta 409 fırlatır; {@code confirmed} doluysa denetlenmez. */
  public void check(
      UUID accountId,
      UUID branchId,
      Instant plannedPickup,
      String origin,
      String destination,
      Boolean confirmed) {
    if (Boolean.TRUE.equals(confirmed)) {
      return;
    }
    LocalDate day = clock.dateOf(plannedPickup);
    @SuppressWarnings("unchecked")
    List<String> branches =
        entityManager
            .createNativeQuery(SQL)
            .setParameter("accountId", accountId)
            .setParameter("branchId", branchId)
            .setParameter("from", clock.startOf(day))
            .setParameter("to", clock.startOf(day.plusDays(1)))
            .setParameter("origin", TurkishText.fold(origin))
            .setParameter("destination", TurkishText.fold(destination))
            .getResultList();
    if (!branches.isEmpty()) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "DUPLICATE_TRIP_OTHER_BRANCH",
          "Aynı gün, aynı müşteri ve güzergâhta başka iş yerinde sefer var: "
              + String.join(", ", branches)
              + ". Yine de kaydetmek için onaylayın.",
          branches.stream().map(name -> "branch=" + name).toList());
    }
  }
}
