package org.ece.blackrose.fleet.score;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.fleet.domain.FleetSettings;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;
import org.ece.blackrose.fleet.domain.FleetTypes.Ownership;
import org.ece.blackrose.fleet.domain.FleetTypes.SubjectType;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleKind;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.FleetSettingsRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.ComponentResponse;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.ScoreResponse;
import org.ece.blackrose.fleet.score.ScoreTypes.ScoreComponent;
import org.ece.blackrose.fleet.score.ScoreTypes.ScoreSubject;
import org.ece.blackrose.fleet.service.FleetInsightService;
import org.ece.blackrose.fleet.service.FleetRegistryService;
import org.ece.blackrose.fleet.service.FuelAllocationService;
import org.ece.blackrose.fleet.service.FuelAllocationService.LegFuel;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.tenant.TenantClock;
import org.junit.jupiter.api.Test;

/** Yakıt sapması ve onarım/km bileşenleri bilinen veriyle (IT'de yakıt verisi kurulmaz). */
class PerformanceScoreServiceTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 11, 29);

  private final PerformanceScoreQuery query = mock(PerformanceScoreQuery.class);
  private final VehicleRepository vehicles = mock(VehicleRepository.class);
  private final FleetRegistryService registry = mock(FleetRegistryService.class);
  private final FleetInsightService insights = mock(FleetInsightService.class);
  private final FleetSettingsRepository settings = mock(FleetSettingsRepository.class);
  private final FuelAllocationService fuel = mock(FuelAllocationService.class);
  private final TenantClock clock = mock(TenantClock.class);

  private final PerformanceScoreService service =
      new PerformanceScoreService(
          query,
          mock(DriverRepository.class),
          vehicles,
          registry,
          insights,
          settings,
          fuel,
          clock,
          mock(AuditService.class));

  @Test
  void fuelDeviationComparesWithTheSameKindAndRepairCostIsPerKm() {
    Vehicle heavy = vehicle(VehicleKind.TRUCK, Ownership.OWNED, null);
    Vehicle frugal = vehicle(VehicleKind.TRUCK, Ownership.LEASED, null);
    Vehicle market = vehicle(VehicleKind.TRUCK, Ownership.SUBCONTRACTED, null);
    UUID heavyId = heavy.getId();
    UUID frugalId = frugal.getId();
    when(clock.today()).thenReturn(TODAY);
    when(registry.getVehicle(heavyId)).thenReturn(heavy);
    when(vehicles.findAll()).thenReturn(List.of(heavy, frugal, market));
    FleetSettings fleetSettings = mock(FleetSettings.class);
    when(fleetSettings.getRequiredVehicleDocuments())
        .thenReturn(Set.of(DocumentType.INSPECTION, DocumentType.REGISTRATION));
    when(settings.findById(FleetSettings.SINGLETON_ID)).thenReturn(Optional.of(fleetSettings));
    when(insights.documentIssues(
            eq(SubjectType.VEHICLE), anyCollection(), eq(DocumentType.INSPECTION), eq(TODAY)))
        .thenReturn(Map.of(heavyId, "EXPIRED:INSPECTION"));
    Map<ScoreComponent, Integer> weights = new EnumMap<>(ScoreComponent.class);
    for (ScoreComponent component : ScoreComponent.values()) {
      weights.put(component, 20);
    }
    when(query.weights()).thenReturn(weights);
    UUID legHeavy = UUID.randomUUID();
    UUID legFrugal = UUID.randomUUID();
    UUID orphan = UUID.randomUUID();
    when(fuel.legFuel(anyCollection(), any(), any()))
        .thenReturn(
            Map.of(
                legHeavy, new LegFuel(new BigDecimal("400"), new BigDecimal("1000")),
                legFrugal, new LegFuel(new BigDecimal("200"), new BigDecimal("1000")),
                orphan, new LegFuel(new BigDecimal("50"), new BigDecimal("100"))));
    when(query.legVehicles(anyCollection()))
        .thenReturn(Map.of(legHeavy, heavyId, legFrugal, frugalId));
    when(query.repairTl(anyList(), any(), any()))
        .thenReturn(Map.of(heavyId, new BigDecimal("1500")));
    when(query.tripKm(anyList(), any())).thenReturn(Map.of(heavyId, new BigDecimal("1000")));

    ScoreResponse score = service.vehicleScore(heavyId);

    // 40 L/100 km, tür ortalaması (400+200)/2000 = 30: %33,3 fazla → 100 - 83,3 = 16,7.
    ComponentResponse fuelLine = line(score, ScoreComponent.FUEL_DEVIATION);
    assertThat(fuelLine.subScore()).isEqualByComparingTo("16.7");
    assertThat(fuelLine.rawValue()).isEqualTo("40 L/100 km (tür ortalaması 30)");
    ComponentResponse repair = line(score, ScoreComponent.REPAIR_COST);
    assertThat(repair.subScore()).isEqualByComparingTo("50");
    assertThat(repair.rawValue()).isEqualTo("1.5 TL/km (1000 km)");
    // Ruhsat süresiz olduğundan aranmaz; yalnız muayene sorunu sayılır.
    ComponentResponse documents = line(score, ScoreComponent.VEHICLE_DOCUMENTS);
    assertThat(documents.subScore()).isEqualByComparingTo("75");
    assertThat(documents.rawValue()).isEqualTo("1 sorun: EXPIRED:INSPECTION");
    assertThat(line(score, ScoreComponent.AGE).noData()).isTrue();
    // (16,7 + 50 + 75) / 3 = 47,2
    assertThat(score.score()).isEqualByComparingTo("47.2");
    assertThat(score.periodFrom()).isEqualTo(TODAY.minusMonths(6));
  }

  @Test
  void recalculationStoresOwnVehiclesAndRetiresTheRest() {
    Vehicle own = vehicle(VehicleKind.VAN, Ownership.OWNED, null);
    Vehicle carrierLinked = vehicle(VehicleKind.VAN, Ownership.OWNED, UUID.randomUUID());
    UUID ownId = own.getId();
    when(clock.today()).thenReturn(TODAY);
    when(vehicles.findAll()).thenReturn(List.of(own, carrierLinked));
    FleetSettings fleetSettings = mock(FleetSettings.class);
    when(fleetSettings.getRequiredVehicleDocuments()).thenReturn(Set.of());
    when(settings.findById(FleetSettings.SINGLETON_ID)).thenReturn(Optional.of(fleetSettings));
    when(query.weights()).thenReturn(Map.of(ScoreComponent.VEHICLE_DOCUMENTS, 10));
    when(fuel.legFuel(anyCollection(), any(), any())).thenReturn(Map.of());

    var result = service.recalculateAll();

    assertThat(result.vehicles()).isEqualTo(1);
    assertThat(result.drivers()).isZero();
    verify(query).saveScore(ScoreSubject.VEHICLE, ownId, new BigDecimal("100.0"));
    verify(query).retireOthers(ScoreSubject.VEHICLE, Set.of(ownId));
    verify(query).retireOthers(ScoreSubject.DRIVER, Set.of());
  }

  private static Vehicle vehicle(VehicleKind kind, Ownership ownership, UUID carrier) {
    Vehicle vehicle = mock(Vehicle.class);
    UUID id = UUID.randomUUID();
    when(vehicle.getId()).thenReturn(id);
    when(vehicle.getKind()).thenReturn(kind);
    when(vehicle.getOwnership()).thenReturn(ownership);
    when(vehicle.getCarrierAccountId()).thenReturn(carrier);
    when(vehicle.getPlate()).thenReturn("34TS" + kind.ordinal());
    // Mockito sarmalayıcı sayıya 0 döner; model yılı ve değerlendirme girilmemiş.
    when(vehicle.getModelYear()).thenReturn(null);
    when(vehicle.getConditionRating()).thenReturn(null);
    return vehicle;
  }

  private static ComponentResponse line(ScoreResponse score, ScoreComponent component) {
    return score.components().stream()
        .filter(c -> c.component() == component)
        .findFirst()
        .orElseThrow();
  }
}
