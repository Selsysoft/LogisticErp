package org.ece.blackrose.fleet.incident;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpenseKind;
import org.ece.blackrose.fleet.incident.IncidentTypes.IncidentType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/** P7-B4: sıralama beyaz listesi, indirimli ödeme yaklaşıyor işareti, tür → masraf türü. */
class FleetIncidentServiceTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 11, 23);

  @AfterEach
  void clear() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void siralamaYalnizBeyazListedenVarsayilanTariheGoreAzalan() {
    Pageable fallback =
        FleetIncidentService.sorted(PageRequest.of(1, 10, Sort.by("plate; drop table")));
    assertThat(fallback.getPageNumber()).isEqualTo(1);
    assertThat(fallback.getSort().stream().map(Sort.Order::getProperty).toList())
        .containsExactly("incidentDate", "id");
    assertThat(fallback.getSort().getOrderFor("incidentDate").isDescending()).isTrue();

    Pageable byDeadline =
        FleetIncidentService.sorted(PageRequest.of(0, 20, Sort.by("discountDeadline")));
    assertThat(byDeadline.getSort().getOrderFor("discountDeadline").isAscending()).isTrue();
    assertThat(FleetIncidentService.sorted(PageRequest.of(0, 5, Sort.by("date"))).getSort())
        .extracting(Sort.Order::getProperty)
        .containsExactly("incidentDate", "id");
  }

  @Test
  void tutarSiralamasiMaliIzinYoksaYokSayilir() {
    authenticate("FLEET_VIEW");
    assertThat(FleetIncidentService.sorted(PageRequest.of(0, 5, Sort.by("amount"))).getSort())
        .extracting(Sort.Order::getProperty)
        .containsExactly("incidentDate", "id");
    authenticate("FLEET_VIEW", "FINANCIAL_VIEW");
    assertThat(FleetIncidentService.sorted(PageRequest.of(0, 5, Sort.by("amount"))).getSort())
        .extracting(Sort.Order::getProperty)
        .containsExactly("amount", "id");
  }

  @Test
  void indirimliOdemeUcGunIcindeVeOdenmemisse() {
    assertThat(FleetIncidentService.dueSoon(incident(TODAY), TODAY)).isTrue();
    assertThat(FleetIncidentService.dueSoon(incident(TODAY.plusDays(3)), TODAY)).isTrue();
    assertThat(FleetIncidentService.dueSoon(incident(TODAY.plusDays(4)), TODAY)).isFalse();
    assertThat(FleetIncidentService.dueSoon(incident(TODAY.minusDays(1)), TODAY)).isFalse();
    assertThat(FleetIncidentService.dueSoon(incident(null), TODAY)).isFalse();
    FleetIncident paid = incident(TODAY.plusDays(1));
    paid.markPaid(TODAY);
    paid.markPaid(TODAY.plusDays(1));
    assertThat(paid.getPaidOn()).isEqualTo(TODAY);
    assertThat(FleetIncidentService.dueSoon(paid, TODAY)).isFalse();
    FleetIncident reversed = incident(TODAY.plusDays(1));
    reversed.reverse(TODAY);
    assertThat(reversed.isActive()).isFalse();
    assertThat(FleetIncidentService.dueSoon(reversed, TODAY)).isFalse();
  }

  @Test
  void cezaFineHasarVeKazaOnarimMasrafiUretir() {
    assertThat(IncidentType.TRAFFIC_FINE.expenseKind()).isEqualTo(ExpenseKind.FINE);
    assertThat(IncidentType.TOLL_EVASION.expenseKind()).isEqualTo(ExpenseKind.FINE);
    assertThat(IncidentType.ACCIDENT.expenseKind()).isEqualTo(ExpenseKind.REPAIR);
    assertThat(IncidentType.DAMAGE.expenseKind()).isEqualTo(ExpenseKind.REPAIR);
    assertThat(IncidentType.TOLL_EVASION.label()).isEqualTo("HGS kaçak geçiş");
  }

  private static FleetIncident incident(LocalDate deadline) {
    return new FleetIncident(
        UUID.randomUUID(),
        UUID.randomUUID(),
        new FleetIncident.Details(
            IncidentType.TRAFFIC_FINE,
            TODAY.minusDays(2),
            null,
            UUID.randomUUID(),
            null,
            Money.of("100", "TRY"),
            deadline,
            null,
            null),
        UUID.randomUUID());
  }

  private static void authenticate(String... authorities) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                "u",
                null,
                List.of(authorities).stream().map(SimpleGrantedAuthority::new).toList()));
  }
}
