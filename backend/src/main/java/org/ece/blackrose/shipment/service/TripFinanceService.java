package org.ece.blackrose.shipment.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.ece.blackrose.common.completeness.CompletenessRule;
import org.ece.blackrose.common.completeness.CompletenessRules;
import org.ece.blackrose.common.completeness.CompletenessService;
import org.ece.blackrose.common.completeness.CompletenessTypes.Subject;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.common.money.RebillOwner;
import org.ece.blackrose.costshare.domain.CostShare;
import org.ece.blackrose.costshare.domain.CostShareTypes.SourceType;
import org.ece.blackrose.costshare.domain.CostShareTypes.Status;
import org.ece.blackrose.costshare.service.CostShareService;
import org.ece.blackrose.costshare.service.CostShareService.FreightTarget;
import org.ece.blackrose.crm.service.PricingService;
import org.ece.blackrose.crm.web.CrmDtos.PriceBreakdown;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.ece.blackrose.finance.domain.PaymentPlan;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.finance.service.LedgerService;
import org.ece.blackrose.finance.service.LedgerService.Posting;
import org.ece.blackrose.finance.service.PaymentPlanService;
import org.ece.blackrose.finance.web.FinanceDtos.CreatePlanRequest;
import org.ece.blackrose.fleet.domain.VehicleExpense;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleExpenseRepository;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyIdentityService;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.organization.DocumentNumberService;
import org.ece.blackrose.organization.DocumentType;
import org.ece.blackrose.personnel.perdiem.PerDiemRepositories.PerDiemRepository;
import org.ece.blackrose.personnel.perdiem.PerDiemTypes.PerDiemStatus;
import org.ece.blackrose.personnel.service.PersonnelService;
import org.ece.blackrose.shipment.domain.FreightInvoice;
import org.ece.blackrose.shipment.domain.FreightInvoiceLine;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentLeg;
import org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.InvoiceKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.InvoiceStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.TripCostStatus;
import org.ece.blackrose.shipment.domain.TripCost;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.FreightInvoiceLineRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.FreightInvoiceRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentLegRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.SubcontractQueryRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.TripCostRepository;
import org.ece.blackrose.shipment.web.ShipmentDtos.ApproveCostRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.ApprovedCost;
import org.ece.blackrose.shipment.web.ShipmentDtos.CancelWithCostsRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.CancellationFee;
import org.ece.blackrose.shipment.web.ShipmentDtos.CloseShipmentRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.FreightInvoicePreview;
import org.ece.blackrose.shipment.web.ShipmentDtos.FreightInvoicePreviewLine;
import org.ece.blackrose.shipment.web.ShipmentDtos.IssueInvoiceRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.ProfitCostKindResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.ProfitResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.ReverseCostRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.SaveCostRequest;
import org.ece.blackrose.shipment.web.ShipmentDtos.SaveRebillRequest;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Operasyondan finansa geçiş. Gelir yalnız fatura kesilince yazılır. Cariye bağlı sefer gideri
 * ONAYLANDIĞI ANDA tedarikçi/taşeron carisine yazılır (P5-B6, DA 1.10); kapanış yalnız o ana dek
 * onaylanmamış açık giderleri yazar ve eksikleri kayda geçirir, engellemez. Kayıtlar kaynak belgeye
 * bağlı olduğu için tekrar denemede çoğalmaz; iptal ters kayıttır.
 */
@Service
public class TripFinanceService {

  private static final String SOURCE_INVOICE = "FREIGHT_INVOICE";
  private static final String SOURCE_COST = "TRIP_COST";
  private static final BigDecimal HUNDRED = new BigDecimal("100");
  private static final int PERCENT_SCALE = 2;

  public record InvoicePdf(String fileName, byte[] content) {}

  private final ShipmentRepository shipments;
  private final FreightInvoiceRepository invoices;
  private final TripCostRepository costs;
  private final VehicleExpenseRepository vehicleExpenses;
  private final ShipmentService shipmentService;
  private final LedgerService ledger;
  private final PaymentPlanService plans;
  private final ExchangeRateService rates;
  private final ShipmentViews views;
  private final CompanyIdentityService identities;
  private final TenantClock clock;
  private final CompanyResolver companies;
  private final List<InvoiceCancelGuard> cancelGuards;
  private final DocumentNumberService numbers;
  private final BranchScopeService scope;
  private final ProfitBasis profitBasis;
  private final PricingService pricing;
  private final AuditService audit;
  private final FreightInvoiceLineRepository lines;
  private final AccountRepository accounts;
  private final CostShareService costShares;
  private final SubcontractQueryRepository queries;
  private final CompletenessService completeness;
  private final BulkFreightInvoiceService bulk;
  private final TripCharges tripCharges;
  private final ShipmentLegRepository legs;
  private final PersonnelService personnel;
  private final PerDiemRepository perDiems;

  @SuppressWarnings("java:S107")
  public TripFinanceService(
      ShipmentRepository shipments,
      FreightInvoiceRepository invoices,
      TripCostRepository costs,
      VehicleExpenseRepository vehicleExpenses,
      ShipmentService shipmentService,
      LedgerService ledger,
      PaymentPlanService plans,
      ExchangeRateService rates,
      ShipmentViews views,
      CompanyIdentityService identities,
      TenantClock clock,
      List<InvoiceCancelGuard> cancelGuards,
      CompanyResolver companies,
      DocumentNumberService numbers,
      BranchScopeService scope,
      ProfitBasis profitBasis,
      PricingService pricing,
      AuditService audit,
      FreightInvoiceLineRepository lines,
      AccountRepository accounts,
      CostShareService costShares,
      SubcontractQueryRepository queries,
      CompletenessService completeness,
      BulkFreightInvoiceService bulk,
      TripCharges tripCharges,
      ShipmentLegRepository legs,
      PersonnelService personnel,
      PerDiemRepository perDiems) {
    this.legs = legs;
    this.personnel = personnel;
    this.perDiems = perDiems;
    this.bulk = bulk;
    this.tripCharges = tripCharges;
    this.costShares = costShares;
    this.queries = queries;
    this.completeness = completeness;
    this.lines = lines;
    this.accounts = accounts;
    this.pricing = pricing;
    this.audit = audit;
    this.scope = scope;
    this.profitBasis = profitBasis;
    this.numbers = numbers;
    this.companies = companies;
    this.cancelGuards = cancelGuards;
    this.shipments = shipments;
    this.invoices = invoices;
    this.costs = costs;
    this.vehicleExpenses = vehicleExpenses;
    this.shipmentService = shipmentService;
    this.ledger = ledger;
    this.plans = plans;
    this.rates = rates;
    this.views = views;
    this.identities = identities;
    this.clock = clock;
  }

  @Transactional
  public FreightInvoice issueInvoice(UUID shipmentId, IssueInvoiceRequest request) {
    Shipment shipment = shipmentService.lock(shipmentId);
    List<RebillLine> extra = invoiceableLines(shipment, request);
    String currency = shipment.getCurrency();
    BigDecimal net = shipment.getNet().amount();
    BigDecimal vat = shipment.getVat().amount();
    BigDecimal withholding = shipment.getWithholding().amount();
    BigDecimal total = shipment.getTotal().amount();
    for (RebillLine line : extra) {
      net = net.add(line.price().net());
      vat = vat.add(line.price().vat());
      withholding = withholding.add(line.price().withholding());
      total = total.add(line.price().total());
    }
    var conversion =
        rates.convert(new Money(net, currency), request.invoiceDate(), request.exchangeRate());
    UUID companyId = companies.companyOf(shipment.getBranchId());
    String number = nextInvoiceNumber(companyId, request.invoiceDate());
    FreightInvoice invoice =
        invoices.save(
            extra.isEmpty()
                ? new FreightInvoice(
                    number,
                    shipment,
                    companyId,
                    request.invoiceDate(),
                    request.dueDate(),
                    conversion.tlAmount())
                : new FreightInvoice(
                    number,
                    shipment,
                    companyId,
                    InvoiceKind.FREIGHT,
                    request.invoiceDate(),
                    request.dueDate(),
                    new Money(net, currency),
                    new Money(vat, currency),
                    new Money(withholding, currency),
                    new Money(total, currency),
                    conversion.tlAmount()));
    for (RebillLine line : extra) {
      if (line.charge() != null) {
        lines.save(
            FreightInvoiceLine.chargeLine(
                invoice.getId(),
                shipment.getId(),
                line.charge().kind(),
                line.charge().stopId(),
                line.description(),
                new Money(line.price().net(), currency),
                new Money(line.price().vat(), currency),
                new Money(line.price().withholding(), currency),
                new Money(line.price().total(), currency),
                null));
        continue;
      }
      lines.save(
          new FreightInvoiceLine(
              invoice.getId(),
              line.tripCostId(),
              line.share().getId(),
              line.description(),
              new Money(line.price().net(), currency),
              new Money(line.price().vat(), currency),
              new Money(line.price().withholding(), currency),
              new Money(line.price().total(), currency)));
      line.share().markInvoiced(null);
    }
    // Cariye tek kayıt: başlık toplamı kalemleri içerir, kalem başına yazım yapılmaz.
    ledger.post(
        new Posting(
            shipment.getAccountId(),
            shipment.getBranchId(),
            Direction.DEBIT,
            invoice.getTotal(),
            request.invoiceDate(),
            "Navlun faturası " + number,
            SOURCE_INVOICE,
            invoice.getId(),
            request.exchangeRate()));
    shipmentService.move(shipment, ShipmentStatus.INVOICED, number);
    return invoice;
  }

  /** Fatura ek kalemi: yansıtılan pay ya da (P9-B2) bekleme / durak masrafı ({@code charge}). */
  private record RebillLine(
      CostShare share,
      UUID tripCostId,
      String description,
      PriceBreakdown price,
      TripCharges.Charge charge) {}

  /** Fatura kesme ve önizlemenin ortak denetimi ve ek kalemleri (yansıtma + bekleme/durak). */
  private List<RebillLine> invoiceableLines(Shipment shipment, IssueInvoiceRequest request) {
    if (shipment.getStatus() != ShipmentStatus.DELIVERED) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "INVOICE_NOT_ALLOWED", "Yalnız teslim edilmiş sefer faturalanır.");
    }
    if (request.dueDate().isBefore(request.invoiceDate())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "INVOICE_DATES_INVALID", "Vade, fatura tarihinden önce olamaz.");
    }
    List<RebillLine> extra = new ArrayList<>(rebillLines(shipment, request));
    extra.addAll(chargeLines(shipment, request));
    return extra;
  }

  /**
   * Fatura önizlemesi (P9-B5, 1.31): {@link #issueInvoice} ile aynı denetim ve kalemler; fatura,
   * cari hareketi ya da durum değişikliği yazılmaz. Tutarlar seferin para birimindedir (kur çevrimi
   * kesimde yapılır).
   */
  @Transactional(readOnly = true)
  public FreightInvoicePreview previewInvoice(UUID shipmentId, IssueInvoiceRequest request) {
    Shipment shipment = shipmentService.get(shipmentId);
    List<RebillLine> extra = invoiceableLines(shipment, request);
    String currency = shipment.getCurrency();
    List<FreightInvoicePreviewLine> result = new ArrayList<>();
    result.add(
        new FreightInvoicePreviewLine(
            "FREIGHT",
            "Navlun " + shipment.getOrigin() + " - " + shipment.getDestination(),
            null,
            null,
            shipment.getNet(),
            shipment.getVat(),
            shipment.getWithholding(),
            shipment.getTotal()));
    BigDecimal net = shipment.getNet().amount();
    BigDecimal vat = shipment.getVat().amount();
    BigDecimal withholding = shipment.getWithholding().amount();
    BigDecimal total = shipment.getTotal().amount();
    for (RebillLine line : extra) {
      PriceBreakdown price = line.price();
      result.add(
          new FreightInvoicePreviewLine(
              line.charge() != null ? "CHARGE" : "REBILL",
              line.description(),
              line.tripCostId(),
              line.charge() != null ? line.charge().kind() : null,
              new Money(price.net(), currency),
              new Money(price.vat(), currency),
              new Money(price.withholding(), currency),
              new Money(price.total(), currency)));
      net = net.add(price.net());
      vat = vat.add(price.vat());
      withholding = withholding.add(price.withholding());
      total = total.add(price.total());
    }
    return new FreightInvoicePreview(
        shipment.getId(),
        currency,
        result,
        new Money(net, currency),
        new Money(vat, currency),
        new Money(withholding, currency),
        new Money(total, currency));
  }

  /**
   * Bekleme ve durak masrafı kalemleri (P9-B2): yansıtma kalemiyle aynı KDV kuralı; başlık
   * toplamına girer, cariye fatura başına tek kayıt yazılır.
   */
  private List<RebillLine> chargeLines(Shipment shipment, IssueInvoiceRequest request) {
    List<TripCharges.Charge> charges = tripCharges.of(shipment);
    if (charges.isEmpty()) {
      return List.of();
    }
    BigDecimal vatPercent = null;
    if (request.rebillTaxRateId() == null) {
      PriceBreakdown current = views.readBreakdown(shipment.getBreakdown());
      vatPercent = current.vatPercent() == null ? BigDecimal.ZERO : current.vatPercent();
    }
    List<RebillLine> result = new ArrayList<>();
    for (TripCharges.Charge charge : charges) {
      result.add(
          new RebillLine(
              null,
              null,
              charge.description(),
              rebillPrice(charge.amount(), false, shipment.getCurrency(), request, vatPercent),
              charge));
    }
    return result;
  }

  /**
   * Faturaya kalem olacak müşteri payları (1.40, P4b-B4). Kimlik pay ya da (eski istemci) sefer
   * gideri kimliğidir. Pay bu seferin sefer giderine bağlı, açık, faturanın müşterisine ait ve
   * seferin para biriminde olmalıdır. Kalem tutarı pay tutarıdır; KDV verilen vergi oranıyla, yoksa
   * seferin KDV yüzdesiyle (tevkifatsız) hesaplanır.
   */
  private List<RebillLine> rebillLines(Shipment shipment, IssueInvoiceRequest request) {
    List<UUID> ids = request.rebillCostIds() == null ? List.of() : request.rebillCostIds();
    if (ids.isEmpty()) {
      return List.of();
    }
    if (new LinkedHashSet<>(ids).size() != ids.size()) {
      throw duplicatedLine();
    }
    String currency = shipment.getCurrency();
    BigDecimal vatPercent = null;
    if (request.rebillTaxRateId() == null) {
      PriceBreakdown current = views.readBreakdown(shipment.getBreakdown());
      vatPercent = current.vatPercent() == null ? BigDecimal.ZERO : current.vatPercent();
    }
    Set<UUID> seen = new HashSet<>();
    List<RebillLine> result = new ArrayList<>();
    for (UUID id : ids) {
      FreightTarget target =
          costShares.freightTarget(id, shipment.getId(), shipment.getAccountId());
      CostShare share = target.share();
      TripCost cost = costs.findById(target.tripCostId()).orElseThrow();
      String label = costLabel(cost.getKind());
      if (!seen.add(share.getId())) {
        throw duplicatedLine();
      }
      if (share.getStatus() != Status.OPEN) {
        throw new BusinessException(
            HttpStatus.CONFLICT, "REBILL_ALREADY_INVOICED", "Gider başka bir faturada: " + label);
      }
      if (!shipment.getAccountId().equals(share.getAccountId())) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "REBILL_ACCOUNT_MISMATCH",
            "Gider başka bir müşteriye yansıtılacak: " + label);
      }
      if (!currency.equals(share.getMoney().currency())) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "REBILL_CURRENCY_MISMATCH",
            "Giderin para birimi faturanınkiyle aynı olmalı: " + label);
      }
      result.add(
          new RebillLine(
              share,
              target.tripCostId(),
              lineDescription(cost),
              rebillPrice(share.getMoney().amount(), target.gross(), currency, request, vatPercent),
              null));
    }
    return result;
  }

  private static BusinessException duplicatedLine() {
    return new BusinessException(
        HttpStatus.BAD_REQUEST, "COST_DUPLICATED", "Bir gider faturaya bir kez eklenir.");
  }

  /**
   * Kalemin fiyatı. Cariye bağlı giderin tutarı nettir (KDV ayrı alandadır). Araç masrafından
   * bağlanan giderin tutarı ödenen (KDV dahil) tutardır: net, KDV oranıyla ayrıştırılır; aksi halde
   * müşteriye KDV iki kez yansır.
   */
  private PriceBreakdown rebillPrice(
      BigDecimal amount,
      boolean gross,
      String currency,
      IssueInvoiceRequest request,
      BigDecimal vatPercent) {
    return rebillPrice(pricing, amount, gross, currency, request.rebillTaxRateId(), vatPercent);
  }

  /** Kalem fiyatı (tek seferli ve toplu fatura, P6-B1 ortak kural). */
  static PriceBreakdown rebillPrice(
      PricingService pricing,
      BigDecimal amount,
      boolean gross,
      String currency,
      UUID taxRateId,
      BigDecimal vatPercent) {
    PriceBreakdown price = price(pricing, amount, currency, taxRateId, vatPercent);
    if (!gross || price.vatPercent().signum() == 0) {
      return price;
    }
    BigDecimal net =
        amount
            .multiply(HUNDRED)
            .divide(HUNDRED.add(price.vatPercent()), PERCENT_SCALE, RoundingMode.HALF_UP);
    return price(pricing, net, currency, taxRateId, vatPercent);
  }

  private static PriceBreakdown price(
      PricingService pricing,
      BigDecimal net,
      String currency,
      UUID taxRateId,
      BigDecimal vatPercent) {
    return taxRateId != null
        ? pricing.manual(net, currency, taxRateId)
        : pricing.manualWithVat(net, currency, vatPercent);
  }

  static String lineDescription(TripCost cost) {
    String label = "Yansıtılan gider: " + costLabel(cost.getKind());
    String text =
        cost.getDescription() == null || cost.getDescription().isBlank()
            ? label
            : label + " · " + cost.getDescription().strip();
    return text.length() > 500 ? text.substring(0, 500) : text;
  }

  /** Faturanın kalemleri (yansıtılan giderler). */
  @Transactional(readOnly = true)
  public List<FreightInvoiceLine> invoiceLines(UUID invoiceId) {
    findInvoice(invoiceId);
    return lines.findByInvoiceIdOrderByCreatedAt(invoiceId);
  }

  /** Giderin geçerli fatura kalemindeki fatura kimliği (gider → fatura). */
  @Transactional(readOnly = true)
  public Map<UUID, UUID> rebillInvoices(Collection<UUID> costIds) {
    if (costIds.isEmpty()) {
      return Map.of();
    }
    return lines.findByTripCostIdIn(costIds).stream()
        .collect(
            Collectors.toMap(
                FreightInvoiceLine::getTripCostId, FreightInvoiceLine::getInvoiceId, (a, b) -> a));
  }

  @Transactional
  public FreightInvoice cancelInvoice(UUID invoiceId, LocalDate date) {
    FreightInvoice invoice = findInvoice(invoiceId);
    if (invoice.getStatus() == InvoiceStatus.CANCELLED) {
      return invoice;
    }
    if (invoice.getKind() == InvoiceKind.BULK) {
      // Toplu fatura (P6-B1): tüm seferler DELIVERED'a döner, cari ters kayıt.
      return bulk.cancel(invoice, date);
    }
    Shipment shipment = shipmentService.lock(invoice.getShipmentId());
    if (invoice.getKind() == InvoiceKind.CANCELLATION_FEE) {
      // İptal bedeli faturası: kayıt ters çevrilir, sefer CANCELLED kalır (P4-B1a).
      cancelGuards.forEach(guard -> guard.ensureCancellable(invoiceId));
      ledger.reverseSource(SOURCE_INVOICE, invoiceId, date, "Fatura iptali " + invoice.getNumber());
      invoice.cancel();
      return invoice;
    }
    if (shipment.getStatus() != ShipmentStatus.INVOICED) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "INVOICE_NOT_CANCELLABLE",
          "Kapanmış seferin faturası iptal edilemez.");
    }
    cancelGuards.forEach(guard -> guard.ensureCancellable(invoiceId));
    ledger.reverseSource(SOURCE_INVOICE, invoiceId, date, "Fatura iptali " + invoice.getNumber());
    invoice.cancel();
    // Kalemler silinir; yansıtılan paylar "müşteriden tahsil edilecekler"e döner.
    List<FreightInvoiceLine> released = lines.findByInvoiceIdOrderByCreatedAt(invoiceId);
    released.forEach(FreightInvoiceLine::markDeleted);
    costShares.releaseFreight(
        released.stream()
            .map(FreightInvoiceLine::getCostShareId)
            .filter(Objects::nonNull)
            .toList());
    shipmentService.move(shipment, ShipmentStatus.DELIVERED, "İptal " + invoice.getNumber());
    return invoice;
  }

  @Transactional(readOnly = true)
  public FreightInvoice invoiceOf(UUID shipmentId) {
    requireVisible(shipmentId);
    return invoices
        .findByShipmentIdAndStatus(shipmentId, InvoiceStatus.ISSUED)
        .or(
            () ->
                invoices.findBulkOfShipment(shipmentId).stream()
                    .filter(invoice -> invoice.getStatus() == InvoiceStatus.ISSUED)
                    .findFirst())
        .orElse(null);
  }

  @Transactional(readOnly = true)
  public InvoicePdf invoicePdf(UUID invoiceId) {
    FreightInvoice invoice = findInvoice(invoiceId);
    return new InvoicePdf(
        invoice.getNumber() + ".pdf",
        ShipmentPdf.invoice(
            invoice,
            // İptal edilen faturanın kalemleri serbest bırakılmıştır (silinmiş); belge yine de
            // kesildiği haliyle (başlık toplamlarıyla tutarlı) basılır.
            invoice.getStatus() == InvoiceStatus.CANCELLED
                ? lines.findAllOfInvoiceIncludingReleased(invoiceId)
                : lines.findByInvoiceIdOrderByCreatedAt(invoiceId),
            identities.of(invoice.getCompanyId()),
            views.accountName(invoice.getAccountId())));
  }

  @Transactional(readOnly = true)
  public List<TripCost> costsOf(UUID shipmentId) {
    requireVisible(shipmentId);
    return live(costs.findByShipmentIdOrderByCreatedAt(shipmentId));
  }

  /** Ters kayıtla iptal edilen araç gideri artık sefer maliyeti değildir. */
  private List<TripCost> live(List<TripCost> list) {
    Set<UUID> linked =
        list.stream()
            .map(TripCost::getVehicleExpenseId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
    Set<UUID> existing =
        vehicleExpenses.findAllById(linked).stream()
            .map(VehicleExpense::getId)
            .collect(Collectors.toSet());
    return list.stream()
        .filter(
            cost ->
                cost.getVehicleExpenseId() == null || existing.contains(cost.getVehicleExpenseId()))
        .toList();
  }

  /**
   * İptal edilmemiş her sefere (faturalanmış ya da kapanmış olsa da; P9-B5, 1.31) gider eklenir;
   * iptal edilen sefere 409 {@code SHIPMENT_NOT_EDITABLE}. Faturalanmış/kapanmış sefere müşteriye
   * yansıtılacak gider 422 {@code SHIPMENT_ALREADY_INVOICED} (yansıtma kuralı). Kapanıştan sonra
   * eklenen cariye bağlı gider açık kalır ve onay kutusundan onaylanır.
   */
  @Transactional
  public TripCost addCost(UUID shipmentId, SaveCostRequest request) {
    Shipment shipment = shipmentService.lock(shipmentId);
    if (shipment.getStatus() == ShipmentStatus.CANCELLED) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "SHIPMENT_NOT_EDITABLE", "İptal edilen sefere gider eklenemez.");
    }
    if (request.kind() == CostKind.PER_DIEM) {
      request = perDiemCost(shipment, request);
    }
    boolean toAccount = request.accountId() != null;
    boolean linked = request.vehicleExpenseId() != null;
    if (toAccount == linked) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "COST_TARGET_REQUIRED",
          "Cari veya araç giderinden yalnız biri seçilmelidir.");
    }
    TripCost cost = linked ? linkExpense(shipment, request) : addAccountCost(shipment, request);
    applyRebill(shipment, cost, rebillOf(request, linked), rebillAccountOf(request, linked));
    // Bağlanan araç masrafının payları masrafta kalır; açıkça verilen sahip payları yeniler.
    if (request.rebill() != null || !linked) {
      costShares.syncOwner(
          SourceType.TRIP_COST, cost.getId(), cost.getRebill(), cost.getRebillAccountId());
    }
    return cost;
  }

  /**
   * Harcırah türlü gider (P9-B3). Seferin onaylı harcırahı (P8-B3, harcırah modülü) varsa 409: aynı
   * harcırah kârlılıkta iki kez sayılmaz (GUNLUK D-25/3). Cari ve araç gideri boşsa etap
   * sürücüsünün carisi seçilir: verilen etap, yoksa seferin tek etabı; sürücüsü ya da carisi yoksa
   * 422.
   */
  private SaveCostRequest perDiemCost(Shipment shipment, SaveCostRequest request) {
    SaveCostRequest resolved = perDiemTarget(shipment, request);
    UUID account = resolved.accountId();
    // Denetim sürücü (cari) bazında: çok etaplı seferde A'nın onaylı harcırahı B'nin giderini
    // engellemez. Araç giderine bağlı harcırahın carisi yoktur; seferde onaylı harcırah varsa 409.
    boolean approved =
        perDiems.findByShipmentIdAndStatusNot(shipment.getId(), PerDiemStatus.REVERSED).stream()
            .anyMatch(perDiem -> account == null || account.equals(perDiem.getAccountId()));
    if (approved) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "PER_DIEM_ALREADY_APPROVED",
          "Bu sürücünün harcırahı Harcırah ekranından onaylanmış; sefer gideri olarak ayrıca"
              + " girilemez.");
    }
    return resolved;
  }

  private SaveCostRequest perDiemTarget(Shipment shipment, SaveCostRequest request) {
    if (request.accountId() != null || request.vehicleExpenseId() != null) {
      return request;
    }
    List<ShipmentLeg> shipmentLegs = legs.findByShipmentIdOrderBySequenceNo(shipment.getId());
    ShipmentLeg leg;
    if (request.legId() != null) {
      leg =
          shipmentLegs.stream()
              .filter(candidate -> candidate.getId().equals(request.legId()))
              .findFirst()
              .orElseThrow(
                  () ->
                      new BusinessException(
                          HttpStatus.NOT_FOUND, "LEG_NOT_FOUND", "Etap bu seferde bulunamadı."));
    } else if (shipmentLegs.size() > 1) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "PER_DIEM_LEG_REQUIRED",
          "Çok etaplı seferde harcırah için etap seçin ya da cariyi girin.");
    } else {
      leg = shipmentLegs.isEmpty() ? null : shipmentLegs.get(0);
    }
    if (leg == null || leg.getDriverId() == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "PER_DIEM_DRIVER_MISSING",
          "Etabın sürücüsü yok; harcırah için cariyi seçin.");
    }
    UUID account = personnel.accountForDriver(leg.getDriverId());
    if (account == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "PER_DIEM_DRIVER_ACCOUNT_MISSING",
          "Etap sürücüsünün carisi yok; harcırah için cariyi seçin.");
    }
    return request.withAccount(account);
  }

  /** İstekte yoksa: araç giderine bağlıysa araç giderininki, değilse bize ait. */
  private RebillOwner rebillOf(SaveCostRequest request, boolean linked) {
    if (request.rebill() != null) {
      return request.rebill();
    }
    if (linked) {
      return vehicleExpenses
          .findById(request.vehicleExpenseId())
          .map(VehicleExpense::getRebill)
          .orElse(RebillOwner.OURS);
    }
    return RebillOwner.OURS;
  }

  private UUID rebillAccountOf(SaveCostRequest request, boolean linked) {
    if (request.rebillAccountId() != null || !linked) {
      return request.rebillAccountId();
    }
    return vehicleExpenses
        .findById(request.vehicleExpenseId())
        .map(VehicleExpense::getRebillAccountId)
        .orElse(null);
  }

  /**
   * Masrafın sahibini uygular (1.40). Yansıtılacak müşteri boşsa seferin müşterisi. Faturası
   * kesilmiş, kapanmış ya da iptal edilmiş sefere yansıtılacak gider eklenemez: o sefer artık
   * navlun faturası almaz.
   */
  private void applyRebill(Shipment shipment, TripCost cost, RebillOwner owner, UUID accountId) {
    if (owner != RebillOwner.CUSTOMER) {
      cost.assignRebill(RebillOwner.OURS, null);
      return;
    }
    if (shipment.getStatus() == ShipmentStatus.INVOICED
        || shipment.getStatus() == ShipmentStatus.CLOSED) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "SHIPMENT_ALREADY_INVOICED",
          "Faturası kesilmiş sefere müşteriye yansıtılacak gider eklenemez.");
    }
    if (shipment.getStatus() == ShipmentStatus.CANCELLED) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "SHIPMENT_CANCELLED",
          "İptal edilen sefer faturalanmaz; gider müşteriye yansıtılamaz (iptal bedeline ekleyin).");
    }
    UUID target = accountId != null ? accountId : shipment.getAccountId();
    if (!accounts.existsById(target)) {
      throw new BusinessException(
          HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Yansıtılacak müşteri bulunamadı.");
    }
    cost.assignRebill(RebillOwner.CUSTOMER, target);
  }

  /** Giderin sahibini değiştirir; faturadaki gider değiştirilemez (önce fatura iptal edilir). */
  @Transactional
  public TripCost updateRebill(UUID costId, SaveRebillRequest request) {
    TripCost cost =
        costs
            .findById(costId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "COST_NOT_FOUND", "Gider bulunamadı."));
    Shipment shipment = shipmentService.lock(cost.getShipmentId());
    if (lines.existsByTripCostId(costId)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "REBILL_ALREADY_INVOICED",
          "Faturaya eklenmiş giderin sahibi değiştirilemez; önce faturayı iptal edin.");
    }
    applyRebill(shipment, cost, request.rebill(), request.rebillAccountId());
    costShares.syncOwner(
        SourceType.TRIP_COST, cost.getId(), cost.getRebill(), cost.getRebillAccountId());
    return cost;
  }

  private TripCost linkExpense(Shipment shipment, SaveCostRequest request) {
    if (costs.findByVehicleExpenseId(request.vehicleExpenseId()).isPresent()) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "EXPENSE_ALREADY_LINKED", "Bu araç gideri başka bir sefere bağlı.");
    }
    VehicleExpense expense =
        vehicleExpenses
            .findById(request.vehicleExpenseId())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "EXPENSE_NOT_FOUND", "Araç gideri bulunamadı."));
    // Gider ve sefer aynı tüzel kişide olmalı (§4.13 #6, K-2).
    if (!expense.getCompanyId().equals(companies.companyOf(shipment.getBranchId()))) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "COMPANY_MISMATCH",
          "Araç gideri seferin şirketine ait değil.");
    }
    TripCost cost =
        new TripCost(
            shipment.getId(),
            request.legId(),
            request.kind(),
            null,
            expense.getId(),
            expense.getMoney(),
            expense.getTlAmount(),
            request.description() != null ? request.description() : expense.getDescription());
    cost.dateOn(expense.getExpenseDate());
    cost.fixRate(expense.getExchangeRate(), expense.getRateSource());
    return costs.save(cost);
  }

  private TripCost addAccountCost(Shipment shipment, SaveCostRequest request) {
    Money money = request.money();
    if (money == null || money.amount().signum() <= 0) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "AMOUNT_INVALID", "Tutar sıfırdan büyük olmalıdır.");
    }
    LocalDate date = request.date() != null ? request.date() : clock.today();
    var conversion = rates.convert(money, date, request.exchangeRate());
    TripCost cost =
        new TripCost(
            shipment.getId(),
            request.legId(),
            request.kind(),
            request.accountId(),
            null,
            money,
            conversion.tlAmount(),
            request.description());
    cost.dateOn(date);
    // P9-B3: net + KDV ayrı; kâr net (tlAmount) üzerinden, cariye brüt (payable) yazılır.
    cost.applyVat(request.vatRate(), request.vatAmount());
    // Giriş anındaki kur saklanır; kapanışta cariye aynı kurla yazılır (P5-B2).
    cost.fixRate(conversion.rate(), conversion.origin());
    return costs.save(cost);
  }

  @Transactional
  public void removeCost(UUID costId) {
    TripCost cost =
        costs
            .findById(costId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "COST_NOT_FOUND", "Gider bulunamadı."));
    requireVisible(cost.getShipmentId());
    if (cost.getPostedAt() != null || cost.getStatus() != TripCostStatus.OPEN) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "COST_POSTED", "Finansa yazılmış gider silinemez.");
    }
    if (lines.existsByTripCostId(costId)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "REBILL_ALREADY_INVOICED",
          "Faturaya eklenmiş gider silinemez; önce faturayı iptal edin.");
    }
    if (cost.getVehicleExpenseId() == null) {
      costShares.reverseAllFor(SourceType.TRIP_COST, costId, clock.today());
    }
    cost.markDeleted();
    audit.record(
        AuditEvent.SHIPMENT_COST_DELETED,
        "TRIP_COST:" + costId,
        shipments.findById(cost.getShipmentId()).map(Shipment::getNumber).orElse("")
            + " "
            + costLabel(cost.getKind()));
  }

  /**
   * Cariye bağlı giderleri borç ve taslak ödeme planı olarak yazar. Kapanmış sefer yeniden
   * kapatılırsa hiçbir kayıt oluşmaz. Yalnız OPEN satırlar yazılır (ZTO ekranından hemen yazılan
   * taşeron gideri POSTED'dır, atlanır); tutar ödenecek tutardır: net + KDV − tevkifat − kesinti
   * (12.7 §3.3.3).
   */
  @Transactional
  public Shipment close(UUID shipmentId, CloseShipmentRequest request) {
    Shipment shipment = shipmentService.lock(shipmentId);
    if (shipment.getStatus() == ShipmentStatus.CLOSED) {
      return shipment;
    }
    if (shipment.getStatus() != ShipmentStatus.INVOICED) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "CLOSE_NOT_ALLOWED", "Yalnız faturalanmış sefer kapatılır.");
    }
    Instant now = Instant.now();
    // Onaylanmış (POSTED) gider atlanır: kapanış aynı gideri ikinci kez yazmaz (P5-B6).
    for (TripCost cost : costs.findByShipmentIdOrderByCreatedAt(shipmentId)) {
      if (isOpenAccountCost(cost)) {
        postOpenCost(shipment, cost, request.date(), request.dueDate(), now);
      }
    }
    // Eksik denetimi (P5-B5 kuralları) kapanışı engellemez; eksikler kapanış kaydına yazılır.
    shipmentService.move(
        shipment, ShipmentStatus.CLOSED, ShipmentTransitions.closeNote(missingLabels(shipmentId)));
    return shipment;
  }

  /** Seferin etkin kurallara göre eksiklerinin adları (kural sırasıyla). */
  private List<String> missingLabels(UUID shipmentId) {
    return completeness
        .missing(Subject.SHIPMENT, List.of(shipmentId))
        .getOrDefault(shipmentId, List.of())
        .stream()
        .map(
            item ->
                CompletenessRules.byCode(item.code())
                    .map(CompletenessRule::label)
                    .orElse(item.code()))
        .toList();
  }

  /**
   * Sefer giderini onaylar (P5-B6, DA 1.10): cariye bağlı açık gider onay anında ödenecek tutarla
   * tedarikçi/taşeron carisine ve taslak ödeme planına yazılır (kapanıştaki yol); müşteri faturası
   * ya da sefer kapanışı beklenmez. Zaten yazılmış gider olduğu gibi döner (kaynak {@code
   * TRIP_COST}/gider kimliği: çift kayıt yok). Araç giderine bağlı satır zaten finanstadır (409).
   */
  @Transactional
  public TripCost approveCost(UUID costId, ApproveCostRequest request) {
    if (request.dueDate().isBefore(request.date())) {
      throw datesInvalid();
    }
    TripCost cost = lockCost(costId);
    if (cost.isDeleted()) {
      throw costNotFound();
    }
    requireAccountCost(cost);
    if (isOpenAccountCost(cost)) {
      Shipment shipment = shipments.findById(cost.getShipmentId()).orElseThrow();
      postOpenCost(shipment, cost, request.date(), request.dueDate(), Instant.now());
      audit.record(AuditEvent.TRIP_COST_POSTED, SOURCE_COST + ":" + cost.getId(), "approved");
    }
    return cost;
  }

  /**
   * Sefer giderini reddeder ya da iptal eder (P5-B6); silme yoktur. Onaylanmamış (OPEN) gider
   * reddedilir: defter etkisi olmadığından silinmiş işaretlenir, payları kapanır, denetim yazılır.
   * Onaylanmış (POSTED) gider cari hareketinin ters kaydıyla iptal edilir; açık ödeme planı varken
   * 409 {@code COST_PLAN_OPEN}, faturaya eklenmişse 409. Zaten iptal edilmişse bir şey yapmaz.
   */
  @Transactional
  public void reverseCost(UUID costId, ReverseCostRequest request) {
    TripCost cost = lockCost(costId);
    if (cost.isDeleted()) {
      return;
    }
    requireAccountCost(cost);
    if (lines.existsByTripCostId(costId)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "REBILL_ALREADY_INVOICED",
          "Faturaya eklenmiş gider iptal edilemez; önce faturayı iptal edin.");
    }
    String reason = request.reason().strip();
    if (isOpenAccountCost(cost)) {
      costShares.reverseAllFor(SourceType.TRIP_COST, costId, request.date());
      cost.markDeleted();
      audit.record(
          AuditEvent.TRIP_COST_DISCARDED,
          costId.toString(),
          costLabel(cost.getKind()) + " (ret: " + reason + ")");
      return;
    }
    if (queries.existsOpenPlanForTripCost(costId)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "COST_PLAN_OPEN",
          "Bu gidere bağlı açık ödeme planı var; önce planı iptal edin.");
    }
    costShares.reverseAllFor(SourceType.TRIP_COST, costId, request.date());
    ledger.reverseSource(SOURCE_COST, costId, request.date(), "İptal: " + reason);
    cost.reverse(request.date(), reason, null);
    audit.record(AuditEvent.TRIP_COST_REVERSED, SOURCE_COST + ":" + costId, "reversed");
  }

  /** Önce sefer (kapsam denetimi), sonra gider kilitlenir; silinmiş/ters çevrilmiş dahil. */
  private TripCost lockCost(UUID costId) {
    UUID shipmentId = queries.shipmentIdOf(costId).orElseThrow(TripFinanceService::costNotFound);
    shipmentService.lock(shipmentId);
    return costs.lockById(costId).orElseThrow(TripFinanceService::costNotFound);
  }

  private static void requireAccountCost(TripCost cost) {
    if (cost.getAccountId() == null) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "COST_NOT_ACCOUNT",
          "Araç giderine bağlı gider zaten finansa yazılmıştır; araç gideri ekranından yönetin.");
    }
  }

  private static BusinessException costNotFound() {
    return new BusinessException(HttpStatus.NOT_FOUND, "COST_NOT_FOUND", "Gider bulunamadı.");
  }

  /**
   * Cariye bağlı açık gideri sefer kapanışını beklemeden kapanıştaki yoldan yazar (P4b-B3: sürücü
   * masrafı onayı). Gider POSTED olur; kapanış ve kısmi bedelle iptal onu yeniden yazmaz. Vade
   * bugünden önce olamaz. Açılan ödeme planının kimliğini döner (plan yoksa null; P6-B5: masraf
   * onay kutusundan ödenince bu plan iptal edilir).
   */
  @Transactional
  public UUID postCostNow(UUID costId, LocalDate date) {
    TripCost cost =
        costs
            .findById(costId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "COST_NOT_FOUND", "Gider bulunamadı."));
    Shipment shipment = shipmentService.lock(cost.getShipmentId());
    if (!isOpenAccountCost(cost)) {
      return null;
    }
    LocalDate today = clock.today();
    PaymentPlan plan =
        postOpenCost(shipment, cost, date, date.isBefore(today) ? today : date, Instant.now());
    return plan == null ? null : plan.getId();
  }

  private static boolean isOpenAccountCost(TripCost cost) {
    return cost.getAccountId() != null
        && cost.getPostedAt() == null
        && cost.getStatus() == TripCostStatus.OPEN;
  }

  /**
   * Açık, cariye bağlı gideri ödenecek tutarla (net + KDV − tevkifat − kesinti) tedarikçi carisine
   * alacak ve taslak ödeme planı olarak yazar; kaynak {@code TRIP_COST}/gider kimliği. Kapanış ve
   * kısmi bedelle iptal aynı yolu kullanır.
   */
  private PaymentPlan postOpenCost(
      Shipment shipment, TripCost cost, LocalDate date, LocalDate dueDate, Instant now) {
    String description = shipment.getNumber() + " " + costLabel(cost.getKind());
    Money payable = new Money(cost.payable(), cost.getMoney().currency());
    ledger.post(
        new Posting(
            cost.getAccountId(),
            shipment.getBranchId(),
            Direction.CREDIT,
            payable,
            date,
            description,
            SOURCE_COST,
            cost.getId(),
            // Saklı kur (P5-B2): kârlılıktaki TL ile cari hareketi aynı kurla; eski satırda boş.
            cost.getExchangeRate()));
    // Taşerona yansıtılıp bakiyesinden düşülen paylar (P4b-B4, DEDUCT) plandan düşer; cari hareketi
    // ödenecek tutarın tamamıdır (yansıtma faturası ayrıca borç yazar).
    BigDecimal planned = payable.amount().subtract(costShares.deductedFrom(cost.getId()));
    PaymentPlan plan = null;
    if (planned.signum() > 0) {
      plan =
          plans.create(
              new CreatePlanRequest(
                  cost.getAccountId(),
                  shipment.getBranchId(),
                  new Money(planned, payable.currency()),
                  dueDate,
                  description),
              null);
    }
    cost.markPosted(now);
    return plan;
  }

  /**
   * Kısmi bedelle iptal (P4-B1a, D-15, 02 karar 41). Planlı, yüklenmiş ya da yoldaki seferde cariye
   * bağlı her açık gider ya onaylanır (gerekirse net tutarı düzeltilir) ve kapanıştaki yoldan
   * cariye yazılır ya da reddedilir (silme işareti + denetim). İşlenmiş taşeron gideri ve araç
   * giderine bağlı satırlar dokunulmaz, zarara sayılır. {@code fee} doluysa müşteriye açık tutarlı
   * iptal bedeli faturası kesilir. Döviz kuru bulunamazsa hiçbir şey yazılmadan 422 döner. Zaten
   * iptal edilmiş sefer olduğu gibi döner (tekrar çağrı çift kayıt üretmez).
   */
  @Transactional
  public Shipment cancelWithCosts(UUID shipmentId, CancelWithCostsRequest request) {
    Shipment shipment = shipmentService.lock(shipmentId);
    if (shipment.getStatus() == ShipmentStatus.CANCELLED) {
      return shipment;
    }
    ShipmentTransitions.requireCancelWithCosts(shipment.getStatus());
    if (request.dueDate().isBefore(request.date())) {
      throw datesInvalid();
    }
    Map<UUID, TripCost> open = new LinkedHashMap<>();
    for (TripCost cost : costs.findByShipmentIdOrderByCreatedAt(shipmentId)) {
      if (isOpenAccountCost(cost)) {
        open.put(cost.getId(), cost);
      }
    }
    Map<UUID, BigDecimal> approved = new LinkedHashMap<>();
    for (ApprovedCost item : request.approvedCosts()) {
      requireOpen(open, item.costId());
      if (approved.containsKey(item.costId())) {
        throw duplicateCost();
      }
      approved.put(item.costId(), item.amount());
    }
    Set<UUID> discarded = new LinkedHashSet<>();
    for (UUID id : request.discardedCostIds()) {
      requireOpen(open, id);
      if (approved.containsKey(id) || !discarded.add(id)) {
        throw duplicateCost();
      }
    }
    if (approved.size() + discarded.size() != open.size()) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "COSTS_UNRESOLVED",
          "Seferin cariye bağlı her açık gideri onaylanmalı ya da reddedilmelidir.");
    }
    CancellationFee fee = request.fee();
    if (fee != null && fee.dueDate().isBefore(fee.date())) {
      throw datesInvalid();
    }
    // Önce kurlar: bir gider ya da iptal bedeli için kur yoksa hiçbir şey yazılmaz.
    Map<UUID, BigDecimal> tlAmounts = new HashMap<>();
    for (Map.Entry<UUID, BigDecimal> entry : approved.entrySet()) {
      TripCost cost = open.get(entry.getKey());
      String currency = cost.getMoney().currency();
      requireRate(currency, request.date(), costLabel(cost.getKind()));
      if (entry.getValue() != null) {
        tlAmounts.put(
            cost.getId(),
            rates
                .convert(
                    new Money(entry.getValue(), currency), request.date(), cost.getExchangeRate())
                .tlAmount());
      }
    }
    if (fee != null) {
      requireRate(shipment.getCurrency(), fee.date(), "iptal bedeli");
    }
    Instant now = Instant.now();
    for (Map.Entry<UUID, BigDecimal> entry : approved.entrySet()) {
      TripCost cost = open.get(entry.getKey());
      if (entry.getValue() != null) {
        cost.adjustAmount(entry.getValue(), tlAmounts.get(cost.getId()));
        // Σ pay = masraf: paylar onaylanan tutara göre yeniden kurulur (sürücü borcu düzelir).
        if (cost.getVehicleExpenseId() == null) {
          costShares.rebase(SourceType.TRIP_COST, cost.getId(), request.date());
        }
      }
      postOpenCost(shipment, cost, request.date(), request.dueDate(), now);
    }
    for (UUID id : discarded) {
      TripCost cost = open.get(id);
      // Reddedilen giderin payları da kapanır (sürücü borcu, yansıtma faturası ters kayıtla).
      if (cost.getVehicleExpenseId() == null) {
        costShares.reverseAllFor(SourceType.TRIP_COST, cost.getId(), request.date());
      }
      cost.markDeleted();
      audit.record(
          AuditEvent.TRIP_COST_DISCARDED,
          cost.getId().toString(),
          shipment.getNumber() + " " + costLabel(cost.getKind()) + " (kısmi bedelle iptal)");
    }
    if (fee != null) {
      issueCancellationFee(shipment, fee);
    }
    shipmentService.move(shipment, ShipmentStatus.CANCELLED, request.reason().strip());
    return shipment;
  }

  /**
   * İptal edilmiş sefere sonradan iptal bedeli faturası (P4b-B1, K-2): önceki iptal bedeli faturası
   * iptal edilmişse ya da sefer bedelsiz iptal edildiyse kesilir. Sefer CANCELLED kalır. Geçerli
   * fatura varken 409 (çift tıklamayı ayrıca {@code freight_invoice_active_uq} keser); kur yoksa
   * hiçbir şey yazılmadan 422.
   */
  @Transactional
  public FreightInvoice reissueCancellationFee(UUID shipmentId, CancellationFee fee) {
    Shipment shipment = shipmentService.lock(shipmentId);
    if (shipment.getStatus() != ShipmentStatus.CANCELLED) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "CANCELLATION_FEE_NOT_ALLOWED",
          "İptal bedeli faturası yalnız iptal edilmiş sefere kesilir.");
    }
    if (invoices.findByShipmentIdAndStatus(shipmentId, InvoiceStatus.ISSUED).isPresent()) {
      throw invoiceAlreadyIssued();
    }
    if (fee.dueDate().isBefore(fee.date())) {
      throw datesInvalid();
    }
    requireRate(shipment.getCurrency(), fee.date(), "iptal bedeli");
    FreightInvoice invoice;
    try {
      invoice = issueCancellationFee(shipment, fee);
    } catch (DataIntegrityViolationException ex) {
      throw invoiceAlreadyIssued();
    }
    audit.record(
        AuditEvent.CANCELLATION_FEE_ISSUED,
        invoice.getId().toString(),
        shipment.getNumber() + " iptal bedeli faturası " + invoice.getNumber());
    return invoice;
  }

  /** Seferin faturaları (iptal edilenler dahil), yeniden eskiye. */
  @Transactional(readOnly = true)
  public List<FreightInvoice> invoicesOf(UUID shipmentId) {
    Shipment shipment = shipments.findById(shipmentId).orElse(null);
    if (shipment == null) {
      return List.of();
    }
    scope.requireVisible(shipment.getBranchId());
    List<FreightInvoice> result =
        new ArrayList<>(invoices.findByShipmentIdOrderByCreatedAtDesc(shipmentId));
    // Seferin kalem olduğu toplu faturalar da (P6-B1); yeniden eskiye.
    result.addAll(invoices.findBulkOfShipment(shipmentId));
    // Giderinin yansıtma kalemi olduğu toplu faturalar da (yalnız yansıtma kalemli fatura).
    Set<UUID> listed = result.stream().map(FreightInvoice::getId).collect(Collectors.toSet());
    invoices.findBulkRebillingShipment(shipmentId).stream()
        .filter(invoice -> listed.add(invoice.getId()))
        .forEach(result::add);
    result.sort(
        Comparator.comparing(
                FreightInvoice::getCreatedAt,
                Comparator.nullsLast(Comparator.<Instant>naturalOrder()))
            .reversed());
    return result;
  }

  private static BusinessException invoiceAlreadyIssued() {
    return new BusinessException(
        HttpStatus.CONFLICT,
        "INVOICE_ALREADY_ISSUED",
        "Seferin geçerli bir faturası var; önce onu iptal edin.");
  }

  /** Müşteri iptal bedeli: açık tutarlı fatura, müşteri carisine borç (kaynak fatura kimliği). */
  /**
   * Serinin sıradaki numarası; şirkette o numara elle girilmiş bir faturada doluysa sayaç
   * ilerletilip yeniden denenir (seri tekil dizine takılıp kilitlenmez).
   */
  private String nextInvoiceNumber(UUID companyId, LocalDate date) {
    for (int attempt = 0; ; attempt++) {
      String number = numbers.next(companyId, DocumentType.FREIGHT_INVOICE, date);
      if (attempt >= 1000 || invoices.findByCompanyIdAndNumber(companyId, number).isEmpty()) {
        return number;
      }
    }
  }

  private FreightInvoice issueCancellationFee(Shipment shipment, CancellationFee fee) {
    String currency = shipment.getCurrency();
    PriceBreakdown price = pricing.manual(fee.net(), currency, fee.taxRateId());
    var conversion = rates.convert(new Money(price.net(), currency), fee.date(), null);
    UUID companyId = companies.companyOf(shipment.getBranchId());
    String number = nextInvoiceNumber(companyId, fee.date());
    FreightInvoice invoice =
        invoices.saveAndFlush(
            new FreightInvoice(
                number,
                shipment,
                companyId,
                InvoiceKind.CANCELLATION_FEE,
                fee.date(),
                fee.dueDate(),
                new Money(price.net(), currency),
                new Money(price.vat(), currency),
                new Money(price.withholding(), currency),
                new Money(price.total(), currency),
                conversion.tlAmount()));
    ledger.post(
        new Posting(
            shipment.getAccountId(),
            shipment.getBranchId(),
            Direction.DEBIT,
            invoice.getTotal(),
            fee.date(),
            "İptal bedeli faturası " + number,
            SOURCE_INVOICE,
            invoice.getId(),
            null));
    return invoice;
  }

  /** Para biriminin kayıt tarihinde kuru yoksa gider adıyla 422 {@code RATE_MISSING}. */
  private void requireRate(String currency, LocalDate date, String label) {
    try {
      rates.convert(new Money(BigDecimal.ONE, currency), date, null);
    } catch (BusinessException ex) {
      if (!"RATE_MISSING".equals(ex.getCode())) {
        throw ex;
      }
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "RATE_MISSING",
          label + " için " + currency + " kuru bulunamadı; önce kuru girin.");
    }
  }

  private static void requireOpen(Map<UUID, TripCost> open, UUID costId) {
    if (!open.containsKey(costId)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "COST_NOT_OPEN",
          "Gider bu seferin cariye bağlı açık gideri değil: " + costId);
    }
  }

  private static BusinessException duplicateCost() {
    return new BusinessException(
        HttpStatus.UNPROCESSABLE_ENTITY,
        "COST_DUPLICATED",
        "Bir gider yalnız bir kez onaylanır ya da reddedilir.");
  }

  private static BusinessException datesInvalid() {
    return new BusinessException(
        HttpStatus.BAD_REQUEST, "INVOICE_DATES_INVALID", "Vade, kayıt tarihinden önce olamaz.");
  }

  /** Cari ekstresinde ve ödeme planında görünen gider adı. */
  private static String costLabel(CostKind kind) {
    return switch (kind) {
      case FUEL -> "yakıt";
      case TOLL -> "geçiş ücreti";
      case PER_DIEM -> "harcırah";
      case SUBCONTRACTOR -> "taşeron";
      case BORDER_FEE -> "sınır geçiş ücreti";
      case OTHER -> "diğer gider";
      case COMMISSION -> "aracı komisyonu";
      case ADBLUE -> "AdBlue";
    };
  }

  /** Verilen seferlerin kârlılığı tek geçişte (P7-B3 araç dökümü geliri); kapsam çağıranda. */
  @Transactional(readOnly = true)
  public List<ProfitResponse> profitOf(java.util.Collection<UUID> shipmentIds) {
    if (shipmentIds.isEmpty()) {
      return List.of();
    }
    return profitRows(shipments.findAllById(shipmentIds));
  }

  @Transactional(readOnly = true)
  public ProfitResponse profit(UUID shipmentId) {
    Shipment shipment = shipments.findById(shipmentId).orElseThrow();
    return profitRows(List.of(shipment)).get(0);
  }

  @Transactional(readOnly = true)
  public List<ProfitResponse> profitBetween(LocalDate from, LocalDate to) {
    Set<UUID> allowed = scope.allowedOrNull();
    return profitRows(
            shipments
                .findByPlannedPickupBetweenOrderByPlannedPickup(
                    clock.startOf(from), clock.startOf(to.plusDays(1)))
                .stream()
                .filter(shipment -> allowed == null || allowed.contains(shipment.getBranchId()))
                .toList())
        .stream()
        // İptal edilen sefer yalnız gideri ya da iptal bedeli varsa "iptal zararı" satırıdır.
        .filter(
            row ->
                !row.cancellationLoss()
                    || row.invoiced()
                    || (row.costTl() != null && row.costTl().signum() != 0))
        .toList();
  }

  /** Sefer kartı satırları: rakamlar {@link ProfitBasis}'ten (raporlarla aynı taban, P8-B5). */
  private List<ProfitResponse> profitRows(List<Shipment> list) {
    Map<UUID, String> names =
        views.accountNames(list.stream().map(Shipment::getAccountId).collect(Collectors.toSet()));
    List<ProfitResponse> rows = new ArrayList<>();
    for (ProfitBasis.ShipmentProfit basis : profitBasis.of(list)) {
      BigDecimal revenue = basis.revenueTl();
      BigDecimal margin = basis.marginTl();
      BigDecimal percent =
          revenue == null || revenue.signum() == 0
              ? null
              : margin.multiply(HUNDRED).divide(revenue, PERCENT_SCALE, RoundingMode.HALF_UP);
      rows.add(
          new ProfitResponse(
              basis.shipmentId(),
              basis.number(),
              names.get(basis.accountId()),
              basis.status(),
              revenue,
              basis.costTl(),
              margin,
              percent,
              basis.invoiced(),
              basis.cancelled(),
              basis.billedRevenueTl(),
              basis.estimatedRevenueTl(),
              basis.costBreakdown().stream()
                  .map(share -> new ProfitCostKindResponse(share.kind(), share.costTl()))
                  .toList(),
              basis.recoveredTl(),
              basis.fuelAllocatedTl()));
    }
    return rows;
  }

  private FreightInvoice findInvoice(UUID id) {
    FreightInvoice invoice =
        invoices
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "INVOICE_NOT_FOUND", "Fatura bulunamadı."));
    scope.requireVisible(invoice.getBranchId());
    return invoice;
  }

  /** Sefer varsa kapsamı denetlenir; yoksa eski davranış (boş sonuç) korunur. */
  private void requireVisible(UUID shipmentId) {
    shipments
        .findById(shipmentId)
        .ifPresent(shipment -> scope.requireVisible(shipment.getBranchId()));
  }
}
