package org.ece.blackrose.finance.web;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.finance.service.AccountReconciliationService;
import org.ece.blackrose.finance.service.AccountReconciliationService.Pdf;
import org.ece.blackrose.finance.web.AccountReconciliationDtos.AnswerRequest;
import org.ece.blackrose.finance.web.AccountReconciliationDtos.CreateRequest;
import org.ece.blackrose.finance.web.AccountReconciliationDtos.Response;
import org.ece.blackrose.finance.web.AccountReconciliationDtos.SendRequest;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Cari mutabakat formu (P3 K8, DA 11.11). Görüntüleme {@code FINANCE_VIEW}; düzenleme, gönderme ve
 * yanıt işaretleme cari hareketi yazan {@code FINANCE_PAYMENT_CREATE}. Belge tutar içerdiğinden
 * PDF, oluşturma ve gönderme ayrıca {@code FINANCIAL_VIEW} ister.
 */
@RestController
@RequestMapping("/api/v1/finance")
public class AccountReconciliationController {

  private static final String VIEW = "hasAuthority('FINANCE_VIEW')";
  private static final String PDF =
      "hasAuthority('FINANCE_VIEW') and hasAuthority('FINANCIAL_VIEW')";
  private static final String WRITE =
      "hasAuthority('FINANCE_PAYMENT_CREATE') and hasAuthority('FINANCIAL_VIEW')";
  private static final String ANSWER = "hasAuthority('FINANCE_PAYMENT_CREATE')";

  private final AccountReconciliationService service;

  public AccountReconciliationController(AccountReconciliationService service) {
    this.service = service;
  }

  @PostMapping("/accounts/{id}/reconciliations")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(WRITE)
  List<Response> create(@PathVariable UUID id, @Valid @RequestBody CreateRequest request) {
    return service.create(id, request);
  }

  @GetMapping("/accounts/{id}/reconciliations")
  @PreAuthorize(VIEW)
  List<Response> list(@PathVariable UUID id) {
    return service.list(id);
  }

  @GetMapping("/reconciliations/{id}/pdf")
  @PreAuthorize(PDF)
  ResponseEntity<byte[]> pdf(@PathVariable UUID id) {
    Pdf pdf = service.pdf(id);
    return ResponseEntity.ok()
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment().filename(pdf.fileName()).build().toString())
        .contentType(MediaType.APPLICATION_PDF)
        .body(pdf.content());
  }

  @PostMapping("/reconciliations/{id}/send")
  @PreAuthorize(WRITE)
  Response send(@PathVariable UUID id, @Valid @RequestBody(required = false) SendRequest request) {
    return service.send(id, request == null ? null : request.email());
  }

  @PostMapping("/reconciliations/{id}/response")
  @PreAuthorize(ANSWER)
  Response answer(@PathVariable UUID id, @Valid @RequestBody AnswerRequest request) {
    return service.answer(id, request);
  }
}
