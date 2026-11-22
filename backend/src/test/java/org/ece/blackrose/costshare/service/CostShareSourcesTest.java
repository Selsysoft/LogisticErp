package org.ece.blackrose.costshare.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.costshare.domain.CostShareTypes.SourceType;
import org.ece.blackrose.driverapp.repository.DriverAppRepositories.DriverExpenseRepository;
import org.ece.blackrose.finance.repository.ExpenseRepositories.ExpenseRepository;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleExpenseRepository;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.TripCostStatus;
import org.ece.blackrose.shipment.domain.TripCost;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.TripCostRepository;
import org.ece.blackrose.tenant.TenantClock;
import org.junit.jupiter.api.Test;

/** Tarihsiz sefer giderinin pay tarihi kiracı saatiyle bugündür (JVM saat dilimi değil). */
class CostShareSourcesTest {

  @Test
  void undatedTripCostUsesTenantToday() {
    TripCostRepository costs = mock(TripCostRepository.class);
    ShipmentRepository shipments = mock(ShipmentRepository.class);
    TenantClock clock = mock(TenantClock.class);
    LocalDate tenantToday = LocalDate.of(2026, 1, 2);
    when(clock.today()).thenReturn(tenantToday);

    UUID costId = UUID.randomUUID();
    UUID shipmentId = UUID.randomUUID();
    TripCost cost = mock(TripCost.class);
    when(cost.getId()).thenReturn(costId);
    when(cost.getShipmentId()).thenReturn(shipmentId);
    when(cost.getStatus()).thenReturn(TripCostStatus.OPEN);
    when(cost.getKind()).thenReturn(CostKind.FUEL);
    when(cost.getMoney()).thenReturn(new Money(new BigDecimal("10"), "TRY"));
    when(costs.findById(costId)).thenReturn(Optional.of(cost));
    Shipment shipment = mock(Shipment.class);
    when(shipment.getId()).thenReturn(shipmentId);
    when(shipments.findById(shipmentId)).thenReturn(Optional.of(shipment));

    CostShareSources sources =
        new CostShareSources(
            costs,
            shipments,
            mock(VehicleExpenseRepository.class),
            mock(DriverExpenseRepository.class),
            mock(ExpenseRepository.class),
            mock(CompanyResolver.class),
            mock(ExchangeRateService.class),
            clock);

    assertThat(sources.resolve(SourceType.TRIP_COST, costId).date()).isEqualTo(tenantToday);
  }
}
