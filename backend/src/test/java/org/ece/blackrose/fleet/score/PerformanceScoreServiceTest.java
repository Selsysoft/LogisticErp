package org.ece.blackrose.fleet.score;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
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
import org.ece.blackrose.common.error.BusinessException;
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
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.SaveThresholdsRequest;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.ScoreResponse;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.ThresholdsResponse;
import org.ece.blackrose.fleet.score.ScoreTypes.ScoreComponent;
import org.ece.blackrose.fleet.score.ScoreTypes.ScoreSubject;
import org.ece.blackrose.fleet.service.FleetInsightService;
import org.ece.blackrose.fleet.service.FleetRegistryService;
import org.ece.blackrose.fleet.service.FuelAllocationService;
import org.ece.blackrose.fleet.service.FuelAllocationService.LegFuel;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.tenant.TenantClock;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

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
  private final AuditService audit = mock(AuditService.class);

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
          audit);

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
    when(query.thresholds()).thenReturn(ScoreThresholds.DEFAULTS);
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
    when(query.thresholds()).thenReturn(ScoreThresholds.DEFAULTS);
    when(fuel.legFuel(anyCollection(), any(), any())).thenReturn(Map.of());

    var result = service.recalculateAll();

    assertThat(result.vehicles()).isEqualTo(1);
    assertThat(result.drivers()).isZero();
    verify(query).saveScore(ScoreSubject.VEHICLE, ownId, new BigDecimal("100.0"));
    verify(query).retireOthers(ScoreSubject.VEHICLE, Set.of(ownId));
    verify(query).retireOthers(ScoreSubject.DRIVER, Set.of());
  }

  @Test
  void thresholdsOutsideTheirRangeAreRejectedAndNothingIsWritten() {
    List<SaveThresholdsRequest> invalid =
        List.of(
            request(0, 500, 25, 20, 15, 40, "3"),
            request(1001, 500, 25, 20, 15, 40, "3"),
            request(30, 0, 25, 20, 15, 40, "3"),
            request(30, 20001, 25, 20, 15, 40, "3"),
            request(30, 500, -1, 20, 15, 40, "3"),
            request(30, 500, 101, 20, 15, 40, "3"),
            request(30, 500, 25, -1, 15, 40, "3"),
            request(30, 500, 25, 101, 15, 40, "3"),
            request(30, 500, 25, 20, 0, 40, "3"),
            request(30, 500, 25, 20, 101, 40, "3"),
            request(30, 500, 25, 20, 15, 0, "3"),
            request(30, 500, 25, 20, 15, 501, "3"),
            request(30, 500, 25, 20, 15, 40, "0"),
            request(30, 500, 25, 20, 15, 40, "1000.01"),
            request(30, 500, 25, 20, 15, 40, "1.005"));
    for (SaveThresholdsRequest request : invalid) {
      assertThatThrownBy(() -> service.saveThresholds(request))
          .as(request.toString())
          .isInstanceOfSatisfying(
              BusinessException.class,
              e -> {
                assertThat(e.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
                assertThat(e.getCode()).isEqualTo("SCORE_THRESHOLD_RANGE");
              });
    }
    verify(query, never()).saveThresholds(any(), any());
    verify(audit, never()).record(any(), any(), any());
  }

  @Test
  void savedThresholdsAreAuditedAndScoresRecalculated() {
    when(clock.today()).thenReturn(TODAY);
    when(vehicles.findAll()).thenReturn(List.of());
    when(query.weights()).thenReturn(Map.of());
    ScoreThresholds next = new ScoreThresholds(10, 300, 50, 10, 30, 80, new BigDecimal("6"));
    when(query.thresholds()).thenReturn(next);

    ThresholdsResponse saved = service.saveThresholds(request(10, 300, 50, 10, 30, 80, "6"));

    verify(query).saveThresholds(eq(next), any());
    verify(audit)
        .record(
            eq(AuditEvent.FLEET_SETTINGS_UPDATED),
            eq("PERFORMANCE_SCORE_THRESHOLDS"),
            eq(
                "tripTarget=10 longHaulKm=300 documentPenalty=50 incidentPenalty=10"
                    + " ageZeroYears=30 fuelZeroPercent=80 repairZeroTlPerKm=6"));
    verify(query).retireOthers(ScoreSubject.VEHICLE, Set.of());
    assertThat(saved.tripTarget()).isEqualTo(10);
    assertThat(saved.repairZeroTlPerKm()).isEqualByComparingTo("6");
  }

  private static SaveThresholdsRequest request(
      int trip, int km, int document, int incident, int age, int fuel, String repair) {
    return new SaveThresholdsRequest(
        trip, km, document, incident, age, fuel, new BigDecimal(repair));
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
