package org.ece.blackrose.personnel.perdiem;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementMethod;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementType;
import org.ece.blackrose.finance.domain.FundAccount;
import org.ece.blackrose.finance.domain.Settlement;
import org.ece.blackrose.finance.repository.FinanceRepositories.CurrencyRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.FundAccountRepository;
import org.ece.blackrose.finance.service.FundService;
import org.ece.blackrose.finance.service.LedgerDescriptions;
import org.ece.blackrose.finance.service.LedgerService;
import org.ece.blackrose.finance.service.LedgerService.Posting;
import org.ece.blackrose.finance.service.SettlementReversedEvent;
import org.ece.blackrose.finance.service.SettlementService;
import org.ece.blackrose.finance.web.FinanceDtos.SettlementRequest;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.DriverAdvanceRequest;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceStatus;
import org.ece.blackrose.fleet.repository.DriverAdvanceRepositories.DriverAdvanceRequestRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.personnel.perdiem.PerDiemDtos.ApproveRequest;
import org.ece.blackrose.personnel.perdiem.PerDiemDtos.PayRequest;
import org.ece.blackrose.personnel.perdiem.PerDiemDtos.PerDiemResponse;
import org.ece.blackrose.personnel.perdiem.PerDiemDtos.ReverseRequest;
import org.ece.blackrose.personnel.perdiem.PerDiemDtos.ShipmentPerDiemResponse;
import org.ece.blackrose.personnel.perdiem.PerDiemDtos.SuggestionRow;
import org.ece.blackrose.personnel.perdiem.PerDiemMath.DateRange;
import org.ece.blackrose.personnel.perdiem.PerDiemRepositories.PerDiemRepository;
import org.ece.blackrose.personnel.perdiem.PerDiemRepositories.PerDiemTariffRepository;
import org.ece.blackrose.personnel.perdiem.PerDiemTypes.PerDiemStatus;
import org.ece.blackrose.personnel.perdiem.PerDiemTypes.TariffScope;
import org.ece.blackrose.personnel.service.AdvanceOffsets;
import org.ece.blackrose.personnel.service.PaymentFxPair;
import org.ece.blackrose.personnel.service.PersonnelService;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentLeg;
import org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.TripCostStatus;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentLegRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.TripCostRepository;
import org.ece.blackrose.shipment.service.ShipmentTransitions;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sefer harcırahı (P8-B3, 9.2). Öneri teslim edilmiş seferden anlık hesaplanır (teslim kancası
 * {@link ShipmentTransitions#perDiemOpen}): sürücü başına gün = etap yükleme–teslim takvim günleri,
 * kapsam = çıkış/varış ülkesi farklıysa yurt dışı, tutar = geçerli tarifeden. Onay elle düzeltilmiş
 * tutarla sürücü carisine dövizli ALACAK yazar ({@link LedgerService}, kaynak {@code PER_DIEM});
 * aynı sefer + sürücü için ikinci hak ediş 409. Ödeme {@link SettlementService} ile (anahtar {@code
 * pdiem:<id>:<deneme>}), hesap parası farklıysa çapraz kurla ve cari çevrim çiftiyle ({@link
 * PaymentFxPair}); sefer avansı mahsubu yalnız eşleşme kaydıdır (defter satırı yazmaz). Ödeme
 * {@link #unpay} ile geri alınır (settlement varsa onun ters kaydıyla). Bakiye saklanmaz.
 */
@Service
public class PerDiemService {

  public static final String SOURCE = "PER_DIEM";

  static final String KEY = "pdiem:";

  private static final String ACTIVE_INDEX = "per_diem_active_uq";

  /** Öneri: sürücü, gün, kapsam, geçerli tarife (yoksa {@code null}) ve tutar. */
  record Suggestion(
      Driver driver, int days, TariffScope scope, PerDiemTariff tariff, BigDecimal amount) {}

  private final PerDiemRepository perDiems;
  private final PerDiemTariffRepository tariffs;
  private final ShipmentRepository shipments;
  private final ShipmentLegRepository legs;
  private final DriverRepository drivers;
  private final DriverAdvanceRequestRepository advances;
  private final CurrencyRepository currencies;
  private final BranchScopeService scope;
  private final CompanyResolver companies;
  private final PersonnelService personnel;
  private final LedgerService ledger;
  private final SettlementService settlements;
  private final FundService funds;
  private final FundAccountRepository fundAccounts;
  private final TenantClock clock;
  private final PaymentFxPair fxPair;
  private final AdvanceOffsets advanceOffsets;
  private final TripCostRepository tripCosts;

  @SuppressWarnings("java:S107")
  public PerDiemService(
      PerDiemRepository perDiems,
      PerDiemTariffRepository tariffs,
      ShipmentRepository shipments,
      ShipmentLegRepository legs,
      DriverRepository drivers,
      DriverAdvanceRequestRepository advances,
      CurrencyRepository currencies,
      BranchScopeService scope,
      CompanyResolver companies,
      PersonnelService personnel,
      LedgerService ledger,
      SettlementService settlements,
      FundService funds,
      FundAccountRepository fundAccounts,
      TenantClock clock,
      PaymentFxPair fxPair,
      AdvanceOffsets advanceOffsets,
      TripCostRepository tripCosts) {
    this.tripCosts = tripCosts;
    this.fxPair = fxPair;
    this.advanceOffsets = advanceOffsets;
    this.perDiems = perDiems;
    this.tariffs = tariffs;
    this.shipments = shipments;
    this.legs = legs;
    this.drivers = drivers;
    this.advances = advances;
    this.currencies = currencies;
    this.scope = scope;
    this.companies = companies;
    this.personnel = personnel;
    this.ledger = ledger;
    this.settlements = settlements;
    this.funds = funds;
    this.fundAccounts = fundAccounts;
    this.clock = clock;
  }

  // --- öneri

  @Transactional(readOnly = true)
  public ShipmentPerDiemResponse suggestion(UUID shipmentId) {
    Shipment shipment = visibleShipment(shipmentId, false);
    Map<UUID, PerDiem> approved =
        perDiems.findByShipmentIdAndStatusNot(shipmentId, PerDiemStatus.REVERSED).stream()
            .collect(Collectors.toMap(PerDiem::getDriverId, Function.identity(), (a, b) -> a));
    List<SuggestionRow> rows = new ArrayList<>();
    for (Suggestion s : suggestions(shipment).values()) {
      PerDiem existing = approved.get(s.driver().getId());
      rows.add(
          new SuggestionRow(
              s.driver().getId(),
              s.driver().getFullName(),
              s.days(),
              s.tariff() == null ? null : s.tariff().getId(),
              s.tariff() == null ? null : s.tariff().getKind(),
              s.tariff() == null ? null : s.tariff().getAmount(),
              s.amount(),
              s.tariff() == null
                  ? PerDiemMath.defaultCurrency(s.scope())
                  : s.tariff().getCurrency(),
              existing == null ? null : existing.getId(),
              existing == null ? null : existing.getStatus(),
              existing == null ? null : existing.getAmount()));
    }
    return new ShipmentPerDiemResponse(
        shipment.getId(),
        shipment.getNumber(),
        shipment.getStatus(),
        ShipmentTransitions.perDiemOpen(shipment.getStatus()),
        scopeOf(shipment),
        rows);
  }

  // --- onay

  @Transactional
  public PerDiemResponse approve(UUID shipmentId, ApproveRequest request) {
    Shipment shipment = visibleShipment(shipmentId, true);
    if (!ShipmentTransitions.perDiemOpen(shipment.getStatus())) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "PER_DIEM_NOT_DELIVERED",
          "Harcırah yalnız teslim edilmiş seferde onaylanır.");
    }
    Suggestion suggestion = suggestions(shipment).get(request.driverId());
    if (suggestion == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "PER_DIEM_DRIVER_NOT_ON_SHIPMENT",
          "Sürücü bu seferin bir etabında değil.");
    }
    if (!perDiems.findByShipmentIdAndStatusNot(shipmentId, PerDiemStatus.REVERSED).stream()
        .filter(p -> p.getDriverId().equals(request.driverId()))
        .toList()
        .isEmpty()) {
      throw alreadyApproved();
    }
    BigDecimal amount = request.amount() != null ? request.amount() : suggestion.amount();
    if (amount == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "PER_DIEM_TARIFF_MISSING",
          "Geçerli harcırah tarifesi yok; tutarı elle girin.");
    }
    String currency = currencyOf(request.currency(), suggestion);
    Driver driver = suggestion.driver();
    LocalDate date = request.date() == null ? clock.today() : request.date();
    UUID accountId = personnel.accountForDriver(driver.getId());
    // Aynı sürücünün carisine sefer gideri olarak girilmiş harcırah varsa ikinci alacak yazılmaz.
    if (tripCosts.existsByShipmentIdAndKindAndAccountIdAndStatusNot(
        shipmentId, CostKind.PER_DIEM, accountId, TripCostStatus.REVERSED)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "PER_DIEM_COST_EXISTS",
          "Bu sürücünün harcırahı sefer gideri olarak girilmiş; önce gideri kaldırın ya da ters"
              + " kayıtla iptal edin.");
    }
    PerDiem perDiem =
        new PerDiem(
            shipmentId,
            driver.getId(),
            accountId,
            companies.companyOf(driver.getBranchId()),
            driver.getBranchId(),
            suggestion,
            amount,
            currency,
            date,
            request.exchangeRate(),
            blankToNull(request.note()));
    try {
      perDiems.saveAndFlush(perDiem);
    } catch (DataIntegrityViolationException ex) {
      if (String.valueOf(ex.getMostSpecificCause().getMessage()).contains(ACTIVE_INDEX)) {
        throw alreadyApproved();
      }
      throw ex;
    }
    ledger.post(
        new Posting(
            accountId,
            driver.getBranchId(),
            Direction.CREDIT,
            new Money(amount, currency),
            date,
            LedgerDescriptions.fit(
                "Harcırah hak edişi · " + shipment.getNumber() + " · " + driver.getFullName()),
            SOURCE,
            perDiem.getId(),
            request.exchangeRate()));
    return toResponse(
        perDiem, Map.of(shipmentId, shipment.getNumber()), Map.of(driver.getId(), driver));
  }

  /** Onaylı (ödenmemiş) hak edişin ters kaydı; sefer + sürücü yeniden onaylanabilir. */
  @Transactional
  public PerDiemResponse reverse(UUID id, ReverseRequest request) {
    PerDiem perDiem = locked(id);
    if (perDiem.getStatus() == PerDiemStatus.PAID) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "PER_DIEM_PAID",
          "Ödenmiş harcırah ters çevrilemez; önce ödemeyi iptal edin.");
    }
    if (perDiem.getStatus() != PerDiemStatus.APPROVED) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "PER_DIEM_NOT_APPROVED", "Harcırah zaten ters çevrilmiş.");
    }
    ledger.reverseSource(
        SOURCE,
        perDiem.getId(),
        request.date(),
        LedgerDescriptions.fit(
            "Harcırah iptali" + (request.reason() == null ? "" : ": " + request.reason())));
    perDiem.reversed();
    perDiems.save(perDiem);
    return toResponses(List.of(perDiem)).get(0);
  }

  // --- ödeme

  @Transactional
  public PerDiemResponse pay(UUID id, PayRequest request) {
    PerDiem perDiem = locked(id);
    if (perDiem.getStatus() == PerDiemStatus.PAID) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "PER_DIEM_ALREADY_PAID", "Bu harcırah zaten ödenmiş.");
    }
    if (perDiem.getStatus() != PerDiemStatus.APPROVED) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "PER_DIEM_NOT_APPROVED", "Ters çevrilmiş harcırah ödenemez.");
    }
    BigDecimal offset = checkOffset(perDiem, request);
    BigDecimal net = perDiem.getAmount().subtract(offset);
    FundAccount fund = null;
    Money money = null;
    Settlement settlement = null;
    if (net.signum() > 0) {
      if (request.fundAccountId() == null) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "FUND_REQUIRED", "Banka/kasa hesabı seçilmelidir.");
      }
      fund = funds.findVisible(request.fundAccountId());
      FundService.requireActive(fund);
      fundAccounts.lockAll(List.of(fund.getId()));
      money =
          new Money(
              PerDiemMath.convert(
                  net, perDiem.getCurrency(), fund.getCurrency(), request.crossRate()),
              fund.getCurrency());
      String driverName =
          drivers.findById(perDiem.getDriverId()).map(Driver::getFullName).orElse("—");
      String key = KEY + perDiem.getId() + ":" + perDiem.nextPayAttempt();
      settlement =
          settlements.create(
              SettlementType.PAYMENT,
              new SettlementRequest(
                  SettlementMethod.valueOf(fund.getKind().name()),
                  perDiem.getAccountId(),
                  perDiem.getBranchId(),
                  fund.getId(),
                  null,
                  null,
                  null,
                  money,
                  request.date(),
                  LedgerDescriptions.fit(
                      "Harcırah ödemesi · "
                          + driverName
                          + (request.note() == null || request.note().isBlank()
                              ? ""
                              : " · " + request.note().trim())),
                  null),
              key,
              null);
      // Cari hak ediş parasında kapanır (kasa parası farklıysa çevrim çifti).
      fxPair.post(
          perDiem.getAccountId(),
          perDiem.getBranchId(),
          new Money(net, perDiem.getCurrency()),
          "TRY".equals(fund.getCurrency()) ? request.crossRate() : null,
          money,
          null,
          request.date(),
          "Harcırah ödemesi · " + driverName,
          settlement.getId());
    }
    boolean cross = money != null && !money.currency().equals(perDiem.getCurrency());
    perDiem.markPaid(
        fund == null ? null : fund.getId(),
        request.date(),
        money == null ? BigDecimal.ZERO : money.amount(),
        money == null ? perDiem.getCurrency() : money.currency(),
        cross ? request.crossRate() : null,
        settlement == null ? null : settlement.getId(),
        request.advanceRequestId(),
        request.advanceRequestId() == null ? null : offset);
    perDiems.save(perDiem);
    return toResponses(List.of(perDiem)).get(0);
  }

  /**
   * "Ödemeyi geri al": settlement'lı ödemede settlement ters çevrilir (para, cari ve çevrim çifti
   * aynı yoldan geri döner; olay hak edişi yeniden açar). Kasadan çıkışı olmayan (tamamı avans
   * mahsubu) ödemede defter satırı yoktur; hak ediş doğrudan onaylıya döner, mahsup serbest kalır.
   */
  @Transactional
  public PerDiemResponse unpay(UUID id, ReverseRequest request) {
    PerDiem perDiem = locked(id);
    if (perDiem.getStatus() != PerDiemStatus.PAID) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "PER_DIEM_NOT_PAID", "Bu harcırah ödenmiş değil.");
    }
    if (perDiem.getSettlementId() != null) {
      settlements.reverse(
          perDiem.getSettlementId(),
          request.date(),
          request.reason() == null ? "Harcırah ödemesi geri alındı" : request.reason());
    } else {
      perDiem.reopen();
      perDiems.save(perDiem);
    }
    return toResponses(List.of(perDiem)).get(0);
  }

  /** Ödemenin settlement'ı ters çevrildi: hak ediş yeniden onaylı, mahsup serbest. */
  @EventListener
  public void onSettlementReversed(SettlementReversedEvent event) {
    perDiems
        .findBySettlementId(event.settlementId())
        .ifPresent(
            perDiem -> {
              perDiem.reopen();
              perDiems.save(perDiem);
            });
  }

  // --- liste

  @Transactional(readOnly = true)
  public List<PerDiemResponse> list(PerDiemStatus status, UUID driverId, UUID shipmentId) {
    BranchFilter filter = scope.filter(null, null);
    Collection<UUID> branches =
        filter.branchIds() == null || filter.branchIds().isEmpty()
            ? List.of(BranchFilter.NONE)
            : filter.branchIds();
    return toResponses(perDiems.list(filter.allBranches(), branches, status, driverId, shipmentId));
  }

  // --- iç kurallar

  /** Avans mahsubu: sürücünün ödenmiş avansı, aynı para, açık tutarı ve hak edişi aşmadan. */
  private BigDecimal checkOffset(PerDiem perDiem, PayRequest request) {
    if (request.advanceRequestId() == null && request.offsetAmount() == null) {
      return BigDecimal.ZERO;
    }
    if (request.advanceRequestId() == null || request.offsetAmount() == null) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "PER_DIEM_OFFSET_INCOMPLETE",
          "Avans mahsubu için avans ve tutar birlikte verilmelidir.");
    }
    advanceOffsets.lock(List.of(request.advanceRequestId()));
    DriverAdvanceRequest advance = advances.findById(request.advanceRequestId()).orElse(null);
    if (advance == null
        || !advance.getDriverId().equals(perDiem.getDriverId())
        || advance.getStatus() != AdvanceStatus.PAID
        || !advance.getCurrency().equals(perDiem.getCurrency())
        || (advance.getShipmentId() != null
            && !advance.getShipmentId().equals(perDiem.getShipmentId()))) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "PER_DIEM_ADVANCE_INVALID",
          "Mahsup edilecek avans bu sürücünün bu sefere ait, aynı para birimindeki ödenmiş avansı"
              + " değil.");
    }
    BigDecimal open =
        advance
            .getAmount()
            .subtract(
                advanceOffsets
                    .used(List.of(advance.getId()))
                    .getOrDefault(advance.getId(), BigDecimal.ZERO));
    BigDecimal max = open.min(perDiem.getAmount());
    if (request.offsetAmount().compareTo(max) > 0) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "PER_DIEM_OFFSET_EXCEEDS",
          "Mahsup tutarı avansın açık tutarını ya da hak edişi aşıyor.",
          List.of("max=" + max.stripTrailingZeros().toPlainString()));
    }
    return request.offsetAmount();
  }

  /** Sürücü başına öneri (etap sırasıyla). */
  private Map<UUID, Suggestion> suggestions(Shipment shipment) {
    Map<UUID, List<DateRange>> ranges = new LinkedHashMap<>();
    for (ShipmentLeg leg : legs.findByShipmentIdOrderBySequenceNo(shipment.getId())) {
      if (leg.getDriverId() == null) {
        continue;
      }
      ranges
          .computeIfAbsent(leg.getDriverId(), k -> new ArrayList<>())
          .add(
              new DateRange(
                  day(
                      leg.getPlannedStart() != null
                          ? leg.getPlannedStart()
                          : shipment.getPlannedPickup()),
                  day(
                      leg.getPlannedEnd() != null
                          ? leg.getPlannedEnd()
                          : shipment.getPlannedDelivery())));
    }
    TariffScope tariffScope = scopeOf(shipment);
    Map<UUID, Driver> found = new HashMap<>();
    drivers.findAllById(ranges.keySet()).forEach(d -> found.put(d.getId(), d));
    Map<UUID, Suggestion> result = new LinkedHashMap<>();
    ranges.forEach(
        (driverId, list) -> {
          Driver driver = found.get(driverId);
          if (driver == null) {
            return;
          }
          int days = PerDiemMath.days(list);
          LocalDate reference =
              list.stream()
                  .map(DateRange::end)
                  .filter(Objects::nonNull)
                  .max(LocalDate::compareTo)
                  .orElse(clock.today());
          PerDiemTariff tariff =
              tariffs
                  .applicable(companies.companyOf(driver.getBranchId()), tariffScope, reference)
                  .stream()
                  .findFirst()
                  .orElse(null);
          BigDecimal amount =
              tariff == null
                  ? null
                  : PerDiemMath.suggested(tariff.getKind(), tariff.getAmount(), days);
          result.put(driverId, new Suggestion(driver, days, tariffScope, tariff, amount));
        });
    return result;
  }

  private String currencyOf(String requested, Suggestion suggestion) {
    String currency =
        requested != null
            ? requested
            : suggestion.tariff() != null
                ? suggestion.tariff().getCurrency()
                : PerDiemMath.defaultCurrency(suggestion.scope());
    if (!currencies.existsById(currency)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "CURRENCY_UNKNOWN",
          "Para birimi listede yok: " + currency + ".");
    }
    return currency;
  }

  private static TariffScope scopeOf(Shipment shipment) {
    return PerDiemMath.scope(shipment.getOriginCountry(), shipment.getDestinationCountry());
  }

  private LocalDate day(Instant instant) {
    return instant == null ? null : clock.dateOf(instant);
  }

  private Shipment visibleShipment(UUID id, boolean lock) {
    Shipment shipment =
        (lock ? shipments.findForUpdate(id) : shipments.findById(id))
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "SHIPMENT_NOT_FOUND", "Sefer bulunamadı."));
    scope.requireVisible(shipment.getBranchId());
    return shipment;
  }

  /** Kapsam dışı hak ediş varlığı sızdırılmaz: 404. */
  private PerDiem locked(UUID id) {
    PerDiem perDiem = perDiems.findForUpdate(id).orElseThrow(PerDiemService::notFound);
    Set<UUID> allowed = scope.allowedOrNull();
    if (allowed != null && !allowed.contains(perDiem.getBranchId())) {
      throw notFound();
    }
    return perDiem;
  }

  private static BusinessException notFound() {
    return new BusinessException(
        HttpStatus.NOT_FOUND, "PER_DIEM_NOT_FOUND", "Harcırah bulunamadı.");
  }

  private static BusinessException alreadyApproved() {
    return new BusinessException(
        HttpStatus.CONFLICT,
        "PER_DIEM_ALREADY_APPROVED",
        "Bu sefer ve sürücü için harcırah zaten onaylanmış.");
  }

  private List<PerDiemResponse> toResponses(List<PerDiem> rows) {
    if (rows.isEmpty()) {
      return List.of();
    }
    Map<UUID, String> numbers = new HashMap<>();
    shipments
        .findAllById(rows.stream().map(PerDiem::getShipmentId).distinct().toList())
        .forEach(s -> numbers.put(s.getId(), s.getNumber()));
    Map<UUID, Driver> names = new HashMap<>();
    drivers
        .findAllById(rows.stream().map(PerDiem::getDriverId).distinct().toList())
        .forEach(d -> names.put(d.getId(), d));
    return rows.stream().map(p -> toResponse(p, numbers, names)).toList();
  }

  private static PerDiemResponse toResponse(
      PerDiem p, Map<UUID, String> numbers, Map<UUID, Driver> driversById) {
    Driver driver = driversById.get(p.getDriverId());
    return new PerDiemResponse(
        p.getId(),
        p.getShipmentId(),
        numbers.get(p.getShipmentId()),
        p.getDriverId(),
        driver == null ? null : driver.getFullName(),
        p.getBranchId(),
        p.getScope(),
        p.getKind(),
        p.getDays(),
        p.getSuggestedAmount(),
        p.getAmount(),
        p.getCurrency(),
        p.getApprovalDate(),
        p.getStatus(),
        p.getNote(),
        p.getPaymentDate(),
        p.getPaidAmount(),
        p.getPaidCurrency(),
        p.getCrossRate(),
        p.getSettlementId(),
        p.getAdvanceRequestId(),
        p.getOffsetAmount());
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
