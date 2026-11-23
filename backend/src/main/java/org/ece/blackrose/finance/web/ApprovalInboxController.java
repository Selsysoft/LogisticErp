package org.ece.blackrose.finance.web;

import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.web.PageResponse;
import org.ece.blackrose.finance.domain.ApprovalTypes.ApprovalSource;
import org.ece.blackrose.finance.domain.ApprovalTypes.ApprovalStatus;
import org.ece.blackrose.finance.service.ApprovalInboxService;
import org.ece.blackrose.finance.service.ApprovalInboxService.Filter;
import org.ece.blackrose.finance.web.ApprovalDtos.ApprovalDecisionRequest;
import org.ece.blackrose.finance.web.ApprovalDtos.ApprovalFacetResponse;
import org.ece.blackrose.finance.web.ApprovalDtos.ApprovalInstructionRequest;
import org.ece.blackrose.finance.web.ApprovalDtos.ApprovalItemResponse;
import org.ece.blackrose.finance.web.ApprovalDtos.ApprovalPayRequest;
import org.ece.blackrose.finance.web.ApprovalDtos.ApprovalRejectRequest;
import org.ece.blackrose.finance.web.ApprovalDtos.ApprovalSettingRequest;
import org.ece.blackrose.finance.web.ApprovalDtos.ApprovalSettingResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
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
 * Birleşik onay kutusu (P6-B5): avans talebi, sürücü masrafı ve ödeme talebi tek listede; onay,
 * ret, talimat ve ödeme kaynağın kendi servisine gider. Okuma finans onay ya da ödeme yetkisi,
 * onay/ret/talimat {@code FINANCE_APPROVE}, ödeme {@code FINANCE_PAYMENT_CREATE}.
 */
@RestController
@RequestMapping("/api/v1/finance")
public class ApprovalInboxController {

  private static final String READ = "hasAnyAuthority('FINANCE_APPROVE', 'FINANCE_PAYMENT_CREATE')";
  private static final String APPROVE = "hasAuthority('FINANCE_APPROVE')";
  // Eşik ve ikinci onay düzeyi onay denetimini değiştirir: onaycı tek başına kapatamaz.
  private static final String SETTINGS_EDIT =
      "hasAuthority('FINANCE_APPROVE') and hasAuthority('FINANCE_MANAGE')";
  private static final String PAY = "hasAuthority('FINANCE_PAYMENT_CREATE')";
  private static final String SETTINGS_VIEW =
      "hasAnyAuthority('FINANCE_VIEW', 'FINANCE_APPROVE', 'FINANCE_PAYMENT_CREATE')";
  private static final String ITEM = "/approvals/{sourceType}/{id}";

  private final ApprovalInboxService inbox;

  public ApprovalInboxController(ApprovalInboxService inbox) {
    this.inbox = inbox;
  }

  @GetMapping("/approvals")
  @PreAuthorize(READ)
  PageResponse<ApprovalItemResponse> list(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) List<ApprovalSource> sourceType,
      @RequestParam(required = false) List<ApprovalStatus> status,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) List<UUID> companyId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      Pageable pageable) {
    return PageResponse.from(
        inbox.list(new Filter(search, sourceType, status, branchId, companyId, from, to), pageable),
        row -> row);
  }

  /** Süzgeç alanları: sourceType, status, branch, company; kendi alanı hariç sayılır. */
  @GetMapping("/approvals/facets")
  @PreAuthorize(READ)
  List<ApprovalFacetResponse> facets(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) List<ApprovalSource> sourceType,
      @RequestParam(required = false) List<ApprovalStatus> status,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) List<UUID> companyId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) String facet,
      @RequestParam(required = false) String q) {
    return inbox.facets(
        new Filter(search, sourceType, status, branchId, companyId, from, to), facet, q);
  }

  @GetMapping(ITEM)
  @PreAuthorize(READ)
  ApprovalItemResponse get(@PathVariable ApprovalSource sourceType, @PathVariable UUID id) {
    return inbox.get(sourceType, id);
  }

  @PostMapping(ITEM + "/approve")
  @PreAuthorize(APPROVE)
  ApprovalItemResponse approve(
      @PathVariable ApprovalSource sourceType,
      @PathVariable UUID id,
      @Valid @RequestBody(required = false) ApprovalDecisionRequest request) {
    return inbox.approve(
        sourceType,
        id,
        request == null ? null : request.note(),
        request != null && Boolean.TRUE.equals(request.withoutTrip()));
  }

  @PostMapping(ITEM + "/reject")
  @PreAuthorize(APPROVE)
  ApprovalItemResponse reject(
      @PathVariable ApprovalSource sourceType,
      @PathVariable UUID id,
      @Valid @RequestBody ApprovalRejectRequest request) {
    return inbox.reject(sourceType, id, request.reason());
  }

  @PostMapping(ITEM + "/instruct")
  @PreAuthorize(APPROVE)
  ApprovalItemResponse instruct(
      @PathVariable ApprovalSource sourceType,
      @PathVariable UUID id,
      @Valid @RequestBody ApprovalInstructionRequest request) {
    return inbox.instruct(sourceType, id, request);
  }

  @PostMapping(ITEM + "/pay")
  @PreAuthorize(PAY)
  ApprovalItemResponse pay(
      @PathVariable ApprovalSource sourceType,
      @PathVariable UUID id,
      @Valid @RequestBody ApprovalPayRequest request) {
    return inbox.pay(sourceType, id, request);
  }

  @GetMapping("/approval-settings")
  @PreAuthorize(SETTINGS_VIEW)
  List<ApprovalSettingResponse> settings() {
    return inbox.settings();
  }

  @PutMapping("/approval-settings/{companyId}")
  @PreAuthorize(SETTINGS_EDIT)
  ApprovalSettingResponse saveSetting(
      @PathVariable UUID companyId, @Valid @RequestBody ApprovalSettingRequest request) {
    return inbox.saveSetting(companyId, request);
  }
}
