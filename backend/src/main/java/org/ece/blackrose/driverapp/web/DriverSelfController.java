package org.ece.blackrose.driverapp.web;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.web.PageResponse;
import org.ece.blackrose.driverapp.service.DriverSelfService;
import org.ece.blackrose.driverapp.web.DriverSelfDtos.DriverOwnAsset;
import org.ece.blackrose.driverapp.web.DriverSelfDtos.DriverSelfResponse;
import org.ece.blackrose.driverapp.web.DriverSelfDtos.DriverTripDetailResponse;
import org.ece.blackrose.driverapp.web.DriverSelfDtos.DriverTripListItem;
import org.ece.blackrose.driverapp.web.DriverSelfDtos.TripScope;
import org.ece.blackrose.fleet.service.DriverEarningsService;
import org.ece.blackrose.fleet.web.DriverEarningsDtos.DriverEarningsResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sürücü "Hesabım" uçları (P4b-B2b; hepsi DRIVER_APP, kimlik parametresi yok). Bağsız kullanıcı 403
 * {@code DRIVER_NOT_LINKED}, başkasının seferi 404 {@code TRIP_NOT_FOUND}.
 */
@RestController
public class DriverSelfController {

  private static final String DRIVER = "hasAuthority('DRIVER_APP')";

  private final DriverSelfService self;
  private final DriverEarningsService earnings;

  public DriverSelfController(DriverSelfService self, DriverEarningsService earnings) {
    this.self = self;
    this.earnings = earnings;
  }

  /** Kendi profili: kimlik maskeli, adres yalnız bayrak; kendi belgeleri tür + bitiş. */
  @GetMapping("/api/v1/driver/me")
  @PreAuthorize(DRIVER)
  DriverSelfResponse me() {
    return self.me();
  }

  /** Gelecek (QUOTED dahil, "kesinleşmedi") ya da geçmiş seferler; iptal edilenler hariç. */
  @GetMapping("/api/v1/driver/trips/list")
  @PreAuthorize(DRIVER)
  PageResponse<DriverTripListItem> trips(@RequestParam TripScope scope, Pageable pageable) {
    return PageResponse.from(self.trips(scope, pageable), row -> row);
  }

  /** "Kazançlarım" (P8-B4): kendi maaş, harcırah, prim, ödeme ve açık avans özeti; son 3 ay. */
  @GetMapping("/api/v1/driver/earnings")
  @PreAuthorize(DRIVER)
  DriverEarningsResponse earnings(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    return earnings.forSelf(from, to);
  }

  /** "Zimmetim" (P8-B4): kendi demirbaş zimmetleri; açıklar önce. */
  @GetMapping("/api/v1/driver/assets")
  @PreAuthorize(DRIVER)
  List<DriverOwnAsset> assets() {
    return self.assets();
  }

  /** Sefer ayrıntısı ve duraklar (koordinatlı); fiyat ve cari yok. */
  @GetMapping("/api/v1/driver/trips/{id}/detail")
  @PreAuthorize(DRIVER)
  DriverTripDetailResponse trip(@PathVariable UUID id) {
    return self.trip(id);
  }
}
