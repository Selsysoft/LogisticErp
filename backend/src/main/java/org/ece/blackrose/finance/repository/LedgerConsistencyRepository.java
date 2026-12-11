package org.ece.blackrose.finance.repository;

import static org.ece.blackrose.finance.repository.FinanceReportRepositories.date;
import static org.ece.blackrose.finance.repository.FinanceReportRepositories.decimal;
import static org.ece.blackrose.finance.repository.FinanceReportRepositories.text;
import static org.ece.blackrose.finance.repository.FinanceReportRepositories.uuid;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Repository;

/**
 * R.88 tutarlılık denetimi sorguları (P11-B7). Salt okumadır, hiçbir kaydı düzeltmez. Her kural
 * aynı sütunları ({@code tbl, id, source_type, source_id, company_id, dt, amount, currency}) üreten
 * bir SQL'dir; SQL metni yalnız bu sınıftaki sabit tablo/kolon adlarından kurulur (kullanıcı
 * girdisi yok), sayı ve örnek sınırı bağlı parametredir.
 */
@Repository
public class LedgerConsistencyRepository {

  /**
   * Hareket kaynağı: {@code source_type} → kaynak tablo. {@code cancelled} kaynağın iptal/ters
   * çevrilmiş halini tanımlar (yoksa null); {@code company} kaynağın şirket kolonu var mı.
   */
  record Source(String type, String table, String cancelled, boolean company) {}

  private static final String REVERSAL = "REVERSAL";

  /** Sabit kaynak listesinde olmayan {@code source_type} kuralı (R.88). */
  public static final String UNAUDITED_SOURCE_TYPE = "UNAUDITED_SOURCE_TYPE";

  /** Cari hareket kaynakları (LedgerService çağıranları; 12.8 DOCUMENT_JOINS ile aynı eşleme). */
  static final List<Source> ACCOUNT_SOURCES =
      List.of(
          new Source("ACCOUNT_DOCUMENT", "account_document", "s.status = 'CANCELLED'", true),
          new Source("PURCHASE_INVOICE", "purchase_invoice", "s.status = 'CANCELLED'", true),
          new Source("FREIGHT_INVOICE", "freight_invoice", "s.status = 'CANCELLED'", true),
          new Source("WAREHOUSE_INVOICE", "warehouse_invoice", "s.status = 'CANCELLED'", true),
          new Source("OPENING_INVOICE", "opening_invoice", "s.status = 'CANCELLED'", true),
          new Source("SETTLEMENT", "settlement", "s.status = 'REVERSED'", true),
          new Source("EXPENSE", "expense", "s.status = 'REVERSED'", true),
          new Source("TRIP_COST", "trip_cost", "s.status = 'REVERSED'", false),
          new Source("VEHICLE_EXPENSE", "vehicle_expense", null, true),
          new Source(
              "DRIVER_CASH_COLLECTION_CUSTOMER",
              "driver_cash_collection",
              "s.status = 'REVERSED'",
              true),
          new Source(
              "DRIVER_CASH_COLLECTION_DRIVER",
              "driver_cash_collection",
              "s.status = 'REVERSED'",
              true),
          new Source(REVERSAL, "account_transaction", null, true));

  /** Banka/kasa hareket kaynakları (FundLedgerService çağıranları). */
  static final List<Source> FUND_SOURCES =
      List.of(
          new Source("SETTLEMENT", "settlement", "s.status = 'REVERSED'", true),
          new Source("FUND_TRANSFER", "fund_transfer", "s.status = 'REVERSED'", false),
          new Source("FUND_OPENING", "fund_opening", "s.status = 'REVERSED'", false),
          new Source(REVERSAL, "fund_transaction", null, true));

  /** Şirket-şube uyuşmazlığı taranan para/belge tabloları: tablo, tarih kolonu, tutar kolonu. */
  static final List<String[]> BRANCH_TABLES =
      List.of(
          new String[] {"account_transaction", "transaction_date", "amount"},
          new String[] {"settlement", "settlement_date", "amount"},
          new String[] {"expense", "invoice_date", "total_amount"},
          new String[] {"payment_plan", "due_date", "amount"},
          new String[] {"account_document", "document_date", "amount"},
          new String[] {"purchase_invoice", "invoice_date", "total_amount"},
          new String[] {"freight_invoice", "invoice_date", "total_amount"},
          new String[] {"warehouse_invoice", "invoice_date", "total_amount"},
          new String[] {"opening_invoice", "invoice_date", "total_amount"},
          new String[] {"vehicle_expense", "expense_date", "amount"});

  /**
   * Kural kodu, başlık ve SQL'i. {@code informational} kural bilgi verir: meşru hareketleri de
   * listeleyebildiği için (ör. harcırah, sürücü ödemesi, açılış) toplam sorun sayısına girmez.
   */
  public record Rule(String code, String title, String sql, boolean informational) {

    public Rule(String code, String title, String sql) {
      this(code, title, sql, false);
    }
  }

  public static final List<Rule> RULES =
      List.of(
          new Rule(
              "ACCOUNT_SOURCE_MISSING",
              "Kaynağı silinmiş/olmayan, ters kaydı da olmayan cari hareketi",
              sourceMissing("account_transaction", "t", ACCOUNT_SOURCES)),
          new Rule(
              "ACCOUNT_REVERSAL_MISSING",
              "Kaynağı iptal edilmiş ama ters kaydı yazılmamış cari hareketi",
              reversalMissing("account_transaction", "t", ACCOUNT_SOURCES)),
          new Rule(
              "FUND_SOURCE_MISSING",
              "Kaynağı silinmiş/olmayan, ters kaydı da olmayan banka/kasa hareketi",
              sourceMissing("fund_transaction", "t", FUND_SOURCES)),
          new Rule(
              "FUND_REVERSAL_MISSING",
              "Kaynağı iptal edilmiş ama ters kaydı yazılmamış banka/kasa hareketi",
              reversalMissing("fund_transaction", "t", FUND_SOURCES)),
          new Rule(
              "PLAN_PAID_WITHOUT_PAYMENT",
              "Ödendi görünen ama geçerli ödeme kaydı olmayan ödeme planı",
              """
              select 'payment_plan' as tbl, p.id, cast(null as varchar) as source_type,
                     cast(null as uuid) as source_id, p.company_id, p.due_date as dt, p.amount,
                     p.currency
              from payment_plan p
              where p.deleted = false and p.status = 'PAID'
                and not exists (select 1 from settlement s where s.plan_id = p.id
                                and s.deleted = false and s.status = 'POSTED')
              """),
          new Rule(
              "PLAN_PAYMENT_MISMATCH",
              "Plana bağlı ödeme ile plan uyuşmuyor (plan ödenmemiş, tutar ya da para birimi farklı)",
              """
              select 'settlement' as tbl, s.id, 'PAYMENT_PLAN' as source_type,
                     s.plan_id as source_id, s.company_id, s.settlement_date as dt, s.amount,
                     s.currency
              from settlement s join payment_plan p on p.id = s.plan_id
              where s.deleted = false and s.status = 'POSTED'
                and (p.deleted = true or p.status <> 'PAID' or p.amount <> s.amount
                     or p.currency <> s.currency)
              """),
          new Rule(
              "COMPANY_BRANCH_MISMATCH",
              "Kaydın şirketi, iş yerinin bağlı olduğu şirketten farklı",
              companyBranchMismatch()),
          new Rule(
              "LEDGER_SOURCE_COMPANY_MISMATCH",
              "Hareketin şirketi kaynak belgenin şirketinden farklı",
              ledgerSourceCompany("account_transaction", ACCOUNT_SOURCES)
                  + " union all "
                  + ledgerSourceCompany("fund_transaction", FUND_SOURCES)),
          new Rule(
              UNAUDITED_SOURCE_TYPE,
              "Bilgi: denetlenmeyen kaynak türlü hareket (harcırah, açılış, MANUAL vb.; kaynak"
                  + " varlığı doğrulanamaz; toplam soruna girmez)",
              unauditedSource("account_transaction", ACCOUNT_SOURCES)
                  + " union all "
                  + unauditedSource("fund_transaction", FUND_SOURCES),
              true));

  @PersistenceContext private EntityManager entityManager;

  public record Sample(
      String table,
      UUID id,
      String sourceType,
      UUID sourceId,
      UUID companyId,
      LocalDate date,
      BigDecimal amount,
      String currency) {}

  public long count(Rule rule) {
    Query query = entityManager.createNativeQuery("select count(*) from (" + rule.sql() + ") x");
    return ((Number) query.getSingleResult()).longValue();
  }

  public List<Sample> samples(Rule rule, int limit) {
    Query query =
        entityManager.createNativeQuery(
            "select * from (" + rule.sql() + ") x order by x.dt desc nulls last, x.id limit :n");
    query.setParameter("n", limit);
    List<Sample> samples = new ArrayList<>();
    for (Object[] c : FinanceAnalysisRepository.rows(query)) {
      samples.add(
          new Sample(
              text(c[0]),
              uuid(c[1]),
              text(c[2]),
              uuid(c[3]),
              uuid(c[4]),
              date(c[5]),
              decimal(c[6]),
              text(c[7])));
    }
    return samples;
  }

  // --- SQL kurucuları (yalnız sabit adlar)

  private static String select(String table, String alias) {
    return "select '"
        + table
        + "' as tbl, "
        + alias
        + ".id, "
        + alias
        + ".source_type, "
        + alias
        + ".source_id, "
        + alias
        + ".company_id, "
        + alias
        + ".transaction_date as dt, "
        + alias
        + ".amount, "
        + alias
        + ".currency from "
        + table
        + " "
        + alias;
  }

  private static String notReversed(String table, String alias) {
    return " and not exists (select 1 from "
        + table
        + " r where r.source_type = 'REVERSAL' and r.source_id = "
        + alias
        + ".id and r.deleted = false)";
  }

  private static String types(List<Source> sources) {
    return sources.stream().map(s -> "'" + s.type() + "'").collect(Collectors.joining(", "));
  }

  private static String sourceMissing(String table, String alias, List<Source> sources) {
    String present =
        sources.stream()
            .map(
                s ->
                    " when '"
                        + s.type()
                        + "' then exists (select 1 from "
                        + s.table()
                        + " s where s.id = "
                        + alias
                        + ".source_id and s.deleted = false)")
            .collect(Collectors.joining());
    return select(table, alias)
        + " where "
        + alias
        + ".deleted = false and "
        + alias
        + ".source_type in ("
        + types(sources)
        + ")"
        + notReversed(table, alias)
        + " and not (case "
        + alias
        + ".source_type"
        + present
        + " else true end)";
  }

  private static String reversalMissing(String table, String alias, List<Source> sources) {
    List<Source> cancellable = sources.stream().filter(s -> s.cancelled() != null).toList();
    String cancelled =
        cancellable.stream()
            .map(
                s ->
                    " when '"
                        + s.type()
                        + "' then exists (select 1 from "
                        + s.table()
                        + " s where s.id = "
                        + alias
                        + ".source_id and s.deleted = false and "
                        + s.cancelled()
                        + ")")
            .collect(Collectors.joining());
    return select(table, alias)
        + " where "
        + alias
        + ".deleted = false and "
        + alias
        + ".source_type in ("
        + types(cancellable)
        + ")"
        + notReversed(table, alias)
        + " and (case "
        + alias
        + ".source_type"
        + cancelled
        + " else false end)";
  }

  private static String ledgerSourceCompany(String table, List<Source> sources) {
    List<Source> withCompany = sources.stream().filter(Source::company).toList();
    String differs =
        withCompany.stream()
            .map(
                s ->
                    " when '"
                        + s.type()
                        + "' then exists (select 1 from "
                        + s.table()
                        + " s where s.id = t.source_id and s.company_id <> t.company_id)")
            .collect(Collectors.joining());
    return select(table, "t")
        + " where t.deleted = false and t.source_type in ("
        + types(withCompany)
        + ") and (case t.source_type"
        + differs
        + " else false end)";
  }

  private static String unauditedSource(String table, List<Source> sources) {
    return select(table, "t")
        + " where t.deleted = false and coalesce(t.source_type, '') not in ("
        + types(sources)
        + ")";
  }

  private static String companyBranchMismatch() {
    List<String> parts = new ArrayList<>();
    for (String[] t : BRANCH_TABLES) {
      parts.add(
          "select '"
              + t[0]
              + "' as tbl, x.id, cast(null as varchar) as source_type,"
              + " cast(null as uuid) as source_id, x.company_id, x."
              + t[1]
              + " as dt, x."
              + t[2]
              + " as amount, x.currency from "
              + t[0]
              + " x join branch b on b.id = x.branch_id"
              + " where x.deleted = false and b.company_id <> x.company_id");
    }
    return String.join(" union all ", parts);
  }
}
