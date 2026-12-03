package org.ece.blackrose.fleet.tour;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.fleet.tour.TourTypes.TourStatus;
import org.hibernate.annotations.SQLRestriction;

/**
 * Tur kaydı (K12; 14 §5.8): tek çekici, dorse, şoför, gidiş–dönüş tarihleri ve yakıt mutabakatı
 * girdileri. Para hareketi yazmaz; hesap {@link TourSheetService}'tedir.
 */
@Entity
@Table(name = "vehicle_tour")
@SQLRestriction("deleted = false")
public class VehicleTour extends AuditableEntity {

  @Id private UUID id;
  private String tourNo;
  private UUID companyId;
  private UUID branchId;
  private UUID tractorId;
  private UUID trailerId;
  private UUID driverId;
  private LocalDate startDate;
  private LocalDate endDate;
  private String displayCurrency;
  private BigDecimal startTankLiters;
  private BigDecimal endTankLiters;
  private BigDecimal tankPrice;
  private String tankPriceCurrency;
  private BigDecimal telemetryLiters;
  private BigDecimal telemetryKm;
  private BigDecimal reeferHours;
  private BigDecimal reeferDays;
  private BigDecimal reeferLitersPerUnit;
  private BigDecimal heaterLiters;
  private BigDecimal shortageToleranceLiters;

  @Enumerated(EnumType.STRING)
  private TourStatus status;

  private String note;
  private UUID fuelDeductionId;
  private Instant closedAt;
  private String closedBy;

  /** Elle yakıt açığı (K12b, V100): litre, birim fiyat ve para birimi; boşsa öneri kullanılır. */
  private BigDecimal shortageLitersManual;

  private BigDecimal shortagePriceManual;
  private String shortagePriceCurrency;

  /** Kapanış anlık görüntüsünün neti (K12b, V100); boşsa anlık görüntü yok. */
  private BigDecimal closedNet;

  private String closedCurrency;

  @Version private Long version;

  protected VehicleTour() {}

  public VehicleTour(String tourNo, UUID companyId, Fields fields) {
    this.id = UUID.randomUUID();
    this.tourNo = tourNo;
    this.companyId = companyId;
    this.status = TourStatus.DRAFT;
    apply(fields);
  }

  /** Düzenlenebilir alanlar. */
  @Schema(name = "VehicleTourFields")
  public record Fields(
      UUID branchId,
      UUID tractorId,
      UUID trailerId,
      UUID driverId,
      LocalDate startDate,
      LocalDate endDate,
      String displayCurrency,
      BigDecimal startTankLiters,
      BigDecimal endTankLiters,
      BigDecimal tankPrice,
      String tankPriceCurrency,
      BigDecimal telemetryLiters,
      BigDecimal telemetryKm,
      BigDecimal reeferHours,
      BigDecimal reeferDays,
      BigDecimal reeferLitersPerUnit,
      BigDecimal heaterLiters,
      BigDecimal shortageToleranceLiters,
      String note) {}

  public final void apply(Fields f) {
    this.branchId = f.branchId();
    this.tractorId = f.tractorId();
    this.trailerId = f.trailerId();
    this.driverId = f.driverId();
    this.startDate = f.startDate();
    this.endDate = f.endDate();
    this.displayCurrency = f.displayCurrency();
    this.startTankLiters = f.startTankLiters();
    this.endTankLiters = f.endTankLiters();
    this.tankPrice = f.tankPrice();
    this.tankPriceCurrency = f.tankPrice() == null ? null : f.tankPriceCurrency();
    this.telemetryLiters = f.telemetryLiters();
    this.telemetryKm = f.telemetryKm();
    this.reeferHours = f.reeferHours();
    this.reeferDays = f.reeferDays();
    this.reeferLitersPerUnit = f.reeferLitersPerUnit();
    this.heaterLiters = f.heaterLiters();
    this.shortageToleranceLiters = f.shortageToleranceLiters();
    this.note = f.note();
  }

  /** Kapanış: anlık görüntünün neti turun görüntü para birimindedir. */
  public void close(String user, Instant at, BigDecimal net) {
    this.status = TourStatus.CLOSED;
    this.closedAt = at;
    this.closedBy = user;
    this.closedNet = net;
    this.closedCurrency = net == null ? null : displayCurrency;
  }

  public void reopen() {
    this.status = TourStatus.DRAFT;
    this.closedAt = null;
    this.closedBy = null;
    this.closedNet = null;
    this.closedCurrency = null;
  }

  /** Elle yakıt açığı; verilen (boş olmayan) alanlar yazılır, fiyatın para birimi fiyatla gelir. */
  public void recordManualShortage(BigDecimal liters, BigDecimal unitPrice, String currency) {
    if (liters != null) {
      this.shortageLitersManual = liters;
    }
    if (unitPrice != null) {
      this.shortagePriceManual = unitPrice;
      this.shortagePriceCurrency = currency;
    }
  }

  /** Kapanış anlık görüntüsü var mı (V100 öncesi kapanmış turlarda yok). */
  public boolean hasSnapshot() {
    return isClosed() && closedNet != null;
  }

  public void linkFuelDeduction(UUID deductionId) {
    this.fuelDeductionId = deductionId;
  }

  public boolean isClosed() {
    return status == TourStatus.CLOSED;
  }

  public UUID getId() {
    return id;
  }

  public String getTourNo() {
    return tourNo;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public UUID getBranchId() {
    return branchId;
  }

  public UUID getTractorId() {
    return tractorId;
  }

  public UUID getTrailerId() {
    return trailerId;
  }

  public UUID getDriverId() {
    return driverId;
  }

  public LocalDate getStartDate() {
    return startDate;
  }

  public LocalDate getEndDate() {
    return endDate;
  }

  public String getDisplayCurrency() {
    return displayCurrency;
  }

  public BigDecimal getStartTankLiters() {
    return startTankLiters;
  }

  public BigDecimal getEndTankLiters() {
    return endTankLiters;
  }

  public BigDecimal getTankPrice() {
    return tankPrice;
  }

  public String getTankPriceCurrency() {
    return tankPriceCurrency;
  }

  public BigDecimal getTelemetryLiters() {
    return telemetryLiters;
  }

  public BigDecimal getTelemetryKm() {
    return telemetryKm;
  }

  public BigDecimal getReeferHours() {
    return reeferHours;
  }

  public BigDecimal getReeferDays() {
    return reeferDays;
  }

  public BigDecimal getReeferLitersPerUnit() {
    return reeferLitersPerUnit;
  }

  public BigDecimal getHeaterLiters() {
    return heaterLiters;
  }

  public BigDecimal getShortageToleranceLiters() {
    return shortageToleranceLiters;
  }

  public TourStatus getStatus() {
    return status;
  }

  public String getNote() {
    return note;
  }

  public UUID getFuelDeductionId() {
    return fuelDeductionId;
  }

  public Instant getClosedAt() {
    return closedAt;
  }

  public String getClosedBy() {
    return closedBy;
  }

  public BigDecimal getShortageLitersManual() {
    return shortageLitersManual;
  }

  public BigDecimal getShortagePriceManual() {
    return shortagePriceManual;
  }

  public String getShortagePriceCurrency() {
    return shortagePriceCurrency;
  }

  public BigDecimal getClosedNet() {
    return closedNet;
  }

  public String getClosedCurrency() {
    return closedCurrency;
  }

  public Long getVersion() {
    return version;
  }
}
