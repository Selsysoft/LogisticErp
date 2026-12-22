package org.ece.blackrose.fleet.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.domain.DriverLeaveTypes.LeaveStatus;
import org.ece.blackrose.fleet.domain.FleetTypes.Availability;
import org.ece.blackrose.fleet.domain.FleetTypes.BodyType;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;
import org.ece.blackrose.fleet.domain.FleetTypes.SubjectType;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleKind;
import org.ece.blackrose.fleet.domain.TractorTrailerAssignment;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.domain.VehicleDriverAssignment;
import org.ece.blackrose.fleet.repository.DriverLeaveRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.TractorTrailerAssignmentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleDriverAssignmentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.score.PerformanceScoreService;
import org.ece.blackrose.fleet.score.ScoreTypes.ScoreSubject;
import org.ece.blackrose.fleet.service.FleetInsightService.AvailabilityContext;
import org.ece.blackrose.fleet.web.AssignmentSuggestionDtos.DriverRef;
import org.ece.blackrose.fleet.web.AssignmentSuggestionDtos.Reason;
import org.ece.blackrose.fleet.web.AssignmentSuggestionDtos.SuggestionRequest;
import org.ece.blackrose.fleet.web.AssignmentSuggestionDtos.SuggestionResponse;
import org.ece.blackrose.fleet.web.AssignmentSuggestionDtos.VehicleRef;
import org.ece.blackrose.fleet.web.FleetDtos.AvailabilityResponse;
import org.ece.blackrose.fleet.web.FleetDtos.VehicleOperationResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sefer kaydedilmeden sıralı takım önerisi (P6-B9). Uygunluk kuralları yeniden yazılmaz: doluluk
 * ({@link ResourceBusyProvider}), belge/takvim/durum denetimi ve iş yeri kapsamı {@link
 * FleetInsightService#availability}, ADR {@link FleetInsightService#documentIssues} üzerinden
 * gelir; bu sınıf yalnız sonuçları takıma birleştirir ve sıralar. Sorgu sayısı araç ve sürücü
 * sayısından bağımsızdır.
 *
 * <p>Sıra: önce aracın sabit sürücüsüyle (V42 eşlemesi) hazır takım, sonra sabit sürücüsüz araç
 * (boştaki uygun sürücüyle), en altta uygun olmayanlar; her grup içinde sürücünün son hesaplanan
 * performans puanına göre (yüksekten, puansız en sonda), eşitlikte plakaya göre (P10-B6). Boştaki
 * sürücüler de puan sırasıyla dağıtılır. Araç tipi, kasa tipi ve soğutma uyuşmazlığı nedeniyle
 * takım uygun değildir.
 */
@Service
public class AssignmentSuggestionService {

  private static final BigDecimal KG_PER_TON = new BigDecimal("1000");
  private static final int READY = 0;
  private static final int LOOSE = 1;
  private static final int INELIGIBLE = 2;

  private final FleetInsightService insights;
  private final VehicleRepository vehicles;
  private final VehicleDriverAssignmentRepository driverAssignments;
  private final TractorTrailerAssignmentRepository trailerAssignments;
  private final DriverLeaveRepository leaves;
  private final VehicleOperationStatusService operations;
  private final PerformanceScoreService scores;

  public AssignmentSuggestionService(
      FleetInsightService insights,
      VehicleRepository vehicles,
      VehicleDriverAssignmentRepository driverAssignments,
      TractorTrailerAssignmentRepository trailerAssignments,
      DriverLeaveRepository leaves,
      VehicleOperationStatusService operations,
      PerformanceScoreService scores) {
    this.scores = scores;
    this.operations = operations;
    this.insights = insights;
    this.vehicles = vehicles;
    this.driverAssignments = driverAssignments;
    this.trailerAssignments = trailerAssignments;
    this.leaves = leaves;
  }

  /** Aday kaynağın uygunluk özeti: ad/plaka, engelli mi, neden ve uyarılar. */
  private record Status(String name, boolean blocked, List<Reason> reasons) {}

  private record Ranked(int group, int originRank, SuggestionResponse response) {}

  private static final Locale TR = Locale.forLanguageTag("tr");

  /**
   * Çıkış şehri uyumu: aracın son teslim yeri ya da beklenen varış yeri çıkış şehriyle eşleşiyorsa
   * 0 (en önce), değilse 1. Çıkış boşsa herkes 1 (mevcut sıra korunur).
   */
  static int originRank(String origin, VehicleOperationResponse op) {
    if (origin == null || origin.isBlank() || op == null) {
      return 1;
    }
    String needle = origin.strip().toLowerCase(TR);
    for (String place : new String[] {op.location(), op.expectedPlace()}) {
      if (place == null || place.isBlank()) {
        continue;
      }
      String normalized = place.strip().toLowerCase(TR);
      if (normalized.equals(needle) || normalized.contains(needle) || needle.contains(normalized)) {
        return 0;
      }
    }
    return 1;
  }

  /** Yüksek puan önce, puansız en sonda. */
  private static final Comparator<BigDecimal> SCORE_DESC =
      Comparator.nullsLast(Comparator.<BigDecimal>reverseOrder());

  @Transactional(readOnly = true)
  public List<SuggestionResponse> suggest(SuggestionRequest request) {
    LocalDate from = request.from();
    LocalDate to = request.to();
    if (to.isBefore(from)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PERIOD_INVALID", "Bitiş tarihi başlangıçtan önce olamaz.");
    }
    // Kapsam dışı kayıtlar availability çıktısında yoktur; takıma da girmez.
    // DA-19: yurt dışı seferde sürücünün o ülkeler için zorunlu belgeleri de aranır.
    AvailabilityContext ctx = new AvailabilityContext(foreign(request.countries()), null);
    List<AvailabilityResponse> vehicleRows =
        insights.availability(SubjectType.VEHICLE, from, to, null, ctx);
    List<AvailabilityResponse> driverRows =
        insights.availability(SubjectType.DRIVER, from, to, null, ctx);
    Map<UUID, Vehicle> vehicleById =
        vehicles.findAllById(ids(vehicleRows)).stream()
            .collect(Collectors.toMap(Vehicle::getId, Function.identity()));

    Map<UUID, VehicleOperationResponse> operation = operations.resolve(vehicleById.values());
    Map<UUID, Status> vehicleStatus = vehicleStatuses(request, vehicleRows, vehicleById);
    Map<UUID, Status> driverStatus = driverStatuses(request, driverRows);
    Map<UUID, BigDecimal> driverScore = scores.storedScores(ScoreSubject.DRIVER, ids(driverRows));
    Map<UUID, BigDecimal> vehicleScore =
        scores.storedScores(ScoreSubject.VEHICLE, vehicleById.keySet());

    Map<UUID, UUID> fixedDriver = new HashMap<>();
    for (VehicleDriverAssignment a : driverAssignments.overlappingAny(from, to)) {
      fixedDriver.putIfAbsent(a.getVehicleId(), a.getDriverId());
    }
    Map<UUID, UUID> fixedTrailer = new HashMap<>();
    for (TractorTrailerAssignment a : trailerAssignments.overlappingAny(from, to)) {
      fixedTrailer.putIfAbsent(a.getTractorId(), a.getTrailerId());
    }
    Set<UUID> mappedDrivers = new HashSet<>(fixedDriver.values());
    // Sabit sürücüsü olmayan araçlara dağıtılacak, hiçbir araca bağlı olmayan uygun sürücüler.
    List<UUID> spare =
        ids(driverRows).stream()
            .filter(id -> !mappedDrivers.contains(id))
            .filter(id -> !driverStatus.get(id).blocked())
            .sorted(
                Comparator.comparing((UUID id) -> driverScore.get(id), SCORE_DESC)
                    .thenComparing(id -> driverStatus.get(id).name()))
            .toList();

    List<Vehicle> motorized =
        vehicleById.values().stream()
            .filter(v -> v.getKind() != VehicleKind.TRAILER)
            .sorted(Comparator.comparing(Vehicle::getPlate))
            .toList();
    // Önce araç tarafı engeli (araç, dorse, yük uyumu) hesaplanır; boştaki sürücüler puan sırasıyla
    // önce engelsiz araçlara verilir, engelli araçlar yalnız artan sürücüyü alır.
    Map<UUID, List<Reason>> vehicleReasons = new HashMap<>();
    Map<UUID, Boolean> vehicleBlocked = new HashMap<>();
    for (Vehicle vehicle : motorized) {
      Status vs = vehicleStatus.get(vehicle.getId());
      List<Reason> reasons = new ArrayList<>(vs.reasons());
      boolean blocked = vs.blocked();
      UUID trailerId = fixedTrailer.get(vehicle.getId());
      Status ts = trailerId == null ? null : vehicleStatus.get(trailerId);
      if (ts != null) {
        reasons.addAll(ts.reasons());
        blocked |= ts.blocked();
      }
      blocked |= cargo(request, vehicle, ts == null ? null : vehicleById.get(trailerId), reasons);
      vehicleReasons.put(vehicle.getId(), reasons);
      vehicleBlocked.put(vehicle.getId(), blocked);
    }
    Map<UUID, UUID> spareFor = new HashMap<>();
    int nextSpare = 0;
    for (boolean blockedPass : new boolean[] {false, true}) {
      for (Vehicle vehicle : motorized) {
        if (fixedDriver.containsKey(vehicle.getId())
            || vehicleBlocked.get(vehicle.getId()) != blockedPass
            || nextSpare >= spare.size()) {
          continue;
        }
        spareFor.put(vehicle.getId(), spare.get(nextSpare++));
      }
    }

    List<Ranked> ranked = new ArrayList<>();
    for (Vehicle vehicle : motorized) {
      List<Reason> reasons = vehicleReasons.get(vehicle.getId());
      boolean blocked = vehicleBlocked.get(vehicle.getId());
      UUID trailerId = fixedTrailer.get(vehicle.getId());
      Status ts = trailerId == null ? null : vehicleStatus.get(trailerId);
      VehicleRef trailerRef = ts == null ? null : new VehicleRef(trailerId, ts.name());

      UUID driverId = fixedDriver.get(vehicle.getId());
      Status ds = driverId == null ? null : driverStatus.get(driverId);
      boolean ready = ds != null;
      String note = null;
      if (!ready) {
        driverId = spareFor.get(vehicle.getId());
        if (driverId != null) {
          ds = driverStatus.get(driverId);
          note = "Sabit sürücü yok; boştaki uygun sürücü önerildi.";
        } else {
          note = "Sabit sürücü yok; atanacak uygun sürücü bulunamadı.";
        }
      }
      DriverRef driverRef = null;
      if (ds != null) {
        driverRef = new DriverRef(driverId, ds.name());
        reasons.addAll(ds.reasons());
        blocked |= ds.blocked();
      }
      int group = blocked ? INELIGIBLE : (ready ? READY : LOOSE);
      VehicleOperationResponse op = operation.get(vehicle.getId());
      ranked.add(
          new Ranked(
              group,
              originRank(request.origin(), op),
              new SuggestionResponse(
                  new VehicleRef(vehicle.getId(), vehicle.getPlate()),
                  trailerRef,
                  driverRef,
                  !blocked,
                  ready,
                  reasons,
                  note,
                  driverId == null ? null : driverScore.get(driverId),
                  vehicleScore.get(vehicle.getId()),
                  op)));
    }
    return ranked.stream()
        .sorted(
            Comparator.comparingInt(Ranked::group)
                .thenComparingInt(Ranked::originRank)
                .thenComparing(r -> r.response().score(), SCORE_DESC)
                .thenComparing(r -> r.response().vehicle().plate()))
        .map(Ranked::response)
        .toList();
  }

  private Map<UUID, Status> vehicleStatuses(
      SuggestionRequest request, List<AvailabilityResponse> rows, Map<UUID, Vehicle> vehicleById) {
    Map<UUID, String> adr =
        request.dangerousGoods()
            ? insights.documentIssues(
                SubjectType.VEHICLE, ids(rows), DocumentType.VEHICLE_ADR, request.to())
            : Map.of();
    boolean blockOnExpired = insights.blocksOnExpired();
    Map<UUID, Status> result = new HashMap<>();
    for (AvailabilityResponse row : rows) {
      Vehicle vehicle = vehicleById.get(row.subjectId());
      String subject = vehicle.getKind() == VehicleKind.TRAILER ? "TRAILER" : "VEHICLE";
      List<Reason> extra = new ArrayList<>();
      boolean blocked = false;
      if (exceedsCapacity(vehicle, request.weightKg())) {
        extra.add(reason(subject, "CAPACITY_EXCEEDED"));
        blocked = true;
      }
      blocked |= adr(subject, adr.get(row.subjectId()), blockOnExpired, extra);
      result.put(row.subjectId(), status(row, subject, blocked, extra));
    }
    return result;
  }

  private Map<UUID, Status> driverStatuses(
      SuggestionRequest request, List<AvailabilityResponse> rows) {
    Set<UUID> onLeave =
        new HashSet<>(leaves.driversOnLeave(LeaveStatus.APPROVED, request.from(), request.to()));
    Map<UUID, String> adr =
        request.dangerousGoods()
            ? insights.documentIssues(
                SubjectType.DRIVER, ids(rows), DocumentType.DRIVER_ADR, request.to())
            : Map.of();
    boolean blockOnExpired = insights.blocksOnExpired();
    Map<UUID, Status> result = new HashMap<>();
    for (AvailabilityResponse row : rows) {
      List<Reason> extra = new ArrayList<>();
      boolean blocked = false;
      // Sürücü durumu zaten ON_LEAVE ise availability nedeni verir; yalnız onaylı izin eklenir.
      if (onLeave.contains(row.subjectId()) && !row.issues().contains("STATUS:ON_LEAVE")) {
        extra.add(reason("DRIVER", "ON_LEAVE"));
        blocked = true;
      }
      blocked |= adr("DRIVER", adr.get(row.subjectId()), blockOnExpired, extra);
      result.put(row.subjectId(), status(row, "DRIVER", blocked, extra));
    }
    return result;
  }

  /** İstekteki ülkelerden TR dışı olanlar (büyük harf, ISO alfa-2). */
  private static Set<String> foreign(List<String> countries) {
    if (countries == null) {
      return Set.of();
    }
    return countries.stream()
        .filter(c -> c != null && !c.isBlank())
        .map(c -> c.trim().toUpperCase(java.util.Locale.ROOT))
        .filter(c -> !"TR".equals(c))
        .collect(Collectors.toSet());
  }

  private static List<UUID> ids(List<AvailabilityResponse> rows) {
    return rows.stream().map(AvailabilityResponse::subjectId).toList();
  }

  private static Status status(
      AvailabilityResponse row, String subject, boolean extraBlocked, List<Reason> extra) {
    Set<Reason> reasons = new LinkedHashSet<>();
    row.issues().forEach(issue -> reasons.add(fromIssue(subject, issue)));
    reasons.addAll(extra);
    boolean blocked = row.availability() == Availability.BLOCKED || extraBlocked;
    return new Status(row.name(), blocked, List.copyOf(reasons));
  }

  /** ADR sorunu: politika BLOCK ise engel, değilse yalnız uyarı. Engel olup olmadığını döner. */
  private static boolean adr(String subject, String issue, boolean block, List<Reason> out) {
    if (issue == null) {
      return false;
    }
    boolean missing = issue.startsWith("MISSING");
    out.add(
        new Reason(
            subject,
            missing ? "ADR_MISSING" : "ADR_EXPIRED",
            missing ? "ADR belgesi yok" : "ADR belgesinin süresi dolmuş"));
    return block;
  }

  /**
   * Araç tipi, kasa tipi ve soğutma (P10-B6). Kasa çekicide dorsenindir; dorsesiz çekicide kasa
   * denetlenmez (dorse sefer planında seçilir). Engel varsa nedenleri ekler ve {@code true} döner.
   */
  private static boolean cargo(
      SuggestionRequest request, Vehicle vehicle, Vehicle trailer, List<Reason> out) {
    boolean blocked = false;
    if (request.vehicleKind() != null && vehicle.getKind() != request.vehicleKind()) {
      out.add(
          new Reason(
              "VEHICLE",
              "VEHICLE_KIND_MISMATCH",
              "uygun değil: araç tipi farklı (" + vehicle.getKind() + ")"));
      blocked = true;
    }
    Vehicle carrier = trailer != null ? trailer : vehicle;
    if (trailer == null && vehicle.getKind() == VehicleKind.TRACTOR) {
      return blocked;
    }
    String subject = trailer != null ? "TRAILER" : "VEHICLE";
    if (request.bodyType() != null && carrier.getBodyType() != request.bodyType()) {
      out.add(
          new Reason(
              subject,
              "BODY_TYPE_MISMATCH",
              "uygun değil: kasa tipi uymuyor ("
                  + (carrier.getBodyType() == null ? "tanımsız" : carrier.getBodyType())
                  + ")"));
      blocked = true;
    }
    if (request.refrigerated()
        && !carrier.isRefrigerated()
        && carrier.getBodyType() != BodyType.REFRIGERATED) {
      out.add(new Reason(subject, "NOT_REFRIGERATED", "uygun değil: soğutmalı değil"));
      blocked = true;
    }
    return blocked;
  }

  private static boolean exceedsCapacity(Vehicle vehicle, BigDecimal weightKg) {
    return vehicle.getKind() != VehicleKind.TRAILER
        && weightKg != null
        && vehicle.getCapacityTon() != null
        && vehicle.getCapacityTon().multiply(KG_PER_TON).compareTo(weightKg) < 0;
  }

  private static Reason reason(String subject, String code) {
    return new Reason(subject, code, message(code));
  }

  /**
   * Uygunluk sorgusunun ham nedenini ({@code STATUS:X}, {@code BUSY}, {@code EXPIRED:TİP}) çevirir.
   */
  private static Reason fromIssue(String subject, String issue) {
    if (issue.equals("LEAVE")) {
      return reason(subject, "ON_LEAVE");
    }
    if (issue.equals("LEAVE_PENDING")) {
      return reason(subject, "LEAVE_PENDING");
    }
    if (issue.startsWith("INTL_MISSING:") || issue.startsWith("INTL_EXPIRED:")) {
      String code = issue.substring(issue.indexOf(':') + 1);
      boolean missing = issue.startsWith("INTL_MISSING:");
      return new Reason(
          subject,
          missing ? "INTL_DOCUMENT_MISSING" : "INTL_DOCUMENT_EXPIRED",
          "uygun değil: yurt dışı için belge "
              + (missing ? "eksik" : "süresi dolmuş")
              + " ("
              + code
              + ")");
    }
    if (issue.equals("BUSY")) {
      return reason(subject, "BUSY_ON_TRIP");
    }
    if (issue.equals("CALENDAR")) {
      return reason(subject, "CALENDAR_BLOCKED");
    }
    if (issue.startsWith("STATUS:")) {
      return reason(subject, issue.substring("STATUS:".length()));
    }
    String type = issue.substring(issue.indexOf(':') + 1);
    if (issue.startsWith("EXPIRED:")) {
      return new Reason(
          subject, "DOCUMENT_EXPIRED", "uygun değil: belge süresi dolmuş (" + type + ")");
    }
    if (issue.startsWith("MISSING:")) {
      return new Reason(subject, "DOCUMENT_MISSING", "uygun değil: belge eksik (" + type + ")");
    }
    return new Reason(subject, issue, issue);
  }

  private static String message(String code) {
    return switch (code) {
      case "BUSY_ON_TRIP" -> "uygun değil: seferde";
      case "CALENDAR_BLOCKED" -> "uygun değil: takvimde kapalı";
      case "MAINTENANCE" -> "uygun değil: bakımda";
      case "OUT_OF_SERVICE" -> "uygun değil: hizmet dışı";
      case "ON_LEAVE" -> "uygun değil: izinde";
      case "LEAVE_PENDING" -> "uyarı: bekleyen izin talebi var";
      case "CAPACITY_EXCEEDED" -> "uygun değil: yük araç kapasitesini aşıyor";
      default -> "uygun değil: " + code;
    };
  }
}
