package org.ece.blackrose.fleet.policy;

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
import org.ece.blackrose.fleet.policy.PolicyTypes.PolicyStatus;
import org.ece.blackrose.fleet.policy.PolicyTypes.PolicyType;
import org.hibernate.annotations.SQLRestriction;

/**
 * Trafik sigortası, kasko ya da MTV kaydı (P7-B6). Finans etkisi bağlı araç masrafındadır ({@code
 * vehicleExpenseId}, ödeme tarihinde tek kayıt); tutar ve TL karşılığı masraftan kopyadır ve aylara
 * dağıtımın tabanıdır. Fesih finans yazmaz, yalnız dağıtımı durdurur.
 */
@Entity
@Table(name = "vehicle_policy")
@SQLRestriction("deleted = false")
public class VehiclePolicy extends AuditableEntity {

  @Id private UUID id;
  private UUID companyId;
  private UUID branchId;
  private UUID vehicleId;

  @Enumerated(EnumType.STRING)
  @Column(name = "policy_type")
  private PolicyType type;

  private String policyNo;
  private String insurerName;
  private UUID supplierAccountId;
  private LocalDate startDate;
  private LocalDate endDate;
  private BigDecimal amount;
  private String currency;
  private BigDecimal tlAmount;
  private LocalDate paymentDate;
  private String description;
  private UUID vehicleExpenseId;
  private UUID complianceDocumentId;
  private LocalDate terminatedOn;

  @Enumerated(EnumType.STRING)
  private PolicyStatus status = PolicyStatus.ACTIVE;

  private LocalDate reversedOn;

  protected VehiclePolicy() {}

  /** Kaydın kendi alanları (şirket, iş yeri, araç ve masraf ayrıca verilir). */
  @Schema(name = "VehiclePolicyDetails")
  public record Details(
      PolicyType type,
      String policyNo,
      String insurerName,
      UUID supplierAccountId,
      LocalDate startDate,
      LocalDate endDate,
      Money money,
      LocalDate paymentDate,
      String description) {}

  public VehiclePolicy(
      UUID companyId,
      UUID branchId,
      UUID vehicleId,
      Details details,
      BigDecimal tlAmount,
      UUID vehicleExpenseId,
      UUID complianceDocumentId) {
    this.id = UUID.randomUUID();
    this.companyId = companyId;
    this.branchId = branchId;
    this.vehicleId = vehicleId;
    this.type = details.type();
    this.policyNo = details.policyNo();
    this.insurerName = details.insurerName();
    this.supplierAccountId = details.supplierAccountId();
    this.startDate = details.startDate();
    this.endDate = details.endDate();
    this.amount = details.money().amount();
    this.currency = details.money().currency();
    this.paymentDate = details.paymentDate();
    this.description = details.description();
    this.tlAmount = tlAmount;
    this.vehicleExpenseId = vehicleExpenseId;
    this.complianceDocumentId = complianceDocumentId;
  }

  /** Araç satıldı/pasife alındı: dağıtım bu günde durur. */
  public void terminate(LocalDate on) {
    this.terminatedOn = on;
  }

  public void reverse(LocalDate on) {
    this.status = PolicyStatus.REVERSED;
    this.reversedOn = on;
  }

  public boolean isActive() {
    return status == PolicyStatus.ACTIVE;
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

  public PolicyType getType() {
    return type;
  }

  public String getPolicyNo() {
    return policyNo;
  }

  public String getInsurerName() {
    return insurerName;
  }

  public UUID getSupplierAccountId() {
    return supplierAccountId;
  }

  public LocalDate getStartDate() {
    return startDate;
  }

  public LocalDate getEndDate() {
    return endDate;
  }

  public BigDecimal getTlAmount() {
    return tlAmount;
  }

  public LocalDate getPaymentDate() {
    return paymentDate;
  }

  public String getDescription() {
    return description;
  }

  public UUID getVehicleExpenseId() {
    return vehicleExpenseId;
  }

  public UUID getComplianceDocumentId() {
    return complianceDocumentId;
  }

  public LocalDate getTerminatedOn() {
    return terminatedOn;
  }

  public PolicyStatus getStatus() {
    return status;
  }

  public LocalDate getReversedOn() {
    return reversedOn;
  }
}
