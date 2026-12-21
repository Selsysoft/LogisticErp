package org.ece.blackrose.driverapp.document;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;

/**
 * Şoförün belge başvurusu (sofor.md §17, SFR-F08-002): hedef ya uygunluk belgesi türü ({@code
 * complianceType}) ya da personel evrakı türüdür ({@code personnelTypeId}). Onayda ilgili tabloya
 * yeni kayıt yazılır ve kimliği burada tutulur; başvuru silinmez.
 */
@Entity
@Table(name = "driver_document_submission")
public class DocumentSubmission {

  public enum Status {
    SUBMITTED,
    APPROVED,
    REJECTED
  }

  @Id private UUID id;
  private UUID clientId;
  private UUID driverId;

  @Enumerated(EnumType.STRING)
  private DocumentType complianceType;

  private UUID personnelTypeId;
  private String number;
  private LocalDate issuedOn;
  private LocalDate expiresOn;
  private String note;

  @Enumerated(EnumType.STRING)
  private Status status;

  private String decisionNote;
  private UUID decidedBy;
  private Instant decidedAt;
  private UUID complianceDocumentId;
  private UUID driverDocumentId;
  private Instant createdAt;

  protected DocumentSubmission() {}

  @SuppressWarnings("java:S107")
  public DocumentSubmission(
      UUID clientId,
      UUID driverId,
      DocumentType complianceType,
      UUID personnelTypeId,
      String number,
      LocalDate issuedOn,
      LocalDate expiresOn,
      String note,
      Instant at) {
    this.id = UUID.randomUUID();
    this.clientId = clientId;
    this.driverId = driverId;
    this.complianceType = complianceType;
    this.personnelTypeId = personnelTypeId;
    this.number = number;
    this.issuedOn = issuedOn;
    this.expiresOn = expiresOn;
    this.note = note;
    this.status = Status.SUBMITTED;
    this.createdAt = at;
  }

  public void updateDetails(String number, LocalDate issuedOn, LocalDate expiresOn, String note) {
    this.number = number;
    this.issuedOn = issuedOn;
    this.expiresOn = expiresOn;
    this.note = note;
  }

  public void approveAsCompliance(UUID documentId, String note, UUID by, Instant at) {
    this.complianceDocumentId = documentId;
    decide(Status.APPROVED, note, by, at);
  }

  public void approveAsPersonnel(UUID documentId, String note, UUID by, Instant at) {
    this.driverDocumentId = documentId;
    decide(Status.APPROVED, note, by, at);
  }

  public void reject(String note, UUID by, Instant at) {
    decide(Status.REJECTED, note, by, at);
  }

  private void decide(Status status, String note, UUID by, Instant at) {
    this.status = status;
    this.decisionNote = note;
    this.decidedBy = by;
    this.decidedAt = at;
  }

  public UUID getId() {
    return id;
  }

  public UUID getClientId() {
    return clientId;
  }

  public UUID getDriverId() {
    return driverId;
  }

  public DocumentType getComplianceType() {
    return complianceType;
  }

  public UUID getPersonnelTypeId() {
    return personnelTypeId;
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

  public Status getStatus() {
    return status;
  }

  public String getDecisionNote() {
    return decisionNote;
  }

  public UUID getDecidedBy() {
    return decidedBy;
  }

  public Instant getDecidedAt() {
    return decidedAt;
  }

  public UUID getComplianceDocumentId() {
    return complianceDocumentId;
  }

  public UUID getDriverDocumentId() {
    return driverDocumentId;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
