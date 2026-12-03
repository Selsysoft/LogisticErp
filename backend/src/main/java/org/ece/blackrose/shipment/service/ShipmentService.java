package org.ece.blackrose.shipment.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.crm.domain.CrmTypes.QuoteStatus;
import org.ece.blackrose.crm.domain.CrmTypes.TariffSource;
import org.ece.blackrose.crm.domain.Quote;
import org.ece.blackrose.crm.domain.QuoteLine;
import org.ece.blackrose.crm.repository.CrmRepositories.QuoteLineRepository;
import org.ece.blackrose.crm.repository.CrmRepositories.QuoteRepository;
import org.ece.blackrose.crm.service.PricingService;
import org.ece.blackrose.crm.web.CrmDtos.PriceBreakdown;
import org.ece.blackrose.crm.web.CrmDtos.PriceRequest;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentCargo;
import org.ece.blackrose.shipment.domain.ShipmentEvent;
import org.ece.blackrose.shipment.domain.ShipmentLeg;
import org.ece.blackrose.shipment.domain.ShipmentStop;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ChangeEntity;
import org.ece.blackrose.shipment.domain.ShipmentTypes.EditLevel;
import org.ece.blackrose.shipment.domain.ShipmentTypes.EventType;
import org.ece.blackrose.shipment.domain.ShipmentTypes.InvoiceStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.FreightInvoiceRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentCargoRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentEventRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentLegRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentStopRepository;
import org.ece.blackrose.shipment.web.ShipmentDtos.CargoRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.CreateShipmentRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.PriceChange;
import org.ece.blackrose.shipment.web.ShipmentDtos.SaveInternationalRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.StopRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.UpdateShipmentRequest;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Taşıma emri ve durum makinesi. Fatura ve kapanış durumları yalnız kendi işlemleriyle değişir,
 * elle geçilemez.
 */
@Service
public class ShipmentService {

  private static final BigDecimal KG_PER_TON = new BigDecimal("1000");

  /** Yüklenmiş/yoldaki seferde (kısıtlı düzey) değişebilen alanlar (DA-1 1.1, GUNLUK kararı). */
  private static final Set<String> RESTRICTED_FIELDS =
      Set.of("consigneeName", "consigneeAddress", "plannedDelivery", "notes");

  /** Yüklenmiş/yoldaki seferde yük kaleminde değişebilen tartım alanları. */
  private static final Set<String> RESTRICTED_CARGO_FIELDS =
      Set.of("quantity", "weightKg", "grossWeightKg", "tareWeightKg", "receiptNo", "weighbridgeNo");

  private final ShipmentRepository shipments;
  private final ShipmentCargoRepository cargo;
  private final ShipmentLegRepository legs;
  private final ShipmentEventRepository events;
  private final QuoteLineRepository quoteLines;
  private final QuoteRepository quotes;
  private final PricingService pricing;
  private final AccountRepository accounts;
  private final ShipmentViews views;
  private final TenantClock clock;
  private final AuditService audit;
  private final DistanceProvider distances;

  private final org.ece.blackrose.saas.service.PlanLimitService planLimits;
  private final DeliveryNotifier deliveryNotifier;
  private final ApplicationEventPublisher publisher;
  private final CompanyResolver companies;
  private final BranchScopeService scope;
  private final FreightInvoiceRepository invoices;
  private final ShipmentChangeLogService changeLog;
  private final DispatchService dispatch;
  private final ShipmentRouteSupport routes;
  private final ShipmentStopRepository stops;
  private final DuplicateTripGuard duplicates;

  @SuppressWarnings("java:S107")
  public ShipmentService(
      ShipmentRepository shipments,
      ShipmentCargoRepository cargo,
      ShipmentLegRepository legs,
      ShipmentEventRepository events,
      QuoteLineRepository quoteLines,
      QuoteRepository quotes,
      PricingService pricing,
      AccountRepository accounts,
      ShipmentViews views,
      TenantClock clock,
      AuditService audit,
      DistanceProvider distances,
      org.ece.blackrose.saas.service.PlanLimitService planLimits,
      DeliveryNotifier deliveryNotifier,
      CompanyResolver companies,
      BranchScopeService scope,
      FreightInvoiceRepository invoices,
      ShipmentChangeLogService changeLog,
      DispatchService dispatch,
      ShipmentRouteSupport routes,
      ShipmentStopRepository stops,
      DuplicateTripGuard duplicates,
      ApplicationEventPublisher publisher) {
    this.publisher = publisher;
    this.duplicates = duplicates;
    this.routes = routes;
    this.stops = stops;
    this.dispatch = dispatch;
    this.invoices = invoices;
    this.changeLog = changeLog;
    this.scope = scope;
    this.companies = companies;
    this.deliveryNotifier = deliveryNotifier;
    this.planLimits = planLimits;
    this.distances = distances;
    this.audit = audit;
    this.shipments = shipments;
    this.cargo = cargo;
    this.legs = legs;
    this.events = events;
    this.quoteLines = quoteLines;
    this.quotes = quotes;
    this.pricing = pricing;
    this.accounts = accounts;
    this.views = views;
    this.clock = clock;
  }

  /** Seferi kimlikle yükler; kullanıcının kapsamı dışındaki sefer 403 verir. */
  @Transactional(readOnly = true)
  public Shipment get(UUID id) {
    Shipment shipment = shipments.findById(id).orElseThrow(ShipmentService::notFound);
    scope.requireVisible(shipment.getBranchId());
    return shipment;
  }

  /**
   * Durak verilirse (P4-B2a) çıkış/varış duraklardan türetilir (istekteki değerin yerine); durak
   * yoksa çıkış ve varış zorunludur (400 {@code ROUTE_REQUIRED}).
   */
  @Transactional
  public Shipment create(CreateShipmentRequest input) {
    planLimits.require(org.ece.blackrose.saas.domain.SaasTypes.LimitedResource.SHIPMENTS_MONTH);
    List<StopRequest> stopRequests = input.stops() == null ? List.of() : input.stops();
    TripCharges.requireStopLimit(stopRequests.size());
    List<ShipmentStop.Place> places = stopRequests.stream().map(routes::resolve).toList();
    CreateShipmentRequest request = input;
    if (!stopRequests.isEmpty()) {
      List<StopRoutes.Place> route = new java.util.ArrayList<>();
      for (int i = 0; i < stopRequests.size(); i++) {
        route.add(
            new StopRoutes.Place(
                stopRequests.get(i).kind(), places.get(i).name(), places.get(i).city()));
      }
      StopRoutes.Route derived = StopRoutes.derive(route, input.origin(), input.destination());
      request = input.withRoute(derived.origin(), derived.destination());
    }
    if (blank(request.origin()) || blank(request.destination())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "ROUTE_REQUIRED", "Çıkış ve varış yeri boş bırakılamaz.");
    }
    request = request.withRoute(request.origin().trim(), request.destination().trim());
    if (!accounts.existsById(request.accountId())) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Cari bulunamadı.");
    }
    if (request.plannedDelivery().isBefore(request.plannedPickup())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "SHIPMENT_DATES_INVALID",
          "Teslim tarihi yüklemeden önce olamaz.");
    }
    // P9-B5 (1.37): başka iş yerinde aynı gün/müşteri/güzergâh uyarısı; onayla geçer.
    duplicates.check(
        request.accountId(),
        request.branchId(),
        request.plannedPickup(),
        request.origin(),
        request.destination(),
        request.confirmDuplicate());
    BigDecimal distance =
        request.distanceKm() != null
            ? request.distanceKm()
            : distances
                .find(request.origin(), request.destination())
                .map(DistanceProvider.Route::distanceKm)
                .orElse(null);
    PriceBreakdown price = priceFor(request, distance);
    String number = "SV-%d-%06d".formatted(clock.today().getYear(), shipments.nextNumber());
    Shipment created = new Shipment(number, request, price, views.write(price));
    created.fillDistance(distance);
    Shipment shipment = shipments.save(created);
    if (request.cargo() != null) {
      for (CargoRequest item : request.cargo()) {
        cargo.save(new ShipmentCargo(shipment.getId(), weighed(item)));
      }
    }
    legs.save(
        new ShipmentLeg(
            shipment.getId(),
            1,
            request.origin(),
            request.destination(),
            request.plannedPickup(),
            request.plannedDelivery()));
    for (int i = 0; i < stopRequests.size(); i++) {
      ShipmentStop stop = new ShipmentStop(shipment.getId(), i + 1);
      StopRequest stopRequest = stopRequests.get(i);
      routes.fill(stop, stopRequest);
      TripCharges.applyCharge(
          stop,
          shipment.getCurrency(),
          stopRequest.chargeAmount(),
          stopRequest.chargeCurrency(),
          stopRequest.chargeDescription());
      stops.save(stop);
    }
    events.save(
        new ShipmentEvent(shipment.getId(), EventType.STATUS, null, ShipmentStatus.QUOTED, null));
    return shipment;
  }

  private static boolean blank(String value) {
    return value == null || value.isBlank();
  }

  @Transactional
  public Shipment changeStatus(UUID id, ShipmentStatus target, String message) {
    Shipment shipment = lock(id);
    ShipmentStatus from = shipment.getStatus();
    ShipmentTransitions.requireManual(from, target, facts(id));
    // Yoldaki sefer iptali (DA-1 1.2): neden zorunlu; finans kaydı varsa tablo zaten engeller.
    if (target == ShipmentStatus.CANCELLED
        && from == ShipmentStatus.IN_TRANSIT
        && (message == null || message.isBlank())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "CANCEL_REASON_REQUIRED",
          "Yoldaki seferin iptali için neden yazılmalıdır.");
    }
    move(shipment, target, message);
    // Fatura iptalinde teslim durumuna dönüş move() ile yapılır; müşteriye tekrar e-posta gitmez.
    if (target == ShipmentStatus.IN_TRANSIT) {
      deliveryNotifier.prepare(shipment, DeliveryNotifier.Kind.DEPARTURE);
    } else if (target == ShipmentStatus.DELIVERED) {
      deliveryNotifier.prepare(shipment, DeliveryNotifier.Kind.DELIVERY);
    }
    return shipment;
  }

  /** Yayımlanan CMR etkilenmez; taslak bir sonraki hazırlamada yeni bilgiyi alır. */
  @Transactional
  public Shipment updateInternational(UUID id, SaveInternationalRequest request) {
    Shipment shipment = lock(id);
    shipment.updateInternational(request);
    return shipment;
  }

  /** Fatura ve kapanış gibi kendi kuralını uygulayan işlemler için. Geçmişe de yazar. */
  void move(Shipment shipment, ShipmentStatus target, String message) {
    ShipmentStatus from = shipment.getStatus();
    shipment.moveTo(target);
    events.save(new ShipmentEvent(shipment.getId(), EventType.STATUS, from, target, message));
    audit.record(AuditEvent.SHIPMENT_STATUS_CHANGED, shipment.getNumber(), from + " -> " + target);
    // DA-20b P3: aynı işlemde dinlenir (sefer ücreti tahakkuku teslimle birlikte yazılır).
    publisher.publishEvent(new ShipmentStatusChanged(shipment.getId(), from, target));
  }

  @Transactional
  public ShipmentEvent addEvent(UUID id, EventType type, String message) {
    get(id);
    if (type == EventType.STATUS) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "EVENT_TYPE_INVALID", "Durum kaydı elle eklenemez.");
    }
    return events.save(new ShipmentEvent(id, type, null, null, message));
  }

  @Transactional(readOnly = true)
  public List<ShipmentEvent> timeline(UUID id) {
    get(id);
    return events.findByShipmentIdOrderByCreatedAt(id);
  }

  Shipment lock(UUID id) {
    Shipment shipment = shipments.findForUpdate(id).orElseThrow(ShipmentService::notFound);
    scope.requireVisible(shipment.getBranchId());
    return shipment;
  }

  private ShipmentTransitions.Facts facts(UUID shipmentId) {
    return views.facts(shipmentId);
  }

  // --- DA-1 1.1 sefer düzenleme

  /**
   * Duruma göre düzenleme: teklif/planlı seferde her alan; yüklenmiş/yoldaki seferde yalnız alıcı,
   * teslim tarihi ve not ({@link #RESTRICTED_FIELDS}); teslim ve sonrasında yalnız not. Fiyat
   * faturası kesilmemiş her etkin seferde düzeltilebilir; fatura kesilmişse 422. Her değişen alan
   * eski/yeni değerle günlüğe yazılır. Tek etaplı seferde etabın tarih ve güzergâhı birlikte
   * değişir (etap sefer değerini taşıyorsa).
   */
  @Transactional
  public Shipment update(UUID id, UpdateShipmentRequest request) {
    Shipment shipment = lock(id);
    if ((request.origin() != null || request.destination() != null)
        && routes.hasStops(shipment.getId())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "ROUTE_FROM_STOPS",
          "Duraklı seferde çıkış ve varış duraklardan gelir; durakları düzenleyin.");
    }
    if (request.price() != null && invoiced(shipment)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "SHIPMENT_INVOICED",
          "Faturası kesilmiş seferin fiyatı değiştirilemez; önce faturayı iptal edin.");
    }
    List<String> refused =
        requestedFields(request).stream()
            .filter(field -> !editable(shipment.getStatus(), field))
            .toList();
    if (!refused.isEmpty()) {
      throw notEditable(refused);
    }
    String reason = request.reason();
    if (request.accountId() != null) {
      changeAccount(shipment, request.accountId(), request.price() != null, reason);
    }
    if (request.shipperName() != null || request.shipperAddress() != null) {
      String name = pick(request.shipperName(), shipment.getShipperName());
      String address = pick(request.shipperAddress(), shipment.getShipperAddress());
      logShipment(shipment, "shipperName", shipment.getShipperName(), name, reason);
      logShipment(shipment, "shipperAddress", shipment.getShipperAddress(), address, reason);
      shipment.changeShipper(name, address);
    }
    if (request.consigneeName() != null || request.consigneeAddress() != null) {
      String name = pick(request.consigneeName(), shipment.getConsigneeName());
      String address = pick(request.consigneeAddress(), shipment.getConsigneeAddress());
      logShipment(shipment, "consigneeName", shipment.getConsigneeName(), name, reason);
      logShipment(shipment, "consigneeAddress", shipment.getConsigneeAddress(), address, reason);
      shipment.changeConsignee(name, address);
    }
    if (request.origin() != null || request.destination() != null) {
      changeRoute(shipment, request, reason);
    }
    if (request.plannedPickup() != null || request.plannedDelivery() != null) {
      reschedule(shipment, request, reason);
    }
    if (request.vehicleType() != null) {
      String type = pick(request.vehicleType(), shipment.getVehicleType());
      logShipment(shipment, "vehicleType", shipment.getVehicleType(), type, reason);
      shipment.changeVehicleType(type);
    }
    if (request.distanceKm() != null) {
      logShipment(shipment, "distanceKm", shipment.getDistanceKm(), request.distanceKm(), reason);
      shipment.fillDistance(request.distanceKm());
    }
    if (request.price() != null) {
      reprice(shipment, request.price(), reason);
    }
    if (request.notes() != null) {
      String notes = pick(request.notes(), shipment.getNotes());
      logShipment(shipment, "notes", shipment.getNotes(), notes, reason);
      shipment.changeNotes(notes);
    }
    return shipment;
  }

  private boolean invoiced(Shipment shipment) {
    return shipment.getStatus() == ShipmentStatus.INVOICED
        || shipment.getStatus() == ShipmentStatus.CLOSED
        || invoices.findByShipmentIdAndStatus(shipment.getId(), InvoiceStatus.ISSUED).isPresent();
  }

  private static boolean editable(ShipmentStatus status, String field) {
    return switch (ShipmentTransitions.editLevel(status)) {
      case FULL -> true;
      case RESTRICTED -> RESTRICTED_FIELDS.contains(field) || "price".equals(field);
      case NOTES_ONLY ->
          "notes".equals(field) || ("price".equals(field) && status != ShipmentStatus.CANCELLED);
    };
  }

  private static List<String> requestedFields(UpdateShipmentRequest request) {
    Map<String, Object> values = new java.util.LinkedHashMap<>();
    values.put("accountId", request.accountId());
    values.put("shipperName", request.shipperName());
    values.put("shipperAddress", request.shipperAddress());
    values.put("consigneeName", request.consigneeName());
    values.put("consigneeAddress", request.consigneeAddress());
    values.put("origin", request.origin());
    values.put("destination", request.destination());
    values.put("plannedPickup", request.plannedPickup());
    values.put("plannedDelivery", request.plannedDelivery());
    values.put("vehicleType", request.vehicleType());
    values.put("distanceKm", request.distanceKm());
    values.put("price", request.price());
    values.put("notes", request.notes());
    return values.entrySet().stream()
        .filter(entry -> entry.getValue() != null)
        .map(Map.Entry::getKey)
        .toList();
  }

  private static BusinessException notEditable(List<String> fields) {
    return new BusinessException(
        HttpStatus.UNPROCESSABLE_ENTITY,
        "FIELD_NOT_EDITABLE",
        "Seferin bu durumunda değiştirilemeyen alan: " + String.join(", ", fields),
        fields.stream().map(field -> "field=" + field).toList());
  }

  /**
   * Müşteriye özel (sözleşme ya da müşteri tarifesi) fiyatlı seferin müşterisi değişirse eski
   * müşterinin fiyatı yeni müşteriye kalmaz: aynı istekte yeni fiyat zorunludur (422 {@code
   * PRICE_REQUIRED}).
   */
  private void changeAccount(Shipment shipment, UUID accountId, boolean repriced, String reason) {
    if (accountId.equals(shipment.getAccountId())) {
      return;
    }
    TariffSource source = views.readBreakdown(shipment.getBreakdown()).source();
    if (!repriced && (source == TariffSource.CONTRACT || source == TariffSource.CUSTOMER)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "PRICE_REQUIRED",
          "Fiyat önceki müşterinin sözleşmesinden/tarifesinden geliyor; müşteri değişirken yeni"
              + " fiyat girilmelidir.");
    }
    if (shipment.getQuoteLineId() != null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "QUOTE_ACCOUNT_LOCKED",
          "Tekliften açılan seferin müşterisi değiştirilemez.");
    }
    if (!accounts.existsById(accountId)) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Cari bulunamadı.");
    }
    logShipment(
        shipment,
        "account",
        views.accountName(shipment.getAccountId()),
        views.accountName(accountId),
        reason);
    shipment.changeAccount(accountId);
  }

  private void changeRoute(Shipment shipment, UpdateShipmentRequest request, String reason) {
    routes.applyRoute(
        shipment,
        required(request.origin(), shipment.getOrigin()),
        required(request.destination(), shipment.getDestination()),
        reason);
  }

  private void reschedule(Shipment shipment, UpdateShipmentRequest request, String reason) {
    Instant oldPickup = shipment.getPlannedPickup();
    Instant oldDelivery = shipment.getPlannedDelivery();
    Instant pickup = request.plannedPickup() != null ? request.plannedPickup() : oldPickup;
    Instant delivery = request.plannedDelivery() != null ? request.plannedDelivery() : oldDelivery;
    if (delivery.isBefore(pickup)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "SHIPMENT_DATES_INVALID",
          "Teslim tarihi yüklemeden önce olamaz.");
    }
    // Planlı seferde yeni aralık belge kurallarını yeniden geçer; yoldaki seferde gerçekleşen
    // gecikme kaydı engellenmez.
    boolean recheck = ShipmentTransitions.editLevel(shipment.getStatus()) == EditLevel.FULL;
    List<ShipmentLeg> list = legs.findByShipmentIdOrderBySequenceNo(shipment.getId());
    if (!list.isEmpty()) {
      ShipmentLeg first = list.get(0);
      ShipmentLeg last = list.get(list.size() - 1);
      for (ShipmentLeg leg : list) {
        Instant start =
            leg == first && leg.getPlannedStart().equals(oldPickup)
                ? pickup
                : leg.getPlannedStart();
        Instant end =
            leg == last && leg.getPlannedEnd().equals(oldDelivery) ? delivery : leg.getPlannedEnd();
        if (!start.equals(leg.getPlannedStart()) || !end.equals(leg.getPlannedEnd())) {
          rescheduleLeg(leg, start, end, reason, recheck);
        }
      }
    }
    logShipment(shipment, "plannedPickup", oldPickup, pickup, reason);
    logShipment(shipment, "plannedDelivery", oldDelivery, delivery, reason);
    shipment.reschedule(pickup, delivery);
  }

  /**
   * Etabın yeni aralığında atanmış kaynak başka seferde kullanılıyorsa 409; {@code recheck} ise
   * kaynakların belge/ADR kuralları yeni aralıkta yeniden denetlenir.
   */
  private void rescheduleLeg(
      ShipmentLeg leg, Instant start, Instant end, String reason, boolean recheck) {
    if (end.isBefore(start)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "LEG_DATES_INVALID", "Bitiş başlangıçtan önce olamaz.");
    }
    Set<UUID> resources = new HashSet<>();
    for (UUID resource : new UUID[] {leg.getVehicleId(), leg.getTrailerId(), leg.getDriverId()}) {
      if (resource != null) {
        resources.add(resource);
      }
    }
    if (!resources.isEmpty()) {
      List<ShipmentLeg> conflicts = legs.conflicting(leg.getId(), resources, start, end);
      if (!conflicts.isEmpty()) {
        Shipment other = shipments.findById(conflicts.get(0).getShipmentId()).orElseThrow();
        throw new BusinessException(
            HttpStatus.CONFLICT,
            "ASSIGNMENT_CONFLICT",
            "Kaynak aynı zaman aralığında " + other.getNumber() + " seferinde kullanılıyor.");
      }
    }
    if (recheck) {
      dispatch.recheckCompliance(leg, start, end, hasDangerousGoods(leg.getShipmentId()));
    }
    logLeg(leg, "plannedStart", leg.getPlannedStart(), start, reason);
    logLeg(leg, "plannedEnd", leg.getPlannedEnd(), end, reason);
    leg.reschedule(start, end);
  }

  /**
   * Net tutar değişir, para birimi değişmez. Vergi oranı verilmezse mevcut KDV yüzdesi korunur ve
   * kiracının yuvarlamasıyla uygulanır. Tevkifatlı fiyatta oran yuvarlanmış tutarlardan türetilmez:
   * vergi oranı yeniden seçilmelidir (422 {@code TAX_RATE_REQUIRED}).
   */
  private void reprice(Shipment shipment, PriceChange change, String reason) {
    String currency = shipment.getCurrency();
    PriceBreakdown next;
    if (change.taxRateId() != null) {
      next = pricing.manual(change.net(), currency, change.taxRateId());
    } else {
      PriceBreakdown current = views.readBreakdown(shipment.getBreakdown());
      if (current.withholding() != null && current.withholding().signum() != 0) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "TAX_RATE_REQUIRED",
            "Tevkifatlı fiyat düzeltilirken vergi oranı yeniden seçilmelidir.");
      }
      BigDecimal vatPercent = current.vatPercent() == null ? BigDecimal.ZERO : current.vatPercent();
      next = pricing.manualWithVat(change.net(), currency, vatPercent);
    }
    logShipment(
        shipment,
        "price",
        priceLabel(shipment.getNet().amount(), currency),
        priceLabel(next.net(), currency),
        reason);
    shipment.reprice(next, views.write(next));
  }

  private static String priceLabel(BigDecimal net, String currency) {
    return ShipmentChangeLogService.format(net) + " " + currency;
  }

  // --- DA-1 1.3 / 1.16 yük kalemleri

  /** Kalem yalnız teklif/planlı seferde eklenir. */
  @Transactional
  public ShipmentCargo addCargo(UUID shipmentId, CargoRequest request) {
    Shipment shipment = lock(shipmentId);
    if (ShipmentTransitions.editLevel(shipment.getStatus()) != EditLevel.FULL) {
      throw notEditable(List.of("cargo"));
    }
    CargoRequest next = weighed(request);
    if (next.adrClass() != null) {
      recheckAdr(shipment.getId());
    }
    ShipmentCargo item = cargo.save(new ShipmentCargo(shipment.getId(), next));
    changeLog.record(
        shipment.getId(), ChangeEntity.CARGO, item.getId(), "added", null, cargoLabel(item), null);
    return item;
  }

  /**
   * Teklif/planlı seferde her alan; yüklenmiş/yoldaki seferde yalnız tartım alanları ({@link
   * #RESTRICTED_CARGO_FIELDS}: kantar fişi yüklemeden sonra gelir); teslim ve sonrasında değişmez.
   */
  @Transactional
  public ShipmentCargo updateCargo(UUID cargoId, CargoRequest request) {
    ShipmentCargo item = findCargo(cargoId);
    Shipment shipment = lock(item.getShipmentId());
    CargoRequest next = weighed(request);
    Map<String, Object[]> changes = new java.util.LinkedHashMap<>();
    diff(changes, "description", item.getDescription(), next.description());
    diff(changes, "quantity", item.getQuantity(), next.quantity());
    diff(changes, "packaging", item.getPackaging(), next.packaging());
    diff(changes, "weightKg", item.getWeightKg(), next.weightKg());
    diff(changes, "volumeM3", item.getVolumeM3(), next.volumeM3());
    diff(changes, "adrClass", item.getAdrClass(), next.adrClass());
    diff(changes, "unNumber", item.getUnNumber(), next.unNumber());
    diff(changes, "grossWeightKg", item.getGrossWeightKg(), next.grossWeightKg());
    diff(changes, "tareWeightKg", item.getTareWeightKg(), next.tareWeightKg());
    diff(changes, "receiptNo", item.getReceiptNo(), next.receiptNo());
    diff(changes, "weighbridgeNo", item.getWeighbridgeNo(), next.weighbridgeNo());
    EditLevel level = ShipmentTransitions.editLevel(shipment.getStatus());
    List<String> refused =
        changes.keySet().stream()
            .filter(
                field ->
                    level == EditLevel.NOTES_ONLY
                        || (level == EditLevel.RESTRICTED
                            && !RESTRICTED_CARGO_FIELDS.contains(field)))
            .toList();
    if (!refused.isEmpty()) {
      throw notEditable(refused);
    }
    if (next.adrClass() != null && item.getAdrClass() == null) {
      recheckAdr(shipment.getId());
    }
    changes.forEach(
        (field, values) ->
            changeLog.record(
                shipment.getId(),
                ChangeEntity.CARGO,
                item.getId(),
                field,
                values[0],
                values[1],
                null));
    item.apply(next);
    return item;
  }

  /** Kalem yalnız teklif/planlı seferden silinir (silme işareti + denetim olayı). */
  @Transactional
  public void removeCargo(UUID cargoId) {
    ShipmentCargo item = findCargo(cargoId);
    Shipment shipment = lock(item.getShipmentId());
    if (ShipmentTransitions.editLevel(shipment.getStatus()) != EditLevel.FULL) {
      throw notEditable(List.of("cargo"));
    }
    changeLog.record(
        shipment.getId(),
        ChangeEntity.CARGO,
        item.getId(),
        "removed",
        cargoLabel(item),
        null,
        null);
    item.markDeleted();
    audit.record(AuditEvent.SHIPMENT_CARGO_DELETED, shipment.getNumber(), item.getDescription());
  }

  /** Yüke ADR eklenince atanmış öz filo etaplarının ADR belgeleri denetlenir (BLOCK'ta 422). */
  private void recheckAdr(UUID shipmentId) {
    for (ShipmentLeg leg : legs.findByShipmentIdOrderBySequenceNo(shipmentId)) {
      dispatch.recheckCompliance(leg, leg.getPlannedStart(), leg.getPlannedEnd(), true);
    }
  }

  private boolean hasDangerousGoods(UUID shipmentId) {
    return cargo.findByShipmentIdOrderByCreatedAt(shipmentId).stream()
        .anyMatch(item -> item.getAdrClass() != null && !item.getAdrClass().isBlank());
  }

  private ShipmentCargo findCargo(UUID cargoId) {
    return cargo
        .findById(cargoId)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "CARGO_NOT_FOUND", "Yük kalemi bulunamadı."));
  }

  private static void diff(Map<String, Object[]> changes, String field, Object old, Object next) {
    if (!java.util.Objects.equals(
        ShipmentChangeLogService.format(old), ShipmentChangeLogService.format(next))) {
      changes.put(field, new Object[] {old, next});
    }
  }

  private static String cargoLabel(ShipmentCargo item) {
    BigDecimal weight = item.getWeightKg();
    return weight == null
        ? item.getDescription()
        : item.getDescription() + " " + ShipmentChangeLogService.format(weight) + " kg";
  }

  /**
   * Kantar: brüt ve dara verilirse net = brüt − dara (dara brütten büyük olamaz, verilen net
   * çelişemez). Metin alanları kırpılır, boş metin değer yok sayılır.
   */
  static CargoRequest weighed(CargoRequest request) {
    BigDecimal gross = request.grossWeightKg();
    BigDecimal tare = request.tareWeightKg();
    BigDecimal net = request.weightKg();
    if (gross != null && tare != null) {
      if (tare.compareTo(gross) > 0) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "CARGO_WEIGHT_INVALID",
            "Dara brüt ağırlıktan büyük olamaz.");
      }
      BigDecimal computed = gross.subtract(tare);
      if (net != null && net.compareTo(computed) != 0) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "CARGO_WEIGHT_INVALID",
            "Net ağırlık brüt − dara ile uyuşmuyor.");
      }
      net = computed;
    }
    return new CargoRequest(
        request.description().trim(),
        request.quantity(),
        blankToNull(request.packaging()),
        net,
        request.volumeM3(),
        blankToNull(request.adrClass()),
        blankToNull(request.unNumber()),
        gross,
        tare,
        blankToNull(request.receiptNo()),
        blankToNull(request.weighbridgeNo()));
  }

  private void logShipment(
      Shipment shipment, String field, Object oldValue, Object newValue, String reason) {
    changeLog.record(
        shipment.getId(),
        ChangeEntity.SHIPMENT,
        shipment.getId(),
        field,
        oldValue,
        newValue,
        reason);
  }

  private void logLeg(
      ShipmentLeg leg, String field, Object oldValue, Object newValue, String reason) {
    changeLog.record(
        leg.getShipmentId(), ChangeEntity.LEG, leg.getId(), field, oldValue, newValue, reason);
  }

  /** İstekte yoksa mevcut değer; boş metin değeri temizler. */
  private static String pick(String requested, String current) {
    if (requested == null) {
      return current;
    }
    return blankToNull(requested);
  }

  private static String required(String requested, String current) {
    if (requested == null) {
      return current;
    }
    if (requested.isBlank()) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "ROUTE_REQUIRED", "Çıkış ve varış yeri boş bırakılamaz.");
    }
    return requested.trim();
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private PriceBreakdown priceFor(CreateShipmentRequest request, BigDecimal distance) {
    if (request.quoteLineId() != null) {
      return priceFromQuote(request);
    }
    if (request.manualNet() != null) {
      if (request.currency() == null) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "CURRENCY_REQUIRED", "Elle fiyatta para birimi zorunludur.");
      }
      return pricing.manual(request.manualNet(), request.currency(), request.taxRateId());
    }
    LocalDate date = clock.dateOf(request.plannedPickup());
    return pricing.price(
        new PriceRequest(
            request.accountId(),
            request.tariffId(),
            request.taxRateId(),
            date,
            request.origin(),
            request.destination(),
            request.vehicleType(),
            totalWeightTon(request.cargo()),
            request.pallets(),
            distance,
            request.waitingHours(),
            request.extraStops(),
            request.adr(),
            request.tollAmount(),
            companies.companyOf(request.branchId())));
  }

  /**
   * Teklif fiyatı aynen taşınır; teklif yalnız kabul edilmişse ve aynı müşteriye aitse kullanılır.
   */
  private PriceBreakdown priceFromQuote(CreateShipmentRequest request) {
    QuoteLine line =
        quoteLines
            .findById(request.quoteLineId())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "QUOTE_LINE_NOT_FOUND", "Teklif satırı bulunamadı."));
    Quote quote = quotes.findById(line.getQuoteId()).orElseThrow();
    if (quote.getStatus() != QuoteStatus.ACCEPTED) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "QUOTE_NOT_ACCEPTED",
          "Yalnız kabul edilmiş tekliften sefer açılır.");
    }
    if (!quote.getAccountId().equals(request.accountId())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "QUOTE_ACCOUNT_MISMATCH", "Teklif başka bir müşteriye ait.");
    }
    // Teklifi veren şirket seferi faturalayacak şirketle aynı olmalı (§4.13 #7, K-2).
    if (!quote.getCompanyId().equals(companies.companyOf(request.branchId()))) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "COMPANY_MISMATCH",
          "Teklif seçilen iş yerinin şirketine ait değil.");
    }
    return views.readBreakdown(line.getBreakdown());
  }

  private static BigDecimal totalWeightTon(List<CargoRequest> items) {
    if (items == null) {
      return null;
    }
    BigDecimal kg =
        items.stream()
            .map(ShipmentService::weighed)
            .map(CargoRequest::weightKg)
            .filter(java.util.Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    return kg.signum() == 0 ? null : kg.divide(KG_PER_TON);
  }

  private static BusinessException notFound() {
    return new BusinessException(HttpStatus.NOT_FOUND, "SHIPMENT_NOT_FOUND", "Sefer bulunamadı.");
  }
}
