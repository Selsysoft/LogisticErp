package org.ece.blackrose.finance.accounting;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.organization.BranchFilter;
import org.springframework.stereotype.Repository;

/**
 * Yevmiye fişinin kaynak belgeleri (DA 13.1/13.10). Sabit SQL, her değer bağlı parametre; şirket ve
 * iş yeri süzgeci {@link BranchFilter}'dan. İptal/ters kaydı yapılmış belgeler dönemde yoktur.
 * Elden maaş ödemeleri (salary_payment.part = CASH, karar 37) ve masrafın kendi ödeme kaydı (masraf
 * satırı karşı hesabı zaten yazar) ödeme listesinden çıkarılır.
 */
@Repository
public class JournalQuery {

  /** Navlun (satış) faturası; {@code netTl} saklı TL net. */
  @Schema(name = "JournalSalesRow")
  public record SalesRow(
      UUID id,
      String number,
      LocalDate date,
      String accountName,
      String currency,
      BigDecimal net,
      BigDecimal vat,
      BigDecimal withholding,
      BigDecimal netTl) {}

  /** Alış faturası (döviz ise TL kuru serviste çözülür). */
  @Schema(name = "JournalPurchaseRow")
  public record PurchaseRow(
      UUID id,
      String number,
      LocalDate date,
      String accountName,
      String currency,
      BigDecimal net,
      BigDecimal vat) {}

  /** Masraf; {@code rate} kayıtta saklı kur. */
  @Schema(name = "JournalExpenseRow")
  public record ExpenseRow(
      UUID id,
      String number,
      LocalDate date,
      String itemCode,
      String itemName,
      String paymentMethod,
      String supplierName,
      String currency,
      BigDecimal rate,
      BigDecimal net,
      BigDecimal vat,
      BigDecimal withholding,
      BigDecimal otherTax,
      String description) {}

  /** Tahsilat/ödeme; {@code tl} cari ya da fon hareketinin saklı TL tutarı (yoksa null). */
  @Schema(name = "JournalSettlementRow")
  public record SettlementRow(
      UUID id,
      String type,
      String method,
      String documentNo,
      LocalDate date,
      String accountName,
      boolean hasAccount,
      String expenseItemCode,
      String currency,
      BigDecimal amount,
      BigDecimal tl,
      String description) {}

  private static final String SALES =
      "select fi.id, fi.number, fi.invoice_date, a.name, fi.currency, fi.net_amount,"
          + " fi.vat_amount, fi.withholding_amount, fi.net_tl"
          + " from freight_invoice fi join account a on a.id = fi.account_id"
          + " where fi.company_id = :company and fi.status = 'ISSUED' and fi.deleted = false"
          + " and fi.invoice_date between :from and :to"
          + " and (:all = true or fi.branch_id in (:branches))"
          + " order by fi.invoice_date, fi.number";

  private static final String PURCHASES =
      "select p.id, p.number, p.invoice_date, a.name, p.currency, p.net_amount, p.vat_amount"
          + " from purchase_invoice p join account a on a.id = p.account_id"
          + " where p.company_id = :company and p.status <> 'CANCELLED' and p.deleted = false"
          + " and p.invoice_date between :from and :to"
          + " and (:all = true or p.branch_id in (:branches))"
          + " order by p.invoice_date, p.number";

  private static final String EXPENSES =
      "select e.id, e.invoice_number, e.invoice_date, i.code, i.name, e.payment_method,"
          + " a.name, e.currency, e.exchange_rate, e.net_amount, e.vat_amount,"
          + " e.withholding_amount, e.other_tax_amount, e.description"
          + " from expense e join expense_item i on i.id = e.expense_item_id"
          + " left join account a on a.id = e.supplier_account_id"
          + " where e.company_id = :company and e.status = 'POSTED' and e.deleted = false"
          + " and e.invoice_date between :from and :to"
          + " and (:all = true or e.branch_id in (:branches))"
          + " order by e.invoice_date, e.id";

  private static final String SETTLEMENTS =
      "select s.id, s.type, s.method, s.document_no, s.settlement_date, a.name,"
          + " s.account_id is not null, i.code, s.currency, s.amount,"
          + " coalesce((select ft.tl_amount from fund_transaction ft"
          + " where ft.source_type = 'SETTLEMENT' and ft.source_id = s.id and ft.deleted = false"
          + " order by ft.created_at limit 1),"
          + " (select t.tl_amount from account_transaction t"
          + " where t.source_type = 'SETTLEMENT' and t.source_id = s.id and t.deleted = false"
          + " order by t.created_at limit 1)), s.description"
          + " from settlement s left join account a on a.id = s.account_id"
          + " left join expense_item i on i.id = s.expense_item_id"
          + " where s.company_id = :company and s.status = 'POSTED' and s.deleted = false"
          + " and s.settlement_date between :from and :to"
          + " and (:all = true or s.branch_id in (:branches))"
          + " and not exists (select 1 from expense e where e.settlement_id = s.id)"
          + " and not exists (select 1 from salary_payment sp where sp.settlement_id = s.id"
          + " and sp.part = 'CASH')"
          + " order by s.settlement_date, s.id";

  @PersistenceContext private EntityManager entityManager;

  public List<SalesRow> sales(BranchFilter filter, LocalDate from, LocalDate to) {
    List<SalesRow> rows = new ArrayList<>();
    for (Object[] c : run(SALES, filter, from, to)) {
      rows.add(
          new SalesRow(
              uuid(c[0]),
              (String) c[1],
              date(c[2]),
              (String) c[3],
              text(c[4]),
              (BigDecimal) c[5],
              (BigDecimal) c[6],
              (BigDecimal) c[7],
              (BigDecimal) c[8]));
    }
    return rows;
  }

  public List<PurchaseRow> purchases(BranchFilter filter, LocalDate from, LocalDate to) {
    List<PurchaseRow> rows = new ArrayList<>();
    for (Object[] c : run(PURCHASES, filter, from, to)) {
      rows.add(
          new PurchaseRow(
              uuid(c[0]),
              (String) c[1],
              date(c[2]),
              (String) c[3],
              text(c[4]),
              (BigDecimal) c[5],
              (BigDecimal) c[6]));
    }
    return rows;
  }

  public List<ExpenseRow> expenses(BranchFilter filter, LocalDate from, LocalDate to) {
    List<ExpenseRow> rows = new ArrayList<>();
    for (Object[] c : run(EXPENSES, filter, from, to)) {
      rows.add(
          new ExpenseRow(
              uuid(c[0]),
              (String) c[1],
              date(c[2]),
              (String) c[3],
              (String) c[4],
              (String) c[5],
              (String) c[6],
              text(c[7]),
              (BigDecimal) c[8],
              (BigDecimal) c[9],
              (BigDecimal) c[10],
              (BigDecimal) c[11],
              (BigDecimal) c[12],
              (String) c[13]));
    }
    return rows;
  }

  public List<SettlementRow> settlements(BranchFilter filter, LocalDate from, LocalDate to) {
    List<SettlementRow> rows = new ArrayList<>();
    for (Object[] c : run(SETTLEMENTS, filter, from, to)) {
      rows.add(
          new SettlementRow(
              uuid(c[0]),
              (String) c[1],
              (String) c[2],
              (String) c[3],
              date(c[4]),
              (String) c[5],
              Boolean.TRUE.equals(c[6]),
              (String) c[7],
              text(c[8]),
              (BigDecimal) c[9],
              (BigDecimal) c[10],
              (String) c[11]));
    }
    return rows;
  }

  @SuppressWarnings("unchecked")
  private List<Object[]> run(String sql, BranchFilter filter, LocalDate from, LocalDate to) {
    Query query = entityManager.createNativeQuery(sql);
    query.setParameter("company", filter.companyId());
    query.setParameter("from", from);
    query.setParameter("to", to);
    query.setParameter("all", filter.allBranches());
    query.setParameter("branches", filter.branchIds());
    return query.getResultList();
  }

  private static UUID uuid(Object value) {
    return value instanceof UUID id ? id : UUID.fromString(value.toString());
  }

  private static LocalDate date(Object value) {
    if (value instanceof LocalDate d) {
      return d;
    }
    return value instanceof Date d ? d.toLocalDate() : LocalDate.parse(value.toString());
  }

  private static String text(Object value) {
    return value == null ? null : value.toString().trim();
  }
}
