package org.ece.blackrose.shipment.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.hibernate.annotations.SQLRestriction;

/**
 * Sefer dosyası türü (kantar fişi, teslim evrakı, arıza, fatura/fiş, diğer ve firmanın eklediği).
 * Kod değişmez; hazır tür ({@code builtin}) kural koduna bağlıdır.
 */
@Entity
@Table(name = "shipment_document_type")
@SQLRestriction("deleted = false")
public class ShipmentDocumentType extends AuditableEntity {

  public static final String DELIVERY_DOCUMENT = "DELIVERY_DOCUMENT";

  @Id private UUID id;
  private String code;
  private String name;
  private boolean builtin;
  private boolean active;

  protected ShipmentDocumentType() {}

  public ShipmentDocumentType(String code, String name) {
    this.id = UUID.randomUUID();
    this.code = code;
    this.name = name;
    this.active = true;
  }

  public UUID getId() {
    return id;
  }

  public String getCode() {
    return code;
  }

  public String getName() {
    return name;
  }

  public boolean isBuiltin() {
    return builtin;
  }

  public boolean isActive() {
    return active;
  }
}
