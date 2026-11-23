package org.ece.blackrose.fleet.maintenance;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.hibernate.annotations.SQLRestriction;

/**
 * Lastik kaydı (P7-B5). Alımı araç masrafı olarak kalır ({@code vehicleExpenseId} isteğe bağlı
 * bağlantıdır); km saklanmaz, takma–sökmeden hesaplanır.
 */
@Entity
@Table(name = "tyre")
@SQLRestriction("deleted = false")
public class Tyre extends AuditableEntity {

  /** Lastiğin kendi alanları. */
  @Schema(name = "TyreDetails")
  public record Details(
      UUID branchId,
      String brand,
      String size,
      String serialNo,
      int quantity,
      LocalDate purchasedOn,
      UUID vehicleExpenseId,
      String note) {}

  @Id private UUID id;
  private UUID branchId;
  private String brand;
  private String size;
  private String serialNo;
  private int quantity;
  private LocalDate purchasedOn;
  private UUID vehicleExpenseId;
  private String note;

  protected Tyre() {}

  public Tyre(Details details) {
    this.id = UUID.randomUUID();
    this.branchId = details.branchId();
    this.brand = details.brand();
    this.size = details.size();
    this.serialNo = details.serialNo();
    this.quantity = details.quantity();
    this.purchasedOn = details.purchasedOn();
    this.vehicleExpenseId = details.vehicleExpenseId();
    this.note = details.note();
  }

  public UUID getId() {
    return id;
  }

  public UUID getBranchId() {
    return branchId;
  }

  public String getBrand() {
    return brand;
  }

  public String getSize() {
    return size;
  }

  public String getSerialNo() {
    return serialNo;
  }

  public int getQuantity() {
    return quantity;
  }

  public LocalDate getPurchasedOn() {
    return purchasedOn;
  }

  public UUID getVehicleExpenseId() {
    return vehicleExpenseId;
  }

  public String getNote() {
    return note;
  }
}
