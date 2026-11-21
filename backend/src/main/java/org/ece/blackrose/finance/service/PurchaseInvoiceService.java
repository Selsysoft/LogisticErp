package org.ece.blackrose.finance.service;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.ListFilters;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.ece.blackrose.finance.domain.FinanceTypes.InvoiceStatus;
import org.ece.blackrose.finance.domain.FinanceTypes.PlanStatus;
import org.ece.blackrose.finance.domain.PaymentPlan;
import org.ece.blackrose.finance.domain.PurchaseInvoice;
import org.ece.blackrose.finance.repository.FinanceRepositories.PaymentPlanRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.PurchaseInvoiceRepository;
import org.ece.blackrose.finance.service.LedgerService.Posting;
import org.ece.blackrose.finance.web.FinanceDtos.CreatePlanRequest;
import org.ece.blackrose.finance.web.FinanceDtos.CreatePurchaseInvoiceRequest;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Tedarikçi/taşeron faturası: tedarikçi carisine ALACAK yazar ve taslak ödeme planı açar. */
@Service
public class PurchaseInvoiceService {

  private static final String SOURCE_INVOICE = "PURCHASE_INVOICE";

  private final PurchaseInvoiceRepository invoices;
  private final PaymentPlanRepository planRepository;
  private final PaymentPlanService plans;
  private final CompanyResolver companies;
  private final LedgerService ledger;
  private final BranchScopeService scope;
  private final AccountAccess access;
  private final CompanyIdentityRule identityRule;

  public PurchaseInvoiceService(
      PurchaseInvoiceRepository invoices,
      PaymentPlanRepository planRepository,
      PaymentPlanService plans,
      LedgerService ledger,
      CompanyResolver companies,
      BranchScopeService scope,
      AccountAccess access,
      CompanyIdentityRule identityRule) {
    this.scope = scope;
    this.access = access;
    this.identityRule = identityRule;
    this.companies = companies;
    this.invoices = invoices;
    this.planRepository = planRepository;
    this.plans = plans;
    this.ledger = ledger;
  }

  @Transactional(readOnly = true)
  /**
   * Alış faturası listesi süzgeci (Paket 4 düzeltmesi). {@code companyId} aktif şirkettir (12.1a);
   * {@code companyIds} kart süzgecidir. İstenen iş yerleri kullanıcının kapsamında olmalıdır (aksi
   * halde 403). Tarih aralığı fatura tarihine uygulanır.
   */
  @Schema(name = "PurchaseInvoiceServiceListQuery")
  public record ListQuery(
      UUID companyId,
      List<InvoiceStatus> statuses,
      List<UUID> accountIds,
      List<UUID> branchIds,
      List<UUID> companyIds,
      LocalDate from,
      LocalDate to,
      String search) {}

  public Page<PurchaseInvoice> list(ListQuery query, Pageable pageable) {
    return invoices.search(
        scope.filter(query.companyId(), query.branchIds()),
        query.statuses(),
        query.accountIds(),
        query.companyIds(),
        query.from(),
        query.to(),
        ListFilters.likeTerm(query.search()),
        pageable);
  }

  @Transactional
  public PurchaseInvoice create(CreatePurchaseInvoiceRequest request) {
    if (!request.net().currency().equals(request.vat().currency())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "CURRENCY_MISMATCH", "Net ve KDV aynı para biriminde olmalıdır.");
    }
    if (invoices.findByAccountIdAndNumber(request.accountId(), request.number()).isPresent()) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "INVOICE_NUMBER_TAKEN", "Bu fatura zaten kayıtlı.");
    }
    UUID companyId = companies.companyOf(request.branchId());
    // Kullanıcı girişli belge: pasif cari 422, cari–şirket kimlik kuralı (12.1 §3.1).
    identityRule.require(access.usableLocked(request.accountId()), companyId);
    PurchaseInvoice invoice =
        invoices.save(
            new PurchaseInvoice(
                request.accountId(),
                request.branchId(),
                companyId,
                request.number(),
                request.invoiceDate(),
                request.dueDate(),
                request.net(),
                request.vat(),
                request.description()));
    ledger.post(
        new Posting(
            request.accountId(),
            request.branchId(),
            Direction.CREDIT,
            invoice.getTotal(),
            request.invoiceDate(),
            "Fatura " + request.number(),
            SOURCE_INVOICE,
            invoice.getId(),
            request.exchangeRate()));
    plans.create(
        new CreatePlanRequest(
            request.accountId(),
            request.branchId(),
            invoice.getTotal(),
            request.dueDate(),
            "Fatura " + request.number()),
        invoice.getId());
    return invoice;
  }

  /** Ödenmiş faturanın iptali önce ödemenin çözülmesini gerektirir, bu yüzden reddedilir. */
  @Transactional
  public PurchaseInvoice cancel(UUID id, LocalDate date) {
    PurchaseInvoice invoice =
        invoices
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "INVOICE_NOT_FOUND", "Fatura bulunamadı."));
    scope.requireVisible(invoice.getBranchId());
    if (invoice.getStatus() == InvoiceStatus.CANCELLED) {
      return invoice;
    }
    for (PaymentPlan plan : planRepository.findByPurchaseInvoiceId(id)) {
      if (plan.getStatus() == PlanStatus.PAID) {
        throw new BusinessException(
            HttpStatus.CONFLICT, "INVOICE_PAID", "Ödenmiş fatura iptal edilemez.");
      }
      if (plan.getStatus() != PlanStatus.CANCELLED) {
        plans.cancel(plan.getId(), "Fatura iptali");
      }
    }
    ledger.reverseSource(SOURCE_INVOICE, id, date, "Fatura iptali " + invoice.getNumber());
    invoice.cancel();
    return invoice;
  }
}
