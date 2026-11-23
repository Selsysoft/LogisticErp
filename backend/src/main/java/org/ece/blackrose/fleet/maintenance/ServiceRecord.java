package org.ece.blackrose.fleet.maintenance;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.fleet.maintenance.MaintenanceTypes.ServiceStatus;
import org.ece.blackrose.fleet.maintenance.MaintenanceTypes.ServiceType;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.SQLRestriction;

/**
 * Servis kaydı (P7-B5). Finans etkisi bağlı araç masrafındadır ({@code vehicleExpenseId}); tutar
 * masraftan kopyadır. Parça satırları servisin parçasıdır.
 */
@Entity
@Table(name = "maintenance_service")
@SQLRestriction("deleted = false")
public class ServiceRecord extends AuditableEntity {

  /** Parça satırı; garanti bitişi serviste doldurulur (boşsa +1 yıl). */
  @Embeddable
  public static class Part {
    private String name;
    private BigDecimal quantity;
    private BigDecimal unitPrice;
    private LocalDate warrantyUntil;

    protected Part() {}

    public Part(String name, BigDecimal quantity, BigDecimal unitPrice, LocalDate warrantyUntil) {
      this.name = name;
      this.quantity = quantity;
      this.unitPrice = unitPrice;
      this.warrantyUntil = warrantyUntil;
    }

    public String getName() {
      return name;
    }

    public BigDecimal getQuantity() {
      return quantity;
    }

    public BigDecimal getUnitPrice() {
      return unitPrice;
    }

    public LocalDate getWarrantyUntil() {
      return warrantyUntil;
    }

    public BigDecimal total() {
      return quantity.multiply(unitPrice);
    }
  }

  /** Servisin kendi alanları (masraf ve şirket ayrıca verilir). */
  @Schema(name = "MaintenanceServiceDetails")
  public record Details(
      UUID vehicleId,
      ServiceType type,
      LocalDate date,
      BigDecimal odometerKm,
      String serviceName,
      Money money,
      BigDecimal nextDueKm,
      LocalDate nextDueDate,
      String description) {}

  @Id private UUID id;
  private UUID companyId;
  private UUID branchId;
  private UUID vehicleId;

  @Enumerated(EnumType.STRING)
  @Column(name = "service_type")
  private ServiceType type;

  private LocalDate serviceDate;
  private BigDecimal odometerKm;
  private String serviceName;
  private BigDecimal amount;
  private String currency;
  private BigDecimal nextDueKm;
  private LocalDate nextDueDate;
  private String description;
  private UUID vehicleExpenseId;

  @Enumerated(EnumType.STRING)
  private ServiceStatus status = ServiceStatus.ACTIVE;

  private LocalDate reversedOn;

  // Sayfalı listede parçalar kayıt başına ayrı sorgu yerine toplu yüklenir.
  @BatchSize(size = 100)
  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(
      name = "maintenance_service_part",
      joinColumns = @JoinColumn(name = "service_id"))
  @OrderColumn(name = "line_no")
  private List<Part> parts = new ArrayList<>();

  protected ServiceRecord() {}

  public ServiceRecord(
      UUID companyId, UUID branchId, Details details, List<Part> parts, UUID vehicleExpenseId) {
    this.id = UUID.randomUUID();
    this.companyId = companyId;
    this.branchId = branchId;
    this.vehicleId = details.vehicleId();
    this.type = details.type();
    this.serviceDate = details.date();
    this.odometerKm = details.odometerKm();
    this.serviceName = details.serviceName();
    this.amount = details.money().amount();
    this.currency = details.money().currency();
    this.nextDueKm = details.nextDueKm();
    this.nextDueDate = details.nextDueDate();
    this.description = details.description();
    this.parts = new ArrayList<>(parts);
    this.vehicleExpenseId = vehicleExpenseId;
  }

  public void reverse(LocalDate on) {
    this.status = ServiceStatus.REVERSED;
    this.reversedOn = on;
  }

  public boolean isActive() {
    return status == ServiceStatus.ACTIVE;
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

  public UUID getVehicleId() {
    return vehicleId;
  }

  public ServiceType getType() {
    return type;
  }

  public LocalDate getServiceDate() {
    return serviceDate;
  }

  public BigDecimal getOdometerKm() {
    return odometerKm;
  }

  public String getServiceName() {
    return serviceName;
  }

  public BigDecimal getNextDueKm() {
    return nextDueKm;
  }

  public LocalDate getNextDueDate() {
    return nextDueDate;
  }

  public String getDescription() {
    return description;
  }

  public UUID getVehicleExpenseId() {
    return vehicleExpenseId;
  }

  public ServiceStatus getStatus() {
    return status;
  }

  public LocalDate getReversedOn() {
    return reversedOn;
  }

  public List<Part> getParts() {
    return List.copyOf(parts);
  }
}
