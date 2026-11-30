package org.ece.blackrose.finance.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.finance.domain.ExchangeRate;
import org.ece.blackrose.finance.repository.FinanceAnalysisRepository;
import org.ece.blackrose.finance.repository.FinanceAnalysisRepository.CollectionItem;
import org.ece.blackrose.finance.repository.FinanceAnalysisRepository.ExpenseItemRow;
import org.ece.blackrose.finance.repository.FinanceAnalysisRepository.ExpenseRow;
import org.ece.blackrose.finance.repository.FinanceAnalysisRepository.IntercompanyBalance;
import org.ece.blackrose.finance.repository.FinanceAnalysisRepository.PolicyVehicle;
import org.ece.blackrose.finance.repository.FinanceReportRepositories;
import org.ece.blackrose.finance.repository.FinanceReportRepositories.PositionItem;
import org.ece.blackrose.finance.repository.FinanceRepositories.ExchangeRateRepository;
import org.ece.blackrose.finance.repository.LedgerConsistencyRepository;
import org.ece.blackrose.finance.repository.LedgerConsistencyRepository.Rule;
import org.ece.blackrose.finance.repository.LedgerConsistencyRepository.Sample;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.AllExpenseRowResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.AllExpensesResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.CollectionPerformanceResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.CollectionPerformanceRowResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.ConsistencyReportResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.ConsistencyRuleResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.ConsistencySampleResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.ExpenseDistributionResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.ExpenseDistributionRowResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.IntercompanyReconciliationResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.IntercompanyReconciliationRowResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.PositionSummaryResponse;
import org.ece.blackrose.finance.web.FinanceAnalysisDtos.PositionSummaryRowResponse;
import org.ece.blackrose.fleet.policy.PolicyAllocationService;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.reporting.service.TableDownload;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * P11-B7 finans analiz raporları: R.51 tahsilat performansı/DSO, R.56 döviz pozisyonu ve hızlı
 * bakiye özeti, R.58 genel gider dağılımı, R.59 şirketler arası mutabakat, R.88 tutarlılık denetimi
 * ve birleşik "Tüm masraflar". Salt okumadır; rakamlar defter ({@code account_transaction}, {@code
 * fund_transaction}) ve kaynak belgelerden hesaplanır, saklı bakiye yok. Para alanları {@link
 * FinancialMask} ile sunucuda null; kapsam {@link BranchScopeService#filter}. R.59 ve R.88 kiracı
 * genelidir (LIMITED'e kapalı).
 */
@Service
@Transactional(readOnly = true)
public class FinanceAnalysisService {

  static final int SAMPLE_LIMIT = 20;
  static final String MANAGE = "FINANCE_MANAGE";

  /** Birleşik masraf listesinin kaynakları. */
  static final Set<String> SOURCES =
      Set.of("TRIP_COST", "EXPENSE", "VEHICLE_EXPENSE", "POLICY_SHARE");

  static final String POLICY_SHARE = "POLICY_SHARE";

  private static final String TRY = ExchangeRateService.LOCAL_CURRENCY;
  private static final BigDecimal HUNDRED = new BigDecimal("100");
  private static final BigDecimal TOLERANCE = new BigDecimal("0.005");

  private final FinanceAnalysisRepository analysis;
  private final LedgerConsistencyRepository consistency;
  private final FinanceReportRepositories reports;
  private final ExchangeRateRepository rateRows;
  private final PolicyAllocationService policies;
  private final AccountAccess access;
  private final BranchScopeService scope;
  private final TenantClock clock;

  public FinanceAnalysisService(
      FinanceAnalysisRepository analysis,
      LedgerConsistencyRepository consistency,
      FinanceReportRepositories reports,
      ExchangeRateRepository rateRows,
      PolicyAllocationService policies,
      AccountAccess access,
      BranchScopeService scope,
      TenantClock clock) {
    this.analysis = analysis;
    this.consistency = consistency;
    this.reports = reports;
    this.rateRows = rateRows;
    this.policies = policies;
    this.access = access;
    this.scope = scope;
    this.clock = clock;
  }

  // --- R.51

  /**
   * Müşteri × para birimi dönem faturası, tahsilatı ve dönem sonu açık alacağı; gün ölçüleri
   * faturaya eşleşen tahsilat tutarıyla ağırlıklı. DSO = açık alacak ÷ dönem faturası × gün.
   */
  public CollectionPerformanceResponse collectionPerformance(
      LocalDate from, LocalDate to, UUID accountId, UUID companyId, List<UUID> branchIds) {
    LocalDate end = to == null ? clock.today() : to;
    LocalDate start = from == null ? end.withDayOfMonth(1) : from;
    requirePeriod(start, end);
    BranchFilter filter = scope.filter(companyId, branchIds);
    if (accountId != null) {
      access.readable(accountId);
    }
    int days = (int) ChronoUnit.DAYS.between(start, end) + 1;
    List<CollectionPerformanceRowResponse> rows = new ArrayList<>();
    for (CollectionItem c : analysis.collectionPerformance(filter, start, end, accountId)) {
      BigDecimal open = c.balance().max(BigDecimal.ZERO);
      BigDecimal dso =
          c.invoiced().signum() > 0
              ? open.multiply(BigDecimal.valueOf(days))
                  .divide(c.invoiced(), 1, RoundingMode.HALF_UP)
              : null;
      rows.add(
          new CollectionPerformanceRowResponse(
              c.accountId(),
              c.accountCode(),
              c.accountName(),
              c.currency(),
              FinancialMask.value(c.invoiced()),
              FinancialMask.value(c.collected()),
              FinancialMask.value(c.balance()),
              FinancialMask.value(c.weight()),
              ratio(c.weightedTermDays(), c.termWeight(), 1),
              ratio(c.weightedCollectionDays(), c.weight(), 1),
              ratio(c.weightedDelayDays(), c.dueWeight(), 1),
              c.lateCount(),
              ratio(c.onTime().multiply(HUNDRED), c.dueWeight(), 1),
              dso));
    }
    return new CollectionPerformanceResponse(start, end, days, rows);
  }

  // --- R.56

  /**
   * Para birimi başına banka/kasa, brüt alacak ve borç (bugün), net ve son TCMB kuruyla TL
   * karşılığı; kuru olmayan para birimi toplam dışında kalır ({@code missingRate}).
   */
  public PositionSummaryResponse positionSummary(UUID companyId, List<UUID> branchIds) {
    BranchFilter filter = scope.filter(companyId, branchIds);
    LocalDate today = clock.today();
    Map<String, BigDecimal> rates = new HashMap<>();
    LocalDate rateDate = null;
    for (ExchangeRate rate : rateRows.findLatestOnOrBefore(today)) {
      rates.put(rate.getCurrency(), rate.getRate());
      if (rateDate == null || rate.getRateDate().isAfter(rateDate)) {
        rateDate = rate.getRateDate();
      }
    }
    List<PositionItem> items =
        new ArrayList<>(reports.currencyPosition(filter, companyId == null, false));
    items.sort(Comparator.comparing(PositionItem::currency, FinanceReportService.CURRENCY_ORDER));
    List<PositionSummaryRowResponse> rows = new ArrayList<>();
    BigDecimal total = BigDecimal.ZERO;
    boolean missing = false;
    for (PositionItem item : items) {
      BigDecimal net = item.cash().add(item.receivable()).subtract(item.payable());
      BigDecimal rate = TRY.equals(item.currency()) ? BigDecimal.ONE : rates.get(item.currency());
      BigDecimal netTl = null;
      if (rate == null) {
        missing = true;
      } else {
        netTl = net.multiply(rate).setScale(2, RoundingMode.HALF_UP);
        total = total.add(netTl);
      }
      rows.add(
          new PositionSummaryRowResponse(
              item.currency(),
              FinancialMask.value(item.cash()),
              FinancialMask.value(item.receivable()),
              FinancialMask.value(item.payable()),
              FinancialMask.value(net),
              rate,
              FinancialMask.value(netTl)));
    }
    return new PositionSummaryResponse(today, rateDate, rows, FinancialMask.value(total), missing);
  }

  // --- R.58

  /**
   * Kayıtlı genel giderlerin kalem × şirket × şube dağılımı (TL); önceki dönem aynı uzunlukta hemen
   * öncesidir. Ciro oranı, dönemin KDV hariç kesilmiş fatura cirosuna göredir.
   */
  public ExpenseDistributionResponse expenseDistribution(
      LocalDate from, LocalDate to, UUID companyId, List<UUID> branchIds) {
    LocalDate end = to == null ? clock.today() : to;
    LocalDate start = from == null ? end.withDayOfMonth(1) : from;
    requirePeriod(start, end);
    BranchFilter filter = scope.filter(companyId, branchIds);
    long days = ChronoUnit.DAYS.between(start, end) + 1;
    LocalDate prevTo = start.minusDays(1);
    LocalDate prevFrom = prevTo.minusDays(days - 1);
    BigDecimal revenue = analysis.revenue(filter, start, end);
    List<ExpenseDistributionRowResponse> rows = new ArrayList<>();
    for (ExpenseItemRow r : analysis.expenseDistribution(filter, start, end, prevFrom, prevTo)) {
      BigDecimal ratio =
          revenue.signum() > 0
              ? r.netTl().multiply(HUNDRED).divide(revenue, 2, RoundingMode.HALF_UP)
              : null;
      rows.add(
          new ExpenseDistributionRowResponse(
              r.expenseItemId(),
              r.itemCode(),
              r.itemName(),
              r.typeName(),
              r.companyId(),
              r.companyName(),
              r.branchId(),
              r.branchName(),
              FinancialMask.value(r.netTl()),
              FinancialMask.value(r.vatTl()),
              FinancialMask.value(r.totalTl()),
              FinancialMask.value(r.previousNetTl()),
              FinancialMask.value(r.netTl().subtract(r.previousNetTl())),
              FinancialMask.value(ratio)));
    }
    return new ExpenseDistributionResponse(
        start, end, prevFrom, prevTo, FinancialMask.value(revenue), rows);
  }

  // --- R.59

  /**
   * Şirket çifti × para birimi karşılıklı grup carisi bakiyeleri; mutabakatta toplamları sıfırdır.
   * Kiracı geneli rapordur (LIMITED'e kapalı).
   */
  public IntercompanyReconciliationResponse intercompany(LocalDate asOf) {
    scope.requireAll("intercompany");
    LocalDate date = asOf == null ? clock.today() : asOf;
    Map<UUID, String> names = new HashMap<>();
    for (Object[] c : analysis.companyNames()) {
      names.put(UUID.fromString(c[0].toString()), c[1] == null ? null : c[1].toString());
    }
    Map<String, BigDecimal[]> pairs = new LinkedHashMap<>();
    Map<String, Object[]> keys = new HashMap<>();
    for (IntercompanyBalance b : analysis.intercompanyBalances(date)) {
      boolean first = b.companyId().toString().compareTo(b.counterpartyId().toString()) < 0;
      UUID left = first ? b.companyId() : b.counterpartyId();
      UUID right = first ? b.counterpartyId() : b.companyId();
      String key = left + "|" + right + "|" + b.currency();
      keys.putIfAbsent(key, new Object[] {left, right, b.currency()});
      BigDecimal[] sums =
          pairs.computeIfAbsent(key, k -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
      sums[first ? 0 : 1] = sums[first ? 0 : 1].add(b.balance());
    }
    List<IntercompanyReconciliationRowResponse> rows = new ArrayList<>();
    pairs.forEach(
        (key, sums) -> {
          Object[] k = keys.get(key);
          UUID left = (UUID) k[0];
          UUID right = (UUID) k[1];
          BigDecimal difference = sums[0].add(sums[1]);
          rows.add(
              new IntercompanyReconciliationRowResponse(
                  left,
                  names.get(left),
                  right,
                  names.get(right),
                  (String) k[2],
                  FinancialMask.value(sums[0]),
                  FinancialMask.value(sums[1]),
                  FinancialMask.value(difference),
                  difference.abs().compareTo(TOLERANCE) < 0));
        });
    rows.sort(
        Comparator.comparing(
                (IntercompanyReconciliationRowResponse r) ->
                    r.companyName() == null ? "" : r.companyName())
            .thenComparing(r -> r.counterpartyName() == null ? "" : r.counterpartyName())
            .thenComparing(
                IntercompanyReconciliationRowResponse::currency,
                FinanceReportService.CURRENCY_ORDER));
    return new IntercompanyReconciliationResponse(date, rows);
  }

  // --- R.88

  /**
   * Kural başına sorunlu kayıt sayısı ve en çok {@value #SAMPLE_LIMIT} örnek. Salt okumadır; hiçbir
   * kaydı düzeltmez. {@code FINANCE_MANAGE} ve tüm iş yerleri gerekir. Bilgi kuralları ({@link
   * Rule#informational()}) toplam sorun sayısına girmez.
   */
  public ConsistencyReportResponse consistency() {
    requireAuthority(MANAGE);
    scope.requireAll("consistency");
    long total = 0;
    List<ConsistencyRuleResponse> rules = new ArrayList<>();
    for (Rule rule : LedgerConsistencyRepository.RULES) {
      long count = consistency.count(rule);
      if (!rule.informational()) {
        total += count;
      }
      List<ConsistencySampleResponse> samples =
          count == 0
              ? List.of()
              : consistency.samples(rule, SAMPLE_LIMIT).stream().map(this::sample).toList();
      rules.add(new ConsistencyRuleResponse(rule.code(), rule.title(), count, samples));
    }
    return new ConsistencyReportResponse(total, SAMPLE_LIMIT, rules);
  }

  private ConsistencySampleResponse sample(Sample s) {
    return new ConsistencySampleResponse(
        s.table(),
        s.id(),
        s.sourceType(),
        s.sourceId(),
        s.companyId(),
        s.date(),
        FinancialMask.value(s.amount()),
        s.currency());
  }

  // --- Tüm masraflar

  /**
   * Sefer gideri (onaylı), genel gider (kayıtlı), araç gideri (poliçe ödemesi hariç) ve poliçe payı
   * (dönem aylarına düşen pay; araç başına ay) tek listede. {@code source} boşsa tümü; yanlış
   * kaynak 400 {@code SOURCE_INVALID}. En çok {@link TableDownload#MAX_ROWS} satır.
   */
  public AllExpensesResponse allExpenses(
      LocalDate from, LocalDate to, String source, UUID companyId, List<UUID> branchIds) {
    String kind =
        source == null || source.isBlank() ? null : source.trim().toUpperCase(Locale.ROOT);
    if (kind != null && !SOURCES.contains(kind)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "SOURCE_INVALID", "Masraf kaynağı tanınmıyor.");
    }
    LocalDate end = to == null ? clock.today() : to;
    LocalDate start = from == null ? end.withDayOfMonth(1) : from;
    requirePeriod(start, end);
    BranchFilter filter = scope.filter(companyId, branchIds);
    List<ExpenseRow> rows = new ArrayList<>();
    if (!POLICY_SHARE.equals(kind)) {
      rows.addAll(analysis.allExpenses(filter, start, end, kind, TableDownload.MAX_ROWS + 1));
    }
    if (kind == null || POLICY_SHARE.equals(kind)) {
      rows.addAll(policyShares(filter, start, end));
    }
    TableDownload.requireWithinLimit(rows.size());
    rows.sort(
        Comparator.comparing(ExpenseRow::date, Comparator.reverseOrder())
            .thenComparing(ExpenseRow::source)
            .thenComparing(r -> r.id().toString()));
    BigDecimal total = BigDecimal.ZERO;
    List<AllExpenseRowResponse> result = new ArrayList<>();
    for (ExpenseRow r : rows) {
      total = total.add(r.totalTl());
      result.add(
          new AllExpenseRowResponse(
              r.source(),
              r.id(),
              r.date(),
              r.companyId(),
              r.branchId(),
              r.branchName(),
              r.category(),
              r.reference(),
              r.description(),
              r.currency(),
              FinancialMask.value(r.netTl()),
              FinancialMask.value(r.vatTl()),
              FinancialMask.value(r.totalTl()),
              link(r)));
    }
    return new AllExpensesResponse(start, end, result, FinancialMask.value(total));
  }

  private List<ExpenseRow> policyShares(BranchFilter filter, LocalDate from, LocalDate to) {
    List<ExpenseRow> rows = new ArrayList<>();
    YearMonth first = YearMonth.from(from);
    YearMonth last = YearMonth.from(to);
    for (PolicyVehicle v : analysis.policyVehicles(filter, from, to)) {
      policies
          .monthly(v.vehicleId(), first, last)
          .forEach(
              (month, amount) -> {
                if (amount.signum() != 0) {
                  LocalDate day = month.atEndOfMonth().isAfter(to) ? to : month.atEndOfMonth();
                  rows.add(
                      new ExpenseRow(
                          POLICY_SHARE,
                          v.vehicleId(),
                          day,
                          v.companyId(),
                          v.branchId(),
                          v.branchName(),
                          "POLICY",
                          v.plate(),
                          month.toString(),
                          TRY,
                          amount,
                          BigDecimal.ZERO,
                          amount,
                          v.vehicleId()));
                }
              });
    }
    return rows;
  }

  /** Kaynağın ön yüz yolu. */
  static String link(ExpenseRow r) {
    return switch (r.source()) {
      case "TRIP_COST" -> "/operations/shipments/" + r.refId();
      case "EXPENSE" -> "/zto-finans/genel-masraflar/kalem/" + r.refId();
      default -> "/fleet/vehicles/" + r.refId();
    };
  }

  // --- ortak

  /** Dışa aktarımda CONSISTENCY raporu için yönetici izni. */
  static void requireAuthority(String authority) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    boolean granted =
        auth != null
            && auth.getAuthorities().stream().anyMatch(a -> authority.equals(a.getAuthority()));
    if (!granted) {
      throw new BusinessException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Bu rapor için yetkiniz yok.");
    }
  }

  static void requirePeriod(LocalDate from, LocalDate to) {
    if (to.isBefore(from)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PERIOD_INVALID", "Bitiş tarihi başlangıçtan önce olamaz.");
    }
    if (from.plusDays(FinanceReportService.MAX_PERIOD_DAYS).isBefore(to)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PERIOD_TOO_LONG", "Rapor dönemi en çok 5 yıl olabilir.");
    }
  }

  /** {@code value ÷ weight} (ağırlık sıfırsa null). */
  static BigDecimal ratio(BigDecimal value, BigDecimal weight, int scale) {
    return weight == null || weight.signum() == 0
        ? null
        : value.divide(weight, scale, RoundingMode.HALF_UP);
  }
}
