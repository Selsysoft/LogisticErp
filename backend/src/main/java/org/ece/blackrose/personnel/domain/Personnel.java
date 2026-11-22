package org.ece.blackrose.personnel.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.personnel.domain.PersonnelTypes.PersonnelStatus;
import org.hibernate.annotations.SQLRestriction;

/**
 * Tek personel kartı (P5-B4, 9.12): ofis personeli ve sürücü. Şirketi iş yerinden türetilir ve
 * değişmez; kartın personel carisi ({@code accountId}) aynı şirkete bağlıdır (V62 bileşik FK).
 * Kişisel veri yalnız PersonalDataProtector çıktısıyla tutulur.
 */
@Entity
@Table(name = "personnel")
@SQLRestriction("deleted = false")
public class Personnel extends AuditableEntity {

  /** Şifreli + hash + maskeli üçlü; hepsi dolu ya da hepsi boş. */
  public record Protected(String enc, String hash, String masked) {

    public static final Protected NONE = new Protected(null, null, null);
  }

  @Id private UUID id;
  private String fullName;
  private String position;
  private UUID companyId;
  private UUID branchId;
  private LocalDate hireDate;
  private LocalDate exitDate;
  private String nationalIdEnc;
  private String nationalIdHash;
  private String nationalIdMasked;
  private String ibanEnc;
  private String ibanHash;
  private String ibanMasked;
  private String addressEnc;
  private UUID userId;
  private UUID driverId;
  private UUID accountId;

  @Enumerated(EnumType.STRING)
  private PersonnelStatus status;

  protected Personnel() {}

  public Personnel(UUID companyId, UUID accountId, UUID driverId) {
    this.id = UUID.randomUUID();
    this.companyId = companyId;
    this.accountId = accountId;
    this.driverId = driverId;
    this.status = PersonnelStatus.ACTIVE;
  }

  public void update(
      String fullName,
      String position,
      UUID branchId,
      LocalDate hireDate,
      LocalDate exitDate,
      PersonnelStatus status,
      UUID userId) {
    this.fullName = fullName;
    this.position = position;
    this.branchId = branchId;
    this.hireDate = hireDate;
    this.exitDate = exitDate;
    this.status = status;
    this.userId = userId;
  }

  public void changeNationalId(Protected value) {
    this.nationalIdEnc = value.enc();
    this.nationalIdHash = value.hash();
    this.nationalIdMasked = value.masked();
  }

  public void changeIban(Protected value) {
    this.ibanEnc = value.enc();
    this.ibanHash = value.hash();
    this.ibanMasked = value.masked();
  }

  public void changeAddress(String addressEnc) {
    this.addressEnc = addressEnc;
  }

  public UUID getId() {
    return id;
  }

  public String getFullName() {
    return fullName;
  }

  public String getPosition() {
    return position;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public UUID getBranchId() {
    return branchId;
  }

  public LocalDate getHireDate() {
    return hireDate;
  }

  public LocalDate getExitDate() {
    return exitDate;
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

  public String getIbanEnc() {
    return ibanEnc;
  }

  public String getIbanMasked() {
    return ibanMasked;
  }

  public String getAddressEnc() {
    return addressEnc;
  }

  public UUID getUserId() {
    return userId;
  }

  public UUID getDriverId() {
    return driverId;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public PersonnelStatus getStatus() {
    return status;
  }
}
