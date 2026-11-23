package org.ece.blackrose.fleet.incident;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.fleet.incident.IncidentTypes.IncidentStatus;
import org.ece.blackrose.fleet.incident.IncidentTypes.IncidentType;
import org.hibernate.annotations.SQLRestriction;

/**
 * Ceza ya da hasar/kaza kaydı (P7-B4). Finans etkisi bağlı araç masrafındadır ({@code
 * vehicleExpenseId}); tutar masraftan kopyadır. Ödendi işareti finans yazmaz (ödeme cari/kasa
 * yolundan yapılır).
 */
@Entity
@Table(name = "fleet_incident")
@SQLRestriction("deleted = false")
public class FleetIncident extends AuditableEntity {

  @Id private UUID id;
  private UUID companyId;
  private UUID branchId;

  @Enumerated(EnumType.STRING)
  @Column(name = "incident_type")
  private IncidentType type;

  private LocalDate incidentDate;
  private String location;
  private UUID vehicleId;
  private UUID driverId;
  private BigDecimal amount;
  private String currency;
  private LocalDate discountDeadline;
  private boolean paid;
  private LocalDate paidOn;
  private String documentNo;
  private String description;
  private UUID vehicleExpenseId;

  @Enumerated(EnumType.STRING)
  private IncidentStatus status = IncidentStatus.ACTIVE;

  private LocalDate reversedOn;

  protected FleetIncident() {}

  /** Olayın kendi alanları (masraf ve şirket ayrıca verilir). */
  @Schema(name = "FleetIncidentDetails")
  public record Details(
      IncidentType type,
      LocalDate date,
      String location,
      UUID vehicleId,
      UUID driverId,
      Money money,
      LocalDate discountDeadline,
      String documentNo,
      String description) {}

  public FleetIncident(UUID companyId, UUID branchId, Details details, UUID vehicleExpenseId) {
    this.id = UUID.randomUUID();
    this.companyId = companyId;
    this.branchId = branchId;
    this.type = details.type();
    this.incidentDate = details.date();
    this.location = details.location();
    this.vehicleId = details.vehicleId();
    this.driverId = details.driverId();
    this.amount = details.money().amount();
    this.currency = details.money().currency();
    this.discountDeadline = details.discountDeadline();
    this.documentNo = details.documentNo();
    this.description = details.description();
    this.vehicleExpenseId = vehicleExpenseId;
  }

  public void markPaid(LocalDate on) {
    if (!paid) {
      this.paid = true;
      this.paidOn = on;
    }
  }

  public void reverse(LocalDate on) {
    this.status = IncidentStatus.REVERSED;
    this.reversedOn = on;
  }

  public boolean isActive() {
    return status == IncidentStatus.ACTIVE;
  }

  public Money getMoney() {
    return new Money(amount, currency);
  }

  public UUID getId() {
    return id;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public UUID getBranchId() {
    return branchId;
  }

  public IncidentType getType() {
    return type;
  }

  public LocalDate getIncidentDate() {
    return incidentDate;
  }

  public String getLocation() {
    return location;
  }

  public UUID getVehicleId() {
    return vehicleId;
  }

  public UUID getDriverId() {
    return driverId;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public LocalDate getDiscountDeadline() {
    return discountDeadline;
  }

  public boolean isPaid() {
    return paid;
  }

  public LocalDate getPaidOn() {
    return paidOn;
  }

  public String getDocumentNo() {
    return documentNo;
  }

  public String getDescription() {
    return description;
  }

  public UUID getVehicleExpenseId() {
    return vehicleExpenseId;
  }

  public IncidentStatus getStatus() {
    return status;
  }

  public LocalDate getReversedOn() {
    return reversedOn;
  }
}
