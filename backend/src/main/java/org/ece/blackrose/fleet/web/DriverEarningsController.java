package org.ece.blackrose.fleet.web;

import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.fleet.service.DriverEarningsService;
import org.ece.blackrose.fleet.web.DriverEarningsDtos.DriverEarningsResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Sürücü özet kartı, ofis ucu (P8-B4). Maaş alanları ayrıca PAYROLL_VIEW ister (yoksa null). */
@RestController
@RequestMapping("/api/v1/fleet")
public class DriverEarningsController {

  private static final String VIEW = "hasAuthority('FLEET_VIEW')";

  private final DriverEarningsService earnings;

  public DriverEarningsController(DriverEarningsService earnings) {
    this.earnings = earnings;
  }

  /** Dönem boşsa son 3 ay; para birimi başına toplam satırı. */
  @GetMapping("/drivers/{id}/summary")
  @PreAuthorize(VIEW)
  DriverEarningsResponse summary(
      @PathVariable UUID id,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    return earnings.forOffice(id, from, to);
  }
}
