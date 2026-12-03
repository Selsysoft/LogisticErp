package org.ece.blackrose.fleet.tour;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostScope;
import org.hibernate.annotations.SQLRestriction;

/**
 * Tur kapanışındaki sabit pay anlık görüntüsü (K12b, V100): kapalı tur sonradan değişen sabit gider
 * tanımından etkilenmez; yeniden açınca silinir ({@code deleted}). Tutar turun görüntü para
 * birimindedir; {@code definitionId} boşsa varsayılan amortisman.
 */
@Entity
@Table(name = "vehicle_tour_fixed_share")
@SQLRestriction("deleted = false")
public class VehicleTourFixedShare extends AuditableEntity {

  @Id private UUID id;
  private UUID tourId;
  private UUID companyId;
  private int lineNo;
  private UUID definitionId;

  @Enumerated(EnumType.STRING)
  private FixedCostScope scope;

  private UUID vehicleId;
  private UUID driverId;
  private String kind;
  private String label;
  private String period;
  private BigDecimal originalAmount;
  private String originalCurrency;
  private BigDecimal amount;
  private String currency;
  private Integer days;

  protected VehicleTourFixedShare() {}

  public VehicleTourFixedShare(VehicleTour tour, int lineNo, TourSheetService.RawShare share) {
    this.id = UUID.randomUUID();
    this.tourId = tour.getId();
    this.companyId = tour.getCompanyId();
    this.lineNo = lineNo;
    this.definitionId = share.definitionId();
    this.scope = share.scope();
    this.vehicleId = share.vehicleId();
    this.driverId = share.driverId();
    this.kind = share.kind();
    this.label = share.label();
    this.period = share.period();
    this.originalAmount = share.originalAmount();
    this.originalCurrency = share.originalCurrency();
    this.amount = share.amount();
    this.currency = tour.getDisplayCurrency();
    this.days = share.days();
  }

  /** Anlık görüntü satırının hesap kaydı. */
  public TourSheetService.RawShare toRaw() {
    return new TourSheetService.RawShare(
        definitionId,
        scope,
        vehicleId,
        driverId,
        kind,
        label,
        period,
        originalAmount,
        originalCurrency,
        amount,
        days);
  }

  public UUID getTourId() {
    return tourId;
  }

  public int getLineNo() {
    return lineNo;
  }

  public String getCurrency() {
    return currency;
  }
}
