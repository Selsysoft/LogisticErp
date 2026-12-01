package org.ece.blackrose.fleet.fuel;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.ece.blackrose.finance.service.AccountAccess;
import org.ece.blackrose.finance.service.CompanyIdentityRule;
import org.ece.blackrose.finance.service.LedgerDescriptions;
import org.ece.blackrose.finance.service.LedgerService;
import org.ece.blackrose.finance.service.LedgerService.Posting;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.domain.VehicleExpense;
import org.ece.blackrose.fleet.fuel.FuelDtos.FuelStatementLinePreviewResponse;
import org.ece.blackrose.fleet.fuel.FuelDtos.FuelStatementLineRequest;
import org.ece.blackrose.fleet.fuel.FuelDtos.FuelStatementPreviewResponse;
import org.ece.blackrose.fleet.fuel.FuelDtos.FuelStatementResponse;
import org.ece.blackrose.fleet.fuel.FuelDtos.FuelStatementSummaryResponse;
import org.ece.blackrose.fleet.fuel.FuelDtos.SaveFuelStatementRequest;
import org.ece.blackrose.fleet.fuel.FuelRepositories.FuelStatementRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.service.ExpenseReceiptGuard;
import org.ece.blackrose.fleet.service.ExpenseReceiptGuard.FuelLineKey;
import org.ece.blackrose.fleet.service.FleetRegistryService;
import org.ece.blackrose.fleet.service.VehicleExpenseService;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Yakıt ekstresi (P7-B1, 7.23): satırlar plakadan araca bağlanır ve her satır araç gideri olur;
 * istasyon carisine dönem sonu tarihiyle TEK toplam borç ({@code FUEL_STATEMENT}/id) yazılır. Bir
 * satır hatalıysa (araç bulunamadı ya da kapsam dışı, dönem dışı tarih) ekstrenin tamamı 422 {@code
 * FUEL_STATEMENT_INVALID}; daha önce ya da aynı ekstrede girilmiş satır/fiş varsa 409 {@code
 * FUEL_STATEMENT_DUPLICATE_LINE}. Önizleme aynı denetimi yazmadan döner.
 */
@Service
public class FuelStatementService {

  static final String SOURCE = "FUEL_STATEMENT";
  private static final String LOCAL_CURRENCY = "TRY";

  private final FuelStationService stations;
  private final FuelStatementRepository statements;
  private final VehicleRepository vehicles;
  private final VehicleExpenseService expenses;
  private final ExpenseReceiptGuard receipts;
  private final LedgerService ledger;
  private final BranchScopeService scope;
  private final CompanyResolver companies;
  private final AccountAccess access;
  private final CompanyIdentityRule identityRule;

  @SuppressWarnings("java:S107")
  public FuelStatementService(
      FuelStationService stations,
      FuelStatementRepository statements,
      VehicleRepository vehicles,
      VehicleExpenseService expenses,
      ExpenseReceiptGuard receipts,
      LedgerService ledger,
      BranchScopeService scope,
      CompanyResolver companies,
      AccountAccess access,
      CompanyIdentityRule identityRule) {
    this.access = access;
    this.identityRule = identityRule;
    this.stations = stations;
    this.statements = statements;
    this.vehicles = vehicles;
    this.expenses = expenses;
    this.receipts = receipts;
    this.ledger = ledger;
    this.scope = scope;
    this.companies = companies;
  }

  /** Denetlenmiş satır. */
  private record Checked(
      int lineNo,
      FuelStatementLineRequest line,
      Vehicle vehicle,
      String error,
      boolean duplicate,
      List<String> warnings) {}

  /** Ekstre bağlamı: istasyon, şirket ve para birimi. */
  private record Context(FuelStation station, UUID companyId, String currency) {}

  @Transactional(readOnly = true)
  public FuelStatementPreviewResponse preview(SaveFuelStatementRequest request) {
    Context context = context(request, false);
    List<Checked> checked = check(request, context);
    List<FuelStatementLinePreviewResponse> lines =
        checked.stream()
            .map(
                c ->
                    new FuelStatementLinePreviewResponse(
                        c.lineNo(),
                        c.line().plate(),
                        c.vehicle() == null ? null : c.vehicle().getId(),
                        c.line().date(),
                        c.line().liters(),
                        c.line().amount(),
                        c.error(),
                        c.duplicate(),
                        c.warnings()))
            .toList();
    boolean valid = checked.stream().allMatch(c -> c.error() == null && !c.duplicate());
    return new FuelStatementPreviewResponse(
        valid, totalAmount(request), context.currency(), totalLiters(request), lines);
  }

  @Transactional
  public FuelStatementResponse create(SaveFuelStatementRequest request) {
    Context context = context(request, true);
    List<Checked> checked = check(request, context);
    List<String> errors =
        checked.stream()
            .filter(c -> c.error() != null)
            .map(c -> "line=" + c.lineNo() + ": " + c.error())
            .toList();
    if (!errors.isEmpty()) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "FUEL_STATEMENT_INVALID",
          "Ekstrede kaydedilemeyen satırlar var; önizlemede düzeltin.",
          errors);
    }
    List<String> duplicates =
        checked.stream()
            .filter(Checked::duplicate)
            .map(c -> "line=" + c.lineNo() + ": " + c.line().plate())
            .toList();
    if (!duplicates.isEmpty()) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "FUEL_STATEMENT_DUPLICATE_LINE",
          "Ekstrede daha önce girilmiş satır ya da fiş var.",
          duplicates);
    }
    FuelStation station = context.station();
    Money total = new Money(totalAmount(request), context.currency());
    FuelStatement statement =
        statements.save(
            new FuelStatement(
                station.getId(),
                station.getAccountId(),
                request.branchId(),
                context.companyId(),
                request.periodFrom(),
                request.periodTo(),
                total,
                totalLiters(request),
                checked.size(),
                blankToNull(request.description())));
    UUID[] expenseIds = new UUID[checked.size()];
    List<String> warnings = new ArrayList<>();
    // Araçlar kimlik sırasıyla kilitlenir (eşzamanlı iki ekstrede kilitlenme olmaz); aynı aracın
    // satırları girdi sırasını korur (km geçmişi).
    List<Checked> ordered =
        checked.stream().sorted(Comparator.comparing((Checked c) -> c.vehicle().getId())).toList();
    for (Checked c : ordered) {
      FuelStatementLineRequest line = c.line();
      VehicleExpense expense =
          expenses.recordStatementLine(
              c.vehicle().getId(),
              request.branchId(),
              context.companyId(),
              station.getId(),
              station.getName(),
              station.getAccountId(),
              statement.getId(),
              new VehicleExpense.FuelLine(
                  line.date(),
                  line.odometerKm(),
                  line.liters(),
                  new Money(line.amount(), context.currency()),
                  blankToNull(line.receiptNo()),
                  Boolean.TRUE.equals(line.partialFill()),
                  "Yakıt ekstresi " + request.periodFrom() + " – " + request.periodTo()));
      expenseIds[c.lineNo() - 1] = expense.getId();
      expense.getWarnings().forEach(w -> warnings.add("Satır " + c.lineNo() + ": " + w));
    }
    ledger.post(
        new Posting(
            station.getAccountId(),
            request.branchId(),
            Direction.CREDIT,
            total,
            request.periodTo(),
            LedgerDescriptions.fit(
                "Yakıt ekstresi · "
                    + station.getName()
                    + " · "
                    + request.periodFrom()
                    + " – "
                    + request.periodTo()
                    + " · "
                    + checked.size()
                    + " satır"),
            SOURCE,
            statement.getId(),
            null));
    return new FuelStatementResponse(
        statement.getId(),
        station.getId(),
        station.getAccountId(),
        request.branchId(),
        request.periodFrom(),
        request.periodTo(),
        total.amount(),
        total.currency(),
        statement.getTotalLiters(),
        checked.size(),
        List.of(expenseIds),
        warnings);
  }

  /** İş yeri kapsamındaki etkin ekstreler; istasyon verilirse yalnız onunkiler. */
  @Transactional(readOnly = true)
  public Page<FuelStatementSummaryResponse> list(UUID stationId, Pageable pageable) {
    BranchFilter filter = scope.filter(null, List.of());
    Page<FuelStatement> page =
        statements.search(
            stationId == null,
            stationId == null ? BranchFilter.NONE : stationId,
            filter.allBranches(),
            filter.branchIds(),
            pageable);
    Map<UUID, String> names = new HashMap<>();
    page.forEach(
        s -> names.computeIfAbsent(s.getStationId(), id -> stations.require(id).getName()));
    return page.map(
        s ->
            new FuelStatementSummaryResponse(
                s.getId(),
                s.getStationId(),
                names.get(s.getStationId()),
                s.getBranchId(),
                s.getPeriodFrom(),
                s.getPeriodTo(),
                FinancialMask.value(s.getTotal().amount()),
                s.getTotal().currency(),
                s.getTotalLiters(),
                s.getLineCount(),
                s.getDescription()));
  }

  /**
   * Ekstre iptali: satır giderleri (payları ve km kayıtlarıyla) düşer, istasyon carisindeki toplam
   * ters kayıtla kapanır, ekstre silinmiş sayılır. Satırlardan biri korunuyorsa (ör. faturaya
   * yansıtılmış) hiçbir şey yazılmaz.
   */
  @Transactional
  public void reverse(UUID id, LocalDate date) {
    FuelStatement statement =
        statements
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "FUEL_STATEMENT_NOT_FOUND",
                        "Yakıt ekstresi bulunamadı."));
    scope.requireVisible(statement.getBranchId());
    expenses.reverseStatementLines(id, date);
    ledger.reverseSource(SOURCE, id, date, "Yakıt ekstresi iptali");
    statement.markDeleted();
    statements.flush();
  }

  /**
   * İstasyon carisi kullanıcı girişli yol kurallarıyla okunur (R-SEC YÜKSEK-1): pasif 422, izinsize
   * personel carisi 404, kart–şirket kuralı 422 {@code COMPANY_MISMATCH}. Kayıtta kart {@code FOR
   * SHARE} kilitlenir; önizleme salt okunur işlemde kilitsiz okur.
   */
  private Context context(SaveFuelStatementRequest request, boolean lock) {
    scope.requireVisible(request.branchId());
    if (request.periodFrom().isAfter(request.periodTo())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "PERIOD_INVALID",
          "Dönem başlangıcı bitişinden sonra olamaz.");
    }
    FuelStation station = stations.require(request.stationId());
    if (!station.isActive()) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY, "FUEL_STATION_INACTIVE", "Yakıt istasyonu pasif.");
    }
    if (station.getAccountId() == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "FUEL_STATION_ACCOUNT_MISSING",
          "İstasyonun bağlı carisi yok; istasyon kartında cari seçin.");
    }
    UUID companyId = companies.companyOf(request.branchId());
    Account account =
        lock ? access.usableLocked(station.getAccountId()) : access.usable(station.getAccountId());
    identityRule.require(account, companyId);
    String currency = request.currency() == null ? LOCAL_CURRENCY : request.currency();
    return new Context(station, companyId, currency);
  }

  /**
   * Satırları denetler: plaka araca (kapsam dışı araç "bulunamadı"), tarih döneme, satır/fiş daha
   * önce ya da aynı ekstrede girilmemiş olmalı; depo kapasitesi aşımı uyarıdır.
   */
  private List<Checked> check(SaveFuelStatementRequest request, Context context) {
    Set<UUID> allowed = scope.allowedOrNull();
    Set<String> seenLines = new HashSet<>();
    Set<String> seenReceipts = new HashSet<>();
    List<Checked> checked = new ArrayList<>();
    // Plakalar satır başına sorgu yerine tek sorguyla çözülür.
    Map<String, Vehicle> byPlate = new HashMap<>();
    vehicles
        .findByPlateIn(
            request.lines().stream()
                .map(l -> FleetRegistryService.normalizePlate(l.plate()))
                .collect(Collectors.toSet()))
        .forEach(v -> byPlate.put(v.getPlate(), v));
    int lineNo = 0;
    for (FuelStatementLineRequest line : request.lines()) {
      lineNo++;
      String plate = FleetRegistryService.normalizePlate(line.plate());
      Optional<Vehicle> vehicle =
          Optional.ofNullable(byPlate.get(plate))
              .filter(
                  v ->
                      allowed == null
                          || v.getBranchId() == null
                          || allowed.contains(v.getBranchId()));
      List<String> warnings = new ArrayList<>();
      String error = null;
      boolean duplicate = false;
      if (vehicle.isEmpty()) {
        error = plate + " plakalı araç bulunamadı.";
      } else if (line.date().isBefore(request.periodFrom())
          || line.date().isAfter(request.periodTo())) {
        error = "Tarih (" + line.date() + ") ekstre dönemi dışında.";
      } else {
        Vehicle v = vehicle.get();
        String receipt = blankToNull(line.receiptNo());
        FuelLineKey key =
            new FuelLineKey(
                context.companyId(),
                context.station().getId(),
                context.station().getAccountId(),
                v.getId(),
                line.date(),
                line.liters(),
                line.amount(),
                receipt);
        duplicate =
            !seenLines.add(
                    v.getId()
                        + "|"
                        + line.date()
                        + "|"
                        + line.liters().stripTrailingZeros().toPlainString()
                        + "|"
                        + line.amount().stripTrailingZeros().toPlainString())
                || (receipt != null && !seenReceipts.add(receipt.toLowerCase(Locale.ROOT)))
                || receipts.fuelLineExists(key);
        VehicleExpenseService.tankWarning(v, line.liters()).ifPresent(warnings::add);
        if (line.odometerKm() == null) {
          warnings.add("Km girilmedi; dolum tüketim ve yakıt paylaştırma hesabına girmez.");
        }
        if (!duplicate && receipts.possibleSingleFuelDuplicate(key)) {
          warnings.add(
              "Aynı gün bu araca istasyondan tekil yakıt girişi var; olası mükerrer, kontrol"
                  + " edin.");
        }
      }
      checked.add(
          new Checked(lineNo, line, vehicle.orElse(null), error, duplicate, List.copyOf(warnings)));
    }
    return checked;
  }

  private static BigDecimal totalAmount(SaveFuelStatementRequest request) {
    return request.lines().stream()
        .map(FuelStatementLineRequest::amount)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  private static BigDecimal totalLiters(SaveFuelStatementRequest request) {
    return request.lines().stream()
        .map(FuelStatementLineRequest::liters)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
