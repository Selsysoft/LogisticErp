package org.ece.blackrose.crm.service;

import io.swagger.v3.oas.annotations.media.Schema;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.ece.blackrose.common.TaxNumbers;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.crm.domain.CrmTypes.PriceUnit;
import org.ece.blackrose.crm.domain.CrmTypes.TariffLineKind;
import org.ece.blackrose.crm.domain.Tariff;
import org.ece.blackrose.crm.domain.TariffLine;
import org.ece.blackrose.crm.repository.CrmRepositories.AccountTaxLookupRepository;
import org.ece.blackrose.crm.repository.CrmRepositories.TariffLineRepository;
import org.ece.blackrose.crm.repository.CrmRepositories.TariffRepository;
import org.ece.blackrose.crm.web.CrmDtos.SaveTariffLineRequest;
import org.ece.blackrose.crm.web.CrmDtos.SaveTariffRequest;
import org.ece.blackrose.files.FileScanner;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.finance.service.AccountAccess;
import org.ece.blackrose.finance.service.AccountService;
import org.ece.blackrose.finance.web.AccountDtos.AccountProfileRequest;
import org.ece.blackrose.finance.web.FinanceDtos.SaveAccountRequest;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.security.PersonalDataProtector;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.integration.service.CsvRows;
import org.ece.blackrose.integration.service.CsvRows.Line;
import org.ece.blackrose.integration.service.CsvRows.RowException;
import org.ece.blackrose.organization.Branch;
import org.ece.blackrose.organization.BranchRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.Company;
import org.ece.blackrose.organization.CompanyRepository;
import org.ece.blackrose.organization.TaxIdType;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Müşteri kartı ve tarife .csv içe aktarma (P5-B7). UTF-8 (BOM'lu) ya da Windows-1254, noktalı
 * virgül ayraçlı dosya okunur; ondalık virgül ve Türkçe karakter doğru çözülür.
 *
 * <p>Önce önizlenir; kayıtta her satır kendi işleminde yazılır, hatalı satır diğerlerini engellemez
 * (nedeni satırda yazar). Kod/vergi no (tarifede tarife kodu + güzergâh) kayıtlıysa "güncelle"
 * seçeneği kapalıyken satır atlanır, açıkken güncellenir: aynı dosyayı ikinci kez yüklemek çift
 * kayıt açmaz. Müşteri yazımı {@link AccountService}, tarife yazımı {@link TariffService} üzerinden
 * olur; iş yeri ve şirket kapsamı satır bazında denetlenir.
 */
@Service
public class CrmImportService {

  public static final String CONTENT_TYPE = "text/csv;charset=UTF-8";
  public static final String CUSTOMER_TEMPLATE = "musteri-karti-sablonu.csv";
  public static final String TARIFF_TEMPLATE = "tarife-sablonu.csv";
  static final long MAX_BYTES = 5L * 1024 * 1024;
  static final int MAX_ROWS = 2000;
  private static final char BOM = '﻿';
  private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
  private static final Pattern CURRENCY = Pattern.compile("^[A-Z]{3}$");
  private static final BigDecimal MAX_AMOUNT = new BigDecimal("999999999999999");
  private static final int TARIFF_CODE_MAX = 50;

  public enum ImportKind {
    CUSTOMERS,
    TARIFFS;

    /** Yol parçası: "customers" / "tariffs". */
    public static ImportKind of(String value) {
      for (ImportKind kind : values()) {
        if (kind.name().equalsIgnoreCase(value)) {
          return kind;
        }
      }
      throw new BusinessException(
          HttpStatus.NOT_FOUND, "CRM_IMPORT_TYPE", "İçe aktarma türü bulunamadı.");
    }
  }

  /** Satır sonucu: önizlemede ne olacağı, kayıtta ne olduğu. */
  public enum ImportAction {
    CREATE,
    UPDATE,
    SKIPPED,
    ERROR
  }

  @Schema(name = "CrmImportRow")
  public record ImportRow(int line, String key, String name, ImportAction action, String message) {}

  @Schema(name = "CrmImportResult")
  public record Result(
      ImportKind type,
      boolean applied,
      boolean updateExisting,
      int created,
      int updated,
      int skipped,
      int errors,
      List<ImportRow> rows) {}

  private record Column(String label) {
    String key() {
      return columnKey(label);
    }
  }

  private static final List<Column> CUSTOMER_COLUMNS =
      List.of(
          new Column("Unvan*"),
          new Column("Cari kodu"),
          new Column("Vergi no"),
          new Column("Vergi dairesi"),
          new Column("Adres"),
          new Column("İl"),
          new Column("İlçe"),
          new Column("Telefon"),
          new Column("E-posta"),
          new Column("Şirket"),
          new Column("İş yeri kodu"));

  private static final List<Column> TARIFF_COLUMNS =
      List.of(
          new Column("Müşteri kodu*"),
          new Column("Çıkış*"),
          new Column("Varış*"),
          new Column("Araç tipi"),
          new Column("Birim"),
          new Column("Fiyat*"),
          new Column("Para birimi*"),
          new Column("Geçerlilik başlangıç*"),
          new Column("Geçerlilik bitiş"),
          new Column("Asgari tutar"),
          new Column("Tarife kodu"));

  private static final Map<String, PriceUnit> UNITS =
      Map.of(
          "TRIP",
          PriceUnit.TRIP,
          "SEFER",
          PriceUnit.TRIP,
          "TON",
          PriceUnit.TON,
          "PALLET",
          PriceUnit.PALLET,
          "PALET",
          PriceUnit.PALLET,
          "KM",
          PriceUnit.KM);

  // --- Plan modelleri

  private record CustomerValues(
      String name,
      String code,
      String taxNumber,
      String taxOffice,
      String address,
      String city,
      String district,
      String phone,
      String email,
      UUID branchId,
      UUID companyId) {}

  private record CustomerPlan(ImportRow row, UUID existingId, CustomerValues values) {}

  private record TariffValues(
      UUID accountId,
      String accountName,
      String tariffCode,
      String currency,
      LocalDate validFrom,
      LocalDate validTo,
      String origin,
      String destination,
      String vehicleType,
      PriceUnit unit,
      BigDecimal price,
      BigDecimal minAmount) {}

  private record TariffPlan(ImportRow row, UUID existingLineId, TariffValues values) {}

  private final AccountRepository accounts;
  private final AccountTaxLookupRepository taxLookup;
  private final AccountService accountService;
  private final AccountAccess access;
  private final TariffRepository tariffs;
  private final TariffLineRepository tariffLines;
  private final TariffService tariffService;
  private final BranchRepository branches;
  private final CompanyRepository companies;
  private final BranchScopeService scope;
  private final PersonalDataProtector protector;
  private final FileScanner scanner;
  private final AuditService audit;
  private final TransactionTemplate rowTransaction;

  @SuppressWarnings("java:S107")
  public CrmImportService(
      AccountRepository accounts,
      AccountTaxLookupRepository taxLookup,
      AccountService accountService,
      AccountAccess access,
      TariffRepository tariffs,
      TariffLineRepository tariffLines,
      TariffService tariffService,
      BranchRepository branches,
      CompanyRepository companies,
      BranchScopeService scope,
      PersonalDataProtector protector,
      FileScanner scanner,
      AuditService audit,
      PlatformTransactionManager transactionManager) {
    this.accounts = accounts;
    this.taxLookup = taxLookup;
    this.accountService = accountService;
    this.access = access;
    this.tariffs = tariffs;
    this.tariffLines = tariffLines;
    this.tariffService = tariffService;
    this.branches = branches;
    this.companies = companies;
    this.scope = scope;
    this.protector = protector;
    this.scanner = scanner;
    this.audit = audit;
    this.rowTransaction = new TransactionTemplate(transactionManager);
  }

  // --- Şablon

  /** Türkçe Excel'de çift tıklamayla açılır: UTF-8 BOM, noktalı virgül, yalnız başlık satırı. */
  public byte[] template(ImportKind kind) {
    List<Column> columns = columns(kind);
    String header = String.join(";", columns.stream().map(Column::label).toList());
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    out.writeBytes(("" + BOM + header + "\r\n").getBytes(StandardCharsets.UTF_8));
    return out.toByteArray();
  }

  public static String templateName(ImportKind kind) {
    return kind == ImportKind.CUSTOMERS ? CUSTOMER_TEMPLATE : TARIFF_TEMPLATE;
  }

  // --- Önizleme ve kayıt

  @Transactional(readOnly = true)
  public Result preview(ImportKind kind, String fileName, byte[] content, boolean updateExisting) {
    Table table = read(kind, fileName, content);
    if (kind == ImportKind.CUSTOMERS) {
      return customerResult(checkCustomers(table, updateExisting), false, updateExisting);
    }
    return tariffResult(checkTariffs(table, updateExisting), false, updateExisting);
  }

  /** Hatalı olmayan her satır kendi işleminde yazılır; yazım hatası yalnız o satıra düşer. */
  public Result apply(ImportKind kind, String fileName, byte[] content, boolean updateExisting) {
    Table table = read(kind, fileName, content);
    Result result;
    if (kind == ImportKind.CUSTOMERS) {
      List<CustomerPlan> plans = inReadOnly(() -> checkCustomers(table, updateExisting));
      List<CustomerPlan> done = new ArrayList<>();
      for (CustomerPlan plan : plans) {
        done.add(new CustomerPlan(writeRow(plan.row(), () -> writeCustomer(plan)), null, null));
      }
      result = customerResult(done, true, updateExisting);
      audit.record(AuditEvent.CUSTOMER_IMPORTED, "CRM_IMPORT:CUSTOMERS", summary(result));
    } else {
      List<TariffPlan> plans = inReadOnly(() -> checkTariffs(table, updateExisting));
      List<TariffPlan> done = new ArrayList<>();
      for (TariffPlan plan : plans) {
        done.add(new TariffPlan(writeRow(plan.row(), () -> writeTariffLine(plan)), null, null));
      }
      result = tariffResult(done, true, updateExisting);
      audit.record(AuditEvent.TARIFF_IMPORTED, "CRM_IMPORT:TARIFFS", summary(result));
    }
    return result;
  }

  private <T> T inReadOnly(Supplier<T> work) {
    TransactionTemplate readOnly = new TransactionTemplate(rowTransaction.getTransactionManager());
    readOnly.setReadOnly(true);
    return readOnly.execute(status -> work.get());
  }

  /** Satırı kendi işleminde yazar; iş kuralı hatası satıra "hata" olarak döner. */
  private ImportRow writeRow(ImportRow row, Runnable write) {
    if (row.action() == ImportAction.ERROR || row.action() == ImportAction.SKIPPED) {
      return row;
    }
    try {
      rowTransaction.executeWithoutResult(status -> write.run());
      return row;
    } catch (BusinessException ex) {
      return failed(row, ex.getMessage());
    } catch (DataIntegrityViolationException ex) {
      return failed(row, "Kayıt yazılamadı (benzersizlik ya da bütünlük kuralı).");
    }
  }

  private static ImportRow failed(ImportRow row, String message) {
    return new ImportRow(row.line(), row.key(), row.name(), ImportAction.ERROR, message);
  }

  private static String summary(Result result) {
    return result.created()
        + " yeni, "
        + result.updated()
        + " güncellenen, "
        + result.skipped()
        + " atlanan, "
        + result.errors()
        + " hatalı satır";
  }

  // --- Dosya okuma

  private record Table(ImportKind kind, Map<String, Integer> index, List<Line> lines) {}

  private Table read(ImportKind kind, String fileName, byte[] content) {
    if (fileName == null || !fileName.toLowerCase(Locale.ROOT).endsWith(".csv")) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "CRM_IMPORT_FILE_TYPE",
          "Yalnız .csv dosyası yüklenebilir; şablonu indirip doldurun.");
    }
    if (content == null || content.length == 0) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "CRM_IMPORT_FILE_EMPTY", "Dosya boş.");
    }
    if (content.length > MAX_BYTES) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "CRM_IMPORT_FILE_TOO_LARGE",
          "Dosya en çok " + MAX_BYTES / (1024 * 1024) + " MB olabilir.");
    }
    requireClean(fileName, content);
    List<String> header = CsvRows.header(content);
    Map<String, Integer> index = new HashMap<>();
    for (int i = 0; i < header.size(); i++) {
      index.putIfAbsent(columnKey(header.get(i)), i);
    }
    List<String> missing =
        columns(kind).stream()
            .filter(column -> column.label().endsWith("*"))
            .filter(column -> !index.containsKey(column.key()))
            .map(column -> column.label().replace("*", ""))
            .toList();
    if (!missing.isEmpty()) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "CRM_IMPORT_HEADER",
          "Başlık satırında şu sütunlar bulunamadı: " + String.join(", ", missing) + ".");
    }
    List<Line> lines =
        CsvRows.parse(content).stream()
            .filter(line -> line.cells().stream().anyMatch(cell -> !cell.isBlank()))
            .toList();
    if (lines.isEmpty()) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "CRM_IMPORT_EMPTY", "Dosyada başlıktan sonra satır yok.");
    }
    if (lines.size() > MAX_ROWS) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "CRM_IMPORT_TOO_LARGE",
          "Dosyada en çok " + MAX_ROWS + " satır olabilir.");
    }
    return new Table(kind, index, lines);
  }

  private void requireClean(String fileName, byte[] content) {
    String threat;
    try {
      threat = scanner.findThreat(new ByteArrayInputStream(content));
    } catch (IOException ex) {
      throw new BusinessException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "FILE_SCAN_UNAVAILABLE",
          "Dosya şu anda taranamıyor. Lütfen biraz sonra tekrar deneyin.");
    }
    if (threat != null) {
      audit.record(AuditEvent.FILE_REJECTED, fileName, threat);
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "FILE_INFECTED",
          "Dosyada zararlı içerik bulundu, yüklenmedi.");
    }
  }

  private static List<Column> columns(ImportKind kind) {
    return kind == ImportKind.CUSTOMERS ? CUSTOMER_COLUMNS : TARIFF_COLUMNS;
  }

  // --- Müşteri denetimi

  private List<CustomerPlan> checkCustomers(Table table, boolean updateExisting) {
    Map<String, Branch> branchesByCode = new HashMap<>();
    branches.findAll().forEach(b -> branchesByCode.put(b.getCode().toUpperCase(Locale.ROOT), b));
    Map<String, Company> companiesByKey = new HashMap<>();
    for (Company company : companies.findAll()) {
      for (String name :
          new String[] {company.getCode(), company.getShortName(), company.getTitle()}) {
        if (name != null && !name.isBlank()) {
          companiesByKey.putIfAbsent(columnKey(name), company);
        }
      }
    }
    Set<UUID> allowed = scope.allowedOrNull();
    Set<String> fileCodes = new HashSet<>();
    Set<String> fileTaxes = new HashSet<>();
    List<CustomerPlan> plans = new ArrayList<>();
    for (Line line : table.lines()) {
      Cells c = new Cells(line, table.index());
      String name = c.text("Unvan", 200, true);
      String code = c.text("Cari kodu", 50, false);
      String tax = taxNumber(c);
      String taxOffice = c.text("Vergi dairesi", 100, false);
      String address = c.text("Adres", 1000, false);
      String city = c.text("İl", 100, false);
      String district = c.text("İlçe", 100, false);
      String phone = c.text("Telefon", 30, false);
      String email = c.text("E-posta", 254, false);
      if (email != null && !EMAIL.matcher(email).matches()) {
        c.error("E-posta geçersiz: " + email + ".");
      }
      UUID companyId = company(c, companiesByKey);
      if (code != null && !fileCodes.add(columnKey(code))) {
        c.error("Cari kodu dosyada iki kez var: " + code + ".");
      }
      if (tax != null && !fileTaxes.add(tax)) {
        c.error("Vergi no dosyada iki kez var.");
      }
      Account existing = existingCustomer(c, code, tax);
      UUID branchId = branch(c, branchesByCode, allowed, existing == null && allowed != null);
      ImportAction action = ImportAction.CREATE;
      if (existing != null) {
        requireImportable(c, existing);
        action = updateExisting ? ImportAction.UPDATE : ImportAction.SKIPPED;
      }
      String key = code != null ? code : tax != null ? tax : name;
      String note =
          action == ImportAction.SKIPPED
              ? "Kayıtlı (" + existing.getCode() + "); güncelleme seçeneği kapalı, atlanır."
              : null;
      plans.add(
          new CustomerPlan(
              c.row(key, name, action, note),
              existing == null ? null : existing.getId(),
              new CustomerValues(
                  name, code, tax, taxOffice, address, city, district, phone, email, branchId,
                  companyId)));
    }
    return plans;
  }

  /** Vergi no: boşluk/noktalama atılır; 10 hane VKN ya da 11 hane TCKN, kontrol hanesi doğru. */
  private static String taxNumber(Cells c) {
    String raw = c.text("Vergi no", 30, false);
    if (raw == null) {
      return null;
    }
    String digits = TaxNumbers.digitsOnly(raw);
    if (digits == null || !TaxNumbers.isValid(TaxNumbers.typeOf(digits), digits)) {
      c.error("Vergi no geçersiz: " + raw + " (10 haneli VKN ya da 11 haneli T.C. kimlik no).");
      return null;
    }
    return digits;
  }

  /** Kod ile vergi no aynı karta işaret etmeli; ikisi farklı kartlarsa satır hatalıdır. */
  private Account existingCustomer(Cells c, String code, String tax) {
    Account byCode = code == null ? null : accounts.findByCode(code).orElse(null);
    Account byTax = tax == null ? null : byTaxNumber(tax);
    if (byCode != null && byTax != null && !byCode.getId().equals(byTax.getId())) {
      c.error(
          "Cari kodu " + byCode.getCode() + " ile vergi no " + byTax.getCode() + " carisine ait.");
      return null;
    }
    return byCode != null ? byCode : byTax;
  }

  private Account byTaxNumber(String tax) {
    if (TaxNumbers.typeOf(tax) == TaxIdType.TCKN) {
      return taxLookup
          .findFirstByTaxNumberHashOrderByCodeAsc(protector.taxIdentity(tax).hash())
          .orElse(null);
    }
    return taxLookup.findFirstByTaxNumberOrderByCodeAsc(tax).orElse(null);
  }

  /** Personel ve grup carisi müşteri kartı olarak güncellenmez; iş yeri kapsamı dışı da olmaz. */
  private void requireImportable(Cells c, Account existing) {
    if (existing.getType() == AccountType.EMPLOYEE
        || existing.getType() == AccountType.INTERCOMPANY
        || existing.getRepresentsCompanyId() != null) {
      c.error("Bu cari müşteri kartı olarak içe aktarılamaz: " + existing.getCode() + ".");
      return;
    }
    try {
      scope.requireVisible(existing.getBranchId());
    } catch (BusinessException ex) {
      c.error("Kayıtlı cari iş yeri kapsamınız dışında: " + existing.getCode() + ".");
    }
  }

  private UUID company(Cells c, Map<String, Company> companiesByKey) {
    String text = c.text("Şirket", 200, false);
    if (text == null) {
      return null;
    }
    Company company = companiesByKey.get(columnKey(text));
    if (company == null) {
      c.error("Şirket bulunamadı: " + text + ".");
      return null;
    }
    try {
      scope.requireCompanyVisible(company.getId());
    } catch (BusinessException ex) {
      c.error("Şirket kapsamınız dışında: " + text + ".");
      return null;
    }
    return company.getId();
  }

  /** İş yeri koduyla: var mı, kapsamda mı, aktif mi (şirketi dahil). */
  private UUID branch(
      Cells c, Map<String, Branch> branchesByCode, Set<UUID> allowed, boolean required) {
    String code = c.text("İş yeri kodu", 50, false);
    if (code == null) {
      if (required) {
        c.error("İş yeri kodu boş; yalnız kendi iş yerlerinize kayıt açabilirsiniz.");
      }
      return null;
    }
    Branch branch = branchesByCode.get(code.toUpperCase(Locale.ROOT));
    if (branch == null) {
      c.error("İş yeri bulunamadı: " + code + ".");
      return null;
    }
    if (allowed != null && !allowed.contains(branch.getId())) {
      c.error("İş yeri kapsamınız dışında: " + code + ".");
      return null;
    }
    try {
      scope.requireNew(branch.getId());
    } catch (BusinessException ex) {
      c.error(ex.getMessage());
      return null;
    }
    return branch.getId();
  }

  private void writeCustomer(CustomerPlan plan) {
    CustomerValues v = plan.values();
    if (plan.existingId() == null) {
      accountService.create(
          new SaveAccountRequest(
              v.code(),
              v.name(),
              AccountType.CUSTOMER,
              v.taxNumber(),
              v.branchId(),
              null,
              v.companyId(),
              null,
              null,
              null,
              v.taxOffice(),
              null,
              v.phone(),
              v.email(),
              null,
              null,
              null,
              null,
              v.address(),
              v.city(),
              v.district(),
              null,
              null,
              null,
              null,
              null));
      return;
    }
    Account a = accounts.findById(plan.existingId()).orElseThrow(AccountAccess::notFound);
    String existingTax = a.getTaxNumber() != null ? a.getTaxNumber() : a.getTaxNumberMasked();
    accountService.updateProfile(
        a.getId(),
        new AccountProfileRequest(
            a.getCode(),
            v.name(),
            a.getType(),
            a.getSubGroup(),
            v.taxNumber() != null ? v.taxNumber() : existingTax,
            v.branchId() != null ? v.branchId() : a.getBranchId(),
            v.companyId() != null ? v.companyId() : a.getCompanyId(),
            a.getDefaultCurrency(),
            keep(v.taxOffice(), a.getTaxOffice()),
            a.getCompanyType(),
            keep(v.phone(), a.getPhone()),
            keep(v.email(), a.getEmail()),
            a.getWebsite(),
            a.getContactName(),
            a.getContactTitle(),
            a.getContactMobile(),
            keep(v.address(), protector.decrypt(a.getAddressEnc())),
            keep(v.city(), a.getCity()),
            keep(v.district(), a.getDistrict()),
            a.getCountry(),
            a.getPostalCode(),
            a.getPaymentTerms(),
            a.getNotes(),
            null,
            null));
  }

  /** Dosyada boş bırakılan hücre kayıtlı değeri silmez. */
  private static String keep(String fromFile, String current) {
    return fromFile != null ? fromFile : current;
  }

  // --- Tarife denetimi

  private record TariffGroup(UUID accountId, String currency, LocalDate from, LocalDate to) {}

  private List<TariffPlan> checkTariffs(Table table, boolean updateExisting) {
    Map<String, Account> customers = new HashMap<>();
    Map<String, TariffGroup> fileGroups = new HashMap<>();
    Map<UUID, Map<String, TariffLine>> linesByTariff = new HashMap<>();
    Set<String> fileLines = new HashSet<>();
    List<TariffPlan> plans = new ArrayList<>();
    for (Line line : table.lines()) {
      Cells c = new Cells(line, table.index());
      String customerCode = c.text("Müşteri kodu", 50, true);
      Account account = customerCode == null ? null : customer(c, customers, customerCode);
      String origin = c.text("Çıkış", 100, true);
      String destination = c.text("Varış", 100, true);
      String vehicleType = c.text("Araç tipi", 50, false);
      PriceUnit unit = unit(c);
      BigDecimal price = c.money("Fiyat", true);
      BigDecimal minAmount = c.money("Asgari tutar", false);
      String currency = currency(c);
      LocalDate from = c.date("Geçerlilik başlangıç", true);
      LocalDate to = c.date("Geçerlilik bitiş", false);
      if (from != null && to != null && to.isBefore(from)) {
        c.error("Geçerlilik bitişi başlangıçtan önce olamaz.");
      }
      String tariffCode = tariffCode(c, customerCode, currency, from, to);
      String key = customerCode + " " + origin + "→" + destination;
      if (account == null || tariffCode == null || currency == null || from == null) {
        plans.add(new TariffPlan(c.row(key, customerCode, ImportAction.CREATE, null), null, null));
        continue;
      }
      TariffGroup group = new TariffGroup(account.getId(), currency, from, to);
      TariffGroup seen = fileGroups.putIfAbsent(tariffCode, group);
      if (seen != null && !seen.equals(group)) {
        c.error(
            "Tarife kodu dosyada farklı müşteri, para birimi ya da geçerlilikle kullanılmış: "
                + tariffCode
                + ".");
      }
      String lineKey =
          columnKey(tariffCode + "|" + origin + "|" + destination + "|" + vehicle(vehicleType));
      if (origin != null && destination != null && !fileLines.add(lineKey)) {
        c.error("Aynı tarifede aynı güzergâh ve araç tipi dosyada iki kez var.");
      }
      UUID existingLine = null;
      Tariff tariff = tariffs.findByCode(tariffCode).orElse(null);
      if (tariff != null) {
        if (!tariff.getAccountId().equals(account.getId())
            || !tariff.getCurrency().equals(currency)
            || !tariff.getValidFrom().equals(from)
            || !Objects.equals(tariff.getValidTo(), to)) {
          c.error(
              "Tarife kodu başka müşteri, para birimi ya da geçerlilikle kayıtlı: "
                  + tariffCode
                  + ".");
        } else if (origin != null && destination != null) {
          Map<String, TariffLine> existing =
              linesByTariff.computeIfAbsent(tariff.getId(), this::lineIndex);
          TariffLine found =
              existing.get(columnKey(origin + "|" + destination + "|" + vehicle(vehicleType)));
          existingLine = found == null ? null : found.getId();
        }
      }
      ImportAction action =
          existingLine == null
              ? ImportAction.CREATE
              : (updateExisting ? ImportAction.UPDATE : ImportAction.SKIPPED);
      String note =
          action == ImportAction.SKIPPED
              ? "Güzergâh bu tarifede kayıtlı; güncelleme seçeneği kapalı, atlanır."
              : null;
      plans.add(
          new TariffPlan(
              c.row(key, account.getName(), action, note),
              existingLine,
              new TariffValues(
                  account.getId(),
                  account.getName(),
                  tariffCode,
                  currency,
                  from,
                  to,
                  origin,
                  destination,
                  vehicleType,
                  unit,
                  price,
                  minAmount)));
    }
    return plans;
  }

  private Map<String, TariffLine> lineIndex(UUID tariffId) {
    Map<String, TariffLine> index = new HashMap<>();
    for (TariffLine line : tariffLines.findByTariffId(tariffId)) {
      if (line.getKind() == TariffLineKind.ROUTE) {
        index.putIfAbsent(
            columnKey(
                line.getOrigin()
                    + "|"
                    + line.getDestination()
                    + "|"
                    + vehicle(line.getVehicleType())),
            line);
      }
    }
    return index;
  }

  private static String vehicle(String vehicleType) {
    return vehicleType == null ? "" : vehicleType;
  }

  private Account customer(Cells c, Map<String, Account> cache, String code) {
    String key = columnKey(code);
    if (cache.containsKey(key)) {
      Account cached = cache.get(key);
      if (cached == null) {
        c.error("Müşteri bulunamadı ya da yetkiniz dışında: " + code + ".");
      }
      return cached;
    }
    Account account = null;
    try {
      Account found = accounts.findByCode(code).orElse(null);
      if (found != null) {
        access.writable(found.getId());
        account = found;
      }
    } catch (BusinessException ex) {
      account = null;
    }
    cache.put(key, account);
    if (account == null) {
      c.error("Müşteri bulunamadı ya da yetkiniz dışında: " + code + ".");
    }
    return account;
  }

  private static PriceUnit unit(Cells c) {
    String text = c.text("Birim", 20, false);
    if (text == null) {
      return PriceUnit.TRIP;
    }
    PriceUnit unit = UNITS.get(columnKey(text));
    if (unit == null) {
      c.error("Birim geçersiz: " + text + " (Sefer, Ton, Palet, Km).");
      return PriceUnit.TRIP;
    }
    return unit;
  }

  private static String currency(Cells c) {
    String text = c.text("Para birimi", 10, true);
    if (text == null) {
      return null;
    }
    String upper = text.toUpperCase(Locale.ROOT);
    String currency = "TL".equals(upper) || "TÜRK LİRASI".equalsIgnoreCase(text) ? "TRY" : upper;
    if (!CURRENCY.matcher(currency).matches()) {
      c.error("Para birimi geçersiz: " + text + " (TRY, USD, EUR gibi 3 harf).");
      return null;
    }
    return currency;
  }

  /** Dosyadaki "Tarife kodu" ya da müşteri + para birimi + geçerlilikten türetilen kod. */
  private static String tariffCode(
      Cells c, String customerCode, String currency, LocalDate from, LocalDate to) {
    String explicit = c.text("Tarife kodu", TARIFF_CODE_MAX, false);
    if (explicit != null) {
      return explicit;
    }
    if (customerCode == null || currency == null || from == null) {
      return null;
    }
    String code =
        "ICE-"
            + customerCode
            + "-"
            + currency
            + "-"
            + from.toString().replace("-", "")
            + (to == null ? "" : "-" + to.toString().replace("-", ""));
    if (code.length() > TARIFF_CODE_MAX) {
      c.error("Tarife kodu üretilemedi (50 karakteri aşıyor); \"Tarife kodu\" sütununu doldurun.");
      return null;
    }
    return code;
  }

  private void writeTariffLine(TariffPlan plan) {
    TariffValues v = plan.values();
    Tariff tariff =
        tariffs
            .findByCode(v.tariffCode())
            .orElseGet(
                () ->
                    tariffService.create(
                        new SaveTariffRequest(
                            v.tariffCode(),
                            limit(v.accountName() + " " + v.currency() + " tarifesi", 200),
                            v.currency(),
                            v.accountId(),
                            v.validFrom(),
                            v.validTo(),
                            true,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null)));
    if (plan.existingLineId() != null) {
      tariffLines
          .findById(plan.existingLineId())
          .orElseThrow(
              () ->
                  new BusinessException(
                      HttpStatus.NOT_FOUND, "TARIFF_LINE_NOT_FOUND", "Tarife satırı bulunamadı."))
          .reprice(v.unit(), v.price(), v.minAmount());
      return;
    }
    tariffService.addLine(
        tariff.getId(),
        new SaveTariffLineRequest(
            TariffLineKind.ROUTE,
            v.origin(),
            v.destination(),
            v.vehicleType(),
            v.unit(),
            v.price(),
            v.minAmount()));
  }

  private static String limit(String value, int max) {
    return value.length() <= max ? value : value.substring(0, max);
  }

  // --- Sonuç

  private static Result customerResult(
      List<CustomerPlan> plans, boolean applied, boolean updateExisting) {
    return result(
        ImportKind.CUSTOMERS,
        plans.stream().map(CustomerPlan::row).toList(),
        applied,
        updateExisting);
  }

  private static Result tariffResult(
      List<TariffPlan> plans, boolean applied, boolean updateExisting) {
    return result(
        ImportKind.TARIFFS, plans.stream().map(TariffPlan::row).toList(), applied, updateExisting);
  }

  private static Result result(
      ImportKind kind, List<ImportRow> rows, boolean applied, boolean updateExisting) {
    return new Result(
        kind,
        applied,
        updateExisting,
        count(rows, ImportAction.CREATE),
        count(rows, ImportAction.UPDATE),
        count(rows, ImportAction.SKIPPED),
        count(rows, ImportAction.ERROR),
        rows);
  }

  private static int count(List<ImportRow> rows, ImportAction action) {
    return (int) rows.stream().filter(row -> row.action() == action).count();
  }

  /** Başlık, sütun karşılaştırması: "Geçerlilik başlangıç*" → "GECERLILIK_BASLANGIC". */
  static String columnKey(String value) {
    return CsvRows.normalize(value.replace("*", "").replace(".", "").replaceAll("\\s+", " "));
  }

  /** Bir veri satırı; okuma hataları satıra toplanır, ilk hatada durulmaz. */
  private static final class Cells {
    private final Line line;
    private final Map<String, Integer> index;
    private final List<String> errors = new ArrayList<>();

    Cells(Line line, Map<String, Integer> index) {
      this.line = line;
      this.index = index;
    }

    void error(String message) {
      errors.add(message);
    }

    ImportRow row(String key, String name, ImportAction action, String note) {
      if (!errors.isEmpty()) {
        return new ImportRow(
            line.number(), key, name, ImportAction.ERROR, String.join(" ", errors));
      }
      return new ImportRow(line.number(), key, name, action, note);
    }

    private String raw(String label) {
      Integer i = index.get(columnKey(label));
      return i == null ? null : line.text(i);
    }

    String text(String label, int max, boolean required) {
      String text = raw(label);
      if (text == null) {
        if (required) {
          error(label + " boş.");
        }
        return null;
      }
      if (text.length() > max) {
        error(label + " en çok " + max + " karakter olabilir.");
        return null;
      }
      return text;
    }

    LocalDate date(String label, boolean required) {
      String text = raw(label);
      if (text == null) {
        if (required) {
          error(label + " boş.");
        }
        return null;
      }
      try {
        return CsvRows.date(text);
      } catch (RowException ex) {
        error(label + " okunamadı: " + text + " (gg.aa.yyyy).");
        return null;
      }
    }

    /** Tutar: 1.234,56 ya da 1234.56; "1.500" gibi belirsiz yazım reddedilir. */
    BigDecimal money(String label, boolean required) {
      String text = raw(label);
      if (text == null) {
        if (required) {
          error(label + " boş.");
        }
        return null;
      }
      if (CsvRows.ambiguousThousands(text)) {
        error(label + " belirsiz: " + text + " (1500 ya da 1.500,00 yazın).");
        return null;
      }
      BigDecimal number;
      try {
        number = CsvRows.amount(text, label);
      } catch (RowException ex) {
        error(label + " okunamadı: " + text + ".");
        return null;
      }
      if (number.signum() < 0) {
        error(label + " eksi olamaz.");
        return null;
      }
      if (number.stripTrailingZeros().scale() > 4) {
        error(label + " en çok 4 ondalık olabilir.");
        return null;
      }
      if (number.compareTo(MAX_AMOUNT) > 0) {
        error(label + " çok büyük.");
        return null;
      }
      return number;
    }
  }
}
