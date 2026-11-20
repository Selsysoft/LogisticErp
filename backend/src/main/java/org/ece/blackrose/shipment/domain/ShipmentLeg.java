package org.ece.blackrose.shipment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.shipment.domain.ShipmentTypes.TransportMode;
import org.hibernate.annotations.SQLRestriction;

/** Seferin bir etabı. Etap öz filoya (araç + sürücü) ya da taşerona atanır. */
@Entity
@Table(name = "shipment_leg")
@SQLRestriction("deleted = false")
public class ShipmentLeg extends AuditableEntity {

  @Id private UUID id;
  private UUID shipmentId;

  @Column(name = "sequence_no")
  private int sequenceNo;

  private String origin;
  private String destination;
  private Instant plannedStart;
  private Instant plannedEnd;
  private UUID vehicleId;
  private UUID trailerId;
  private UUID driverId;
  private UUID carrierAccountId;

  @Enumerated(EnumType.STRING)
  private TransportMode transportMode = TransportMode.ROAD;

  private BigDecimal startOdometer;
  private BigDecimal endOdometer;
  private BigDecimal actualKm;

  private String carrierPlate;
  private String carrierTrailerPlate;
  private String carrierDriverName;
  private String carrierDriverPhone;

  protected ShipmentLeg() {}

  public ShipmentLeg(
      UUID shipmentId,
      int sequenceNo,
      String origin,
      String destination,
      Instant plannedStart,
      Instant plannedEnd) {
    this.id = UUID.randomUUID();
    this.shipmentId = shipmentId;
    this.sequenceNo = sequenceNo;
    this.origin = origin;
    this.destination = destination;
    this.plannedStart = plannedStart;
    this.plannedEnd = plannedEnd;
  }

  public void assignOwnFleet(UUID vehicleId, UUID trailerId, UUID driverId) {
    this.vehicleId = vehicleId;
    this.trailerId = trailerId;
    this.driverId = driverId;
    this.carrierAccountId = null;
    describeCarrierVehicle(null, null, null, null);
  }

  public void assignCarrier(UUID carrierAccountId) {
    this.vehicleId = null;
    this.trailerId = null;
    this.driverId = null;
    this.carrierAccountId = carrierAccountId;
  }

  /** Taşeron aracının plaka, dorse ve şoför bilgisi (2.12); taşeron atamasında korunur. */
  public void describeCarrierVehicle(
      String plate, String trailerPlate, String driverName, String driverPhone) {
    this.carrierPlate = plate;
    this.carrierTrailerPlate = trailerPlate;
    this.carrierDriverName = driverName;
    this.carrierDriverPhone = driverPhone;
  }

  /** Etap başı/sonu sayaç ve gerçekleşen km (2.2); kurallar serviste. */
  public void recordOdometer(
      BigDecimal startOdometer, BigDecimal endOdometer, BigDecimal actualKm) {
    this.startOdometer = startOdometer;
    this.endOdometer = endOdometer;
    this.actualKm = actualKm;
  }

  /** Planlanan tarih değişimi (DA-1 1.1); sıra ve çakışma kuralları serviste. */
  public void reschedule(Instant plannedStart, Instant plannedEnd) {
    this.plannedStart = plannedStart;
    this.plannedEnd = plannedEnd;
  }

  public void changeRoute(String origin, String destination) {
    this.origin = origin;
    this.destination = destination;
  }

  public void renumber(int sequenceNo) {
    this.sequenceNo = sequenceNo;
  }

  public void changeTransportMode(TransportMode transportMode) {
    this.transportMode = transportMode == null ? TransportMode.ROAD : transportMode;
  }

  public boolean isAssigned() {
    return carrierAccountId != null || (vehicleId != null && driverId != null);
  }

  public UUID getId() {
    return id;
  }

  public UUID getShipmentId() {
    return shipmentId;
  }

  public int getSequenceNo() {
    return sequenceNo;
  }

  public String getOrigin() {
    return origin;
  }

  public String getDestination() {
    return destination;
  }

  public Instant getPlannedStart() {
    return plannedStart;
  }

  public Instant getPlannedEnd() {
    return plannedEnd;
  }

  public UUID getVehicleId() {
    return vehicleId;
  }

  public UUID getTrailerId() {
    return trailerId;
  }

  public UUID getDriverId() {
    return driverId;
  }

  public UUID getCarrierAccountId() {
    return carrierAccountId;
  }

  public TransportMode getTransportMode() {
    return transportMode;
  }

  public BigDecimal getStartOdometer() {
    return startOdometer;
  }

  public BigDecimal getEndOdometer() {
    return endOdometer;
  }

  public BigDecimal getActualKm() {
    return actualKm;
  }

  public String getCarrierPlate() {
    return carrierPlate;
  }

  public String getCarrierTrailerPlate() {
    return carrierTrailerPlate;
  }

  public String getCarrierDriverName() {
    return carrierDriverName;
  }

  public String getCarrierDriverPhone() {
    return carrierDriverPhone;
  }
}
