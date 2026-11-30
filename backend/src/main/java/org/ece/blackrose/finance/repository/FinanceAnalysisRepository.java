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
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.organization.BranchFilter;
import org.springframework.stereotype.Repository;

/**
 * P11-B7 finans analiz sorguları (R.51, R.58, birleşik masraf listesi). Native SQL; tüm değerler
 * bağlı parametredir, birleştirilen parçalar sınıf içi sabitlerdir. Şirket/iş yeri süzgeci {@link
 * FinanceReportRepositories} deseniyle aynıdır (konsolidede nöbetçi + bayrak).
 */
@Repository
public class FinanceAnalysisRepository {

  /** Kayıt süzgeci ({@code <alias>.company_id}, {@code <alias>.branch_id}). */
  private static String scope(String company, String branch) {
    return " and (:allCompanies = true or "
        + company
        + " = :companyId) and (:allBranches = true or "
        + branch
        + " in (:branchIds)) ";
  }

  /**
   * Dönem sonu açık alacak, dönem faturası, tahsilat ve faturaya eşleşen tahsilatın gün ölçüleri.
   */
  private static final String COLLECTION_PERFORMANCE =
      """
      with inv as (
        select t.account_id, t.currency, sum(t.amount) as invoiced
        from account_transaction t join account a on a.id = t.account_id
        where t.deleted = false and a.deleted = false and a.type = 'CUSTOMER'
          and t.direction = 'DEBIT'
          and t.source_type not in ('REVERSAL', 'SETTLEMENT', 'ACCOUNT_TRANSFER_IN',
                                    'ACCOUNT_TRANSFER_OUT')
          and t.transaction_date between :from and :to
          and not exists (select 1 from account_transaction r
                          where r.source_type = 'REVERSAL' and r.source_id = t.id
                            and r.deleted = false and r.transaction_date <= :to)
          and (:allAccounts = true or t.account_id = :accountId)
      """
          + scope("t.company_id", "t.branch_id")
          + """
            group by t.account_id, t.currency
          ),
          bal as (
            select t.account_id, t.currency,
                   sum(case when t.direction = 'DEBIT' then t.amount else -t.amount end) as balance
            from account_transaction t join account a on a.id = t.account_id
            where t.deleted = false and a.deleted = false and a.type = 'CUSTOMER'
              and t.transaction_date <= :to
              and (:allAccounts = true or t.account_id = :accountId)
          """
          + scope("t.company_id", "t.branch_id")
          + """
            group by t.account_id, t.currency
          ),
          s as (
            select s.id, s.account_id, s.currency, s.amount, s.settlement_date
            from settlement s join account a on a.id = s.account_id
            where s.deleted = false and s.status = 'POSTED' and s.type = 'COLLECTION'
              and a.deleted = false and a.type = 'CUSTOMER'
              and s.settlement_date between :from and :to
              and (:allAccounts = true or s.account_id = :accountId)
          """
          + scope("s.company_id", "s.branch_id")
          + """
          ),
          col as (select account_id, currency, sum(amount) as collected from s group by 1, 2),
          alloc as (
            select s.account_id, s.currency, sa.amount, s.settlement_date,
                   coalesce(fi.invoice_date, wi.invoice_date, oi.invoice_date, ad.document_date)
                     as inv_date,
                   coalesce(fi.due_date, wi.due_date, oi.due_date, ad.due_date) as due
            from s join settlement_allocation sa on sa.settlement_id = s.id and sa.deleted = false
            left join freight_invoice fi on fi.id = sa.freight_invoice_id
            left join warehouse_invoice wi on wi.id = sa.warehouse_invoice_id
            left join opening_invoice oi on oi.id = sa.opening_invoice_id
            left join account_document ad on ad.id = sa.account_document_id
          ),
          d as (
            select account_id, currency,
              coalesce(sum(amount) filter (where inv_date is not null), 0) as w,
              coalesce(sum(amount * (settlement_date - inv_date))
                         filter (where inv_date is not null), 0) as wd_collect,
              coalesce(sum(amount) filter (where inv_date is not null and due is not null), 0)
                as w_term,
              coalesce(sum(amount * (due - inv_date))
                         filter (where inv_date is not null and due is not null), 0) as wd_term,
              coalesce(sum(amount) filter (where due is not null), 0) as w_due,
              coalesce(sum(amount * greatest(settlement_date - due, 0))
                         filter (where due is not null), 0) as wd_delay,
              coalesce(sum(amount) filter (where due is not null and settlement_date <= due), 0)
                as on_time,
              count(*) filter (where due is not null and settlement_date > due) as late_count
            from alloc group by 1, 2
          ),
          k as (select account_id, currency from inv union select account_id, currency from col)
          select k.account_id, a.code, a.name, k.currency,
                 coalesce(inv.invoiced, 0), coalesce(col.collected, 0), coalesce(bal.balance, 0),
                 coalesce(d.w, 0), coalesce(d.wd_collect, 0), coalesce(d.w_term, 0),
                 coalesce(d.wd_term, 0), coalesce(d.w_due, 0), coalesce(d.wd_delay, 0),
                 coalesce(d.on_time, 0), coalesce(d.late_count, 0)
          from k join account a on a.id = k.account_id
          left join inv on inv.account_id = k.account_id and inv.currency = k.currency
          left join col on col.account_id = k.account_id and col.currency = k.currency
          left join bal on bal.account_id = k.account_id and bal.currency = k.currency
          left join d on d.account_id = k.account_id and d.currency = k.currency
          order by a.name, k.account_id, k.currency
          """;

  /** Gider kalemi × şirket × şube; bu ve önceki dönem (TL; net = net × kur). */
  private static final String EXPENSE_DISTRIBUTION =
      """
      select e.expense_item_id, i.code, i.name, ty.name, e.company_id, c.short_name,
             e.branch_id, b.name,
             coalesce(sum(round(e.net_amount * e.exchange_rate, 2))
                        filter (where e.invoice_date between :from and :to), 0),
             coalesce(sum(round(e.vat_amount * e.exchange_rate, 2))
                        filter (where e.invoice_date between :from and :to), 0),
             coalesce(sum(e.tl_amount) filter (where e.invoice_date between :from and :to), 0),
             coalesce(sum(round(e.net_amount * e.exchange_rate, 2))
                        filter (where e.invoice_date between :prevFrom and :prevTo), 0)
      from expense e
      join expense_item i on i.id = e.expense_item_id
      join expense_type ty on ty.id = i.expense_type_id
      join company c on c.id = e.company_id
      join branch b on b.id = e.branch_id
      where e.deleted = false and e.status = 'POSTED'
        and e.invoice_date between :prevFrom and :to
      """
          + scope("e.company_id", "e.branch_id")
          + """
          group by e.expense_item_id, i.code, i.name, ty.name, e.company_id, c.short_name,
                   e.branch_id, b.name
          order by 9 desc, i.name, c.short_name, b.name
          """;

  /** Dönem cirosu (KDV hariç TL): kesilmiş navlun ve TL depo faturaları. */
  private static final String REVENUE =
      """
      select (select coalesce(sum(fi.net_tl), 0) from freight_invoice fi
              where fi.deleted = false and fi.status = 'ISSUED'
                and fi.invoice_date between :from and :to
      """
          + scope("fi.company_id", "fi.branch_id")
          + """
            )
            + (select coalesce(sum(wi.net_amount), 0) from warehouse_invoice wi
               where wi.deleted = false and wi.status = 'ISSUED' and wi.currency = 'TRY'
                 and wi.invoice_date between :from and :to
          """
          + scope("wi.company_id", "wi.branch_id")
          + ")";

  /** Araç gideri net TL'si (KDV hariç; net bilgisi yoksa TL tutarın kendisi). */
  private static final String VEHICLE_NET =
      "case when ve.net_amount is null or ve.amount = 0 then ve.tl_amount"
          + " else round(ve.tl_amount * ve.net_amount / ve.amount, 2) end";

  /**
   * Sefer gideri (onaylı, araç giderine bağlı olmayan), genel gider (kayıtlı) ve araç gideri
   * (poliçe ödemesi hariç; poliçe payı ayrıca dağıtılır) tek listede.
   */
  private static final String ALL_EXPENSES =
      """
      select * from (
        select 'TRIP_COST' as source, tc.id, tc.cost_date as day, b.company_id, s.branch_id,
               b.name as branch_name, tc.kind as category, s.number as reference,
               tc.description, tc.currency, round(tc.tl_amount, 2) as net_tl,
               round(tc.vat_amount * coalesce(tc.exchange_rate, 1), 2) as vat_tl,
               round(tc.tl_amount, 2) + round(tc.vat_amount * coalesce(tc.exchange_rate, 1), 2)
                 as total_tl,
               s.id as ref_id
        from trip_cost tc join shipment s on s.id = tc.shipment_id
        join branch b on b.id = s.branch_id
        where tc.deleted = false and tc.status = 'POSTED' and tc.vehicle_expense_id is null
          and tc.cost_date between :from and :to
      """
          + scope("b.company_id", "s.branch_id")
          + """
          union all
          select 'EXPENSE', e.id, e.invoice_date, e.company_id, e.branch_id, b.name, i.name,
                 e.invoice_number, e.description, e.currency,
                 round(e.net_amount * e.exchange_rate, 2), round(e.vat_amount * e.exchange_rate, 2),
                 round(e.tl_amount, 2), e.expense_item_id
          from expense e join expense_item i on i.id = e.expense_item_id
          join branch b on b.id = e.branch_id
          where e.deleted = false and e.status = 'POSTED' and e.invoice_date between :from and :to
          """
          + scope("e.company_id", "e.branch_id")
          + """
          union all
          select 'VEHICLE_EXPENSE', ve.id, ve.expense_date, ve.company_id, ve.branch_id, b.name,
                 ve.kind, v.plate, ve.description, ve.currency,
          """
          + VEHICLE_NET
          + ", round(ve.tl_amount, 2) - ("
          + VEHICLE_NET
          + """
                 ), round(ve.tl_amount, 2), ve.vehicle_id
          from vehicle_expense ve join vehicle v on v.id = ve.vehicle_id
          join branch b on b.id = ve.branch_id
          where ve.deleted = false and ve.expense_date between :from and :to
            and not exists (select 1 from vehicle_policy vp
                            where vp.vehicle_expense_id = ve.id and vp.deleted = false)
          """
          + scope("ve.company_id", "ve.branch_id")
          + """
          ) x
          where (:allSources = true or x.source = :source)
          order by x.day desc, x.source, x.id
          limit :limit
          """;

  /** Dönemle kesişen etkin poliçesi olan araçlar (kapsamdaki poliçe kaydının iş yeriyle). */
  private static final String POLICY_VEHICLES =
      """
      select vp.vehicle_id, v.plate, min(vp.company_id::text), min(vp.branch_id::text),
             min(b.name)
      from vehicle_policy vp join vehicle v on v.id = vp.vehicle_id
      join branch b on b.id = vp.branch_id
      where vp.deleted = false and vp.status = 'ACTIVE'
        and vp.start_date <= :to and vp.end_date >= :from
      """
          + scope("vp.company_id", "vp.branch_id")
          + """
          group by vp.vehicle_id, v.plate
          order by v.plate
          """;

  /**
   * Şirketin defterindeki grup şirketi carileri (karşı şirketi temsil eden cari): şirket × karşı
   * şirket × para birimi bakiyesi (borç − alacak), tarihe kadar.
   */
  private static final String INTERCOMPANY =
      """
      select t.company_id, a.represents_company_id, t.currency,
             sum(case when t.direction = 'DEBIT' then t.amount else -t.amount end)
      from account_transaction t join account a on a.id = t.account_id
      where t.deleted = false and a.deleted = false and a.represents_company_id is not null
        and a.represents_company_id <> t.company_id and t.transaction_date <= :asOf
      group by t.company_id, a.represents_company_id, t.currency
      """;

  @PersistenceContext private EntityManager entityManager;

  public record IntercompanyBalance(
      UUID companyId, UUID counterpartyId, String currency, BigDecimal balance) {}

  public record CollectionItem(
      UUID accountId,
      String accountCode,
      String accountName,
      String currency,
      BigDecimal invoiced,
      BigDecimal collected,
      BigDecimal balance,
      BigDecimal weight,
      BigDecimal weightedCollectionDays,
      BigDecimal termWeight,
      BigDecimal weightedTermDays,
      BigDecimal dueWeight,
      BigDecimal weightedDelayDays,
      BigDecimal onTime,
      long lateCount) {}

  public record ExpenseItemRow(
      UUID expenseItemId,
      String itemCode,
      String itemName,
      String typeName,
      UUID companyId,
      String companyName,
      UUID branchId,
      String branchName,
      BigDecimal netTl,
      BigDecimal vatTl,
      BigDecimal totalTl,
      BigDecimal previousNetTl) {}

  public record ExpenseRow(
      String source,
      UUID id,
      LocalDate date,
      UUID companyId,
      UUID branchId,
      String branchName,
      String category,
      String reference,
      String description,
      String currency,
      BigDecimal netTl,
      BigDecimal vatTl,
      BigDecimal totalTl,
      UUID refId) {}

  public record PolicyVehicle(
      UUID vehicleId, String plate, UUID companyId, UUID branchId, String branchName) {}

  public List<CollectionItem> collectionPerformance(
      BranchFilter filter, LocalDate from, LocalDate to, UUID accountId) {
    Query query = entityManager.createNativeQuery(COLLECTION_PERFORMANCE);
    bindFilter(query, filter);
    query.setParameter("from", from);
    query.setParameter("to", to);
    query.setParameter("allAccounts", accountId == null);
    query.setParameter("accountId", accountId == null ? BranchFilter.NONE : accountId);
    return rows(query).stream()
        .map(
            c ->
                new CollectionItem(
                    uuid(c[0]),
                    text(c[1]),
                    text(c[2]),
                    text(c[3]),
                    decimal(c[4]),
                    decimal(c[5]),
                    decimal(c[6]),
                    decimal(c[7]),
                    decimal(c[8]),
                    decimal(c[9]),
                    decimal(c[10]),
                    decimal(c[11]),
                    decimal(c[12]),
                    decimal(c[13]),
                    ((Number) c[14]).longValue()))
        .toList();
  }

  public List<ExpenseItemRow> expenseDistribution(
      BranchFilter filter, LocalDate from, LocalDate to, LocalDate prevFrom, LocalDate prevTo) {
    Query query = entityManager.createNativeQuery(EXPENSE_DISTRIBUTION);
    bindFilter(query, filter);
    query.setParameter("from", from);
    query.setParameter("to", to);
    query.setParameter("prevFrom", prevFrom);
    query.setParameter("prevTo", prevTo);
    return rows(query).stream()
        .map(
            c ->
                new ExpenseItemRow(
                    uuid(c[0]),
                    text(c[1]),
                    text(c[2]),
                    text(c[3]),
                    uuid(c[4]),
                    text(c[5]),
                    uuid(c[6]),
                    text(c[7]),
                    decimal(c[8]),
                    decimal(c[9]),
                    decimal(c[10]),
                    decimal(c[11])))
        .toList();
  }

  public BigDecimal revenue(BranchFilter filter, LocalDate from, LocalDate to) {
    Query query = entityManager.createNativeQuery(REVENUE);
    bindFilter(query, filter);
    query.setParameter("from", from);
    query.setParameter("to", to);
    return decimal(query.getSingleResult());
  }

  /** {@code source} null = tüm kaynaklar; en çok {@code limit} satır. */
  public List<ExpenseRow> allExpenses(
      BranchFilter filter, LocalDate from, LocalDate to, String source, int limit) {
    Query query = entityManager.createNativeQuery(ALL_EXPENSES);
    bindFilter(query, filter);
    query.setParameter("from", from);
    query.setParameter("to", to);
    query.setParameter("allSources", source == null);
    query.setParameter("source", source == null ? "" : source);
    query.setParameter("limit", limit);
    return rows(query).stream()
        .map(
            c ->
                new ExpenseRow(
                    text(c[0]),
                    uuid(c[1]),
                    date(c[2]),
                    uuid(c[3]),
                    uuid(c[4]),
                    text(c[5]),
                    text(c[6]),
                    text(c[7]),
                    text(c[8]),
                    text(c[9]),
                    decimal(c[10]),
                    decimal(c[11]),
                    decimal(c[12]),
                    uuid(c[13])))
        .toList();
  }

  public List<PolicyVehicle> policyVehicles(BranchFilter filter, LocalDate from, LocalDate to) {
    Query query = entityManager.createNativeQuery(POLICY_VEHICLES);
    bindFilter(query, filter);
    query.setParameter("from", from);
    query.setParameter("to", to);
    return rows(query).stream()
        .map(c -> new PolicyVehicle(uuid(c[0]), text(c[1]), uuid(c[2]), uuid(c[3]), text(c[4])))
        .toList();
  }

  public List<IntercompanyBalance> intercompanyBalances(LocalDate asOf) {
    Query query = entityManager.createNativeQuery(INTERCOMPANY);
    query.setParameter("asOf", asOf);
    return rows(query).stream()
        .map(c -> new IntercompanyBalance(uuid(c[0]), uuid(c[1]), text(c[2]), decimal(c[3])))
        .toList();
  }

  /** Şirketlerin kısa adları (mutabakat satırları için). */
  public List<Object[]> companyNames() {
    return rows(entityManager.createNativeQuery("select id, short_name from company"));
  }

  static void bindFilter(Query query, BranchFilter f) {
    query.setParameter("allCompanies", f.companyId() == null);
    query.setParameter("companyId", f.companyId() == null ? BranchFilter.NONE : f.companyId());
    query.setParameter("allBranches", f.allBranches());
    query.setParameter("branchIds", f.branchIds());
  }

  @SuppressWarnings("unchecked")
  static List<Object[]> rows(Query query) {
    return (List<Object[]>) query.getResultList();
  }
}
