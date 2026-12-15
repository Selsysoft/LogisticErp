package org.ece.blackrose.fleet.service;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.common.ListFilters;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.RebillOwner;
import org.ece.blackrose.costshare.domain.CostShareTypes.SourceType;
import org.ece.blackrose.costshare.service.CostShareService;
import org.ece.blackrose.finance.domain.ExpenseItem;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementMethod;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementType;
import org.ece.blackrose.finance.domain.FundAccount;
import org.ece.blackrose.finance.domain.Settlement;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.ExpenseItemRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.FundAccountRepository;
import org.ece.blackrose.finance.service.AccountAccess;
import org.ece.blackrose.finance.service.CompanyIdentityRule;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.finance.service.LedgerDescriptions;
import org.ece.blackrose.finance.service.LedgerService;
import org.ece.blackrose.finance.service.LedgerService.Posting;
import org.ece.blackrose.finance.service.SettlementService;
import org.ece.blackrose.finance.web.FinanceDtos.SettlementRequest;
import org.ece.blackrose.fleet.asset.FleetAssetService;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpenseKind;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpensePayer;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.domain.VehicleExpense;
import org.ece.blackrose.fleet.fuel.FuelStation;
import org.ece.blackrose.fleet.fuel.FuelStationService;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleExpenseRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.web.FleetDtos.SaveVehicleExpenseRequest;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Araç giderini finansa tek işlemde yazar. Tedarikçi seçildiyse carisine ALACAK (borcumuz), hesap
 * seçildiyse banka/kasadan doğrudan ödeme oluşur. Finans kaydı başarısızsa gider de oluşmaz.
 */
@Service
public class VehicleExpenseService {

  private static final String SOURCE_VEHICLE_EXPENSE = "VEHICLE_EXPENSE";

  private final VehicleExpenseRepository expenses;
  private final VehicleRepository vehicles;
  private final ExpenseItemRepository expenseItems;
  private final FundAccountRepository funds;
  private final LedgerService ledger;
  private final SettlementService settlements;
  private final ExchangeRateService rates;
  private final CompanyResolver companies;
  private final BranchScopeService scope;
  private final AccountRepository accounts;
  private final List<VehicleExpenseReverseGuard> reverseGuards;
  private final DriverRepository drivers;
  private final ExpenseReceiptGuard receipts;
  private final VehicleExpenseTripLink tripLink;
  private final CostShareService costShares;
  private final OdometerService odometer;
  private final FuelStationService fuelStations;
  private final AccountAccess access;
  private final CompanyIdentityRule identityRule;
  private final FleetAssetService fleetAssets;

  @SuppressWarnings("java:S107")
  public VehicleExpenseService(
      VehicleExpenseRepository expenses,
      VehicleRepository vehicles,
      ExpenseItemRepository expenseItems,
      FundAccountRepository funds,
      LedgerService ledger,
      SettlementService settlements,
      ExchangeRateService rates,
      CompanyResolver companies,
      BranchScopeService scope,
      AccountRepository accounts,
      List<VehicleExpenseReverseGuard> reverseGuards,
      DriverRepository drivers,
      ExpenseReceiptGuard receipts,
      VehicleExpenseTripLink tripLink,
      CostShareService costShares,
      OdometerService odometer,
      FuelStationService fuelStations,
      AccountAccess access,
      CompanyIdentityRule identityRule,
      FleetAssetService fleetAssets) {
    this.access = access;
    this.identityRule = identityRule;
    this.fleetAssets = fleetAssets;
    this.odometer = odometer;
    this.fuelStations = fuelStations;
    this.costShares = costShares;
    this.reverseGuards = reverseGuards;
    this.drivers = drivers;
    this.receipts = receipts;
    this.tripLink = tripLink;
    this.accounts = accounts;
    this.scope = scope;
    this.companies = companies;
    this.expenses = expenses;
    this.vehicles = vehicles;
    this.expenseItems = expenseItems;
    this.funds = funds;
    this.ledger = ledger;
    this.settlements = settlements;
    this.rates = rates;
  }

  @Transactional(readOnly = true)
  /**
   * Masraf listesi süzgeci (Paket 4 düzeltmesi). Boş liste/tarih/arama süzmez; istenen iş yerleri
   * kullanıcının kapsamında olmalıdır (aksi halde 403), verilmezse kapsamdaki tüm iş yerleri.
   */
  @Schema(name = "VehicleExpenseServiceListQuery")
  public record ListQuery(
      List<UUID> vehicleIds,
      List<ExpenseKind> kinds,
      List<UUID> branchIds,
      LocalDate from,
      LocalDate to,
      String search) {}

  public Page<VehicleExpense> list(ListQuery query, Pageable pageable) {
    return expenses.search(
        query.vehicleIds(),
        query.kinds(),
        scope.filter(null, query.branchIds()),
        query.from(),
        query.to(),
        ListFilters.likeTerm(query.search()),
        pageable);
  }

  /**
   * Masrafı kaydeder ve ödeyene göre finansa yazar (P4b-B3): SUPPLIER → tedarikçi carisine ALACAK,
   * FUND → banka/kasadan ödeme, DRIVER → sürücü carisine ALACAK (kaynak {@code VEHICLE_EXPENSE}/id,
   * kasa hareketi yok). Sefer verilirse aynı işlemde sefer giderine bağlanır. Herhangi bir adım
   * başarısızsa hiçbir şey yazılmaz.
   *
   * <p>P7-B1: UTTS yalnız yakıt tüketim kaydıdır (cari/kasa yok). İstasyon kartı verilirse
   * veresiyede tedarikçi boşsa istasyon carisine yazılır. Km, km geçmişine {@code EXPENSE}
   * kaynağıyla düşer; geriye giden km ve depo kapasitesini aşan litre engellemez, yanıtın {@code
   * warnings} alanında döner.
   */
  @Transactional
  public VehicleExpense create(UUID vehicleId, SaveVehicleExpenseRequest request) {
    Vehicle vehicle =
        vehicles
            .findForUpdate(vehicleId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "VEHICLE_NOT_FOUND", "Araç bulunamadı."));
    scope.requireVisible(vehicle.getBranchId());
    scope.requireVisible(request.branchId());
    FuelStation station =
        request.fuelStationId() == null ? null : fuelStations.require(request.fuelStationId());
    ExpensePayer payer = payer(request, station == null ? null : station.getAccountId());
    validate(request);
    validateRebill(request);
    UUID companyId = companies.companyOf(request.branchId());
    if (payer == ExpensePayer.SUPPLIER) {
      // Kullanıcı girişli cari (R-SEC YÜKSEK-1): tedarikçi ya da istasyon carisi pasif olamaz,
      // izinsize personel carisi 404, kart–şirket kuralı (SEC-12.1-04).
      UUID supplierId =
          request.supplierAccountId() != null
              ? request.supplierAccountId()
              : station.getAccountId();
      identityRule.require(access.usableLocked(supplierId), companyId);
    }
    Driver driver = request.driverId() == null ? null : driver(request.driverId(), companyId);
    if (payer == ExpensePayer.DRIVER && driver.getAccountId() == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "DRIVER_ACCOUNT_MISSING",
          "Sürücünün carisi yok; sürücü kartını kaydedip yeniden deneyin.");
    }
    var conversion = rates.convert(request.money(), request.date(), request.exchangeRate());
    // Gider, fonuyla birlikte kaydedildiği için şirket uyumu kayıttan önce denetlenir (aksi halde
    // vehicle_expense_fund_company_fk genel bir çakışma hatası verirdi).
    if (request.fundAccountId() != null) {
      funds
          .findById(request.fundAccountId())
          .filter(fund -> !fund.getCompanyId().equals(companyId))
          .ifPresent(
              fund -> {
                throw new BusinessException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "COMPANY_MISMATCH",
                    "Kasa/banka hesabı seçilen iş yerinin şirketine ait değil.");
              });
    }
    VehicleExpense created =
        new VehicleExpense(vehicleId, request, payer, conversion.tlAmount(), companyId);
    if (station != null) {
      created.useStation(
          station.getId(), station.getAccountId(), station.getName(), station.getCountry());
    }
    receipts.requireUnique(
        companyId,
        request.receiptNo(),
        request.date(),
        ExpenseReceiptGuard.party(created.getSupplierAccountId(), created.getStation()),
        request.allowDuplicate());
    // Giriş anındaki kur ve kaynağı saklanır; cari kaydı da bu kurla yazılır (P5-B2).
    created.fixRate(conversion.rate(), conversion.origin());
    VehicleExpense expense = expenses.save(created);
    String description = describe(vehicle, request);
    switch (payer) {
      case SUPPLIER -> post(expense.getSupplierAccountId(), expense, request, description);
      case DRIVER ->
          post(
              driver.getAccountId(),
              expense,
              request,
              LedgerDescriptions.fit(description + " · sürücü ödedi: " + driver.getFullName()));
      case FUND ->
          expense.linkSettlement(payDirectly(expense.getId(), request, description).getId());
      case UTTS -> {
        // Yalnız tüketim kaydı: cari ve kasa hareketi yok.
      }
    }
    tankWarning(vehicle, request.kind() == ExpenseKind.FUEL ? request.liters() : null)
        .ifPresent(expense::warn);
    odometer
        .recordExpense(vehicle, expense.getId(), request.date(), request.odometerKm())
        .ifPresent(expense::warn);
    // Müşteriye yansıtılacak masraf (1.40): tamamı müşteri payı (P4b-B4); sefere bağlanınca sefer
    // gideri payları masraftan devralır.
    if (request.rebill() == RebillOwner.CUSTOMER) {
      costShares.syncOwner(
          SourceType.VEHICLE_EXPENSE,
          expense.getId(),
          RebillOwner.CUSTOMER,
          request.rebillAccountId());
    }
    if (request.shipmentId() != null) {
      expense.linkedTo(tripLink.link(request.shipmentId(), request.legId(), expense));
    }
    if (shouldAssignAsAsset(request)) {
      String assetName =
          request.assetName() != null && !request.assetName().isBlank()
              ? request.assetName()
              : request.description();
      if (assetName != null && !assetName.isBlank()) {
        var previous = fleetAssets.vehicleAssetHistory(vehicleId, assetName);
        if (!previous.isEmpty()) {
          var latest = previous.get(0);
          String assignee =
              latest.driverName() != null ? " · Zimmetli: " + latest.driverName() : "";
          expense.warn(
              "Bu araca daha önce \""
                  + assetName.trim()
                  + "\" verilmiş ("
                  + latest.assignedOn()
                  + assignee
                  + ").");
        }
      }
      String assetNote = "Araç gideri · " + vehicle.getPlate();
      var link =
          fleetAssets.createAndAssignForExpense(
              companyId,
              request.branchId(),
              vehicleId,
              request.driverId(),
              request.date(),
              request.money(),
              assetName,
              request.assetCategory(),
              request.assetSerialNo(),
              request.assetQuantity(),
              request.assetEndDate(),
              assetNote);
      expense.linkAsset(link.assetId(), link.assignmentId());
    }
    return expense;
  }

  private static boolean shouldAssignAsAsset(SaveVehicleExpenseRequest request) {
    if (request.assignAsAsset() != null) {
      return request.assignAsAsset();
    }
    return request.kind() == ExpenseKind.EQUIPMENT;
  }

  private void post(
      UUID accountId,
      VehicleExpense expense,
      SaveVehicleExpenseRequest request,
      String description) {
    ledger.post(
        new Posting(
            accountId,
            request.branchId(),
            Direction.CREDIT,
            request.money(),
            request.date(),
            description,
            SOURCE_VEHICLE_EXPENSE,
            expense.getId(),
            expense.getExchangeRate()));
  }

  /**
   * Ekstre satırı (P7-B1): araç kilitlenir, gider istasyon carisine borçlu yakıt gideri olarak
   * yazılır; cari hareketi ekstre toplamındadır. Km geçmişi ve uyarılar tekil girişle aynıdır.
   */
  @Transactional
  @SuppressWarnings("java:S107")
  public VehicleExpense recordStatementLine(
      UUID vehicleId,
      UUID branchId,
      UUID companyId,
      UUID stationId,
      String stationName,
      UUID accountId,
      UUID statementId,
      VehicleExpense.FuelLine line) {
    Vehicle vehicle =
        vehicles
            .findForUpdate(vehicleId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "VEHICLE_NOT_FOUND", "Araç bulunamadı."));
    var conversion = rates.convert(line.money(), line.date(), null);
    VehicleExpense created =
        VehicleExpense.fuelStatementLine(
            vehicleId,
            branchId,
            companyId,
            line,
            conversion.tlAmount(),
            stationId,
            stationName,
            accountId,
            statementId);
    created.fixRate(conversion.rate(), conversion.origin());
    VehicleExpense expense = expenses.save(created);
    tankWarning(vehicle, line.liters()).ifPresent(expense::warn);
    odometer
        .recordExpense(vehicle, expense.getId(), line.date(), line.odometerKm())
        .ifPresent(expense::warn);
    return expense;
  }

  /** Depo kapasitesini aşan litre uyarısı (P7-B1); engellemez. */
  public static Optional<String> tankWarning(Vehicle vehicle, BigDecimal liters) {
    BigDecimal capacity = vehicle.getTankCapacityLiters();
    if (capacity == null || liters == null || liters.compareTo(capacity) <= 0) {
      return Optional.empty();
    }
    return Optional.of(
        "Litre ("
            + liters.stripTrailingZeros().toPlainString()
            + ") aracın depo kapasitesini ("
            + capacity.stripTrailingZeros().toPlainString()
            + " L) aşıyor.");
  }

  /**
   * Ödeyen: verilmişse yalnız onun alanı dolu olmalı; verilmemişse (eski istemci) tedarikçi ya da
   * kasa alanından, ikisi de boşsa istasyon carisinden (veresiye) türetilir. Veresiyede tedarikçi
   * boşsa istasyon carisi kullanılır.
   */
  private static ExpensePayer payer(SaveVehicleExpenseRequest request, UUID stationAccountId) {
    boolean supplier = request.supplierAccountId() != null;
    boolean fund = request.fundAccountId() != null;
    ExpensePayer payer = request.paidBy();
    if (payer == null) {
      if (!supplier && !fund && stationAccountId != null) {
        return ExpensePayer.SUPPLIER;
      }
      if (supplier == fund) {
        throw targetRequired();
      }
      return supplier ? ExpensePayer.SUPPLIER : ExpensePayer.FUND;
    }
    boolean valid =
        switch (payer) {
          case SUPPLIER -> (supplier || stationAccountId != null) && !fund;
          case FUND -> fund && !supplier;
          case DRIVER, UTTS -> !supplier && !fund;
        };
    if (!valid) {
      throw targetRequired();
    }
    if (payer == ExpensePayer.UTTS && request.kind() != ExpenseKind.FUEL) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "UTTS_FUEL_ONLY",
          "UTTS ile yalnız yakıt kaydı girilir (cari ve kasa hareketi yazılmaz).");
    }
    if (payer == ExpensePayer.DRIVER && request.driverId() == null) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "EXPENSE_DRIVER_REQUIRED",
          "Sürücünün ödediği masrafta sürücü seçilmelidir.");
    }
    return payer;
  }

  private static BusinessException targetRequired() {
    return new BusinessException(
        HttpStatus.BAD_REQUEST,
        "EXPENSE_TARGET_REQUIRED",
        "Tedarikçi, banka/kasa hesabı veya sürücüden yalnız biri seçilmelidir.");
  }

  /** Sürücü görünür olmalı; iş yeri başka şirketteyse 422 {@code DRIVER_COMPANY_MISMATCH}. */
  private Driver driver(UUID driverId, UUID companyId) {
    Driver driver =
        drivers
            .findById(driverId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Sürücü bulunamadı."));
    scope.requireVisible(driver.getBranchId());
    if (driver.getBranchId() != null
        && !companies.companyOf(driver.getBranchId()).equals(companyId)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "DRIVER_COMPANY_MISMATCH",
          "Sürücü masrafın şirketinde çalışmıyor.");
    }
    return driver;
  }

  /** Gideri silmek yerine finans kaydını ters çevirir ve gideri raporlardan çıkarır. */
  @Transactional
  public void reverse(UUID id, LocalDate date) {
    VehicleExpense expense =
        expenses
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "EXPENSE_NOT_FOUND", "Gider bulunamadı."));
    scope.requireVisible(expense.getBranchId());
    if (expense.getFuelStatementId() != null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "FUEL_STATEMENT_LINE",
          "Yakıt ekstresi satırı tek başına ters çevrilemez; istasyon carisinde ekstre toplamı"
              + " vardır.");
    }
    reverseGuards.forEach(guard -> guard.ensureReversible(id));
    // Payların cari etkileri (sürücü borcu, yansıtma faturası) de ters kayıtla kapanır.
    costShares.reverseAllFor(SourceType.VEHICLE_EXPENSE, id, date);
    String description = "Araç gideri iptali";
    if (expense.getSettlementId() != null) {
      settlements.reverseManaged(expense.getSettlementId(), date, description);
    } else {
      ledger.reverseSource(SOURCE_VEHICLE_EXPENSE, id, date, description);
    }
    expense.markDeleted();
    expenses.flush();
    if (expense.getFleetAssetAssignmentId() != null || expense.getFleetAssetId() != null) {
      fleetAssets.closeFromReversedExpense(
          expense.getFleetAssetAssignmentId(), expense.getFleetAssetId(), date);
    }
    // Km geçmişindeki gider kaydı da düşer (P7-B1).
    odometer.dropExpense(expense.getVehicleId(), id);
  }

  /**
   * Yakıt ekstresi iptalinin satır tarafı: her satırın korumaları (yansıtma, poliçe…) denetlenir,
   * payları ters kayıtla kapanır, gider silinmiş sayılır ve km geçmişinden düşer. İstasyon
   * carisindeki toplam {@code FUEL_STATEMENT} kaydını çağıran ters çevirir.
   */
  @Transactional
  public void reverseStatementLines(UUID statementId, LocalDate date) {
    List<VehicleExpense> lines = expenses.findByFuelStatementId(statementId);
    lines.forEach(line -> reverseGuards.forEach(guard -> guard.ensureReversible(line.getId())));
    for (VehicleExpense line : lines) {
      costShares.reverseAllFor(SourceType.VEHICLE_EXPENSE, line.getId(), date);
      line.markDeleted();
    }
    expenses.flush();
    lines.forEach(line -> odometer.dropExpense(line.getVehicleId(), line.getId()));
  }

  private Settlement payDirectly(
      UUID expenseId, SaveVehicleExpenseRequest request, String description) {
    FundAccount fund =
        funds
            .findById(request.fundAccountId())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "FUND_NOT_FOUND", "Banka/kasa hesabı bulunamadı."));
    SettlementMethod method = SettlementMethod.valueOf(fund.getKind().name());
    return settlements.create(
        SettlementType.PAYMENT,
        new SettlementRequest(
            method,
            null,
            request.branchId(),
            fund.getId(),
            expenseItemId(request.kind()),
            null,
            null,
            request.money(),
            request.date(),
            description,
            request.exchangeRate()),
        SOURCE_VEHICLE_EXPENSE + ":" + expenseId,
        null);
  }

  /** Doğrudan ödeme gider kalemi ister; tanım silinmişse açık hata verilir. */
  private UUID expenseItemId(ExpenseKind kind) {
    String code =
        switch (kind) {
          case FUEL -> "FUEL";
          case TIRE -> "TIRE";
          case MAINTENANCE, REPAIR -> "REPAIR";
          case SPARE_PART -> "SPARE_PART";
          case TOLL -> "TOLL";
          case FINE -> "FINE";
          case WASH -> "WASH";
          case PARKING -> "PARKING";
          case INSPECTION -> "INSPECTION";
          case CONSUMABLE -> "CONSUMABLE";
          case ADBLUE -> "ADBLUE";
          case EQUIPMENT -> "EQUIPMENT";
          case OTHER -> "VEHICLE_OTHER";
        };
    return expenseItems
        .findByCode(code)
        .map(ExpenseItem::getId)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "EXPENSE_ITEM_MISSING",
                    "Gider kalemi tanımlı değil: " + code));
  }

  private static void validate(SaveVehicleExpenseRequest request) {
    if (request.money().amount().signum() <= 0) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "AMOUNT_INVALID", "Tutar sıfırdan büyük olmalıdır.");
    }
    if (request.kind() == ExpenseKind.FUEL
        && (request.liters() == null || request.odometerKm() == null)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "FUEL_DATA_REQUIRED", "Yakıt kaydında litre ve km zorunludur.");
    }
  }

  /**
   * Müşteriye yansıtılacak masrafta müşteri zorunludur (araç masrafının seferi yoktur, varsayılan
   * müşteri türetilemez; sefere bağlanınca sefer gideri bu müşteriyi alır).
   */
  private void validateRebill(SaveVehicleExpenseRequest request) {
    if (request.rebill() != RebillOwner.CUSTOMER) {
      return;
    }
    if (request.rebillAccountId() == null) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "REBILL_ACCOUNT_REQUIRED",
          "Müşteriye yansıtılacak masrafta müşteri seçilmelidir.");
    }
    if (!accounts.existsById(request.rebillAccountId())) {
      throw new BusinessException(
          HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Yansıtılacak müşteri bulunamadı.");
    }
  }

  private static String describe(Vehicle vehicle, SaveVehicleExpenseRequest request) {
    String text = request.description() == null ? "" : " · " + request.description();
    return vehicle.getPlate() + " " + request.kind() + text;
  }
}
