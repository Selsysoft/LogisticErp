package org.ece.blackrose.shipment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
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

  // P6-B4: taşıma bilgileri (isteğe bağlı; V66)
  private String containerNo;
  private String containerType;
  private String billOfLadingType;
  private String insuranceType;
  private String trackingNo;
  private String trackingCompany;
  private String trackingUrl;
  private String batchNo;
  private String deliveryNo;
  private BigDecimal emptyWeightKg;
  private Instant emptyWeighedAt;
  private BigDecimal fullWeightKg;
  private Instant fullWeighedAt;
  private Integer palletCount;
  private Integer boxCount;
  private BigDecimal netKg;
  private BigDecimal grossKg;
  private String secondCarrierName;
  private BigDecimal secondCarrierAmount;
  private String secondCarrierCurrency;
  private LocalDate vesselDepartureDate;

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

  /** Etap taşıma bilgileri (P6-B4, 1.38); hepsi isteğe bağlıdır. Bedel yalnız bilgidir. */
  public record TransportInfo(
      String containerNo,
      String containerType,
      String billOfLadingType,
      String insuranceType,
      String trackingNo,
      String trackingCompany,
      String trackingUrl,
      String batchNo,
      String deliveryNo,
      BigDecimal emptyWeightKg,
      Instant emptyWeighedAt,
      BigDecimal fullWeightKg,
      Instant fullWeighedAt,
      Integer palletCount,
      Integer boxCount,
      BigDecimal netKg,
      BigDecimal grossKg,
      String secondCarrierName,
      BigDecimal secondCarrierAmount,
      String secondCarrierCurrency,
      LocalDate vesselDepartureDate) {}

  /** Taşıma bilgisi grubunu bütün olarak değiştirir (boş alan temizler); kurallar serviste. */
  public void applyTransportInfo(TransportInfo i) {
    this.containerNo = i.containerNo();
    this.containerType = i.containerType();
    this.billOfLadingType = i.billOfLadingType();
    this.insuranceType = i.insuranceType();
    this.trackingNo = i.trackingNo();
    this.trackingCompany = i.trackingCompany();
    this.trackingUrl = i.trackingUrl();
    this.batchNo = i.batchNo();
    this.deliveryNo = i.deliveryNo();
    this.emptyWeightKg = i.emptyWeightKg();
    this.emptyWeighedAt = i.emptyWeighedAt();
    this.fullWeightKg = i.fullWeightKg();
    this.fullWeighedAt = i.fullWeighedAt();
    this.palletCount = i.palletCount();
    this.boxCount = i.boxCount();
    this.netKg = i.netKg();
    this.grossKg = i.grossKg();
    this.secondCarrierName = i.secondCarrierName();
    this.secondCarrierAmount = i.secondCarrierAmount();
    this.secondCarrierCurrency = i.secondCarrierCurrency();
    this.vesselDepartureDate = i.vesselDepartureDate();
  }

  public TransportInfo transportInfo() {
    return new TransportInfo(
        containerNo,
        containerType,
        billOfLadingType,
        insuranceType,
        trackingNo,
        trackingCompany,
        trackingUrl,
        batchNo,
        deliveryNo,
        emptyWeightKg,
        emptyWeighedAt,
        fullWeightKg,
        fullWeighedAt,
        palletCount,
        boxCount,
        netKg,
        grossKg,
        secondCarrierName,
        secondCarrierAmount,
        secondCarrierCurrency,
        vesselDepartureDate);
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

  public String getContainerNo() {
    return containerNo;
  }

  public String getContainerType() {
    return containerType;
  }

  public String getBillOfLadingType() {
    return billOfLadingType;
  }

  public String getInsuranceType() {
    return insuranceType;
  }

  public String getTrackingNo() {
    return trackingNo;
  }

  public String getTrackingCompany() {
    return trackingCompany;
  }

  public String getTrackingUrl() {
    return trackingUrl;
  }

  public String getBatchNo() {
    return batchNo;
  }

  public String getDeliveryNo() {
    return deliveryNo;
  }

  public BigDecimal getEmptyWeightKg() {
    return emptyWeightKg;
  }

  public Instant getEmptyWeighedAt() {
    return emptyWeighedAt;
  }

  public BigDecimal getFullWeightKg() {
    return fullWeightKg;
  }

  public Instant getFullWeighedAt() {
    return fullWeighedAt;
  }

  public Integer getPalletCount() {
    return palletCount;
  }

  public Integer getBoxCount() {
    return boxCount;
  }

  public BigDecimal getNetKg() {
    return netKg;
  }

  public BigDecimal getGrossKg() {
    return grossKg;
  }

  public String getSecondCarrierName() {
    return secondCarrierName;
  }

  public BigDecimal getSecondCarrierAmount() {
    return secondCarrierAmount;
  }

  public String getSecondCarrierCurrency() {
    return secondCarrierCurrency;
  }

  public LocalDate getVesselDepartureDate() {
    return vesselDepartureDate;
  }
}
