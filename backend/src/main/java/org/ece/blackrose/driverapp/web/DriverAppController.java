package org.ece.blackrose.driverapp.web;

import jakarta.validation.Valid;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.web.PageResponse;
import org.ece.blackrose.driverapp.domain.DriverExpense;
import org.ece.blackrose.driverapp.service.DriverAppService;
import org.ece.blackrose.driverapp.service.DriverExpenseReviewService;
import org.ece.blackrose.driverapp.service.DriverExpenseReviewService.Filter;
import org.ece.blackrose.driverapp.service.OfficeExpenseService;
import org.ece.blackrose.driverapp.web.DriverAppDtos.ApproveExpenseRequest;
import org.ece.blackrose.driverapp.web.DriverAppDtos.ClientOpResponse;
import org.ece.blackrose.driverapp.web.DriverAppDtos.CreateDriverExpenseRequest;
import org.ece.blackrose.driverapp.web.DriverAppDtos.DriverPositionRequest;
import org.ece.blackrose.driverapp.web.DriverAppDtos.DriverUserResponse;
import org.ece.blackrose.driverapp.web.DriverAppDtos.ExpenseFacet;
import org.ece.blackrose.driverapp.web.DriverAppDtos.LinkDriverUserRequest;
import org.ece.blackrose.driverapp.web.DriverAppDtos.MyExpenseResponse;
import org.ece.blackrose.driverapp.web.DriverAppDtos.RejectExpenseRequest;
import org.ece.blackrose.driverapp.web.DriverAppDtos.ReviewExpenseResponse;
import org.ece.blackrose.driverapp.web.DriverAppDtos.TripEventRequest;
import org.ece.blackrose.driverapp.web.DriverAppDtos.TripResponse;
import org.ece.blackrose.driverapp.web.DriverAppDtos.UndoStepRequest;
import org.ece.blackrose.files.FileService;
import org.ece.blackrose.finance.service.SecondApprovalGuard;
import org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class DriverAppController {

  private static final String DRIVER = "hasAuthority('DRIVER_APP')";
  private static final String REVIEW = "hasAuthority('SHIPMENT_DISPATCH')";
  private static final String REVIEW_VIEW = "hasAuthority('SHIPMENT_VIEW')";

  private final DriverAppService app;
  private final DriverExpenseReviewService review;
  private final SecondApprovalGuard secondApproval;
  private final OfficeExpenseService office;

  public DriverAppController(
      DriverAppService app,
      DriverExpenseReviewService review,
      SecondApprovalGuard secondApproval,
      OfficeExpenseService office) {
    this.office = office;
    this.secondApproval = secondApproval;
    this.app = app;
    this.review = review;
  }

  @GetMapping("/api/v1/driver/trips")
  @PreAuthorize(DRIVER)
  List<TripResponse> trips() {
    return app.trips();
  }

  @PostMapping("/api/v1/driver/trips/{id}/events")
  @PreAuthorize(DRIVER)
  ClientOpResponse event(@PathVariable UUID id, @Valid @RequestBody TripEventRequest request) {
    return app.recordEvent(id, request);
  }

  @PostMapping("/api/v1/driver/trips/{id}/undo")
  @PreAuthorize(DRIVER)
  ClientOpResponse undo(@PathVariable UUID id, @Valid @RequestBody UndoStepRequest request) {
    return app.undoStep(id, request.clientId());
  }

  @PostMapping(
      path = "/api/v1/driver/trips/{id}/pod",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize(DRIVER)
  ClientOpResponse pod(
      @PathVariable UUID id,
      @RequestParam UUID clientId,
      @RequestParam(required = false) String recipientName,
      @RequestParam Instant deliveredAt,
      @RequestParam(required = false) BigDecimal latitude,
      @RequestParam(required = false) BigDecimal longitude,
      @RequestParam(required = false) String note,
      @RequestParam(required = false) MultipartFile signature,
      @RequestParam(required = false) MultipartFile photo) {
    return app.deliver(
        id, clientId, recipientName, deliveredAt, latitude, longitude, note, signature, photo);
  }

  @PostMapping(
      path = "/api/v1/driver/trips/{id}/expenses",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize(DRIVER)
  ClientOpResponse expense(
      @PathVariable UUID id,
      @RequestParam UUID clientId,
      @RequestParam CostKind kind,
      @RequestParam BigDecimal amount,
      @RequestParam String currency,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @RequestParam(required = false) String description,
      @RequestParam(required = false) String receiptNo,
      @RequestParam(name = "receipt", required = false) List<MultipartFile> receipt,
      @RequestParam(required = false) UUID resubmitOf) {
    return app.addExpense(
        id, clientId, kind, amount, currency, date, description, receiptNo, receipt, resubmitOf);
  }

  @PostMapping(
      path = "/api/v1/driver/trips/{id}/collections",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize(DRIVER)
  ClientOpResponse collection(
      @PathVariable UUID id,
      @RequestParam UUID clientId,
      @RequestParam BigDecimal amount,
      @RequestParam String currency,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @RequestParam(required = false) String note,
      @RequestParam(required = false) MultipartFile receipt) {
    return app.addCollection(id, clientId, amount, currency, date, note, receipt);
  }

  @GetMapping("/api/v1/driver/expenses")
  @PreAuthorize(DRIVER)
  List<MyExpenseResponse> myExpenses() {
    return app.myExpenseViews();
  }

  @GetMapping("/api/v1/driver/expenses/{id}/files/{fileId}")
  @PreAuthorize(DRIVER)
  ResponseEntity<byte[]> expenseFile(@PathVariable UUID id, @PathVariable UUID fileId) {
    FileService.Download download = app.expenseFile(id, fileId);
    try (var content = download.content()) {
      return ResponseEntity.ok()
          .contentType(MediaType.parseMediaType(download.file().getContentType()))
          .header(
              HttpHeaders.CONTENT_DISPOSITION,
              ContentDisposition.inline()
                  .filename(download.file().getFileName(), StandardCharsets.UTF_8)
                  .build()
                  .toString())
          .header("X-Content-Type-Options", "nosniff")
          .body(content.readAllBytes());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @PostMapping("/api/v1/driver/positions")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @PreAuthorize(DRIVER)
  void position(@Valid @RequestBody DriverPositionRequest request) {
    app.recordPosition(request);
  }

  // Ofis tarafı

  /**
   * Süzgeç: arama (sürücü, fiş no, açıklama, sefer no), durum (çoklu; boşsa PENDING), sürücü,
   * sefer, tür, iş yeri, masraf tarihi aralığı. Sıralama: date, createdAt (varsayılan azalan),
   * status, driverName.
   */
  @GetMapping("/api/v1/shipment/driver-expenses")
  @PreAuthorize(REVIEW_VIEW)
  PageResponse<ReviewExpenseResponse> reviewList(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) List<DriverExpense.Status> status,
      @RequestParam(required = false) List<UUID> driverId,
      @RequestParam(required = false) List<UUID> shipmentId,
      @RequestParam(required = false) List<CostKind> kind,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      Pageable pageable) {
    return PageResponse.from(
        review.list(
            new Filter(search, status, driverId, shipmentId, kind, branchId, from, to), pageable),
        row -> row);
  }

  /** Süzgeç alanları: status, driver, kind, branch; kendi alanı hariç diğer süzgeçlerle sayılır. */
  @GetMapping("/api/v1/shipment/driver-expenses/facets")
  @PreAuthorize(REVIEW_VIEW)
  List<ExpenseFacet> reviewFacets(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) List<DriverExpense.Status> status,
      @RequestParam(required = false) List<UUID> driverId,
      @RequestParam(required = false) List<UUID> shipmentId,
      @RequestParam(required = false) List<CostKind> kind,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) String facet,
      @RequestParam(required = false) String q) {
    return review.facets(
        new Filter(search, status, driverId, shipmentId, kind, branchId, from, to), facet, q);
  }

  /**
   * Ofisten sürücü adına masraf (kanal OFFICE/PHONE); onaya düşer. {@code approve=true} ile aynı
   * işlemde onaylanır ve isteğe bağlı paylar kaydedilir ({@link OfficeExpenseService}).
   */
  @PostMapping("/api/v1/shipment/driver-expenses")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(REVIEW)
  ReviewExpenseResponse createForDriver(@Valid @RequestBody CreateDriverExpenseRequest request) {
    return office.create(request);
  }

  /** Gövde isteğe bağlı; {@code withoutTrip=true} kapalı/iptal seferde sefersiz onaylar. */
  @PostMapping("/api/v1/shipment/driver-expenses/{id}/approve")
  @PreAuthorize(REVIEW)
  ReviewExpenseResponse approve(
      @PathVariable UUID id, @RequestBody(required = false) ApproveExpenseRequest request) {
    // İkinci onay düzeyi açıkken onay yalnız Ödeme Onay kutusunda (409 APPROVAL_INBOX_REQUIRED).
    secondApproval.requireInboxForExpense(id);
    return review.approve(id, request != null && Boolean.TRUE.equals(request.withoutTrip()));
  }

  @PostMapping("/api/v1/shipment/driver-expenses/{id}/reject")
  @PreAuthorize(REVIEW)
  ReviewExpenseResponse reject(
      @PathVariable UUID id, @Valid @RequestBody RejectExpenseRequest request) {
    return review.reject(id, request.note());
  }

  @GetMapping("/api/v1/fleet/drivers/{id}/user")
  @PreAuthorize("hasAuthority('FLEET_VIEW')")
  DriverUserResponse linkedUser(@PathVariable UUID id) {
    return new DriverUserResponse(review.linkedEmail(id));
  }

  @PutMapping("/api/v1/fleet/drivers/{id}/user")
  @PreAuthorize("hasAuthority('FLEET_EDIT')")
  DriverUserResponse link(
      @PathVariable UUID id, @Valid @RequestBody LinkDriverUserRequest request) {
    return new DriverUserResponse(review.link(id, request.email()));
  }
}
