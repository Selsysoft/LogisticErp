package org.ece.blackrose.shipment.domain;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StopKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StopStatus;
import org.hibernate.annotations.SQLRestriction;

/**
 * Sefer durağı (DA-1 1.17): sıra, yükleme/teslim tipi, gönderen/alıcı cari, yer bilgisi (nokta
 * kartından kopya ya da elle), planlanan zaman, durum ve durakta alınan/teslim edilen yük
 * kalemleri. Etaptan bağımsızdır. Doğrulama ve durum kuralları servistedir.
 */
@Entity
@Table(name = "shipment_stop")
@SQLRestriction("deleted = false")
public class ShipmentStop extends AuditableEntity {

  /** Durağın yer ve iletişim bilgisi (nokta kartından ya da istekten çözülmüş). */
  @Schema(name = "ShipmentStopPlace")
  public record Place(
      UUID locationPointId,
      UUID accountId,
      String name,
      String address,
      String city,
      String district,
      BigDecimal latitude,
      BigDecimal longitude,
      String contactName,
      String contactPhone) {}

  @Id private UUID id;
  private UUID shipmentId;
  private int sequenceNo;

  @Enumerated(EnumType.STRING)
  private StopKind kind;

  @Enumerated(EnumType.STRING)
  private StopStatus status;

  private UUID locationPointId;
  private UUID accountId;
  private String name;
  private String address;
  private String city;
  private String district;
  private BigDecimal latitude;
  private BigDecimal longitude;
  private String contactName;
  private String contactPhone;
  private Instant plannedAt;
  private Instant arrivedAt;
  private Instant completedAt;
  private String notes;

  /** Durakta müşteriye yazılacak masraf (P9-B2); seferin para biriminde, faturada ayrı kalem. */
  private BigDecimal chargeAmount;

  private String chargeCurrency;
  private String chargeDescription;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "shipment_stop_cargo", joinColumns = @JoinColumn(name = "stop_id"))
  @Column(name = "cargo_id")
  private Set<UUID> cargoIds = new LinkedHashSet<>();

  protected ShipmentStop() {}

  public ShipmentStop(UUID shipmentId, int sequenceNo) {
    this.id = UUID.randomUUID();
    this.shipmentId = shipmentId;
    this.sequenceNo = sequenceNo;
    this.status = StopStatus.PENDING;
  }

  public void apply(
      StopKind kind, Place place, Instant plannedAt, String notes, Collection<UUID> cargo) {
    this.kind = kind;
    this.locationPointId = place.locationPointId();
    this.accountId = place.accountId();
    this.name = place.name();
    this.address = place.address();
    this.city = place.city();
    this.district = place.district();
    this.latitude = place.latitude();
    this.longitude = place.longitude();
    this.contactName = place.contactName();
    this.contactPhone = place.contactPhone();
    this.plannedAt = plannedAt;
    this.notes = notes;
    this.cargoIds.clear();
    if (cargo != null) {
      this.cargoIds.addAll(cargo);
    }
  }

  /** Durak masrafı; tutar boşsa masraf (para birimi ve açıklama dahil) temizlenir. */
  public void changeCharge(Money charge, String description) {
    this.chargeAmount = charge == null ? null : charge.amount();
    this.chargeCurrency = charge == null ? null : charge.currency();
    this.chargeDescription = charge == null ? null : description;
  }

  /** Durak masrafı; yoksa boş. */
  public Money getCharge() {
    return chargeAmount == null ? null : new Money(chargeAmount, chargeCurrency);
  }

  public String getChargeDescription() {
    return chargeDescription;
  }

  public void moveTo(int sequenceNo) {
    this.sequenceNo = sequenceNo;
  }

  /** Şoförün varış adımını geri alması: ulaşıldı → bekliyor (sofor.md SFR-012). */
  public void revertArrival() {
    this.status = StopStatus.PENDING;
    this.arrivedAt = null;
  }

  /** Durum ve ilgili zaman damgası; geçiş kuralı serviste. */
  public void changeStatus(StopStatus status, Instant at) {
    this.status = status;
    if (status == StopStatus.ARRIVED) {
      this.arrivedAt = at;
    } else if (status == StopStatus.COMPLETED) {
      if (this.arrivedAt == null) {
        this.arrivedAt = at;
      }
      this.completedAt = at;
    }
  }

  public UUID getId() {
    return id;
  }

  public UUID getShipmentId() {
    return shipmentId;
  }

  public int getSequenceNo() {
    return sequenceNo;
  }

  public StopKind getKind() {
    return kind;
  }

  public StopStatus getStatus() {
    return status;
  }

  public UUID getLocationPointId() {
    return locationPointId;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public String getName() {
    return name;
  }

  public String getAddress() {
    return address;
  }

  public String getCity() {
    return city;
  }

  public String getDistrict() {
    return district;
  }

  public BigDecimal getLatitude() {
    return latitude;
  }

  public BigDecimal getLongitude() {
    return longitude;
  }

  public String getContactName() {
    return contactName;
  }

  public String getContactPhone() {
    return contactPhone;
  }

  public Instant getPlannedAt() {
    return plannedAt;
  }

  public Instant getArrivedAt() {
    return arrivedAt;
  }

  public Instant getCompletedAt() {
    return completedAt;
  }

  public String getNotes() {
    return notes;
  }

  public Set<UUID> getCargoIds() {
    return Set.copyOf(cargoIds);
  }
}
