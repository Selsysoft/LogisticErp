package org.ece.blackrose.shipment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.identity.service.SecureTokens;
import org.ece.blackrose.integration.domain.VehiclePosition;
import org.ece.blackrose.integration.repository.IntegrationRepositories.VehiclePositionRepository;
import org.ece.blackrose.organization.CompanyIdentityService;
import org.ece.blackrose.organization.CompanyIdentityService.CompanyIdentity;
import org.ece.blackrose.shipment.domain.ProofOfDelivery;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentLeg;
import org.ece.blackrose.shipment.domain.ShipmentTrackingLink;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ProofOfDeliveryRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentEventRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentLegRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentTrackingLinkRepository;
import org.ece.blackrose.shipment.service.ShipmentTrackingService.PublicView;
import org.junit.jupiter.api.Test;

class ShipmentTrackingServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-22T07:00:00Z");

  @Test
  void aktifVeTeslimEdilenSeferdeAracinSonKoordinatiDoner() {
    ShipmentTrackingLinkRepository links = mock(ShipmentTrackingLinkRepository.class);
    ShipmentRepository shipments = mock(ShipmentRepository.class);
    ShipmentEventRepository events = mock(ShipmentEventRepository.class);
    ShipmentLegRepository legs = mock(ShipmentLegRepository.class);
    VehiclePositionRepository positions = mock(VehiclePositionRepository.class);
    ProofOfDeliveryRepository deliveries = mock(ProofOfDeliveryRepository.class);
    CompanyIdentityService identities = mock(CompanyIdentityService.class);
    AuditService audit = mock(AuditService.class);

    UUID shipmentId = UUID.randomUUID();
    UUID vehicleId = UUID.randomUUID();
    UUID branchId = UUID.randomUUID();
    String token = "test-tracking-token";
    ShipmentTrackingLink link =
        new ShipmentTrackingLink(shipmentId, SecureTokens.hash(token), NOW.plusSeconds(3600));
    Shipment shipment = mock(Shipment.class);
    when(shipment.getId()).thenReturn(shipmentId);
    when(shipment.getBranchId()).thenReturn(branchId);
    when(shipment.getNumber()).thenReturn("SV-2026-000030");
    when(shipment.getStatus()).thenReturn(ShipmentStatus.IN_TRANSIT);
    when(shipment.getOrigin()).thenReturn("MOSKOVA");
    when(shipment.getDestination()).thenReturn("İSTANBUL");

    ShipmentLeg leg = mock(ShipmentLeg.class);
    when(leg.getVehicleId()).thenReturn(vehicleId);
    when(leg.getPlannedStart()).thenReturn(NOW.minusSeconds(3600));

    VehiclePosition pos =
        new VehiclePosition(
                vehicleId,
                NOW.minusSeconds(120),
                new BigDecimal("41.008200"),
                new BigDecimal("28.978400"),
                new BigDecimal("74.5"))
            .withExtras(90, null, "İstanbul, Türkiye", null);

    when(links.findByTokenHash(SecureTokens.hash(token))).thenReturn(Optional.of(link));
    when(shipments.findById(shipmentId)).thenReturn(Optional.of(shipment));
    when(events.findByShipmentIdOrderByCreatedAt(shipmentId)).thenReturn(List.of());
    when(deliveries.findByShipmentId(shipmentId)).thenReturn(Optional.empty());
    when(legs.findByShipmentIdOrderBySequenceNo(shipmentId)).thenReturn(List.of(leg));
    when(positions.findFirstByVehicleIdOrderByRecordedAtDesc(vehicleId))
        .thenReturn(Optional.of(pos));
    when(identities.ofBranch(branchId))
        .thenReturn(
            new CompanyIdentity(
                null,
                "Blackrose Lojistik",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null));

    ShipmentTrackingService service =
        new ShipmentTrackingService(
            links,
            shipments,
            events,
            legs,
            positions,
            deliveries,
            identities,
            audit,
            Clock.fixed(NOW, ZoneOffset.UTC));

    PublicView view = service.view(token);
    assertThat(view.vehicleLocation()).isNotNull();
    assertThat(view.vehicleLocation().latitude()).isEqualByComparingTo("41.008200");
    assertThat(view.vehicleLocation().longitude()).isEqualByComparingTo("28.978400");
    assertThat(view.vehicleLocation().speedKmh()).isEqualByComparingTo("74.5");
    assertThat(view.vehicleLocation().address()).isEqualTo("İstanbul, Türkiye");
    assertThat(view.vehicleLocation().recordedAt()).isEqualTo(NOW.minusSeconds(120));
  }

  @Test
  void iptalEdilenSeferdeKoordinatDonmez() {
    ShipmentTrackingLinkRepository links = mock(ShipmentTrackingLinkRepository.class);
    ShipmentRepository shipments = mock(ShipmentRepository.class);
    ShipmentEventRepository events = mock(ShipmentEventRepository.class);
    ShipmentLegRepository legs = mock(ShipmentLegRepository.class);
    VehiclePositionRepository positions = mock(VehiclePositionRepository.class);
    ProofOfDeliveryRepository deliveries = mock(ProofOfDeliveryRepository.class);
    CompanyIdentityService identities = mock(CompanyIdentityService.class);
    AuditService audit = mock(AuditService.class);

    UUID shipmentId = UUID.randomUUID();
    String token = "cancelled-token";
    ShipmentTrackingLink link =
        new ShipmentTrackingLink(shipmentId, SecureTokens.hash(token), NOW.plusSeconds(3600));
    Shipment shipment = mock(Shipment.class);
    when(shipment.getId()).thenReturn(shipmentId);
    when(shipment.getStatus()).thenReturn(ShipmentStatus.CANCELLED);
    when(shipment.getNumber()).thenReturn("SV-2026-000099");

    when(links.findByTokenHash(SecureTokens.hash(token))).thenReturn(Optional.of(link));
    when(shipments.findById(shipmentId)).thenReturn(Optional.of(shipment));
    when(events.findByShipmentIdOrderByCreatedAt(shipmentId)).thenReturn(List.of());
    when(deliveries.findByShipmentId(shipmentId)).thenReturn(Optional.empty());
    when(identities.ofBranch(any()))
        .thenReturn(
            new CompanyIdentity(
                null,
                "Blackrose Lojistik",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null));

    ShipmentTrackingService service =
        new ShipmentTrackingService(
            links,
            shipments,
            events,
            legs,
            positions,
            deliveries,
            identities,
            audit,
            Clock.fixed(NOW, ZoneOffset.UTC));

    PublicView view = service.view(token);
    assertThat(view.vehicleLocation()).isNull();
  }

  @Test
  void teslimEdilenSeferdeYalnizcaTeslimAninaKadarOlanKonumDoner() {
    ShipmentTrackingLinkRepository links = mock(ShipmentTrackingLinkRepository.class);
    ShipmentRepository shipments = mock(ShipmentRepository.class);
    ShipmentEventRepository events = mock(ShipmentEventRepository.class);
    ShipmentLegRepository legs = mock(ShipmentLegRepository.class);
    VehiclePositionRepository positions = mock(VehiclePositionRepository.class);
    ProofOfDeliveryRepository deliveries = mock(ProofOfDeliveryRepository.class);
    CompanyIdentityService identities = mock(CompanyIdentityService.class);
    AuditService audit = mock(AuditService.class);

    UUID shipmentId = UUID.randomUUID();
    UUID vehicleId = UUID.randomUUID();
    String token = "delivered-token";
    Instant deliveredAt = Instant.parse("2026-11-28T14:00:00Z");
    ShipmentTrackingLink link =
        new ShipmentTrackingLink(shipmentId, SecureTokens.hash(token), NOW.plusSeconds(3600));
    Shipment shipment = mock(Shipment.class);
    when(shipment.getId()).thenReturn(shipmentId);
    when(shipment.getStatus()).thenReturn(ShipmentStatus.DELIVERED);
    when(shipment.getNumber()).thenReturn("SV-2026-000030");

    ProofOfDelivery pod = mock(ProofOfDelivery.class);
    when(pod.getDeliveredAt()).thenReturn(deliveredAt);
    when(pod.getRecipientName()).thenReturn("İsmail Alıcı");

    ShipmentLeg leg = mock(ShipmentLeg.class);
    when(leg.getVehicleId()).thenReturn(vehicleId);
    when(leg.getPlannedStart()).thenReturn(deliveredAt.minusSeconds(7200));

    VehiclePosition atDelivery =
        new VehiclePosition(
                vehicleId,
                deliveredAt.minusSeconds(60),
                new BigDecimal("41.008200"),
                new BigDecimal("28.978400"),
                BigDecimal.ZERO)
            .withExtras(0, null, "İstanbul, Türkiye", null);

    when(links.findByTokenHash(SecureTokens.hash(token))).thenReturn(Optional.of(link));
    when(shipments.findById(shipmentId)).thenReturn(Optional.of(shipment));
    when(events.findByShipmentIdOrderByCreatedAt(shipmentId)).thenReturn(List.of());
    when(deliveries.findByShipmentId(shipmentId)).thenReturn(Optional.of(pod));
    when(legs.findByShipmentIdOrderBySequenceNo(shipmentId)).thenReturn(List.of(leg));
    when(positions.findFirstByVehicleIdAndRecordedAtBeforeOrderByRecordedAtDesc(
            vehicleId, deliveredAt.plusSeconds(1)))
        .thenReturn(Optional.of(atDelivery));
    when(identities.ofBranch(any()))
        .thenReturn(
            new CompanyIdentity(
                null,
                "Blackrose Lojistik",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null));

    ShipmentTrackingService service =
        new ShipmentTrackingService(
            links,
            shipments,
            events,
            legs,
            positions,
            deliveries,
            identities,
            audit,
            Clock.fixed(NOW, ZoneOffset.UTC));

    PublicView view = service.view(token);
    assertThat(view.vehicleLocation()).isNotNull();
    assertThat(view.vehicleLocation().recordedAt()).isEqualTo(deliveredAt.minusSeconds(60));
    assertThat(view.vehicleLocation().address()).isEqualTo("İstanbul, Türkiye");
  }
}
