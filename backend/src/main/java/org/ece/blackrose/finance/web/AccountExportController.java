package org.ece.blackrose.finance.web;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.domain.FinanceTypes.BalanceGroupBy;
import org.ece.blackrose.finance.service.AccountService;
import org.ece.blackrose.finance.service.AccountService.AccountListQuery;
import org.ece.blackrose.finance.web.FinanceDtos.AccountResponse;
import org.ece.blackrose.finance.web.FinanceDtos.BalanceResponse;
import org.ece.blackrose.reporting.service.ExportBranding;
import org.ece.blackrose.reporting.service.ExportPaging;
import org.ece.blackrose.reporting.service.TableDownload;
import org.ece.blackrose.reporting.service.TableExporter.Table;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Cari kart listesinin dosya çıktısı (P11-B4): liste ucuyla aynı servis ve süzgeç ({@code
 * format=xlsx|csv|pdf}); bakiye sütunu ve alt toplamı {@code FINANCIAL_VIEW} yoksa dosyada yoktur.
 * Vergi no, telefon, e-posta gibi kişisel alanlar dosyaya konmaz.
 */
@RestController
@RequestMapping("/api/v1/finance")
public class AccountExportController {

  private static final String VIEW = "hasAuthority('FINANCE_VIEW')";

  private final AccountService accounts;
  private final ExportBranding branding;

  public AccountExportController(AccountService accounts, ExportBranding branding) {
    this.accounts = accounts;
    this.branding = branding;
  }

  @GetMapping("/accounts/export")
  @PreAuthorize(VIEW)
  @SuppressWarnings("java:S107")
  public ResponseEntity<byte[]> export(
      @RequestParam String format,
      @RequestParam(required = false) String search,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) List<AccountType> types,
      @RequestParam(required = false) List<String> subGroups,
      @RequestParam(required = false) Boolean active,
      @RequestParam(required = false) List<UUID> branchIds,
      @RequestParam(required = false) BalanceGroupBy balanceGroupBy) {
    TableDownload.requireFormat(format);
    var query =
        new AccountListQuery(
            search, companyId, types, subGroups, active, branchIds, balanceGroupBy, false);
    List<AccountResponse> all =
        ExportPaging.collect(
            Sort.by("code"),
            page -> {
              var result = accounts.list(query, page);
              return new PageImpl<>(result.content(), page, result.totalElements());
            });
    boolean money = FinancialMask.visible();
    List<List<Object>> rows = new ArrayList<>();
    BigDecimal total = BigDecimal.ZERO;
    for (AccountResponse a : all) {
      List<Object> cells = new ArrayList<>();
      cells.add(a.code());
      cells.add(a.name());
      cells.add(a.type() == null ? null : a.type().name());
      cells.add(a.subGroupName());
      cells.add(a.active() ? "Aktif" : "Pasif");
      cells.add(a.defaultCurrency());
      cells.add(a.city());
      if (money) {
        BigDecimal tl = BigDecimal.ZERO;
        if (a.balances() != null) {
          for (BalanceResponse b : a.balances()) {
            tl = tl.add(b.tlBalance() == null ? BigDecimal.ZERO : b.tlBalance());
          }
        }
        cells.add(tl);
        total = total.add(tl);
      }
      rows.add(cells);
    }
    List<String> headers =
        new ArrayList<>(List.of("Kod", "Ünvan", "Tür", "Grup", "Durum", "Para birimi", "Şehir"));
    if (money) {
      headers.add("TL bakiye");
    }
    Table table = new Table("Cari listesi", "Süzgeçli tüm satırlar", headers, rows);
    if (money) {
      List<Object> totals = new ArrayList<>();
      totals.add("Toplam");
      for (int i = 1; i < headers.size() - 1; i++) {
        totals.add(null);
      }
      totals.add(total);
      table = table.withTotals(totals);
    }
    return TableDownload.respond(
        branding.brand(
            table,
            companyId,
            ExportBranding.summary("Arama", search, "Tür", types, "Durum", active)),
        format,
        "cari-listesi");
  }
}
