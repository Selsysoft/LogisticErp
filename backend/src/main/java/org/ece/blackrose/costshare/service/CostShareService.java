package org.ece.blackrose.costshare.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.common.money.RebillOwner;
import org.ece.blackrose.costshare.domain.CostShare;
import org.ece.blackrose.costshare.domain.CostShareTypes.Basis;
import org.ece.blackrose.costshare.domain.CostShareTypes.CarrierMode;
import org.ece.blackrose.costshare.domain.CostShareTypes.InvoiceMode;
import org.ece.blackrose.costshare.domain.CostShareTypes.Party;
import org.ece.blackrose.costshare.domain.CostShareTypes.SourceType;
import org.ece.blackrose.costshare.domain.CostShareTypes.Status;
import org.ece.blackrose.costshare.repository.CostShareQuery;
import org.ece.blackrose.costshare.repository.CostShareRepositories.CostShareRepository;
import org.ece.blackrose.costshare.service.CostShareSources.Source;
import org.ece.blackrose.costshare.web.CostShareDtos.CancelShareInvoiceRequest;
import org.ece.blackrose.costshare.web.CostShareDtos.CostShareResponse;
import org.ece.blackrose.costshare.web.CostShareDtos.CostShareSetResponse;
import org.ece.blackrose.costshare.web.CostShareDtos.InvoiceShareRequest;
import org.ece.blackrose.costshare.web.CostShareDtos.SaveCostSharesRequest;
import org.ece.blackrose.costshare.web.CostShareDtos.ShareLine;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.finance.service.AccountAccess;
import org.ece.blackrose.finance.service.AccountDocumentService;
import org.ece.blackrose.finance.service.AccountDocumentService.ReflectionCommand;
import org.ece.blackrose.finance.service.LedgerDescriptions;
import org.ece.blackrose.finance.service.LedgerService;
import org.ece.blackrose.finance.service.LedgerService.Posting;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleExpenseRepository;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentTypes;
import org.ece.blackrose.shipment.domain.ShipmentTypes.TripCostStatus;
import org.ece.blackrose.shipment.domain.TripCost;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.TripCostRepository;
import org.ece.blackrose.shipment.service.SubcontractAdvanceOffsets;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Masraf paylaştırma (P4b-B4, 4b kararları 1–2). Paylar tam takım kaydedilir, Σ pay = masraf (yüzde
 * sunucuda tutara çevrilir; yuvarlama farkı bize ait paya, yoksa son paya). Değişiklik eski payları
 * REVERSED yapar ve yenilerini açar; aynı takım yeniden gelirse bir şey yazılmaz. Masrafın
 * tedarikçi yazımı değişmez. Cari etkileri: DRIVER → sürücü carisine BORÇ ({@link LedgerService},
 * kaynak {@code COST_SHARE}/pay); SUBCONTRACTOR → iki kipte de yansıtma faturası (taşeron carisine
 * BORÇ), DEDUCT'ta pay taşeron giderinin ödeme planından düşülür; CUSTOMER → sefere bağlıysa navlun
 * faturasına kalem, değilse yansıtma faturası; OURS → etkisiz.
 */
@Service
public class CostShareService {

  /** Sürücü payının defter kaynağı. */
  public static final String SOURCE = "COST_SHARE";

  private static final BigDecimal HUNDRED = new BigDecimal("100");
  private static final BigDecimal CENT = new BigDecimal("0.01");
  private static final int SCALE = 2;
  private static final String AUDIT_TARGET = "COST_SHARE_SOURCE:";

  /** Faturaya eklenecek müşteri payı ve sefer gideri bağı. */
  public record FreightTarget(CostShare share, UUID tripCostId, boolean gross) {}

  /** Doğrulanmış, tutarı hesaplanmış pay. */
  private record Planned(
      Party party,
      UUID accountId,
      BigDecimal percent,
      BigDecimal amount,
      BigDecimal tlAmount,
      CarrierMode carrierMode,
      UUID offsetCostId,
      String label) {}

  private final CostShareRepository shares;
  private final CostShareQuery query;
  private final CostShareSources sources;
  private final AccountRepository accounts;
  private final DriverRepository drivers;
  private final TripCostRepository costs;
  private final ShipmentRepository shipments;
  private final VehicleExpenseRepository vehicleExpenses;
  private final LedgerService ledger;
  private final AccountDocumentService documents;
  private final CompanyResolver companies;
  private final BranchScopeService scope;
  private final AuditService audit;
  private final TenantClock clock;
  private final SubcontractAdvanceOffsets advanceOffsets;

  @SuppressWarnings("java:S107")
  public CostShareService(
      CostShareRepository shares,
      CostShareQuery query,
      CostShareSources sources,
      AccountRepository accounts,
      DriverRepository drivers,
      TripCostRepository costs,
      ShipmentRepository shipments,
      VehicleExpenseRepository vehicleExpenses,
      LedgerService ledger,
      AccountDocumentService documents,
      CompanyResolver companies,
      BranchScopeService scope,
      AuditService audit,
      TenantClock clock,
      SubcontractAdvanceOffsets advanceOffsets) {
    this.advanceOffsets = advanceOffsets;
    this.shares = shares;
    this.query = query;
    this.sources = sources;
    this.accounts = accounts;
    this.drivers = drivers;
    this.costs = costs;
    this.shipments = shipments;
    this.vehicleExpenses = vehicleExpenses;
    this.ledger = ledger;
    this.documents = documents;
    this.companies = companies;
    this.scope = scope;
    this.audit = audit;
    this.clock = clock;
  }

  // --- uçlar

  @Transactional(readOnly = true)
  public CostShareSetResponse get(SourceType type, UUID id) {
    requirePermission(type, false);
    Source source = sources.resolve(type, id);
    scope.requireVisible(source.branchId());
    return toSet(source, shares.findActive(source.type(), source.id()));
  }

  /** Tam pay takımını kaydeder (bkz. sınıf açıklaması). */
  @Transactional
  public CostShareSetResponse save(SaveCostSharesRequest request) {
    requirePermission(request.sourceType(), true);
    Source source = sources.resolve(request.sourceType(), request.sourceId());
    scope.requireVisible(source.branchId());
    query.lockSource(source.type().name(), source.id());
    LocalDate date = request.date() != null ? request.date() : clock.today();
    apply(source, plan(source, request.shares()), date);
    return toSet(source, shares.findActive(source.type(), source.id()));
  }

  /** Sefersiz müşteri payına yansıtma faturası keser (müşteri carisine BORÇ). */
  @Transactional
  public CostShareResponse invoice(UUID shareId, InvoiceShareRequest request) {
    CostShare share = visibleShare(shareId);
    query.lockSource(share.getSourceType().name(), share.getSourceId());
    if (share.getParty() != Party.CUSTOMER) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "SHARE_NOT_INVOICEABLE",
          "Yalnız müşteri payı yansıtma faturasıyla kesilir.");
    }
    if (share.getStatus() != Status.OPEN) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "SHARE_NOT_OPEN", "Pay faturalanmış ya da kapanmış.");
    }
    Source source = sources.resolve(share.getSourceType(), share.getSourceId());
    if (attachesToFreight(source)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "SHARE_ON_TRIP",
          "Sefere bağlı müşteri payı navlun faturasına kalem olarak eklenir.");
    }
    LocalDate due = request.dueDate() != null ? request.dueDate() : request.date();
    if (due.isBefore(request.date())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "INVOICE_DATES_INVALID", "Vade, belge tarihinden önce olamaz.");
    }
    String number =
        request.documentNo() == null || request.documentNo().isBlank()
            ? documentNo(share)
            : request.documentNo().trim();
    share.markInvoiced(
        documents.createReflection(
            new ReflectionCommand(
                share.getAccountId(),
                share.getBranchId(),
                request.date(),
                due,
                share.getMoney(),
                number,
                "Yansıtma faturası " + number + " · " + source.label())));
    return toResponse(share, accountNames(List.of(share)));
  }

  /** Müşteri payının yansıtma faturasını ters kayıtla iptal eder; pay yeniden açılır. */
  @Transactional
  public CostShareResponse cancelInvoice(UUID shareId, CancelShareInvoiceRequest request) {
    CostShare share = visibleShare(shareId);
    query.lockSource(share.getSourceType().name(), share.getSourceId());
    if (share.getParty() != Party.CUSTOMER
        || share.getStatus() != Status.INVOICED
        || share.getAccountDocumentId() == null) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "SHARE_NOT_INVOICED",
          "Payın iptal edilecek yansıtma faturası yok (navlun faturasındaysa faturayı iptal edin).");
    }
    documents.cancelReflection(share.getAccountDocumentId(), request.date(), request.reason());
    share.reopen();
    return toResponse(share, accountNames(List.of(share)));
  }

  // --- diğer servislerin kullandığı yollar

  /**
   * Eski "masrafın sahibi" (1.40) yolu: CUSTOMER → kaynağın tamamı o müşteriye (%100), OURS → pay
   * yok. Takım aynıysa bir şey yazılmaz. Yetki ve kapsam çağıranda denetlenmiştir.
   */
  @Transactional
  public void syncOwner(SourceType type, UUID id, RebillOwner owner, UUID accountId) {
    Source source = sources.resolve(type, id);
    query.lockSource(source.type().name(), source.id());
    List<ShareLine> lines =
        owner == RebillOwner.CUSTOMER
            ? List.of(new ShareLine(Party.CUSTOMER, accountId, null, HUNDRED, null, null, null))
            : List.of();
    apply(source, plan(source, lines), clock.today());
  }

  /**
   * Navlun faturasına eklenecek müşteri payı. {@code id} pay kimliği ya da (eski istemci) sefer
   * gideri kimliğidir; ikincisinde giderin faturanın müşterisine ait payı seçilir.
   */
  @Transactional(readOnly = true)
  public FreightTarget freightTarget(UUID id, UUID shipmentId, UUID shipmentAccountId) {
    CostShare share = shares.findById(id).orElse(null);
    if (share == null) {
      share = legacyShare(id, shipmentAccountId);
    }
    if (share == null || share.getParty() != Party.CUSTOMER || !share.isActive()) {
      throw notRebillable(id);
    }
    Source source = sources.resolve(share.getSourceType(), share.getSourceId());
    if (source.tripCostId() == null || !shipmentId.equals(source.shipmentId())) {
      throw notRebillable(id);
    }
    return new FreightTarget(share, source.tripCostId(), source.gross());
  }

  private CostShare legacyShare(UUID costId, UUID shipmentAccountId) {
    TripCost cost = costs.findById(costId).orElse(null);
    if (cost == null) {
      return null;
    }
    SourceType type =
        cost.getVehicleExpenseId() != null ? SourceType.VEHICLE_EXPENSE : SourceType.TRIP_COST;
    UUID sourceId = cost.getVehicleExpenseId() != null ? cost.getVehicleExpenseId() : costId;
    List<CostShare> customer =
        shares.findActive(type, sourceId).stream()
            .filter(s -> s.getParty() == Party.CUSTOMER)
            .toList();
    return customer.stream()
        .filter(s -> s.getAccountId().equals(shipmentAccountId))
        .findFirst()
        .orElse(customer.isEmpty() ? null : customer.get(0));
  }

  /** Navlun faturası iptal edildi: kalemlerdeki paylar yeniden faturalanabilir. */
  @Transactional
  public void releaseFreight(Collection<UUID> shareIds) {
    if (shareIds.isEmpty()) {
      return;
    }
    shares.findByIdInAndStatus(shareIds, Status.INVOICED).forEach(CostShare::reopen);
  }

  /**
   * Taşeron giderinin ödeme planından düşülecek toplam (giderin para biriminde): geçerli DEDUCT
   * payları + etabın hakedişe mahsup edilen taşeron avansları (P6-B8; açık avanslar bu çağrıda
   * mahsup edilir). Gider cariye yazılırken çağrılır.
   */
  @Transactional
  public BigDecimal deductedFrom(UUID tripCostId) {
    return shares.findActiveDeductions(tripCostId).stream()
        .map(s -> s.getMoney().amount())
        .reduce(BigDecimal.ZERO, BigDecimal::add)
        .add(advanceOffsets.offsetAgainst(tripCostId));
  }

  /**
   * Hemen cariye yazılan taşeron gideri (ZTO yolu, plansız): etabın açık avansları hakedişe mahsup
   * edilir; mahsup toplamı döner. Bakiye defterde kendiliğinden doğrudur.
   */
  @Transactional
  public BigDecimal offsetAdvances(UUID tripCostId) {
    return advanceOffsets.offsetAgainst(tripCostId);
  }

  /**
   * Kaynak masraf ters çevriliyor/siliniyor: geçerli paylar ters kayıtla kapanır. Faturadaki
   * müşteri payı varken 409 {@code SHARE_INVOICED} (önce fatura iptal edilir).
   */
  @Transactional
  public void reverseAllFor(SourceType type, UUID id, LocalDate date) {
    if (type == SourceType.TRIP_COST) {
      // Hakedişe mahsup edilmiş taşeron avansları (P6-B8) yeniden açılır.
      advanceOffsets.release(id);
    }
    List<CostShare> current = shares.findActive(type, id);
    if (current.isEmpty()) {
      return;
    }
    query.lockSource(type.name(), id);
    requireReversible(current);
    for (CostShare share : current) {
      reverse(share, date, null);
    }
    audit.record(
        AuditEvent.COST_SHARES_REPLACED, AUDIT_TARGET + type + ":" + id, "source-reversed");
  }

  /**
   * Kaynağın tutarı değişti (taşeron gideri güncellemesi, kısmi iptalde onaylanan tutar): geçerli
   * takım aynı taraflarla yeni tutara göre yeniden kurulur (yüzde paylar yeniden hesaplanır, tutar
   * paylı takımda "bize ait" pay kalanı alır). Σ pay ≠ yeni tutar ise 422 {@code
   * SHARES_SUM_MISMATCH}; faturadaki müşteri payı varken 409 {@code SHARE_INVOICED}.
   */
  @Transactional
  public void rebase(SourceType type, UUID id, LocalDate date) {
    List<CostShare> current = shares.findActive(type, id);
    if (current.isEmpty()) {
      return;
    }
    query.lockSource(type.name(), id);
    Source source = sources.resolve(type, id);
    apply(source, replan(source, current), date);
  }

  /**
   * Kaynak düzeltmeyle yeni satıra devredildi (yazılmış taşeron giderinin düzeltmesi): eski takım
   * ters kayıtla kapanır, aynı taraflar yeni kaynakta yeni tutarla kurulur.
   */
  @Transactional
  public void carryOver(SourceType type, UUID oldId, UUID newId, LocalDate date) {
    if (type == SourceType.TRIP_COST) {
      // Avans mahsubu (P6-B8) eski satırdan çözülür; yeni satır yazılınca yeniden mahsup edilir.
      advanceOffsets.release(oldId);
    }
    List<CostShare> current = shares.findActive(type, oldId);
    if (current.isEmpty()) {
      return;
    }
    query.lockSource(type.name(), oldId);
    query.lockSource(type.name(), newId);
    requireReversible(current);
    Source target = sources.resolve(type, newId);
    List<Planned> planned = replan(target, current);
    for (CostShare old : current) {
      reverse(old, date, null);
    }
    apply(target, planned, date);
    audit.record(
        AuditEvent.COST_SHARES_REPLACED,
        AUDIT_TARGET + type + ":" + oldId,
        "carriedOverTo=" + newId);
  }

  /** Seferlerin geçerli müşteri paylarının TL toplamı (gelir tahmini). */
  @Transactional(readOnly = true)
  public Map<UUID, BigDecimal> customerTlByShipment(Collection<UUID> shipmentIds) {
    return query.customerTlByShipment(shipmentIds);
  }

  // --- takım yazımı

  private void apply(Source source, List<Planned> planned, LocalDate date) {
    List<CostShare> current = shares.findActive(source.type(), source.id());
    if (same(current, planned)) {
      return;
    }
    requireReversible(current);
    requireTripOpen(source, planned);
    for (Planned p : planned) {
      if (p.carrierMode() == CarrierMode.DEDUCT && query.hasPlan(p.offsetCostId())) {
        throw planOpen();
      }
    }
    List<CostShare> created = new ArrayList<>();
    for (Planned p : planned) {
      created.add(
          shares.save(
              new CostShare(
                  source.companyId(),
                  source.branchId(),
                  source.type(),
                  source.id(),
                  p.party(),
                  p.accountId(),
                  p.percent(),
                  new Money(p.amount(), source.money().currency()),
                  p.tlAmount(),
                  p.carrierMode(),
                  p.offsetCostId(),
                  date)));
    }
    UUID replacedBy = created.isEmpty() ? null : created.get(0).getId();
    for (CostShare old : current) {
      reverse(old, date, replacedBy);
    }
    for (int i = 0; i < created.size(); i++) {
      post(source, created.get(i), planned.get(i).label(), date);
    }
    syncMirror(source);
    if (!current.isEmpty()) {
      audit.record(
          AuditEvent.COST_SHARES_REPLACED,
          AUDIT_TARGET + source.type() + ":" + source.id(),
          "replacedBy=" + replacedBy);
    }
  }

  private void post(Source source, CostShare share, String label, LocalDate date) {
    switch (share.getParty()) {
      case OURS -> share.markPosted();
      case CUSTOMER -> {
        // Açık kalır: navlun ya da yansıtma faturası bekler.
      }
      case DRIVER -> {
        ledger.post(
            new Posting(
                share.getAccountId(),
                share.getBranchId(),
                Direction.DEBIT,
                share.getMoney(),
                date,
                LedgerDescriptions.fit(source.label() + " · sürücüden tahsil: " + label),
                SOURCE,
                share.getId(),
                null));
        share.markPosted();
      }
      case SUBCONTRACTOR -> {
        String number = documentNo(share);
        share.markInvoiced(
            documents.createReflection(
                new ReflectionCommand(
                    share.getAccountId(),
                    share.getBranchId(),
                    date,
                    date,
                    share.getMoney(),
                    number,
                    "Yansıtma faturası "
                        + number
                        + " · "
                        + source.label()
                        + (share.getCarrierMode() == CarrierMode.DEDUCT
                            ? " · taşeron ödemesinden düşülür"
                            : " · ayrı kalem"))));
      }
    }
  }

  private void reverse(CostShare share, LocalDate date, UUID replacedBy) {
    if (share.getParty() == Party.DRIVER) {
      ledger.reverseSource(SOURCE, share.getId(), date, "Masraf payı değişikliği");
    }
    if (share.getParty() == Party.SUBCONTRACTOR && share.getAccountDocumentId() != null) {
      documents.cancelReflection(share.getAccountDocumentId(), date, "Masraf payı değişikliği");
    }
    share.reverse(date, replacedBy);
  }

  /** Faturadaki müşteri payı ve planı açılmış giderden düşülen pay değiştirilemez. */
  private void requireReversible(List<CostShare> current) {
    for (CostShare share : current) {
      if (share.getParty() == Party.CUSTOMER && share.getStatus() == Status.INVOICED) {
        throw new BusinessException(
            HttpStatus.CONFLICT,
            "SHARE_INVOICED",
            "Faturalanmış müşteri payı değiştirilemez; önce faturayı iptal edin.");
      }
      if (share.getCarrierMode() == CarrierMode.DEDUCT && query.hasPlan(share.getOffsetCostId())) {
        throw planOpen();
      }
    }
  }

  /**
   * Sefer giderine bağlı yeni müşteri payı: iptal edilmiş seferde 422. Açık seferde navlun
   * faturasına kalem olur; faturası kesilmiş/kapanmış seferde ise yansıtma faturasına düşer (bkz.
   * {@link #attachesToFreight}).
   */
  private void requireTripOpen(Source source, List<Planned> planned) {
    if (source.tripCostId() == null
        || planned.stream().noneMatch(p -> p.party() == Party.CUSTOMER)) {
      return;
    }
    Shipment shipment = shipments.findById(source.shipmentId()).orElseThrow();
    if (shipment.getStatus() == ShipmentTypes.ShipmentStatus.CANCELLED) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "SHIPMENT_CANCELLED",
          "İptal edilen sefer faturalanmaz; pay müşteriye yansıtılamaz.");
    }
  }

  private boolean attachesToFreight(Source source) {
    if (source.tripCostId() == null) {
      return false;
    }
    Shipment shipment = shipments.findById(source.shipmentId()).orElse(null);
    return shipment == null
        || (shipment.getStatus() != ShipmentTypes.ShipmentStatus.INVOICED
            && shipment.getStatus() != ShipmentTypes.ShipmentStatus.CLOSED);
  }

  /** "Masrafın sahibi" özetini kaynak satırlara yazar (eski ekranlar ve 1.40 uyarıları için). */
  private void syncMirror(Source source) {
    CostShare customer =
        shares.findActive(source.type(), source.id()).stream()
            .filter(s -> s.getParty() == Party.CUSTOMER)
            .findFirst()
            .orElse(null);
    RebillOwner owner = customer == null ? RebillOwner.OURS : RebillOwner.CUSTOMER;
    UUID account = customer == null ? null : customer.getAccountId();
    if (source.type() == SourceType.VEHICLE_EXPENSE) {
      vehicleExpenses.findById(source.id()).ifPresent(e -> e.assignRebill(owner, account));
    }
    if (source.tripCostId() != null) {
      costs.findById(source.tripCostId()).ifPresent(c -> c.assignRebill(owner, account));
    }
  }

  // --- doğrulama ve tutar

  /**
   * Geçerli takımı yeni kaynak tutarına göre yeniden planlar (taraf kuralları kayıtta denetlendi).
   * Yüzde paylar yeniden hesaplanır; tutar paylı takımda farkı "bize ait" pay, o yoksa tek tutar
   * paylı satır (ör. kalan olarak girilmiş tek müşteri payı) alır.
   */
  private List<Planned> replan(Source source, List<CostShare> current) {
    List<Integer> amountRows = new ArrayList<>();
    int ours = -1;
    for (int i = 0; i < current.size(); i++) {
      if (current.get(i).getBasis() == Basis.AMOUNT) {
        amountRows.add(i);
      }
      if (current.get(i).getParty() == Party.OURS) {
        ours = i;
      }
    }
    int remainderRow =
        amountRows.isEmpty()
            ? -1
            : ours >= 0 ? ours : amountRows.size() == 1 ? amountRows.get(0) : -1;
    List<ShareLine> lines = new ArrayList<>();
    List<Planned> planned = new ArrayList<>();
    for (int i = 0; i < current.size(); i++) {
      CostShare share = current.get(i);
      boolean remainder = i == remainderRow;
      BigDecimal percent =
          remainder || share.getBasis() != Basis.PERCENT ? null : share.getPercent();
      BigDecimal amount =
          remainder || share.getBasis() == Basis.PERCENT ? null : share.getMoney().amount();
      lines.add(
          new ShareLine(
              share.getParty(),
              share.getAccountId(),
              null,
              percent,
              amount,
              share.getCarrierMode(),
              share.getOffsetCostId()));
      planned.add(
          new Planned(
              share.getParty(),
              share.getAccountId(),
              null,
              null,
              null,
              share.getCarrierMode(),
              share.getOffsetCostId(),
              labelOf(share)));
    }
    return amounts(source, lines, planned);
  }

  private String labelOf(CostShare share) {
    return switch (share.getParty()) {
      case OURS -> "bize ait";
      case CUSTOMER -> "müşteri";
      case DRIVER, SUBCONTRACTOR -> existing(share.getAccountId()).getName();
    };
  }

  private List<Planned> plan(Source source, List<ShareLine> lines) {
    if (lines.isEmpty()) {
      // Pay yok: masrafın tamamı bize ait.
      return List.of();
    }
    Set<String> keys = new HashSet<>();
    int open = 0;
    for (ShareLine line : lines) {
      String key =
          line.party() + ":" + (line.driverId() != null ? line.driverId() : line.accountId());
      if (!keys.add(key)) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "SHARE_DUPLICATED", "Aynı taraf takımda bir kez yer alır.");
      }
      if (line.percent() != null && line.amount() != null) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "SHARE_VALUE_INVALID", "Pay ya tutar ya yüzde olarak girilir.");
      }
      if (line.percent() == null && line.amount() == null) {
        open++;
      }
    }
    if (open > 1) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "SHARE_VALUE_REQUIRED",
          "Tutarı boş bırakılan (kalan) pay en çok bir tane olabilir.");
    }
    List<Planned> planned = new ArrayList<>();
    for (ShareLine line : lines) {
      planned.add(validate(source, line));
    }
    return amounts(source, lines, planned);
  }

  /** Tarafın kuralları; tutar sonra hesaplanır. */
  private Planned validate(Source source, ShareLine line) {
    if (line.party() != Party.SUBCONTRACTOR
        && (line.carrierMode() != null || line.offsetCostId() != null)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "CARRIER_MODE_INVALID",
          "Mahsup kipi yalnız taşeron payında seçilir.");
    }
    return switch (line.party()) {
      case OURS -> new Planned(Party.OURS, null, null, null, null, null, null, "bize ait");
      case CUSTOMER -> {
        UUID account = line.accountId();
        if (account == null && source.shipmentId() != null) {
          account =
              shipments.findById(source.shipmentId()).map(Shipment::getAccountId).orElse(null);
        }
        if (account == null) {
          throw accountRequired();
        }
        yield new Planned(
            Party.CUSTOMER, existing(account).getId(), null, null, null, null, null, "müşteri");
      }
      case SUBCONTRACTOR -> subcontractor(source, line);
      case DRIVER -> driver(source, line);
    };
  }

  private Planned subcontractor(Source source, ShareLine line) {
    if (line.accountId() == null) {
      throw accountRequired();
    }
    Account account = existing(line.accountId());
    if (line.carrierMode() == null) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "CARRIER_MODE_REQUIRED",
          "Taşeron payında bakiyeden düşülsün mü, ayrı satır mı seçilmelidir.");
    }
    UUID offset = null;
    if (line.carrierMode() == CarrierMode.DEDUCT) {
      if (line.offsetCostId() == null) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST,
            "OFFSET_COST_REQUIRED",
            "Bakiyeden düşülecek taşeron gideri seçilmelidir.");
      }
      TripCost cost =
          costs
              .findById(line.offsetCostId())
              .orElseThrow(
                  () ->
                      new BusinessException(
                          HttpStatus.NOT_FOUND,
                          "OFFSET_COST_NOT_FOUND",
                          "Düşülecek taşeron gideri bulunamadı."));
      if (!account.getId().equals(cost.getAccountId())
          || cost.getStatus() == TripCostStatus.REVERSED) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "OFFSET_COST_MISMATCH",
            "Düşülecek gider bu taşeronun geçerli gideri değil.");
      }
      // Düşme kapanışta açılan plandan yapılır; cariye yazılmış giderin planı elle açılır ve
      // düşülmezdi (kip fiilen "ayrı satır" olurdu).
      if (cost.getStatus() != TripCostStatus.OPEN || cost.getPostedAt() != null) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "OFFSET_COST_POSTED",
            "Cariye yazılmış taşeron giderinden düşülemez; payı ayrı satır olarak gösterin.");
      }
      if (!cost.getMoney().currency().equals(source.money().currency())) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "OFFSET_CURRENCY_MISMATCH",
            "Düşülecek giderin para birimi masrafınkiyle aynı olmalı.");
      }
      offset = cost.getId();
    } else if (line.offsetCostId() != null) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "CARRIER_MODE_INVALID",
          "Ayrı satır kipinde düşülecek gider seçilmez.");
    }
    return new Planned(
        Party.SUBCONTRACTOR,
        account.getId(),
        null,
        null,
        null,
        line.carrierMode(),
        offset,
        account.getName());
  }

  private Planned driver(Source source, ShareLine line) {
    if (line.driverId() == null) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "SHARE_DRIVER_REQUIRED", "Sürücü payında sürücü seçilmelidir.");
    }
    Driver driver =
        drivers
            .findById(line.driverId())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Sürücü bulunamadı."));
    scope.requireVisible(driver.getBranchId());
    if (driver.getBranchId() != null
        && !companies.companyOf(driver.getBranchId()).equals(source.companyId())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "DRIVER_COMPANY_MISMATCH",
          "Sürücü masrafın şirketinde çalışmıyor.");
    }
    if (driver.getAccountId() == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "DRIVER_ACCOUNT_MISSING",
          "Sürücünün carisi yok; sürücü kartını kaydedip yeniden deneyin.");
    }
    return new Planned(
        Party.DRIVER, driver.getAccountId(), null, null, null, null, null, driver.getFullName());
  }

  /**
   * Tutarlar: yüzde × masraf (2 hane); kalan pay = masraf − diğerleri (sıfırsa düşer). Kalan pay
   * yoksa yüzde yuvarlama farkı (pay başına en çok 0,01) bize ait paya, yoksa son yüzdeli paya
   * eklenir; aksi halde Σ ≠ masraf 422. TL karşılığı masrafın TL'sinden oranla, son pay farkı alır.
   */
  private static List<Planned> amounts(
      Source source, List<ShareLine> lines, List<Planned> planned) {
    BigDecimal total = source.money().amount();
    BigDecimal[] values = new BigDecimal[lines.size()];
    BigDecimal sum = BigDecimal.ZERO;
    int remainder = -1;
    int percents = 0;
    int lastPercent = -1;
    for (int i = 0; i < lines.size(); i++) {
      ShareLine line = lines.get(i);
      if (line.percent() != null) {
        values[i] = total.multiply(line.percent()).divide(HUNDRED, SCALE, RoundingMode.HALF_UP);
        percents++;
        lastPercent = i;
      } else if (line.amount() != null) {
        values[i] = line.amount();
      } else {
        remainder = i;
        continue;
      }
      sum = sum.add(values[i]);
    }
    BigDecimal diff = total.subtract(sum);
    if (remainder >= 0) {
      if (diff.signum() < 0) {
        throw sumMismatch();
      }
      values[remainder] = diff;
    } else if (diff.signum() != 0) {
      if (percents == 0 || diff.abs().compareTo(CENT.multiply(BigDecimal.valueOf(percents))) > 0) {
        throw sumMismatch();
      }
      int target = lastPercent;
      for (int i = 0; i < planned.size(); i++) {
        if (planned.get(i).party() == Party.OURS) {
          target = i;
        }
      }
      values[target] = values[target].add(diff);
    }
    List<Planned> result = new ArrayList<>();
    BigDecimal tlLeft = source.tlAmount();
    int last = -1;
    for (int i = 0; i < values.length; i++) {
      if (values[i].signum() > 0) {
        last = i;
      } else if (i != remainder) {
        throw sumMismatch();
      }
    }
    for (int i = 0; i < planned.size(); i++) {
      if (values[i].signum() == 0) {
        continue;
      }
      BigDecimal tl =
          i == last
              ? tlLeft
              : source.tlAmount().multiply(values[i]).divide(total, SCALE, RoundingMode.HALF_UP);
      tlLeft = tlLeft.subtract(tl);
      Planned p = planned.get(i);
      result.add(
          new Planned(
              p.party(),
              p.accountId(),
              lines.get(i).percent(),
              values[i],
              tl,
              p.carrierMode(),
              p.offsetCostId(),
              p.label()));
    }
    return result;
  }

  /** Geçerli takım istenenle aynı mı (sıra önemsiz). */
  private static boolean same(List<CostShare> current, List<Planned> planned) {
    if (current.size() != planned.size()) {
      return false;
    }
    Map<String, Integer> counts = new HashMap<>();
    for (CostShare s : current) {
      counts.merge(
          signature(
              s.getParty(),
              s.getAccountId(),
              s.getPercent(),
              s.getMoney().amount(),
              s.getCarrierMode(),
              s.getOffsetCostId()),
          1,
          Integer::sum);
    }
    for (Planned p : planned) {
      String key =
          signature(
              p.party(), p.accountId(), p.percent(), p.amount(), p.carrierMode(), p.offsetCostId());
      Integer left = counts.get(key);
      if (left == null || left == 0) {
        return false;
      }
      counts.put(key, left - 1);
    }
    return true;
  }

  private static String signature(
      Party party,
      UUID account,
      BigDecimal percent,
      BigDecimal amount,
      CarrierMode mode,
      UUID offset) {
    return party
        + "|"
        + account
        + "|"
        + (percent == null ? "-" : percent.stripTrailingZeros().toPlainString())
        + "|"
        + amount.stripTrailingZeros().toPlainString()
        + "|"
        + mode
        + "|"
        + offset;
  }

  // --- yardımcılar

  private CostShare visibleShare(UUID id) {
    CostShare share =
        shares
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "SHARE_NOT_FOUND", "Masraf payı bulunamadı."));
    requirePermission(share.getSourceType(), true);
    scope.requireVisible(share.getBranchId());
    return share;
  }

  private Account existing(UUID accountId) {
    return accounts
        .findById(accountId)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Cari bulunamadı."));
  }

  /**
   * Kaynağın modülüne göre izin: araç masrafı FLEET, sefer/sürücü masrafı SHIPMENT, 12.8 FINANCE.
   */
  private static void requirePermission(SourceType type, boolean write) {
    String permission =
        switch (type) {
          case VEHICLE_EXPENSE -> write ? "FLEET_EDIT" : "FLEET_VIEW";
          case TRIP_COST, DRIVER_EXPENSE -> write ? "SHIPMENT_DISPATCH" : "SHIPMENT_VIEW";
          case EXPENSE -> write ? "FINANCE_MANAGE" : "FINANCE_VIEW";
        };
    if (!AccountAccess.hasAuthority(permission)) {
      throw new BusinessException(
          HttpStatus.FORBIDDEN,
          "COST_SHARE_FORBIDDEN",
          "Bu masrafın paylarını yönetme yetkiniz yok.");
    }
  }

  private static String documentNo(CostShare share) {
    return "YF-" + share.getId().toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
  }

  private Map<UUID, String> accountNames(List<CostShare> list) {
    Set<UUID> ids = new HashSet<>();
    list.stream().map(CostShare::getAccountId).filter(Objects::nonNull).forEach(ids::add);
    Map<UUID, String> names = new HashMap<>();
    accounts.findAllById(ids).forEach(a -> names.put(a.getId(), a.getName()));
    return names;
  }

  private CostShareSetResponse toSet(Source source, List<CostShare> list) {
    Map<UUID, String> names = accountNames(list);
    return new CostShareSetResponse(
        source.type(),
        source.id(),
        source.companyId(),
        source.branchId(),
        source.shipmentId(),
        source.tripCostId(),
        source.money(),
        source.tlAmount(),
        attachToFreightMode(source),
        list.stream().map(s -> toResponse(s, names)).toList());
  }

  private InvoiceMode attachToFreightMode(Source source) {
    return attachesToFreight(source) ? InvoiceMode.FREIGHT_INVOICE : InvoiceMode.REFLECTION_INVOICE;
  }

  private static CostShareResponse toResponse(CostShare s, Map<UUID, String> names) {
    return new CostShareResponse(
        s.getId(),
        s.getSourceType(),
        s.getSourceId(),
        s.getParty(),
        s.getAccountId(),
        s.getAccountId() == null ? null : names.get(s.getAccountId()),
        s.getBasis(),
        s.getPercent(),
        s.getMoney(),
        s.getTlAmount(),
        s.getCarrierMode(),
        s.getOffsetCostId(),
        s.getStatus(),
        s.getAccountDocumentId(),
        s.getShareDate());
  }

  private static BusinessException accountRequired() {
    return new BusinessException(
        HttpStatus.BAD_REQUEST, "SHARE_ACCOUNT_REQUIRED", "Payın carisi seçilmelidir.");
  }

  private static BusinessException sumMismatch() {
    return new BusinessException(
        HttpStatus.UNPROCESSABLE_ENTITY,
        "SHARES_SUM_MISMATCH",
        "Payların toplamı masraf tutarına eşit olmalı.");
  }

  private static BusinessException planOpen() {
    return new BusinessException(
        HttpStatus.CONFLICT,
        "OFFSET_PLAN_OPEN",
        "Taşeron giderinin ödeme planı açıldı; düşülen pay değiştirilemez.");
  }

  private static BusinessException notRebillable(UUID id) {
    return new BusinessException(
        HttpStatus.UNPROCESSABLE_ENTITY,
        "COST_NOT_REBILLABLE",
        "Gider bu seferin müşteriye yansıtılacak gideri değil: " + id);
  }
}
