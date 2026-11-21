package org.ece.blackrose.shipment.web;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.web.PageResponse;
import org.ece.blackrose.shipment.service.LocationPointService;
import org.ece.blackrose.shipment.web.LocationPointDtos.LocationPointFacet;
import org.ece.blackrose.shipment.web.LocationPointDtos.LocationPointResponse;
import org.ece.blackrose.shipment.web.LocationPointDtos.SaveLocationPointRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.FacetValue;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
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

/**
 * Yükleme/teslim noktası kartı (DA-1 1.18, P4-B2a). Okuma {@code SHIPMENT_VIEW}, yazma {@code
 * SHIPMENT_DISPATCH}; iş yeri kapsamı serviste (boş iş yeri = tüm iş yerleri).
 */
@RestController
@RequestMapping("/api/v1/shipment/location-points")
public class LocationPointController {

  private static final String VIEW = "hasAuthority('SHIPMENT_VIEW')";
  private static final String DISPATCH = "hasAuthority('SHIPMENT_DISPATCH')";

  private final LocationPointService points;

  public LocationPointController(LocationPointService points) {
    this.points = points;
  }

  /**
   * Sayfalı liste. Çoklu değerli süzgeçler aynı adla tekrarlanır ({@code ?city=a&city=b}); arama
   * ad, adres, il/ilçe, irtibat ve cari adında. Sıralama: name, city, updatedAt.
   */
  @GetMapping
  @PreAuthorize(VIEW)
  PageResponse<LocationPointResponse> list(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) List<String> city,
      @RequestParam(required = false) List<UUID> accountId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) Boolean active,
      Pageable pageable) {
    return PageResponse.from(
        points.list(
            new LocationPointService.Filter(search, city, accountId, branchId, active), pageable),
        point -> point);
  }

  /**
   * Süzgeç alanları (city, account, branch) değer + adet; adet alanın kendi süzgeci hariç sayılır.
   * {@code facet} verilirse yalnız o alan, {@code q} etikette aranır; alan başına en çok 50 değer.
   */
  @GetMapping("/facets")
  @PreAuthorize(VIEW)
  List<LocationPointFacet> facets(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) List<String> city,
      @RequestParam(required = false) List<UUID> accountId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) Boolean active,
      @RequestParam(required = false) String facet,
      @RequestParam(required = false) String q) {
    return points
        .facets(
            new LocationPointService.Filter(search, city, accountId, branchId, active), facet, q)
        .stream()
        .map(
            f ->
                new LocationPointFacet(
                    f.field(),
                    f.values().stream()
                        .map(v -> new FacetValue(v.value(), v.label(), v.count()))
                        .toList(),
                    f.truncated()))
        .toList();
  }

  @GetMapping("/{id}")
  @PreAuthorize(VIEW)
  LocationPointResponse get(@PathVariable UUID id) {
    return points.get(id);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(DISPATCH)
  LocationPointResponse create(@Valid @RequestBody SaveLocationPointRequest request) {
    return points.create(request);
  }

  @PutMapping("/{id}")
  @PreAuthorize(DISPATCH)
  LocationPointResponse update(
      @PathVariable UUID id, @Valid @RequestBody SaveLocationPointRequest request) {
    return points.update(id, request);
  }

  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(DISPATCH)
  void delete(@PathVariable UUID id) {
    points.delete(id);
  }
}
