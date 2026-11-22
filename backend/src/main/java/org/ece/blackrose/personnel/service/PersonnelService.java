package org.ece.blackrose.personnel.service;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.ece.blackrose.common.TaxNumbers;
import org.ece.blackrose.common.completeness.CompletenessService;
import org.ece.blackrose.common.completeness.CompletenessTypes.MissingItem;
import org.ece.blackrose.common.completeness.CompletenessTypes.Subject;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.finance.service.AccountService;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.repository.IdentityRepositories.UserAccountRepository;
import org.ece.blackrose.identity.security.PersonalDataProtector;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.Branch;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.Company;
import org.ece.blackrose.organization.CompanyRepository;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.personnel.domain.Personnel;
import org.ece.blackrose.personnel.domain.Personnel.Protected;
import org.ece.blackrose.personnel.domain.PersonnelTypes.PersonnelStatus;
import org.ece.blackrose.personnel.repository.PersonnelQuery;
import org.ece.blackrose.personnel.repository.PersonnelQuery.Criteria;
import org.ece.blackrose.personnel.repository.PersonnelQuery.FacetField;
import org.ece.blackrose.personnel.repository.PersonnelQuery.FacetRow;
import org.ece.blackrose.personnel.repository.PersonnelRepository;
import org.ece.blackrose.personnel.web.PersonnelDtos.CreatePersonnelRequest;
import org.ece.blackrose.personnel.web.PersonnelDtos.FromDriversResponse;
import org.ece.blackrose.personnel.web.PersonnelDtos.PersonnelFacet;
import org.ece.blackrose.personnel.web.PersonnelDtos.PersonnelFacetValue;
import org.ece.blackrose.personnel.web.PersonnelDtos.PersonnelPersonalDataResponse;
import org.ece.blackrose.personnel.web.PersonnelDtos.PersonnelResponse;
import org.ece.blackrose.personnel.web.PersonnelDtos.UpdatePersonnelRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tek personel kartı (P5-B4, 9.12/9.14/2.11). Her kartın şirketine bağlı tek personel (EMPLOYEE)
 * carisi vardır: ofis personeline {@link AccountService#openEmployeeAccount} ile açılır, sürücü
 * kartı sürücünün mevcut carisini şirkete bağlar. Sürücünün şirketi iş yerinden türetilir; sürücü
 * başka şirketin seferine çıksa da avans/ödemesi bu caride, kendi şirketinde kalır. Kişisel veri
 * {@link PersonalDataProtector} ile; yanıtta maskeli, düz değer yalnız {@link #personalData}'da.
 */
@Service
public class PersonnelService {

  /** Denetim hedefi öneki. */
  public static final String TARGET = "PERSONNEL:";

  /** Sürücülerden üretilen kartların görevi. */
  public static final String DRIVER_POSITION = "Sürücü";

  private static final int FACET_LIMIT = 50;
  private static final Pattern WHITESPACE = Pattern.compile("\\s+");
  private static final Pattern TCKN = Pattern.compile("^[0-9]{11}$");
  private static final Map<String, String> SORTS =
      Map.of(
          "fullName", "p.full_name",
          "position", "p.position",
          "hireDate", "p.hire_date",
          "status", "p.status",
          "createdAt", "p.created_at");

  /** Liste süzgeci; boş küme/null = süzgeç yok. */
  @Schema(name = "PersonnelListFilter")
  public record Filter(
      String search,
      List<UUID> companyIds,
      List<UUID> branchIds,
      List<String> positions,
      List<PersonnelStatus> statuses,
      Boolean driver) {}

  private enum Outcome {
    CREATED,
    EXISTING,
    SKIPPED
  }

  private final PersonnelRepository personnel;
  private final PersonnelQuery query;
  private final DriverRepository drivers;
  private final UserAccountRepository users;
  private final AccountService accounts;
  private final BranchScopeService scope;
  private final CompanyResolver companyResolver;
  private final CompanyRepository companies;
  private final BranchRepository branches;
  private final PersonalDataProtector protector;
  private final AuditService audit;

  @SuppressWarnings("java:S107")
  private final CompletenessService completeness;

  public PersonnelService(
      PersonnelRepository personnel,
      PersonnelQuery query,
      DriverRepository drivers,
      UserAccountRepository users,
      AccountService accounts,
      BranchScopeService scope,
      CompanyResolver companyResolver,
      CompanyRepository companies,
      BranchRepository branches,
      PersonalDataProtector protector,
      AuditService audit,
      CompletenessService completeness) {
    this.completeness = completeness;
    this.personnel = personnel;
    this.query = query;
    this.drivers = drivers;
    this.users = users;
    this.accounts = accounts;
    this.scope = scope;
    this.companyResolver = companyResolver;
    this.companies = companies;
    this.branches = branches;
    this.protector = protector;
    this.audit = audit;
  }

  // --- okuma

  @Transactional(readOnly = true)
  public Page<PersonnelResponse> list(Filter filter, Pageable pageable) {
    Criteria criteria = criteria(filter);
    List<UUID> ids =
        query.ids(
            criteria, orderBy(pageable.getSort()), pageable.getPageSize(), pageable.getOffset());
    Map<UUID, Personnel> byId =
        personnel.findAllById(ids).stream()
            .collect(Collectors.toMap(Personnel::getId, Function.identity()));
    List<Personnel> ordered = ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    return new PageImpl<>(responses(ordered), pageable, query.count(criteria));
  }

  @Transactional(readOnly = true)
  public List<PersonnelFacet> facets(Filter filter, String facet, String q) {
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
    List<PersonnelFacet> result = new ArrayList<>();
    for (FacetField field : fields) {
      List<FacetRow> rows = query.facet(field, criteria, q, FACET_LIMIT + 1);
      boolean truncated = rows.size() > FACET_LIMIT;
      List<FacetRow> kept = truncated ? rows.subList(0, FACET_LIMIT) : rows;
      result.add(
          new PersonnelFacet(
              field.key(),
              kept.stream()
                  .map(row -> new PersonnelFacetValue(row.value(), row.label(), row.count()))
                  .toList(),
              truncated));
    }
    return result;
  }

  @Transactional(readOnly = true)
  public PersonnelResponse get(UUID id) {
    return responses(List.of(visible(id))).get(0);
  }

  /** Düz T.C. no, IBAN ve adres; her okuma denetim olayı yazar (ayrıntıda düz değer yok). */
  @Transactional(readOnly = true)
  public PersonnelPersonalDataResponse personalData(UUID id) {
    Personnel card = visible(id);
    audit.record(AuditEvent.PERSONNEL_PERSONAL_DATA_VIEWED, TARGET + id, null);
    return new PersonnelPersonalDataResponse(
        id,
        protector.decrypt(card.getNationalIdEnc()),
        protector.decrypt(card.getIbanEnc()),
        protector.decrypt(card.getAddressEnc()));
  }

  // --- yazma

  @Transactional
  public PersonnelResponse create(CreatePersonnelRequest request) {
    scope.requireNew(request.branchId());
    UUID company = companyResolver.companyOf(request.branchId());
    String nationalId = normalizeNationalId(request.nationalId());
    requireNationalIdFree(nationalId, null);
    String iban = normalizeIban(request.iban());
    requireUserFree(request.userId(), null);
    UUID accountId;
    if (request.driverId() != null) {
      Driver driver = lockedDriver(request.driverId());
      scope.requireVisible(driver.getBranchId());
      if (!companyResolver.companyOf(driver.getBranchId()).equals(company)) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "PERSONNEL_DRIVER_COMPANY_MISMATCH",
            "Sürücünün kartı sürücünün şirketindeki bir iş yerinde açılır.");
      }
      if (personnel.findByDriverId(driver.getId()).isPresent()) {
        throw new BusinessException(
            HttpStatus.CONFLICT,
            "PERSONNEL_DRIVER_TAKEN",
            "Bu sürücünün personel kartı zaten var.");
      }
      if (!bind(driver, company)) {
        throw new BusinessException(
            HttpStatus.CONFLICT,
            "PERSONNEL_ACCOUNT_COMPANY_MISMATCH",
            "Sürücünün carisi başka bir şirkete bağlı.");
      }
      accountId = driver.getAccountId();
    } else {
      accountId =
          accounts.openEmployeeAccount(request.fullName().trim(), request.branchId(), company);
    }
    Personnel card = new Personnel(company, accountId, request.driverId());
    card.update(
        request.fullName().trim(),
        blankToNull(request.position()),
        request.branchId(),
        request.hireDate(),
        null,
        PersonnelStatus.ACTIVE,
        request.userId());
    card.changeNationalId(protectNationalId(nationalId));
    card.changeIban(protectIban(iban));
    card.changeAddress(protector.encrypt(blankToNull(request.address())));
    personnel.saveAndFlush(card);
    audit.record(
        AuditEvent.PERSONNEL_CREATED,
        TARGET + card.getId(),
        request.driverId() == null ? "office" : "driver");
    return responses(List.of(card)).get(0);
  }

  @Transactional
  public PersonnelResponse update(UUID id, UpdatePersonnelRequest request) {
    Personnel card = find(id);
    scope.requireForUpdate(request.branchId(), card.getBranchId());
    if (!companyResolver.companyOf(request.branchId()).equals(card.getCompanyId())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "PERSONNEL_COMPANY_LOCKED",
          "Personelin şirketi değiştirilemez; carisi kendi şirketinde kalır.");
    }
    requireDates(request.hireDate(), request.exitDate(), request.status());
    requireUserFree(request.userId(), id);
    List<String> changed = new ArrayList<>();
    String fullName = request.fullName().trim();
    String position = blankToNull(request.position());
    note(changed, "fullName", card.getFullName(), fullName);
    note(changed, "position", card.getPosition(), position);
    note(changed, "branch", card.getBranchId(), request.branchId());
    note(changed, "hireDate", card.getHireDate(), request.hireDate());
    note(changed, "exitDate", card.getExitDate(), request.exitDate());
    note(changed, "status", card.getStatus(), request.status());
    note(changed, "user", card.getUserId(), request.userId());
    if (request.nationalId() != null && !request.nationalId().equals(card.getNationalIdMasked())) {
      String nationalId = normalizeNationalId(request.nationalId());
      requireNationalIdFree(nationalId, id);
      card.changeNationalId(protectNationalId(nationalId));
      changed.add("nationalId");
    }
    if (request.iban() != null && !request.iban().equals(card.getIbanMasked())) {
      card.changeIban(protectIban(normalizeIban(request.iban())));
      changed.add("iban");
    }
    if (request.address() != null) {
      card.changeAddress(protector.encrypt(blankToNull(request.address())));
      changed.add("address");
    }
    card.update(
        fullName,
        position,
        request.branchId(),
        request.hireDate(),
        request.exitDate(),
        request.status(),
        request.userId());
    personnel.saveAndFlush(card);
    audit.record(AuditEvent.PERSONNEL_UPDATED, TARGET + id, String.join(",", changed));
    return responses(List.of(card)).get(0);
  }

  /**
   * Mevcut sürücülerden kart ve cari üretimi (idempotent). LIMITED kullanıcıda yalnız görünür iş
   * yerlerinin sürücüleri işlenir. Carisi başka şirkete bağlı sürücü atlanır.
   */
  @Transactional
  public FromDriversResponse fromDrivers() {
    Set<UUID> allowed = scope.allowedOrNull();
    int created = 0;
    int existing = 0;
    List<String> skipped = new ArrayList<>();
    for (Driver driver : drivers.findAll()) {
      if (allowed != null && !allowed.contains(driver.getBranchId())) {
        continue;
      }
      switch (ensure(driver)) {
        case CREATED -> created++;
        case EXISTING -> existing++;
        case SKIPPED -> skipped.add(driver.getCode());
      }
    }
    audit.record(
        AuditEvent.PERSONNEL_FROM_DRIVERS,
        TARGET + "from-drivers",
        "created=" + created + ",existing=" + existing + ",skipped=" + skipped.size());
    return new FromDriversResponse(created, existing, skipped);
  }

  /**
   * Sürücü avansı/ödemesinin yazılacağı personel carisi: kart yoksa açılır ve cari sürücünün
   * şirketine bağlanır. Sürücü yoksa {@code null} döner ve hiçbir şey yazılmaz (çağıranın 404
   * denetimi geçerlidir); kapsam dışı sürücü 403. Kart açılamadıysa sürücünün carisi döner.
   */
  @Transactional
  public UUID accountForDriver(UUID driverId) {
    Driver driver = drivers.findById(driverId).orElse(null);
    if (driver == null) {
      return null;
    }
    scope.requireVisible(driver.getBranchId());
    ensure(driver);
    return personnel
        .findByDriverId(driverId)
        .map(Personnel::getAccountId)
        .orElse(driver.getAccountId());
  }

  // --- iç

  private Outcome ensure(Driver found) {
    if (personnel.findByDriverId(found.getId()).isPresent()) {
      return Outcome.EXISTING;
    }
    Driver driver = lockedDriver(found.getId());
    if (personnel.findByDriverId(driver.getId()).isPresent()) {
      return Outcome.EXISTING;
    }
    UUID company = companyResolver.companyOf(driver.getBranchId());
    if (!bind(driver, company)) {
      return Outcome.SKIPPED;
    }
    UUID userId =
        driver.getUserId() != null && personnel.findByUserId(driver.getUserId()).isEmpty()
            ? driver.getUserId()
            : null;
    Personnel card = new Personnel(company, driver.getAccountId(), driver.getId());
    card.update(
        driver.getFullName(),
        DRIVER_POSITION,
        driver.getBranchId(),
        driver.getHireDate(),
        null,
        PersonnelStatus.ACTIVE,
        userId);
    String hash = driver.getNationalIdHash();
    if (hash != null && personnel.findByNationalIdHash(hash).isEmpty()) {
      card.changeNationalId(
          new Protected(driver.getNationalIdEnc(), hash, driver.getNationalIdMasked()));
    }
    card.changeAddress(driver.getAddressEnc());
    personnel.saveAndFlush(card);
    audit.record(AuditEvent.PERSONNEL_CREATED, TARGET + card.getId(), "driver");
    return Outcome.CREATED;
  }

  private boolean bind(Driver driver, UUID company) {
    return driver.getAccountId() != null
        && accounts.bindEmployeeAccount(driver.getAccountId(), company);
  }

  private Driver lockedDriver(UUID id) {
    return drivers
        .findForUpdate(id)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Sürücü bulunamadı."));
  }

  private Personnel find(UUID id) {
    return personnel
        .findById(id)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "PERSONNEL_NOT_FOUND", "Personel bulunamadı."));
  }

  private Personnel visible(UUID id) {
    Personnel card = find(id);
    scope.requireVisible(card.getBranchId());
    return card;
  }

  private Criteria criteria(Filter filter) {
    BranchFilter branchFilter = scope.filter(null, filter.branchIds());
    String search =
        filter.search() == null || filter.search().isBlank()
            ? null
            : filter.search().trim().toLowerCase(Locale.ROOT);
    String compact = search == null ? null : WHITESPACE.matcher(search).replaceAll("");
    return new Criteria(
        scope.allowedOrNull(),
        search,
        compact != null && TCKN.matcher(compact).matches() ? protector.hash(compact) : null,
        filter.companyIds(),
        branchFilter.allBranches() ? null : branchFilter.branchIds(),
        filter.positions(),
        filter.statuses() == null ? null : filter.statuses().stream().map(Enum::name).toList(),
        filter.driver());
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

  private List<PersonnelResponse> responses(List<Personnel> cards) {
    Map<UUID, String> companyNames =
        companies
            .findAllById(cards.stream().map(Personnel::getCompanyId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(Company::getId, Company::getShortName));
    Map<UUID, String> branchNames =
        branches
            .findAllById(cards.stream().map(Personnel::getBranchId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(Branch::getId, Branch::getName));
    // P5-B5: eksikler tek sorguda.
    Map<UUID, List<MissingItem>> missing =
        completeness.missing(Subject.PERSONNEL, cards.stream().map(Personnel::getId).toList());
    return cards.stream()
        .map(
            card ->
                new PersonnelResponse(
                    card.getId(),
                    card.getFullName(),
                    card.getPosition(),
                    card.getCompanyId(),
                    companyNames.get(card.getCompanyId()),
                    card.getBranchId(),
                    branchNames.get(card.getBranchId()),
                    card.getHireDate(),
                    card.getExitDate(),
                    card.getStatus(),
                    card.getNationalIdMasked(),
                    card.getIbanMasked(),
                    card.getAddressEnc() != null,
                    card.getUserId(),
                    card.getDriverId(),
                    card.getDriverId() != null,
                    card.getAccountId(),
                    missing.getOrDefault(card.getId(), List.of())))
        .toList();
  }

  private void requireUserFree(UUID userId, UUID personnelId) {
    if (userId == null) {
      return;
    }
    if (!users.existsById(userId)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY, "USER_NOT_FOUND", "Kullanıcı bulunamadı.");
    }
    personnel
        .findByUserId(userId)
        .filter(other -> !other.getId().equals(personnelId))
        .ifPresent(
            other -> {
              throw new BusinessException(
                  HttpStatus.CONFLICT,
                  "PERSONNEL_USER_TAKEN",
                  "Bu kullanıcı başka bir personel kartına bağlı.");
            });
  }

  private void requireNationalIdFree(String nationalId, UUID personnelId) {
    if (nationalId == null) {
      return;
    }
    personnel
        .findByNationalIdHash(protector.hash(nationalId))
        .filter(other -> !other.getId().equals(personnelId))
        .ifPresent(
            other -> {
              throw new BusinessException(
                  HttpStatus.CONFLICT,
                  "NATIONAL_ID_TAKEN",
                  "Bu T.C. kimlik numarası başka bir personelde kayıtlı.");
            });
  }

  /** Ayrıldı durumu ayrılış tarihi ister; ayrılış girişten önce olamaz. */
  static void requireDates(LocalDate hire, LocalDate exit, PersonnelStatus status) {
    if (status == PersonnelStatus.LEFT && exit == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "PERSONNEL_EXIT_DATE_REQUIRED",
          "Ayrılan personel için ayrılış tarihi girin.");
    }
    if (hire != null && exit != null && exit.isBefore(hire)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "PERSONNEL_DATES_INVALID",
          "Ayrılış tarihi işe giriş tarihinden önce olamaz.");
    }
  }

  /** Boş metin → null; dolu değer T.C./YKN algoritmasıyla denetlenir. */
  static String normalizeNationalId(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String value = WHITESPACE.matcher(raw).replaceAll("");
    if (!TaxNumbers.isValidTckn(value)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY, "NATIONAL_ID_INVALID", "T.C. kimlik numarası geçersiz.");
    }
    return value;
  }

  /** Boş metin → null; dolu değer ISO 13616 ile denetlenir. */
  static String normalizeIban(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String value = PersonalDataProtector.normalizeIban(raw);
    if (!PersonalDataProtector.isValidIban(value)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY, "IBAN_INVALID", "IBAN geçersiz.");
    }
    return value;
  }

  private Protected protectNationalId(String nationalId) {
    return nationalId == null
        ? Protected.NONE
        : new Protected(
            protector.encrypt(nationalId),
            protector.hash(nationalId),
            PersonalDataProtector.maskTaxNumber(nationalId));
  }

  private Protected protectIban(String iban) {
    return iban == null
        ? Protected.NONE
        : new Protected(
            protector.encrypt(iban), protector.hash(iban), PersonalDataProtector.maskIban(iban));
  }

  private static void note(Collection<String> changed, String name, Object before, Object after) {
    if (!Objects.equals(before, after)) {
      changed.add(name);
    }
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
