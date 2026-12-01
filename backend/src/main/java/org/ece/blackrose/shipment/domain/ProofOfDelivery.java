package org.ece.blackrose.shipment.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.shipment.domain.ShipmentTypes.DeliveryIssue;
import org.ece.blackrose.shipment.web.ShipmentDtos.SavePodRequest;

/**
 * Teslim kanıtı. İmza veya fotoğraf, sefere dosya olarak eklenir. P3 K6 (DA 1.33): teslim
 * edilen/eksik miktar, teslim edilen ağırlık, hasar işareti ve notu; teslim sorunu bunlardan
 * türetilir ({@link #getDeliveryIssue()}), saklanmaz.
 */
@Entity
@Table(name = "proof_of_delivery")
public class ProofOfDelivery extends AuditableEntity {

  @Id private UUID id;
  private UUID shipmentId;
  private String recipientName;
  private Instant deliveredAt;
  private BigDecimal latitude;
  private BigDecimal longitude;
  private String note;
  private BigDecimal deliveredQuantity;
  private BigDecimal missingQuantity;
  private BigDecimal deliveredWeightKg;
  private boolean damaged;
  private String damageNote;

  protected ProofOfDelivery() {}

  public ProofOfDelivery(UUID shipmentId) {
    this.id = UUID.randomUUID();
    this.shipmentId = shipmentId;
  }

  public void update(SavePodRequest request) {
    this.recipientName = request.recipientName();
    this.deliveredAt = request.deliveredAt();
    this.latitude = request.latitude();
    this.longitude = request.longitude();
    this.note = request.note();
    // Sürücü uygulaması teslim sorunu göndermez (damaged boş): ofisin girdiği bilgi korunur.
    if (request.damaged() != null) {
      this.deliveredQuantity = request.deliveredQuantity();
      this.missingQuantity = request.missingQuantity();
      this.deliveredWeightKg = request.deliveredWeightKg();
      this.damaged = request.damaged();
      this.damageNote =
          request.damageNote() == null || request.damageNote().isBlank()
              ? null
              : request.damageNote().trim();
    }
  }

  public UUID getId() {
    return id;
  }

  public UUID getShipmentId() {
    return shipmentId;
  }

  public String getRecipientName() {
    return recipientName;
  }

  public Instant getDeliveredAt() {
    return deliveredAt;
  }

  public BigDecimal getLatitude() {
    return latitude;
  }

  public BigDecimal getLongitude() {
    return longitude;
  }

  public String getNote() {
    return note;
  }

  public BigDecimal getDeliveredQuantity() {
    return deliveredQuantity;
  }

  public BigDecimal getMissingQuantity() {
    return missingQuantity;
  }

  public BigDecimal getDeliveredWeightKg() {
    return deliveredWeightKg;
  }

  public boolean isDamaged() {
    return damaged;
  }

  public String getDamageNote() {
    return damageNote;
  }

  /** Eksik miktar ve hasar işaretinden türetilen teslim sorunu. */
  public DeliveryIssue getDeliveryIssue() {
    return DeliveryIssue.of(missingQuantity, damaged);
  }
}
