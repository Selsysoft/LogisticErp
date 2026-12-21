package org.ece.blackrose.driverapp.service;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.driverapp.domain.DriverExpense;
import org.ece.blackrose.driverapp.repository.DriverAppRepositories.DriverExpenseRepository;
import org.ece.blackrose.driverapp.repository.DriverExpenseQuery;
import org.ece.blackrose.driverapp.repository.DriverExpenseQuery.Criteria;
import org.ece.blackrose.driverapp.repository.DriverExpenseQuery.FacetField;
import org.ece.blackrose.driverapp.repository.DriverExpenseQuery.FacetRow;
import org.ece.blackrose.driverapp.web.DriverAppDtos.CreateDriverExpenseRequest;
import org.ece.blackrose.driverapp.web.DriverAppDtos.ExpenseFacet;
import org.ece.blackrose.driverapp.web.DriverAppDtos.ExpenseFacetValue;
import org.ece.blackrose.driverapp.web.DriverAppDtos.ReviewExpenseResponse;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.ece.blackrose.finance.domain.FinanceTypes.PaymentWarning;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementMethod;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementType;
import org.ece.blackrose.finance.domain.FundAccount;
import org.ece.blackrose.finance.domain.PaymentPlan;
import org.ece.blackrose.finance.domain.Settlement;
import org.ece.blackrose.finance.repository.FinanceRepositories.FundAccountRepository;
import org.ece.blackrose.finance.service.FundService;
import org.ece.blackrose.finance.service.LedgerDescriptions;
import org.ece.blackrose.finance.service.LedgerService;
import org.ece.blackrose.finance.service.LedgerService.Posting;
import org.ece.blackrose.finance.service.PaymentPlanService;
import org.ece.blackrose.finance.service.SettlementService;
import org.ece.blackrose.finance.web.FinanceDtos.CreatePlanRequest;
import org.ece.blackrose.finance.web.FinanceDtos.SettlementRequest;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceChannel;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.service.CurrentDriver;
import org.ece.blackrose.fleet.service.ExpenseReceiptGuard;
import org.ece.blackrose.identity.domain.Permission;
import org.ece.blackrose.identity.domain.UserAccount;
import org.ece.blackrose.identity.repository.IdentityRepositories.UserAccountRepository;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.ece.blackrose.identity.service.UserScopeGuard;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.service.TripFinanceService;
import org.ece.blackrose.shipment.web.ShipmentDtos.SaveCostRequest;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ofisin sürücü masrafı kaydı ve onayı (P4b-B3) ve sürücü kaydının kullanıcı hesabına bağlanması.
 * Onay sürücü carisine hemen ALACAK yazar: sefere bağlı masraf sefer gideri olur ve kapanıştaki
 * yoldan anında işlenir (kaynak {@code TRIP_COST}/gider; kapanış yeniden yazmaz); sefersiz masraf
 * ya da kapalı/iptal seferde "sefersiz onay" {@code DRIVER_EXPENSE}/masraf kaynağıyla yazılır.
 */
@Service
public class DriverExpenseReviewService {

  static final int FACET_LIMIT = 50;
  private static final String SOURCE = "DRIVER_EXPENSE";
  private static final Set<CostKind> OFFICE_KINDS =
      EnumSet.of(
          CostKind.FUEL,
          CostKind.ADBLUE,
          CostKind.TOLL,
          CostKind.PER_DIEM,
          CostKind.BORDER_FEE,
          CostKind.OTHER);
  private static final Set<AdvanceChannel> OFFICE_CHANNELS =
      EnumSet.of(AdvanceChannel.OFFICE, AdvanceChannel.PHONE);

  /** Gider eklenemeyen sefer durumları (TripFinanceService.addCost kuralı; P9-B5). */
  private static final Set<ShipmentStatus> NOT_EDITABLE = EnumSet.of(ShipmentStatus.CANCELLED);

  private static final Map<String, String> SORTS =
      Map.of(
          "date", "e.expense_date",
          "createdAt", "e.created_at",
          "status", "e.status",
          "driverName", "lower(d.full_name)");

  /**
   * İnceleme listesi süzgeci; boş küme/null = süzgeç yok — yalnız durum boşsa PENDING (eski
   * davranış). {@code from}/{@code to} masraf tarihi (ikisi dahil).
   */
  @Schema(name = "DriverExpenseFilter")
  public record Filter(
      String search,
      List<DriverExpense.Status> statuses,
      List<UUID> driverIds,
      List<UUID> shipmentIds,
      List<CostKind> kinds,
      List<UUID> branchIds,
      LocalDate from,
      LocalDate to) {}

  private final DriverExpenseRepository expenses;
  private final DriverExpenseQuery query;
  private final DriverRepository drivers;
  private final VehicleRepository vehicles;
  private final UserAccountRepository users;
  private final TripFinanceService tripFinance;
  private final ApplicationEventPublisher publisher;
  private final ShipmentRepository shipments;
  private final BranchScopeService scope;
  private final UserScopeGuard userScope;
  private final CompanyResolver companies;
  private final ExpenseReceiptGuard receipts;
  private final CurrentDriver currentDriver;
  private final LedgerService ledger;
  private final PaymentPlanService plans;
  private final TenantClock clock;
  private final SettlementService settlements;
  private final FundService funds;
  private final FundAccountRepository fundAccounts;
  private final DriverExpenseHistory history;

  @SuppressWarnings("java:S107")
  public DriverExpenseReviewService(
      DriverExpenseRepository expenses,
      DriverExpenseQuery query,
      DriverRepository drivers,
      VehicleRepository vehicles,
      UserAccountRepository users,
      TripFinanceService tripFinance,
      ApplicationEventPublisher publisher,
      ShipmentRepository shipments,
      BranchScopeService scope,
      UserScopeGuard userScope,
      CompanyResolver companies,
      ExpenseReceiptGuard receipts,
      CurrentDriver currentDriver,
      LedgerService ledger,
      PaymentPlanService plans,
      TenantClock clock,
      SettlementService settlements,
      FundService funds,
      FundAccountRepository fundAccounts,
      DriverExpenseHistory history) {
    this.history = history;
    this.settlements = settlements;
    this.funds = funds;
    this.fundAccounts = fundAccounts;
    this.expenses = expenses;
    this.query = query;
    this.drivers = drivers;
    this.vehicles = vehicles;
    this.users = users;
    this.tripFinance = tripFinance;
    this.publisher = publisher;
    this.shipments = shipments;
    this.scope = scope;
    this.userScope = userScope;
    this.companies = companies;
    this.receipts = receipts;
    this.currentDriver = currentDriver;
    this.ledger = ledger;
    this.plans = plans;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public Page<ReviewExpenseResponse> list(Filter filter, Pageable pageable) {
    Criteria criteria = criteria(filter);
    List<UUID> ids =
        query.ids(
            criteria, orderBy(pageable.getSort()), pageable.getPageSize(), pageable.getOffset());
    Map<UUID, DriverExpense> byId =
        expenses.findAllById(ids).stream()
            .collect(Collectors.toMap(DriverExpense::getId, Function.identity()));
    List<DriverExpense> ordered = ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    return new PageImpl<>(responses(ordered), pageable, query.count(criteria));
  }

  @Transactional(readOnly = true)
  public List<ExpenseFacet> facets(Filter filter, String facet, String q) {
    Criteria criteria = criteria(filter);
    List<FacetField> fields;
    if (facet == null || facet.isBlank()) {
      fields = List.of(FacetField.values());
    } else {
      FacetField field = FacetField.ofKey(facet);
      if (field == null) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "FACET_INVALID", "Bilinmeyen süzgeç alanı: " + facet);
      }
      fields = List.of(field);
    }
    List<ExpenseFacet> result = new ArrayList<>();
    for (FacetField field : fields) {
      List<FacetRow> rows = query.facet(field, criteria, q, FACET_LIMIT + 1);
      boolean truncated = rows.size() > FACET_LIMIT;
      List<FacetRow> kept = truncated ? rows.subList(0, FACET_LIMIT) : rows;
      result.add(
          new ExpenseFacet(
              field.key(),
              kept.stream()
                  .map(row -> new ExpenseFacetValue(row.value(), row.label(), row.count()))
                  .toList(),
              truncated));
    }
    return result;
  }

  /**
   * Ofisten sürücü adına masraf (kanal OFFICE/PHONE). Sefer verilirse sürücünün o seferde etabı
   * olmalı (422 {@code DRIVER_NOT_ON_TRIP}); iş yeri seferin, sefersizse sürücünün (yoksa aracın)
   * iş yeridir ve kullanıcının kapsamında olmalıdır.
   */
  @Transactional
  public ReviewExpenseResponse create(CreateDriverExpenseRequest request) {
    if (!OFFICE_CHANNELS.contains(request.channel())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "CHANNEL_INVALID",
          "Ofis kaydında kanal OFFICE ya da PHONE olmalıdır.");
    }
    if (!OFFICE_KINDS.contains(request.kind())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "EXPENSE_KIND_INVALID", "Bu gider türü girilemez.");
    }
    if (request.money().amount().signum() <= 0) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "AMOUNT_INVALID", "Tutar sıfırdan büyük olmalıdır.");
    }
    Driver driver = driver(request.driverId());
    Vehicle vehicle =
        request.vehicleId() == null
            ? null
            : vehicles
                .findById(request.vehicleId())
                .orElseThrow(
                    () ->
                        new BusinessException(
                            HttpStatus.NOT_FOUND, "VEHICLE_NOT_FOUND", "Araç bulunamadı."));
    UUID branchId;
    if (request.shipmentId() != null) {
      Shipment shipment =
          shipments
              .findById(request.shipmentId())
              .orElseThrow(
                  () ->
                      new BusinessException(
                          HttpStatus.NOT_FOUND, "SHIPMENT_NOT_FOUND", "Sefer bulunamadı."));
      scope.requireVisible(shipment.getBranchId());
      if (!currentDriver.hasTrip(driver.getId(), shipment.getId())) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "DRIVER_NOT_ON_TRIP",
            "Sürücünün bu seferde etabı yok.");
      }
      branchId = shipment.getBranchId();
    } else if (driver.getBranchId() != null) {
      branchId = driver.getBranchId();
    } else if (vehicle != null && vehicle.getBranchId() != null) {
      branchId = vehicle.getBranchId();
    } else {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "BRANCH_REQUIRED",
          "Sürücünün iş yeri yok; masrafı bir sefere ya da iş yerli araca bağlayın.");
    }
    scope.requireVisible(branchId);
    UUID companyId = companies.companyOf(branchId);
    receipts.requireUnique(
        companyId, request.receiptNo(), request.date(), null, request.allowDuplicate());
    DriverExpense expense =
        expenses.save(
            new DriverExpense(
                driver.getId(),
                request.shipmentId(),
                vehicle == null ? null : vehicle.getId(),
                branchId,
                companyId,
                request.channel(),
                request.kind(),
                request.money().amount(),
                request.money().currency(),
                request.date(),
                blankToNull(request.description()),
                request.receiptNo(),
                null));
    history.record(expense.getId(), DriverExpenseHistory.Action.SUBMITTED, null, false);
    publish(expense);
    return response(expense);
  }

  /**
   * Onay; sürücü carisine hemen yazar. Sefer iptalse {@code withoutTrip=true} olmadan 409 {@code
   * SHIPMENT_NOT_EDITABLE}; onunla masraf sefere bağlanmadan yazılır.
   */
  @Transactional
  public ReviewExpenseResponse approve(UUID id, boolean withoutTrip) {
    DriverExpense expense = pending(id);
    Driver driver = drivers.findById(expense.getDriverId()).orElseThrow();
    if (driver.getAccountId() == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "DRIVER_ACCOUNT_MISSING",
          "Sürücünün carisi yok; sürücü kartını kaydedip yeniden deneyin.");
    }
    String description =
        expense.getDescription() == null
            ? "Sürücü masrafı: " + driver.getFullName()
            : expense.getDescription();
    Money money = new Money(expense.getAmount(), expense.getCurrency());
    boolean onTrip = expense.getShipmentId() != null && !(withoutTrip && tripLocked(expense));
    // Kabul 4 (P5-B4): masraf sürücünün şirketindeki carisine yazılır. Sefersiz yazımın iş yeri
    // sürücününkidir; başka şirketin seferine bağlı masraf şirketler arası olur ve reddedilir.
    UUID postingBranch =
        !onTrip && driver.getBranchId() != null ? driver.getBranchId() : expense.getBranchId();
    requireDriverCompany(driver, postingBranch);
    if (onTrip) {
      var cost =
          tripFinance.addCost(
              expense.getShipmentId(),
              new SaveCostRequest(
                  expense.getKind(),
                  null,
                  driver.getAccountId(),
                  null,
                  money,
                  null,
                  expense.getExpenseDate(),
                  description,
                  null,
                  null));
      UUID planId = tripFinance.postCostNow(cost.getId(), expense.getExpenseDate());
      expense.approve(cost.getId());
      // Seferli masrafın sürücü planı da bağlanır: kutudan ödenince iptal edilir, plan ekranından
      // ödenmişse kutu ikinci ödemeyi reddeder (çift ödeme yolu yok).
      if (planId != null) {
        expense.linkPlan(planId);
      }
    } else {
      String text =
          LedgerDescriptions.fit("Sürücü masrafı · " + driver.getFullName() + " · " + description);
      ledger.post(
          new Posting(
              driver.getAccountId(),
              postingBranch,
              Direction.CREDIT,
              money,
              expense.getExpenseDate(),
              text,
              SOURCE,
              expense.getId(),
              null));
      LocalDate today = clock.today();
      LocalDate due = expense.getExpenseDate().isBefore(today) ? today : expense.getExpenseDate();
      PaymentPlan plan =
          plans.create(
              new CreatePlanRequest(driver.getAccountId(), postingBranch, money, due, text), null);
      expense.approve(null);
      if (plan != null) {
        expense.linkPlan(plan.getId());
      }
    }
    history.record(expense.getId(), DriverExpenseHistory.Action.APPROVED, null, false);
    publish(expense);
    return response(expense);
  }

  /**
   * Onaylı masrafın sürücüye ödenmesi (P6-B5 onay kutusu): para yalnız {@link SettlementService}
   * ile çıkar (anahtarı çağıran verir); açıklamada ödeyenin adı. Onayın açtığı plan satırı iptal
   * edilir; plan ödeme planı ekranından zaten ödendiyse 409 {@code APPROVAL_ALREADY_PAID}. Onaysız
   * masraf 409 {@code EXPENSE_NOT_APPROVED}. Uyarılar (P6-B7) kayıt öncesi hesaplanır ve dönen
   * kayda eklenir.
   */
  @Transactional
  public Settlement pay(
      UUID id, UUID fundId, LocalDate date, BigDecimal rate, String payerName, String key) {
    DriverExpense expense = locked(id);
    if (expense.getStatus() != DriverExpense.Status.APPROVED) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "EXPENSE_NOT_APPROVED", "Onaylanmamış masraf ödenemez.");
    }
    if (expense.getPaymentPlanId() != null && plans.lockAndCheckPaid(expense.getPaymentPlanId())) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "APPROVAL_ALREADY_PAID",
          "Masrafın ödeme planı ödeme planı ekranından ödendi.");
    }
    Driver driver = drivers.findById(expense.getDriverId()).orElseThrow();
    UUID branch =
        expense.getTripCostId() == null && driver.getBranchId() != null
            ? driver.getBranchId()
            : expense.getBranchId();
    FundAccount fund = funds.findVisible(fundId);
    FundService.requireActive(fund);
    fundAccounts.lockAll(List.of(fund.getId()));
    String text =
        LedgerDescriptions.fit(
            "Sürücü masrafı ödemesi · "
                + driver.getFullName()
                + (expense.getDescription() == null ? "" : " · " + expense.getDescription())
                + " · ödeyen: "
                + payerName);
    SettlementRequest payment =
        new SettlementRequest(
            SettlementMethod.valueOf(fund.getKind().name()),
            driver.getAccountId(),
            branch,
            fund.getId(),
            null,
            null,
            null,
            new Money(expense.getAmount(), expense.getCurrency()),
            date,
            text,
            rate);
    List<PaymentWarning> advisories = settlements.advise(SettlementType.PAYMENT, payment);
    Settlement settlement = settlements.create(SettlementType.PAYMENT, payment, key, null);
    settlement.setWarnings(advisories);
    if (expense.getPaymentPlanId() != null) {
      plans.cancelIfOpen(expense.getPaymentPlanId(), "Masraf onay kutusundan ödendi");
    }
    return settlement;
  }

  @Transactional
  public ReviewExpenseResponse reject(UUID id, String note) {
    DriverExpense expense = pending(id);
    expense.reject(note.trim());
    history.record(expense.getId(), DriverExpenseHistory.Action.REJECTED, note.trim(), false);
    publish(expense);
    return response(expense);
  }

  private void requireDriverCompany(Driver driver, UUID postingBranch) {
    if (driver.getBranchId() == null || postingBranch == null) {
      return;
    }
    UUID driverCompany = companies.companyOf(driver.getBranchId());
    UUID postingCompany = companies.companyOf(postingBranch);
    if (driverCompany != null && postingCompany != null && !driverCompany.equals(postingCompany)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "COMPANY_MISMATCH",
          "Sürücü başka şirketin personeli; masraf bu şirketin seferine yazılamaz. Masrafı"
              + " reddedip sürücünün şirketinde sefersiz girin.");
    }
  }

  /** Seferi iptal edilmiş mi (sefersiz onayın tek geçerli durumu). */
  private boolean tripLocked(DriverExpense expense) {
    return shipments
        .findById(expense.getShipmentId())
        .map(shipment -> NOT_EDITABLE.contains(shipment.getStatus()))
        .orElse(true);
  }

  private void publish(DriverExpense expense) {
    publisher.publishEvent(
        new DriverExpenseEvent(
            expense, AuthenticatedUser.current().map(AuthenticatedUser::email).orElse(null)));
  }

  @Transactional(readOnly = true)
  public String linkedEmail(UUID driverId) {
    Driver driver = driver(driverId);
    return driver.getUserId() == null
        ? null
        : users.findById(driver.getUserId()).map(UserAccount::getEmail).orElse(null);
  }

  /** Boş e-posta bağlantıyı kaldırır. Hesabın sürücü izni olmalıdır. */
  @Transactional
  public String link(UUID driverId, String rawEmail) {
    Driver driver = driver(driverId);
    if (rawEmail == null || rawEmail.isBlank()) {
      driver.linkUser(null);
      return null;
    }
    String email = rawEmail.trim().toLowerCase(Locale.ROOT);
    UserAccount user =
        users
            .findByEmail(email)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Bu e-postada kullanıcı yok."));
    // LIMITED yönetici yalnız kendi kapsamındaki kullanıcıyı bağlayabilir (403).
    userScope.requireManageable(user);
    if (!user.getEffectivePermissions().contains(Permission.DRIVER_APP)) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "USER_NOT_DRIVER", "Kullanıcının sürücü uygulaması izni yok.");
    }
    drivers
        .findByUserId(user.getId())
        .filter(other -> !other.getId().equals(driverId))
        .ifPresent(
            other -> {
              throw new BusinessException(
                  HttpStatus.CONFLICT,
                  "USER_ALREADY_LINKED",
                  "Bu kullanıcı başka bir sürücüye bağlı: " + other.getCode());
            });
    driver.linkUser(user.getId());
    return email;
  }

  /** Sayfa için yanıtlar; sürücü, sefer ve araç adları toplu okunur (N+1 yok). */
  private List<ReviewExpenseResponse> responses(List<DriverExpense> rows) {
    Map<UUID, Driver> driverById =
        byId(drivers.findAllById(ids(rows, DriverExpense::getDriverId)), Driver::getId);
    Map<UUID, Shipment> shipmentById =
        byId(shipments.findAllById(ids(rows, DriverExpense::getShipmentId)), Shipment::getId);
    Map<UUID, Vehicle> vehicleById =
        byId(vehicles.findAllById(ids(rows, DriverExpense::getVehicleId)), Vehicle::getId);
    Map<UUID, List<UUID>> filesById = history.files(ids(rows, DriverExpense::getId));
    return rows.stream()
        .map(
            row ->
                toResponse(
                    row,
                    driverById.get(row.getDriverId()),
                    row.getShipmentId() == null ? null : shipmentById.get(row.getShipmentId()),
                    row.getVehicleId() == null ? null : vehicleById.get(row.getVehicleId()),
                    filesById.getOrDefault(row.getId(), List.of())))
        .toList();
  }

  private ReviewExpenseResponse response(DriverExpense row) {
    return responses(List.of(row)).get(0);
  }

  private static ReviewExpenseResponse toResponse(
      DriverExpense row, Driver driver, Shipment shipment, Vehicle vehicle, List<UUID> fileIds) {
    return new ReviewExpenseResponse(
        row.getId(),
        driver == null ? null : driver.getFullName(),
        driver == null ? null : driver.getCode(),
        row.getShipmentId(),
        shipment == null ? null : shipment.getNumber(),
        row.getKind(),
        new Money(row.getAmount(), row.getCurrency()),
        row.getExpenseDate(),
        row.getDescription(),
        row.getStatus(),
        row.getReviewNote(),
        row.getReceiptFileId(),
        row.getDriverId(),
        row.getVehicleId(),
        vehicle == null ? null : vehicle.getPlate(),
        row.getBranchId(),
        row.getChannel(),
        row.getReceiptNo(),
        row.getTripCostId(),
        fileIds,
        row.getResubmitsId(),
        row.isAfterClose());
  }

  private static Set<UUID> ids(List<DriverExpense> rows, Function<DriverExpense, UUID> getter) {
    return rows.stream().map(getter).filter(Objects::nonNull).collect(Collectors.toSet());
  }

  private static <T> Map<UUID, T> byId(Collection<T> values, Function<T, UUID> id) {
    return values.stream().collect(Collectors.toMap(id, Function.identity()));
  }

  /** Sürücü yoksa 404; şubesi kapsam dışıysa 403 {@code BRANCH_OUT_OF_SCOPE} (şubesiz görünür). */
  private Driver driver(UUID id) {
    Driver driver =
        drivers
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Sürücü bulunamadı."));
    scope.requireVisible(driver.getBranchId());
    return driver;
  }

  /** Satır kilitli okuma: onay hemen cariye yazdığı için çift onay çift kayıt üretmemeli. */
  private DriverExpense pending(UUID id) {
    DriverExpense expense = locked(id);
    if (expense.getStatus() != DriverExpense.Status.PENDING) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "EXPENSE_ALREADY_REVIEWED", "Bu masraf zaten sonuçlandırıldı.");
    }
    return expense;
  }

  private DriverExpense locked(UUID id) {
    DriverExpense expense =
        expenses
            .findForUpdate(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "EXPENSE_NOT_FOUND", "Masraf bulunamadı."));
    scope.requireVisible(expense.getBranchId());
    return expense;
  }

  private Criteria criteria(Filter filter) {
    List<DriverExpense.Status> statuses =
        filter.statuses() == null || filter.statuses().isEmpty()
            ? List.of(DriverExpense.Status.PENDING)
            : filter.statuses();
    return new Criteria(
        scope.allowedOrNull(),
        filter.search() == null || filter.search().isBlank()
            ? null
            : filter.search().trim().toLowerCase(Locale.ROOT),
        statuses.stream().map(Enum::name).toList(),
        filter.driverIds(),
        filter.shipmentIds(),
        filter.kinds() == null ? null : filter.kinds().stream().map(Enum::name).toList(),
        filter.branchIds(),
        filter.from(),
        filter.to());
  }

  private static String orderBy(Sort sort) {
    if (sort == null || sort.isUnsorted()) {
      return "e.created_at desc";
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

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
