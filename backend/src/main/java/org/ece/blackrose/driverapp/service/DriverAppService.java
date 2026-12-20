package org.ece.blackrose.driverapp.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.driverapp.domain.DriverEvent;
import org.ece.blackrose.driverapp.domain.DriverExpense;
import org.ece.blackrose.driverapp.repository.DriverAppRepositories.DriverEventRepository;
import org.ece.blackrose.driverapp.repository.DriverAppRepositories.DriverExpenseRepository;
import org.ece.blackrose.driverapp.web.DriverAppDtos.ClientOpResponse;
import org.ece.blackrose.driverapp.web.DriverAppDtos.DriverPositionRequest;
import org.ece.blackrose.driverapp.web.DriverAppDtos.ExpenseHistoryEntry;
import org.ece.blackrose.driverapp.web.DriverAppDtos.MyExpenseResponse;
import org.ece.blackrose.driverapp.web.DriverAppDtos.TripCargo;
import org.ece.blackrose.driverapp.web.DriverAppDtos.TripEventRequest;
import org.ece.blackrose.driverapp.web.DriverAppDtos.TripLeg;
import org.ece.blackrose.driverapp.web.DriverAppDtos.TripResponse;
import org.ece.blackrose.driverapp.web.DriverAppDtos.TripStepsView;
import org.ece.blackrose.files.FileService;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceChannel;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.service.CurrentDriver;
import org.ece.blackrose.fleet.service.DriverCashCollectionService;
import org.ece.blackrose.fleet.service.DriverCashCollectionService.CreateCommand;
import org.ece.blackrose.fleet.service.ExpenseReceiptGuard;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.ece.blackrose.integration.service.GpsService;
import org.ece.blackrose.integration.web.IntegrationDtos.PositionRequest;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentEvent;
import org.ece.blackrose.shipment.domain.ShipmentLeg;
import org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.EventType;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentCargoRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentEventRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentLegRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.service.ShipmentDocumentService;
import org.ece.blackrose.shipment.service.ShipmentService;
import org.ece.blackrose.shipment.web.ShipmentDtos.SavePodRequest;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Sürücünün sahadan yaptığı işlemler. Sürücü yalnız etabına atandığı seferi görür; başka sefer için
 * "bulunamadı" döner. Her yazma işlemi istemci anahtarıyla tekilleştirilir, böylece çevrimdışı
 * kuyruğun tekrar göndermesi ikinci kayıt üretmez.
 */
@Service
public class DriverAppService {

  private static final String SHIPMENT_OWNER = "SHIPMENT";
  private static final Duration DELIVERED_VISIBLE = Duration.ofDays(7);
  private static final Set<ShipmentStatus> ACTIVE =
      Set.of(ShipmentStatus.PLANNED, ShipmentStatus.LOADED, ShipmentStatus.IN_TRANSIT);
  private static final Set<ShipmentStatus> ON_ROAD =
      Set.of(ShipmentStatus.LOADED, ShipmentStatus.IN_TRANSIT);
  private static final Set<CostKind> DRIVER_COST_KINDS =
      Set.of(CostKind.FUEL, CostKind.TOLL, CostKind.PER_DIEM, CostKind.OTHER);
  private static final Map<DriverEvent.Kind, String> EVENT_LABELS =
      Map.of(
          DriverEvent.Kind.LOADED, "Yüklendi",
          DriverEvent.Kind.IN_TRANSIT, "Yola çıktı",
          DriverEvent.Kind.BREAK, "Mola",
          DriverEvent.Kind.UNLOADED, "Boşaltıldı",
          DriverEvent.Kind.ARRIVED_PICKUP, "Yükleme noktasına ulaştı",
          DriverEvent.Kind.ARRIVED_DELIVERY, "Müşteriye ulaştı",
          DriverEvent.Kind.FINISHED, "Seferi bitirdi");
  private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G'};
  private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
  private static final byte[] PDF = {'%', 'P', 'D', 'F'};
  private static final int MAX_NOTE = 500;

  @PersistenceContext private EntityManager entityManager;
  private final VehicleRepository vehicles;
  private final ShipmentRepository shipments;
  private final ShipmentLegRepository legs;
  private final ShipmentCargoRepository cargo;
  private final ShipmentEventRepository shipmentEvents;
  private final ShipmentService shipmentService;
  private final ShipmentDocumentService documents;
  private final DriverEventRepository events;
  private final DriverExpenseRepository expenses;
  private final FileService files;
  private final GpsService gps;
  private final TenantClock clock;
  private final ApplicationEventPublisher publisher;
  private final CurrentDriver currentDriver;
  private final CompanyResolver companies;
  private final ExpenseReceiptGuard receiptGuard;
  private final DriverExpenseHistory expenseHistory;
  private final DriverCashCollectionService cashCollections;
  private final TripStepService steps;

  @SuppressWarnings("java:S107")
  public DriverAppService(
      VehicleRepository vehicles,
      ShipmentRepository shipments,
      ShipmentLegRepository legs,
      ShipmentCargoRepository cargo,
      ShipmentEventRepository shipmentEvents,
      ShipmentService shipmentService,
      ShipmentDocumentService documents,
      DriverEventRepository events,
      DriverExpenseRepository expenses,
      FileService files,
      GpsService gps,
      TenantClock clock,
      ApplicationEventPublisher publisher,
      CurrentDriver currentDriver,
      CompanyResolver companies,
      ExpenseReceiptGuard receiptGuard,
      DriverCashCollectionService cashCollections,
      TripStepService steps,
      DriverExpenseHistory expenseHistory) {
    this.expenseHistory = expenseHistory;
    this.steps = steps;
    this.cashCollections = cashCollections;
    this.currentDriver = currentDriver;
    this.companies = companies;
    this.receiptGuard = receiptGuard;
    this.publisher = publisher;
    this.vehicles = vehicles;
    this.shipments = shipments;
    this.legs = legs;
    this.cargo = cargo;
    this.shipmentEvents = shipmentEvents;
    this.shipmentService = shipmentService;
    this.documents = documents;
    this.events = events;
    this.expenses = expenses;
    this.files = files;
    this.gps = gps;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public List<TripResponse> trips() {
    Driver driver = currentDriver();
    List<Shipment> visible =
        shipments.visibleToDriver(
            driver.getId(),
            ACTIVE,
            ShipmentStatus.DELIVERED,
            Instant.now().minus(DELIVERED_VISIBLE));
    Map<UUID, Vehicle> byId =
        vehicles.findAll().stream().collect(Collectors.toMap(Vehicle::getId, Function.identity()));
    return visible.stream().map(shipment -> toTrip(shipment, driver, byId)).toList();
  }

  @Transactional
  public ClientOpResponse recordEvent(UUID shipmentId, TripEventRequest request) {
    Driver driver = currentDriver();
    requireOwnTrip(driver, shipmentId);
    if (request.kind() == DriverEvent.Kind.DELIVERED) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "POD_REQUIRED", "Teslim yalnız teslim tutanağıyla bildirilir.");
    }
    if (request.kind() == DriverEvent.Kind.CORRECTION) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "UNDO_ENDPOINT", "Geri alma ayrı işlemle yapılır.");
    }
    UUID previous = claim(request.clientId(), driver, "EVENT");
    if (previous != null) {
      return new ClientOpResponse(previous, true);
    }
    Shipment locked = steps.lock(shipmentId);
    steps.requireAllowed(locked, request.kind());
    Instant at = notInFuture(request.occurredAt());
    DriverEvent event =
        events.save(
            new DriverEvent(
                shipmentId,
                driver.getId(),
                request.kind(),
                at,
                request.latitude(),
                request.longitude(),
                request.note()));
    steps.applyStop(shipmentId, event, at);
    String message = "Sürücü: " + EVENT_LABELS.get(request.kind()) + stamp(at, request);
    boolean firstLoad = locked.getStatus() == ShipmentStatus.PLANNED;
    switch (request.kind()) {
      // Birden fazla yükleme durağında ikinci "yükleme tamamlandı" yalnız not düşer.
      case LOADED -> {
        if (firstLoad) {
          shipmentService.changeStatus(shipmentId, ShipmentStatus.LOADED, message);
        } else {
          shipmentEvents.save(new ShipmentEvent(shipmentId, EventType.NOTE, null, null, message));
        }
      }
      case IN_TRANSIT ->
          shipmentService.changeStatus(shipmentId, ShipmentStatus.IN_TRANSIT, message);
      // "Yola çıktım" adımı yok (sofor.md SFR-010): müşteriye varış, yüklenmiş seferi yola alır.
      case ARRIVED_DELIVERY -> {
        if (locked.getStatus() == ShipmentStatus.LOADED) {
          shipmentService.changeStatus(shipmentId, ShipmentStatus.IN_TRANSIT, message);
        } else {
          shipmentEvents.save(new ShipmentEvent(shipmentId, EventType.NOTE, null, null, message));
        }
      }
      default ->
          shipmentEvents.save(new ShipmentEvent(shipmentId, EventType.NOTE, null, null, message));
    }
    finish(request.clientId(), event.getId());
    return new ClientOpResponse(event.getId(), false);
  }

  /**
   * Son adımı geri alır (sofor.md SFR-012 c): yalnız 10 dakika içinde ve yalnız varış ile seferi
   * bitirdim; ilk olay silinmez, düzeltme olayı yazılır. Aynı istemci anahtarı tekrar işlem yapmaz.
   */
  @Transactional
  public ClientOpResponse undoStep(UUID shipmentId, UUID clientId) {
    Driver driver = currentDriver();
    requireOwnTrip(driver, shipmentId);
    UUID previous = claim(clientId, driver, "UNDO");
    if (previous != null) {
      return new ClientOpResponse(previous, true);
    }
    DriverEvent undone = steps.undo(steps.lock(shipmentId), driver.getId());
    shipmentEvents.save(
        new ShipmentEvent(
            shipmentId,
            EventType.NOTE,
            null,
            null,
            "Sürücü: " + EVENT_LABELS.get(undone.getKind()) + " adımını geri aldı"));
    finish(clientId, undone.getId());
    return new ClientOpResponse(undone.getId(), false);
  }

  /** İmza zorunludur. Tutanak, dosyalar ve "teslim edildi" aynı işlemde kaydedilir. */
  @Transactional
  public ClientOpResponse deliver(
      UUID shipmentId,
      UUID clientId,
      String recipientName,
      Instant deliveredAt,
      BigDecimal latitude,
      BigDecimal longitude,
      String note,
      MultipartFile signature,
      MultipartFile photo) {
    Driver driver = currentDriver();
    requireOwnTrip(driver, shipmentId);
    UUID previous = claim(clientId, driver, "POD");
    if (previous != null) {
      return new ClientOpResponse(previous, true);
    }
    steps.requireAllowed(steps.lock(shipmentId), DriverEvent.Kind.DELIVERED);
    if (recipientName == null || recipientName.isBlank()) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "RECIPIENT_REQUIRED", "Teslim alan kişinin adı zorunludur.");
    }
    if (signature == null || signature.isEmpty()) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "SIGNATURE_REQUIRED", "İmza zorunludur.");
    }
    Instant at = notInFuture(deliveredAt);
    var pod =
        documents.savePod(
            shipmentId,
            new SavePodRequest(recipientName.trim(), at, latitude, longitude, trim(note)));
    storeImage(shipmentId, "imza", signature);
    if (photo != null && !photo.isEmpty()) {
      storeImage(shipmentId, "teslim-foto", photo);
    }
    DriverEvent delivered =
        events.save(
            new DriverEvent(
                shipmentId,
                driver.getId(),
                DriverEvent.Kind.DELIVERED,
                at,
                latitude,
                longitude,
                null));
    steps.applyStop(shipmentId, delivered, at);
    shipmentService.changeStatus(shipmentId, ShipmentStatus.DELIVERED, "Sürücü: Teslim edildi");
    finish(clientId, pod.getId());
    return new ClientOpResponse(pod.getId(), false);
  }

  /** Taslak olarak kaydeder; cari ve kârlılık ancak ofis onayından sonra etkilenir. */
  @Transactional
  public ClientOpResponse addExpense(
      UUID shipmentId,
      UUID clientId,
      CostKind kind,
      BigDecimal amount,
      String currency,
      LocalDate date,
      String description,
      String receiptNo,
      List<MultipartFile> receipts,
      UUID resubmitOf) {
    Driver driver = currentDriver();
    requireOwnTrip(driver, shipmentId);
    UUID previous = claim(clientId, driver, "EXPENSE");
    if (previous != null) {
      return new ClientOpResponse(previous, true);
    }
    if (!DRIVER_COST_KINDS.contains(kind)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "EXPENSE_KIND_INVALID", "Bu gider türü girilemez.");
    }
    if (amount == null || amount.signum() <= 0) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "AMOUNT_INVALID", "Tutar sıfırdan büyük olmalıdır.");
    }
    if (currency == null || !currency.matches("^[A-Z]{3}$")) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "CURRENCY_INVALID", "Para birimi geçersiz.");
    }
    List<MultipartFile> uploads =
        receipts == null ? List.of() : receipts.stream().filter(f -> !f.isEmpty()).toList();
    if (uploads.size() > DriverExpenseHistory.MAX_FILES) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "TOO_MANY_FILES", "Masrafa en çok 6 görsel eklenebilir.");
    }
    if (resubmitOf != null) {
      requireResubmittable(driver, resubmitOf);
    }
    Shipment trip = shipments.findById(shipmentId).orElseThrow();
    UUID branchId = trip.getBranchId();
    UUID companyId = companies.companyOf(branchId);
    // Fiş no girildiyse aynı fişin ofisten/araç masrafından girilmiş olması 409 (P4b-B3).
    receiptGuard.requireUniqueFromDriver(companyId, receiptNo, date);
    List<UUID> fileIds =
        uploads.stream().map(upload -> storeFile(shipmentId, "masraf", upload, true)).toList();
    UUID fileId = fileIds.isEmpty() ? null : fileIds.get(0);
    DriverExpense expense =
        expenses.save(
            new DriverExpense(
                driver.getId(),
                shipmentId,
                null,
                branchId,
                companyId,
                AdvanceChannel.DRIVER_PWA,
                kind,
                amount,
                currency,
                date,
                trim(description),
                trim(receiptNo),
                fileId));
    if (resubmitOf != null) {
      expense.markResubmitOf(resubmitOf);
    }
    // Ofisin kapattığı sefere masraf (SFR-022): yine onaya düşer, ofis görsün diye işaretlenir.
    if (trip.getStatus() == ShipmentStatus.CLOSED) {
      expense.markAfterClose();
    }
    expenseHistory.attach(expense.getId(), fileIds);
    expenseHistory.record(
        expense.getId(),
        resubmitOf == null
            ? DriverExpenseHistory.Action.SUBMITTED
            : DriverExpenseHistory.Action.RESUBMITTED,
        null,
        true);
    finish(clientId, expense.getId());
    publisher.publishEvent(
        new DriverExpenseEvent(
            expense, AuthenticatedUser.current().map(AuthenticatedUser::email).orElse(null)));
    return new ClientOpResponse(expense.getId(), false);
  }

  /**
   * Şoförün seferde müşteriden elden nakit tahsilat bildirmesi: müşteri carisine alacak, şoför
   * carisine borç işler; makbuz fotoğrafı varsa sefere kaydedilir. İstemci anahtarıyla tekil.
   */
  @Transactional
  public ClientOpResponse addCollection(
      UUID shipmentId,
      UUID clientId,
      BigDecimal amount,
      String currency,
      LocalDate date,
      String note,
      MultipartFile receipt) {
    Driver driver = currentDriver();
    requireOwnTrip(driver, shipmentId);
    UUID duplicate = claim(clientId, driver, "COLLECTION");
    if (duplicate != null) {
      return new ClientOpResponse(duplicate, true);
    }
    if (amount == null || amount.signum() <= 0) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "AMOUNT_INVALID", "Tutar sıfırdan büyük olmalıdır.");
    }
    if (currency == null || !currency.matches("^[A-Z]{3}$")) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "CURRENCY_INVALID", "Para birimi geçersiz.");
    }
    Shipment shipment = shipments.findById(shipmentId).orElseThrow();
    if (receipt != null && !receipt.isEmpty()) {
      storeImage(shipmentId, "tahsilat", receipt);
    }
    var saved =
        cashCollections.recordFromDriverApp(
            driver.getId(),
            new CreateCommand(
                shipment.getAccountId(),
                shipmentId,
                date != null ? date : clock.today(),
                new Money(amount, currency),
                null,
                trim(note),
                "driver-col:" + clientId));
    finish(clientId, saved.id());
    return new ClientOpResponse(saved.id(), false);
  }

  @Transactional(readOnly = true)
  public List<DriverExpense> myExpenses() {
    return expenses.findTop30ByDriverIdOrderByCreatedAtDesc(currentDriver().getId());
  }

  /** Son 30 masraf; dosyalar, geçmiş ve yeniden gönderim durumu toplu okunur. */
  @Transactional(readOnly = true)
  public List<MyExpenseResponse> myExpenseViews() {
    List<DriverExpense> rows = myExpenses();
    List<UUID> ids = rows.stream().map(DriverExpense::getId).toList();
    Map<UUID, List<UUID>> filesById = expenseHistory.files(ids);
    Map<UUID, List<DriverExpenseHistory.Entry>> historyById = expenseHistory.history(ids);
    Set<UUID> resubmitted =
        rows.stream()
            .filter(row -> row.getStatus() == DriverExpense.Status.REJECTED)
            .map(DriverExpense::getId)
            .filter(expenses::existsByResubmitsId)
            .collect(Collectors.toSet());
    return rows.stream()
        .map(
            row ->
                new MyExpenseResponse(
                    row.getId(),
                    row.getShipmentId(),
                    row.getKind(),
                    new Money(row.getAmount(), row.getCurrency()),
                    row.getExpenseDate(),
                    row.getDescription(),
                    row.getStatus(),
                    row.getReviewNote(),
                    filesById.getOrDefault(row.getId(), List.of()),
                    historyById.getOrDefault(row.getId(), List.of()).stream()
                        .map(
                            entry ->
                                new ExpenseHistoryEntry(
                                    entry.action(), entry.note(), entry.byDriver(), entry.at()))
                        .toList(),
                    row.getResubmitsId(),
                    resubmitted.contains(row.getId()),
                    row.isAfterClose()))
        .toList();
  }

  /** Şoförün kendi masraf görseli. */
  @Transactional(readOnly = true)
  public FileService.Download expenseFile(UUID expenseId, UUID fileId) {
    Driver driver = currentDriver();
    boolean own =
        expenses
            .findById(expenseId)
            .filter(row -> driver.getId().equals(row.getDriverId()))
            .isPresent();
    if (!own
        || !expenseHistory
            .files(List.of(expenseId))
            .getOrDefault(expenseId, List.of())
            .contains(fileId)) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "FILE_NOT_FOUND", "Dosya bulunamadı.");
    }
    return files.openGenerated(fileId);
  }

  /** Konum yalnız yükte veya yoldayken, sürücünün kendi aracı için alınır. */
  @Transactional
  public void recordPosition(DriverPositionRequest request) {
    Driver driver = currentDriver();
    UUID vehicleId =
        shipments
            .visibleToDriver(driver.getId(), ON_ROAD, ShipmentStatus.DELIVERED, Instant.now())
            .stream()
            .flatMap(shipment -> legs.findByShipmentIdOrderBySequenceNo(shipment.getId()).stream())
            .filter(leg -> driver.getId().equals(leg.getDriverId()) && leg.getVehicleId() != null)
            .map(ShipmentLeg::getVehicleId)
            .findFirst()
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.CONFLICT, "NO_ACTIVE_TRIP", "Yolda olan seferiniz yok."));
    Vehicle vehicle = vehicles.findById(vehicleId).orElseThrow();
    // Takip cihazlı araçta konum cihazdan gelir; şoför telefonundan paylaşım kapalıdır (SFR-040 c).
    if (tracked(vehicle)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "TRACKING_DEVICE",
          "Araçta takip cihazı var; konum cihazdan alınıyor.");
    }
    gps.ingest(
        List.of(
            new PositionRequest(
                vehicle.getPlate(),
                notInFuture(request.recordedAt()),
                request.latitude(),
                request.longitude(),
                request.speedKmh())));
  }

  /** Araçta takip sağlayıcısı ve cihaz seri numarası tanımlı mı (V107). */
  static boolean tracked(Vehicle vehicle) {
    return vehicle.getTrackingProviderId() != null
        && vehicle.getTrackingDeviceSerial() != null
        && !vehicle.getTrackingDeviceSerial().isBlank();
  }

  private TripStepsView stepsView(Shipment shipment) {
    TripSteps.View view = steps.view(shipment);
    return new TripStepsView(
        view.phase().name(), view.allowed(), view.undoKind(), view.undoUntil());
  }

  private TripResponse toTrip(Shipment shipment, Driver driver, Map<UUID, Vehicle> vehiclesById) {
    List<TripLeg> own =
        legs.findByShipmentIdOrderBySequenceNo(shipment.getId()).stream()
            .filter(leg -> driver.getId().equals(leg.getDriverId()))
            .map(
                leg ->
                    new TripLeg(
                        leg.getSequenceNo(),
                        leg.getOrigin(),
                        leg.getDestination(),
                        leg.getPlannedStart(),
                        leg.getPlannedEnd(),
                        leg.getVehicleId() == null || !vehiclesById.containsKey(leg.getVehicleId())
                            ? null
                            : vehiclesById.get(leg.getVehicleId()).getPlate()))
            .toList();
    List<TripCargo> goods =
        cargo.findByShipmentIdOrderByCreatedAt(shipment.getId()).stream()
            .map(item -> new TripCargo(item.getDescription(), item.getWeightKg()))
            .toList();
    return new TripResponse(
        shipment.getId(),
        shipment.getNumber(),
        shipment.getStatus(),
        shipment.getOrigin(),
        shipment.getDestination(),
        shipment.getPlannedPickup(),
        shipment.getPlannedDelivery(),
        shipment.getShipperName(),
        shipment.getConsigneeName(),
        own,
        goods,
        stepsView(shipment),
        legs.findByShipmentIdOrderBySequenceNo(shipment.getId()).stream()
            .filter(leg -> driver.getId().equals(leg.getDriverId()) && leg.getVehicleId() != null)
            .map(leg -> vehiclesById.get(leg.getVehicleId()))
            .anyMatch(vehicle -> vehicle != null && tracked(vehicle)));
  }

  private Driver currentDriver() {
    return currentDriver.require();
  }

  private void requireOwnTrip(Driver driver, UUID shipmentId) {
    currentDriver.requireOwnTrip(driver, shipmentId);
  }

  /** Yalnız kendi reddedilmiş masrafı, bir kez yeniden gönderilir (SFR-022). */
  private void requireResubmittable(Driver driver, UUID rejectedId) {
    DriverExpense rejected =
        expenses
            .findById(rejectedId)
            .filter(row -> driver.getId().equals(row.getDriverId()))
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "EXPENSE_NOT_FOUND", "Masraf bulunamadı."));
    if (rejected.getStatus() != DriverExpense.Status.REJECTED) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "EXPENSE_NOT_REJECTED",
          "Yalnız reddedilen masraf yeniden gönderilir.");
    }
    if (expenses.existsByResubmitsId(rejectedId)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "EXPENSE_ALREADY_RESUBMITTED",
          "Bu masraf zaten yeniden gönderildi.");
    }
  }

  /**
   * İstemci anahtarını işlemle birlikte kaydeder. Aynı anda gelen ikinci istek ilk işlem bitene
   * kadar bekler; ilk işlem geri dönerse anahtar da silinir ve tekrar deneme yeni işlem sayılır.
   *
   * @return daha önce işlendiyse sonucun kimliği, yeni ise {@code null}
   */
  private UUID claim(UUID clientId, Driver driver, String kind) {
    int inserted =
        entityManager
            .createNativeQuery(
                """
                insert into driver_client_op (client_id, driver_id, kind, created_at)
                values (:id, :driver, :kind, now()) on conflict (client_id) do nothing
                """)
            .setParameter("id", clientId)
            .setParameter("driver", driver.getId())
            .setParameter("kind", kind)
            .executeUpdate();
    if (inserted == 1) {
      return null;
    }
    Object[] row =
        (Object[])
            entityManager
                .createNativeQuery(
                    "select driver_id, result_id from driver_client_op where client_id = :id")
                .setParameter("id", clientId)
                .getSingleResult();
    if (!driver.getId().equals(row[0])) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "CLIENT_ID_CONFLICT", "İşlem anahtarı başka bir sürücüye ait.");
    }
    return (UUID) row[1];
  }

  private void finish(UUID clientId, UUID resultId) {
    entityManager
        .createNativeQuery("update driver_client_op set result_id = :result where client_id = :id")
        .setParameter("result", resultId)
        .setParameter("id", clientId)
        .executeUpdate();
  }

  /** Telefon saati ileride olabilir; gelecekteki an şimdiye çekilir, geçmiş korunur. */
  private static Instant notInFuture(Instant at) {
    Instant now = Instant.now();
    return at == null || at.isAfter(now) ? now : at;
  }

  private String stamp(Instant at, TripEventRequest request) {
    String text = " · " + clock.dateOf(at);
    return request.latitude() == null || request.longitude() == null
        ? text
        : text + " · " + request.latitude() + ", " + request.longitude();
  }

  private UUID storeImage(UUID shipmentId, String prefix, MultipartFile upload) {
    return storeFile(shipmentId, prefix, upload, false);
  }

  /**
   * İstemcinin bildirdiği tür yerine içerik imzası denetlenir. PDF yalnız masraf fişinde kabul
   * edilir (sofor.md A-2).
   */
  private UUID storeFile(UUID shipmentId, String prefix, MultipartFile upload, boolean allowPdf) {
    try {
      byte[] content = upload.getBytes();
      String extension;
      String type;
      if (startsWith(content, PNG)) {
        extension = "png";
        type = "image/png";
      } else if (startsWith(content, JPEG)) {
        extension = "jpg";
        type = "image/jpeg";
      } else if (allowPdf && startsWith(content, PDF)) {
        extension = "pdf";
        type = "application/pdf";
      } else {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST,
            "IMAGE_TYPE_INVALID",
            allowPdf
                ? "Yalnız PNG, JPEG veya PDF yüklenebilir."
                : "Yalnız PNG veya JPEG yüklenebilir.");
      }
      String name =
          "%s-%s.%s".formatted(prefix, UUID.randomUUID().toString().substring(0, 8), extension);
      return files.storeSubmitted(SHIPMENT_OWNER, shipmentId, name, type, content).getId();
    } catch (IOException ex) {
      throw new UncheckedIOException(ex);
    }
  }

  private static boolean startsWith(byte[] content, byte[] prefix) {
    if (content.length < prefix.length) {
      return false;
    }
    for (int i = 0; i < prefix.length; i++) {
      if (content[i] != prefix[i]) {
        return false;
      }
    }
    return true;
  }

  private static String trim(String text) {
    if (text == null || text.isBlank()) {
      return null;
    }
    String value = text.trim();
    return value.length() <= MAX_NOTE ? value : value.substring(0, MAX_NOTE);
  }
}
