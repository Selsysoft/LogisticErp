package org.ece.blackrose.fleet.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.domain.AccountTransaction;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.finance.service.LedgerService;
import org.ece.blackrose.finance.service.LedgerService.Posting;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.DriverCashCollection;
import org.ece.blackrose.fleet.domain.DriverCashCollection.Status;
import org.ece.blackrose.fleet.repository.DriverCashCollectionRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Şoförün alıcıdan elden tahsil ettiği nakdin tek adımda muhasebeleştirilmesi: müşteri carisine
 * ALACAK, şoför carisine BORÇ işler; banka/kasa hareketi üretmez.
 */
@Service
public class DriverCashCollectionService {

  public static final String SOURCE_CUSTOMER = "DRIVER_CASH_COLLECTION_CUSTOMER";
  public static final String SOURCE_DRIVER = "DRIVER_CASH_COLLECTION_DRIVER";

  public record CreateCommand(
      UUID customerId,
      UUID shipmentId,
      LocalDate date,
      Money money,
      BigDecimal exchangeRate,
      String note,
      String idempotencyKey) {}

  public record CollectionView(
      UUID id,
      UUID driverId,
      String driverName,
      UUID customerId,
      String customerName,
      UUID shipmentId,
      String shipmentNumber,
      LocalDate date,
      Money money,
      BigDecimal tlAmount,
      String note,
      Status status,
      LocalDate reversedOn) {}

  private final DriverCashCollectionRepository collections;
  private final DriverRepository drivers;
  private final AccountRepository accounts;
  private final ShipmentRepository shipments;
  private final LedgerService ledger;
  private final BranchScopeService scope;
  private final CompanyResolver companies;
  private final TenantClock clock;

  @SuppressWarnings("java:S107")
  public DriverCashCollectionService(
      DriverCashCollectionRepository collections,
      DriverRepository drivers,
      AccountRepository accounts,
      ShipmentRepository shipments,
      LedgerService ledger,
      BranchScopeService scope,
      CompanyResolver companies,
      TenantClock clock) {
    this.collections = collections;
    this.drivers = drivers;
    this.accounts = accounts;
    this.shipments = shipments;
    this.ledger = ledger;
    this.scope = scope;
    this.companies = companies;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public List<CollectionView> byDriver(UUID driverId) {
    Driver driver = existingDriver(driverId);
    scope.requireVisible(driver.getBranchId());
    return views(
        collections.findByDriverIdAndDeletedFalseOrderByCollectionDateDescCreatedAtDesc(driverId));
  }

  @Transactional(readOnly = true)
  public List<CollectionView> byShipment(UUID shipmentId) {
    Shipment shipment = existingShipment(shipmentId);
    scope.requireVisible(shipment.getBranchId());
    return views(
        collections.findByShipmentIdAndDeletedFalseOrderByCollectionDateDescCreatedAtDesc(
            shipmentId));
  }

  @Transactional
  public CollectionView record(UUID driverId, CreateCommand cmd) {
    return record(driverId, cmd, true);
  }

  /**
   * Sürücü uygulamasından gelen tahsilat (sefer sahipliği zaten denetlenmiş; iş yeri sınırı
   * gerekmez).
   */
  @Transactional
  public CollectionView recordFromDriverApp(UUID driverId, CreateCommand cmd) {
    return record(driverId, cmd, false);
  }

  private CollectionView record(UUID driverId, CreateCommand cmd, boolean checkScope) {
    if (cmd.idempotencyKey() != null && !cmd.idempotencyKey().isBlank()) {
      DriverCashCollection existing =
          collections.findByIdempotencyKeyAndDeletedFalse(cmd.idempotencyKey().trim()).orElse(null);
      if (existing != null) {
        if (checkScope) {
          scope.requireVisible(existing.getBranchId());
        }
        return views(List.of(existing)).get(0);
      }
    }
    Driver driver = existingDriver(driverId);
    if (driver.getAccountId() == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "DRIVER_ACCOUNT_REQUIRED",
          "Şoförün cari hesabı tanımlı değil.");
    }
    Account customer =
        accounts
            .findById(cmd.customerId())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Müşteri carisi bulunamadı."));
    if (customer.getType() != AccountType.CUSTOMER) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "COLLECTION_CUSTOMER_REQUIRED",
          "Elden tahsilat yalnızca müşteri carisinden yapılabilir.");
    }
    Shipment shipment = cmd.shipmentId() == null ? null : existingShipment(cmd.shipmentId());
    UUID branchId = shipment != null ? shipment.getBranchId() : driver.getBranchId();
    if (checkScope) {
      scope.requireVisible(branchId);
      scope.requireVisible(driver.getBranchId());
    }
    UUID companyId = companies.companyOf(branchId);
    UUID id = UUID.randomUUID();
    String note = cmd.note() == null || cmd.note().isBlank() ? null : cmd.note().trim();
    String suffix = (note == null ? "" : " · " + note);

    AccountTransaction customerTx =
        ledger.post(
            new Posting(
                customer.getId(),
                branchId,
                Direction.CREDIT,
                cmd.money(),
                cmd.date(),
                "Şoför elden tahsilat · " + driver.getFullName() + suffix,
                SOURCE_CUSTOMER,
                id,
                cmd.exchangeRate()));
    ledger.post(
        new Posting(
            driver.getAccountId(),
            branchId,
            Direction.DEBIT,
            cmd.money(),
            cmd.date(),
            "Alıcıdan elden tahsilat · " + customer.getName() + suffix,
            SOURCE_DRIVER,
            id,
            customerTx.getExchangeRate()));

    DriverCashCollection saved =
        collections.save(
            new DriverCashCollection(
                id,
                companyId,
                branchId,
                customer.getId(),
                driver.getId(),
                shipment == null ? null : shipment.getId(),
                cmd.date(),
                cmd.money(),
                customerTx.getExchangeRate(),
                customerTx.getTlAmount(),
                note,
                cmd.idempotencyKey() == null || cmd.idempotencyKey().isBlank()
                    ? null
                    : cmd.idempotencyKey().trim()));
    return views(List.of(saved)).get(0);
  }

  @Transactional
  public CollectionView reverse(UUID id, LocalDate date, String reason) {
    DriverCashCollection row =
        collections
            .findById(id)
            .filter(c -> !c.isDeleted())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "COLLECTION_NOT_FOUND",
                        "Şoför tahsilat kaydı bulunamadı."));
    scope.requireVisible(row.getBranchId());
    if (row.getStatus() == Status.REVERSED) {
      return views(List.of(row)).get(0);
    }
    LocalDate revDate = date != null ? date : clock.today();
    String revReason =
        reason == null || reason.isBlank() ? "Şoför elden tahsilat iptali" : reason.trim();
    ledger.reverseSource(SOURCE_CUSTOMER, row.getId(), revDate, revReason);
    ledger.reverseSource(SOURCE_DRIVER, row.getId(), revDate, revReason);
    row.reverse(revDate, revReason);
    return views(List.of(row)).get(0);
  }

  private List<CollectionView> views(List<DriverCashCollection> list) {
    if (list.isEmpty()) {
      return List.of();
    }
    Set<UUID> driverIds = new HashSet<>();
    Set<UUID> accountIds = new HashSet<>();
    Set<UUID> shipmentIds = new HashSet<>();
    for (DriverCashCollection c : list) {
      driverIds.add(c.getDriverId());
      accountIds.add(c.getCustomerId());
      if (c.getShipmentId() != null) {
        shipmentIds.add(c.getShipmentId());
      }
    }
    Map<UUID, String> driverNames = new HashMap<>();
    drivers.findAllById(driverIds).forEach(d -> driverNames.put(d.getId(), d.getFullName()));
    Map<UUID, String> accountNames = new HashMap<>();
    accounts.findAllById(accountIds).forEach(a -> accountNames.put(a.getId(), a.getName()));
    Map<UUID, String> shipmentNos = new HashMap<>();
    if (!shipmentIds.isEmpty()) {
      shipments.findAllById(shipmentIds).forEach(s -> shipmentNos.put(s.getId(), s.getNumber()));
    }
    return list.stream()
        .map(
            c ->
                new CollectionView(
                    c.getId(),
                    c.getDriverId(),
                    driverNames.get(c.getDriverId()),
                    c.getCustomerId(),
                    accountNames.get(c.getCustomerId()),
                    c.getShipmentId(),
                    c.getShipmentId() == null ? null : shipmentNos.get(c.getShipmentId()),
                    c.getCollectionDate(),
                    c.getMoney(),
                    c.getTlAmount(),
                    c.getNote(),
                    c.getStatus(),
                    c.getReversedOn()))
        .toList();
  }

  private Driver existingDriver(UUID id) {
    return drivers
        .findById(id)
        .filter(d -> !d.isDeleted())
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Şoför bulunamadı."));
  }

  private Shipment existingShipment(UUID id) {
    return shipments
        .findById(id)
        .filter(s -> !s.isDeleted())
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "SHIPMENT_NOT_FOUND", "Sefer bulunamadı."));
  }
}
