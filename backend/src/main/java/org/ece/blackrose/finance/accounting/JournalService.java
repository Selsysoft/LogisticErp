package org.ece.blackrose.finance.accounting;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.finance.accounting.AccountingDtos.Journal;
import org.ece.blackrose.finance.accounting.AccountingDtos.JournalLine;
import org.ece.blackrose.finance.accounting.AccountingRepositories.AccountingMappingRepository;
import org.ece.blackrose.finance.accounting.JournalQuery.ExpenseRow;
import org.ece.blackrose.finance.accounting.JournalQuery.PurchaseRow;
import org.ece.blackrose.finance.accounting.JournalQuery.SalesRow;
import org.ece.blackrose.finance.accounting.JournalQuery.SettlementRow;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nötr yevmiye fişi (DA 13.1 + 13.10). <b>Sistem muhasebe defteri TUTMAZ</b> (13.10 yazılı karar):
 * cari, banka/kasa ve belgeler kendi modüllerinde kalır; burada yalnız seçilen şirket ve dönem için
 * muhasebe programına aktarılacak borç/alacak satırları üretilir, hiçbir şey kaydedilmez. Hesap
 * kodları {@link AccountingAccountMapping} tablosundan (müşavir doldurur); eşlemesi olmayan tür
 * satırda kodsuz kalır ("EŞLEME YOK") ve {@code missingKinds} listesine girer.
 *
 * <p>Fiş kuralları (TL, kiracı yuvarlaması; her fiş kendi içinde dengeli):
 *
 * <ul>
 *   <li>Satış (navlun) faturası: B {@code CUSTOMER_ACCOUNT} = net + KDV − tevkifat; A {@code
 *       SALES_INVOICE} = net; A {@code VAT_OUT} = KDV − tevkifat.
 *   <li>Alış faturası: B {@code PURCHASE_INVOICE} = net; B {@code VAT_IN} = KDV; A {@code
 *       SUPPLIER_ACCOUNT} = toplam.
 *   <li>Masraf: B {@code EXPENSE_<kalem kodu>} = net + diğer vergi; B {@code VAT_IN} = KDV −
 *       tevkifat; A karşı hesap (cariye ise {@code SUPPLIER_ACCOUNT}, nakit {@code CASH}, banka
 *       {@code BANK}).
 *   <li>Tahsilat: B {@code BANK|CASH|CHECK} (yönteme göre); A {@code CUSTOMER_ACCOUNT} (carisizse
 *       {@code OTHER_INCOME}).
 *   <li>Ödeme: B {@code SUPPLIER_ACCOUNT} (carisizse gider kalemi {@code EXPENSE_<kod>}, o da yoksa
 *       {@code OTHER_EXPENSE}); A {@code BANK|CASH|CHECK}.
 * </ul>
 *
 * Elden maaş parçası (karar 37) aktarım dışıdır. Programın (Luca/Zirve/Mikro/Logo) içe aktarma
 * biçimi gelince {@link JournalExportFormat} gerçeklemesi eklenir.
 */
@Service
public class JournalService {

  static final int MAX_DAYS = 366;
  static final String TRY = ExchangeRateService.LOCAL_CURRENCY;

  private final JournalQuery query;
  private final AccountingMappingRepository mappings;
  private final ExchangeRateService rates;
  private final BranchScopeService scope;

  public JournalService(
      JournalQuery query,
      AccountingMappingRepository mappings,
      ExchangeRateService rates,
      BranchScopeService scope) {
    this.query = query;
    this.mappings = mappings;
    this.rates = rates;
    this.scope = scope;
  }

  @Transactional(readOnly = true)
  public Journal build(UUID companyId, LocalDate from, LocalDate to) {
    if (companyId == null) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "COMPANY_REQUIRED", "Şirket seçin.");
    }
    if (from == null || to == null || from.isAfter(to)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PERIOD_INVALID", "Başlangıç ve bitiş tarihi verilmelidir.");
    }
    if (ChronoUnit.DAYS.between(from, to) >= MAX_DAYS) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PERIOD_TOO_LONG", "Dönem en çok bir yıl olabilir.");
    }
    BranchFilter filter = scope.filter(companyId, null);
    Map<String, AccountingAccountMapping> byKind =
        mappings.findByCompanyIdOrderBySourceKind(companyId).stream()
            .collect(
                Collectors.toMap(AccountingAccountMapping::getSourceKind, Function.identity()));
    Builder b = new Builder(byKind);
    for (SalesRow r : query.sales(filter, from, to)) {
      BigDecimal ratio = salesRate(r, b);
      if (ratio == null) {
        continue;
      }
      BigDecimal net = r.netTl() != null ? round(r.netTl()) : tl(r.net(), ratio);
      BigDecimal vat = tl(r.vat(), ratio).subtract(tl(r.withholding(), ratio));
      String text = "Satış faturası " + r.number() + " · " + r.accountName();
      b.voucher(r.date(), r.number());
      b.debit("CUSTOMER_ACCOUNT", text, net.add(vat));
      b.credit("SALES_INVOICE", text, net);
      b.credit("VAT_OUT", text, vat);
    }
    for (PurchaseRow r : query.purchases(filter, from, to)) {
      Optional<BigDecimal> rate = rate(r.currency(), r.date());
      if (rate.isEmpty()) {
        b.warn("KUR YOK: alış faturası " + r.number() + " (" + r.currency() + ")");
        continue;
      }
      BigDecimal net = tl(r.net(), rate.get());
      BigDecimal vat = tl(r.vat(), rate.get());
      String text = "Alış faturası " + r.number() + " · " + r.accountName();
      b.voucher(r.date(), r.number());
      b.debit("PURCHASE_INVOICE", text, net);
      b.debit("VAT_IN", text, vat);
      b.credit("SUPPLIER_ACCOUNT", text, net.add(vat));
    }
    for (ExpenseRow r : query.expenses(filter, from, to)) {
      BigDecimal rate = TRY.equals(r.currency()) ? BigDecimal.ONE : r.rate();
      BigDecimal cost = tl(r.net(), rate).add(tl(r.otherTax(), rate));
      BigDecimal vat = tl(r.vat(), rate).subtract(tl(r.withholding(), rate));
      String text =
          "Masraf "
              + r.itemName()
              + (r.supplierName() == null ? "" : " · " + r.supplierName())
              + (r.description() == null ? "" : " · " + r.description());
      b.voucher(r.date(), r.number());
      b.debit("EXPENSE_" + kindPart(r.itemCode()), text, cost);
      b.debit("VAT_IN", text, vat);
      b.credit(expenseCounter(r.paymentMethod()), text, cost.add(vat));
    }
    for (SettlementRow r : query.settlements(filter, from, to)) {
      BigDecimal amount = settlementTl(r, b);
      if (amount == null) {
        continue;
      }
      String fund = fundKind(r.method());
      boolean collection = "COLLECTION".equals(r.type());
      String text =
          (collection ? "Tahsilat" : "Ödeme")
              + (r.accountName() == null ? "" : " · " + r.accountName())
              + (r.description() == null ? "" : " · " + r.description());
      b.voucher(r.date(), r.documentNo());
      if (collection) {
        b.debit(fund, text, amount);
        b.credit(r.hasAccount() ? "CUSTOMER_ACCOUNT" : "OTHER_INCOME", text, amount);
      } else {
        String counter =
            r.hasAccount()
                ? "SUPPLIER_ACCOUNT"
                : r.expenseItemCode() == null
                    ? "OTHER_EXPENSE"
                    : "EXPENSE_" + kindPart(r.expenseItemCode());
        b.debit(counter, text, amount);
        b.credit(fund, text, amount);
      }
    }
    return b.finish(companyId, from, to);
  }

  private BigDecimal salesRate(SalesRow r, Builder b) {
    if (TRY.equals(r.currency())) {
      return BigDecimal.ONE;
    }
    if (r.netTl() != null && r.net() != null && r.net().signum() != 0) {
      return r.netTl().divide(r.net(), 10, java.math.RoundingMode.HALF_UP);
    }
    Optional<BigDecimal> rate = rate(r.currency(), r.date());
    if (rate.isEmpty()) {
      b.warn("KUR YOK: satış faturası " + r.number() + " (" + r.currency() + ")");
      return null;
    }
    return rate.get();
  }

  private BigDecimal settlementTl(SettlementRow r, Builder b) {
    if (r.tl() != null) {
      return round(r.tl());
    }
    Optional<BigDecimal> rate = rate(r.currency(), r.date());
    if (rate.isEmpty()) {
      b.warn("KUR YOK: ödeme/tahsilat " + r.id() + " (" + r.currency() + ")");
      return null;
    }
    return tl(r.amount(), rate.get());
  }

  private Optional<BigDecimal> rate(String currency, LocalDate date) {
    return TRY.equals(currency) ? Optional.of(BigDecimal.ONE) : rates.findRate(currency, date);
  }

  private BigDecimal tl(BigDecimal amount, BigDecimal rate) {
    return amount == null ? BigDecimal.ZERO : rates.tlAt(amount, rate);
  }

  private BigDecimal round(BigDecimal value) {
    return rates.tlAt(value, BigDecimal.ONE);
  }

  static String fundKind(String method) {
    return switch (method) {
      case "CASH" -> "CASH";
      case "CHECK" -> "CHECK";
      default -> "BANK";
    };
  }

  static String expenseCounter(String paymentMethod) {
    return switch (paymentMethod) {
      case "CASH" -> "CASH";
      case "BANK" -> "BANK";
      default -> "SUPPLIER_ACCOUNT";
    };
  }

  /** Kalem kodu tür adına uyarlanır: büyük harf, harf/rakam dışı karakter alt çizgi. */
  static String kindPart(String code) {
    String upper =
        code == null ? "" : code.toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z0-9]", "_");
    return upper.isEmpty() ? "OTHER" : upper;
  }

  /** Satırları fiş fiş biriktirir; sıfır tutarlı satır yazılmaz. */
  static final class Builder {

    private final Map<String, AccountingAccountMapping> byKind;
    private final List<JournalLine> lines = new ArrayList<>();
    private final TreeSet<String> missing = new TreeSet<>();
    private final List<String> warnings = new ArrayList<>();
    private BigDecimal debitTotal = BigDecimal.ZERO;
    private BigDecimal creditTotal = BigDecimal.ZERO;
    private int voucherCount;
    private String voucherNo;
    private LocalDate date;
    private String documentNo;

    Builder(Map<String, AccountingAccountMapping> byKind) {
      this.byKind = byKind;
    }

    void voucher(LocalDate date, String documentNo) {
      voucherCount++;
      this.voucherNo = "YF-%05d".formatted(voucherCount);
      this.date = date;
      this.documentNo = documentNo;
    }

    void debit(String kind, String text, BigDecimal amount) {
      add(kind, text, amount, BigDecimal.ZERO);
    }

    void credit(String kind, String text, BigDecimal amount) {
      add(kind, text, BigDecimal.ZERO, amount);
    }

    void warn(String warning) {
      warnings.add(warning);
    }

    private void add(String kind, String text, BigDecimal debit, BigDecimal credit) {
      if (debit.signum() == 0 && credit.signum() == 0) {
        return;
      }
      AccountingAccountMapping mapping = byKind.get(kind);
      if (mapping == null) {
        missing.add(kind);
      }
      lines.add(
          new JournalLine(
              voucherNo,
              date,
              kind,
              mapping == null ? null : mapping.getAccountCode(),
              mapping == null ? null : mapping.getAccountName(),
              text,
              debit,
              credit,
              documentNo));
      debitTotal = debitTotal.add(debit);
      creditTotal = creditTotal.add(credit);
    }

    Journal finish(UUID companyId, LocalDate from, LocalDate to) {
      return new Journal(
          companyId,
          from,
          to,
          List.copyOf(lines),
          voucherCount,
          debitTotal,
          creditTotal,
          List.copyOf(missing),
          List.copyOf(warnings));
    }
  }
}
