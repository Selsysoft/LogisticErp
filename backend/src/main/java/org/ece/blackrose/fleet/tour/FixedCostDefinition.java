package org.ece.blackrose.fleet.tour;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostKind;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostPeriod;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostScope;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostSource;
import org.hibernate.annotations.SQLRestriction;

/** Sabit gider tanımı (14 §5.6, 07 9.6): araç, sürücü ya da kiracı geneli; yıl/ay/tur tutarı. */
@Entity
@Table(name = "fixed_cost_definition")
@SQLRestriction("deleted = false")
public class FixedCostDefinition extends AuditableEntity {

  @Id private UUID id;

  @Enumerated(EnumType.STRING)
  private FixedCostScope scope;

  private UUID vehicleId;
  private UUID driverId;
  private UUID companyId;

  @Enumerated(EnumType.STRING)
  private FixedCostKind kind;

  private String label;
  private BigDecimal amount;
  private String currency;

  @Enumerated(EnumType.STRING)
  private FixedCostPeriod period;

  private LocalDate validFrom;
  private LocalDate validTo;

  @Enumerated(EnumType.STRING)
  private FixedCostSource source = FixedCostSource.MANUAL;

  private UUID vehiclePolicyId;

  protected FixedCostDefinition() {}

  /** Poliçeden üretilen tanım (DA-20b P1): kaynağı POLICY, poliçeye bağlı. */
  public static FixedCostDefinition fromPolicy(Fields fields, UUID vehiclePolicyId) {
    FixedCostDefinition definition = new FixedCostDefinition(fields);
    definition.source = FixedCostSource.POLICY;
    definition.vehiclePolicyId = vehiclePolicyId;
    return definition;
  }

  /** Poliçe feshi: tanım fesih gününde biter. */
  public void endOn(LocalDate date) {
    this.validTo = date;
  }

  public boolean fromPolicy() {
    return source == FixedCostSource.POLICY;
  }

  public FixedCostSource getSource() {
    return source;
  }

  public UUID getVehiclePolicyId() {
    return vehiclePolicyId;
  }

  public FixedCostDefinition(Fields fields) {
    this.id = UUID.randomUUID();
    apply(fields);
  }

  /** Düzenlenebilir alanlar. */
  @Schema(name = "FixedCostDefinitionFields")
  public record Fields(
      FixedCostScope scope,
      UUID vehicleId,
      UUID driverId,
      UUID companyId,
      FixedCostKind kind,
      String label,
      BigDecimal amount,
      String currency,
      FixedCostPeriod period,
      LocalDate validFrom,
      LocalDate validTo) {}

  public final void apply(Fields f) {
    this.scope = f.scope();
    this.vehicleId = f.scope() == FixedCostScope.VEHICLE ? f.vehicleId() : null;
    this.driverId = f.scope() == FixedCostScope.DRIVER ? f.driverId() : null;
    this.companyId = f.companyId();
    this.kind = f.kind();
    this.label = f.label();
    this.amount = f.amount();
    this.currency = f.currency();
    this.period = f.period();
    this.validFrom = f.validFrom();
    this.validTo = f.validTo();
  }

  /** Tanım [from, to] aralığıyla kesişiyor mu. */
  public boolean overlaps(LocalDate from, LocalDate to) {
    return !validFrom.isAfter(to) && (validTo == null || !validTo.isBefore(from));
  }

  public UUID getId() {
    return id;
  }

  public FixedCostScope getScope() {
    return scope;
  }

  public UUID getVehicleId() {
    return vehicleId;
  }

  public UUID getDriverId() {
    return driverId;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public FixedCostKind getKind() {
    return kind;
  }

  public String getLabel() {
    return label;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public String getCurrency() {
    return currency;
  }

  public FixedCostPeriod getPeriod() {
    return period;
  }

  public LocalDate getValidFrom() {
    return validFrom;
  }

  public LocalDate getValidTo() {
    return validTo;
  }
}
