package org.ece.blackrose.fleet.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.hibernate.annotations.SQLRestriction;

/** Çekicinin alışılmış dorsesi (geçerlilik tarihli). {@code validTo} boş = güncel eşleme. */
@Entity
@Table(name = "tractor_trailer_assignment")
@SQLRestriction("deleted = false")
public class TractorTrailerAssignment extends AuditableEntity {

  @Id private UUID id;
  private UUID tractorId;
  private UUID trailerId;
  private LocalDate validFrom;
  private LocalDate validTo;
  private String note;

  protected TractorTrailerAssignment() {}

  public TractorTrailerAssignment(
      UUID tractorId, UUID trailerId, LocalDate validFrom, String note) {
    this.id = UUID.randomUUID();
    this.tractorId = tractorId;
    this.trailerId = trailerId;
    this.validFrom = validFrom;
    this.note = note;
  }

  /** Eşlemeyi verilen günle (dahil) kapatır. */
  public void close(LocalDate validTo) {
    if (validTo == null || validTo.isBefore(validFrom)) {
      throw new IllegalArgumentException("Bitiş tarihi başlangıçtan önce olamaz.");
    }
    this.validTo = validTo;
  }

  public boolean isCurrent() {
    return validTo == null;
  }

  public UUID getId() {
    return id;
  }

  public UUID getTractorId() {
    return tractorId;
  }

  public UUID getTrailerId() {
    return trailerId;
  }

  public LocalDate getValidFrom() {
    return validFrom;
  }

  public LocalDate getValidTo() {
    return validTo;
  }

  public String getNote() {
    return note;
  }
}
