package org.ece.blackrose.costshare.web;

import jakarta.validation.Valid;
import java.util.UUID;
import org.ece.blackrose.costshare.domain.CostShareTypes.SourceType;
import org.ece.blackrose.costshare.service.CostShareService;
import org.ece.blackrose.costshare.web.CostShareDtos.CancelShareInvoiceRequest;
import org.ece.blackrose.costshare.web.CostShareDtos.CostShareResponse;
import org.ece.blackrose.costshare.web.CostShareDtos.CostShareSetResponse;
import org.ece.blackrose.costshare.web.CostShareDtos.InvoiceShareRequest;
import org.ece.blackrose.costshare.web.CostShareDtos.SaveCostSharesRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Masraf paylaştırma (P4b-B4). Uç izni kaynak modüllerinden birini ister; kaynağa özgü izin (araç
 * masrafı FLEET, sefer/sürücü masrafı SHIPMENT_DISPATCH, 12.8 masrafı FINANCE) ve iş yeri kapsamı
 * serviste denetlenir.
 */
@RestController
@RequestMapping("/api/v1/costs/shares")
public class CostShareController {

  private static final String VIEW =
      "hasAnyAuthority('FLEET_VIEW', 'SHIPMENT_VIEW', 'FINANCE_VIEW')";
  private static final String EDIT =
      "hasAnyAuthority('FLEET_EDIT', 'SHIPMENT_DISPATCH', 'FINANCE_MANAGE')";

  private final CostShareService service;

  public CostShareController(CostShareService service) {
    this.service = service;
  }

  /** Masrafın geçerli payları (sefere bağlı araç masrafında kaynak masrafın kendisidir). */
  @GetMapping
  @PreAuthorize(VIEW)
  CostShareSetResponse get(@RequestParam SourceType sourceType, @RequestParam UUID sourceId) {
    return service.get(sourceType, sourceId);
  }

  /** Tam pay takımını kaydeder; Σ pay ≠ masraf 422 {@code SHARES_SUM_MISMATCH}. */
  @PutMapping
  @PreAuthorize(EDIT)
  CostShareSetResponse save(@Valid @RequestBody SaveCostSharesRequest request) {
    return service.save(request);
  }

  /** Sefersiz müşteri payına yansıtma faturası. */
  @PostMapping("/{id}/invoice")
  @PreAuthorize(EDIT)
  CostShareResponse invoice(
      @PathVariable UUID id, @Valid @RequestBody InvoiceShareRequest request) {
    return service.invoice(id, request);
  }

  /** Müşteri payının yansıtma faturasını ters kayıtla iptal eder. */
  @PostMapping("/{id}/invoice/cancel")
  @PreAuthorize(EDIT)
  CostShareResponse cancelInvoice(
      @PathVariable UUID id, @Valid @RequestBody CancelShareInvoiceRequest request) {
    return service.cancelInvoice(id, request);
  }
}
