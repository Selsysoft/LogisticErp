package org.ece.blackrose.fleet.expenseitem;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.ece.blackrose.common.audit.AuditableEntity;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpenseKind;
import org.hibernate.annotations.SQLRestriction;

/**
 * Tanımlı araç masraf kalemi. {@code assetTracked = true} ("Zimmetli ürün") ise bu kalemle girilen
 * masraf aynı işlemde araca demirbaş/zimmet olarak aktarılır.
 */
@Entity
@Table(name = "fleet_expense_item")
@SQLRestriction("deleted = false")
public class FleetExpenseItem extends AuditableEntity {

  @Id private UUID id;
  private String name;

  @Enumerated(EnumType.STRING)
  private ExpenseKind expenseKind = ExpenseKind.EQUIPMENT;

  private boolean assetTracked;
  private String assetCategory;
  private boolean active = true;

  protected FleetExpenseItem() {}

  public FleetExpenseItem(
      String name, ExpenseKind expenseKind, boolean assetTracked, String assetCategory) {
    this.id = UUID.randomUUID();
    apply(name, expenseKind, assetTracked, assetCategory, true);
  }

  public void apply(
      String name,
      ExpenseKind expenseKind,
      boolean assetTracked,
      String assetCategory,
      boolean active) {
    this.name = name.trim();
    this.expenseKind = expenseKind == null ? ExpenseKind.EQUIPMENT : expenseKind;
    this.assetTracked = assetTracked;
    this.assetCategory =
        assetCategory == null || assetCategory.isBlank() ? null : assetCategory.trim();
    this.active = active;
  }

  public UUID getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public ExpenseKind getExpenseKind() {
    return expenseKind;
  }

  public boolean isAssetTracked() {
    return assetTracked;
  }

  public String getAssetCategory() {
    return assetCategory;
  }

  public boolean isActive() {
    return active;
  }
}
