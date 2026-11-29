package org.ece.blackrose.finance.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.finance.domain.FinanceTypes.AllocationTargetType;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementType;
import org.ece.blackrose.finance.repository.SettlementQueryRepository;
import org.ece.blackrose.finance.web.FinanceDtos.AllocationRequest;
import org.ece.blackrose.finance.web.FinanceDtos.SettlementRequest;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.springframework.stereotype.Component;

/**
 * Otomatik fatura eşleştirme (P9-B7, 11.5; ZTO tahsilat modalının mantığı): ödeme/tahsilat tutarı
 * carinin kaydın şirketindeki, aynı para birimindeki açık kalemlerine EN ESKİ VADEDEN dağıtılır
 * (açık kalem sırası {@code GET /settlements/open-invoices} ile aynı). Kalanı biten fatura eşleşme
 * toplamıyla kapanır ("ödendi"); fazla tutar eşleşmesiz kalır. Eşleşme bilgi amaçlıdır ve {@link
 * SettlementAllocationService#validate} ile doğrulanır; defter yazılmaz.
 */
@Component
public class OldestDueAllocator {

  /** Açık kalem: tür, kimlik, eşleşebilir kalan. */
  public record OpenItem(AllocationTargetType type, UUID id, BigDecimal remaining) {}

  private final SettlementQueryRepository queries;
  private final CompanyResolver companies;
  private final BranchScopeService scope;

  public OldestDueAllocator(
      SettlementQueryRepository queries, CompanyResolver companies, BranchScopeService scope) {
    this.queries = queries;
    this.companies = companies;
    this.scope = scope;
  }

  /**
   * Eşleştirmesiz ve carili istekte açık kalemleri en eski vadeden doldurur; aksi hâlde isteği
   * değiştirmez (elle verilen eşleştirme korunur).
   */
  public SettlementRequest fill(SettlementType type, SettlementRequest request) {
    if (request.accountId() == null
        || (request.allocations() != null && !request.allocations().isEmpty())) {
      return request;
    }
    UUID companyId = companies.companyOf(request.branchId());
    BranchFilter filter = scope.filter(companyId, null);
    List<OpenItem> open =
        queries
            .openInvoices(
                SettlementAllocationService.requiredSide(type).name(),
                request.accountId(),
                companyId,
                request.money().currency(),
                filter.allBranches(),
                filter.branchIds(),
                SettlementAllocationService.NO_SETTLEMENT,
                SettlementQueryService.OPEN_INVOICE_LIMIT)
            .stream()
            .map(
                row ->
                    new OpenItem(
                        AllocationTargetType.valueOf(row.getTargetType()),
                        row.getId(),
                        row.getRemaining()))
            .toList();
    List<AllocationRequest> lines = distribute(open, request.money().amount());
    if (lines.isEmpty()) {
      return request;
    }
    return new SettlementRequest(
        request.method(),
        request.accountId(),
        request.branchId(),
        request.fundAccountId(),
        request.expenseItemId(),
        request.instrumentId(),
        request.instrument(),
        request.money(),
        request.date(),
        request.description(),
        request.exchangeRate(),
        request.confirmWarnings(),
        request.documentNo(),
        request.channel(),
        request.counterpartyBankAccountId(),
        lines);
  }

  /** Sıralı kalemlere tutarı sırayla dağıtır; kalanı sıfır olan kalem atlanır. */
  static List<AllocationRequest> distribute(List<OpenItem> open, BigDecimal amount) {
    List<AllocationRequest> lines = new ArrayList<>();
    BigDecimal left = amount;
    for (OpenItem item : open) {
      if (left.signum() <= 0) {
        break;
      }
      if (item.remaining().signum() <= 0) {
        continue;
      }
      BigDecimal part = item.remaining().min(left);
      lines.add(new AllocationRequest(item.type(), item.id(), part));
      left = left.subtract(part);
    }
    return lines;
  }
}
