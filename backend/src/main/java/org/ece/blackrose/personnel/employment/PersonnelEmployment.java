package org.ece.blackrose.personnel.employment;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.hibernate.annotations.SQLRestriction;

/**
 * İstihdam dönemi (P11-B3, 9.13): kişinin bir şirkette, bir iş yerinde ve departmanda çalıştığı
 * tarih aralığı. Ücret tutulmaz (maaş tanımı ayrı). Şirket iş yerinden türetilir.
 */
@Entity
@Table(name = "personnel_employment")
@SQLRestriction("deleted = false")
public class PersonnelEmployment extends AuditableEntity {

  @Id private UUID id;
  private UUID personnelId;
  private UUID companyId;
  private UUID branchId;
  private String department;
  private LocalDate startDate;
  private LocalDate endDate;
  private String exitReason;

  protected PersonnelEmployment() {}

  public PersonnelEmployment(UUID personnelId) {
    this.id = UUID.randomUUID();
    this.personnelId = personnelId;
  }

  public void apply(
      UUID companyId,
      UUID branchId,
      String department,
      LocalDate startDate,
      LocalDate endDate,
      String exitReason) {
    this.companyId = companyId;
    this.branchId = branchId;
    this.department = department;
    this.startDate = startDate;
    this.endDate = endDate;
    this.exitReason = exitReason;
  }

  public UUID getId() {
    return id;
  }

  public UUID getPersonnelId() {
    return personnelId;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public UUID getBranchId() {
    return branchId;
  }

  public String getDepartment() {
    return department;
  }

  public LocalDate getStartDate() {
    return startDate;
  }

  public LocalDate getEndDate() {
    return endDate;
  }

  public String getExitReason() {
    return exitReason;
  }
}
