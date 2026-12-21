package org.ece.blackrose.fleet.expenseitem;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpenseKind;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Tanımlı araç masraf kalemleri ("Zimmetli ürün" bayrağıyla). */
@RestController
@RequestMapping("/api/v1/fleet/expense-items")
public class FleetExpenseItemController {

  private static final String VIEW = "hasAuthority('FLEET_VIEW')";
  private static final String EDIT = "hasAuthority('FLEET_EDIT')";

  private final FleetExpenseItemRepository items;

  public FleetExpenseItemController(FleetExpenseItemRepository items) {
    this.items = items;
  }

  public record SaveFleetExpenseItemRequest(
      @NotBlank @Size(max = 120) String name,
      ExpenseKind expenseKind,
      boolean assetTracked,
      @Size(max = 80) String assetCategory,
      Boolean active) {}

  public record FleetExpenseItemResponse(
      UUID id,
      String name,
      ExpenseKind expenseKind,
      boolean assetTracked,
      String assetCategory,
      boolean active) {

    static FleetExpenseItemResponse from(FleetExpenseItem item) {
      return new FleetExpenseItemResponse(
          item.getId(),
          item.getName(),
          item.getExpenseKind(),
          item.isAssetTracked(),
          item.getAssetCategory(),
          item.isActive());
    }
  }

  @GetMapping
  @PreAuthorize(VIEW)
  @Transactional(readOnly = true)
  public List<FleetExpenseItemResponse> list(
      @RequestParam(defaultValue = "false") boolean activeOnly) {
    List<FleetExpenseItem> rows =
        activeOnly ? items.findByActiveTrueOrderByNameAsc() : items.findAllByOrderByNameAsc();
    return rows.stream().map(FleetExpenseItemResponse::from).toList();
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  @Transactional
  public FleetExpenseItemResponse create(@Valid @RequestBody SaveFleetExpenseItemRequest request) {
    String clean = request.name().trim();
    if (items.existsByNameIgnoreCase(clean)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "EXPENSE_ITEM_DUPLICATE",
          "Bu adda bir masraf kalemi zaten tanımlı.");
    }
    ExpenseKind kind =
        request.expenseKind() != null
            ? request.expenseKind()
            : (request.assetTracked() ? ExpenseKind.EQUIPMENT : ExpenseKind.OTHER);
    FleetExpenseItem saved =
        items.save(
            new FleetExpenseItem(clean, kind, request.assetTracked(), request.assetCategory()));
    return FleetExpenseItemResponse.from(saved);
  }

  @PutMapping("/{id}")
  @PreAuthorize(EDIT)
  @Transactional
  public FleetExpenseItemResponse update(
      @PathVariable UUID id, @Valid @RequestBody SaveFleetExpenseItemRequest request) {
    FleetExpenseItem item =
        items
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "EXPENSE_ITEM_NOT_FOUND",
                        "Masraf kalemi bulunamadı."));
    String clean = request.name().trim();
    if (items.existsByNameIgnoreCaseAndIdNot(clean, id)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "EXPENSE_ITEM_DUPLICATE",
          "Bu adda bir masraf kalemi zaten tanımlı.");
    }
    ExpenseKind kind =
        request.expenseKind() != null
            ? request.expenseKind()
            : (request.assetTracked() ? ExpenseKind.EQUIPMENT : item.getExpenseKind());
    item.apply(
        clean,
        kind,
        request.assetTracked(),
        request.assetCategory(),
        request.active() == null ? item.isActive() : request.active());
    return FleetExpenseItemResponse.from(item);
  }

  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(EDIT)
  @Transactional
  public void delete(@PathVariable UUID id) {
    FleetExpenseItem item =
        items
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "EXPENSE_ITEM_NOT_FOUND",
                        "Masraf kalemi bulunamadı."));
    item.markDeleted();
  }
}
