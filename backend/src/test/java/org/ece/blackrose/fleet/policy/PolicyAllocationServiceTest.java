package org.ece.blackrose.fleet.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.fleet.policy.PolicyAllocationService.Split;
import org.ece.blackrose.fleet.policy.PolicyTypes.PolicyStatus;
import org.ece.blackrose.fleet.policy.PolicyTypes.PolicyType;
import org.ece.blackrose.fleet.policy.VehiclePolicyDtos.PolicyAllocationResponse;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/** P7-B6: gün oranıyla aylara dağıtım, yuvarlama son aya, fesihte kalan dönem, mali maske. */
class PolicyAllocationServiceTest {

  private final VehiclePolicyRepository policies = mock(VehiclePolicyRepository.class);
  private final VehicleRepository vehicles = mock(VehicleRepository.class);
  private final BranchScopeService scope = mock(BranchScopeService.class);
  private final PolicyAllocationService service =
      new PolicyAllocationService(policies, vehicles, scope);

  @AfterEach
  void clear() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void tamYilOnIkiAyaGunOraniylaToplamGidereEsitYuvarlamaSonAya() {
    Split split =
        PolicyAllocationService.split(
            LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), null, new BigDecimal("1000"));
    assertThat(split.months()).hasSize(12);
    assertThat(split.months().get(YearMonth.of(2026, 1))).isEqualByComparingTo("84.93");
    assertThat(split.months().get(YearMonth.of(2026, 2))).isEqualByComparingTo("76.71");
    assertThat(split.months().get(YearMonth.of(2026, 12))).isEqualByComparingTo("84.95");
    assertThat(sum(split.months())).isEqualByComparingTo("1000");
    assertThat(split.remaining()).isEqualByComparingTo("0");
    assertThat(split.remainingFrom()).isNull();
    assertThat(split.remainingTo()).isNull();
  }

  @Test
  void dovizliKusuratliTutarIkiHaneyeYuvarlanirToplamKorunur() {
    Split split =
        PolicyAllocationService.split(
            LocalDate.of(2026, 3, 15),
            LocalDate.of(2027, 3, 14),
            null,
            new BigDecimal("12345.6789"));
    assertThat(split.months()).hasSize(13);
    assertThat(sum(split.months())).isEqualByComparingTo("12345.68");
  }

  @Test
  void fesihteKalanDonemAyriSonGunFesihteKalanYok() {
    Split split =
        PolicyAllocationService.split(
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 12, 31),
            LocalDate.of(2026, 6, 30),
            new BigDecimal("1200"));
    assertThat(split.months()).hasSize(6);
    assertThat(sum(split.months())).isEqualByComparingTo("595.07");
    assertThat(split.remaining()).isEqualByComparingTo("604.93");
    assertThat(split.remainingFrom()).isEqualTo(LocalDate.of(2026, 7, 1));
    assertThat(split.remainingTo()).isEqualTo(LocalDate.of(2026, 12, 31));

    Split atEnd =
        PolicyAllocationService.split(
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 12, 31),
            LocalDate.of(2026, 12, 31),
            new BigDecimal("1200"));
    assertThat(sum(atEnd.months())).isEqualByComparingTo("1200");
    assertThat(atEnd.remainingFrom()).isNull();
  }

  @Test
  void raporYardimcisiAyAraliginiToplarKapsamYok() {
    UUID vehicle = UUID.randomUUID();
    when(policies.activeOverlapping(eq(vehicle), any(), any(), eq(PolicyStatus.ACTIVE)))
        .thenReturn(
            List.of(
                policy(vehicle, PolicyType.MTV, "2026-01-01", "2026-12-31", "365", null),
                policy(vehicle, PolicyType.CASCO, "2026-02-01", "2026-02-28", "28", null)));
    Map<YearMonth, BigDecimal> monthly =
        service.monthly(vehicle, YearMonth.of(2026, 2), YearMonth.of(2026, 3));
    assertThat(monthly).containsOnlyKeys(YearMonth.of(2026, 2), YearMonth.of(2026, 3));
    assertThat(monthly.get(YearMonth.of(2026, 2))).isEqualByComparingTo("56");
    assertThat(monthly.get(YearMonth.of(2026, 3))).isEqualByComparingTo("31");
  }

  @Test
  void yilSiniriVeAracYoksaHata() {
    assertThatThrownBy(() -> service.forYear(UUID.randomUUID(), 1999))
        .isInstanceOf(BusinessException.class)
        .hasFieldOrPropertyWithValue("code", "YEAR_INVALID");
    UUID missing = UUID.randomUUID();
    when(vehicles.findById(missing)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.forYear(missing, 2026))
        .isInstanceOf(BusinessException.class)
        .hasFieldOrPropertyWithValue("code", "VEHICLE_NOT_FOUND");
  }

  @Test
  void maliIzinYoksaTutarlarBosKapsamDisiPoliceSayilmaz() {
    UUID vehicle = UUID.randomUUID();
    org.ece.blackrose.fleet.domain.Vehicle entity =
        mock(org.ece.blackrose.fleet.domain.Vehicle.class);
    when(vehicles.findById(vehicle)).thenReturn(Optional.of(entity));
    UUID allowed = UUID.randomUUID();
    VehiclePolicy own = policy(vehicle, PolicyType.MTV, "2026-01-01", "2026-12-31", "365", allowed);
    VehiclePolicy foreign =
        policy(vehicle, PolicyType.CASCO, "2026-01-01", "2026-12-31", "1000", UUID.randomUUID());
    when(policies.activeOverlapping(eq(vehicle), any(), any(), eq(PolicyStatus.ACTIVE)))
        .thenReturn(List.of(own, foreign));
    when(scope.allowedOrNull()).thenReturn(Set.of(allowed));

    authenticate("FLEET_VIEW", "FINANCIAL_VIEW");
    PolicyAllocationResponse visible = service.forYear(vehicle, 2026);
    assertThat(visible.total()).isEqualByComparingTo("365");
    assertThat(visible.policies()).hasSize(1);

    authenticate("FLEET_VIEW");
    PolicyAllocationResponse masked = service.forYear(vehicle, 2026);
    assertThat(masked.total()).isNull();
    assertThat(masked.remainingTotal()).isNull();
    assertThat(masked.months().get(0).amount()).isNull();
    assertThat(masked.policies().get(0).allocatedInYear()).isNull();
    assertThat(masked.policies().get(0).tlAmount()).isNull();
  }

  private static VehiclePolicy policy(
      UUID vehicle, PolicyType type, String start, String end, String amount, UUID branch) {
    VehiclePolicy policy =
        new VehiclePolicy(
            UUID.randomUUID(),
            branch == null ? UUID.randomUUID() : branch,
            vehicle,
            new VehiclePolicy.Details(
                type,
                null,
                null,
                null,
                LocalDate.parse(start),
                LocalDate.parse(end),
                new Money(new BigDecimal(amount), "TRY"),
                LocalDate.parse(start),
                null),
            new BigDecimal(amount),
            UUID.randomUUID(),
            null);
    return policy;
  }

  private static BigDecimal sum(Map<YearMonth, BigDecimal> months) {
    return months.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  private static void authenticate(String... authorities) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                "u",
                null,
                java.util.Arrays.stream(authorities).map(SimpleGrantedAuthority::new).toList()));
  }
}
