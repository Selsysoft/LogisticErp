package org.ece.blackrose.personnel.payroll;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.personnel.payroll.PayrollDtos.AccrualChangeRequest;
import org.ece.blackrose.personnel.payroll.PayrollDtos.AccrualResponse;
import org.ece.blackrose.personnel.payroll.PayrollDtos.AccrueRequest;
import org.ece.blackrose.personnel.payroll.PayrollDtos.PaymentRequest;
import org.ece.blackrose.personnel.payroll.PayrollDtos.PaymentResponse;
import org.ece.blackrose.personnel.payroll.PayrollDtos.PaymentReverseRequest;
import org.ece.blackrose.personnel.payroll.PayrollDtos.PayrollRow;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Maaş hesapla, tahakkuk ve ödeme (P8-B2). Liste PAYROLL_VIEW, yazma PAYROLL_MANAGE; ikisi de
 * korumalı izindir (yalnız sahip verir).
 */
@RestController
@RequestMapping("/api/v1/personnel/payroll")
public class PayrollController {

  private static final String VIEW = "hasAuthority('PAYROLL_VIEW')";
  private static final String MANAGE = "hasAuthority('PAYROLL_MANAGE')";

  private final PayrollService payroll;

  public PayrollController(PayrollService payroll) {
    this.payroll = payroll;
  }

  /** Dönem bordrosu: resmi, elden, kesinti, avans mahsubu, prim, ödenen, kalan, durum. */
  @GetMapping
  @PreAuthorize(VIEW)
  List<PayrollRow> list(
      @RequestParam String period,
      @RequestParam(required = false) String search,
      @RequestParam(required = false) List<UUID> companyId,
      @RequestParam(required = false) List<UUID> branchId) {
    return payroll.list(period, search, companyId, branchId);
  }

  /** "Maaş hesapla": her personel için iki parça tahakkuk; ikinci çağrı mevcut satırları döner. */
  @PostMapping("/accruals")
  @PreAuthorize(MANAGE)
  List<AccrualResponse> accrue(@Valid @RequestBody AccrueRequest request) {
    return payroll.accrue(request);
  }

  /** O ay için tutar değişimi: ters kayıt + yeni satır. */
  @PutMapping("/accruals/{id}")
  @PreAuthorize(MANAGE)
  AccrualResponse change(@PathVariable UUID id, @Valid @RequestBody AccrualChangeRequest request) {
    return payroll.change(id, request);
  }

  /** Parça ödemesi; {@code Idempotency-Key} çift gönderimde aynı kaydı döner. */
  @PostMapping("/payments")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(MANAGE)
  PaymentResponse pay(
      @Valid @RequestBody PaymentRequest request,
      @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey) {
    return payroll.pay(request, idempotencyKey);
  }

  /** Ödemenin geri alınması (settlement'lı ya da kasadan çıkışı 0 olan ödeme). */
  @PostMapping("/payments/{id}/reverse")
  @PreAuthorize(MANAGE)
  PaymentResponse reverse(
      @PathVariable UUID id, @Valid @RequestBody PaymentReverseRequest request) {
    return payroll.reversePayment(id, request);
  }
}
