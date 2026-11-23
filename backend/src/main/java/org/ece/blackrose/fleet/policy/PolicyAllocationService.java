package org.ece.blackrose.fleet.policy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.policy.PolicyTypes.PolicyStatus;
import org.ece.blackrose.fleet.policy.VehiclePolicyDtos.AllocationRow;
import org.ece.blackrose.fleet.policy.VehiclePolicyDtos.MonthAmount;
import org.ece.blackrose.fleet.policy.VehiclePolicyDtos.PolicyAllocationResponse;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Poliçe/MTV giderinin gün oranıyla aylara dağıtımı (P7-B6). Dağıtım sorguda hesaplanır, saklanmaz;
 * defter kaydı (ödeme tarihindeki tek masraf) dağıtımdan etkilenmez. Taban, masrafın TL
 * karşılığıdır (2 haneye yuvarlanır); her ay {@code tutar × aydaki gün / dönem günü}, yuvarlama
 * farkı dönemin son ayına yazılır. Fesihte dağıtım fesih gününde durur; kalan dönem ayrı döner.
 *
 * <p>Araç kârlılığı raporları {@link #monthly} ile kapsam ve maske uygulamadan aylık toplamı alır
 * (kapsamı çağıran uygular).
 */
@Service
public class PolicyAllocationService {

  static final int MIN_YEAR = 2000;
  static final int MAX_YEAR = 2100;
  private static final int SCALE = 2;

  /** Bir kaydın dağıtımı: aylık paylar, fesihte kalan tutar ve dönemi. */
  record Split(
      Map<YearMonth, BigDecimal> months,
      BigDecimal remaining,
      LocalDate remainingFrom,
      LocalDate remainingTo) {}

  private final VehiclePolicyRepository policies;
  private final VehicleRepository vehicles;
  private final BranchScopeService scope;

  public PolicyAllocationService(
      VehiclePolicyRepository policies, VehicleRepository vehicles, BranchScopeService scope) {
    this.policies = policies;
    this.vehicles = vehicles;
    this.scope = scope;
  }

  /** Uç: aracın yılı; iş yeri kapsamı ve mali maske uygulanır. */
  @Transactional(readOnly = true)
  public PolicyAllocationResponse forYear(UUID vehicleId, int year) {
    if (year < MIN_YEAR || year > MAX_YEAR) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "YEAR_INVALID", "Yıl 2000 ile 2100 arasında olmalıdır.");
    }
    Vehicle vehicle =
        vehicles
            .findById(vehicleId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "VEHICLE_NOT_FOUND", "Araç bulunamadı."));
    scope.requireVisible(vehicle.getBranchId());
    Set<UUID> allowed = scope.allowedOrNull();
    BigDecimal[] months = new BigDecimal[12];
    java.util.Arrays.fill(months, BigDecimal.ZERO);
    BigDecimal remainingTotal = BigDecimal.ZERO;
    List<AllocationRow> rows = new ArrayList<>();
    for (VehiclePolicy policy :
        policies.activeOverlapping(
            vehicleId, LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31), PolicyStatus.ACTIVE)) {
      if (allowed != null && !allowed.contains(policy.getBranchId())) {
        continue;
      }
      Split split = split(policy);
      BigDecimal inYear = BigDecimal.ZERO;
      for (Map.Entry<YearMonth, BigDecimal> e : split.months().entrySet()) {
        if (e.getKey().getYear() == year) {
          int index = e.getKey().getMonthValue() - 1;
          months[index] = months[index].add(e.getValue());
          inYear = inYear.add(e.getValue());
        }
      }
      if (split.remainingFrom() != null && split.remainingFrom().getYear() <= year) {
        remainingTotal = remainingTotal.add(split.remaining());
      }
      rows.add(
          new AllocationRow(
              policy.getId(),
              policy.getType(),
              policy.getPolicyNo(),
              policy.getStartDate(),
              policy.getEndDate(),
              policy.getTerminatedOn(),
              FinancialMask.value(policy.getTlAmount()),
              FinancialMask.value(inYear),
              split.remainingFrom(),
              split.remainingTo(),
              FinancialMask.value(split.remaining())));
    }
    List<MonthAmount> monthRows = new ArrayList<>();
    BigDecimal total = BigDecimal.ZERO;
    for (int i = 0; i < 12; i++) {
      monthRows.add(new MonthAmount(i + 1, FinancialMask.value(months[i])));
      total = total.add(months[i]);
    }
    return new PolicyAllocationResponse(
        vehicleId,
        year,
        monthRows,
        FinancialMask.value(total),
        FinancialMask.value(remainingTotal),
        rows);
  }

  /**
   * Rapor yardımcısı: aracın etkin kayıtlarının [{@code from}, {@code to}] aylarına düşen TL payı
   * (her ay anahtarı bulunur, payı yoksa sıfır). Kapsam ve maske uygulanmaz.
   */
  @Transactional(readOnly = true)
  public Map<YearMonth, BigDecimal> monthly(UUID vehicleId, YearMonth from, YearMonth to) {
    Map<YearMonth, BigDecimal> result = new TreeMap<>();
    for (YearMonth ym = from; !ym.isAfter(to); ym = ym.plusMonths(1)) {
      result.put(ym, BigDecimal.ZERO);
    }
    for (VehiclePolicy policy :
        policies.activeOverlapping(
            vehicleId, from.atDay(1), to.atEndOfMonth(), PolicyStatus.ACTIVE)) {
      split(policy)
          .months()
          .forEach((ym, amount) -> result.computeIfPresent(ym, (k, v) -> v.add(amount)));
    }
    return result;
  }

  static Split split(VehiclePolicy policy) {
    return split(
        policy.getStartDate(), policy.getEndDate(), policy.getTerminatedOn(), policy.getTlAmount());
  }

  /**
   * Dönem [start, end] tutarını aylara gün oranıyla böler. Fesih yoksa ya da dönem sonundaysa
   * yuvarlama farkı son aya yazılır (toplam = tutar); fesihte aylar fesih gününe kadardır, kalan
   * tutar (fark dahil) ayrı döner.
   */
  static Split split(LocalDate start, LocalDate end, LocalDate terminatedOn, BigDecimal amount) {
    BigDecimal total = amount.setScale(SCALE, RoundingMode.HALF_UP);
    BigDecimal periodDays = BigDecimal.valueOf(ChronoUnit.DAYS.between(start, end) + 1);
    LocalDate last = terminatedOn != null && terminatedOn.isBefore(end) ? terminatedOn : end;
    Map<YearMonth, BigDecimal> months = new LinkedHashMap<>();
    BigDecimal allocated = BigDecimal.ZERO;
    YearMonth lastMonth = YearMonth.from(last);
    for (YearMonth ym = YearMonth.from(start); !ym.isAfter(lastMonth); ym = ym.plusMonths(1)) {
      LocalDate from = start.isAfter(ym.atDay(1)) ? start : ym.atDay(1);
      LocalDate to = last.isBefore(ym.atEndOfMonth()) ? last : ym.atEndOfMonth();
      BigDecimal days = BigDecimal.valueOf(ChronoUnit.DAYS.between(from, to) + 1);
      BigDecimal share = total.multiply(days).divide(periodDays, SCALE, RoundingMode.HALF_UP);
      months.put(ym, share);
      allocated = allocated.add(share);
    }
    if (last.equals(end)) {
      months.merge(lastMonth, total.subtract(allocated), BigDecimal::add);
      return new Split(months, BigDecimal.ZERO.setScale(SCALE), null, null);
    }
    return new Split(months, total.subtract(allocated), last.plusDays(1), end);
  }
}
