package org.ece.blackrose.shipment.web;

import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.ece.blackrose.common.completeness.CompletenessTypes;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.common.web.PageResponse;
import org.ece.blackrose.crm.domain.CrmTypes.QuoteStatus;
import org.ece.blackrose.crm.domain.Quote;
import org.ece.blackrose.crm.repository.CrmRepositories.QuoteLineRepository;
import org.ece.blackrose.crm.repository.CrmRepositories.QuoteRepository;
import org.ece.blackrose.crm.repository.CrmRepositories.TariffRepository;
import org.ece.blackrose.crm.repository.CrmRepositories.TaxRateRepository;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.reporting.service.TableDownload;
import org.ece.blackrose.shipment.domain.FreightInvoice;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentTypes.DeliveryIssue;
import org.ece.blackrose.shipment.domain.ShipmentTypes.DocumentType;
import org.ece.blackrose.shipment.domain.ShipmentTypes.Ownership;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentSource;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StatusGroup;
import org.ece.blackrose.shipment.domain.ShipmentTypes.TransportMode;
import org.ece.blackrose.shipment.domain.TripCost;
import org.ece.blackrose.shipment.service.DispatchService;
import org.ece.blackrose.shipment.service.LinkableExpenseService;
import org.ece.blackrose.shipment.service.ShipmentChangeLogService;
import org.ece.blackrose.shipment.service.ShipmentDocumentService;
import org.ece.blackrose.shipment.service.ShipmentDocumentService.RenderedPdf;
import org.ece.blackrose.shipment.service.ShipmentExportService;
import org.ece.blackrose.shipment.service.ShipmentListService;
import org.ece.blackrose.shipment.service.ShipmentRiskGate;
import org.ece.blackrose.shipment.service.ShipmentService;
import org.ece.blackrose.shipment.service.ShipmentStopService;
import org.ece.blackrose.shipment.service.ShipmentViews;
import org.ece.blackrose.shipment.service.SubcontractCostService;
import org.ece.blackrose.shipment.service.TripFinanceService;
import org.ece.blackrose.shipment.service.TripFinanceService.InvoicePdf;
import org.ece.blackrose.shipment.web.ShipmentDtos.AddEventRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.ApproveCostRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.AssignLegRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.AssignmentResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.BoardRow;
import org.ece.blackrose.shipment.web.ShipmentDtos.CancelInvoiceRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.CancelWithCostsRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.CancellationFee;
import org.ece.blackrose.shipment.web.ShipmentDtos.CandidatesResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.CargoRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.CargoResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.ChangeLogResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.ChangeStatusRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.CloseShipmentRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.CostResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.CreateShipmentRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.DocumentResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.EventResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.FacetValue;
import org.ece.blackrose.shipment.web.ShipmentDtos.FreightInvoicePreview;
import org.ece.blackrose.shipment.web.ShipmentDtos.FreightInvoicePreviewLine;
import org.ece.blackrose.shipment.web.ShipmentDtos.InvoiceLineResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.InvoiceResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.IssueInvoiceRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.LegResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.LinkableExpense;
import org.ece.blackrose.shipment.web.ShipmentDtos.NextStep;
import org.ece.blackrose.shipment.web.ShipmentDtos.Option;
import org.ece.blackrose.shipment.web.ShipmentDtos.PodResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.ProfitResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.QuoteLineOption;
import org.ece.blackrose.shipment.web.ShipmentDtos.ReorderStopsRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.ReverseCostRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.SaveCostRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.SaveInternationalRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.SaveLegRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.SavePodRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.SaveRebillRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.SaveSubcontractCostRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.ShipmentFacet;
import org.ece.blackrose.shipment.web.ShipmentDtos.ShipmentListResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.ShipmentListTotals;
import org.ece.blackrose.shipment.web.ShipmentDtos.ShipmentOptionsResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.ShipmentResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.ShipmentSummary;
import org.ece.blackrose.shipment.web.ShipmentDtos.StopRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.StopResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.StopStatusRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.SubcontractCarrierDetailResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.SubcontractCostRowResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.SubcontractSummaryResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.SwapLegRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.TransportDetailsRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.UpdateShipmentRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/shipment")
public class ShipmentController {

  private static final String VIEW = "hasAuthority('SHIPMENT_VIEW')";
  private static final String DISPATCH = "hasAuthority('SHIPMENT_DISPATCH')";
  private static final String INVOICE = "hasAuthority('SHIPMENT_INVOICE')";

  /** P5-B1: tamamen mali içerikli uçlar (fatura PDF'i, taşeron gideri) mali görme izni ister. */
  private static final String VIEW_FINANCIAL =
      "hasAuthority('SHIPMENT_VIEW') and hasAuthority('FINANCIAL_VIEW')";

  private final ShipmentService shipments;
  private final DispatchService dispatch;
  private final ShipmentDocumentService documents;
  private final TripFinanceService finance;
  private final ShipmentViews views;
  private final ShipmentMapper mapper;
  private final AccountRepository accounts;
  private final TariffRepository tariffs;
  private final TaxRateRepository taxRates;
  private final QuoteRepository quotes;
  private final QuoteLineRepository quoteLines;
  private final LinkableExpenseService linkable;
  private final BranchScopeService scope;
  private final SubcontractCostService subcontracts;
  private final ShipmentChangeLogService changeLog;
  private final ShipmentListService shipmentList;
  private final ShipmentExportService shipmentExport;
  private final ShipmentStopService stops;
  private final ShipmentRiskGate risk;

  @SuppressWarnings("java:S107")
  public ShipmentController(
      ShipmentService shipments,
      DispatchService dispatch,
      ShipmentDocumentService documents,
      TripFinanceService finance,
      ShipmentViews views,
      ShipmentMapper mapper,
      AccountRepository accounts,
      TariffRepository tariffs,
      TaxRateRepository taxRates,
      QuoteRepository quotes,
      QuoteLineRepository quoteLines,
      LinkableExpenseService linkable,
      BranchScopeService scope,
      SubcontractCostService subcontracts,
      ShipmentChangeLogService changeLog,
      ShipmentListService shipmentList,
      ShipmentExportService shipmentExport,
      ShipmentStopService stops,
      ShipmentRiskGate risk) {
    this.stops = stops;
    this.risk = risk;
    this.shipmentList = shipmentList;
    this.shipmentExport = shipmentExport;
    this.changeLog = changeLog;
    this.subcontracts = subcontracts;
    this.scope = scope;
    this.linkable = linkable;
    this.shipments = shipments;
    this.dispatch = dispatch;
    this.documents = documents;
    this.finance = finance;
    this.views = views;
    this.mapper = mapper;
    this.accounts = accounts;
    this.tariffs = tariffs;
    this.taxRates = taxRates;
    this.quotes = quotes;
    this.quoteLines = quoteLines;
  }

  // Taşıma emri

  /**
   * DA-1 1.14: sunucu taraflı sayfalı liste. Çoklu değerli süzgeçler aynı adla tekrarlanır ({@code
   * ?accountId=a&accountId=b}); alan içinde VEYA, alanlar arasında VE. Araç süzgeci dorseyi de
   * kapsar; tarih aralığı yükleme tarihine (kiracı günü) göredir. Sıralama alanları beyaz listeden,
   * aksi 400 {@code SORT_INVALID}. P4-B1b: {@code createdBy} (açan kullanıcının e-postası) ve
   * {@code carrierPlate} (etaptaki taşeron plakası) süzgeçleri; arama fatura, irsaliye/CMR no ve
   * taşeron plakasını da kapsar; {@code FINANCE_VIEW} izninde yanıt süzgecin tamamının gelir/gider/
   * marj alt toplamını ({@code totals}) taşır. P13-B2: {@code invoiceState} (INVOICED|UNINVOICED|
   * PENDING) dışa aktarımla aynı fatura durumu süzgecidir; sayfa ve toplam süzülmüş kümedendir. P3
   * K6: {@code deliveryIssue} (NONE|SHORT|DAMAGED|SHORT_AND_DAMAGED, çoklu) teslim kanıtından
   * türetilen teslim sorunu süzgecidir; satırda {@code deliveryIssue} alanı döner.
   */
  @GetMapping("/shipments")
  @PreAuthorize(VIEW)
  @SuppressWarnings("java:S107")
  ShipmentListResponse list(
      @RequestParam(required = false) ShipmentStatus status,
      @RequestParam(required = false) Set<StatusGroup> statusGroup,
      @RequestParam(required = false) String search,
      @RequestParam(required = false) List<UUID> accountId,
      @RequestParam(required = false) List<UUID> vehicleId,
      @RequestParam(required = false) List<UUID> driverId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) Set<Ownership> ownership,
      @RequestParam(required = false) Set<ShipmentSource> source,
      @RequestParam(required = false) List<String> createdBy,
      @RequestParam(required = false) List<String> carrierPlate,
      @RequestParam(required = false) CompletenessTypes.Status completeness,
      @RequestParam(required = false) List<String> missingCode,
      @RequestParam(required = false) Set<TransportMode> transportMode,
      @RequestParam(required = false) ShipmentExportService.InvoiceState invoiceState,
      @RequestParam(required = false) Set<DeliveryIssue> deliveryIssue,
      Pageable pageable) {
    ShipmentListService.Filter filter =
        new ShipmentListService.Filter(
            status,
            statusGroup,
            search,
            accountId,
            vehicleId,
            driverId,
            branchId,
            from,
            to,
            ownership,
            source,
            createdBy,
            carrierPlate,
            completeness,
            missingCode,
            transportMode,
            invoiceState,
            deliveryIssue);
    Page<Shipment> page = shipmentList.list(filter, pageable);
    PageResponse<ShipmentSummary> body =
        PageResponse.from(
            new PageImpl<>(views.summaries(page.getContent()), pageable, page.getTotalElements()),
            summary -> summary);
    ShipmentListTotals totals = null;
    if (hasAuthority("FINANCE_VIEW") && FinancialMask.visible()) {
      ShipmentListService.Totals t = shipmentList.totals(filter);
      totals =
          new ShipmentListTotals(t.revenueTl(), t.costTl(), t.marginTl(), t.unpricedShipments());
    }
    return new ShipmentListResponse(
        body.content(), body.page(), body.size(), body.totalElements(), body.totalPages(), totals);
  }

  private static boolean hasAuthority(String authority) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    return auth != null
        && auth.getAuthorities().stream().anyMatch(a -> authority.equals(a.getAuthority()));
  }

  /**
   * P6-B7: aynı süzgeçle tüm satırlar dosya olarak ({@code format=xlsx|csv|pdf}); sayfalama yok, en
   * çok 50.000 satır (422 {@code RESULT_TOO_LARGE}). Mali alanlar {@code FINANCIAL_VIEW} olmadan
   * boştur.
   */
  @GetMapping("/shipments/export")
  @PreAuthorize(VIEW)
  @SuppressWarnings("java:S107")
  ResponseEntity<byte[]> exportList(
      @RequestParam String format,
      @RequestParam(required = false) ShipmentStatus status,
      @RequestParam(required = false) Set<StatusGroup> statusGroup,
      @RequestParam(required = false) String search,
      @RequestParam(required = false) List<UUID> accountId,
      @RequestParam(required = false) List<UUID> vehicleId,
      @RequestParam(required = false) List<UUID> driverId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) Set<Ownership> ownership,
      @RequestParam(required = false) Set<ShipmentSource> source,
      @RequestParam(required = false) List<String> createdBy,
      @RequestParam(required = false) List<String> carrierPlate,
      @RequestParam(required = false) CompletenessTypes.Status completeness,
      @RequestParam(required = false) List<String> missingCode,
      @RequestParam(required = false) Set<TransportMode> transportMode,
      @RequestParam(required = false) ShipmentExportService.InvoiceState invoiceState,
      @RequestParam(required = false) Set<DeliveryIssue> deliveryIssue) {
    TableDownload.requireFormat(format);
    return TableDownload.respond(
        shipmentExport.table(
            new ShipmentListService.Filter(
                status,
                statusGroup,
                search,
                accountId,
                vehicleId,
                driverId,
                branchId,
                from,
                to,
                ownership,
                source,
                createdBy,
                carrierPlate,
                completeness,
                missingCode,
                transportMode,
                invoiceState,
                deliveryIssue)),
        format,
        "sefer-listesi");
  }

  /**
   * DA-1 1.14: süzgeç alanlarının değer + adetleri (statusGroup, account, plate, driver, branch,
   * ownership, source, createdBy, carrierPlate, transportMode, deliveryIssue). Her alanın adedi o
   * alan hariç diğer etkin süzgeçlerle sayılır (kaskad). {@code facet} verilirse yalnız o alan
   * döner ve {@code q} değer etiketinde aranır (plaka boşluksuz); alan başına en çok 50 değer.
   */
  @GetMapping("/shipments/facets")
  @PreAuthorize(VIEW)
  @SuppressWarnings("java:S107")
  List<ShipmentFacet> facets(
      @RequestParam(required = false) ShipmentStatus status,
      @RequestParam(required = false) Set<StatusGroup> statusGroup,
      @RequestParam(required = false) String search,
      @RequestParam(required = false) List<UUID> accountId,
      @RequestParam(required = false) List<UUID> vehicleId,
      @RequestParam(required = false) List<UUID> driverId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) Set<Ownership> ownership,
      @RequestParam(required = false) Set<ShipmentSource> source,
      @RequestParam(required = false) List<String> createdBy,
      @RequestParam(required = false) List<String> carrierPlate,
      @RequestParam(required = false) CompletenessTypes.Status completeness,
      @RequestParam(required = false) List<String> missingCode,
      @RequestParam(required = false) Set<TransportMode> transportMode,
      @RequestParam(required = false) ShipmentExportService.InvoiceState invoiceState,
      @RequestParam(required = false) Set<DeliveryIssue> deliveryIssue,
      @RequestParam(required = false) String facet,
      @RequestParam(required = false) String q) {
    return shipmentList
        .facets(
            new ShipmentListService.Filter(
                status,
                statusGroup,
                search,
                accountId,
                vehicleId,
                driverId,
                branchId,
                from,
                to,
                ownership,
                source,
                createdBy,
                carrierPlate,
                completeness,
                missingCode,
                transportMode,
                invoiceState,
                deliveryIssue),
            facet,
            q)
        .stream()
        .map(
            f ->
                new ShipmentFacet(
                    f.field(),
                    f.values().stream()
                        .map(v -> new FacetValue(v.value(), v.label(), v.count()))
                        .toList(),
                    f.truncated()))
        .toList();
  }

  @GetMapping("/shipments/{id}")
  @PreAuthorize(VIEW)
  ShipmentResponse get(@PathVariable UUID id) {
    return views.detail(shipments.get(id));
  }

  @PostMapping("/shipments")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(DISPATCH)
  ShipmentResponse create(@Valid @RequestBody CreateShipmentRequest request) {
    scope.requireNew(request.branchId());
    // P3 K7: risk limiti aşılsa da sefer açılır; yanıtta uyarı, onay kutusunda RISK_LIMIT kaydı.
    ShipmentRiskGate.Guarded<Shipment> opened = risk.create(request);
    return views.detail(opened.value()).withRiskWarning(opened.warning());
  }

  @PostMapping("/shipments/{id}/status")
  @PreAuthorize(DISPATCH)
  ShipmentResponse changeStatus(
      @PathVariable UUID id, @Valid @RequestBody ChangeStatusRequest request) {
    return views.detail(shipments.changeStatus(id, request.status(), request.message()));
  }

  /** Duruma göre sefer düzenleme (DA-1 1.1); null alan değişmez. */
  @PatchMapping("/shipments/{id}")
  @PreAuthorize(DISPATCH)
  ShipmentResponse update(
      @PathVariable UUID id, @Valid @RequestBody UpdateShipmentRequest request) {
    return views.detail(shipments.update(id, request));
  }

  @GetMapping("/shipments/{id}/change-log")
  @PreAuthorize(VIEW)
  List<ChangeLogResponse> changeLog(@PathVariable UUID id) {
    return changeLog.list(id).stream().map(mapper::toResponse).toList();
  }

  /** Durum tablosundan sonraki adımlar: izinli/pasif ve nedeni (DA-1 1.1). */
  @GetMapping("/shipments/{id}/next-steps")
  @PreAuthorize(VIEW)
  List<NextStep> nextSteps(@PathVariable UUID id) {
    return views.nextSteps(shipments.get(id));
  }

  // Duraklar (DA-1 1.17, P4-B2a)

  @GetMapping("/shipments/{id}/stops")
  @PreAuthorize(VIEW)
  List<StopResponse> stops(@PathVariable UUID id) {
    return views.stopResponses(stops.list(id));
  }

  /** Durak ekler (sona); seferin çıkış/varışı duraklardan yeniden türetilir. */
  @PostMapping("/shipments/{id}/stops")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(DISPATCH)
  StopResponse addStop(@PathVariable UUID id, @Valid @RequestBody StopRequest request) {
    return views.stopResponses(List.of(stops.add(id, request))).get(0);
  }

  @PutMapping("/stops/{id}")
  @PreAuthorize(DISPATCH)
  StopResponse updateStop(@PathVariable UUID id, @Valid @RequestBody StopRequest request) {
    return views.stopResponses(List.of(stops.update(id, request))).get(0);
  }

  @DeleteMapping("/stops/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(DISPATCH)
  void deleteStop(@PathVariable UUID id) {
    stops.delete(id);
  }

  @PutMapping("/shipments/{id}/stops/order")
  @PreAuthorize(DISPATCH)
  List<StopResponse> reorderStops(
      @PathVariable UUID id, @Valid @RequestBody ReorderStopsRequest request) {
    return views.stopResponses(stops.reorder(id, request.stopIds()));
  }

  @PostMapping("/stops/{id}/status")
  @PreAuthorize(DISPATCH)
  StopResponse changeStopStatus(
      @PathVariable UUID id, @Valid @RequestBody StopStatusRequest request) {
    return views
        .stopResponses(List.of(stops.changeStatus(id, request.status(), request.at())))
        .get(0);
  }

  // Yük kalemleri (DA-1 1.3, 1.16)

  @PostMapping("/shipments/{id}/cargo")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(DISPATCH)
  CargoResponse addCargo(@PathVariable UUID id, @Valid @RequestBody CargoRequest request) {
    return ShipmentViews.cargoResponse(shipments.addCargo(id, request));
  }

  @PutMapping("/cargo/{id}")
  @PreAuthorize(DISPATCH)
  CargoResponse updateCargo(@PathVariable UUID id, @Valid @RequestBody CargoRequest request) {
    return ShipmentViews.cargoResponse(shipments.updateCargo(id, request));
  }

  @DeleteMapping("/cargo/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(DISPATCH)
  void removeCargo(@PathVariable UUID id) {
    shipments.removeCargo(id);
  }

  @PutMapping("/shipments/{id}/international")
  @PreAuthorize(DISPATCH)
  ShipmentResponse saveInternational(
      @PathVariable UUID id, @Valid @RequestBody SaveInternationalRequest request) {
    return views.detail(shipments.updateInternational(id, request));
  }

  @GetMapping("/shipments/{id}/timeline")
  @PreAuthorize(VIEW)
  List<EventResponse> timeline(@PathVariable UUID id) {
    return shipments.timeline(id).stream().map(mapper::toResponse).toList();
  }

  @PostMapping("/shipments/{id}/events")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(DISPATCH)
  EventResponse addEvent(@PathVariable UUID id, @Valid @RequestBody AddEventRequest request) {
    return mapper.toResponse(shipments.addEvent(id, request.type(), request.message()));
  }

  // Etap ve atama

  @PostMapping("/shipments/{id}/legs")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(DISPATCH)
  LegResponse addLeg(@PathVariable UUID id, @Valid @RequestBody SaveLegRequest request) {
    return views.legResponses(List.of(dispatch.addLeg(id, request))).get(0);
  }

  /** Etap taşıma bilgisi (P6-B4); grup bütün olarak değişir, taşıma şekli boşsa korunur. */
  @PutMapping("/legs/{id}/transport")
  @PreAuthorize(DISPATCH)
  LegResponse updateLegTransport(
      @PathVariable UUID id, @Valid @RequestBody TransportDetailsRequest request) {
    return views.legResponses(List.of(dispatch.updateTransport(id, request))).get(0);
  }

  @DeleteMapping("/legs/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(DISPATCH)
  void removeLeg(@PathVariable UUID id) {
    dispatch.removeLeg(id);
  }

  @PostMapping("/legs/{id}/assign")
  @PreAuthorize(DISPATCH)
  AssignmentResponse assign(@PathVariable UUID id, @Valid @RequestBody AssignLegRequest request) {
    return dispatch.assign(id, request);
  }

  /** Yoldaki seferde araç/dorse/sürücü değişimi, etap geçmişiyle (DA-1 1.2). */
  @PostMapping("/legs/{id}/swap")
  @PreAuthorize(DISPATCH)
  AssignmentResponse swap(@PathVariable UUID id, @Valid @RequestBody SwapLegRequest request) {
    return dispatch.swap(id, request);
  }

  @GetMapping("/legs/{id}/candidates")
  @PreAuthorize(DISPATCH)
  CandidatesResponse candidates(@PathVariable UUID id) {
    return dispatch.candidates(id);
  }

  @GetMapping("/board")
  @PreAuthorize(VIEW)
  List<BoardRow> board(
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    return dispatch.board(from, to);
  }

  // Teslim kanıtı ve belgeler

  @GetMapping("/shipments/{id}/pod")
  @PreAuthorize(VIEW)
  ResponseEntity<PodResponse> pod(@PathVariable UUID id) {
    var pod = documents.pod(id);
    return pod == null
        ? ResponseEntity.noContent().build()
        : ResponseEntity.ok(mapper.toResponse(pod));
  }

  @PostMapping("/shipments/{id}/pod")
  @PreAuthorize(DISPATCH)
  PodResponse savePod(@PathVariable UUID id, @Valid @RequestBody SavePodRequest request) {
    return mapper.toResponse(documents.savePod(id, request));
  }

  @GetMapping("/shipments/{id}/documents")
  @PreAuthorize(VIEW)
  List<DocumentResponse> listDocuments(@PathVariable UUID id) {
    return documents.list(id);
  }

  @PostMapping("/shipments/{id}/documents/{type}")
  @PreAuthorize(DISPATCH)
  DocumentResponse generateDocument(@PathVariable UUID id, @PathVariable DocumentType type) {
    return documents.generate(id, type);
  }

  @PostMapping("/documents/{id}/issue")
  @PreAuthorize(DISPATCH)
  DocumentResponse issueDocument(@PathVariable UUID id) {
    return documents.issue(id);
  }

  @GetMapping("/documents/{id}/pdf")
  @PreAuthorize(VIEW)
  ResponseEntity<byte[]> documentPdf(@PathVariable UUID id) {
    RenderedPdf pdf = documents.pdf(id);
    return pdfResponse(pdf.fileName(), pdf.content());
  }

  // Fatura

  @GetMapping("/shipments/{id}/invoice")
  @PreAuthorize(VIEW)
  ResponseEntity<InvoiceResponse> invoice(@PathVariable UUID id) {
    var invoice = finance.invoiceOf(id);
    return invoice == null
        ? ResponseEntity.noContent().build()
        : ResponseEntity.ok(masked(mapper.toResponse(invoice)));
  }

  @PostMapping("/shipments/{id}/invoice")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(INVOICE)
  InvoiceResponse issueInvoice(
      @PathVariable UUID id, @Valid @RequestBody IssueInvoiceRequest request) {
    // P3 K7: risk limiti aşılsa da fatura kesilir; yanıtta uyarı, onay kutusunda RISK_LIMIT kaydı.
    ShipmentRiskGate.Guarded<FreightInvoice> issued = risk.issueInvoice(id, request);
    return mapper.toResponse(issued.value()).withRiskWarning(issued.warning());
  }

  /** Fatura önizlemesi (P9-B5): kalemler ve toplam; hiçbir şey yazılmaz. */
  @PostMapping("/shipments/{id}/invoice/preview")
  @PreAuthorize(INVOICE)
  FreightInvoicePreview previewInvoice(
      @PathVariable UUID id, @Valid @RequestBody IssueInvoiceRequest request) {
    FreightInvoicePreview preview = finance.previewInvoice(id, request);
    if (FinancialMask.visible()) {
      return preview;
    }
    return new FreightInvoicePreview(
        preview.shipmentId(),
        preview.currency(),
        preview.lines().stream()
            .map(
                line ->
                    new FreightInvoicePreviewLine(
                        line.kind(),
                        line.description(),
                        line.tripCostId(),
                        line.chargeKind(),
                        null,
                        null,
                        null,
                        null))
            .toList(),
        null,
        null,
        null,
        null);
  }

  /** Seferin faturaları (iptal edilenler dahil), yeniden eskiye (P4b-B1). */
  @GetMapping("/shipments/{id}/invoices")
  @PreAuthorize(VIEW)
  List<InvoiceResponse> invoices(@PathVariable UUID id) {
    return finance.invoicesOf(id).stream()
        .map(mapper::toResponse)
        .map(ShipmentController::masked)
        .toList();
  }

  /**
   * İptal edilmiş sefere iptal bedeli faturası (P4b-B1, K-2): önceki iptal bedeli faturası iptal
   * edildiyse ya da sefer bedelsiz iptal edildiyse. Geçerli fatura varsa 409.
   */
  @PostMapping("/shipments/{id}/cancellation-fee")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(INVOICE)
  InvoiceResponse issueCancellationFee(
      @PathVariable UUID id, @Valid @RequestBody CancellationFee request) {
    return mapper.toResponse(finance.reissueCancellationFee(id, request));
  }

  @PostMapping("/invoices/{id}/cancel")
  @PreAuthorize(INVOICE)
  InvoiceResponse cancelInvoice(
      @PathVariable UUID id, @Valid @RequestBody CancelInvoiceRequest request) {
    return mapper.toResponse(finance.cancelInvoice(id, request.date()));
  }

  /** Faturanın ek kalemleri: müşteriye yansıtılan sefer giderleri (1.40). */
  @GetMapping("/invoices/{id}/lines")
  @PreAuthorize(VIEW)
  List<InvoiceLineResponse> invoiceLines(@PathVariable UUID id) {
    return finance.invoiceLines(id).stream()
        .map(
            line ->
                new InvoiceLineResponse(
                    line.getId(),
                    line.getTripCostId(),
                    line.getDescription(),
                    FinancialMask.value(line.getNet()),
                    FinancialMask.value(line.getVat()),
                    FinancialMask.value(line.getWithholding()),
                    FinancialMask.value(line.getTotal()),
                    line.getShipmentId(),
                    line.getChargeKind(),
                    line.getChargeShipmentId()))
        .toList();
  }

  @GetMapping("/invoices/{id}/pdf")
  @PreAuthorize(VIEW_FINANCIAL)
  ResponseEntity<byte[]> invoicePdf(@PathVariable UUID id) {
    InvoicePdf pdf = finance.invoicePdf(id);
    return pdfResponse(pdf.fileName(), pdf.content());
  }

  // Sefer gideri, kapanış ve kârlılık

  @GetMapping("/shipments/{id}/costs")
  @PreAuthorize(VIEW)
  List<CostResponse> costs(@PathVariable UUID id) {
    List<TripCost> list = finance.costsOf(id);
    Map<UUID, String> names =
        views.accountNames(
            list.stream()
                .map(TripCost::getAccountId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet()));
    Map<UUID, UUID> invoiced = finance.rebillInvoices(list.stream().map(TripCost::getId).toList());
    return list.stream()
        .map(cost -> toResponse(cost, names.get(cost.getAccountId()), invoiced.get(cost.getId())))
        .toList();
  }

  @PostMapping("/shipments/{id}/costs")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(DISPATCH)
  CostResponse addCost(@PathVariable UUID id, @Valid @RequestBody SaveCostRequest request) {
    TripCost cost = finance.addCost(id, request);
    return toResponse(
        cost, cost.getAccountId() == null ? null : views.accountName(cost.getAccountId()), null);
  }

  /**
   * Masrafın sahibi (1.40): müşteriye yansıtılacak / bize ait. Faturaya eklenmiş gider 409;
   * faturası kesilmiş sefere yansıtılacak yapılamaz (422).
   */
  @PutMapping("/costs/{id}/rebill")
  @PreAuthorize(DISPATCH)
  CostResponse updateRebill(@PathVariable UUID id, @Valid @RequestBody SaveRebillRequest request) {
    TripCost cost = finance.updateRebill(id, request);
    return toResponse(
        cost, cost.getAccountId() == null ? null : views.accountName(cost.getAccountId()), null);
  }

  @GetMapping("/shipments/{id}/linkable-expenses")
  @PreAuthorize(DISPATCH)
  List<LinkableExpense> linkableExpenses(@PathVariable UUID id) {
    return linkable.forShipment(id);
  }

  @DeleteMapping("/costs/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(DISPATCH)
  void removeCost(@PathVariable UUID id) {
    finance.removeCost(id);
  }

  /**
   * Sefer giderini onaylar (P5-B6, DA 1.10): onay anında tedarikçi/taşeron carisine yazılır; fatura
   * ya da kapanış beklenmez. Tekrar çağrı çift kayıt üretmez.
   */
  @PostMapping("/costs/{id}/approve")
  @PreAuthorize(INVOICE)
  CostResponse approveCost(@PathVariable UUID id, @Valid @RequestBody ApproveCostRequest request) {
    TripCost cost = finance.approveCost(id, request);
    return toResponse(cost, views.accountName(cost.getAccountId()), null);
  }

  /** Sefer giderini reddeder (onaysız) ya da ters kayıtla iptal eder (onaylı); silme yok. */
  @PostMapping("/costs/{id}/reverse")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(INVOICE)
  void reverseCost(@PathVariable UUID id, @Valid @RequestBody ReverseCostRequest request) {
    finance.reverseCost(id, request);
  }

  @PostMapping("/shipments/{id}/close")
  @PreAuthorize(INVOICE)
  ShipmentResponse close(@PathVariable UUID id, @Valid @RequestBody CloseShipmentRequest request) {
    return views.detail(finance.close(id, request));
  }

  /**
   * Kısmi bedelle iptal (P4-B1a, D-15): gerçekleşen giderler cariye, isteğe bağlı iptal bedeli
   * müşteriye faturalanır; cari yazımı olduğundan fatura izni ister. Tekrar çağrı aynı yanıtı
   * döner.
   */
  @PostMapping("/shipments/{id}/cancel-with-costs")
  @PreAuthorize(INVOICE)
  ShipmentResponse cancelWithCosts(
      @PathVariable UUID id, @Valid @RequestBody CancelWithCostsRequest request) {
    return views.detail(finance.cancelWithCosts(id, request));
  }

  @GetMapping("/shipments/{id}/profit")
  @PreAuthorize(VIEW)
  ProfitResponse profit(@PathVariable UUID id) {
    shipments.get(id);
    return masked(finance.profit(id));
  }

  @GetMapping("/reports/profit")
  @PreAuthorize(VIEW)
  List<ProfitResponse> profitReport(
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    return finance.profitBetween(from, to).stream().map(ShipmentController::masked).toList();
  }

  /** P5-B1: {@code FINANCIAL_VIEW} yoksa fatura tutarları boş; numara, tarih ve durum kalır. */
  static InvoiceResponse masked(InvoiceResponse invoice) {
    if (FinancialMask.visible()) {
      return invoice;
    }
    return new InvoiceResponse(
        invoice.id(),
        invoice.number(),
        invoice.shipmentId(),
        invoice.accountId(),
        invoice.companyId(),
        invoice.invoiceDate(),
        invoice.dueDate(),
        null,
        null,
        null,
        null,
        invoice.status(),
        invoice.kind(),
        invoice.riskWarning());
  }

  /** P5-B1: {@code FINANCIAL_VIEW} yoksa gelir, gider ve kâr alanları boş. */
  private static ProfitResponse masked(ProfitResponse row) {
    if (FinancialMask.visible()) {
      return row;
    }
    return new ProfitResponse(
        row.shipmentId(),
        row.number(),
        row.accountName(),
        row.status(),
        null,
        null,
        null,
        null,
        row.invoiced(),
        row.cancellationLoss(),
        null,
        null,
        null,
        null,
        null);
  }

  // Sevk Nakliye Masrafları: taşeron gideri (12.7 §4.2)

  @GetMapping("/subcontract-costs/summary")
  @PreAuthorize(VIEW_FINANCIAL)
  SubcontractSummaryResponse subcontractSummary(
      @RequestParam(required = false) Integer days,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) List<UUID> branchIds) {
    return subcontracts.summary(days, companyId, branchIds);
  }

  @GetMapping("/subcontract-costs")
  @PreAuthorize(VIEW_FINANCIAL)
  SubcontractCarrierDetailResponse subcontractDetail(
      @RequestParam UUID carrierAccountId,
      @RequestParam(required = false) Integer days,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) List<UUID> branchIds) {
    return subcontracts.detail(carrierAccountId, days, companyId, branchIds);
  }

  /** Kaydet + cariye işle (Y6). */
  @PutMapping("/shipments/{id}/legs/{legId}/subcontract-cost")
  @PreAuthorize(INVOICE)
  SubcontractCostRowResponse saveSubcontractCost(
      @PathVariable UUID id,
      @PathVariable UUID legId,
      @Valid @RequestBody SaveSubcontractCostRequest request) {
    return subcontracts.save(id, legId, request);
  }

  @PostMapping("/subcontract-costs/{costId}/reverse")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(INVOICE)
  void reverseSubcontractCost(
      @PathVariable UUID costId, @Valid @RequestBody ReverseCostRequest request) {
    subcontracts.reverse(costId, request);
  }

  /** Cariye işlenmemiş taşeron giderini siler (Rev 1 F6; SHIPMENT_DISPATCH gerekmez). */
  @DeleteMapping("/subcontract-costs/{costId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(INVOICE)
  void removeSubcontractCost(@PathVariable UUID costId) {
    subcontracts.remove(costId);
  }

  @GetMapping("/options")
  @PreAuthorize(VIEW)
  ShipmentOptionsResponse options() {
    var all = accounts.findAll();
    Set<AccountType> customerTypes = Set.of(AccountType.CUSTOMER);
    Set<AccountType> carrierTypes = Set.of(AccountType.CARRIER, AccountType.SUPPLIER);
    Set<AccountType> costTypes =
        Set.of(AccountType.CARRIER, AccountType.SUPPLIER, AccountType.EMPLOYEE);
    // LIMITED kullanıcı yalnız görebildiği şirketlerin kabul edilmiş tekliflerini seçer.
    Set<UUID> companies = scope.limited() ? Set.copyOf(scope.visibleCompanyIds()) : null;
    Map<UUID, Quote> accepted =
        quotes.findAll().stream()
            .filter(quote -> quote.getStatus() == QuoteStatus.ACCEPTED)
            .filter(quote -> companies == null || companies.contains(quote.getCompanyId()))
            .collect(Collectors.toMap(Quote::getId, quote -> quote));
    // Satırlar tek sorguda yüklenir (teklif başına sorgu yok).
    List<QuoteLineOption> lines =
        accepted.isEmpty()
            ? List.of()
            : quoteLines.findByQuoteIdInOrderByCreatedAt(accepted.keySet()).stream()
                .map(
                    line -> {
                      Quote quote = accepted.get(line.getQuoteId());
                      return new QuoteLineOption(
                          line.getId(),
                          quote.getNumber()
                              + " · "
                              + line.getOrigin()
                              + " - "
                              + line.getDestination(),
                          quote.getAccountId(),
                          quote.getCompanyId());
                    })
                .toList();
    return new ShipmentOptionsResponse(
        all.stream()
            .filter(account -> customerTypes.contains(account.getType()))
            .map(account -> new Option(account.getId(), account.getName()))
            .toList(),
        all.stream()
            .filter(account -> carrierTypes.contains(account.getType()))
            .map(account -> new Option(account.getId(), account.getName()))
            .toList(),
        all.stream()
            .filter(account -> costTypes.contains(account.getType()))
            .map(account -> new Option(account.getId(), account.getName()))
            .toList(),
        tariffs.findAll().stream()
            .map(tariff -> new Option(tariff.getId(), tariff.getCode() + " · " + tariff.getName()))
            .toList(),
        taxRates.findAll().stream().map(rate -> new Option(rate.getId(), rate.getName())).toList(),
        lines);
  }

  /** P5-B1: {@code FINANCIAL_VIEW} yoksa tutar alanları boş; tür, cari ve durum kalır. */
  private static CostResponse toResponse(TripCost cost, String accountName, UUID invoiceId) {
    boolean financial = FinancialMask.visible();
    return new CostResponse(
        cost.getId(),
        cost.getLegId(),
        cost.getKind(),
        cost.getAccountId(),
        accountName,
        cost.getVehicleExpenseId(),
        financial ? cost.getMoney() : null,
        financial ? cost.getTlAmount() : null,
        cost.getDescription(),
        cost.getPostedAt(),
        cost.getStatus(),
        financial ? cost.getVatAmount() : null,
        financial ? cost.getWithholdingAmount() : null,
        financial ? cost.getDeductionAmount() : null,
        financial ? cost.payable() : null,
        cost.getDocumentNo(),
        cost.getDocumentType(),
        cost.getCostDate(),
        cost.getRebill(),
        cost.getRebillAccountId(),
        invoiceId,
        financial ? cost.getVatRate() : null,
        financial ? cost.gross() : null);
  }

  private static ResponseEntity<byte[]> pdfResponse(String fileName, byte[] content) {
    return ResponseEntity.ok()
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename(fileName, StandardCharsets.UTF_8)
                .build()
                .toString())
        .contentType(MediaType.APPLICATION_PDF)
        .body(content);
  }
}
