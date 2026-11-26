package org.ece.blackrose.personnel.perdiem;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.personnel.perdiem.PerDiemDtos.ApproveRequest;
import org.ece.blackrose.personnel.perdiem.PerDiemDtos.PayRequest;
import org.ece.blackrose.personnel.perdiem.PerDiemDtos.PerDiemResponse;
import org.ece.blackrose.personnel.perdiem.PerDiemDtos.ReverseRequest;
import org.ece.blackrose.personnel.perdiem.PerDiemDtos.ShipmentPerDiemResponse;
import org.ece.blackrose.personnel.perdiem.PerDiemDtos.TariffRequest;
import org.ece.blackrose.personnel.perdiem.PerDiemDtos.TariffResponse;
import org.ece.blackrose.personnel.perdiem.PerDiemTypes.PerDiemStatus;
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
 * Harcırah (P8-B3): tarife, sefer önerisi, onay, ödeme ve ters kayıt. Okuma PAYROLL_VIEW, yazma
 * PAYROLL_MANAGE (maaş izni; sürücü carisi personel carisidir).
 */
@RestController
@RequestMapping("/api/v1")
public class PerDiemController {

  private static final String VIEW = "hasAuthority('PAYROLL_VIEW')";
  private static final String MANAGE = "hasAuthority('PAYROLL_MANAGE')";

  private final PerDiemTariffService tariffs;
  private final PerDiemService perDiems;

  public PerDiemController(PerDiemTariffService tariffs, PerDiemService perDiems) {
    this.tariffs = tariffs;
    this.perDiems = perDiems;
  }

  // --- tarife

  @GetMapping("/personnel/per-diem-tariffs")
  @PreAuthorize(VIEW)
  List<TariffResponse> tariffs() {
    return tariffs.list();
  }

  @PostMapping("/personnel/per-diem-tariffs")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(MANAGE)
  TariffResponse createTariff(@Valid @RequestBody TariffRequest request) {
    return tariffs.create(request);
  }

  @PutMapping("/personnel/per-diem-tariffs/{id}")
  @PreAuthorize(MANAGE)
  TariffResponse updateTariff(@PathVariable UUID id, @Valid @RequestBody TariffRequest request) {
    return tariffs.update(id, request);
  }

  @DeleteMapping("/personnel/per-diem-tariffs/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(MANAGE)
  void deleteTariff(@PathVariable UUID id) {
    tariffs.delete(id);
  }

  // --- sefer önerisi ve onay

  /** Sürücü başına öneri; {@code delivered} false ise onay 409. */
  @GetMapping("/shipment/shipments/{id}/per-diem")
  @PreAuthorize(VIEW)
  ShipmentPerDiemResponse suggestion(@PathVariable UUID id) {
    return perDiems.suggestion(id);
  }

  /** Düzeltilmiş (ya da önerilen) tutarla onay: sürücü carisine dövizli ALACAK. */
  @PostMapping("/shipment/shipments/{id}/per-diem/approve")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(MANAGE)
  PerDiemResponse approve(@PathVariable UUID id, @Valid @RequestBody ApproveRequest request) {
    return perDiems.approve(id, request);
  }

  // --- hak edişler

  @GetMapping("/personnel/per-diems")
  @PreAuthorize(VIEW)
  List<PerDiemResponse> list(
      @RequestParam(required = false) PerDiemStatus status,
      @RequestParam(required = false) UUID driverId,
      @RequestParam(required = false) UUID shipmentId) {
    return perDiems.list(status, driverId, shipmentId);
  }

  /** Ödeme (SettlementService, çapraz kur); sefer avansı mahsubu eşleşme kaydıdır. */
  @PostMapping("/personnel/per-diems/{id}/pay")
  @PreAuthorize(MANAGE)
  PerDiemResponse pay(@PathVariable UUID id, @Valid @RequestBody PayRequest request) {
    return perDiems.pay(id, request);
  }

  /** "Ödemeyi geri al": settlement'lı ödemede onun ters kaydı; yalnız mahsupta mahsup serbest. */
  @PostMapping("/personnel/per-diems/{id}/unpay")
  @PreAuthorize(MANAGE)
  PerDiemResponse unpay(@PathVariable UUID id, @Valid @RequestBody ReverseRequest request) {
    return perDiems.unpay(id, request);
  }

  /** Onaylı (ödenmemiş) hak edişin ters kaydı. */
  @PostMapping("/personnel/per-diems/{id}/reverse")
  @PreAuthorize(MANAGE)
  PerDiemResponse reverse(@PathVariable UUID id, @Valid @RequestBody ReverseRequest request) {
    return perDiems.reverse(id, request);
  }
}
