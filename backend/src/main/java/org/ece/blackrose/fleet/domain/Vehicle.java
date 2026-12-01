package org.ece.blackrose.fleet.domain;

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
import org.ece.blackrose.fleet.domain.FleetTypes.BodyType;
import org.ece.blackrose.fleet.domain.FleetTypes.Ownership;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleKind;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleStatus;
import org.ece.blackrose.fleet.web.FleetDtos.SaveVehicleRequest;
import org.hibernate.annotations.SQLRestriction;

/** Çekici, kamyon, kamyonet ve dorse tek kütüktedir; kuralları aynıdır. */
@Entity
@Table(name = "vehicle")
@SQLRestriction("deleted = false")
public class Vehicle extends AuditableEntity {

  @Id private UUID id;
  private String plate;

  @Enumerated(EnumType.STRING)
  private VehicleKind kind;

  private String brand;
  private String model;
  private Integer modelYear;
  private BigDecimal capacityTon;

  @Column(name = "capacity_m3")
  private BigDecimal capacityM3;

  private Integer capacityPallet;
  private String fuelType;

  @Enumerated(EnumType.STRING)
  private Ownership ownership;

  @Enumerated(EnumType.STRING)
  private VehicleStatus status;

  private UUID branchId;
  private BigDecimal odometerKm;

  private UUID trackingProviderId;
  private String trackingDeviceSerial;
  private String chassisNo;
  private String engineNo;
  private String registrationSerial;
  private LocalDate registrationDate;

  @Enumerated(EnumType.STRING)
  private BodyType bodyType;

  private boolean refrigerated;
  private String description;
  private UUID carrierAccountId;
  private String marketDriverName;
  private String marketDriverPhone;

  /** Depo kapasitesi (L, P7-B1): aşan yakıt girişi uyarı verir. */
  private BigDecimal tankCapacityLiters;

  /** Elle fiziki durum değerlendirmesi (1–5) ve tarihi (P10-B6, V85); ikisi birlikte dolu/boş. */
  private Integer conditionRating;

  private LocalDate conditionRatedOn;

  /** Paket 15 K3 (V91): ruhsatın kayıtlı olduğu şirket ve L2 yetki belgesi sahibi şirket. */
  private UUID registeredCompanyId;

  private UUID authorityCompanyId;
  private String seyirInfo;

  /** Dorseye takılı soğutucu ünite (marka/tedarikçi, model, yıl, seri no). */
  private String coolingUnitBrand;

  private String coolingUnitModel;
  private Integer coolingUnitYear;
  private String coolingUnitSerial;

  /**
   * DA-2 araç kartı ayrıntıları: takip cihazı (2.3), şasi/motor/ruhsat (2.4), kasa tipi ve soğutma
   * (2.5), açıklama ve piyasa aracının nakliye firması carisi ile şoförü (2.8).
   */
  @Schema(name = "VehicleDetails")
  public record Details(
      UUID trackingProviderId,
      String trackingDeviceSerial,
      String chassisNo,
      String engineNo,
      String registrationSerial,
      LocalDate registrationDate,
      BodyType bodyType,
      boolean refrigerated,
      String description,
      UUID carrierAccountId,
      String marketDriverName,
      String marketDriverPhone) {}

  /**
   * Paket 15 K3 kart bilgileri: kayıtlı şirket ve L2 şirketi (tenant {@code company}), serbest
   * seyir bilgisi ve soğutucu ünite.
   */
  @Schema(name = "VehicleCardInfo")
  public record CardInfo(
      UUID registeredCompanyId,
      UUID authorityCompanyId,
      String seyirInfo,
      String coolingUnitBrand,
      String coolingUnitModel,
      Integer coolingUnitYear,
      String coolingUnitSerial) {}

  protected Vehicle() {}

  public Vehicle(String plate, SaveVehicleRequest request) {
    this.id = UUID.randomUUID();
    this.plate = plate;
    update(plate, request);
  }

  public final void update(String plate, SaveVehicleRequest request) {
    this.plate = plate;
    this.kind = request.kind();
    this.brand = request.brand();
    this.model = request.model();
    this.modelYear = request.modelYear();
    this.capacityTon = request.capacityTon();
    this.capacityM3 = request.capacityM3();
    this.capacityPallet = request.capacityPallet();
    this.fuelType = request.fuelType();
    this.ownership = request.ownership();
    this.status = request.status();
    this.branchId = request.branchId();
    this.tankCapacityLiters = request.tankCapacityLiters();
  }

  public void updateDetails(Details details) {
    this.trackingProviderId = details.trackingProviderId();
    this.trackingDeviceSerial = details.trackingDeviceSerial();
    this.chassisNo = details.chassisNo();
    this.engineNo = details.engineNo();
    this.registrationSerial = details.registrationSerial();
    this.registrationDate = details.registrationDate();
    this.bodyType = details.bodyType();
    this.refrigerated = details.refrigerated();
    this.description = details.description();
    this.carrierAccountId = details.carrierAccountId();
    this.marketDriverName = details.marketDriverName();
    this.marketDriverPhone = details.marketDriverPhone();
  }

  public void updateCardInfo(CardInfo info) {
    this.registeredCompanyId = info.registeredCompanyId();
    this.authorityCompanyId = info.authorityCompanyId();
    this.seyirInfo = info.seyirInfo();
    this.coolingUnitBrand = info.coolingUnitBrand();
    this.coolingUnitModel = info.coolingUnitModel();
    this.coolingUnitYear = info.coolingUnitYear();
    this.coolingUnitSerial = info.coolingUnitSerial();
  }

  /** Geriye dönük girilen kayıt sayacı düşürmez. */
  public void recordOdometer(BigDecimal km) {
    if (km != null && (odometerKm == null || km.compareTo(odometerKm) > 0)) {
      odometerKm = km;
    }
  }

  /** Hatalı km kaydı iptal ya da düzeltilince sayaç kalan kayıtlardan yeniden kurulur. */
  public void resetOdometer(BigDecimal km) {
    odometerKm = km;
  }

  public UUID getId() {
    return id;
  }

  public String getPlate() {
    return plate;
  }

  public VehicleKind getKind() {
    return kind;
  }

  public String getBrand() {
    return brand;
  }

  public String getModel() {
    return model;
  }

  public Integer getModelYear() {
    return modelYear;
  }

  public BigDecimal getCapacityTon() {
    return capacityTon;
  }

  public BigDecimal getCapacityM3() {
    return capacityM3;
  }

  public Integer getCapacityPallet() {
    return capacityPallet;
  }

  public String getFuelType() {
    return fuelType;
  }

  public Ownership getOwnership() {
    return ownership;
  }

  public VehicleStatus getStatus() {
    return status;
  }

  public UUID getBranchId() {
    return branchId;
  }

  public BigDecimal getTankCapacityLiters() {
    return tankCapacityLiters;
  }

  public BigDecimal getOdometerKm() {
    return odometerKm;
  }

  public UUID getTrackingProviderId() {
    return trackingProviderId;
  }

  public String getTrackingDeviceSerial() {
    return trackingDeviceSerial;
  }

  public String getChassisNo() {
    return chassisNo;
  }

  public String getEngineNo() {
    return engineNo;
  }

  public String getRegistrationSerial() {
    return registrationSerial;
  }

  public LocalDate getRegistrationDate() {
    return registrationDate;
  }

  public BodyType getBodyType() {
    return bodyType;
  }

  public boolean isRefrigerated() {
    return refrigerated;
  }

  public String getDescription() {
    return description;
  }

  public UUID getCarrierAccountId() {
    return carrierAccountId;
  }

  public String getMarketDriverName() {
    return marketDriverName;
  }

  public String getMarketDriverPhone() {
    return marketDriverPhone;
  }

  /** Fiziki durum değerlendirmesi (1–5) ve tarihi birlikte yazılır ya da birlikte boşaltılır. */
  public void rateCondition(Integer rating, LocalDate ratedOn) {
    if ((rating == null) != (ratedOn == null)) {
      throw new IllegalArgumentException("Değerlendirme ve tarihi birlikte verilir.");
    }
    this.conditionRating = rating;
    this.conditionRatedOn = ratedOn;
  }

  public UUID getRegisteredCompanyId() {
    return registeredCompanyId;
  }

  public UUID getAuthorityCompanyId() {
    return authorityCompanyId;
  }

  public String getSeyirInfo() {
    return seyirInfo;
  }

  public String getCoolingUnitBrand() {
    return coolingUnitBrand;
  }

  public String getCoolingUnitModel() {
    return coolingUnitModel;
  }

  public Integer getCoolingUnitYear() {
    return coolingUnitYear;
  }

  public String getCoolingUnitSerial() {
    return coolingUnitSerial;
  }

  public Integer getConditionRating() {
    return conditionRating;
  }

  public LocalDate getConditionRatedOn() {
    return conditionRatedOn;
  }
}
