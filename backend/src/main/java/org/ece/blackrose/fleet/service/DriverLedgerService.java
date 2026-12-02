package org.ece.blackrose.fleet.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.service.LedgerSupport.Period;
import org.ece.blackrose.fleet.web.LedgerDtos.DriverLedgerResponse;
import org.ece.blackrose.fleet.web.LedgerDtos.DriverLedgerSummaryResponse;
import org.ece.blackrose.fleet.web.LedgerDtos.LedgerEntryResponse;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sürücü dökümü (P7-B3, 7.2): sefer, masraf, avans, harcırah, prim (ve sonradan ceza) tek listede.
 * Başlıkta sürücünün tüketimi yakıt paylaştırmasıyla ({@link FuelAllocationService#driverAverages})
 * aynı rakamdır. Hiçbir sonuç saklanmaz.
 */
@Service
public class DriverLedgerService {

  private static final int SCALE = 2;

  private final DriverRepository drivers;
  private final BranchScopeService scope;
  private final FuelAllocationService fuel;
  private final List<LedgerEntrySource> sources;
  private final TenantClock clock;

  public DriverLedgerService(
      DriverRepository drivers,
      BranchScopeService scope,
      FuelAllocationService fuel,
      List<LedgerEntrySource> sources,
      TenantClock clock) {
    this.drivers = drivers;
    this.scope = scope;
    this.fuel = fuel;
    this.sources = sources;
    this.clock = clock;
  }

  /** Personel finansı satırları: avans listesi ya da personel carisi izni olmadan sorgulanmaz. */
  private static final Set<LedgerEntryType> PERSONNEL_FINANCE =
      EnumSet.of(
          LedgerEntryType.DRIVER_ADVANCE,
          LedgerEntryType.PER_DIEM,
          LedgerEntryType.BONUS,
          LedgerEntryType.GARNISHMENT,
          LedgerEntryType.DRIVER_DEDUCTION);

  private static final Set<String> PERSONNEL_FINANCE_READERS =
      Set.of("FINANCE_EMPLOYEE_VIEW", "FLEET_EDIT", "FINANCE_APPROVE", "FINANCE_PAYMENT_CREATE");

  /**
   * Oturumun görebileceği satır türleri: avans, harcırah ve prim yalnız personel carisi ({@code
   * FINANCE_EMPLOYEE_VIEW}) ya da avans listesi izinleriyle; oturumsuz sistem işi hepsini görür.
   */
  static Set<LedgerEntryType> visibleTypes() {
    Set<LedgerEntryType> types = EnumSet.allOf(LedgerEntryType.class);
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth != null
        && auth.getAuthorities().stream()
            .noneMatch(a -> PERSONNEL_FINANCE_READERS.contains(a.getAuthority()))) {
      types.removeAll(PERSONNEL_FINANCE);
    }
    return types;
  }

  @Transactional(readOnly = true)
  public DriverLedgerResponse ledger(
      UUID driverId, String type, LocalDate from, LocalDate to, Pageable pageable) {
    Set<LedgerEntryType> wanted = LedgerEntryType.parse(type);
    Period period = LedgerSupport.period(from, to, clock.today());
    Driver driver =
        drivers
            .findById(driverId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Sürücü bulunamadı."));
    scope.requireVisible(driver.getBranchId());
    List<LedgerEntry> all =
        LedgerSupport.collect(
            sources,
            visibleTypes(),
            source -> source.driverEntries(driverId, period.from(), period.to()));
    DriverLedgerSummaryResponse summary =
        summary(driver, period, all, fuel.driverAverages(List.of(driverId)).get(driverId));
    List<LedgerEntry> filtered = all.stream().filter(e -> wanted.contains(e.type())).toList();
    Page<LedgerEntryResponse> page = LedgerSupport.page(filtered, pageable);
    return new DriverLedgerResponse(
        summary,
        page.getContent(),
        page.getNumber(),
        page.getSize(),
        page.getTotalElements(),
        page.getTotalPages());
  }

  /**
   * Sürücü kümesinin döküm özetleri, {@link #ledger} başlığıyla aynı kaynaktan ve aynı kurallarla
   * (toplu rapor yolu): kaynak başına tek sorgu ve tek yakıt ortalaması sorgusu; sürücü sayısına
   * bağlı sorgu yoktur. Bilinmeyen sürücü 404, kapsam dışı sürücü 404 (tekil uçla aynı).
   */
  @Transactional(readOnly = true)
  public Map<UUID, DriverLedgerSummaryResponse> summaries(
      Collection<UUID> driverIds, LocalDate from, LocalDate to) {
    Period period = LedgerSupport.period(from, to, clock.today());
    Set<UUID> ids = new LinkedHashSet<>(driverIds);
    if (ids.isEmpty()) {
      return Map.of();
    }
    Map<UUID, Driver> known = new HashMap<>();
    drivers.findAllById(ids).forEach(d -> known.put(d.getId(), d));
    for (UUID id : ids) {
      Driver driver = known.get(id);
      if (driver == null) {
        throw new BusinessException(HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Sürücü bulunamadı.");
      }
      scope.requireVisible(driver.getBranchId());
    }
    Map<UUID, List<LedgerEntry>> byDriver = new HashMap<>();
    LedgerSupport.collect(
            sources,
            visibleTypes(),
            source -> source.driversEntries(ids, period.from(), period.to()))
        .stream()
        .filter(e -> e.driverId() != null)
        .forEach(e -> byDriver.computeIfAbsent(e.driverId(), k -> new ArrayList<>()).add(e));
    Map<UUID, BigDecimal> averages = fuel.driverAverages(ids);
    Map<UUID, DriverLedgerSummaryResponse> result = new LinkedHashMap<>();
    for (UUID id : ids) {
      result.put(
          id,
          summary(known.get(id), period, byDriver.getOrDefault(id, List.of()), averages.get(id)));
    }
    return result;
  }

  /** Başlık hesabı: tekil döküm ve toplu özet tek kuralı paylaşır. */
  private static DriverLedgerSummaryResponse summary(
      Driver driver, Period period, List<LedgerEntry> all, BigDecimal litersPer100Km) {
    List<LedgerEntry> trips =
        all.stream()
            .filter(e -> e.type() == LedgerEntryType.TRIP && !"CANCELLED".equals(e.status()))
            .toList();
    BigDecimal km =
        trips.stream()
            .map(LedgerEntry::km)
            .filter(k -> k != null)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal expense = LedgerSupport.expenseTotal(all);
    int count = trips.size();
    return new DriverLedgerSummaryResponse(
        driver.getId(),
        driver.getFullName(),
        period.from(),
        period.to(),
        count,
        km,
        count == 0 ? null : km.divide(BigDecimal.valueOf(count), SCALE, RoundingMode.HALF_UP),
        litersPer100Km,
        FinancialMask.value(expense),
        count == 0
            ? null
            : FinancialMask.value(
                expense.divide(BigDecimal.valueOf(count), SCALE, RoundingMode.HALF_UP)));
  }
}
