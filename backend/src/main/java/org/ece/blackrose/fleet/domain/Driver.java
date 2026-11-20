package org.ece.blackrose.fleet.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.fleet.domain.FleetTypes.DriverStatus;
import org.hibernate.annotations.SQLRestriction;

/** Her sürücünün harcırah ve avans için kendi personel carisi vardır. */
@Entity
@Table(name = "driver")
@SQLRestriction("deleted = false")
public class Driver extends AuditableEntity {

  @Id private UUID id;
  private String code;
  private String fullName;
  private String phone;
  private String licenseClass;

  @Enumerated(EnumType.STRING)
  private DriverStatus status;

  private UUID accountId;
  private UUID branchId;
  private UUID userId;

  private LocalDate hireDate;
  private String nationality;

  /** T.C. kimlik no: yalnız PersonalDataProtector çıktısı (şifreli, hash, maskeli) tutulur. */
  private String nationalIdEnc;

  private String nationalIdHash;
  private String nationalIdMasked;

  /** Adres: PersonalDataProtector ile şifreli. */
  private String addressEnc;

  protected Driver() {}

  public Driver(
      String code,
      String fullName,
      String phone,
      String licenseClass,
      DriverStatus status,
      UUID accountId,
      UUID branchId) {
    this.id = UUID.randomUUID();
    this.code = code;
    this.accountId = accountId;
    update(fullName, phone, licenseClass, status, branchId);
  }

  public final void update(
      String fullName, String phone, String licenseClass, DriverStatus status, UUID branchId) {
    this.fullName = fullName;
    this.phone = phone;
    this.licenseClass = licenseClass;
    this.status = status;
    this.branchId = branchId;
  }

  public UUID getId() {
    return id;
  }

  public String getCode() {
    return code;
  }

  public String getFullName() {
    return fullName;
  }

  public String getPhone() {
    return phone;
  }

  public String getLicenseClass() {
    return licenseClass;
  }

  public DriverStatus getStatus() {
    return status;
  }

  public void linkUser(UUID userId) {
    this.userId = userId;
  }

  public UUID getUserId() {
    return userId;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public UUID getBranchId() {
    return branchId;
  }

  /** İşe giriş tarihi ve uyruk (ISO 3166-1 alfa-2, ör. TR). */
  public void updatePersonalInfo(LocalDate hireDate, String nationality) {
    this.hireDate = hireDate;
    this.nationality = nationality;
  }

  /**
   * Kimlik no üçlüsü birlikte verilir ya da birlikte boşaltılır (V46 {@code
   * driver_national_id_ck}).
   */
  public void changeNationalId(String enc, String hash, String masked) {
    boolean none = enc == null && hash == null && masked == null;
    boolean all = enc != null && hash != null && masked != null;
    if (!none && !all) {
      throw new IllegalArgumentException(
          "Kimlik no şifreli, hash ve maskeli değerle birlikte verilir.");
    }
    this.nationalIdEnc = enc;
    this.nationalIdHash = hash;
    this.nationalIdMasked = masked;
  }

  /** Adres yalnız PersonalDataProtector ile şifrelenmiş olarak verilir. */
  public void changeAddress(String addressEnc) {
    this.addressEnc = addressEnc;
  }

  public LocalDate getHireDate() {
    return hireDate;
  }

  public String getNationality() {
    return nationality;
  }

  public String getNationalIdEnc() {
    return nationalIdEnc;
  }

  public String getNationalIdHash() {
    return nationalIdHash;
  }

  public String getNationalIdMasked() {
    return nationalIdMasked;
  }

  public String getAddressEnc() {
    return addressEnc;
  }
}
