package org.ece.blackrose.personnel.salary;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountTransactionRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.BalanceRow;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.Branch;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.Company;
import org.ece.blackrose.organization.CompanyRepository;
import org.ece.blackrose.personnel.domain.Personnel;
import org.ece.blackrose.personnel.repository.PersonnelRepository;
import org.ece.blackrose.personnel.salary.SalaryDefinitionQuery.Criteria;
import org.ece.blackrose.personnel.salary.SalaryDefinitionQuery.FacetField;
import org.ece.blackrose.personnel.salary.SalaryDefinitionQuery.FacetRow;
import org.ece.blackrose.personnel.salary.SalaryDefinitionQuery.Row;
import org.ece.blackrose.personnel.salary.SalaryDtos.SalaryBulkRequest;
import org.ece.blackrose.personnel.salary.SalaryDtos.SalaryBulkResponse;
import org.ece.blackrose.personnel.salary.SalaryDtos.SalaryBulkRow;
import org.ece.blackrose.personnel.salary.SalaryDtos.SalaryDefinitionRequest;
import org.ece.blackrose.personnel.salary.SalaryDtos.SalaryDefinitionResponse;
import org.ece.blackrose.personnel.salary.SalaryDtos.SalaryDefinitionRowResponse;
import org.ece.blackrose.personnel.salary.SalaryDtos.SalaryFacet;
import org.ece.blackrose.personnel.salary.SalaryDtos.SalaryFacetValue;
import org.ece.blackrose.personnel.service.PersonnelService;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Maaş tanımı (P8-B1, 9.4). Maaş dışarıda hesaplanır; personel başına geçerlilik tarihli iki net
 * tutar tutulur: Ana ödeme (resmi) ve Ek ödeme (elden). Aralıklar çakışmaz (422 {@code
 * SALARY_RANGE_OVERLAP}); açık uçlu yeni kayıt önceki etkin kaydı yeni başlangıçtan bir gün önce
 * kapatır; aynı gün başlayan kayıt düzeltmedir (eski kayıt {@code deleted}). Defter yazılmaz:
 * tahakkuk ve ödeme bordro kartının işidir. Denetim ayrıntısında tutar maskelidir.
 */
@Service
public class SalaryDefinitionService {

  /** Denetim ayrıntısında tutarın yerine yazılan maske. */
  static final String MASK = "***";

  private static final String DEFAULT_CURRENCY = "TRY";
  private static final int FACET_LIMIT = 50;
  private static final Map<String, String> SORTS =
      Map.of(
          "fullName", "p.full_name",
          "position", "p.position",
          "validFrom", "s.valid_from");

  /** Liste süzgeci; boş küme/null = süzgeç yok; {@code asOf} null = bugün. */
  @Schema(name = "SalaryDefinitionListFilter")
  public record Filter(
      String search,
      List<UUID> companyIds,
      List<UUID> branchIds,
      List<String> positions,
      Boolean defined,
      LocalDate asOf) {}

  private final SalaryDefinitionRepository definitions;
  private final SalaryDefinitionQuery query;
  private final PersonnelRepository personnel;
  private final AccountTransactionRepository transactions;
  private final BranchScopeService scope;
  private final CompanyRepository companies;
  private final BranchRepository branches;
  private final AuditService audit;
  private final TenantClock clock;

  @SuppressWarnings("java:S107")
  public SalaryDefinitionService(
      SalaryDefinitionRepository definitions,
      SalaryDefinitionQuery query,
      PersonnelRepository personnel,
      AccountTransactionRepository transactions,
      BranchScopeService scope,
      CompanyRepository companies,
      BranchRepository branches,
      AuditService audit,
      TenantClock clock) {
    this.definitions = definitions;
    this.query = query;
    this.personnel = personnel;
    this.transactions = transactions;
    this.scope = scope;
    this.companies = companies;
    this.branches = branches;
    this.audit = audit;
    this.clock = clock;
  }

  // --- okuma

  @Transactional(readOnly = true)
  public Page<SalaryDefinitionRowResponse> list(Filter filter, Pageable pageable) {
    Criteria criteria = criteria(filter);
    List<Row> rows =
        query.rows(
            criteria, orderBy(pageable.getSort()), pageable.getPageSize(), pageable.getOffset());
    Map<UUID, Personnel> cards =
        personnel.findAllById(rows.stream().map(Row::personnelId).toList()).stream()
            .collect(Collectors.toMap(Personnel::getId, Function.identity()));
    Map<UUID, SalaryDefinition> current =
        definitions
            .findAllById(rows.stream().map(Row::definitionId).filter(id -> id != null).toList())
            .stream()
            .collect(Collectors.toMap(SalaryDefinition::getId, Function.identity()));
    Map<UUID, String> companyNames =
        companies
            .findAllById(cards.values().stream().map(Personnel::getCompanyId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(Company::getId, Company::getShortName));
    Map<UUID, String> branchNames =
        branches
            .findAllById(cards.values().stream().map(Personnel::getBranchId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(Branch::getId, Branch::getName));
    List<SalaryDefinitionRowResponse> content = new ArrayList<>();
    for (Row row : rows) {
      Personnel card = cards.get(row.personnelId());
      SalaryDefinition def = row.definitionId() == null ? null : current.get(row.definitionId());
      content.add(
          new SalaryDefinitionRowResponse(
              card.getId(),
              card.getFullName(),
              card.getPosition(),
              card.getCompanyId(),
              companyNames.get(card.getCompanyId()),
              card.getBranchId(),
              branchNames.get(card.getBranchId()),
              card.getDriverId() != null,
              def == null ? null : def.getId(),
              def == null ? null : def.getOfficialNet(),
              def == null ? null : def.getCashNet(),
              def == null ? null : def.getCurrency(),
              def == null ? null : def.getValidFrom(),
              def == null ? null : def.getValidTo(),
              def == null ? null : def.getPayModel(),
              def == null ? null : def.getTripFee(),
              def == null ? null : def.getTripFeeCurrency()));
    }
    return new PageImpl<>(content, pageable, query.count(criteria));
  }

  @Transactional(readOnly = true)
  public List<SalaryFacet> facets(Filter filter, String facet, String q) {
    Criteria criteria = criteria(filter);
    List<FacetField> fields;
    if (facet == null || facet.isBlank()) {
      fields = List.of(FacetField.values());
    } else {
      FacetField field = FacetField.ofKey(facet.trim());
      if (field == null) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "FACET_INVALID", "Bilinmeyen süzgeç alanı: " + facet);
      }
      fields = List.of(field);
    }
    List<SalaryFacet> result = new ArrayList<>();
    for (FacetField field : fields) {
      List<FacetRow> rows = query.facet(field, criteria, q, FACET_LIMIT + 1);
      boolean truncated = rows.size() > FACET_LIMIT;
      List<FacetRow> kept = truncated ? rows.subList(0, FACET_LIMIT) : rows;
      result.add(
          new SalaryFacet(
              field.key(),
              kept.stream()
                  .map(row -> new SalaryFacetValue(row.value(), row.label(), row.count()))
                  .toList(),
              truncated));
    }
    return result;
  }

  // --- yazma

  @Transactional
  public SalaryDefinitionResponse save(UUID personnelId, SalaryDefinitionRequest request) {
    Personnel card = locked(personnelId);
    SalaryDefinition saved = apply(card, request);
    record(card, saved);
    return responses(List.of(card), List.of(saved)).get(0);
  }

  /**
   * Tablo girişi: tüm satırlar tek işlemde. Satır hataları toplanır; biri bile hatalıysa hiçbir
   * satır yazılmaz ve 422 {@code SALARY_BULK_INVALID} ayrıntısında {@code row=<n>:<kod>} döner.
   * Kapsam dışı personel tüm isteği 403 ile durdurur.
   */
  @Transactional
  public SalaryBulkResponse bulk(SalaryBulkRequest request) {
    List<String> errors = new ArrayList<>();
    List<Personnel> cards = new ArrayList<>();
    List<SalaryDefinition> saved = new ArrayList<>();
    Set<UUID> seen = new HashSet<>();
    int index = 0;
    for (SalaryBulkRow row : request.rows()) {
      index++;
      if (!seen.add(row.personnelId())) {
        errors.add(rowError(index, "SALARY_DUPLICATE_ROW"));
        continue;
      }
      try {
        Personnel card = locked(row.personnelId());
        saved.add(apply(card, row.request()));
        cards.add(card);
      } catch (BusinessException e) {
        if (e.getStatus() == HttpStatus.FORBIDDEN) {
          throw e;
        }
        errors.add(rowError(index, e.getCode()));
      }
    }
    if (!errors.isEmpty()) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "SALARY_BULK_INVALID",
          "Hatalı satırlar var; hiçbir satır kaydedilmedi.",
          errors);
    }
    for (int i = 0; i < cards.size(); i++) {
      record(cards.get(i), saved.get(i));
    }
    return new SalaryBulkResponse(saved.size(), responses(cards, saved));
  }

  // --- iç

  /**
   * Aralık kuralları ve yazım. Önce tüm denetim, sonra değişiklik: aynı gün başlayan kayıt silinir,
   * açık uçlu yeni kayıt önceki etkin kaydı kapatır, kalan her kayıtla çakışma 422.
   */
  SalaryDefinition apply(Personnel card, SalaryDefinitionRequest request) {
    LocalDate from = request.validFrom();
    LocalDate to = request.validTo();
    if (to != null && to.isBefore(from)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "SALARY_RANGE_INVALID",
          "Bitiş tarihi başlangıç tarihinden önce olamaz.");
    }
    boolean tripFee = request.payModel() == SalaryDefinition.PayModel.TRIP_FEE;
    if (tripFee != (request.tripFee() != null) || (tripFee && request.cashNet().signum() != 0)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "SALARY_TRIP_FEE_INVALID",
          "Sefer ücretli modelde sefer ücreti girilir ve elden maaş 0 olur (ücret her şey dahil);"
              + " aylık modelde sefer ücreti boş kalır.");
    }
    SalaryDefinition replaced = null;
    SalaryDefinition closing = null;
    for (SalaryDefinition existing : definitions.findByPersonnelIdOrderByValidFrom(card.getId())) {
      if (existing.getValidFrom().equals(from)) {
        replaced = existing;
      } else if (to == null
          && existing.getValidTo() == null
          && existing.getValidFrom().isBefore(from)) {
        closing = existing;
      } else if (overlaps(existing.getValidFrom(), existing.getValidTo(), from, to)) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "SALARY_RANGE_OVERLAP",
            "Bu tarih aralığı personelin başka bir maaş tanımıyla çakışıyor.");
      }
    }
    if (replaced != null) {
      replaced.markDeleted();
      definitions.saveAndFlush(replaced);
    }
    if (closing != null) {
      closing.closeAt(from.minusDays(1));
      definitions.saveAndFlush(closing);
    }
    String currency = request.currency() == null ? DEFAULT_CURRENCY : request.currency();
    return definitions.saveAndFlush(
        new SalaryDefinition(
            card.getId(),
            card.getCompanyId(),
            request.officialNet(),
            request.cashNet(),
            currency,
            from,
            to,
            tripFee ? request.tripFee() : null,
            tripFee ? request.tripFeeCurrency() : null));
  }

  static boolean overlaps(LocalDate fromA, LocalDate toA, LocalDate fromB, LocalDate toB) {
    boolean aEndsBeforeB = toA != null && toA.isBefore(fromB);
    boolean bEndsBeforeA = toB != null && toB.isBefore(fromA);
    return !aEndsBeforeB && !bEndsBeforeA;
  }

  /** Denetim ayrıntısı: tutarlar maskeli, yalnız tarihler ve para birimi düz. */
  static String auditDetails(SalaryDefinition def) {
    return "official: "
        + MASK
        + ", cash: "
        + MASK
        + ", currency="
        + def.getCurrency()
        + ", validFrom="
        + def.getValidFrom()
        + ", validTo="
        + (def.getValidTo() == null ? "-" : def.getValidTo())
        + ", payModel="
        + def.getPayModel();
  }

  private void record(Personnel card, SalaryDefinition def) {
    audit.record(
        AuditEvent.SALARY_DEFINITION_CHANGED,
        PersonnelService.TARGET + card.getId(),
        auditDetails(def));
  }

  private Personnel locked(UUID personnelId) {
    Personnel card =
        definitions
            .lockPersonnel(personnelId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "PERSONNEL_NOT_FOUND", "Personel bulunamadı."));
    scope.requireVisible(card.getBranchId());
    return card;
  }

  /** Personel carisinin açık borcu (TL, borç bakiyesi); avans ve sürücü borcu, yoksa 0. */
  private List<SalaryDefinitionResponse> responses(
      List<Personnel> cards, List<SalaryDefinition> saved) {
    Map<UUID, BigDecimal> debts = new HashMap<>();
    List<UUID> accounts = cards.stream().map(Personnel::getAccountId).distinct().toList();
    if (!accounts.isEmpty()) {
      for (BalanceRow row : transactions.balances(accounts, BranchFilter.all(null))) {
        debts.merge(row.getAccountId(), row.getTlBalance(), BigDecimal::add);
      }
    }
    List<SalaryDefinitionResponse> result = new ArrayList<>();
    for (int i = 0; i < saved.size(); i++) {
      SalaryDefinition def = saved.get(i);
      BigDecimal debt = debts.getOrDefault(cards.get(i).getAccountId(), BigDecimal.ZERO);
      result.add(
          new SalaryDefinitionResponse(
              def.getId(),
              def.getPersonnelId(),
              def.getCompanyId(),
              def.getOfficialNet(),
              def.getCashNet(),
              def.getCurrency(),
              def.getValidFrom(),
              def.getValidTo(),
              debt.signum() > 0 ? debt : BigDecimal.ZERO,
              def.getPayModel(),
              def.getTripFee(),
              def.getTripFeeCurrency()));
    }
    return result;
  }

  private Criteria criteria(Filter filter) {
    BranchFilter branchFilter = scope.filter(null, filter.branchIds());
    String search =
        filter.search() == null || filter.search().isBlank()
            ? null
            : filter.search().trim().toLowerCase(Locale.ROOT);
    return new Criteria(
        scope.allowedOrNull(),
        search,
        filter.companyIds(),
        branchFilter.allBranches() ? null : branchFilter.branchIds(),
        filter.positions(),
        filter.defined(),
        filter.asOf() == null ? clock.today() : filter.asOf());
  }

  static String orderBy(Sort sort) {
    if (sort == null || sort.isUnsorted()) {
      return "p.full_name asc";
    }
    List<String> parts = new ArrayList<>();
    for (Sort.Order order : sort) {
      String column = SORTS.get(order.getProperty());
      if (column == null) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "SORT_INVALID", "Bu alana göre sıralanamaz.");
      }
      parts.add(column + (order.isAscending() ? " asc" : " desc"));
    }
    return String.join(", ", parts);
  }

  private static String rowError(int index, String code) {
    return "row=" + index + ":" + code;
  }
}
