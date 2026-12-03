package org.ece.blackrose.fleet.fuel;

import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.ListFilters;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.finance.service.AccountAccess;
import org.ece.blackrose.fleet.fuel.FuelDtos.FuelStationResponse;
import org.ece.blackrose.fleet.fuel.FuelDtos.SaveFuelStationRequest;
import org.ece.blackrose.fleet.fuel.FuelRepositories.FuelStationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Yakıt istasyonu kartı (P7-B1, 7.22). İstasyonlar kiracı geneli ana veridir (iş yeri yok); ad + il
 * + ilçe tekildir (409 {@code FUEL_STATION_TAKEN}).
 */
@Service
public class FuelStationService {

  private final FuelStationRepository stations;
  private final AccountRepository accounts;
  private final AccountAccess access;

  public FuelStationService(
      FuelStationRepository stations, AccountRepository accounts, AccountAccess access) {
    this.stations = stations;
    this.accounts = accounts;
    this.access = access;
  }

  /** Aramalı liste (ad, marka, il, ilçe); pasifler yalnız istenirse. */
  @Transactional(readOnly = true)
  public Page<FuelStationResponse> list(String search, boolean includeInactive, Pageable pageable) {
    Page<FuelStation> page =
        stations.search(ListFilters.likeTerm(search), includeInactive, pageable);
    Map<UUID, String> names =
        accounts
            .findAllById(
                page.getContent().stream()
                    .map(FuelStation::getAccountId)
                    .filter(java.util.Objects::nonNull)
                    .collect(Collectors.toSet()))
            .stream()
            .collect(Collectors.toMap(Account::getId, Account::getName));
    return page.map(station -> toResponse(station, names::get));
  }

  @Transactional
  public FuelStationResponse create(SaveFuelStationRequest request) {
    validate(request, UUID.randomUUID());
    return toResponse(stations.save(new FuelStation(request)));
  }

  @Transactional
  public FuelStationResponse update(UUID id, SaveFuelStationRequest request) {
    FuelStation station = require(id);
    validate(request, id);
    station.update(request);
    return toResponse(station);
  }

  /** Kart; yoksa 404 {@code FUEL_STATION_NOT_FOUND}. */
  @Transactional(readOnly = true)
  public FuelStation require(UUID id) {
    return stations
        .findById(id)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "FUEL_STATION_NOT_FOUND", "Yakıt istasyonu bulunamadı."));
  }

  private void validate(SaveFuelStationRequest request, UUID selfId) {
    if (request.accountId() != null) {
      // R-SEC YÜKSEK-1: istasyon carisi etkin bir tedarikçi carisi olmalı (yakıt ekstresi bu
      // cariye alacak yazar). Yoksa ya da izinsize personel carisiyse 404, pasifse 422.
      Account account = access.usable(request.accountId());
      if (account.getType() != AccountType.SUPPLIER) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "FUEL_STATION_ACCOUNT_TYPE",
            "İstasyonun carisi tedarikçi carisi olmalı.");
      }
    }
    if (stations.nameTaken(
        request.name().trim(), trim(request.city()), trim(request.district()), selfId)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "FUEL_STATION_TAKEN",
          "Bu ad ve il/ilçe ile kayıtlı bir yakıt istasyonu var.");
    }
  }

  private static String trim(String value) {
    return value == null ? "" : value.trim();
  }

  private FuelStationResponse toResponse(FuelStation station) {
    return toResponse(station, id -> accounts.findById(id).map(Account::getName).orElse(null));
  }

  private static FuelStationResponse toResponse(
      FuelStation station, Function<UUID, String> accountName) {
    return new FuelStationResponse(
        station.getId(),
        station.getName(),
        station.getBrand(),
        station.getCity(),
        station.getDistrict(),
        station.getAccountId(),
        station.getAccountId() == null ? null : accountName.apply(station.getAccountId()),
        station.getDiscountRate(),
        station.getAgreementNote(),
        station.isActive(),
        station.getCountry());
  }
}
