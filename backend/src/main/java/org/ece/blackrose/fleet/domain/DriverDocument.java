package org.ece.blackrose.fleet.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.hibernate.annotations.SQLRestriction;

/** Sürücünün kullanıcı tanımlı tipteki belgesi ({@link PersonnelDocumentType}). */
@Entity
@Table(name = "driver_document")
@SQLRestriction("deleted = false")
public class DriverDocument extends AuditableEntity {

  @Id private UUID id;
  private UUID driverId;
  private UUID documentTypeId;
  private String number;
  private LocalDate issuedOn;
  private LocalDate expiresOn;
  private String note;

  protected DriverDocument() {}

  public DriverDocument(
      UUID driverId,
      UUID documentTypeId,
      String number,
      LocalDate issuedOn,
      LocalDate expiresOn,
      String note) {
    this.id = UUID.randomUUID();
    this.driverId = driverId;
    this.documentTypeId = documentTypeId;
    update(number, issuedOn, expiresOn, note);
  }

  public final void update(String number, LocalDate issuedOn, LocalDate expiresOn, String note) {
    this.number = number;
    this.issuedOn = issuedOn;
    this.expiresOn = expiresOn;
    this.note = note;
  }

  public UUID getId() {
    return id;
  }

  public UUID getDriverId() {
    return driverId;
  }

  public UUID getDocumentTypeId() {
    return documentTypeId;
  }

  public String getNumber() {
    return number;
  }

  public LocalDate getIssuedOn() {
    return issuedOn;
  }

  public LocalDate getExpiresOn() {
    return expiresOn;
  }

  public String getNote() {
    return note;
  }
}
