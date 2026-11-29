package org.ece.blackrose.finance.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.ece.blackrose.finance.service.AccountFxConversionService;
import org.ece.blackrose.finance.web.AccountFxConversionDtos.ConversionRequest;
import org.ece.blackrose.finance.web.AccountFxConversionDtos.ConversionResponse;
import org.ece.blackrose.finance.web.AccountFxConversionDtos.ReverseRequest;
import org.ece.blackrose.organization.BranchScopeService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Cari döviz çevirme belgesi (P9-B7, 11.35): oluştur, görüntüle, ters kayıtla iptal. */
@RestController
@Validated
@RequestMapping("/api/v1/finance")
public class AccountFxConversionController {

  private static final String VIEW = "hasAuthority('FINANCE_VIEW')";
  private static final String POST = "hasAuthority('FINANCE_PAYMENT_CREATE')";
  private static final String IDEMPOTENCY_HEADER = "Idempotency-Key";

  private final AccountFxConversionService conversions;
  private final BranchScopeService scope;

  public AccountFxConversionController(
      AccountFxConversionService conversions, BranchScopeService scope) {
    this.conversions = conversions;
    this.scope = scope;
  }

  /** Aynı {@code Idempotency-Key} ile tekrar 201 ve aynı belge. */
  @PostMapping("/accounts/{id}/fx-conversions")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(POST)
  ConversionResponse create(
      @PathVariable UUID id,
      @Valid @RequestBody ConversionRequest request,
      @RequestHeader(name = IDEMPOTENCY_HEADER, required = false) @Size(max = 100)
          String idempotencyKey) {
    scope.requireNew(request.branchId());
    String key = idempotencyKey == null || idempotencyKey.isBlank() ? null : idempotencyKey;
    return ConversionResponse.of(conversions.create(id, request, key));
  }

  @GetMapping("/fx-conversions/{id}")
  @PreAuthorize(VIEW)
  ConversionResponse get(@PathVariable UUID id) {
    return ConversionResponse.of(conversions.get(id));
  }

  @PostMapping("/fx-conversions/{id}/reverse")
  @PreAuthorize(POST)
  ConversionResponse reverse(@PathVariable UUID id, @Valid @RequestBody ReverseRequest request) {
    return ConversionResponse.of(conversions.reverse(id, request.date(), request.reason()));
  }
}
