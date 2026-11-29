package org.ece.blackrose.shipment.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.costshare.domain.CostShare;
import org.ece.blackrose.costshare.domain.CostShareTypes.Status;
import org.ece.blackrose.costshare.service.CostShareService;
import org.ece.blackrose.costshare.service.CostShareService.FreightTarget;
import org.ece.blackrose.crm.service.PricingService;
import org.ece.blackrose.crm.web.CrmDtos.PriceBreakdown;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.finance.service.LedgerService;
import org.ece.blackrose.finance.service.LedgerService.Posting;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.organization.DocumentSeries;
import org.ece.blackrose.organization.DocumentSeriesRepository;
import org.ece.blackrose.organization.DocumentType;
import org.ece.blackrose.shipment.domain.FreightInvoice;
import org.ece.blackrose.shipment.domain.FreightInvoiceLine;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ChargeKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.InvoiceKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.InvoiceStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.domain.TripCost;
import org.ece.blackrose.shipment.repository.BulkInvoiceQuery;
import org.ece.blackrose.shipment.repository.RebillQuery;
import org.ece.blackrose.shipment.repository.RebillQuery.Row;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.FreightInvoiceLineRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.FreightInvoiceRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.TripCostRepository;
import org.ece.blackrose.shipment.web.ShipmentDtos.BulkInvoiceRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.Uninvoiced;
import org.ece.blackrose.shipment.web.ShipmentDtos.UninvoicedRebill;
import org.ece.blackrose.shipment.web.ShipmentDtos.UninvoicedShipment;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Toplu (çok seferli) navlun faturası (P6-B1, DA-1 1.11, 1.23, 1.40). Müşterinin aynı şirket ve
 * para birimindeki teslim edilmiş seferleri ve açık müşteri payları TEK faturada kalem olur; cariye
 * fatura başına tek borç (kaynak {@code FREIGHT_INVOICE}/fatura) yazılır, seferler INVOICED olur.
 * Numara elle girilir; aynı şirkette aynı numarayla gelen aynı istek mevcut faturayı döner (çift
 * gönderim), farklı içerik 409. İptal tüm seferleri DELIVERED'a döndürür, cari ters kayıttır.
 */
@Service
public class BulkFreightInvoiceService {

  static final String SOURCE_INVOICE = "FREIGHT_INVOICE";
  private static final int DESCRIPTION_MAX = 500;
  private static final Set<ShipmentStatus> REBILLABLE_TRIP =
      EnumSet.of(ShipmentStatus.DELIVERED, ShipmentStatus.INVOICED, ShipmentStatus.CLOSED);

  private final BulkInvoiceQuery candidates;
  private final RebillQuery rebills;
  private final ShipmentRepository shipments;
  private final ShipmentService shipmentService;
  private final FreightInvoiceRepository invoices;
  private final FreightInvoiceLineRepository lines;
  private final TripCostRepository costs;
  private final CostShareService costShares;
  private final PricingService pricing;
  private final ExchangeRateService rates;
  private final LedgerService ledger;
  private final BranchScopeService scope;
  private final CompanyResolver companies;
  private final ShipmentViews views;
  private final TenantClock clock;
  private final List<InvoiceCancelGuard> cancelGuards;
  private final DocumentSeriesRepository series;
  private final TripCharges tripCharges;

  @SuppressWarnings("java:S107")
  public BulkFreightInvoiceService(
      BulkInvoiceQuery candidates,
      RebillQuery rebills,
      ShipmentRepository shipments,
      ShipmentService shipmentService,
      FreightInvoiceRepository invoices,
      FreightInvoiceLineRepository lines,
      TripCostRepository costs,
      CostShareService costShares,
      PricingService pricing,
      ExchangeRateService rates,
      LedgerService ledger,
      BranchScopeService scope,
      CompanyResolver companies,
      ShipmentViews views,
      TenantClock clock,
      List<InvoiceCancelGuard> cancelGuards,
      DocumentSeriesRepository series,
      TripCharges tripCharges) {
    this.candidates = candidates;
    this.rebills = rebills;
    this.shipments = shipments;
    this.shipmentService = shipmentService;
    this.invoices = invoices;
    this.lines = lines;
    this.costs = costs;
    this.costShares = costShares;
    this.pricing = pricing;
    this.rates = rates;
    this.ledger = ledger;
    this.scope = scope;
    this.companies = companies;
    this.views = views;
    this.clock = clock;
    this.cancelGuards = cancelGuards;
    this.series = series;
    this.tripCharges = tripCharges;
  }

  /**
   * Kesilmiş faturalar (P6 inceleme 8): tür (ör. {@code BULK}), şirket, müşteri, durum ve fatura
   * tarihi süzgeçli; LIMITED kullanıcıda yalnız kapsamdaki iş yerleri. Tutarlar maskelenmeden döner
   * (denetleyici maskeler).
   */
  @Transactional(readOnly = true)
  public Page<FreightInvoice> list(
      InvoiceKind kind,
      UUID companyId,
      UUID accountId,
      InvoiceStatus status,
      LocalDate from,
      LocalDate to,
      Pageable pageable) {
    BranchFilter filter = scope.filter(companyId, null);
    return invoices.search(
        kind,
        companyId,
        accountId,
        status,
        from == null ? LocalDate.of(1900, 1, 1) : from,
        to == null ? LocalDate.of(9999, 12, 31) : to,
        filter.allBranches(),
        filter.branchIds(),
        pageable);
  }

  /**
   * Toplu faturaya adaylar: faturası kesilmemiş teslim edilmiş seferler (teslim planına göre {@code
   * from}–{@code to}, kiracı günü) ve açık müşteri payları (faturası kesilmiş seferin kalan
   * yansıtma kalemi dahil). İş yeri kapsamı uygulanır; tutarlar maskelenmeden döner (denetleyici
   * maskeler).
   */
  @Transactional(readOnly = true)
  public Uninvoiced uninvoiced(
      UUID accountId, UUID companyId, String currency, LocalDate from, LocalDate to) {
    requireCurrency(currency);
    if (from != null && to != null && to.isBefore(from)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "DATE_RANGE_INVALID", "Bitiş tarihi başlangıçtan önce olamaz.");
    }
    scope.requireCompanyVisible(companyId);
    Set<UUID> allowed = scope.allowedOrNull();
    List<BulkInvoiceQuery.Row> rows =
        candidates.candidates(
            new BulkInvoiceQuery.Criteria(
                accountId,
                companyId,
                currency,
                allowed,
                from == null ? null : clock.startOf(from),
                to == null ? null : clock.startOf(to.plusDays(1))));
    Map<UUID, List<TripCharges.Charge>> extras =
        tripCharges.of(shipments.findAllById(rows.stream().map(BulkInvoiceQuery.Row::id).toList()));
    List<UninvoicedShipment> trips =
        rows.stream()
            .map(
                row ->
                    new UninvoicedShipment(
                        row.id(),
                        row.number(),
                        row.origin(),
                        row.destination(),
                        row.plannedPickup(),
                        row.plannedDelivery(),
                        row.branchId(),
                        row.branchName(),
                        row.plates(),
                        new Money(row.net(), row.currency()),
                        new Money(row.vat(), row.currency()),
                        new Money(row.withholding(), row.currency()),
                        new Money(row.total(), row.currency()),
                        new Money(
                            TripCharges.total(extras.getOrDefault(row.id(), List.of())),
                            row.currency())))
            .toList();
    Map<UUID, UUID> companyOfBranch = new HashMap<>();
    List<UninvoicedRebill> items =
        rebills
            .rows(
                new RebillQuery.Criteria(allowed, null, List.of(accountId), null, null, null),
                "r.paid_on asc",
                BulkInvoiceQuery.LIMIT,
                0)
            .stream()
            .filter(row -> rebillable(row, accountId, currency))
            .filter(
                row ->
                    companyId.equals(
                        companyOfBranch.computeIfAbsent(row.branchId(), companies::companyOf)))
            .map(
                row ->
                    new UninvoicedRebill(
                        row.shareId(),
                        row.id(),
                        row.shipmentId(),
                        row.shipmentNumber(),
                        row.kind(),
                        row.description(),
                        new Money(row.amount(), row.currency()),
                        row.paidOn()))
            .toList();
    return new Uninvoiced(trips, items);
  }

  private static boolean rebillable(Row row, UUID accountId, String currency) {
    return row.shipmentId() != null
        && accountId.equals(row.accountId())
        && accountId.equals(row.shipmentAccountId())
        && currency.equals(row.currency())
        && row.shipmentStatus() != null
        && REBILLABLE_TRIP.contains(ShipmentStatus.valueOf(row.shipmentStatus()));
  }

  private record Amounts(
      BigDecimal net, BigDecimal vat, BigDecimal withholding, BigDecimal total) {}

  /**
   * Fatura kalemi: sefer navlunu ({@code shipmentId}), yansıtılan gider ({@code tripCostId}) ya da
   * seferin ek alacağı ({@code kind}: bekleme / durak masrafı, P9-B2).
   */
  private record Charge(
      UUID shipmentId,
      UUID tripCostId,
      CostShare share,
      String description,
      Amounts price,
      ChargeKind kind,
      UUID stopId) {}

  @Transactional
  public FreightInvoice issue(BulkInvoiceRequest request) {
    List<UUID> shipmentIds = request.shipmentIds() == null ? List.of() : request.shipmentIds();
    List<UUID> shareIds = request.rebillShareIds() == null ? List.of() : request.rebillShareIds();
    if (shipmentIds.isEmpty() && shareIds.isEmpty()) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "BULK_INVOICE_EMPTY",
          "Faturaya en az bir sefer ya da kalem seçin.");
    }
    if (new LinkedHashSet<>(shipmentIds).size() != shipmentIds.size()) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "SHIPMENT_DUPLICATED", "Bir sefer faturaya bir kez eklenir.");
    }
    if (new LinkedHashSet<>(shareIds).size() != shareIds.size()) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "COST_DUPLICATED", "Bir gider faturaya bir kez eklenir.");
    }
    if (request.dueDate().isBefore(request.invoiceDate())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "INVOICE_DATES_INVALID", "Vade, fatura tarihinden önce olamaz.");
    }
    UUID accountId = request.accountId();
    UUID companyId = request.companyId();
    String currency = request.currency();
    String number = request.number().strip();
    scope.requireCompanyVisible(companyId);

    // Seferler sabit sırayla kilitlenir: eş zamanlı iki istekte ikincisi birincinin sonucunu görür.
    Map<UUID, Shipment> locked = new HashMap<>();
    shipmentIds.stream().sorted().forEach(id -> locked.put(id, shipmentService.lock(id)));
    List<Shipment> trips = shipmentIds.stream().map(locked::get).toList();
    trips.forEach(trip -> scope.requireVisible(trip.getBranchId()));

    FreightInvoice existing = invoices.findByCompanyIdAndNumber(companyId, number).orElse(null);
    if (existing != null) {
      if (sameRequest(existing, accountId, currency, shipmentIds, shareIds)) {
        return existing;
      }
      throw numberTaken(number);
    }
    requireOutsideSeries(companyId, number);
    for (Shipment trip : trips) {
      requireInvoiceable(trip, accountId, companyId, currency);
    }
    List<Charge> charges = new ArrayList<>();
    Map<UUID, String> plates = candidates.plates(shipmentIds);
    for (Shipment trip : trips) {
      charges.add(
          new Charge(
              trip.getId(),
              null,
              null,
              freightDescription(trip, plates.get(trip.getId())),
              new Amounts(
                  trip.getNet().amount(),
                  trip.getVat().amount(),
                  trip.getWithholding().amount(),
                  trip.getTotal().amount()),
              null,
              null));
      charges.addAll(extraCharges(trip, request));
    }
    charges.addAll(rebillCharges(shareIds, accountId, companyId, currency, request));

    BigDecimal net = BigDecimal.ZERO;
    BigDecimal vat = BigDecimal.ZERO;
    BigDecimal withholding = BigDecimal.ZERO;
    BigDecimal total = BigDecimal.ZERO;
    for (Charge charge : charges) {
      net = net.add(charge.price().net());
      vat = vat.add(charge.price().vat());
      withholding = withholding.add(charge.price().withholding());
      total = total.add(charge.price().total());
    }
    BigDecimal netTl =
        rates
            .convert(new Money(net, currency), request.invoiceDate(), request.exchangeRate())
            .tlAmount();
    UUID branchId =
        trips.isEmpty() ? charges.get(0).share().getBranchId() : trips.get(0).getBranchId();
    FreightInvoice invoice;
    try {
      invoice =
          invoices.saveAndFlush(
              FreightInvoice.bulk(
                  number,
                  accountId,
                  branchId,
                  companyId,
                  request.invoiceDate(),
                  request.dueDate(),
                  new Money(net, currency),
                  new Money(vat, currency),
                  new Money(withholding, currency),
                  new Money(total, currency),
                  netTl));
    } catch (DataIntegrityViolationException ex) {
      throw numberTaken(number);
    }
    for (Charge charge : charges) {
      Amounts price = charge.price();
      BigDecimal lineTl =
          rates
              .convert(
                  new Money(price.net(), currency), request.invoiceDate(), request.exchangeRate())
              .tlAmount();
      FreightInvoiceLine line;
      if (charge.kind() != null) {
        line =
            FreightInvoiceLine.chargeLine(
                invoice.getId(),
                charge.shipmentId(),
                charge.kind(),
                charge.stopId(),
                charge.description(),
                new Money(price.net(), currency),
                new Money(price.vat(), currency),
                new Money(price.withholding(), currency),
                new Money(price.total(), currency),
                lineTl);
      } else {
        line =
            charge.shipmentId() != null
                ? FreightInvoiceLine.shipmentLine(
                    invoice.getId(),
                    charge.shipmentId(),
                    charge.description(),
                    new Money(price.net(), currency),
                    new Money(price.vat(), currency),
                    new Money(price.withholding(), currency),
                    new Money(price.total(), currency),
                    lineTl)
                : new FreightInvoiceLine(
                        invoice.getId(),
                        charge.tripCostId(),
                        charge.share().getId(),
                        charge.description(),
                        new Money(price.net(), currency),
                        new Money(price.vat(), currency),
                        new Money(price.withholding(), currency),
                        new Money(price.total(), currency))
                    .withNetTl(lineTl);
      }
      lines.save(line);
      if (charge.share() != null) {
        charge.share().markInvoiced(null);
      }
    }
    // Cariye tek kayıt: başlık toplamı tüm kalemleri içerir.
    ledger.post(
        new Posting(
            accountId,
            branchId,
            Direction.DEBIT,
            invoice.getTotal(),
            request.invoiceDate(),
            "Toplu navlun faturası " + number,
            SOURCE_INVOICE,
            invoice.getId(),
            request.exchangeRate()));
    for (Shipment trip : trips) {
      shipmentService.move(trip, ShipmentStatus.INVOICED, number);
    }
    return invoice;
  }

  private void requireInvoiceable(Shipment trip, UUID accountId, UUID companyId, String currency) {
    if (!accountId.equals(trip.getAccountId())) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "BULK_INVOICE_ACCOUNT_MISMATCH",
          "Sefer başka bir müşterinin: " + trip.getNumber());
    }
    if (!companyId.equals(companies.companyOf(trip.getBranchId()))) {
      throw companyMismatch(trip.getNumber());
    }
    if (!currency.equals(trip.getCurrency())) {
      throw currencyMismatch(trip.getNumber());
    }
    if (trip.getStatus() != ShipmentStatus.DELIVERED) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "INVOICE_NOT_ALLOWED",
          "Yalnız faturası kesilmemiş teslim edilmiş sefer faturalanır: " + trip.getNumber());
    }
  }

  /**
   * Seçilen açık müşteri payları: faturanın müşterisine, şirketine ve para birimine ait olmalı;
   * seferi teslim edilmiş ya da faturalanmış olmalı. Fiyat tek seferli faturadaki kuralla.
   */
  private List<Charge> rebillCharges(
      List<UUID> shareIds,
      UUID accountId,
      UUID companyId,
      String currency,
      BulkInvoiceRequest request) {
    Map<UUID, Row> rows =
        rebills.rowsOfShares(shareIds).stream()
            .collect(Collectors.toMap(Row::shareId, Function.identity(), (a, b) -> a));
    List<Charge> result = new ArrayList<>();
    for (UUID shareId : shareIds) {
      Row row = rows.get(shareId);
      if (row == null || row.shipmentId() == null) {
        throw new BusinessException(
            HttpStatus.CONFLICT,
            "REBILL_NOT_OPEN",
            "Kalem faturalanabilir açık bir yansıtma kalemi değil.");
      }
      Shipment trip = shipments.findById(row.shipmentId()).orElseThrow();
      scope.requireVisible(trip.getBranchId());
      FreightTarget target = costShares.freightTarget(shareId, trip.getId(), accountId);
      CostShare share = target.share();
      if (!accountId.equals(share.getAccountId()) || !accountId.equals(trip.getAccountId())) {
        throw new BusinessException(
            HttpStatus.CONFLICT,
            "BULK_INVOICE_ACCOUNT_MISMATCH",
            "Gider başka bir müşteriye yansıtılacak: " + trip.getNumber());
      }
      if (!companyId.equals(share.getCompanyId())) {
        throw companyMismatch(trip.getNumber());
      }
      if (!currency.equals(share.getMoney().currency())) {
        throw currencyMismatch(trip.getNumber());
      }
      if (share.getStatus() != Status.OPEN || !REBILLABLE_TRIP.contains(trip.getStatus())) {
        throw new BusinessException(
            HttpStatus.CONFLICT,
            "REBILL_NOT_OPEN",
            "Kalem faturalanabilir açık bir yansıtma kalemi değil: " + trip.getNumber());
      }
      BigDecimal vatPercent = null;
      if (request.rebillTaxRateId() == null) {
        PriceBreakdown current = views.readBreakdown(trip.getBreakdown());
        vatPercent = current.vatPercent() == null ? BigDecimal.ZERO : current.vatPercent();
      }
      TripCost cost = costs.findById(target.tripCostId()).orElseThrow();
      PriceBreakdown price =
          TripFinanceService.rebillPrice(
              pricing,
              share.getMoney().amount(),
              target.gross(),
              currency,
              request.rebillTaxRateId(),
              vatPercent);
      result.add(
          new Charge(
              null,
              target.tripCostId(),
              share,
              truncate(TripFinanceService.lineDescription(cost) + " · " + trip.getNumber()),
              new Amounts(price.net(), price.vat(), price.withholding(), price.total()),
              null,
              null));
    }
    return result;
  }

  /**
   * Seferin bekleme ve durak masrafı kalemleri (P9-B2). KDV yansıtma kalemiyle aynı kuralla: {@code
   * rebillTaxRateId}, boşsa seferin KDV yüzdesi (tevkifatsız).
   */
  private List<Charge> extraCharges(Shipment trip, BulkInvoiceRequest request) {
    List<TripCharges.Charge> extras = tripCharges.of(trip);
    if (extras.isEmpty()) {
      return List.of();
    }
    BigDecimal vatPercent = null;
    if (request.rebillTaxRateId() == null) {
      PriceBreakdown current = views.readBreakdown(trip.getBreakdown());
      vatPercent = current.vatPercent() == null ? BigDecimal.ZERO : current.vatPercent();
    }
    List<Charge> result = new ArrayList<>();
    for (TripCharges.Charge extra : extras) {
      PriceBreakdown price =
          TripFinanceService.rebillPrice(
              pricing,
              extra.amount(),
              false,
              trip.getCurrency(),
              request.rebillTaxRateId(),
              vatPercent);
      result.add(
          new Charge(
              trip.getId(),
              null,
              null,
              extra.description(),
              new Amounts(price.net(), price.vat(), price.withholding(), price.total()),
              extra.kind(),
              extra.stopId()));
    }
    return result;
  }

  private boolean sameRequest(
      FreightInvoice existing,
      UUID accountId,
      String currency,
      List<UUID> shipmentIds,
      List<UUID> shareIds) {
    if (existing.getKind() != InvoiceKind.BULK
        || existing.getStatus() != InvoiceStatus.ISSUED
        || !accountId.equals(existing.getAccountId())
        || !currency.equals(existing.getCurrency())) {
      return false;
    }
    List<FreightInvoiceLine> current = lines.findByInvoiceIdOrderByCreatedAt(existing.getId());
    Set<UUID> billedTrips =
        current.stream()
            .map(FreightInvoiceLine::getShipmentId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
    Set<UUID> billedShares =
        current.stream()
            .map(FreightInvoiceLine::getCostShareId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
    return billedTrips.equals(Set.copyOf(shipmentIds)) && billedShares.equals(Set.copyOf(shareIds));
  }

  /**
   * Toplu faturanın iptali (mevcut iptal ucundan): tüm seferler INVOICED olmalı (kapanmış sefer
   * varsa 409); cari ters kayıt, kalemler silinir, paylar açılır, seferler DELIVERED'a döner.
   */
  @Transactional
  public FreightInvoice cancel(FreightInvoice invoice, LocalDate date) {
    List<FreightInvoiceLine> current = lines.findByInvoiceIdOrderByCreatedAt(invoice.getId());
    List<Shipment> trips =
        current.stream()
            .map(FreightInvoiceLine::getShipmentId)
            .filter(Objects::nonNull)
            .sorted()
            .map(shipmentService::lock)
            .toList();
    for (Shipment trip : trips) {
      if (trip.getStatus() != ShipmentStatus.INVOICED) {
        throw new BusinessException(
            HttpStatus.CONFLICT,
            "INVOICE_NOT_CANCELLABLE",
            "Kapanmış seferin faturası iptal edilemez: " + trip.getNumber());
      }
    }
    cancelGuards.forEach(guard -> guard.ensureCancellable(invoice.getId()));
    ledger.reverseSource(
        SOURCE_INVOICE, invoice.getId(), date, "Fatura iptali " + invoice.getNumber());
    invoice.cancel();
    current.forEach(FreightInvoiceLine::markDeleted);
    costShares.releaseFreight(
        current.stream().map(FreightInvoiceLine::getCostShareId).filter(Objects::nonNull).toList());
    for (Shipment trip : trips) {
      shipmentService.move(trip, ShipmentStatus.DELIVERED, "İptal " + invoice.getNumber());
    }
    return invoice;
  }

  private static String freightDescription(Shipment trip, String plates) {
    StringBuilder text = new StringBuilder("Navlun · ").append(trip.getNumber());
    if (plates != null && !plates.isBlank()) {
      text.append(" · ").append(plates);
    }
    text.append(" · ").append(trip.getOrigin()).append(" → ").append(trip.getDestination());
    return truncate(text.toString());
  }

  private static String truncate(String text) {
    return text.length() > DESCRIPTION_MAX ? text.substring(0, DESCRIPTION_MAX) : text;
  }

  private static void requireCurrency(String currency) {
    if (currency == null || !currency.matches("^[A-Z]{3}$")) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "CURRENCY_INVALID", "Para birimi üç büyük harfli koddur.");
    }
  }

  /**
   * Elle girilen numara şirketin otomatik navlun faturası serisinin biçiminde olamaz ({@code
   * ÖNEK-YYYY-sıra}): seri sayacı o numaraya geldiğinde tek seferli fatura ve iptal bedeli faturası
   * tekil dizine takılır ve seri kalıcı olarak kilitlenirdi. 409 {@code INVOICE_NUMBER_RESERVED}.
   */
  private void requireOutsideSeries(UUID companyId, String number) {
    for (DocumentSeries row : series.findByCompanyIdOrderByDocTypeAscYearAsc(companyId)) {
      if (row.getDocType() == DocumentType.FREIGHT_INVOICE
          && row.getPrefix() != null
          && Pattern.matches(Pattern.quote(row.getPrefix()) + "-\\d{4}-\\d+", number)) {
        throw new BusinessException(
            HttpStatus.CONFLICT,
            "INVOICE_NUMBER_RESERVED",
            "Bu numara biçimi ("
                + row.getPrefix()
                + "-YIL-SIRA) şirketin otomatik fatura serisine ayrılmış; başka bir numara yazın.");
      }
    }
  }

  private static BusinessException numberTaken(String number) {
    return new BusinessException(
        HttpStatus.CONFLICT,
        "INVOICE_NUMBER_TAKEN",
        "Bu şirkette " + number + " numaralı fatura zaten var.");
  }

  private static BusinessException companyMismatch(String shipmentNumber) {
    return new BusinessException(
        HttpStatus.CONFLICT,
        "BULK_INVOICE_COMPANY_MISMATCH",
        "Kalem faturanın şirketine ait değil: " + shipmentNumber);
  }

  private static BusinessException currencyMismatch(String shipmentNumber) {
    return new BusinessException(
        HttpStatus.CONFLICT,
        "BULK_INVOICE_CURRENCY_MISMATCH",
        "Kalemin para birimi faturanınkiyle aynı olmalı: " + shipmentNumber);
  }
}
