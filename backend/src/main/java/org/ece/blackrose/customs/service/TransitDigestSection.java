package org.ece.blackrose.customs.service;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.ece.blackrose.customs.domain.CustomsTypes.TransitStatus;
import org.ece.blackrose.customs.domain.TransitDocument;
import org.ece.blackrose.notification.DigestLines;
import org.ece.blackrose.notification.DigestSection;
import org.ece.blackrose.notification.NotificationTopic;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Günlük özette açık transit hatırlatması (P10-B5, 5.9): bitiş tarihi önümüzdeki {@value
 * #WINDOW_DAYS} gün içinde olan ya da geçmiş olup hâlâ açık (kapatılmamış, iptal edilmemiş) transit
 * belgeleri. Teminat transit kapanana kadar açık kaldığı için gecikmiş olanlar da listelenir. İş
 * yeri kapsamı bağlı seferin iş yerinden gelir. Günlük üstlenme ({@code digest_run}) aynı günün
 * ikinci gönderimini engeller; iş kilidi özet işinin kendisindedir.
 */
@Component
public class TransitDigestSection implements DigestSection {

  static final int WINDOW_DAYS = 3;

  /** Özetin okuduğu açık transit sorgusu (bağlı seferin iş yeri kapsamıyla). */
  public interface DueTransitRepository extends Repository<TransitDocument, UUID> {

    @Query(
        """
        select t from TransitDocument t, Shipment s
        where s.id = t.shipmentId and t.deleted = false and t.status = :open
          and t.deadline <= :until
          and (:allBranches = true or s.branchId in :branchIds)
        order by t.deadline, t.documentNo
        """)
    Page<TransitDocument> dueUntil(
        @Param("until") LocalDate until,
        @Param("open") TransitStatus open,
        @Param("allBranches") boolean allBranches,
        @Param("branchIds") Collection<UUID> branchIds,
        Pageable pageable);
  }

  private final DueTransitRepository transits;
  private final ShipmentRepository shipments;

  public TransitDigestSection(DueTransitRepository transits, ShipmentRepository shipments) {
    this.transits = transits;
    this.shipments = shipments;
  }

  @Override
  public NotificationTopic topic() {
    return NotificationTopic.TRANSIT_DEADLINE;
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<Content> build(LocalDate today, BranchFilter filter) {
    Page<TransitDocument> due =
        transits.dueUntil(
            today.plusDays(WINDOW_DAYS),
            TransitStatus.OPEN,
            filter.allBranches(),
            filter.branchIds(),
            PageRequest.of(0, DigestLines.MAX_LINES));
    if (due.isEmpty()) {
      return Optional.empty();
    }
    long overdue = due.getContent().stream().filter(t -> t.getDeadline().isBefore(today)).count();
    String title =
        overdue > 0
            ? "Süresi yaklaşan transit: %d, %d tanesi gecikmiş"
                .formatted(due.getTotalElements(), overdue)
            : "Süresi yaklaşan transit: %d".formatted(due.getTotalElements());
    return Optional.of(
        new Content(
            title,
            DigestLines.limited(lines(due.getContent(), today), due.getTotalElements()),
            "/customs"));
  }

  private List<String> lines(List<TransitDocument> shown, LocalDate today) {
    Map<UUID, String> numbers =
        shipments
            .findAllById(shown.stream().map(TransitDocument::getShipmentId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(Shipment::getId, Shipment::getNumber, (a, b) -> a));
    return shown.stream()
        .map(
            transit ->
                transit.getKind()
                    + " "
                    + transit.getDocumentNo()
                    + " — sefer "
                    + numbers.getOrDefault(transit.getShipmentId(), "-")
                    + " — teminat "
                    + DigestLines.money(
                        transit.getGuarantee().amount(), transit.getGuarantee().currency())
                    + ", son tarih "
                    + DigestLines.date(transit.getDeadline())
                    + (transit.getDeadline().isBefore(today) ? " (GECİKMİŞ)" : ""))
        .toList();
  }
}
