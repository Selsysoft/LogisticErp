package org.ece.blackrose.shipment.web;

import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.web.PageResponse;
import org.ece.blackrose.shipment.service.RebillService;
import org.ece.blackrose.shipment.web.ShipmentDtos.FacetValue;
import org.ece.blackrose.shipment.web.ShipmentDtos.RebillCostResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.RebillFacet;
import org.ece.blackrose.shipment.web.ShipmentDtos.RebillSummary;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * "Müşteriden tahsil edilecekler" (DA-1 1.40, P4-B2b): faturalanmamış müşteriye yansıtılacak
 * giderler. Okuma {@code SHIPMENT_VIEW} (sefer giderleri gibi); iş yeri kapsamı serviste.
 */
@RestController
@RequestMapping("/api/v1/shipment/rebill-costs")
public class RebillController {

  private static final String VIEW = "hasAuthority('SHIPMENT_VIEW')";

  private final RebillService rebills;

  public RebillController(RebillService rebills) {
    this.rebills = rebills;
  }

  /**
   * Sayfalı liste. Çoklu değerli süzgeçler aynı adla tekrarlanır; arama müşteri adı, sefer no,
   * açıklama ve plakada. Sıralama: paidOn (varsayılan, en eski önce), pendingDays, amount, account,
   * shipment.
   */
  @GetMapping
  @PreAuthorize(VIEW)
  PageResponse<RebillCostResponse> list(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) List<UUID> accountId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) List<UUID> vehicleId,
      @RequestParam(required = false) UUID shipmentId,
      Pageable pageable) {
    return PageResponse.from(
        rebills.list(
            new RebillService.Filter(search, accountId, branchId, vehicleId, shipmentId), pageable),
        item -> item);
  }

  /**
   * Süzgeç alanları (account, branch, vehicle) değer + adet; adet alanın kendi süzgeci hariç
   * sayılır. {@code facet} verilirse yalnız o alan, {@code q} etikette aranır; en çok 50 değer.
   */
  @GetMapping("/facets")
  @PreAuthorize(VIEW)
  List<RebillFacet> facets(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) List<UUID> accountId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) List<UUID> vehicleId,
      @RequestParam(required = false) UUID shipmentId,
      @RequestParam(required = false) String facet,
      @RequestParam(required = false) String q) {
    return rebills
        .facets(
            new RebillService.Filter(search, accountId, branchId, vehicleId, shipmentId), facet, q)
        .stream()
        .map(
            f ->
                new RebillFacet(
                    f.field(),
                    f.values().stream()
                        .map(v -> new FacetValue(v.value(), v.label(), v.count()))
                        .toList(),
                    f.truncated()))
        .toList();
  }

  /** Uyarı özeti (sefer kapanışı, araç kartı): sayı, para birimi başına tutar, TL toplamı. */
  @GetMapping("/summary")
  @PreAuthorize(VIEW)
  RebillSummary summary(
      @RequestParam(required = false) UUID shipmentId,
      @RequestParam(required = false) UUID vehicleId) {
    return rebills.summary(shipmentId, vehicleId);
  }
}
