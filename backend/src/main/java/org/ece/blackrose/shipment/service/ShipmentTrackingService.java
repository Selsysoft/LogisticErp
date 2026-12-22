package org.ece.blackrose.shipment.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.identity.service.SecureTokens;
import org.ece.blackrose.integration.domain.VehiclePosition;
import org.ece.blackrose.integration.repository.IntegrationRepositories.VehiclePositionRepository;
import org.ece.blackrose.organization.CompanyIdentityService;
import org.ece.blackrose.shipment.domain.ProofOfDelivery;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentEvent;
import org.ece.blackrose.shipment.domain.ShipmentLeg;
import org.ece.blackrose.shipment.domain.ShipmentTrackingLink;
import org.ece.blackrose.shipment.domain.ShipmentTypes.EventType;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ProofOfDeliveryRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentEventRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentLegRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentTrackingLinkRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Müşteriye giriş gerektirmeyen takip bağlantısı. Bağlantı sefer durumunu, şehirleri, planlanan
 * tarihleri, aracın son bilinen koordinatını ve teslim bilgisini gösterir; fiyat, sürücü, plaka ve
 * iç notlar gösterilmez. Ofisin oluşturduğu bağlantı seferdeki bütün eski bağlantıları iptal eder;
 * teslim bildirimi için oluşturulan bağlantı ise ofisin müşteriye verdiğini bozmamak için yanına
 * eklenir.
 */
@Service
public class ShipmentTrackingService {

  static final Duration VALIDITY = Duration.ofDays(60);

  public record CreatedLink(String token, Instant expiresAt) {}

  public record LinkStatus(
      boolean active,
      int activeCount,
      Instant createdAt,
      String createdBy,
      Instant expiresAt,
      int viewCount,
      Instant lastViewedAt) {}

  public record Step(ShipmentStatus status, Instant at) {}

  public record VehicleLocation(
      BigDecimal latitude,
      BigDecimal longitude,
      Instant recordedAt,
      BigDecimal speedKmh,
      String address) {}

  public record PublicView(
      String company,
      String number,
      ShipmentStatus status,
      String origin,
      String destination,
      Instant plannedPickup,
      Instant plannedDelivery,
      List<Step> steps,
      Instant deliveredAt,
      String recipientInitials,
      VehicleLocation vehicleLocation) {}

  private final ShipmentTrackingLinkRepository links;
  private final ShipmentRepository shipments;
  private final ShipmentEventRepository events;
  private final ShipmentLegRepository legs;
  private final VehiclePositionRepository positions;
  private final ProofOfDeliveryRepository deliveries;
  private final CompanyIdentityService identities;
  private final AuditService audit;
  private final Clock clock;

  @Autowired
  public ShipmentTrackingService(
      ShipmentTrackingLinkRepository links,
      ShipmentRepository shipments,
      ShipmentEventRepository events,
      ShipmentLegRepository legs,
      VehiclePositionRepository positions,
      ProofOfDeliveryRepository deliveries,
      CompanyIdentityService identities,
      AuditService audit) {
    this(
        links,
        shipments,
        events,
        legs,
        positions,
        deliveries,
        identities,
        audit,
        Clock.systemUTC());
  }

  ShipmentTrackingService(
      ShipmentTrackingLinkRepository links,
      ShipmentRepository shipments,
      ShipmentEventRepository events,
      ShipmentLegRepository legs,
      VehiclePositionRepository positions,
      ProofOfDeliveryRepository deliveries,
      CompanyIdentityService identities,
      AuditService audit,
      Clock clock) {
    this.links = links;
    this.shipments = shipments;
    this.events = events;
    this.legs = legs;
    this.positions = positions;
    this.deliveries = deliveries;
    this.identities = identities;
    this.audit = audit;
    this.clock = clock;
  }

  @Transactional
  public CreatedLink create(UUID shipmentId) {
    return issue(shipment(shipmentId), true);
  }

  /** Teslim e-postası için; ofisin verdiği bağlantı geçerli kalır. */
  @Transactional
  public CreatedLink createForNotice(Shipment shipment) {
    return issue(shipment, false);
  }

  private CreatedLink issue(Shipment shipment, boolean replaceOthers) {
    UUID shipmentId = shipment.getId();
    if (shipment.getStatus() == ShipmentStatus.CANCELLED) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "SHIPMENT_CANCELLED", "İptal edilen sefer için bağlantı verilmez.");
    }
    Instant now = clock.instant();
    if (replaceOthers) {
      links.findByShipmentIdAndRevokedAtIsNull(shipmentId).forEach(link -> link.revoke(now));
    }
    String token = SecureTokens.generate();
    ShipmentTrackingLink link =
        links.save(
            new ShipmentTrackingLink(shipmentId, SecureTokens.hash(token), now.plus(VALIDITY)));
    audit.record(
        AuditEvent.TRACKING_LINK_CREATED,
        shipment.getNumber(),
        replaceOthers ? null : "Teslim bildirimi");
    return new CreatedLink(token, link.getExpiresAt());
  }

  @Transactional
  public void revoke(UUID shipmentId) {
    Shipment shipment = shipment(shipmentId);
    Instant now = clock.instant();
    List<ShipmentTrackingLink> active = links.findByShipmentIdAndRevokedAtIsNull(shipmentId);
    active.forEach(link -> link.revoke(now));
    if (!active.isEmpty()) {
      audit.record(AuditEvent.TRACKING_LINK_REVOKED, shipment.getNumber(), null);
    }
  }

  /** Birden çok geçerli bağlantı olabilir (ofis ve teslim e-postası); özet birlikte verilir. */
  @Transactional(readOnly = true)
  public Optional<LinkStatus> status(UUID shipmentId) {
    shipment(shipmentId);
    Instant now = clock.instant();
    List<ShipmentTrackingLink> usable =
        links.findByShipmentIdAndRevokedAtIsNull(shipmentId).stream()
            .filter(link -> link.isUsableAt(now))
            .sorted(Comparator.comparing(ShipmentTrackingLink::getCreatedAt).reversed())
            .toList();
    if (usable.isEmpty()) {
      return Optional.empty();
    }
    ShipmentTrackingLink latest = usable.get(0);
    return Optional.of(
        new LinkStatus(
            true,
            usable.size(),
            latest.getCreatedAt(),
            latest.getCreatedBy(),
            usable.stream().map(ShipmentTrackingLink::getExpiresAt).max(Instant::compareTo).get(),
            usable.stream().mapToInt(ShipmentTrackingLink::getViewCount).sum(),
            usable.stream()
                .map(ShipmentTrackingLink::getLastViewedAt)
                .filter(java.util.Objects::nonNull)
                .max(Instant::compareTo)
                .orElse(null)));
  }

  /**
   * Bilinmeyen, süresi dolmuş ve iptal edilmiş bağlantı aynı yanıtı alır; hangisi olduğu dışarıya
   * söylenmez.
   */
  @Transactional
  public PublicView view(String token) {
    Instant now = clock.instant();
    ShipmentTrackingLink link =
        links
            .findByTokenHash(SecureTokens.hash(token))
            .filter(candidate -> candidate.isUsableAt(now))
            .orElseThrow(ShipmentTrackingService::notFound);
    Shipment shipment = shipments.findById(link.getShipmentId()).orElseThrow(this::gone);
    links.markViewed(link.getId(), now);

    List<Step> steps =
        events.findByShipmentIdOrderByCreatedAt(shipment.getId()).stream()
            .filter(event -> event.getType() == EventType.STATUS && event.getToStatus() != null)
            .map(ShipmentTrackingService::step)
            .toList();
    Optional<ProofOfDelivery> delivery = deliveries.findByShipmentId(shipment.getId());
    Instant deliveredAt = delivery.map(ProofOfDelivery::getDeliveredAt).orElse(null);
    return new PublicView(
        company(shipment),
        shipment.getNumber(),
        shipment.getStatus(),
        shipment.getOrigin(),
        shipment.getDestination(),
        shipment.getPlannedPickup(),
        shipment.getPlannedDelivery(),
        steps,
        deliveredAt,
        delivery
            .map(ProofOfDelivery::getRecipientName)
            .map(ShipmentTrackingService::initials)
            .orElse(null),
        vehicleLocation(shipment, deliveredAt, now));
  }

  /**
   * Seferin aktif (ya da en son) aracının GPS koordinatı; plaka ve sürücü gibi bilgiler dışarı
   * verilmez. İptal, teklif veya yükleme öncesi seferde konum paylaşılmaz; teslim sonrası ise
   * yalnızca teslim anına kadar olan son konum döner (başka müşterinin seferindeki canlı konum
   * sızdırılmaz).
   */
  private VehicleLocation vehicleLocation(Shipment shipment, Instant deliveredAt, Instant now) {
    ShipmentStatus status = shipment.getStatus();
    if (status == ShipmentStatus.CANCELLED
        || status == ShipmentStatus.QUOTED
        || status == ShipmentStatus.PLANNED) {
      return null;
    }
    boolean completed =
        status == ShipmentStatus.DELIVERED
            || status == ShipmentStatus.INVOICED
            || status == ShipmentStatus.CLOSED;
    Instant cutoff =
        completed ? (deliveredAt != null ? deliveredAt : shipment.getPlannedDelivery()) : null;
    if (completed && cutoff == null) {
      return null;
    }
    List<ShipmentLeg> shipmentLegs = legs.findByShipmentIdOrderBySequenceNo(shipment.getId());
    Set<UUID> candidates = new LinkedHashSet<>();
    UUID current = null;
    for (ShipmentLeg leg : shipmentLegs) {
      if (leg.getVehicleId() == null) {
        continue;
      }
      if (current == null || leg.getPlannedStart() == null || !leg.getPlannedStart().isAfter(now)) {
        current = leg.getVehicleId();
      }
    }
    if (current != null) {
      candidates.add(current);
    }
    List<ShipmentLeg> reverse = new ArrayList<>(shipmentLegs);
    for (int i = reverse.size() - 1; i >= 0; i--) {
      UUID vehicleId = reverse.get(i).getVehicleId();
      if (vehicleId != null) {
        candidates.add(vehicleId);
      }
    }
    for (UUID vehicleId : candidates) {
      Optional<VehiclePosition> latest =
          cutoff != null
              ? positions.findFirstByVehicleIdAndRecordedAtBeforeOrderByRecordedAtDesc(
                  vehicleId, cutoff.plusSeconds(1))
              : positions.findFirstByVehicleIdOrderByRecordedAtDesc(vehicleId);
      if (latest.isPresent()) {
        VehiclePosition p = latest.get();
        if (p.getLatitude() != null && p.getLongitude() != null) {
          return new VehicleLocation(
              p.getLatitude(),
              p.getLongitude(),
              p.getRecordedAt(),
              p.getSpeedKmh(),
              p.getAddress());
        }
      }
    }
    return null;
  }

  /** Teslim alanın tam adı kişisel veridir; müşteriye yalnız baş harfler gösterilir. */
  static String initials(String name) {
    if (name == null || name.isBlank()) {
      return null;
    }
    StringBuilder result = new StringBuilder();
    for (String part : name.strip().split("\\s+")) {
      result.append(part.substring(0, 1).toUpperCase(new Locale("tr"))).append(". ");
    }
    return result.toString().strip();
  }

  private static Step step(ShipmentEvent event) {
    return new Step(event.getToStatus(), event.getCreatedAt());
  }

  /** Herkese açık sayfa seferi taşıyan şirketin unvanını gösterir; logo açılmaz. */
  private String company(Shipment shipment) {
    return identities.ofBranch(shipment.getBranchId()).title();
  }

  private Shipment shipment(UUID id) {
    return shipments
        .findById(id)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "SHIPMENT_NOT_FOUND", "Sefer bulunamadı."));
  }

  private BusinessException gone() {
    return notFound();
  }

  private static BusinessException notFound() {
    return new BusinessException(
        HttpStatus.NOT_FOUND,
        "TRACKING_NOT_FOUND",
        "Takip bağlantısı geçersiz veya süresi dolmuş.");
  }
}
