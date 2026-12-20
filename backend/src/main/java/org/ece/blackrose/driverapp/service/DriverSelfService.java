package org.ece.blackrose.driverapp.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.driverapp.web.DriverAppDtos.TripCargo;
import org.ece.blackrose.driverapp.web.DriverAppDtos.TripLeg;
import org.ece.blackrose.driverapp.web.DriverSelfDtos.DriverOwnAsset;
import org.ece.blackrose.driverapp.web.DriverSelfDtos.DriverSelfDocument;
import org.ece.blackrose.driverapp.web.DriverSelfDtos.DriverSelfResponse;
import org.ece.blackrose.driverapp.web.DriverSelfDtos.DriverTripAmount;
import org.ece.blackrose.driverapp.web.DriverSelfDtos.DriverTripDestination;
import org.ece.blackrose.driverapp.web.DriverSelfDtos.DriverTripDetailResponse;
import org.ece.blackrose.driverapp.web.DriverSelfDtos.DriverTripExpense;
import org.ece.blackrose.driverapp.web.DriverSelfDtos.DriverTripListItem;
import org.ece.blackrose.driverapp.web.DriverSelfDtos.DriverTripStop;
import org.ece.blackrose.driverapp.web.DriverSelfDtos.TripScope;
import org.ece.blackrose.fleet.asset.FleetAsset;
import org.ece.blackrose.fleet.asset.FleetAssetAssignment;
import org.ece.blackrose.fleet.domain.ComplianceDocument;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.DriverDocument;
import org.ece.blackrose.fleet.domain.FleetTypes.SubjectType;
import org.ece.blackrose.fleet.domain.PersonnelDocumentType;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.repository.DriverOverviewQuery;
import org.ece.blackrose.fleet.repository.DriverOverviewQuery.CurrentVehicle;
import org.ece.blackrose.fleet.repository.FleetRepositories.ComplianceDocumentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverDocumentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.PersonnelDocumentTypeRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.service.CurrentDriver;
import org.ece.blackrose.organization.Branch;
import org.ece.blackrose.organization.BranchRepository;
import org.ece.blackrose.organization.Company;
import org.ece.blackrose.organization.CompanyRepository;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentLeg;
import org.ece.blackrose.shipment.domain.ShipmentStop;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StopKind;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentCargoRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentLegRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentStopRepository;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sürücü "Hesabım" okuma uçları (P4b-B2b): kendi profili, gelecek/geçmiş seferleri ve sefer
 * ayrıntısı (duraklar). Oturumdaki sürücüye kilitlidir ({@link CurrentDriver}); fiyat, cari ve düz
 * kişisel veri dönmez. PWA'nın aktif sefer kartı ucu ({@code GET /driver/trips}) ayrıdır ve
 * değişmez.
 */
@Service
public class DriverSelfService {

  static final Set<ShipmentStatus> UPCOMING =
      EnumSet.of(
          ShipmentStatus.QUOTED,
          ShipmentStatus.PLANNED,
          ShipmentStatus.LOADED,
          ShipmentStatus.IN_TRANSIT);
  static final Set<ShipmentStatus> PAST =
      EnumSet.of(ShipmentStatus.DELIVERED, ShipmentStatus.INVOICED, ShipmentStatus.CLOSED);

  private static final String TRIP_WHERE =
      " from Shipment s where s.status in :statuses and exists ("
          + "select 1 from ShipmentLeg l where l.shipmentId = s.id and l.driverId = :driver)";

  @PersistenceContext private EntityManager entityManager;
  private final CurrentDriver currentDriver;
  private final BranchRepository branches;
  private final CompanyRepository companies;
  private final DriverOverviewQuery overview;
  private final ComplianceDocumentRepository complianceDocuments;
  private final DriverDocumentRepository personnelDocuments;
  private final PersonnelDocumentTypeRepository personnelTypes;
  private final VehicleRepository vehicles;
  private final ShipmentRepository shipments;
  private final ShipmentLegRepository legs;
  private final ShipmentCargoRepository cargo;
  private final ShipmentStopRepository stops;
  private final TenantClock clock;

  @SuppressWarnings("java:S107")
  public DriverSelfService(
      CurrentDriver currentDriver,
      BranchRepository branches,
      CompanyRepository companies,
      DriverOverviewQuery overview,
      ComplianceDocumentRepository complianceDocuments,
      DriverDocumentRepository personnelDocuments,
      PersonnelDocumentTypeRepository personnelTypes,
      VehicleRepository vehicles,
      ShipmentRepository shipments,
      ShipmentLegRepository legs,
      ShipmentCargoRepository cargo,
      ShipmentStopRepository stops,
      TenantClock clock) {
    this.currentDriver = currentDriver;
    this.branches = branches;
    this.companies = companies;
    this.overview = overview;
    this.complianceDocuments = complianceDocuments;
    this.personnelDocuments = personnelDocuments;
    this.personnelTypes = personnelTypes;
    this.vehicles = vehicles;
    this.shipments = shipments;
    this.legs = legs;
    this.cargo = cargo;
    this.stops = stops;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public DriverSelfResponse me() {
    Driver driver = currentDriver.require();
    Branch branch = branches.findById(driver.getBranchId()).orElse(null);
    Company company =
        branch == null ? null : companies.findById(branch.getCompanyId()).orElse(null);
    CurrentVehicle vehicle =
        overview.currentVehicles(List.of(driver.getId()), clock.today()).get(driver.getId());
    return new DriverSelfResponse(
        driver.getId(),
        driver.getCode(),
        driver.getFullName(),
        driver.getPhone(),
        driver.getLicenseClass(),
        driver.getStatus(),
        driver.getBranchId(),
        branch == null ? null : branch.getName(),
        company == null ? null : company.getId(),
        company == null
            ? null
            : company.getShortName() != null ? company.getShortName() : company.getTitle(),
        driver.getNationalIdMasked(),
        driver.getAddressEnc() != null,
        vehicle == null ? null : vehicle.plate(),
        documents(driver));
  }

  /** Gelecek seferler yükleme tarihine göre artan, geçmiş azalan; iptal edilenler hariç. */
  @Transactional(readOnly = true)
  public Page<DriverTripListItem> trips(TripScope scope, Pageable pageable) {
    Driver driver = currentDriver.require();
    Set<ShipmentStatus> statuses = scope == TripScope.UPCOMING ? UPCOMING : PAST;
    String direction = scope == TripScope.UPCOMING ? "asc" : "desc";
    List<Shipment> page =
        entityManager
            .createQuery(
                "select s" + TRIP_WHERE + " order by s.plannedPickup " + direction + ", s.id",
                Shipment.class)
            .setParameter("statuses", statuses)
            .setParameter("driver", driver.getId())
            .setFirstResult((int) pageable.getOffset())
            .setMaxResults(pageable.getPageSize())
            .getResultList();
    long total =
        entityManager
            .createQuery("select count(s)" + TRIP_WHERE, Long.class)
            .setParameter("statuses", statuses)
            .setParameter("driver", driver.getId())
            .getSingleResult();
    List<UUID> shipmentIds = page.stream().map(Shipment::getId).toList();
    Map<UUID, String> plates = plates(driver, shipmentIds);
    Map<UUID, DriverTripDestination> destinations = destinations(shipmentIds);
    List<DriverTripListItem> items =
        page.stream()
            .map(
                s ->
                    new DriverTripListItem(
                        s.getId(),
                        s.getNumber(),
                        s.getStatus(),
                        s.getStatus() != ShipmentStatus.QUOTED,
                        s.getOrigin(),
                        s.getDestination(),
                        s.getPlannedPickup(),
                        s.getPlannedDelivery(),
                        plates.get(s.getId()),
                        destinations.get(s.getId())))
            .toList();
    return new PageImpl<>(items, pageable, total);
  }

  /** Sürücünün etabı olmayan ya da iptal edilmiş sefer 404. */
  @Transactional(readOnly = true)
  public DriverTripDetailResponse trip(UUID shipmentId) {
    Driver driver = currentDriver.require();
    currentDriver.requireOwnTrip(driver, shipmentId);
    Shipment shipment =
        shipments
            .findById(shipmentId)
            .filter(s -> s.getStatus() != ShipmentStatus.CANCELLED)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "TRIP_NOT_FOUND", "Sefer bulunamadı."));
    boolean upcoming = UPCOMING.contains(shipment.getStatus());
    List<ShipmentLeg> own =
        legs.findByShipmentIdOrderBySequenceNo(shipmentId).stream()
            .filter(leg -> driver.getId().equals(leg.getDriverId()))
            .toList();
    Map<UUID, String> plateById =
        vehicles
            .findAllById(
                own.stream().map(ShipmentLeg::getVehicleId).filter(id -> id != null).toList())
            .stream()
            .collect(Collectors.toMap(Vehicle::getId, Vehicle::getPlate));
    return new DriverTripDetailResponse(
        shipment.getId(),
        shipment.getNumber(),
        shipment.getStatus(),
        shipment.getStatus() != ShipmentStatus.QUOTED,
        shipment.getOrigin(),
        shipment.getDestination(),
        shipment.getPlannedPickup(),
        shipment.getPlannedDelivery(),
        shipment.getShipperName(),
        shipment.getConsigneeName(),
        own.stream()
            .map(
                leg ->
                    new TripLeg(
                        leg.getSequenceNo(),
                        leg.getOrigin(),
                        leg.getDestination(),
                        leg.getPlannedStart(),
                        leg.getPlannedEnd(),
                        leg.getVehicleId() == null ? null : plateById.get(leg.getVehicleId())))
            .toList(),
        cargo.findByShipmentIdOrderByCreatedAt(shipmentId).stream()
            .map(item -> new TripCargo(item.getDescription(), item.getWeightKg()))
            .toList(),
        stops.findByShipmentIdOrderBySequenceNo(shipmentId).stream()
            .map(stop -> stop(stop, upcoming))
            .toList(),
        myFees(driver, shipmentId),
        myExpenses(driver, shipmentId));
  }

  /** Şoförün personel kartına bağlı etkin sefer ücreti tahakkukları. */
  @SuppressWarnings("unchecked")
  private List<DriverTripAmount> myFees(Driver driver, UUID shipmentId) {
    List<Object[]> rows =
        entityManager
            .createNativeQuery(
                """
                select a.amount, a.currency from trip_fee_accrual a
                  join personnel p on p.id = a.personnel_id and p.deleted = false
                where a.shipment_id = :shipment and a.status = 'ACTIVE' and p.driver_id = :driver
                order by a.trip_date
                """)
            .setParameter("shipment", shipmentId)
            .setParameter("driver", driver.getId())
            .getResultList();
    return rows.stream()
        .map(r -> new DriverTripAmount((java.math.BigDecimal) r[0], r[1].toString().trim()))
        .toList();
  }

  @SuppressWarnings("unchecked")
  private List<DriverTripExpense> myExpenses(Driver driver, UUID shipmentId) {
    List<Object[]> rows =
        entityManager
            .createNativeQuery(
                """
                select e.kind, e.amount, e.currency, e.status, e.expense_date from driver_expense e
                where e.shipment_id = :shipment and e.driver_id = :driver and e.deleted = false
                order by e.expense_date, e.created_at
                """)
            .setParameter("shipment", shipmentId)
            .setParameter("driver", driver.getId())
            .getResultList();
    return rows.stream()
        .map(
            r ->
                new DriverTripExpense(
                    r[0].toString(),
                    (java.math.BigDecimal) r[1],
                    r[2].toString().trim(),
                    r[3].toString(),
                    r[4] instanceof java.sql.Date d ? d.toLocalDate() : (java.time.LocalDate) r[4]))
        .toList();
  }

  private static DriverTripStop stop(ShipmentStop stop, boolean withContact) {
    return new DriverTripStop(
        stop.getSequenceNo(),
        stop.getKind(),
        stop.getStatus(),
        stop.getName(),
        stop.getAddress(),
        stop.getCity(),
        stop.getDistrict(),
        stop.getLatitude(),
        stop.getLongitude(),
        stop.getPlannedAt(),
        withContact ? stop.getContactName() : null,
        withContact ? stop.getContactPhone() : null);
  }

  /** Sürücünün zimmetleri (P8-B4): açıklar önce, sonra en yeni; değer ve kişi alanı yok. */
  @Transactional(readOnly = true)
  public List<DriverOwnAsset> assets() {
    Driver driver = currentDriver.require();
    List<FleetAssetAssignment> rows =
        entityManager
            .createQuery(
                "select x from FleetAssetAssignment x where x.driverId = :driver"
                    + " order by x.assignedOn desc, x.id",
                FleetAssetAssignment.class)
            .setParameter("driver", driver.getId())
            .getResultList();
    if (rows.isEmpty()) {
      return List.of();
    }
    Map<UUID, FleetAsset> cards =
        entityManager
            .createQuery("select a from FleetAsset a where a.id in :ids", FleetAsset.class)
            .setParameter("ids", rows.stream().map(FleetAssetAssignment::getAssetId).toList())
            .getResultList()
            .stream()
            .collect(Collectors.toMap(FleetAsset::getId, Function.identity()));
    return rows.stream()
        .sorted(java.util.Comparator.comparing((FleetAssetAssignment x) -> !x.isActive()))
        .map(
            x -> {
              FleetAsset card = cards.get(x.getAssetId());
              return new DriverOwnAsset(
                  x.getId(),
                  card == null ? null : card.getName(),
                  card == null ? null : card.getCategory(),
                  card == null ? null : card.getSerialNo(),
                  x.getQuantity(),
                  x.getAssignedOn(),
                  x.getStatus(),
                  x.getClosedOn(),
                  x.getNotes(),
                  x.getDriverReceivedAt());
            })
        .toList();
  }

  /** Sayfadaki seferlerin gideceği adresi: son teslim durağı (tek sorgu); durak yoksa yok. */
  private Map<UUID, DriverTripDestination> destinations(List<UUID> shipmentIds) {
    Map<UUID, DriverTripDestination> result = new HashMap<>();
    if (shipmentIds.isEmpty()) {
      return result;
    }
    List<ShipmentStop> delivery =
        entityManager
            .createQuery(
                "select s from ShipmentStop s where s.shipmentId in :ids and s.kind = :kind"
                    + " order by s.sequenceNo",
                ShipmentStop.class)
            .setParameter("ids", shipmentIds)
            .setParameter("kind", StopKind.DELIVERY)
            .getResultList();
    for (ShipmentStop stop : delivery) {
      result.put(
          stop.getShipmentId(),
          new DriverTripDestination(
              stop.getName(),
              stop.getAddress(),
              stop.getCity(),
              stop.getDistrict(),
              stop.getLatitude(),
              stop.getLongitude()));
    }
    return result;
  }

  /** Sayfadaki seferlerde sürücünün ilk etabının plakası (tek sorgu + tek araç sorgusu). */
  private Map<UUID, String> plates(Driver driver, List<UUID> shipmentIds) {
    Map<UUID, String> result = new HashMap<>();
    if (shipmentIds.isEmpty()) {
      return result;
    }
    List<ShipmentLeg> own =
        entityManager
            .createQuery(
                "select l from ShipmentLeg l where l.shipmentId in :ids and l.driverId = :driver"
                    + " order by l.sequenceNo",
                ShipmentLeg.class)
            .setParameter("ids", shipmentIds)
            .setParameter("driver", driver.getId())
            .getResultList();
    Map<UUID, String> plateById =
        vehicles
            .findAllById(
                own.stream().map(ShipmentLeg::getVehicleId).filter(id -> id != null).toList())
            .stream()
            .collect(Collectors.toMap(Vehicle::getId, Vehicle::getPlate, (a, b) -> a));
    for (ShipmentLeg leg : own) {
      if (leg.getVehicleId() != null) {
        result.putIfAbsent(leg.getShipmentId(), plateById.get(leg.getVehicleId()));
      }
    }
    return result;
  }

  /** Belge türü başına en geç bitişli belge; uygunluk belgeleri önce, sonra personel belgeleri. */
  private List<DriverSelfDocument> documents(Driver driver) {
    Map<String, DriverSelfDocument> result = new LinkedHashMap<>();
    for (ComplianceDocument document :
        complianceDocuments.findBySubjectTypeAndSubjectIdOrderByExpiresOnDesc(
            SubjectType.DRIVER, driver.getId())) {
      result.putIfAbsent(
          document.getDocType().name(),
          new DriverSelfDocument(
              document.getDocType().name(), null, document.getDisplayExpiresOn()));
    }
    List<DriverDocument> personnel =
        personnelDocuments.findByDriverIdOrderByCreatedAtDesc(driver.getId());
    Map<UUID, PersonnelDocumentType> types =
        personnelTypes
            .findAllById(
                personnel.stream().map(DriverDocument::getDocumentTypeId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(PersonnelDocumentType::getId, Function.identity()));
    List<DriverSelfDocument> extra = new ArrayList<>();
    Set<UUID> seen = new java.util.HashSet<>();
    for (DriverDocument document : personnel) {
      PersonnelDocumentType type = types.get(document.getDocumentTypeId());
      if (type != null && seen.add(type.getId())) {
        extra.add(new DriverSelfDocument(type.getCode(), type.getName(), document.getExpiresOn()));
      }
    }
    List<DriverSelfDocument> all = new ArrayList<>(result.values());
    all.addAll(extra);
    return all;
  }
}
