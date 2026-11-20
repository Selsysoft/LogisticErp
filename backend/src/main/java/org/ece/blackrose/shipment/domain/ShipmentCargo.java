package org.ece.blackrose.shipment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.shipment.web.ShipmentDtos.CargoRequest;
import org.hibernate.annotations.SQLRestriction;

/**
 * Seferin yük kalemi. {@code weightKg} net ağırlık; kantar brüt/darası ve fiş/kantar no (DA-1
 * 1.16). Net ağırlığın brüt − daradan türetilmesi serviste.
 */
@Entity
@Table(name = "shipment_cargo")
@SQLRestriction("deleted = false")
public class ShipmentCargo extends AuditableEntity {

  @Id private UUID id;
  private UUID shipmentId;
  private String description;
  private BigDecimal quantity;
  private String packaging;
  private BigDecimal weightKg;

  @Column(name = "volume_m3")
  private BigDecimal volumeM3;

  private String adrClass;
  private String unNumber;
  private String receiptNo;
  private String weighbridgeNo;
  private BigDecimal grossWeightKg;
  private BigDecimal tareWeightKg;

  protected ShipmentCargo() {}

  public ShipmentCargo(UUID shipmentId, CargoRequest request) {
    this.id = UUID.randomUUID();
    this.shipmentId = shipmentId;
    apply(request);
  }

  /** Tüm alanları istekteki değerle değiştirir; net ağırlık çağıranda hazırlanır. */
  public void apply(CargoRequest request) {
    this.description = request.description();
    this.quantity = request.quantity();
    this.packaging = request.packaging();
    this.weightKg = request.weightKg();
    this.volumeM3 = request.volumeM3();
    this.adrClass = request.adrClass();
    this.unNumber = request.unNumber();
    this.grossWeightKg = request.grossWeightKg();
    this.tareWeightKg = request.tareWeightKg();
    this.receiptNo = request.receiptNo();
    this.weighbridgeNo = request.weighbridgeNo();
  }

  public UUID getId() {
    return id;
  }

  public UUID getShipmentId() {
    return shipmentId;
  }

  public String getDescription() {
    return description;
  }

  public BigDecimal getQuantity() {
    return quantity;
  }

  public String getPackaging() {
    return packaging;
  }

  public BigDecimal getWeightKg() {
    return weightKg;
  }

  public BigDecimal getVolumeM3() {
    return volumeM3;
  }

  public String getUnNumber() {
    return unNumber;
  }

  public String getAdrClass() {
    return adrClass;
  }

  public String getReceiptNo() {
    return receiptNo;
  }

  public String getWeighbridgeNo() {
    return weighbridgeNo;
  }

  public BigDecimal getGrossWeightKg() {
    return grossWeightKg;
  }

  public BigDecimal getTareWeightKg() {
    return tareWeightKg;
  }
}
