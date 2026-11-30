package org.ece.blackrose.saas.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.saas.domain.SaasTypes.LimitedResource;

/**
 * Kiracıya özel sınır (DA 3.15). Dolu değer planın değerini ezer; boş değer planın değerine döner.
 * Kayıt kiracı başına birdir; sınırların hepsi boşaltılınca da kalır.
 */
@Entity
@Table(name = "tenant_limit", schema = "admin")
public class TenantLimit extends AuditableEntity {

  @Id private UUID tenantId;
  private Integer maxUsers;
  private Integer maxVehicles;
  private Integer maxShipmentsMonth;
  private Integer maxCompanies;
  private Integer maxBranches;
  private Integer maxDriverSeats;

  protected TenantLimit() {}

  public TenantLimit(UUID tenantId) {
    this.tenantId = tenantId;
  }

  public void update(
      Integer maxUsers,
      Integer maxVehicles,
      Integer maxShipmentsMonth,
      Integer maxCompanies,
      Integer maxBranches,
      Integer maxDriverSeats) {
    this.maxUsers = maxUsers;
    this.maxVehicles = maxVehicles;
    this.maxShipmentsMonth = maxShipmentsMonth;
    this.maxCompanies = maxCompanies;
    this.maxBranches = maxBranches;
    this.maxDriverSeats = maxDriverSeats;
  }

  public Integer limitOf(LimitedResource resource) {
    return switch (resource) {
      case USERS -> maxUsers;
      case VEHICLES -> maxVehicles;
      case SHIPMENTS_MONTH -> maxShipmentsMonth;
      case COMPANIES -> maxCompanies;
      case BRANCHES -> maxBranches;
      case DRIVER_SEATS -> maxDriverSeats;
    };
  }

  public UUID getTenantId() {
    return tenantId;
  }

  public Integer getMaxUsers() {
    return maxUsers;
  }

  public Integer getMaxVehicles() {
    return maxVehicles;
  }

  public Integer getMaxShipmentsMonth() {
    return maxShipmentsMonth;
  }

  public Integer getMaxCompanies() {
    return maxCompanies;
  }

  public Integer getMaxBranches() {
    return maxBranches;
  }

  public Integer getMaxDriverSeats() {
    return maxDriverSeats;
  }
}
