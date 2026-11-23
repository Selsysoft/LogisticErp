package org.ece.blackrose.fleet.asset;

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
import org.ece.blackrose.fleet.asset.AssetTypes.AssetStatus;
import org.hibernate.annotations.SQLRestriction;

/**
 * Demirbaş kartı (P7-B7, 8.1). Seri numaralı tek kalem ya da adetli stok; {@code quantity} elde ve
 * zimmette olan toplam stoktur, kayıp/hurda kapanışında düşer. Eldeki adet saklanmaz, etkin
 * zimmetlerden türetilir. Değer yalnız bilgidir (finans yazımı yok).
 */
@Entity
@Table(name = "fleet_asset")
@SQLRestriction("deleted = false")
public class FleetAsset extends AuditableEntity {

  @Id private UUID id;
  private UUID companyId;
  private UUID branchId;
  private String code;
  private String name;
  private String category;
  private String serialNo;
  private int quantity;

  @Column(name = "value_amount")
  private BigDecimal valueAmount;

  private String currency;
  private LocalDate endDate;
  private String notes;

  @Enumerated(EnumType.STRING)
  private AssetStatus status = AssetStatus.ACTIVE;

  protected FleetAsset() {}

  /** Kartın düzenlenebilir alanları (şirket iş yerinden türer). */
  @Schema(name = "FleetAssetDetails")
  public record Details(
      String code,
      String name,
      String category,
      String serialNo,
      int quantity,
      Money value,
      LocalDate endDate,
      String notes) {}

  public FleetAsset(UUID companyId, UUID branchId, Details details) {
    this.id = UUID.randomUUID();
    this.companyId = companyId;
    this.branchId = branchId;
    apply(details);
  }

  /** Alanları değiştirir; iş yeri/şirket ayrıca ({@link #moveTo}). */
  public void apply(Details details) {
    this.code = details.code();
    this.name = details.name();
    this.category = details.category();
    this.serialNo = details.serialNo();
    this.quantity = details.quantity();
    this.valueAmount = details.value() == null ? null : details.value().amount();
    this.currency = details.value() == null ? null : details.value().currency();
    this.endDate = details.endDate();
    this.notes = details.notes();
  }

  public void moveTo(UUID companyId, UUID branchId) {
    this.companyId = companyId;
    this.branchId = branchId;
  }

  /** Kayıp/hurda: zimmetin adedi stoktan düşer. */
  public void writeOff(int amount) {
    this.quantity = Math.max(0, quantity - amount);
  }

  public void deactivate() {
    this.status = AssetStatus.PASSIVE;
  }

  public boolean isActive() {
    return status == AssetStatus.ACTIVE;
  }

  public boolean isSerial() {
    return serialNo != null;
  }

  public Money getValue() {
    return valueAmount == null ? null : new Money(valueAmount, currency);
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

  public String getCode() {
    return code;
  }

  public String getName() {
    return name;
  }

  public String getCategory() {
    return category;
  }

  public String getSerialNo() {
    return serialNo;
  }

  public int getQuantity() {
    return quantity;
  }

  public LocalDate getEndDate() {
    return endDate;
  }

  public String getNotes() {
    return notes;
  }

  public AssetStatus getStatus() {
    return status;
  }
}
