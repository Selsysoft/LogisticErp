package org.ece.blackrose.fleet.web;

import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.web.PageResponse;
import org.ece.blackrose.finance.service.SecondApprovalGuard;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceStatus;
import org.ece.blackrose.fleet.service.DriverAdvanceRequestService;
import org.ece.blackrose.fleet.service.DriverAdvanceRequestService.Filter;
import org.ece.blackrose.fleet.service.DriverPaymentService;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.AdvanceEventResponse;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.AdvanceFacet;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.AdvancePayRequest;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.AdvanceRejectRequest;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.AdvanceRequestResponse;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.AdvanceSettingRequest;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.AdvanceSettingResponse;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.DriverAccountSummaryResponse;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.DriverPaymentRequest;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.DriverPaymentResponse;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.MyAdvanceCreateRequest;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.MyAdvanceEventResponse;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.MyAdvanceRequestResponse;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.OfficeAdvanceCreateRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sürücü avans talebi ve sürücüye ödeme uçları (P4b-B2a). Sürücü uçları ({@code /driver/**})
 * oturumdaki sürücüye kilitlidir, kimlik parametresi almaz. Ofis: filo yetkilisi talebi kaydeder ve
 * finansa iletir; finans onaylar/reddeder; ödeme yetkilisi öder.
 */
@RestController
public class DriverAdvanceController {

  private static final String DRIVER = "hasAuthority('DRIVER_APP')";
  private static final String FLEET_EDIT = "hasAuthority('FLEET_EDIT')";
  private static final String READ =
      "hasAnyAuthority('FLEET_EDIT', 'FINANCE_APPROVE', 'FINANCE_PAYMENT_CREATE')";
  private static final String APPROVE = "hasAuthority('FINANCE_APPROVE')";
  private static final String REJECT = "hasAnyAuthority('FLEET_EDIT', 'FINANCE_APPROVE')";
  private static final String PAY = "hasAuthority('FINANCE_PAYMENT_CREATE')";
  private static final String SETTINGS_VIEW = "hasAnyAuthority('FLEET_VIEW', 'FINANCE_VIEW')";

  private static final String DRIVER_BASE = "/api/v1/driver";
  private static final String FLEET_BASE = "/api/v1/fleet";

  private final DriverAdvanceRequestService advances;
  private final DriverPaymentService payments;
  private final SecondApprovalGuard secondApproval;

  public DriverAdvanceController(
      DriverAdvanceRequestService advances,
      DriverPaymentService payments,
      SecondApprovalGuard secondApproval) {
    this.advances = advances;
    this.payments = payments;
    this.secondApproval = secondApproval;
  }

  // --- sürücü

  @GetMapping(DRIVER_BASE + "/advance-requests")
  @PreAuthorize(DRIVER)
  List<MyAdvanceRequestResponse> myRequests() {
    return advances.myRequests();
  }

  /** Kanal sunucuda DRIVER_WEB; aynı {@code clientId} ilk talebi döner. */
  @PostMapping(DRIVER_BASE + "/advance-requests")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(DRIVER)
  MyAdvanceRequestResponse submit(@Valid @RequestBody MyAdvanceCreateRequest request) {
    return advances.submitMine(request);
  }

  @PostMapping(DRIVER_BASE + "/advance-requests/{id}/cancel")
  @PreAuthorize(DRIVER)
  MyAdvanceRequestResponse cancelMine(@PathVariable UUID id) {
    return advances.cancelMine(id);
  }

  @GetMapping(DRIVER_BASE + "/advance-requests/{id}/events")
  @PreAuthorize(DRIVER)
  List<MyAdvanceEventResponse> myEvents(@PathVariable UUID id) {
    return advances.myEvents(id);
  }

  @GetMapping(DRIVER_BASE + "/account-summary")
  @PreAuthorize(DRIVER)
  DriverAccountSummaryResponse accountSummary() {
    return advances.accountSummary();
  }

  // --- ofis

  @GetMapping(FLEET_BASE + "/advance-requests")
  @PreAuthorize(READ)
  PageResponse<AdvanceRequestResponse> list(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) List<AdvanceStatus> status,
      @RequestParam(required = false) List<UUID> driverId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      Pageable pageable) {
    return PageResponse.from(
        advances.list(new Filter(search, status, driverId, branchId, from, to), pageable),
        row -> row);
  }

  /** Süzgeç alanları: status, driver, branch; kendi alanı hariç diğer süzgeçlerle sayılır. */
  @GetMapping(FLEET_BASE + "/advance-requests/facets")
  @PreAuthorize(READ)
  List<AdvanceFacet> facets(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) List<AdvanceStatus> status,
      @RequestParam(required = false) List<UUID> driverId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) String facet,
      @RequestParam(required = false) String q) {
    return advances.facets(new Filter(search, status, driverId, branchId, from, to), facet, q);
  }

  @GetMapping(FLEET_BASE + "/advance-requests/{id}")
  @PreAuthorize(READ)
  AdvanceRequestResponse get(@PathVariable UUID id) {
    return advances.get(id);
  }

  @GetMapping(FLEET_BASE + "/advance-requests/{id}/events")
  @PreAuthorize(READ)
  List<AdvanceEventResponse> events(@PathVariable UUID id) {
    return advances.events(id);
  }

  @GetMapping(FLEET_BASE + "/drivers/{id}/advance-requests")
  @PreAuthorize(READ)
  List<AdvanceRequestResponse> driverRequests(@PathVariable UUID id) {
    return advances.forDriver(id);
  }

  /** Telefonla (karar 9) ya da ofiste sürücü adına talep; kanal PHONE|OFFICE. */
  @PostMapping(FLEET_BASE + "/drivers/{id}/advance-requests")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(FLEET_EDIT)
  AdvanceRequestResponse createForDriver(
      @PathVariable UUID id, @Valid @RequestBody OfficeAdvanceCreateRequest request) {
    return advances.createForDriver(id, request);
  }

  @PostMapping(FLEET_BASE + "/advance-requests/{id}/forward")
  @PreAuthorize(FLEET_EDIT)
  AdvanceRequestResponse forward(@PathVariable UUID id) {
    return advances.forward(id);
  }

  @PostMapping(FLEET_BASE + "/advance-requests/{id}/approve")
  @PreAuthorize(APPROVE)
  AdvanceRequestResponse approve(@PathVariable UUID id) {
    // İkinci onay düzeyi açıkken onay yalnız Ödeme Onay kutusunda (409 APPROVAL_INBOX_REQUIRED).
    secondApproval.requireInboxForAdvance(id);
    return advances.approve(id);
  }

  @PostMapping(FLEET_BASE + "/advance-requests/{id}/reject")
  @PreAuthorize(REJECT)
  AdvanceRequestResponse reject(
      @PathVariable UUID id, @Valid @RequestBody AdvanceRejectRequest request) {
    return advances.reject(id, request.reason());
  }

  /** Onaylı talep ödenir; onaysız talepte eşik kuralı (403 ADVANCE_APPROVAL_REQUIRED). */
  @PostMapping(FLEET_BASE + "/advance-requests/{id}/pay")
  @PreAuthorize(PAY)
  AdvanceRequestResponse pay(@PathVariable UUID id, @Valid @RequestBody AdvancePayRequest request) {
    return advances.pay(id, request);
  }

  // --- eşik ayarı

  @GetMapping(FLEET_BASE + "/advance-settings")
  @PreAuthorize(SETTINGS_VIEW)
  List<AdvanceSettingResponse> settings() {
    return advances.settings();
  }

  @PutMapping(FLEET_BASE + "/advance-settings/{companyId}")
  @PreAuthorize(APPROVE)
  AdvanceSettingResponse saveSetting(
      @PathVariable UUID companyId, @Valid @RequestBody AdvanceSettingRequest request) {
    return advances.saveSetting(companyId, request);
  }

  // --- sürücüye ödeme

  /** Maaş (resmi/elden), prim, harcırah; aynı tutarda tahakkuk yazılır (K-3). */
  @PostMapping(FLEET_BASE + "/drivers/{id}/payments")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(PAY)
  DriverPaymentResponse pay(
      @PathVariable UUID id,
      @Valid @RequestBody DriverPaymentRequest request,
      @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey) {
    return payments.pay(id, request, idempotencyKey);
  }
}
