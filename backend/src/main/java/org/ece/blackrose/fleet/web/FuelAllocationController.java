package org.ece.blackrose.fleet.web;

import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.fleet.service.FuelAllocationService;
import org.ece.blackrose.fleet.web.FuelAllocationDtos.FuelAllocationResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Depo → sefer yakıt paylaştırması ve araç tüketim özeti (P7-B2). */
@RestController
@RequestMapping("/api/v1/fleet")
public class FuelAllocationController {

  private static final String VIEW = "hasAuthority('FLEET_VIEW')";

  private final FuelAllocationService allocation;

  public FuelAllocationController(FuelAllocationService allocation) {
    this.allocation = allocation;
  }

  /**
   * Dönem içinde kapanan depolar ve sefer payları; tarih boşsa son 12 ay. Tutarlar mali görme izni
   * yoksa null.
   */
  @GetMapping("/vehicles/{id}/fuel-allocation")
  @PreAuthorize(VIEW)
  FuelAllocationResponse fuelAllocation(
      @PathVariable UUID id,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    return allocation.vehicleAllocation(id, from, to);
  }
}
