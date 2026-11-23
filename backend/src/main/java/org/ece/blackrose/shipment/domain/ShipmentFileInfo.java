package org.ece.blackrose.shipment.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.hibernate.annotations.SQLRestriction;

/** Sefere yüklenen dosyanın türü, belge numarası ve açıklaması (dosyanın kendisi stored_file). */
@Entity
@Table(name = "shipment_file_info")
@SQLRestriction("deleted = false")
public class ShipmentFileInfo extends AuditableEntity {

  @Id private UUID id;
  private UUID fileId;
  private UUID documentTypeId;
  private String documentNo;
  private String description;

  protected ShipmentFileInfo() {}

  public ShipmentFileInfo(UUID fileId, UUID documentTypeId, String documentNo, String description) {
    this.id = UUID.randomUUID();
    this.fileId = fileId;
    this.documentTypeId = documentTypeId;
    this.documentNo = documentNo;
    this.description = description;
  }

  public UUID getFileId() {
    return fileId;
  }

  public UUID getDocumentTypeId() {
    return documentTypeId;
  }

  public String getDocumentNo() {
    return documentNo;
  }

  public String getDescription() {
    return description;
  }
}
