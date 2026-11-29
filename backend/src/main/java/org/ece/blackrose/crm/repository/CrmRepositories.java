package org.ece.blackrose.crm.repository;

import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.crm.domain.Contact;
import org.ece.blackrose.crm.domain.Contract;
import org.ece.blackrose.crm.domain.CrmActivity;
import org.ece.blackrose.crm.domain.CrmProfile;
import org.ece.blackrose.crm.domain.CrmTypes.ContractStatus;
import org.ece.blackrose.crm.domain.CrmTypes.OpportunityStage;
import org.ece.blackrose.crm.domain.CrmTypes.QuoteStatus;
import org.ece.blackrose.crm.domain.Opportunity;
import org.ece.blackrose.crm.domain.Quote;
import org.ece.blackrose.crm.domain.QuoteDelivery;
import org.ece.blackrose.crm.domain.QuoteLine;
import org.ece.blackrose.crm.domain.Tariff;
import org.ece.blackrose.crm.domain.TariffLine;
import org.ece.blackrose.crm.domain.TaxRate;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public final class CrmRepositories {

  private CrmRepositories() {}

  public interface CrmProfileRepository extends JpaRepository<CrmProfile, UUID> {

    /**
     * CRM cari listesi, segment/etiket süzgeçli (Paket 4 düzeltmesi). Arama ve tür koşulu {@code
     * AccountRepository.searchFiltered} ile aynıdır ({@code term} {@code TurkishText.fold} ile
     * katlanmış, boşsa ""); boş liste bayrağı "hepsi" demektir. {@code allBranches = false} ise
     * yalnız şubesiz (ortak) ve {@code branchIds} iş yerlerinin carileri (P9-B5, kısıtlı
     * kullanıcı).
     */
    @Query(
        """
        select a from Account a
        where (:term = '' or lower(replace(replace(replace(a.name, 'İ', 'i'), 'I', 'i'), 'ı', 'i')) like concat('%', :term, '%')
               or lower(replace(replace(replace(a.code, 'İ', 'i'), 'I', 'i'), 'ı', 'i')) like concat('%', :term, '%'))
          and (:allTypes = true or a.type in :types)
          and (:employeeVisible = true
               or a.type <> org.ece.blackrose.finance.domain.FinanceTypes.AccountType.EMPLOYEE)
          and (:allSegments = true or exists (select 1 from CrmProfile p
                                               where p.accountId = a.id and p.segment in :segments))
          and (:allTags = true or exists (select 1 from CrmProfile p join p.tags tag
                                           where p.accountId = a.id and tag in :tags))
          and (:allBranches = true or a.branchId is null or a.branchId in :branchIds)
        """)
    Page<Account> searchCustomers(
        @Param("term") String term,
        @Param("allTypes") boolean allTypes,
        @Param("types") Collection<AccountType> types,
        @Param("employeeVisible") boolean employeeVisible,
        @Param("allSegments") boolean allSegments,
        @Param("segments") Collection<String> segments,
        @Param("allTags") boolean allTags,
        @Param("tags") Collection<String> tags,
        @Param("allBranches") boolean allBranches,
        @Param("branchIds") Collection<UUID> branchIds,
        Pageable pageable);
  }

  public interface ContactRepository extends JpaRepository<Contact, UUID> {

    List<Contact> findByAccountIdOrderByFullName(UUID accountId);

    List<Contact> findByAccountIdAndNotifyDeparturesTrue(UUID accountId);

    List<Contact> findByAccountIdAndNotifyDeliveriesTrue(UUID accountId);
  }

  public interface FunnelRow {
    String getStage();

    String getCurrency();

    long getCount();

    BigDecimal getTotal();
  }

  public interface OwnerRow {
    String getOwnerEmail();

    long getOpen();

    long getWon();

    long getLost();
  }

  public interface OpportunityRepository extends JpaRepository<Opportunity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Opportunity o where o.id = :id")
    Optional<Opportunity> findForUpdate(@Param("id") UUID id);

    @Query("select o from Opportunity o where (:stage is null or o.stage = :stage)")
    Page<Opportunity> search(@Param("stage") OpportunityStage stage, Pageable pageable);

    /** Fırsatlar; {@code all = false} iken yalnız şubesiz ya da verilen iş yerlerindeki cariler. */
    @Query(
        "select o from Opportunity o where (:stage is null or o.stage = :stage) and (:all = true"
            + " or exists (select a.id from Account a where a.id = o.accountId"
            + " and (a.branchId is null or a.branchId in :branches)))")
    Page<Opportunity> searchScoped(
        @Param("stage") OpportunityStage stage,
        @Param("all") boolean all,
        @Param("branches") java.util.Collection<UUID> branches,
        Pageable pageable);

    @Query(
        value =
            """
            select stage as "stage", currency as "currency", count(*) as "count",
                   coalesce(sum(amount), 0) as "total"
            from opportunity where deleted = false
            group by stage, currency
            """,
        nativeQuery = true)
    List<FunnelRow> funnel();

    @Query(
        value =
            """
            select owner_email as "ownerEmail",
                   count(*) filter (where stage not in ('WON', 'LOST')) as "open",
                   count(*) filter (where stage = 'WON') as "won",
                   count(*) filter (where stage = 'LOST') as "lost"
            from opportunity where deleted = false
            group by owner_email
            order by owner_email
            """,
        nativeQuery = true)
    List<OwnerRow> byOwner();
  }

  public interface CrmActivityRepository extends JpaRepository<CrmActivity, UUID> {

    Page<CrmActivity> findByAccountId(UUID accountId, Pageable pageable);

    List<CrmActivity> findByOpportunityIdOrderByCreatedAt(UUID opportunityId);

    @Query(
        """
        select a from CrmActivity a
        where a.completedAt is null and a.dueDate is not null and a.dueDate <= :until
        order by a.dueDate
        """)
    List<CrmActivity> upcoming(@Param("until") LocalDate until, Pageable pageable);
  }

  public interface TaxRateRepository extends JpaRepository<TaxRate, UUID> {

    Optional<TaxRate> findByCode(String code);
  }

  /** Müşteri içe aktarmada vergi numarasıyla eşleştirme (VKN düz, TCKN hash). */
  public interface AccountTaxLookupRepository extends Repository<Account, UUID> {

    Optional<Account> findFirstByTaxNumberOrderByCodeAsc(String taxNumber);

    Optional<Account> findFirstByTaxNumberHashOrderByCodeAsc(String taxNumberHash);
  }

  public interface TariffRepository extends JpaRepository<Tariff, UUID> {

    Optional<Tariff> findByCode(String code);

    @Query(
        """
        select t from Tariff t
        where t.active = true and t.accountId = :accountId and t.validFrom <= :date
          and (t.validTo is null or t.validTo >= :date)
        order by t.validFrom desc, t.code
        """)
    List<Tariff> validForAccount(@Param("accountId") UUID accountId, @Param("date") LocalDate date);

    @Query(
        """
        select t from Tariff t
        where t.active = true and t.accountId is null and t.validFrom <= :date
          and (t.validTo is null or t.validTo >= :date)
        order by t.validFrom desc, t.code
        """)
    List<Tariff> validGeneral(@Param("date") LocalDate date);
  }

  public interface TariffLineRepository extends JpaRepository<TariffLine, UUID> {

    List<TariffLine> findByTariffId(UUID tariffId);
  }

  public interface QuoteRepository extends JpaRepository<Quote, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from Quote q where q.id = :id")
    Optional<Quote> findForUpdate(@Param("id") UUID id);

    /**
     * Teklif listesi. {@code allCompanies} false ise yalnız {@code companyIds} (LIMITED kullanıcı
     * kapsamı); {@code allRequested} false ise ayrıca istenen şirketler (kesişim). Boş liste
     * bayrağı "hepsi" demektir; geçerlilik tarihi {@code ListFilters} nöbetçileriyle, {@code term}
     * küçük harfli LIKE deseni ya da "" gelir (numara, cari adı, not).
     */
    @Query(
        """
        select q from Quote q
        where (:allStatuses = true or q.status in :statuses)
          and (:allAccounts = true or q.accountId in :accountIds)
          and (:allCompanies = true or q.companyId in :companyIds)
          and (:allRequested = true or q.companyId in :requestedCompanyIds)
          and (:allCurrencies = true or q.currency in :currencies)
          and q.validUntil >= :from and q.validUntil <= :to
          and (:term = ''
               or lower(q.number) like :term escape '\\'
               or lower(coalesce(q.notes, '')) like :term escape '\\'
               or exists (select 1 from Account a
                          where a.id = q.accountId and lower(a.name) like :term escape '\\'))
        """)
    Page<Quote> search(
        @Param("allStatuses") boolean allStatuses,
        @Param("statuses") Collection<QuoteStatus> statuses,
        @Param("allAccounts") boolean allAccounts,
        @Param("accountIds") Collection<UUID> accountIds,
        @Param("allCompanies") boolean allCompanies,
        @Param("companyIds") Collection<UUID> companyIds,
        @Param("allRequested") boolean allRequested,
        @Param("requestedCompanyIds") Collection<UUID> requestedCompanyIds,
        @Param("allCurrencies") boolean allCurrencies,
        @Param("currencies") Collection<String> currencies,
        @Param("from") LocalDate from,
        @Param("to") LocalDate to,
        @Param("term") String term,
        Pageable pageable);

    List<Quote> findByNumberOrderByVersion(String number);

    @Query(value = "select nextval('quote_number_seq')", nativeQuery = true)
    long nextNumber();
  }

  public interface QuoteLineRepository extends JpaRepository<QuoteLine, UUID> {

    List<QuoteLine> findByQuoteIdOrderByCreatedAt(UUID quoteId);

    /** Birden çok teklifin satırları tek sorguda (sefer seçenekleri). */
    List<QuoteLine> findByQuoteIdInOrderByCreatedAt(Collection<UUID> quoteIds);
  }

  public interface QuoteDeliveryRepository extends JpaRepository<QuoteDelivery, UUID> {

    List<QuoteDelivery> findByQuoteIdOrderByCreatedAtDesc(UUID quoteId);
  }

  public interface ContractRepository extends JpaRepository<Contract, UUID> {

    @Query(
        """
        select c from Contract c
        where c.accountId = :accountId and c.companyId = :companyId and c.status = :status
          and c.startDate <= :end and c.endDate >= :start
        order by c.startDate desc, c.number
        """)
    List<Contract> overlapping(
        @Param("accountId") UUID accountId,
        @Param("companyId") UUID companyId,
        @Param("status") ContractStatus status,
        @Param("start") LocalDate start,
        @Param("end") LocalDate end);

    /** {@code allCompanies} false ise yalnız {@code companyIds} (LIMITED kullanıcı). */
    @Query(
        "select c from Contract c where (:accountId is null or c.accountId = :accountId)"
            + " and (:allCompanies = true or c.companyId in :companyIds)")
    Page<Contract> search(
        @Param("accountId") UUID accountId,
        @Param("allCompanies") boolean allCompanies,
        @Param("companyIds") Collection<UUID> companyIds,
        Pageable pageable);

    @Query(value = "select nextval('contract_number_seq')", nativeQuery = true)
    long nextNumber();

    List<Contract> findByStatusAndAccountIdIn(ContractStatus status, Collection<UUID> accountIds);
  }
}
