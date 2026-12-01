package org.ece.blackrose.fleet.score;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.FleetSettings;
import org.ece.blackrose.fleet.domain.FleetTypes;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;
import org.ece.blackrose.fleet.domain.FleetTypes.DriverStatus;
import org.ece.blackrose.fleet.domain.FleetTypes.Ownership;
import org.ece.blackrose.fleet.domain.FleetTypes.SubjectType;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleKind;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.FleetSettingsRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.score.PerformanceScoreCalculator.Line;
import org.ece.blackrose.fleet.score.PerformanceScoreCalculator.Part;
import org.ece.blackrose.fleet.score.PerformanceScoreCalculator.Result;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.ComponentResponse;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.ConditionRequest;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.ConditionResponse;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.RecalculationResponse;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.SaveThresholdsRequest;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.SaveWeightsRequest;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.ScoreResponse;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.ThresholdsResponse;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.WeightItem;
import org.ece.blackrose.fleet.score.PerformanceScoreDtos.WeightResponse;
import org.ece.blackrose.fleet.score.PerformanceScoreQuery.DriverTrips;
import org.ece.blackrose.fleet.score.PerformanceScoreQuery.ExpenseDecisions;
import org.ece.blackrose.fleet.score.ScoreTypes.ScoreComponent;
import org.ece.blackrose.fleet.score.ScoreTypes.ScoreSubject;
import org.ece.blackrose.fleet.service.FleetInsightService;
import org.ece.blackrose.fleet.service.FleetRegistryService;
import org.ece.blackrose.fleet.service.FuelAllocationService;
import org.ece.blackrose.fleet.service.FuelAllocationService.LegFuel;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sürücü ve araç performans puanı (P10-B6, 4.4–4.8, R.40). Dönem son 6 aydır; yalnız firmanın kendi
 * sürücüleri (ayrılanlar hariç) ve araçları (taşeron/piyasa aracı hariç) puanlanır. Puan her gece
 * ve elle "yeniden hesapla" ile {@code performance_score}'a yazılır (liste ve öneri sırası için);
 * döküm her istekte güncel veriyle hesaplanır. Veri olmayan bileşen nötrdür: ağırlığı diğerlerine
 * dağıtılır, dökümde "veri yok" yazar.
 */
@Service
public class PerformanceScoreService {

  static final int PERIOD_MONTHS = 6;
  private static final BigDecimal HUNDRED = new BigDecimal("100");
  private static final BigDecimal REPAIR_MAX = new BigDecimal("1000");

  private final PerformanceScoreQuery query;
  private final DriverRepository drivers;
  private final VehicleRepository vehicles;
  private final FleetRegistryService registry;
  private final FleetInsightService insights;
  private final FleetSettingsRepository settings;
  private final FuelAllocationService fuel;
  private final TenantClock clock;
  private final AuditService audit;

  public PerformanceScoreService(
      PerformanceScoreQuery query,
      DriverRepository drivers,
      VehicleRepository vehicles,
      FleetRegistryService registry,
      FleetInsightService insights,
      FleetSettingsRepository settings,
      FuelAllocationService fuel,
      TenantClock clock,
      AuditService audit) {
    this.query = query;
    this.drivers = drivers;
    this.vehicles = vehicles;
    this.registry = registry;
    this.insights = insights;
    this.settings = settings;
    this.fuel = fuel;
    this.clock = clock;
    this.audit = audit;
  }

  @Schema(name = "ScorePeriod")
  private record Period(LocalDate from, LocalDate to) {}

  // --- okuma

  /** Sürücü puanı ve dökümü; iş yeri kapsamı dışındaki sürücü bulunamaz. */
  @Transactional(readOnly = true)
  public ScoreResponse driverScore(UUID driverId) {
    Driver driver = registry.getDriver(driverId);
    Period period = period();
    Result result =
        driverResults(List.of(driver), period, query.weights(), query.thresholds())
            .get(driver.getId());
    return response(ScoreSubject.DRIVER, driver.getId(), driver.getFullName(), period, result);
  }

  /** Araç puanı ve dökümü; taşeron/piyasa aracı puanlanmaz (422). */
  @Transactional(readOnly = true)
  public ScoreResponse vehicleScore(UUID vehicleId) {
    Vehicle vehicle = registry.getVehicle(vehicleId);
    if (!isOwn(vehicle)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "SCORE_OWN_VEHICLE_ONLY",
          "Yalnız firmanın kendi araçları puanlanır.");
    }
    Period period = period();
    Result result =
        vehicleResults(List.of(vehicle), ownVehicles(), period, query.weights(), query.thresholds())
            .get(vehicle.getId());
    return response(ScoreSubject.VEHICLE, vehicle.getId(), vehicle.getPlate(), period, result);
  }

  /** Son hesaplanan puanlar (liste ve öneri için); hesaplanmamış ya da verisiz olan yoktur. */
  @Transactional(readOnly = true)
  public Map<UUID, BigDecimal> storedScores(ScoreSubject subject, Collection<UUID> ids) {
    return query.scores(subject, ids);
  }

  @Transactional(readOnly = true)
  public List<WeightResponse> weights() {
    Map<ScoreComponent, Integer> weights = query.weights();
    List<WeightResponse> result = new ArrayList<>();
    for (ScoreComponent component : ScoreComponent.values()) {
      result.add(
          new WeightResponse(
              component,
              component.subject(),
              component.label(),
              weights.getOrDefault(component, 0)));
    }
    return result;
  }

  @Transactional(readOnly = true)
  public ThresholdsResponse thresholds() {
    return ThresholdsResponse.of(query.thresholds());
  }

  // --- yazma

  /**
   * Ağırlıkları yazar ve puanları hemen yeniden hesaplar. Bir konunun (sürücü/araç) tüm ağırlıkları
   * sıfır olamaz.
   */
  @Transactional
  public List<WeightResponse> saveWeights(SaveWeightsRequest request) {
    Map<ScoreComponent, Integer> next = new EnumMap<>(query.weights());
    Set<ScoreComponent> seen = EnumSet.noneOf(ScoreComponent.class);
    for (WeightItem item : request.weights()) {
      if (!seen.add(item.component())) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "SCORE_WEIGHT_DUPLICATE",
            "Bir bileşenin ağırlığı bir kez verilir: " + item.component());
      }
      next.put(item.component(), item.weight());
    }
    for (ScoreSubject subject : ScoreSubject.values()) {
      int total =
          next.entrySet().stream()
              .filter(e -> e.getKey().subject() == subject)
              .mapToInt(Map.Entry::getValue)
              .sum();
      if (total == 0) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "SCORE_WEIGHTS_ZERO",
            "Sürücü ve araç bileşenlerinden en az birinin ağırlığı sıfırdan büyük olmalı.");
      }
    }
    String actor = AuthenticatedUser.current().map(AuthenticatedUser::email).orElse("system");
    for (WeightItem item : request.weights()) {
      query.saveWeight(item.component(), item.weight(), actor);
    }
    audit.record(
        AuditEvent.FLEET_SETTINGS_UPDATED,
        "PERFORMANCE_SCORE_WEIGHTS",
        request.weights().stream()
            .map(item -> item.component() + "=" + item.weight())
            .collect(Collectors.joining(" ")));
    recalculate(next, query.thresholds());
    return weights();
  }

  /**
   * Eşikleri yazar (D-27), denetim olayı bırakır ve puanları hemen yeniden hesaplar. Aralık dışı
   * değer 422 {@code SCORE_THRESHOLD_RANGE}; hiçbir şey yazılmaz.
   */
  @Transactional
  public ThresholdsResponse saveThresholds(SaveThresholdsRequest request) {
    range("tripTarget", request.tripTarget(), 1, 1000);
    range("longHaulKm", request.longHaulKm(), 1, 20000);
    range("documentPenalty", request.documentPenalty(), 0, 100);
    range("incidentPenalty", request.incidentPenalty(), 0, 100);
    range("ageZeroYears", request.ageZeroYears(), 1, 100);
    range("fuelZeroPercent", request.fuelZeroPercent(), 1, 500);
    BigDecimal repair = request.repairZeroTlPerKm();
    if (repair.signum() <= 0
        || repair.compareTo(REPAIR_MAX) > 0
        || repair.stripTrailingZeros().scale() > 2) {
      throw thresholdRange("repairZeroTlPerKm", "0 – 1000 (en çok iki ondalık)");
    }
    ScoreThresholds next =
        new ScoreThresholds(
            request.tripTarget(),
            request.longHaulKm(),
            request.documentPenalty(),
            request.incidentPenalty(),
            request.ageZeroYears(),
            request.fuelZeroPercent(),
            repair);
    String actor = AuthenticatedUser.current().map(AuthenticatedUser::email).orElse("system");
    query.saveThresholds(next, actor);
    audit.record(
        AuditEvent.FLEET_SETTINGS_UPDATED,
        "PERFORMANCE_SCORE_THRESHOLDS",
        "tripTarget=%d longHaulKm=%d documentPenalty=%d incidentPenalty=%d ageZeroYears=%d fuelZeroPercent=%d repairZeroTlPerKm=%s"
            .formatted(
                next.tripTarget(),
                next.longHaulKm(),
                next.documentPenalty(),
                next.incidentPenalty(),
                next.ageZeroYears(),
                next.fuelZeroPercent(),
                plain(repair)));
    recalculate(query.weights(), next);
    return ThresholdsResponse.of(query.thresholds());
  }

  private static void range(String field, int value, int min, int max) {
    if (value < min || value > max) {
      throw thresholdRange(field, min + " – " + max);
    }
  }

  private static BusinessException thresholdRange(String field, String range) {
    return new BusinessException(
        HttpStatus.UNPROCESSABLE_ENTITY,
        "SCORE_THRESHOLD_RANGE",
        "Eşik aralık dışında: " + field + " (" + range + ").");
  }

  /** Kiracının tüm puanlarını yeniden hesaplar (gece işi ve elle tetikleme). */
  @Transactional
  public RecalculationResponse recalculateAll() {
    return recalculate(query.weights(), query.thresholds());
  }

  /** Araç kartında fiziki durum değerlendirmesi (1–5) ve tarihi. */
  @Transactional
  public ConditionResponse rateCondition(UUID vehicleId, ConditionRequest request) {
    if ((request.rating() == null) != (request.ratedOn() == null)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "CONDITION_DATE_REQUIRED",
          "Değerlendirme ve tarihi birlikte girilir.");
    }
    if (request.ratedOn() != null && request.ratedOn().isAfter(clock.today())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "CONDITION_DATE_FUTURE",
          "Değerlendirme tarihi ileri bir tarih olamaz.");
    }
    Vehicle vehicle = registry.getVehicle(vehicleId);
    vehicle.rateCondition(request.rating(), request.ratedOn());
    return new ConditionResponse(
        vehicle.getId(), vehicle.getConditionRating(), vehicle.getConditionRatedOn());
  }

  private RecalculationResponse recalculate(
      Map<ScoreComponent, Integer> weights, ScoreThresholds thresholds) {
    Period period = period();
    List<Driver> activeDrivers =
        drivers.findAll().stream().filter(d -> d.getStatus() != DriverStatus.LEFT).toList();
    Map<UUID, Result> driverResults = driverResults(activeDrivers, period, weights, thresholds);
    driverResults.forEach((id, r) -> query.saveScore(ScoreSubject.DRIVER, id, r.score()));
    query.retireOthers(ScoreSubject.DRIVER, driverResults.keySet());

    List<Vehicle> own = ownVehicles();
    Map<UUID, Result> vehicleResults = vehicleResults(own, own, period, weights, thresholds);
    vehicleResults.forEach((id, r) -> query.saveScore(ScoreSubject.VEHICLE, id, r.score()));
    query.retireOthers(ScoreSubject.VEHICLE, vehicleResults.keySet());
    return new RecalculationResponse(driverResults.size(), vehicleResults.size());
  }

  // --- hesap

  private Map<UUID, Result> driverResults(
      List<Driver> targets,
      Period period,
      Map<ScoreComponent, Integer> weights,
      ScoreThresholds thresholds) {
    Map<UUID, Result> result = new HashMap<>();
    if (targets.isEmpty()) {
      return result;
    }
    List<UUID> ids = targets.stream().map(Driver::getId).toList();
    Map<UUID, DriverTrips> trips = query.driverTrips(ids, period.from(), thresholds.longHaulKm());
    Map<UUID, ExpenseDecisions> expenses = query.expenseDecisions(ids, period.from(), period.to());
    Map<UUID, Integer> incidents = query.incidents(ids, period.from(), period.to());
    Map<UUID, List<String>> documents =
        documentIssues(SubjectType.DRIVER, ids, requiredDocuments(SubjectType.DRIVER));
    for (UUID id : ids) {
      DriverTrips t = trips.getOrDefault(id, new DriverTrips(0, 0, 0, 0));
      ExpenseDecisions e = expenses.getOrDefault(id, new ExpenseDecisions(0, 0));
      int incidentCount = incidents.getOrDefault(id, 0);
      List<String> issues = documents.getOrDefault(id, List.of());
      List<Part> parts =
          List.of(
              new Part(
                  ScoreComponent.ON_TIME,
                  t.onTime() + "/" + t.measured() + " sefer zamanında",
                  PerformanceScoreCalculator.onTime(t.measured(), t.onTime())),
              new Part(
                  ScoreComponent.TRIP_COUNT,
                  t.trips() + " sefer",
                  PerformanceScoreCalculator.tripCount(t.trips(), thresholds)),
              new Part(
                  ScoreComponent.LONG_HAUL,
                  t.longHaul() + "/" + t.trips() + " uzun yol/uluslararası",
                  PerformanceScoreCalculator.longHaul(t.trips(), t.longHaul())),
              new Part(
                  ScoreComponent.EXPENSE_REJECTION,
                  e.rejected() + "/" + e.decided() + " masraf reddedildi",
                  PerformanceScoreCalculator.expenseRejection(e.decided(), e.rejected())),
              new Part(
                  ScoreComponent.DRIVER_DOCUMENTS,
                  documentsRaw(issues),
                  PerformanceScoreCalculator.documents(issues.size(), thresholds)),
              new Part(
                  ScoreComponent.INCIDENTS,
                  incidentCount + " ceza/hasar",
                  PerformanceScoreCalculator.incidents(incidentCount, thresholds)));
      result.put(id, PerformanceScoreCalculator.driver(parts, weights, t.trips()));
    }
    return result;
  }

  private Map<UUID, Result> vehicleResults(
      List<Vehicle> targets,
      List<Vehicle> fleet,
      Period period,
      Map<ScoreComponent, Integer> weights,
      ScoreThresholds thresholds) {
    Map<UUID, Result> result = new HashMap<>();
    if (targets.isEmpty()) {
      return result;
    }
    List<UUID> ids = targets.stream().map(Vehicle::getId).toList();
    Map<UUID, BigDecimal> repair = query.repairTl(ids, period.from(), period.to());
    Map<UUID, BigDecimal> km = query.tripKm(ids, period.from());
    Map<UUID, List<String>> documents = vehicleDocumentIssues(targets);
    FuelRates rates = fuelRates(fleet, period);
    int year = clock.today().getYear();
    for (Vehicle vehicle : targets) {
      UUID id = vehicle.getId();
      List<String> issues = documents.getOrDefault(id, List.of());
      BigDecimal rate = rates.byVehicle().get(id);
      BigDecimal average = rates.byKind().get(vehicle.getKind());
      BigDecimal repairTl = repair.getOrDefault(id, BigDecimal.ZERO);
      BigDecimal tripKm = km.get(id);
      List<Part> parts =
          List.of(
              new Part(
                  ScoreComponent.AGE,
                  vehicle.getModelYear() == null
                      ? null
                      : vehicle.getModelYear()
                          + " model ("
                          + Math.max(0, year - vehicle.getModelYear())
                          + " yaş)",
                  PerformanceScoreCalculator.age(vehicle.getModelYear(), year, thresholds)),
              new Part(
                  ScoreComponent.CONDITION,
                  vehicle.getConditionRating() == null
                      ? null
                      : vehicle.getConditionRating() + "/5 (" + vehicle.getConditionRatedOn() + ")",
                  PerformanceScoreCalculator.condition(vehicle.getConditionRating())),
              new Part(
                  ScoreComponent.FUEL_DEVIATION,
                  rate == null || average == null
                      ? null
                      : plain(rate) + " L/100 km (tür ortalaması " + plain(average) + ")",
                  PerformanceScoreCalculator.fuelDeviation(rate, average, thresholds)),
              new Part(
                  ScoreComponent.REPAIR_COST,
                  tripKm == null || tripKm.signum() <= 0
                      ? null
                      : plain(repairTl.divide(tripKm, 2, RoundingMode.HALF_UP))
                          + " TL/km ("
                          + plain(tripKm)
                          + " km)",
                  PerformanceScoreCalculator.repairCost(repairTl, tripKm, thresholds)),
              new Part(
                  ScoreComponent.VEHICLE_DOCUMENTS,
                  documentsRaw(issues),
                  PerformanceScoreCalculator.documents(issues.size(), thresholds)));
      result.put(id, PerformanceScoreCalculator.combine(parts, weights));
    }
    return result;
  }

  @Schema(name = "ScoreFuelRates")
  private record FuelRates(Map<UUID, BigDecimal> byVehicle, Map<VehicleKind, BigDecimal> byKind) {}

  /**
   * Seferlere düşen depo paylarından araç başına L/100 km ve aynı türdeki araçların km ağırlıklı
   * ortalaması (P7-B2 paylaştırması yeniden kullanılır; sefer dışı yakıt sayılmaz).
   */
  private FuelRates fuelRates(List<Vehicle> fleet, Period period) {
    Map<UUID, VehicleKind> kinds = new HashMap<>();
    fleet.forEach(v -> kinds.put(v.getId(), v.getKind()));
    Map<UUID, LegFuel> legs = fuel.legFuel(kinds.keySet(), period.from(), period.to());
    Map<UUID, UUID> legVehicle = query.legVehicles(legs.keySet());
    Map<UUID, BigDecimal[]> perVehicle = new HashMap<>();
    legs.forEach(
        (legId, share) -> {
          UUID vehicleId = legVehicle.get(legId);
          if (vehicleId != null && kinds.containsKey(vehicleId)) {
            BigDecimal[] sum =
                perVehicle.computeIfAbsent(
                    vehicleId, id -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
            sum[0] = sum[0].add(share.liters());
            sum[1] = sum[1].add(share.km());
          }
        });
    Map<UUID, BigDecimal> byVehicle = new HashMap<>();
    Map<VehicleKind, BigDecimal[]> perKind = new EnumMap<>(VehicleKind.class);
    perVehicle.forEach(
        (vehicleId, sum) -> {
          if (sum[1].signum() > 0) {
            byVehicle.put(vehicleId, per100(sum[0], sum[1]));
            BigDecimal[] kindSum =
                perKind.computeIfAbsent(
                    kinds.get(vehicleId), k -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
            kindSum[0] = kindSum[0].add(sum[0]);
            kindSum[1] = kindSum[1].add(sum[1]);
          }
        });
    Map<VehicleKind, BigDecimal> byKind = new EnumMap<>(VehicleKind.class);
    perKind.forEach((kind, sum) -> byKind.put(kind, per100(sum[0], sum[1])));
    return new FuelRates(byVehicle, byKind);
  }

  private Set<DocumentType> requiredDocuments(SubjectType subject) {
    FleetSettings current = settings.findById(FleetSettings.SINGLETON_ID).orElseThrow();
    return expiring(
        subject == SubjectType.VEHICLE
            ? current.getRequiredVehicleDocuments()
            : current.getRequiredDriverDocuments());
  }

  /** Süresiz belgenin (ruhsat) bitişi yoktur; süre sapması aranmaz. */
  private static Set<DocumentType> expiring(Set<DocumentType> types) {
    Set<DocumentType> required = EnumSet.noneOf(DocumentType.class);
    required.addAll(types);
    required.removeAll(FleetTypes.OPEN_ENDED_DOCUMENTS);
    return required;
  }

  /** Araç belge sorunları; dorse kendi zorunlu kümesine bakar (Paket 15 K3). */
  private Map<UUID, List<String>> vehicleDocumentIssues(List<Vehicle> targets) {
    FleetSettings current = settings.findById(FleetSettings.SINGLETON_ID).orElseThrow();
    List<UUID> trailers =
        targets.stream()
            .filter(v -> v.getKind() == VehicleKind.TRAILER)
            .map(Vehicle::getId)
            .toList();
    List<UUID> others =
        targets.stream()
            .filter(v -> v.getKind() != VehicleKind.TRAILER)
            .map(Vehicle::getId)
            .toList();
    Map<UUID, List<String>> result = new HashMap<>();
    if (!others.isEmpty()) {
      result.putAll(
          documentIssues(
              SubjectType.VEHICLE, others, expiring(current.getRequiredVehicleDocuments())));
    }
    if (!trailers.isEmpty()) {
      result.putAll(
          documentIssues(
              SubjectType.VEHICLE, trailers, expiring(current.getRequiredTrailerDocuments())));
    }
    return result;
  }

  /** Zorunlu belgelerden süresi geçmiş ya da eksik olanlar (ör. {@code EXPIRED:LICENSE}). */
  private Map<UUID, List<String>> documentIssues(
      SubjectType subject, List<UUID> ids, Set<DocumentType> required) {
    Map<UUID, List<String>> result = new HashMap<>();
    LocalDate today = clock.today();
    for (DocumentType type : required) {
      insights
          .documentIssues(subject, ids, type, today)
          .forEach((id, issue) -> result.computeIfAbsent(id, k -> new ArrayList<>()).add(issue));
    }
    return result;
  }

  private List<Vehicle> ownVehicles() {
    return vehicles.findAll().stream().filter(PerformanceScoreService::isOwn).toList();
  }

  /** Taşeron/piyasa aracı (taşeron mülkiyeti ya da nakliye firması carisi bağlı) puanlanmaz. */
  static boolean isOwn(Vehicle vehicle) {
    return vehicle.getOwnership() != Ownership.SUBCONTRACTED
        && vehicle.getCarrierAccountId() == null;
  }

  private Period period() {
    LocalDate today = clock.today();
    return new Period(today.minusMonths(PERIOD_MONTHS), today);
  }

  private static ScoreResponse response(
      ScoreSubject subject, UUID id, String name, Period period, Result result) {
    List<ComponentResponse> components = new ArrayList<>();
    for (Line line : result.lines()) {
      components.add(
          new ComponentResponse(
              line.component(),
              line.component().label(),
              line.raw(),
              line.subScore(),
              line.weight(),
              line.effectiveWeight(),
              line.subScore() == null));
    }
    return new ScoreResponse(
        subject, id, name, result.score(), period.from(), period.to(), components);
  }

  private static String documentsRaw(List<String> issues) {
    return issues.isEmpty() ? "Sorun yok" : issues.size() + " sorun: " + String.join(", ", issues);
  }

  private static BigDecimal per100(BigDecimal liters, BigDecimal km) {
    return liters.multiply(HUNDRED).divide(km, 1, RoundingMode.HALF_UP);
  }

  private static String plain(BigDecimal value) {
    return value.stripTrailingZeros().toPlainString();
  }
}
