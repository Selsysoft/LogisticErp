package org.ece.blackrose.fleet.tour;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.tour.TourDtos.EntitlementRequest;
import org.ece.blackrose.fleet.tour.TourDtos.EntitlementResponse;
import org.ece.blackrose.fleet.tour.TourDtos.FuelChargeRequest;
import org.ece.blackrose.fleet.tour.TourDtos.FuelChargeResponse;
import org.ece.blackrose.fleet.tour.TourDtos.FuelReverseRequest;
import org.ece.blackrose.fleet.tour.TourDtos.TourRequest;
import org.ece.blackrose.fleet.tour.TourDtos.TourResponse;
import org.ece.blackrose.fleet.tour.TourDtos.TourShipmentDraft;
import org.ece.blackrose.fleet.tour.TourDtos.TourShipmentResponse;
import org.ece.blackrose.fleet.tour.TourRepositories.VehicleTourEntitlementRepository;
import org.ece.blackrose.fleet.tour.TourRepositories.VehicleTourFixedShareRepository;
import org.ece.blackrose.fleet.tour.TourRepositories.VehicleTourRepository;
import org.ece.blackrose.fleet.tour.TourRepositories.VehicleTourShipmentRepository;
import org.ece.blackrose.fleet.tour.TourSheetDtos.TourSheetResponse;
import org.ece.blackrose.fleet.tour.TourTypes.EntitlementKind;
import org.ece.blackrose.fleet.tour.TourTypes.TourStatus;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.personnel.deduction.DeductionDtos.DriverDeductionRequest;
import org.ece.blackrose.personnel.deduction.DeductionDtos.DriverDeductionResponse;
import org.ece.blackrose.personnel.deduction.DeductionDtos.DriverDeductionReverseRequest;
import org.ece.blackrose.personnel.deduction.DeductionTypes.DeductionKind;
import org.ece.blackrose.personnel.deduction.DriverDeductionService;
import org.ece.blackrose.personnel.payroll.TripFeeService;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tur kartı (K12; 14 §5.8): kayıt, sefer bağı, ek hak ediş satırları, kapama/yeniden açma ve yakıt
 * açığının şoföre kesilmesi. İş yeri kapsamı turun iş yerindedir; mali alanlar {@link
 * FinancialMask}. Kapalı tur düzenlenemez (409 {@code TOUR_CLOSED}); yakıt açığı kesintisi ve
 * iptali kapalı turda da yapılabilir. Kesinti K9 {@link DriverDeductionService} ile yazılır (tek
 * finans motoru, işlem anahtarı {@code tour-fuel:<tur>}: tur başına tek kesinti, iptali ters
 * kayıt).
 *
 * <p>K12b: aynı çekicide tarihleri çakışan (silinmemiş) tur açılamaz/taşınamaz (409 {@code
 * TOUR_OVERLAP}; çekici başına danışma kilidi; uçlar dahil: bir turun bitiş günü diğerinin
 * başlangıcı olamaz). Kapanışta net ve sabit paylar anlık görüntü olarak saklanır, yeniden açınca
 * silinir.
 *
 * <p><b>Liste neti:</b> kapalı turda saklanan net (sorgusuz); açık turda tur başına hesap ({@link
 * TourSheetService#net}). Toplu (sayfa boyutundan bağımsız) hesap tur hesabının tümüyle yeniden
 * yazılmasını gerektirirdi; geçmiş turların çoğu kapalı olduğundan sayfada hesaplanan yalnız açık
 * turlardır (çekici başına bir-iki). Mali izni olmayana hesap yapılmaz, net boş döner.
 */
@Service
public class VehicleTourService {

  static final String DEFAULT_CURRENCY = "USD";
  private static final String SHIPMENT_INDEX = "vehicle_tour_shipment_uq";
  private static final int CANDIDATE_DAYS_BEFORE = 3;

  /** Liste süzgeci. */
  public record ListQuery(
      List<UUID> companyId,
      List<UUID> branchId,
      List<UUID> vehicleId,
      List<UUID> driverId,
      List<TourStatus> status,
      LocalDate from,
      LocalDate to,
      String search) {}

  private final VehicleTourRepository tours;
  private final VehicleTourShipmentRepository links;
  private final VehicleTourEntitlementRepository entitlements;
  private final VehicleTourFixedShareRepository snapshots;
  private final VehicleRepository vehicles;
  private final DriverRepository drivers;
  private final ShipmentRepository shipments;
  private final BranchScopeService scope;
  private final CompanyResolver companies;
  private final TourSheetService sheets;
  private final DriverDeductionService deductions;
  private final TenantClock clock;
  private final AuditService audit;
  private final TripFeeService tripFees;

  @PersistenceContext private EntityManager entityManager;

  @SuppressWarnings("java:S107")
  public VehicleTourService(
      VehicleTourRepository tours,
      VehicleTourShipmentRepository links,
      VehicleTourEntitlementRepository entitlements,
      VehicleTourFixedShareRepository snapshots,
      VehicleRepository vehicles,
      DriverRepository drivers,
      ShipmentRepository shipments,
      BranchScopeService scope,
      CompanyResolver companies,
      TourSheetService sheets,
      DriverDeductionService deductions,
      TenantClock clock,
      AuditService audit,
      TripFeeService tripFees) {
    this.tripFees = tripFees;
    this.tours = tours;
    this.links = links;
    this.entitlements = entitlements;
    this.snapshots = snapshots;
    this.vehicles = vehicles;
    this.drivers = drivers;
    this.shipments = shipments;
    this.scope = scope;
    this.companies = companies;
    this.sheets = sheets;
    this.deductions = deductions;
    this.clock = clock;
    this.audit = audit;
  }

  // --- okuma

  @Transactional(readOnly = true)
  public Page<TourResponse> list(ListQuery query, Pageable pageable) {
    BranchFilter filter = scope.filter(null, query.branchId());
    if (query.companyId() != null) {
      query.companyId().forEach(scope::requireCompanyVisible);
    }
    Page<VehicleTour> page =
        tours.search(
            filter,
            query.companyId(),
            query.vehicleId(),
            query.driverId(),
            query.status(),
            query.from(),
            query.to(),
            query.search(),
            safe(pageable));
    Map<UUID, String> plates = plates(page.getContent());
    Map<UUID, String> names = driverNames(page.getContent());
    Map<UUID, Integer> counts = shipmentCounts(page.getContent());
    return page.map(t -> toResponse(t, plates, names, counts.getOrDefault(t.getId(), 0), net(t)));
  }

  @Transactional(readOnly = true)
  public TourResponse get(UUID id) {
    return response(visible(id));
  }

  /**
   * Seferin bağlı olduğu tur (sefer detayının kârlılık sekmesi, 2026-12-03); sefer turda değilse ya
   * da tur kullanıcının iş yeri kapsamında değilse boş (sekme hata göstermez).
   */
  @Transactional(readOnly = true)
  public Optional<TourResponse> byShipment(UUID shipmentId) {
    Set<UUID> allowed = scope.allowedOrNull();
    return links.findByShipmentIdIn(List.of(shipmentId)).stream()
        .findFirst()
        .flatMap(link -> tours.findById(link.getTourId()))
        .filter(tour -> !tour.isDeleted())
        .filter(
            tour ->
                allowed == null
                    || tour.getBranchId() == null
                    || allowed.contains(tour.getBranchId()))
        .map(this::response);
  }

  @Transactional(readOnly = true)
  public List<TourShipmentResponse> shipments(UUID id) {
    VehicleTour tour = visible(id);
    List<UUID> ids =
        links.findByTourIdOrderByCreatedAtAsc(tour.getId()).stream()
            .map(VehicleTourShipment::getShipmentId)
            .toList();
    return shipmentRows(ids);
  }

  /**
   * Aday seferler: aynı çekicinin (herhangi bir etabında) yükleme tarihi tur başlangıcından 3 gün
   * önce ile bitiş arasında olan, iptal edilmemiş ve görünür seferler; başka turdaysa {@code
   * tourId} dolu döner.
   */
  @Transactional(readOnly = true)
  public List<TourShipmentResponse> candidates(UUID id) {
    VehicleTour tour = visible(id);
    Instant from = clock.startOf(tour.getStartDate().minusDays(CANDIDATE_DAYS_BEFORE));
    Instant to = clock.startOf(tour.getEndDate().plusDays(1));
    List<UUID> ids = new ArrayList<>();
    for (Object row :
        entityManager
            .createNativeQuery(
                "select distinct s.id, s.planned_pickup from shipment s"
                    + " join shipment_leg l on l.shipment_id = s.id and l.deleted = false"
                    + " where s.deleted = false and s.status <> 'CANCELLED'"
                    + " and l.vehicle_id = :tractor"
                    + " and s.planned_pickup >= :from and s.planned_pickup < :to"
                    + " order by s.planned_pickup")
            .setParameter("tractor", tour.getTractorId())
            .setParameter("from", from)
            .setParameter("to", to)
            .getResultList()) {
      ids.add(TourSheetService.uuid(((Object[]) row)[0]));
    }
    Set<UUID> allowed = scope.allowedOrNull();
    return shipmentRows(ids).stream()
        .filter(r -> !tour.getId().equals(r.tourId()))
        .filter(r -> allowed == null || branchOf(r.shipmentId(), allowed))
        .toList();
  }

  @Transactional(readOnly = true)
  public TourSheetResponse sheet(UUID id) {
    return sheets.sheet(visible(id));
  }

  // --- yazma

  @Transactional
  public TourResponse create(TourRequest request) {
    scope.requireNew(request.branchId());
    VehicleTour.Fields fields = validate(request, null);
    requireNoOverlap(fields, null);
    UUID company = companies.companyOf(request.branchId());
    VehicleTour tour = new VehicleTour("TUR-%06d".formatted(tours.nextNumber()), company, fields);
    tours.save(tour);
    if (request.shipmentId() != null) {
      // DA-22: seferden açılan tur; bağlama aynı işlemde (başarısızsa tur da açılmaz).
      link(tour.getId(), List.of(request.shipmentId()));
    }
    return response(tour);
  }

  /**
   * DA-22: "Yeni tur" için tura bağlı olmayan seferler (iptal ve kapalı hariç), taslak alanlarıyla.
   * {@code shipmentId} verilirse yalnız o (turdaysa boş liste). Arama sefer no, çıkış, varış ve
   * plakada; en çok 50, yükleme tarihi yeniden eskiye. İş yeri kapsamı uygulanır.
   */
  @Transactional(readOnly = true)
  public List<TourShipmentDraft> shipmentDrafts(String search, UUID shipmentId) {
    Set<UUID> allowed = scope.allowedOrNull();
    String q =
        search == null || search.isBlank()
            ? ""
            : "%" + search.strip().toLowerCase(java.util.Locale.ROOT) + "%";
    List<TourShipmentDraft> result = new ArrayList<>();
    for (Object item :
        entityManager
            .createNativeQuery(
                """
                select s.id, s.number, s.origin, s.destination, a.name, s.status, s.branch_id,
                       l.vehicle_id, v.plate, l.trailer_id, tr.plate, l.driver_id, d.full_name,
                       cast(coalesce((select min(x.planned_start) from shipment_leg x
                                       where x.shipment_id = s.id and x.deleted = false),
                                      s.planned_pickup) at time zone 'Europe/Istanbul' as date),
                       cast(coalesce((select max(x.planned_end) from shipment_leg x
                                       where x.shipment_id = s.id and x.deleted = false),
                                      s.planned_delivery) at time zone 'Europe/Istanbul' as date)
                from shipment s
                left join account a on a.id = s.account_id
                left join lateral (select * from shipment_leg y
                                   where y.shipment_id = s.id and y.deleted = false
                                     and y.vehicle_id is not null
                                   order by y.sequence_no limit 1) l on true
                left join vehicle v on v.id = l.vehicle_id
                left join vehicle tr on tr.id = l.trailer_id
                left join driver d on d.id = l.driver_id
                where s.deleted = false and s.status not in ('CANCELLED', 'CLOSED')
                  and not exists (select 1 from vehicle_tour_shipment m
                                  join vehicle_tour t on t.id = m.tour_id and t.deleted = false
                                  where m.shipment_id = s.id and m.deleted = false)
                  and (:one = false or s.id = :shipmentId)
                  and (:q = '' or lower(s.number) like :q or lower(coalesce(s.origin, '')) like :q
                       or lower(coalesce(s.destination, '')) like :q
                       or lower(coalesce(v.plate, '')) like :q)
                  and (:allBranches = true or s.branch_id in (:branches))
                order by s.planned_pickup desc nulls last, s.number desc
                limit 50
                """)
            .setParameter("one", shipmentId != null)
            .setParameter("shipmentId", shipmentId == null ? BranchFilter.NONE : shipmentId)
            .setParameter("q", q)
            .setParameter("allBranches", allowed == null)
            .setParameter(
                "branches",
                allowed == null || allowed.isEmpty()
                    ? List.of(BranchFilter.NONE)
                    : List.copyOf(allowed))
            .getResultList()) {
      Object[] r = (Object[]) item;
      result.add(
          new TourShipmentDraft(
              TourSheetService.uuid(r[0]),
              (String) r[1],
              (String) r[2],
              (String) r[3],
              (String) r[4],
              ShipmentStatus.valueOf(r[5].toString()),
              r[6] == null ? null : TourSheetService.uuid(r[6]),
              r[7] == null ? null : TourSheetService.uuid(r[7]),
              (String) r[8],
              r[9] == null ? null : TourSheetService.uuid(r[9]),
              (String) r[10],
              r[11] == null ? null : TourSheetService.uuid(r[11]),
              (String) r[12],
              r[13] == null ? null : TourSheetService.date(r[13]),
              r[14] == null ? null : TourSheetService.date(r[14])));
    }
    return result;
  }

  @Transactional
  public TourResponse update(UUID id, TourRequest request) {
    VehicleTour tour = editable(id);
    scope.requireForUpdate(request.branchId(), tour.getBranchId());
    UUID company = companies.companyOf(request.branchId());
    if (!company.equals(tour.getCompanyId())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "TOUR_COMPANY_CHANGE",
          "Tur başka şirketin iş yerine taşınamaz.");
    }
    VehicleTour.Fields fields = validate(request, tour);
    requireNoOverlap(fields, tour.getId());
    tour.apply(fields);
    tours.save(tour);
    return response(tour);
  }

  /** Taslak tur silinir (deleted); bağları çözülür, hak ediş satırları silinir. */
  @Transactional
  public void delete(UUID id) {
    VehicleTour tour = editable(id);
    if (tour.getFuelDeductionId() != null && chargedActive(tour)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "TOUR_FUEL_CHARGED",
          "Yakıt açığı kesintisi olan tur silinemez; önce kesintiyi iptal edin.");
    }
    List<VehicleTourShipment> existingLinks = links.findByTourIdOrderByCreatedAtAsc(id);
    List<UUID> removedShipments =
        existingLinks.stream().map(VehicleTourShipment::getShipmentId).toList();
    existingLinks.forEach(VehicleTourShipment::markDeleted);
    entitlements.findByTourIdOrderByCreatedAtAsc(id).forEach(VehicleTourEntitlement::markDeleted);
    tour.markDeleted();
    tours.save(tour);
    removedShipments.forEach(tripFees::resyncShipment);
    audit.record(AuditEvent.VEHICLE_TOUR_DELETED, target(tour), tour.getTourNo());
  }

  @Transactional
  public List<TourShipmentResponse> link(UUID id, List<UUID> shipmentIds) {
    VehicleTour tour = editable(id);
    Set<UUID> requested = new LinkedHashSet<>(shipmentIds);
    Map<UUID, Shipment> found = new HashMap<>();
    shipments.findAllById(requested).stream()
        .filter(s -> !s.isDeleted())
        .forEach(s -> found.put(s.getId(), s));
    for (UUID shipmentId : requested) {
      Shipment shipment = found.get(shipmentId);
      if (shipment == null) {
        throw new BusinessException(
            HttpStatus.NOT_FOUND, "SHIPMENT_NOT_FOUND", "Sefer bulunamadı.");
      }
      scope.requireVisible(shipment.getBranchId());
    }
    Map<UUID, VehicleTourShipment> existing = new HashMap<>();
    links.findByShipmentIdIn(requested).forEach(l -> existing.put(l.getShipmentId(), l));
    for (UUID shipmentId : requested) {
      VehicleTourShipment current = existing.get(shipmentId);
      if (current == null) {
        links.save(new VehicleTourShipment(tour.getId(), shipmentId));
      } else if (!current.getTourId().equals(tour.getId())) {
        throw inOtherTour(found.get(shipmentId).getNumber());
      }
    }
    try {
      links.flush();
    } catch (DataIntegrityViolationException ex) {
      if (String.valueOf(ex.getMostSpecificCause().getMessage()).contains(SHIPMENT_INDEX)) {
        throw inOtherTour("");
      }
      throw ex;
    }
    requested.forEach(tripFees::resyncShipment);
    return shipments(id);
  }

  @Transactional
  public List<TourShipmentResponse> unlink(UUID id, UUID shipmentId) {
    VehicleTour tour = editable(id);
    links.findByTourIdOrderByCreatedAtAsc(tour.getId()).stream()
        .filter(l -> l.getShipmentId().equals(shipmentId))
        .forEach(
            l -> {
              l.markDeleted();
              links.save(l);
            });
    tripFees.resyncShipment(shipmentId);
    return shipments(id);
  }

  @Transactional(readOnly = true)
  public List<EntitlementResponse> entitlements(UUID id) {
    visible(id);
    return entitlements.findByTourIdOrderByCreatedAtAsc(id).stream()
        .map(VehicleTourService::toEntitlement)
        .toList();
  }

  @Transactional
  public EntitlementResponse addEntitlement(UUID id, EntitlementRequest request) {
    VehicleTour tour = editable(id);
    requireFinancialView();
    requirePositive(request.money());
    // DA-20b P3: sefer ücretli şoförün ücreti seferden otomatik gelir; elle girilirse çift sayılır.
    if (request.kind() == EntitlementKind.TRIP_FEE
        && tripFees.automatic(
            tour.getDriverId(), request.date() == null ? tour.getStartDate() : request.date())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "TRIP_FEE_AUTOMATIC",
          "Bu şoför sefer ücretli; ücret teslim edilen her seferden otomatik hak edilir.");
    }
    VehicleTourEntitlement row =
        new VehicleTourEntitlement(
            tour.getId(),
            tour.getCompanyId(),
            request.kind(),
            request.money().amount(),
            request.money().currency(),
            request.date(),
            Boolean.TRUE.equals(request.paidByCompany()),
            blankToNull(request.note()));
    entitlements.save(row);
    return toEntitlement(row);
  }

  /** Satır güncellemesi: eski satır silinir (deleted), yenisi açılır. */
  @Transactional
  public EntitlementResponse updateEntitlement(
      UUID id, UUID entitlementId, EntitlementRequest request) {
    removeEntitlement(id, entitlementId);
    return addEntitlement(id, request);
  }

  @Transactional
  public void removeEntitlement(UUID id, UUID entitlementId) {
    VehicleTour tour = editable(id);
    requireFinancialView();
    VehicleTourEntitlement row =
        entitlements
            .findById(entitlementId)
            .filter(e -> !e.isDeleted() && e.getTourId().equals(tour.getId()))
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "TOUR_ENTITLEMENT_NOT_FOUND",
                        "Hak ediş satırı bulunamadı."));
    row.markDeleted();
    entitlements.save(row);
  }

  @Transactional
  public TourResponse close(UUID id) {
    VehicleTour tour = visible(id);
    if (!tour.isClosed()) {
      // Anlık görüntü: kapanıştaki net ve sabit paylar (maskesiz; kapatanın mali izninden
      // bağımsız).
      TourSheetService.Snapshot snapshot = sheets.snapshot(tour);
      int line = 0;
      for (TourSheetService.RawShare share : snapshot.shares()) {
        snapshots.save(new VehicleTourFixedShare(tour, ++line, share));
      }
      tour.close(currentUser(), Instant.now(), TourSheetCalculator.money(snapshot.net()));
      tours.save(tour);
      audit.record(AuditEvent.VEHICLE_TOUR_CLOSED, target(tour), tour.getTourNo());
    }
    return response(tour);
  }

  @Transactional
  public TourResponse reopen(UUID id) {
    VehicleTour tour = visible(id);
    if (tour.isClosed()) {
      for (VehicleTourFixedShare share : snapshots.findByTourIdOrderByLineNoAsc(tour.getId())) {
        share.markDeleted();
        snapshots.save(share);
      }
      tour.reopen();
      tours.save(tour);
      audit.record(AuditEvent.VEHICLE_TOUR_REOPENED, target(tour), tour.getTourNo());
    }
    return response(tour);
  }

  private static String target(VehicleTour tour) {
    return "VEHICLE_TOUR:" + tour.getId();
  }

  /**
   * Yakıt açığını şoföre keser: K9 sürücü kesintisi (tür OTHER, ödemesiz → sürücü carisine borç,
   * {@code LedgerService}). Elle litre/fiyat verilirse turda saklanır (K12b). Tutar verilmezse açık
   * tutarı (elle değerlerden, yoksa hesaplanan öneri); görüntü para biriminde. Tur başına tek
   * kesinti: tekrar çağrı aynı kaydı döner (iptal edilmişse 409).
   */
  @Transactional
  public FuelChargeResponse chargeFuelShortage(UUID id, FuelChargeRequest request) {
    VehicleTour tour = visible(id);
    requireFinancialView();
    if (tour.getDriverId() == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY, "TOUR_DRIVER_REQUIRED", "Turun şoförü seçilmemiş.");
    }
    if (tour.getFuelDeductionId() != null) {
      DriverDeductionResponse existing = deductionOf(tour);
      if (existing != null && "REVERSED".equals(existing.status().name())) {
        throw new BusinessException(
            HttpStatus.CONFLICT,
            "TOUR_FUEL_CHARGE_REVERSED",
            "Bu turun yakıt açığı kesintisi iptal edilmiş; yeniden kesilemez.");
      }
      if (existing != null) {
        return toCharge(tour, existing);
      }
    }
    if (request.liters() != null || request.unitPrice() != null) {
      tour.recordManualShortage(
          request.liters(),
          request.unitPrice(),
          request.currency() == null ? tour.getDisplayCurrency() : request.currency());
    }
    BigDecimal amount = request.amount();
    if (amount == null) {
      amount = sheets.sheet(tour).fuelCheck().shortageAmount();
    }
    if (amount == null || amount.signum() <= 0) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "TOUR_NO_FUEL_SHORTAGE",
          "Turda kesilecek yakıt açığı yok (telemetri ya da depo bilgisi eksik olabilir).");
    }
    DriverDeductionResponse created =
        deductions.create(
            tour.getDriverId(),
            new DriverDeductionRequest(
                DeductionKind.OTHER,
                new Money(TourSheetCalculator.money(amount), tour.getDisplayCurrency()),
                request.date(),
                "Yakıt açığı · " + tour.getTourNo(),
                null,
                null,
                null),
            "tour-fuel:" + tour.getId());
    tour.linkFuelDeduction(created.id());
    tours.save(tour);
    return toCharge(tour, created);
  }

  /** Yakıt açığı kesintisinin iptali: K9 ters kaydı. */
  @Transactional
  public FuelChargeResponse reverseFuelShortage(UUID id, FuelReverseRequest request) {
    VehicleTour tour = visible(id);
    requireFinancialView();
    if (tour.getFuelDeductionId() == null) {
      throw new BusinessException(
          HttpStatus.NOT_FOUND,
          "TOUR_FUEL_CHARGE_NOT_FOUND",
          "Bu turda yakıt açığı kesintisi yok.");
    }
    DriverDeductionResponse reversed =
        deductions.reverse(
            tour.getFuelDeductionId(),
            new DriverDeductionReverseRequest(request.date(), request.reason()));
    return toCharge(tour, reversed);
  }

  // --- iç

  private static final Set<String> SORTABLE = Set.of("startDate", "endDate", "tourNo", "createdAt");

  /** Sıralama beyaz listeden; boşsa en yeni tur önce. */
  static Pageable safe(Pageable pageable) {
    List<Sort.Order> orders =
        pageable.getSort().stream().filter(o -> SORTABLE.contains(o.getProperty())).toList();
    Sort sort =
        orders.isEmpty()
            ? Sort.by(Sort.Order.desc("startDate"), Sort.Order.desc("tourNo"))
            : Sort.by(orders);
    return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort);
  }

  VehicleTour visible(UUID id) {
    VehicleTour tour =
        tours
            .findById(id)
            .filter(t -> !t.isDeleted())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "TOUR_NOT_FOUND", "Tur bulunamadı."));
    scope.requireVisible(tour.getBranchId());
    return tour;
  }

  private VehicleTour editable(UUID id) {
    VehicleTour tour = visible(id);
    if (tour.isClosed()) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "TOUR_CLOSED", "Kapalı tur düzenlenemez; önce yeniden açın.");
    }
    return tour;
  }

  private VehicleTour.Fields validate(TourRequest r, VehicleTour existing) {
    if (r.endDate().isBefore(r.startDate())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "TOUR_DATES_INVALID", "Dönüş tarihi gidişten önce olamaz.");
    }
    vehicle(r.tractorId());
    if (r.trailerId() != null) {
      if (r.trailerId().equals(r.tractorId())) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "TOUR_TRAILER_INVALID", "Dorse çekiciyle aynı olamaz.");
      }
      vehicle(r.trailerId());
    }
    if (r.driverId() != null) {
      Driver driver =
          drivers
              .findById(r.driverId())
              .filter(d -> !d.isDeleted())
              .orElseThrow(
                  () ->
                      new BusinessException(
                          HttpStatus.BAD_REQUEST, "DRIVER_NOT_FOUND", "Sürücü bulunamadı."));
      scope.requireVisible(driver.getBranchId());
    }
    String display = r.displayCurrency() == null ? DEFAULT_CURRENCY : r.displayCurrency();
    BigDecimal tankPrice;
    String tankCurrency;
    if (FinancialMask.visible()) {
      tankPrice = r.tankPrice();
      tankCurrency =
          tankPrice == null
              ? null
              : r.tankPriceCurrency() == null ? display : r.tankPriceCurrency();
    } else {
      // Mali izni olmayan depo fiyatını göremez ve değiştiremez: kayıttaki değer korunur.
      tankPrice = existing == null ? null : existing.getTankPrice();
      tankCurrency = existing == null ? null : existing.getTankPriceCurrency();
    }
    return new VehicleTour.Fields(
        r.branchId(),
        r.tractorId(),
        r.trailerId(),
        r.driverId(),
        r.startDate(),
        r.endDate(),
        display,
        r.startTankLiters(),
        r.endTankLiters(),
        tankPrice,
        tankCurrency,
        r.telemetryLiters(),
        r.telemetryKm(),
        r.reeferHours(),
        r.reeferDays(),
        r.reeferLitersPerUnit(),
        r.heaterLiters(),
        r.shortageToleranceLiters(),
        blankToNull(r.note()));
  }

  private Vehicle vehicle(UUID id) {
    Vehicle vehicle =
        vehicles
            .findById(id)
            .filter(v -> !v.isDeleted())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.BAD_REQUEST, "VEHICLE_NOT_FOUND", "Araç bulunamadı."));
    scope.requireVisible(vehicle.getBranchId());
    return vehicle;
  }

  private boolean branchOf(UUID shipmentId, Set<UUID> allowed) {
    return shipments.findById(shipmentId).map(s -> allowed.contains(s.getBranchId())).orElse(false);
  }

  private List<TourShipmentResponse> shipmentRows(List<UUID> ids) {
    if (ids.isEmpty()) {
      return List.of();
    }
    Map<UUID, Shipment> byId = new HashMap<>();
    shipments.findAllById(ids).forEach(s -> byId.put(s.getId(), s));
    Set<UUID> accounts = new HashSet<>();
    byId.values().forEach(s -> accounts.add(s.getAccountId()));
    Map<UUID, String> accountNames = sheets.accountNames(accounts);
    Map<UUID, VehicleTourShipment> tourLinks = new HashMap<>();
    links.findByShipmentIdIn(ids).forEach(l -> tourLinks.put(l.getShipmentId(), l));
    Map<UUID, String> tourNos = new HashMap<>();
    tours
        .findAllById(tourLinks.values().stream().map(VehicleTourShipment::getTourId).toList())
        .forEach(t -> tourNos.put(t.getId(), t.getTourNo()));
    List<TourShipmentResponse> rows = new ArrayList<>();
    for (UUID id : ids) {
      Shipment s = byId.get(id);
      if (s == null) {
        continue;
      }
      VehicleTourShipment link = tourLinks.get(id);
      UUID tourId = link == null ? null : link.getTourId();
      rows.add(
          new TourShipmentResponse(
              s.getId(),
              s.getNumber(),
              s.getOrigin(),
              s.getDestination(),
              s.getAccountId(),
              accountNames.get(s.getAccountId()),
              s.getPlannedPickup() == null ? null : clock.dateOf(s.getPlannedPickup()),
              s.getStatus(),
              tourId,
              tourId == null ? null : tourNos.get(tourId)));
    }
    return rows;
  }

  private TourResponse response(VehicleTour tour) {
    List<VehicleTour> one = List.of(tour);
    return toResponse(
        tour,
        plates(one),
        driverNames(one),
        links.findByTourIdOrderByCreatedAtAsc(tour.getId()).size(),
        net(tour));
  }

  /** Turun neti; mali izin yoksa hesaplanmaz (boş). */
  private BigDecimal net(VehicleTour tour) {
    if (!FinancialMask.visible()) {
      return null;
    }
    return TourSheetCalculator.money(sheets.net(tour));
  }

  /**
   * Aynı çekicide tarih aralığı çakışan (silinmemiş, taslak ya da kapalı) başka tur varsa 409
   * {@code TOUR_OVERLAP}. Çekici başına işlem sonuna dek danışma kilidi: eşzamanlı iki kayıt da
   * denetimi geçemez.
   */
  private void requireNoOverlap(VehicleTour.Fields fields, UUID exclude) {
    entityManager
        .createNativeQuery("select cast(pg_advisory_xact_lock(hashtextextended(:key, 0)) as text)")
        .setParameter("key", "vehicle_tour:" + fields.tractorId())
        .getSingleResult();
    List<?> clash =
        entityManager
            .createNativeQuery(
                "select tour_no from vehicle_tour where deleted = false and tractor_id = :tractor"
                    + " and id <> :id and start_date <= :to and end_date >= :from"
                    + " order by start_date limit 1")
            .setParameter("tractor", fields.tractorId())
            .setParameter("id", exclude == null ? BranchFilter.NONE : exclude)
            .setParameter("from", fields.startDate())
            .setParameter("to", fields.endDate())
            .getResultList();
    if (!clash.isEmpty()) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "TOUR_OVERLAP",
          "Çekicinin bu tarihlerle çakışan turu var: " + clash.get(0) + ".");
    }
  }

  private Map<UUID, String> plates(Collection<VehicleTour> list) {
    Set<UUID> ids = new HashSet<>();
    for (VehicleTour t : list) {
      ids.add(t.getTractorId());
      if (t.getTrailerId() != null) {
        ids.add(t.getTrailerId());
      }
    }
    Map<UUID, String> result = new HashMap<>();
    vehicles.findAllById(ids).forEach(v -> result.put(v.getId(), v.getPlate()));
    return result;
  }

  private Map<UUID, String> driverNames(Collection<VehicleTour> list) {
    Set<UUID> ids = new HashSet<>();
    list.stream().map(VehicleTour::getDriverId).filter(d -> d != null).forEach(ids::add);
    Map<UUID, String> result = new HashMap<>();
    drivers.findAllById(ids).forEach(d -> result.put(d.getId(), d.getFullName()));
    return result;
  }

  private Map<UUID, Integer> shipmentCounts(Collection<VehicleTour> list) {
    Map<UUID, Integer> result = new HashMap<>();
    if (list.isEmpty()) {
      return result;
    }
    for (Object row :
        entityManager
            .createNativeQuery(
                "select tour_id, count(*) from vehicle_tour_shipment"
                    + " where deleted = false and tour_id in (:ids) group by tour_id")
            .setParameter("ids", list.stream().map(VehicleTour::getId).toList())
            .getResultList()) {
      Object[] cells = (Object[]) row;
      result.put(TourSheetService.uuid(cells[0]), ((Number) cells[1]).intValue());
    }
    return result;
  }

  private static TourResponse toResponse(
      VehicleTour t,
      Map<UUID, String> plates,
      Map<UUID, String> names,
      int shipmentCount,
      BigDecimal net) {
    return new TourResponse(
        t.getId(),
        t.getTourNo(),
        t.getCompanyId(),
        t.getBranchId(),
        t.getTractorId(),
        plates.get(t.getTractorId()),
        t.getTrailerId(),
        t.getTrailerId() == null ? null : plates.get(t.getTrailerId()),
        t.getDriverId(),
        t.getDriverId() == null ? null : names.get(t.getDriverId()),
        t.getStartDate(),
        t.getEndDate(),
        t.getDisplayCurrency(),
        t.getStartTankLiters(),
        t.getEndTankLiters(),
        FinancialMask.value(t.getTankPrice()),
        FinancialMask.value(t.getTankPriceCurrency()),
        t.getTelemetryLiters(),
        t.getTelemetryKm(),
        t.getReeferHours(),
        t.getReeferDays(),
        t.getReeferLitersPerUnit(),
        t.getHeaterLiters(),
        t.getShortageToleranceLiters(),
        t.getShortageLitersManual(),
        FinancialMask.value(t.getShortagePriceManual()),
        FinancialMask.value(t.getShortagePriceCurrency()),
        t.getStatus(),
        t.getNote(),
        t.getFuelDeductionId(),
        shipmentCount,
        FinancialMask.value(net),
        t.getClosedAt(),
        t.getClosedBy(),
        t.getCreatedBy(),
        t.getCreatedAt(),
        t.getUpdatedBy(),
        t.getUpdatedAt());
  }

  private static EntitlementResponse toEntitlement(VehicleTourEntitlement e) {
    return new EntitlementResponse(
        e.getId(),
        e.getKind(),
        e.getKind().label(),
        FinancialMask.value(e.getAmount()),
        e.getCurrency(),
        e.getEntitlementDate(),
        e.isPaidByCompany(),
        e.getNote());
  }

  private DriverDeductionResponse deductionOf(VehicleTour tour) {
    return deductions.list(tour.getDriverId()).stream()
        .filter(d -> d.id().equals(tour.getFuelDeductionId()))
        .findFirst()
        .orElse(null);
  }

  private boolean chargedActive(VehicleTour tour) {
    if (tour.getDriverId() == null) {
      return false;
    }
    DriverDeductionResponse d = deductionOf(tour);
    return d != null && !"REVERSED".equals(d.status().name());
  }

  private static FuelChargeResponse toCharge(VehicleTour tour, DriverDeductionResponse d) {
    return new FuelChargeResponse(
        tour.getId(), d.id(), d.amount(), d.currency(), d.date(), d.status().name());
  }

  private static BusinessException inOtherTour(String number) {
    return new BusinessException(
        HttpStatus.CONFLICT,
        "SHIPMENT_IN_OTHER_TOUR",
        ("Sefer " + number).trim() + " başka bir tura bağlı.");
  }

  static void requireFinancialView() {
    if (!FinancialMask.visible()) {
      throw new BusinessException(
          HttpStatus.FORBIDDEN,
          "FINANCIAL_VIEW_REQUIRED",
          "Bu işlem için mali alanları görme izni gerekir.");
    }
  }

  private static void requirePositive(Money money) {
    if (money.amount().signum() <= 0) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "AMOUNT_INVALID", "Tutar sıfırdan büyük olmalıdır.");
    }
  }

  private static String currentUser() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    return auth == null ? "system" : auth.getName();
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
