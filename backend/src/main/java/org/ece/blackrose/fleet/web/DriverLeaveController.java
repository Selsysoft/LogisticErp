package org.ece.blackrose.fleet.web;

import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.web.PageResponse;
import org.ece.blackrose.fleet.domain.DriverLeaveTypes.LeaveStatus;
import org.ece.blackrose.fleet.domain.DriverLeaveTypes.LeaveType;
import org.ece.blackrose.fleet.service.DriverLeaveRequestService;
import org.ece.blackrose.fleet.service.DriverLeaveRequestService.Filter;
import org.ece.blackrose.fleet.web.DriverLeaveDtos.LeaveFacet;
import org.ece.blackrose.fleet.web.DriverLeaveDtos.LeaveRejectRequest;
import org.ece.blackrose.fleet.web.DriverLeaveDtos.LeaveRequestResponse;
import org.ece.blackrose.fleet.web.DriverLeaveDtos.MyLeaveCreateRequest;
import org.ece.blackrose.fleet.web.DriverLeaveDtos.MyLeaveRequestResponse;
import org.ece.blackrose.fleet.web.DriverLeaveDtos.OfficeLeaveCreateRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sürücü izin talebi uçları (P4b-B2b). Sürücü uçları ({@code /driver/**}) oturumdaki sürücüye
 * kilitlidir, kimlik parametresi almaz. Ofis: okuma FLEET_VIEW, kayıt ve karar FLEET_EDIT; iş yeri
 * kapsamı {@code BranchScopeService}.
 */
@RestController
public class DriverLeaveController {

  private static final String DRIVER = "hasAuthority('DRIVER_APP')";
  private static final String VIEW = "hasAuthority('FLEET_VIEW')";
  private static final String EDIT = "hasAuthority('FLEET_EDIT')";

  private static final String DRIVER_BASE = "/api/v1/driver";
  private static final String FLEET_BASE = "/api/v1/fleet";

  private final DriverLeaveRequestService leaves;

  public DriverLeaveController(DriverLeaveRequestService leaves) {
    this.leaves = leaves;
  }

  // --- sürücü

  @GetMapping(DRIVER_BASE + "/leave-requests")
  @PreAuthorize(DRIVER)
  List<MyLeaveRequestResponse> myRequests() {
    return leaves.myRequests();
  }

  /** Kanal sunucuda DRIVER_WEB; aynı {@code clientId} ilk talebi döner. */
  @PostMapping(DRIVER_BASE + "/leave-requests")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(DRIVER)
  MyLeaveRequestResponse submit(@Valid @RequestBody MyLeaveCreateRequest request) {
    return leaves.submitMine(request);
  }

  /** Bekleyen talep ya da başlamamış onaylı izin iptal edilir; aksi 409 LEAVE_STATUS_INVALID. */
  @PostMapping(DRIVER_BASE + "/leave-requests/{id}/cancel")
  @PreAuthorize(DRIVER)
  MyLeaveRequestResponse cancelMine(@PathVariable UUID id) {
    return leaves.cancelMine(id);
  }

  // --- ofis

  /** Süzgeç: arama, durum, sürücü, iş yeri, tür, tarih (izin aralığıyla kesişim, ikisi dahil). */
  @GetMapping(FLEET_BASE + "/leave-requests")
  @PreAuthorize(VIEW)
  PageResponse<LeaveRequestResponse> list(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) List<LeaveStatus> status,
      @RequestParam(required = false) List<UUID> driverId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) List<LeaveType> leaveType,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      Pageable pageable) {
    return PageResponse.from(
        leaves.list(new Filter(search, status, driverId, branchId, leaveType, from, to), pageable),
        row -> row);
  }

  /** Süzgeç alanları: status, driver, branch, type; kendi alanı hariç diğer süzgeçlerle sayılır. */
  @GetMapping(FLEET_BASE + "/leave-requests/facets")
  @PreAuthorize(VIEW)
  List<LeaveFacet> facets(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) List<LeaveStatus> status,
      @RequestParam(required = false) List<UUID> driverId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) List<LeaveType> leaveType,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) String facet,
      @RequestParam(required = false) String q) {
    return leaves.facets(
        new Filter(search, status, driverId, branchId, leaveType, from, to), facet, q);
  }

  @GetMapping(FLEET_BASE + "/leave-requests/{id}")
  @PreAuthorize(VIEW)
  LeaveRequestResponse get(@PathVariable UUID id) {
    return leaves.get(id);
  }

  @GetMapping(FLEET_BASE + "/drivers/{id}/leave-requests")
  @PreAuthorize(VIEW)
  List<LeaveRequestResponse> driverRequests(@PathVariable UUID id) {
    return leaves.forDriver(id);
  }

  /** Telefonla (karar 9) ya da ofiste sürücü adına talep; kanal PHONE|OFFICE. */
  @PostMapping(FLEET_BASE + "/drivers/{id}/leave-requests")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  LeaveRequestResponse createForDriver(
      @PathVariable UUID id, @Valid @RequestBody OfficeLeaveCreateRequest request) {
    return leaves.createForDriver(id, request);
  }

  @PostMapping(FLEET_BASE + "/leave-requests/{id}/approve")
  @PreAuthorize(EDIT)
  LeaveRequestResponse approve(@PathVariable UUID id) {
    return leaves.approve(id);
  }

  @PostMapping(FLEET_BASE + "/leave-requests/{id}/reject")
  @PreAuthorize(EDIT)
  LeaveRequestResponse reject(
      @PathVariable UUID id, @Valid @RequestBody LeaveRejectRequest request) {
    return leaves.reject(id, request.reason());
  }
}
