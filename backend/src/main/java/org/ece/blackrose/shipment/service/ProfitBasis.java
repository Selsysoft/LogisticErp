package org.ece.blackrose.shipment.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.costshare.domain.CostShareTypes.Party;
import org.ece.blackrose.costshare.repository.CostShareQuery;
import org.ece.blackrose.costshare.repository.CostShareQuery.ShipmentShare;
import org.ece.blackrose.finance.repository.ExpenseRepositories.ExpenseRepository;
import org.ece.blackrose.finance.service.ExchangeRateService;
import org.ece.blackrose.fleet.domain.FleetSettings;
import org.ece.blackrose.fleet.domain.VehicleExpense;
import org.ece.blackrose.fleet.repository.FleetRepositories.FleetSettingsRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleExpenseRepository;
import org.ece.blackrose.fleet.service.FuelAllocationService;
import org.ece.blackrose.shipment.domain.FreightInvoice;
import org.ece.blackrose.shipment.domain.FreightInvoiceLine;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentLeg;
import org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.InvoiceStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.domain.TripCost;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.FreightInvoiceLineRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.FreightInvoiceRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentLegRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.TripCostRepository;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Kârlılık hesap tabanı (P8-B5; 1.6, 1.35, R.87). Sefer kartı ({@code /shipments/{id}/profit}),
 * sefer dönem listesi, araç dökümü geliri ve yönetim kârlılık raporunun her kırılımı (sefer,
 * müşteri, güzergâh, araç, sürücü, mülkiyet) rakamı yalnız buradan alır.
 *
 * <ul>
 *   <li><b>Faturalı gelir:</b> seferin geçerli faturasının (navlun ya da iptal bedeli) net TL'si +
 *       toplu fatura kalemleri (navlun, yansıtma, bekleme ve durak masrafı; P6-B1, P9-B2).
 *   <li><b>Tahmini gelir:</b> faturası kesilmemiş, iptal edilmemiş seferde sefer alacağının (navlun
 *       net + bekleme + durak masrafları, P9-B2) TL karşılığı + müşteriye yansıtılacak gider
 *       payları (1.40); kur bulunamazsa boş. Fatura kesilince sıfırlanır, tutar faturalı sütuna
 *       geçer.
 *   <li><b>Gider (KDV hariç tek taban):</b> sefer giderlerinin TL neti (ters kaydı alınmış araç
 *       gideri hariç) + sefer bağlamlı kayıtlı masrafın KDV hariç net TL'si (12.8 OK-12.8-12) +
 *       onaylı (ters çevrilmemiş) sefer harcırahının onay kuruyla TL karşılığı (P8-B3; hak ediş
 *       cariye yazılır, sefer gideri satırı açılmaz). Poliçe/MTV masrafı sefere bağlansa bile
 *       sayılmaz; o gider araç kârlılığında aylık dağıtımla girer (P7-B6, çift sayım yok). Onaylı
 *       harcırahı olan seferde PER_DIEM türlü sefer gideri sayılmaz (P9-B3, GUNLUK D-25/3: harcırah
 *       iki kez sayılmaz). Sefer gideri tutarı NET'tir; KDV ayrı alandadır (P9-B3).
 *   <li><b>Gider türü kırılımı (P9-B3):</b> aynı giderin türe göre payları (sefer gideri türü,
 *       {@code EXPENSE} kayıtlı masraf, {@code PER_DIEM} harcırah); 2 haneye yuvarlanır, yuvarlama
 *       farkı en büyük paya yazılır, toplam gidere eşittir. Taban değişmez, kırılım ek alandır.
 *   <li><b>İptal (O-33):</b> iptal edilen seferin geliri yalnız iptal bedeli faturası, gideri
 *       gerçekleşen.
 *   <li><b>Geri kazanım (Paket 16b, HATA 2):</b> sefere bağlı masrafın sürücü ve taşeron payı (KDV
 *       hariç) giderden düşülür ({@code RECOVERED}, eksi): şirket o tutarı geri alır. Müşteri payı
 *       gelirdir (yukarıda), "bize ait" pay giderde kalır.
 *   <li><b>Kayıtlı masrafın müşteri payı (HATA 1):</b> sefer bağlamlı kayıtlı masrafın müşteri payı
 *       (KDV hariç) yansıtma faturası kesilmemişse tahmini gelir (sefer faturalı olsa da),
 *       kesilmişse faturalı gelirdir; iptal edilen seferde tahmini sayılmaz. Navlun faturasına
 *       kalem olmadığı için çift sayım yoktur.
 *   <li><b>Km oranlı yakıt payı (Paket 16b):</b> firma ayarı açıksa ({@code
 *       fleet_settings.fuel_allocation_to_trips}, varsayılan açık) etapların depo paylarının TL'si
 *       ({@link FuelAllocationService#tripFuelTl}) {@code FUEL_ALLOCATED} olarak gidere girer. Çift
 *       sayım kuralı tek yerdedir: sefere doğrudan bağlı yakıt alımı paylaştırma TL havuzundan
 *       çıkarılır ve yalnız bağlı seferde doğrudan gider sayılır; sefer gideri/sürücü masrafı
 *       olarak girilen yakıt zaten havuzda değildir.
 *   <li><b>Şoför ek hak edişi (2026-12-03):</b> seferin turundaki hak edişler (sefer ücreti, karne,
 *       T1, yemek, diğer; {@link TripEntitlementSource}) TL'ye çevrilip turun seferlerine gelir
 *       oranında (gelir yoksa eşit) dağıtılır ve {@code DRIVER_ENTITLEMENT} olarak gidere girer.
 *       Onaylı harcırahı (ya da harcırah gideri) olan seferde yemek payı sayılmaz (çift sayım yok).
 *       Avans gider değildir (sürücü carisine ön ödemedir).
 *   <li><b>Sefer ücreti (DA-20b P3):</b> maaş tanımı sefer ücretli (TRIP_FEE) şoförün ücreti, etap
 *       şoförü başına bir kez, seferin günündeki kurla {@code DRIVER_TRIP_FEE} olarak gidere girer
 *       (ücret her şey dahil: resmi maaş ödeme günü hak edişten düşülür, kâr tam ücreti görür).
 *       Aylık modeldeki şoförde satır yoktur; turda elle sefer ücreti hak edişi bu şoförde
 *       sayılmaz.
 *   <li><b>Sabit pay (DA-20b P2):</b> turun sabit payları (poliçeden gelen sigorta/kasko/MTV/
 *       muayene, amortisman, sabit sürücü maliyeti; kapalı turda anlık görüntü) TL'ye çevrilip aynı
 *       gelir ağırlığıyla {@code FIXED_SHARE} olarak gidere girer. Turda olmayan seferde (DA-22)
 *       çekicinin araç-ay sabit gider kalanı (fixed-costs mutabakatındaki F − Y) o ayın tursuz
 *       seferlerine aynı gelir ağırlığıyla girer; kaynak tektir, mutabakat aynı tutarı gösterir.
 *       Araç kârlılığı raporu poliçeleri aylık dağıttığından orada sabit pay giderden düşülür
 *       ({@link ShipmentProfit#legCostWithoutFixed}).
 *   <li><b>Etap payı:</b> gelir ve gider etaplara km oranında (gerçek km, yoksa sayaç farkı)
 *       dağıtılır; bir etabın km'si yoksa eşit. Yuvarlama farkı son etaba yazılır, paylar toplamı
 *       sefer toplamına eşittir. Etapsız sefer tek "atanmamış" pay taşır.
 * </ul>
 *
 * <p>Tutarlar 2 haneye yuvarlanır. Kapsam ve mali maske çağıranda.
 */
@Service
public class ProfitBasis {

  static final int SCALE = 2;
  private static final int CHUNK = 1000;
  static final String EXPENSE_KIND = "EXPENSE";
  static final String RECOVERED_KIND = "RECOVERED";
  static final String FUEL_ALLOCATED_KIND = "FUEL_ALLOCATED";
  static final String ENTITLEMENT_KIND = "DRIVER_ENTITLEMENT";
  static final String FIXED_SHARE_KIND = TripEntitlementSource.FIXED_SHARE;
  static final String TRIP_FEE_KIND = "DRIVER_TRIP_FEE";
  private static final String MEAL = "MEAL";
  private static final String PER_DIEM_KIND = CostKind.PER_DIEM.name();

  /** Gider türü payı (P9-B3). */
  public record CostKindShare(String kind, BigDecimal costTl) {}

  /**
   * Kârlılık detayının gider kalemi (2026-12-04): tür, grup (sabit payda TRACTOR / TRAILER / DRIVER
   * / GENERAL, hak edişte DRIVER, diğerlerinde boş), etiket, yuvarlanmamış TL; biliniyorsa özgün
   * para birimi, tutarı ve tarihi (USD görünümü kalemin gününün kurunu kullanır). DA-22: {@code
   * source} sefer giderinde TRIP_COST ya da (araç giderinden bağlıysa) VEHICLE_EXPENSE, {@code
   * sourceId} sefer gideri kimliği; diğer kalemlerde boş.
   */
  public record CostItem(
      String kind,
      String group,
      String label,
      BigDecimal tl,
      String currency,
      BigDecimal originalAmount,
      LocalDate date,
      String source,
      UUID sourceId) {

    public CostItem(
        String kind,
        String group,
        String label,
        BigDecimal tl,
        String currency,
        BigDecimal originalAmount,
        LocalDate date) {
      this(kind, group, label, tl, currency, originalAmount, date, null, null);
    }

    /** Aynı kalemin başka TL tutarı. */
    public CostItem withTl(BigDecimal newTl) {
      return new CostItem(
          kind, group, label, newTl, currency, originalAmount, date, source, sourceId);
    }
  }

  /**
   * Tek seferin tabanı ve gider kalemleri (kalemler türe göre {@code costBreakdown}'u oluşturur).
   */
  public record ProfitDetail(ShipmentProfit profit, List<CostItem> items) {}

  /** Kalem toplayıcı; boşsa izlenmez (liste ve raporlar). */
  private static final class Items {
    private final Map<UUID, List<CostItem>> byShipment = new HashMap<>();

    void track(
        UUID shipment,
        String kind,
        String group,
        String label,
        BigDecimal tl,
        String currency,
        BigDecimal original,
        LocalDate date) {
      byShipment
          .computeIfAbsent(shipment, key -> new ArrayList<>())
          .add(new CostItem(kind, group, label, tl, currency, original, date));
    }

    void trackSource(UUID shipment, CostItem item) {
      byShipment.computeIfAbsent(shipment, key -> new ArrayList<>()).add(item);
    }
  }

  /** Etabın payı; kaynak alanları boşsa "atanmamış". */
  public record LegShare(
      UUID legId,
      UUID vehicleId,
      UUID trailerId,
      UUID driverId,
      UUID carrierAccountId,
      BigDecimal billedRevenueTl,
      BigDecimal estimatedRevenueTl,
      BigDecimal costTl) {}

  /** Seferin kârlılık tabanı. {@code estimatedRevenueTl} boşsa (kur yok) gelir bilinmez. */
  public record ShipmentProfit(
      UUID shipmentId,
      String number,
      UUID accountId,
      String origin,
      String destination,
      ShipmentStatus status,
      BigDecimal billedRevenueTl,
      BigDecimal estimatedRevenueTl,
      BigDecimal costTl,
      boolean invoiced,
      boolean cancelled,
      List<LegShare> legs,
      List<CostKindShare> costBreakdown) {

    /** Kırılımsız taban (eski çağıranlar). */
    public ShipmentProfit(
        UUID shipmentId,
        String number,
        UUID accountId,
        String origin,
        String destination,
        ShipmentStatus status,
        BigDecimal billedRevenueTl,
        BigDecimal estimatedRevenueTl,
        BigDecimal costTl,
        boolean invoiced,
        boolean cancelled,
        List<LegShare> legs) {
      this(
          shipmentId,
          number,
          accountId,
          origin,
          destination,
          status,
          billedRevenueTl,
          estimatedRevenueTl,
          costTl,
          invoiced,
          cancelled,
          legs,
          List.of());
    }

    /** Faturalı + tahmini; tahmin bilinmiyorsa boş. */
    public BigDecimal revenueTl() {
      return estimatedRevenueTl == null ? null : billedRevenueTl.add(estimatedRevenueTl);
    }

    public BigDecimal marginTl() {
      BigDecimal revenue = revenueTl();
      return revenue == null ? null : revenue.subtract(costTl);
    }

    /** Sürücü/taşeron payı (geri kazanım; artı tutar), giderden düşülmüştür. */
    public BigDecimal recoveredTl() {
      return kindTotal(RECOVERED_KIND).negate();
    }

    /** Km oranlı yakıt payı; gidere dahildir. */
    public BigDecimal fuelAllocatedTl() {
      return kindTotal(FUEL_ALLOCATED_KIND);
    }

    /** Turun sabit paylarından bu sefere düşen (DA-20b P2); gidere dahildir. */
    public BigDecimal fixedShareTl() {
      return kindTotal(FIXED_SHARE_KIND);
    }

    /**
     * Etabın gideri, sabit paylar hariç (araç kârlılığı poliçeleri aylık dağıtır; çift sayım yok).
     * Etap payları aynı ağırlıkla bölündüğünden sabit pay etap giderine orantılı düşülür.
     */
    public BigDecimal legCostWithoutFixed(LegShare leg) {
      BigDecimal fixed = fixedShareTl();
      if (fixed.signum() == 0 || costTl.signum() == 0) {
        return leg.costTl();
      }
      return leg.costTl()
          .subtract(fixed.multiply(leg.costTl()).divide(costTl, SCALE, RoundingMode.HALF_UP));
    }

    private BigDecimal kindTotal(String kind) {
      return costBreakdown.stream()
          .filter(share -> share.kind().equals(kind))
          .map(CostKindShare::costTl)
          .reduce(BigDecimal.ZERO.setScale(SCALE), BigDecimal::add);
    }
  }

  private final ShipmentRepository shipments;
  private final ShipmentLegRepository legs;
  private final TripCostRepository costs;
  private final VehicleExpenseRepository vehicleExpenses;
  private final FreightInvoiceRepository invoices;
  private final FreightInvoiceLineRepository lines;
  private final ExpenseRepository expenses;
  private final CostShareQuery costShares;
  private final ExchangeRateService rates;
  private final TenantClock clock;
  private final TripCharges tripCharges;
  private final FuelAllocationService fuel;
  private final FleetSettingsRepository fleetSettings;
  private final ObjectProvider<TripEntitlementSource> entitlementSource;

  @PersistenceContext private EntityManager entityManager;

  @SuppressWarnings("java:S107")
  public ProfitBasis(
      ShipmentRepository shipments,
      ShipmentLegRepository legs,
      TripCostRepository costs,
      VehicleExpenseRepository vehicleExpenses,
      FreightInvoiceRepository invoices,
      FreightInvoiceLineRepository lines,
      ExpenseRepository expenses,
      CostShareQuery costShares,
      ExchangeRateService rates,
      TenantClock clock,
      TripCharges tripCharges,
      FuelAllocationService fuel,
      FleetSettingsRepository fleetSettings,
      ObjectProvider<TripEntitlementSource> entitlementSource) {
    this.entitlementSource = entitlementSource;
    this.fuel = fuel;
    this.fleetSettings = fleetSettings;
    this.shipments = shipments;
    this.legs = legs;
    this.costs = costs;
    this.vehicleExpenses = vehicleExpenses;
    this.invoices = invoices;
    this.lines = lines;
    this.expenses = expenses;
    this.costShares = costShares;
    this.rates = rates;
    this.clock = clock;
    this.tripCharges = tripCharges;
  }

  /** Verilen seferlerin tabanı (bulunmayan kimlik atlanır); sıra korunmaz. */
  @Transactional(readOnly = true)
  public List<ShipmentProfit> ofIds(Collection<UUID> shipmentIds) {
    List<UUID> ids = List.copyOf(new HashSet<>(shipmentIds));
    List<Shipment> list = new ArrayList<>();
    for (int i = 0; i < ids.size(); i += CHUNK) {
      list.addAll(shipments.findAllById(ids.subList(i, Math.min(ids.size(), i + CHUNK))));
    }
    return of(list);
  }

  /**
   * Verilen seferlerin tabanı, aynı sırayla.
   *
   * <p>P4 performans (2026-12-04): parçalar planlanan yükleme tarihine göre kurulur (bir parça bir
   * iki aya düşer; tur ve tursuz ay kardeşleri çoğunlukla aynı parçadadır) ve bir çağrı boyunca
   * seferlerin gelir ağırlığı bir kez hesaplanır ({@link #revenueMemo}).
   */
  @Transactional(readOnly = true)
  public List<ShipmentProfit> of(List<Shipment> list) {
    List<Shipment> sorted = new ArrayList<>(list);
    sorted.sort(
        Comparator.comparing(
                Shipment::getPlannedPickup, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(Shipment::getId));
    Map<UUID, ShipmentProfit> byId = new HashMap<>();
    withMemo(
        () -> {
          for (int i = 0; i < sorted.size(); i += CHUNK) {
            chunk(sorted.subList(i, Math.min(sorted.size(), i + CHUNK)))
                .forEach(row -> byId.put(row.shipmentId(), row));
          }
          return null;
        });
    List<ShipmentProfit> result = new ArrayList<>(list.size());
    for (Shipment shipment : list) {
      ShipmentProfit row = byId.get(shipment.getId());
      if (row != null) {
        result.add(row);
      }
    }
    return result;
  }

  /**
   * Bir çağrı boyunca sefer gelir ağırlığı (fatura + tahmin; hak ediş dağıtımının ağırlığı). Gelir
   * hak edişten bağımsızdır; iç içe çağrıda dıştaki kullanılır.
   */
  private final ThreadLocal<Map<UUID, BigDecimal>> revenueMemo = new ThreadLocal<>();

  private <T> T withMemo(Supplier<T> work) {
    if (revenueMemo.get() != null) {
      return work.get();
    }
    revenueMemo.set(new HashMap<>());
    try {
      return work.get();
    } finally {
      revenueMemo.remove();
    }
  }

  private List<ShipmentProfit> chunk(List<Shipment> list) {
    return chunk(list, null);
  }

  /** Tek seferin tabanı ve gider kalemleri (kârlılık sekmesinin detay paneli). */
  @Transactional(readOnly = true)
  public ProfitDetail detail(Shipment shipment) {
    Items items = new Items();
    ShipmentProfit profit = withMemo(() -> chunk(List.of(shipment), items)).get(0);
    return new ProfitDetail(
        profit, List.copyOf(items.byShipment.getOrDefault(shipment.getId(), List.of())));
  }

  private List<ShipmentProfit> chunk(List<Shipment> list, Items items) {
    if (list.isEmpty()) {
      return List.of();
    }
    List<UUID> ids = list.stream().map(Shipment::getId).toList();
    List<TripCost> allCosts = costs.findByShipmentIdIn(ids);
    Map<UUID, List<ShipmentLeg>> legsByShipment =
        legs.findByShipmentIdIn(ids).stream()
            .sorted(Comparator.comparingInt(ShipmentLeg::getSequenceNo))
            .collect(Collectors.groupingBy(ShipmentLeg::getShipmentId));
    List<ShipmentShare> shares = costShares.sharesByShipment(ids);
    Revenue revenue = revenue(list, ids, allCosts, shares);
    Map<UUID, BigDecimal> billedById = revenue.billed();
    Map<UUID, BigDecimal> estimatedById = revenue.estimated();
    Map<UUID, Map<String, BigDecimal>> costByKind =
        costTotals(
            ids,
            allCosts,
            shares,
            fuelAllocated(list, legsByShipment, billedById, estimatedById),
            items);
    addTripFees(list, billedById, estimatedById, costByKind, items);
    addEntitlements(ids, billedById, estimatedById, costByKind, items);
    List<ShipmentProfit> rows = new ArrayList<>();
    for (Shipment shipment : list) {
      UUID id = shipment.getId();
      boolean cancelled = shipment.getStatus() == ShipmentStatus.CANCELLED;
      boolean invoiced = revenue.invoiced().contains(id);
      BigDecimal billed = billedById.get(id);
      BigDecimal estimated = estimatedById.get(id);
      Map<String, BigDecimal> kinds = costByKind.getOrDefault(id, Map.of());
      BigDecimal cost = round(kinds.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add));
      rows.add(
          new ShipmentProfit(
              id,
              shipment.getNumber(),
              shipment.getAccountId(),
              shipment.getOrigin(),
              shipment.getDestination(),
              shipment.getStatus(),
              billed,
              estimated,
              cost,
              invoiced,
              cancelled,
              legShares(legsByShipment.getOrDefault(id, List.of()), billed, estimated, cost),
              breakdown(kinds, cost)));
    }
    return rows;
  }

  /** Seferlerin faturalı ve tahmini geliri (hak edişten bağımsız). */
  private record Revenue(
      Map<UUID, BigDecimal> billed, Map<UUID, BigDecimal> estimated, Set<UUID> invoiced) {}

  private Revenue revenue(
      List<Shipment> list, List<UUID> ids, List<TripCost> allCosts, List<ShipmentShare> shares) {
    Map<UUID, BigDecimal> rebill = costShares.customerTlByShipment(ids);
    // Kayıtlı masrafın müşteri payı: yansıtma faturası bekleyen tahmini, kesilmiş faturalı gelir.
    Map<UUID, BigDecimal> expenseOpen = new HashMap<>();
    Map<UUID, BigDecimal> expenseBilled = new HashMap<>();
    for (ShipmentShare share : shares) {
      if (share.party() == Party.CUSTOMER && share.expense()) {
        (share.invoiced() ? expenseBilled : expenseOpen)
            .merge(share.shipmentId(), share.netTl(), BigDecimal::add);
      }
    }
    Map<UUID, FreightInvoice> invoiceByShipment =
        ShipmentViews.index(
            invoices.findByShipmentIdInAndStatus(ids, InvoiceStatus.ISSUED),
            FreightInvoice::getShipmentId);
    Set<UUID> bulkInvoiced = new HashSet<>();
    Map<UUID, BigDecimal> bulk = bulkRevenue(ids, allCosts, bulkInvoiced);
    Map<UUID, List<TripCharges.Charge>> extras = tripCharges.of(list);
    Map<UUID, BigDecimal> billedById = new HashMap<>();
    Map<UUID, BigDecimal> estimatedById = new HashMap<>();
    Map<String, Optional<BigDecimal>> rateCache = new HashMap<>();
    for (Shipment shipment : list) {
      UUID id = shipment.getId();
      FreightInvoice invoice = invoiceByShipment.get(id);
      boolean cancelled = shipment.getStatus() == ShipmentStatus.CANCELLED;
      boolean invoiced = invoice != null || bulkInvoiced.contains(id);
      BigDecimal billed =
          (invoice != null ? invoice.getNetTl() : BigDecimal.ZERO)
              .add(bulk.getOrDefault(id, BigDecimal.ZERO))
              .add(expenseBilled.getOrDefault(id, BigDecimal.ZERO));
      BigDecimal pendingExpense = expenseOpen.getOrDefault(id, BigDecimal.ZERO);
      BigDecimal estimated;
      if (cancelled) {
        // İptal edilen sefer faturalanmaz: yansıtılacak gider gelir tahmini değildir (zarar
        // görünür).
        estimated = BigDecimal.ZERO;
      } else if (invoiced) {
        // Kayıtlı masrafın müşteri payı navlun faturasında değildir; yansıtma faturası bekler.
        estimated = pendingExpense;
      } else {
        BigDecimal freight =
            estimateRevenue(
                shipment, TripCharges.total(extras.getOrDefault(id, List.of())), rateCache);
        estimated =
            freight == null
                ? null
                : freight.add(rebill.getOrDefault(id, BigDecimal.ZERO)).add(pendingExpense);
      }
      billedById.put(id, round(billed));
      estimatedById.put(id, estimated == null ? null : round(estimated));
    }
    Set<UUID> invoicedIds = new HashSet<>(bulkInvoiced);
    invoicedIds.addAll(invoiceByShipment.keySet());
    return new Revenue(billedById, estimatedById, invoicedIds);
  }

  /** Gelir ağırlığı (tur kardeşi ve tursuz ay kardeşi): fatura + tahmin, tahminsizse fatura. */
  private Map<UUID, BigDecimal> revenueWeights(Collection<UUID> shipmentIds) {
    Map<UUID, BigDecimal> result = new HashMap<>();
    List<UUID> all = List.copyOf(shipmentIds);
    for (int i = 0; i < all.size(); i += CHUNK) {
      List<Shipment> list = shipments.findAllById(all.subList(i, Math.min(all.size(), i + CHUNK)));
      if (list.isEmpty()) {
        continue;
      }
      List<UUID> ids = list.stream().map(Shipment::getId).toList();
      Revenue revenue =
          revenue(list, ids, costs.findByShipmentIdIn(ids), costShares.sharesByShipment(ids));
      for (UUID id : ids) {
        BigDecimal estimated = revenue.estimated().get(id);
        result.put(
            id, revenue.billed().get(id).add(estimated == null ? BigDecimal.ZERO : estimated));
      }
    }
    return result;
  }

  /**
   * Tur hak edişlerini seferlere dağıtır (gelir oranı; tur gelirsizse eşit; yuvarlama farkı son
   * üyeye, sıra turdaki eklenme sırası, böylece her çağrıda aynı pay). Partide olmayan tur (ya da
   * tursuz ay) kardeşinin yalnız geliri okunur; çağrı boyunca bir kez ({@link #revenueMemo}).
   */
  private void addEntitlements(
      List<UUID> ids,
      Map<UUID, BigDecimal> billedById,
      Map<UUID, BigDecimal> estimatedById,
      Map<UUID, Map<String, BigDecimal>> costByKind,
      Items items) {
    TripEntitlementSource source = entitlementSource.getIfAvailable();
    if (source == null) {
      return;
    }
    TripEntitlementSource.Tours tours = source.forShipments(ids);
    if (tours.entitlements().isEmpty()) {
      return;
    }
    Set<UUID> own = new HashSet<>(ids);
    Map<UUID, BigDecimal> revenue = new HashMap<>();
    for (UUID id : ids) {
      BigDecimal estimated = estimatedById.get(id);
      revenue.put(id, billedById.get(id).add(estimated == null ? BigDecimal.ZERO : estimated));
    }
    Map<UUID, BigDecimal> memo = revenueMemo.get();
    if (memo != null) {
      memo.putAll(revenue);
    }
    Set<UUID> siblings = new HashSet<>();
    tours
        .entitlements()
        .keySet()
        .forEach(tour -> siblings.addAll(tours.membersByTour().getOrDefault(tour, List.of())));
    siblings.removeAll(own);
    if (memo != null) {
      for (Iterator<UUID> it = siblings.iterator(); it.hasNext(); ) {
        UUID sibling = it.next();
        BigDecimal known = memo.get(sibling);
        if (known != null) {
          revenue.put(sibling, known);
          it.remove();
        }
      }
    }
    if (!siblings.isEmpty()) {
      Map<UUID, BigDecimal> computed = revenueWeights(siblings);
      revenue.putAll(computed);
      if (memo != null) {
        memo.putAll(computed);
      }
    }
    tours
        .entitlements()
        .forEach(
            (tour, lines) -> {
              List<UUID> members = tours.membersByTour().getOrDefault(tour, List.of());
              if (members.isEmpty()) {
                return;
              }
              List<BigDecimal> weights =
                  members.stream()
                      .map(
                          member ->
                              revenue.getOrDefault(member, BigDecimal.ZERO).max(BigDecimal.ZERO))
                      .toList();
              if (weights.stream().allMatch(weight -> weight.signum() == 0)) {
                weights = members.stream().map(member -> BigDecimal.ONE).toList();
              }
              // Sabit paylar satır satır gelir (detay paneli) ama tek toplam olarak bölünür:
              // sefer payı satır sayısına göre kuruş kaymaz; kalemler bu paydan orantılıdır.
              List<TripEntitlementSource.EntitlementTl> fixedLines =
                  lines.stream().filter(line -> FIXED_SHARE_KIND.equals(line.kind())).toList();
              if (!fixedLines.isEmpty()) {
                BigDecimal fixedTotal =
                    fixedLines.stream()
                        .map(TripEntitlementSource.EntitlementTl::amountTl)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                List<BigDecimal> parts = split(fixedTotal, weights);
                for (int i = 0; i < members.size(); i++) {
                  UUID member = members.get(i);
                  if (!own.contains(member)) {
                    continue;
                  }
                  add(costByKind, member, FIXED_SHARE_KIND, parts.get(i));
                  if (items != null && fixedTotal.signum() != 0) {
                    String shareSuffix =
                        members.size() > 1 ? shareNote(parts.get(i), fixedTotal) : "";
                    for (TripEntitlementSource.EntitlementTl line : fixedLines) {
                      BigDecimal tl =
                          parts
                              .get(i)
                              .multiply(line.amountTl())
                              .divide(fixedTotal, 6, RoundingMode.HALF_UP);
                      items.track(
                          member,
                          FIXED_SHARE_KIND,
                          line.group(),
                          line.label() + shareSuffix,
                          tl,
                          line.currency(),
                          proportional(line.originalAmount(), tl, line.amountTl()),
                          line.date());
                    }
                  }
                }
              }
              for (TripEntitlementSource.EntitlementTl line : lines) {
                if (FIXED_SHARE_KIND.equals(line.kind())) {
                  continue;
                }
                List<BigDecimal> parts = split(line.amountTl(), weights);
                String kind =
                    FIXED_SHARE_KIND.equals(line.kind()) ? FIXED_SHARE_KIND : ENTITLEMENT_KIND;
                for (int i = 0; i < members.size(); i++) {
                  UUID member = members.get(i);
                  if (own.contains(member)
                      && !(MEAL.equals(line.kind()) && hasPerDiem(costByKind, member))) {
                    add(costByKind, member, kind, parts.get(i));
                    if (items != null) {
                      String shareSuffix =
                          members.size() > 1 ? shareNote(parts.get(i), line.amountTl()) : "";
                      items.track(
                          member,
                          kind,
                          line.group(),
                          line.label() + shareSuffix,
                          parts.get(i),
                          line.currency(),
                          proportional(line.originalAmount(), parts.get(i), line.amountTl()),
                          line.date());
                    }
                  }
                }
              }
            });
  }

  /**
   * DA-20b P3: sefer ücretli şoförün (maaş tanımı TRIP_FEE, seferin gününde geçerli) ücreti. Turda
   * olmayan seferlerde etap şoförü başına bir kez seferin günündeki kurla; tur içindeki seferlerde
   * ise tur başına bir kez turun en erken sefer günündeki kurla hesaplanıp tur seferlerine gelir
   * ağırlığıyla paylaştırılır (çok bacaklı gidiş-dönüş turda çift sayılmaz).
   */
  private void addTripFees(
      List<Shipment> list,
      Map<UUID, BigDecimal> billedById,
      Map<UUID, BigDecimal> estimatedById,
      Map<UUID, Map<String, BigDecimal>> costByKind,
      Items items) {
    List<UUID> ids =
        list.stream()
            .filter(s -> s.getStatus() != ShipmentStatus.CANCELLED)
            .map(Shipment::getId)
            .toList();
    if (ids.isEmpty()) {
      return;
    }
    Map<UUID, UUID> tourOfShipment = new HashMap<>();
    Map<UUID, LocalDate> tourStartDates = new HashMap<>();
    for (Object item :
        entityManager
            .createNativeQuery(
                "select vts.shipment_id, vt.id, vt.start_date from vehicle_tour_shipment vts"
                    + " join vehicle_tour vt on vt.id = vts.tour_id and vt.deleted = false"
                    + " where vts.deleted = false and vts.shipment_id in (:ids)")
            .setParameter("ids", ids)
            .getResultList()) {
      Object[] row = (Object[]) item;
      UUID shipmentId = toUuid(row[0]);
      UUID tourId = toUuid(row[1]);
      tourOfShipment.put(shipmentId, tourId);
      if (row[2] != null) {
        LocalDate start =
            row[2] instanceof LocalDate ld ? ld : ((java.sql.Date) row[2]).toLocalDate();
        tourStartDates.put(tourId, start);
      }
    }
    List<UUID> standalone = ids.stream().filter(id -> !tourOfShipment.containsKey(id)).toList();
    if (!standalone.isEmpty()) {
      addStandaloneTripFees(standalone, costByKind, items);
    }
    if (!tourOfShipment.isEmpty()) {
      addTourTripFees(
          ids,
          Set.copyOf(tourOfShipment.values()),
          tourStartDates,
          billedById,
          estimatedById,
          costByKind,
          items);
    }
  }

  private void addStandaloneTripFees(
      List<UUID> ids, Map<UUID, Map<String, BigDecimal>> costByKind, Items items) {
    for (Object item :
        entityManager
            .createNativeQuery(
                "with t as (select s.id, coalesce(min(l.planned_start), s.planned_pickup) as at"
                    + " from shipment s left join shipment_leg l on l.shipment_id = s.id"
                    + " and l.deleted = false where s.id in (:ids) group by s.id, s.planned_pickup),"
                    + " x as (select distinct l.shipment_id, l.driver_id from shipment_leg l"
                    + " where l.shipment_id in (:ids) and l.deleted = false"
                    + " and l.driver_id is not null)"
                    + " select t.id, t.at, p.id as personnel_id, d.full_name from t"
                    + " join x on x.shipment_id = t.id"
                    + " join driver d on d.id = x.driver_id and d.deleted = false"
                    + " join personnel p on p.driver_id = x.driver_id and p.deleted = false"
                    + " where exists (select 1 from salary_definition sd where sd.personnel_id = p.id"
                    + " and sd.deleted = false and sd.pay_model = 'TRIP_FEE')")
            .setParameter("ids", ids)
            .getResultList()) {
      Object[] row = (Object[]) item;
      UUID shipment = toUuid(row[0]);
      LocalDate day = clock.dateOf(toInstant(row[1]));
      List<?> defs =
          entityManager
              .createNativeQuery(
                  "select trip_fee, coalesce(trip_fee_currency, currency) from salary_definition"
                      + " where personnel_id = :p"
                      + " and deleted = false and pay_model = 'TRIP_FEE' and valid_from <= :day"
                      + " and (valid_to is null or valid_to >= :day)"
                      + " order by valid_from desc")
              .setParameter("p", toUuid(row[2]))
              .setParameter("day", day)
              .getResultList();
      if (defs.isEmpty()) {
        continue;
      }
      Object[] def = (Object[]) defs.get(0);
      try {
        BigDecimal tl =
            rates
                .convert(new Money(toDecimal(def[0]), def[1].toString().trim()), day, null)
                .tlAmount();
        add(costByKind, shipment, TRIP_FEE_KIND, tl);
        if (items != null) {
          items.track(
              shipment,
              TRIP_FEE_KIND,
              "DRIVER",
              "Maaş tanımı · " + row[3],
              tl,
              def[1].toString().trim(),
              toDecimal(def[0]),
              day);
        }
      } catch (BusinessException ex) {
        // Kur yok: ücret kâra girmez (kur uyarısı sefer ekranında).
      }
    }
  }

  private void addTourTripFees(
      List<UUID> ownIds,
      Set<UUID> tourIds,
      Map<UUID, LocalDate> tourStartDates,
      Map<UUID, BigDecimal> billedById,
      Map<UUID, BigDecimal> estimatedById,
      Map<UUID, Map<String, BigDecimal>> costByKind,
      Items items) {
    Map<UUID, List<UUID>> membersByTour = new LinkedHashMap<>();
    Set<UUID> allMemberIds = new HashSet<>();
    for (Object item :
        entityManager
            .createNativeQuery(
                "select vts.tour_id, vts.shipment_id from vehicle_tour_shipment vts"
                    + " join shipment s on s.id = vts.shipment_id"
                    + " and s.deleted = false and s.status <> 'CANCELLED'"
                    + " where vts.deleted = false and vts.tour_id in (:tours)"
                    + " order by vts.created_at")
            .setParameter("tours", tourIds)
            .getResultList()) {
      Object[] row = (Object[]) item;
      UUID tourId = toUuid(row[0]);
      UUID shipmentId = toUuid(row[1]);
      membersByTour.computeIfAbsent(tourId, k -> new ArrayList<>()).add(shipmentId);
      allMemberIds.add(shipmentId);
    }
    if (allMemberIds.isEmpty()) {
      return;
    }
    Set<UUID> own = new HashSet<>(ownIds);
    Map<UUID, BigDecimal> revenue =
        revenueWeightMap(ownIds, allMemberIds, billedById, estimatedById);
    for (Object item :
        entityManager
            .createNativeQuery(
                "with ship_date as ("
                    + " select s.id, coalesce(min(l2.planned_start), s.planned_pickup) as at"
                    + " from shipment s"
                    + " left join shipment_leg l2 on l2.shipment_id = s.id and l2.deleted = false"
                    + " where s.id in (:members) group by s.id, s.planned_pickup)"
                    + " select vts.tour_id, min(sd.at), p.id as personnel_id, d.full_name"
                    + " from vehicle_tour_shipment vts"
                    + " join shipment_leg l on l.shipment_id = vts.shipment_id"
                    + " and l.deleted = false and l.driver_id is not null"
                    + " join ship_date sd on sd.id = vts.shipment_id"
                    + " join driver d on d.id = l.driver_id and d.deleted = false"
                    + " join personnel p on p.driver_id = l.driver_id and p.deleted = false"
                    + " where vts.deleted = false and vts.tour_id in (:tours)"
                    + " and vts.shipment_id in (:members)"
                    + " and exists (select 1 from salary_definition sd2"
                    + "             where sd2.personnel_id = p.id and sd2.deleted = false"
                    + "             and sd2.pay_model = 'TRIP_FEE')"
                    + " group by vts.tour_id, p.id, d.full_name")
            .setParameter("tours", tourIds)
            .setParameter("members", allMemberIds)
            .getResultList()) {
      Object[] row = (Object[]) item;
      UUID tourId = toUuid(row[0]);
      List<UUID> members = membersByTour.getOrDefault(tourId, List.of());
      if (members.isEmpty()) {
        continue;
      }
      LocalDate tourDay =
          row[1] != null ? clock.dateOf(toInstant(row[1])) : tourStartDates.get(tourId);
      if (tourDay == null) {
        continue;
      }
      List<?> defs =
          entityManager
              .createNativeQuery(
                  "select trip_fee, coalesce(trip_fee_currency, currency) from salary_definition"
                      + " where personnel_id = :p"
                      + " and deleted = false and pay_model = 'TRIP_FEE' and valid_from <= :day"
                      + " and (valid_to is null or valid_to >= :day)"
                      + " order by valid_from desc")
              .setParameter("p", toUuid(row[2]))
              .setParameter("day", tourDay)
              .getResultList();
      if (defs.isEmpty()) {
        continue;
      }
      Object[] def = (Object[]) defs.get(0);
      BigDecimal original = toDecimal(def[0]);
      String currency = def[1].toString().trim();
      try {
        BigDecimal totalTl = rates.convert(new Money(original, currency), tourDay, null).tlAmount();
        List<BigDecimal> weights = weightsOf(members, revenue);
        List<BigDecimal> parts = split(totalTl, weights);
        for (int i = 0; i < members.size(); i++) {
          UUID member = members.get(i);
          if (!own.contains(member)) {
            continue;
          }
          add(costByKind, member, TRIP_FEE_KIND, parts.get(i));
          if (items != null) {
            String suffix = members.size() > 1 ? shareNote(parts.get(i), totalTl) : "";
            items.track(
                member,
                TRIP_FEE_KIND,
                "DRIVER",
                "Maaş tanımı · " + row[3] + suffix,
                parts.get(i),
                currency,
                proportional(original, parts.get(i), totalTl),
                tourDay);
          }
        }
      } catch (BusinessException ex) {
        // Kur yok: ücret kâra girmez.
      }
    }
  }

  private Map<UUID, BigDecimal> revenueWeightMap(
      Collection<UUID> ownIds,
      Collection<UUID> allNeededIds,
      Map<UUID, BigDecimal> billedById,
      Map<UUID, BigDecimal> estimatedById) {
    Map<UUID, BigDecimal> revenue = new HashMap<>();
    for (UUID id : ownIds) {
      BigDecimal estimated = estimatedById.get(id);
      revenue.put(id, billedById.get(id).add(estimated == null ? BigDecimal.ZERO : estimated));
    }
    Map<UUID, BigDecimal> memo = revenueMemo.get();
    if (memo != null) {
      memo.putAll(revenue);
    }
    Set<UUID> siblings = new HashSet<>(allNeededIds);
    siblings.removeAll(revenue.keySet());
    if (memo != null) {
      for (Iterator<UUID> it = siblings.iterator(); it.hasNext(); ) {
        UUID sibling = it.next();
        BigDecimal known = memo.get(sibling);
        if (known != null) {
          revenue.put(sibling, known);
          it.remove();
        }
      }
    }
    if (!siblings.isEmpty()) {
      Map<UUID, BigDecimal> computed = revenueWeights(siblings);
      revenue.putAll(computed);
      if (memo != null) {
        memo.putAll(computed);
      }
    }
    return revenue;
  }

  private static List<BigDecimal> weightsOf(List<UUID> members, Map<UUID, BigDecimal> revenue) {
    List<BigDecimal> weights =
        members.stream()
            .map(m -> revenue.getOrDefault(m, BigDecimal.ZERO).max(BigDecimal.ZERO))
            .toList();
    if (weights.stream().allMatch(weight -> weight.signum() == 0)) {
      return members.stream().map(m -> BigDecimal.ONE).toList();
    }
    return weights;
  }

  private static Instant toInstant(Object value) {
    if (value instanceof Instant i) {
      return i;
    }
    if (value instanceof java.time.OffsetDateTime o) {
      return o.toInstant();
    }
    return ((java.sql.Timestamp) value).toInstant();
  }

  private static boolean hasPerDiem(Map<UUID, Map<String, BigDecimal>> costByKind, UUID shipment) {
    BigDecimal perDiem = costByKind.getOrDefault(shipment, Map.of()).get(PER_DIEM_KIND);
    return perDiem != null && perDiem.signum() != 0;
  }

  /**
   * Sefer gideri, türe göre: ters kaydı alınmış (silinmiş) araç giderine bağlı ve poliçe/MTV
   * masrafına bağlı satırlar hariç sefer giderleri + kayıtlı masrafın KDV hariç neti + onaylı
   * harcırah. Onaylı harcırahı olan seferde PER_DIEM türlü sefer gideri sayılmaz (çift sayım yok).
   */
  private Map<UUID, Map<String, BigDecimal>> costTotals(
      List<UUID> ids,
      List<TripCost> allCosts,
      List<ShipmentShare> shares,
      Map<UUID, BigDecimal> fuelAllocated,
      Items items) {
    Set<UUID> linked =
        allCosts.stream()
            .map(TripCost::getVehicleExpenseId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
    Set<UUID> live =
        vehicleExpenses.findAllById(linked).stream()
            .map(VehicleExpense::getId)
            .collect(Collectors.toCollection(HashSet::new));
    live.removeAll(policyExpenses(linked));
    Map<UUID, BigDecimal> perDiem = new HashMap<>();
    // Onaylı harcırahın sefer + sürücü carisi: aynı cariye girilmiş harcırah gideri kârdan düşer.
    Set<List<UUID>> perDiemAccounts = new HashSet<>();
    for (Object row : perDiemTl(ids)) {
      Object[] cells = (Object[]) row;
      perDiem.merge(toUuid(cells[0]), toDecimal(cells[1]), BigDecimal::add);
      perDiemAccounts.add(List.of(toUuid(cells[0]), toUuid(cells[2])));
    }
    Map<UUID, Map<String, BigDecimal>> totals = new HashMap<>();
    Set<UUID> countedCosts = new HashSet<>();
    for (TripCost cost : allCosts) {
      boolean counted =
          cost.getVehicleExpenseId() == null || live.contains(cost.getVehicleExpenseId());
      boolean perDiemTwice =
          cost.getKind() == CostKind.PER_DIEM
              && (cost.getAccountId() == null
                  ? perDiem.containsKey(cost.getShipmentId())
                  : perDiemAccounts.contains(List.of(cost.getShipmentId(), cost.getAccountId())));
      if (counted && !perDiemTwice) {
        countedCosts.add(cost.getId());
        add(totals, cost.getShipmentId(), cost.getKind().name(), cost.getTlAmount());
        if (items != null) {
          items.trackSource(
              cost.getShipmentId(),
              new CostItem(
                  cost.getKind().name(),
                  null,
                  cost.getDescription(),
                  cost.getTlAmount(),
                  cost.getMoney() == null ? null : cost.getMoney().currency(),
                  cost.getMoney() == null ? null : cost.getMoney().amount(),
                  cost.getCostDate() != null
                      ? cost.getCostDate()
                      : cost.getCreatedAt() == null ? null : clock.dateOf(cost.getCreatedAt()),
                  cost.getVehicleExpenseId() == null ? "TRIP_COST" : "VEHICLE_EXPENSE",
                  cost.getId()));
        }
      }
    }
    Set<UUID> detailedExpenses = new HashSet<>();
    if (items != null) {
      for (Object row :
          entityManager
              .createNativeQuery(
                  "select e.id, e.shipment_id, e.invoice_date, ei.name, e.description,"
                      + " e.net_amount, e.currency, e.exchange_rate"
                      + " from expense e join expense_item ei on ei.id = e.expense_item_id"
                      + " where e.shipment_id in (:ids) and e.status = 'POSTED'"
                      + " and e.deleted = false and e.net_amount > 0"
                      + " order by e.invoice_date, e.created_at")
              .setParameter("ids", ids)
              .getResultList()) {
        Object[] r = (Object[]) row;
        UUID sid = toUuid(r[1]);
        detailedExpenses.add(sid);
        String label =
            r[4] != null && !r[4].toString().isBlank() ? r[3] + " · " + r[4] : String.valueOf(r[3]);
        BigDecimal net = toDecimal(r[5]);
        BigDecimal tl = round(net.multiply(toDecimal(r[7])));
        LocalDate dt = r[2] instanceof LocalDate ld ? ld : ((java.sql.Date) r[2]).toLocalDate();
        items.trackSource(
            sid,
            new CostItem(
                EXPENSE_KIND,
                null,
                label,
                tl,
                r[6].toString().trim(),
                net,
                dt,
                EXPENSE_KIND,
                toUuid(r[0])));
      }
    }
    for (Object[] row : expenses.netTlByShipment(ids)) {
      UUID sid = toUuid(row[0]);
      add(totals, sid, EXPENSE_KIND, toDecimal(row[1]));
      if (items != null && !detailedExpenses.contains(sid)) {
        items.track(sid, EXPENSE_KIND, null, null, toDecimal(row[1]), null, null, null);
      }
    }
    perDiem.forEach((shipment, amount) -> add(totals, shipment, PER_DIEM_KIND, amount));
    fuelAllocated.forEach((shipment, amount) -> add(totals, shipment, FUEL_ALLOCATED_KIND, amount));
    if (items != null) {
      Set<UUID> detailedPerDiems = new HashSet<>();
      for (Object row :
          entityManager
              .createNativeQuery(
                  "select p.id, p.shipment_id, p.approval_date, d.full_name, p.days,"
                      + " p.amount, p.currency, t.tl_amount"
                      + " from per_diem p join driver d on d.id = p.driver_id"
                      + " join account_transaction t on t.source_type = 'PER_DIEM'"
                      + " and t.source_id = p.id and t.deleted = false"
                      + " where p.shipment_id in (:ids) and p.status <> 'REVERSED'"
                      + " and p.deleted = false order by p.approval_date")
              .setParameter("ids", ids)
              .getResultList()) {
        Object[] r = (Object[]) row;
        UUID sid = toUuid(r[1]);
        detailedPerDiems.add(sid);
        LocalDate dt = r[2] instanceof LocalDate ld ? ld : ((java.sql.Date) r[2]).toLocalDate();
        String label = r[3] + (r[4] != null ? " (" + r[4] + " gün)" : "");
        items.trackSource(
            sid,
            new CostItem(
                PER_DIEM_KIND,
                null,
                label,
                toDecimal(r[7]),
                r[6].toString().trim(),
                toDecimal(r[5]),
                dt,
                PER_DIEM_KIND,
                toUuid(r[0])));
      }
      perDiem.forEach(
          (shipment, amount) -> {
            if (!detailedPerDiems.contains(shipment)) {
              items.track(shipment, PER_DIEM_KIND, null, null, amount, null, null, null);
            }
          });
      fuelAllocated.forEach(
          (shipment, amount) ->
              items.track(
                  shipment,
                  FUEL_ALLOCATED_KIND,
                  null,
                  "Depo km oranlı yakıt payı",
                  amount,
                  null,
                  null,
                  null));
    }
    // Sürücü/taşeron payı: yalnız sayılan giderin (ya da sayılan kayıtlı masrafın) payı düşülür.
    for (ShipmentShare share : shares) {
      boolean recovery = share.party() == Party.DRIVER || share.party() == Party.SUBCONTRACTOR;
      boolean counted = share.tripCostId() == null || countedCosts.contains(share.tripCostId());
      if (recovery && counted && share.netTl() != null) {
        add(totals, share.shipmentId(), RECOVERED_KIND, share.netTl().negate());
        if (items != null) {
          items.track(
              share.shipmentId(),
              RECOVERED_KIND,
              null,
              share.party() == Party.DRIVER ? "Şoför payı geri alımı" : "Taşeron payı geri alımı",
              share.netTl().negate(),
              null,
              null,
              null);
        }
      }
    }
    return totals;
  }

  /**
   * Km oranlı yakıt payı, sefer başına (firma ayarı kapalıysa boş). Dönem: partideki en erken
   * planlanan yükleme/etap başlangıcından bir gün öncesi ile bugün; o aralıkta kapanan depolar.
   * Depo payı dönmeyen tur seferlerinde, çekicinin tur tarihlerindeki sefere bağlanmamış havuz
   * yakıtları tur seferlerine gelir ağırlığıyla paylaştırılır.
   */
  private Map<UUID, BigDecimal> fuelAllocated(
      List<Shipment> list,
      Map<UUID, List<ShipmentLeg>> legsByShipment,
      Map<UUID, BigDecimal> billedById,
      Map<UUID, BigDecimal> estimatedById) {
    Set<UUID> vehicles = new HashSet<>();
    LocalDate from = null;
    for (Shipment shipment : list) {
      for (ShipmentLeg leg : legsByShipment.getOrDefault(shipment.getId(), List.of())) {
        if (leg.getVehicleId() != null) {
          vehicles.add(leg.getVehicleId());
          from = earliest(from, leg.getPlannedStart());
          from = earliest(from, shipment.getPlannedPickup());
        }
      }
    }
    if (!fuelAllocationEnabled()) {
      return Map.of();
    }
    Map<UUID, BigDecimal> result = new HashMap<>();
    if (!vehicles.isEmpty() && from != null) {
      Map<UUID, BigDecimal> byLeg = fuel.tripFuelTl(vehicles, from.minusDays(1), clock.today());
      legsByShipment.forEach(
          (shipment, own) -> {
            for (ShipmentLeg leg : own) {
              BigDecimal amount = byLeg.get(leg.getId());
              if (amount != null) {
                result.merge(shipment, amount, BigDecimal::add);
              }
            }
          });
    }
    addTourFuelFallback(list, result, billedById, estimatedById);
    return result;
  }

  private void addTourFuelFallback(
      List<Shipment> list,
      Map<UUID, BigDecimal> allocated,
      Map<UUID, BigDecimal> billedById,
      Map<UUID, BigDecimal> estimatedById) {
    List<UUID> ownIds =
        list.stream()
            .filter(s -> s.getStatus() != ShipmentStatus.CANCELLED)
            .map(Shipment::getId)
            .toList();
    if (ownIds.isEmpty()) {
      return;
    }
    Set<UUID> tourIds = new LinkedHashSet<>();
    for (Object id :
        entityManager
            .createNativeQuery(
                "select distinct vts.tour_id from vehicle_tour_shipment vts"
                    + " join vehicle_tour vt on vt.id = vts.tour_id and vt.deleted = false"
                    + " where vts.deleted = false and vts.shipment_id in (:ids)")
            .setParameter("ids", ownIds)
            .getResultList()) {
      tourIds.add(toUuid(id));
    }
    if (tourIds.isEmpty()) {
      return;
    }
    Map<UUID, List<UUID>> membersByTour = new LinkedHashMap<>();
    Set<UUID> allMemberIds = new HashSet<>();
    for (Object rowObj :
        entityManager
            .createNativeQuery(
                "select vts.tour_id, vts.shipment_id from vehicle_tour_shipment vts"
                    + " join shipment s on s.id = vts.shipment_id"
                    + " and s.deleted = false and s.status <> 'CANCELLED'"
                    + " where vts.deleted = false and vts.tour_id in (:tours)"
                    + " order by vts.created_at")
            .setParameter("tours", tourIds)
            .getResultList()) {
      Object[] r = (Object[]) rowObj;
      UUID tid = toUuid(r[0]);
      UUID sid = toUuid(r[1]);
      membersByTour.computeIfAbsent(tid, k -> new ArrayList<>()).add(sid);
      allMemberIds.add(sid);
    }
    Set<UUID> candidateTours = new LinkedHashSet<>();
    for (UUID tid : tourIds) {
      List<UUID> members = membersByTour.getOrDefault(tid, List.of());
      if (!members.isEmpty() && members.stream().noneMatch(allocated::containsKey)) {
        candidateTours.add(tid);
      }
    }
    if (candidateTours.isEmpty()) {
      return;
    }
    Map<UUID, BigDecimal> poolTlByTour = new HashMap<>();
    for (Object rowObj :
        entityManager
            .createNativeQuery(
                "select vt.id, ve.tl_amount, ve.net_amount, ve.amount"
                    + " from vehicle_tour vt"
                    + " join vehicle_expense ve on ve.vehicle_id = vt.tractor_id"
                    + " where vt.id in (:tours) and vt.deleted = false"
                    + " and ve.deleted = false and ve.kind = 'FUEL'"
                    + " and ve.expense_date between vt.start_date and vt.end_date"
                    + " and not exists (select 1 from trip_cost tc"
                    + "                 where tc.vehicle_expense_id = ve.id and tc.deleted = false)")
            .setParameter("tours", candidateTours)
            .getResultList()) {
      Object[] r = (Object[]) rowObj;
      UUID tid = toUuid(r[0]);
      BigDecimal tl = toDecimal(r[1]);
      BigDecimal net = r[2] == null ? null : toDecimal(r[2]);
      BigDecimal amt = toDecimal(r[3]);
      BigDecimal eff =
          net == null || amt.signum() == 0
              ? tl
              : tl.multiply(net).divide(amt, SCALE, RoundingMode.HALF_UP);
      if (eff.signum() > 0) {
        poolTlByTour.merge(tid, eff, BigDecimal::add);
      }
    }
    if (poolTlByTour.isEmpty()) {
      return;
    }
    Set<UUID> own = new HashSet<>(ownIds);
    Map<UUID, BigDecimal> revenue =
        revenueWeightMap(ownIds, allMemberIds, billedById, estimatedById);
    for (Map.Entry<UUID, BigDecimal> entry : poolTlByTour.entrySet()) {
      List<UUID> members = membersByTour.getOrDefault(entry.getKey(), List.of());
      List<BigDecimal> parts = split(entry.getValue(), weightsOf(members, revenue));
      for (int i = 0; i < members.size(); i++) {
        UUID member = members.get(i);
        if (own.contains(member) && parts.get(i).signum() != 0) {
          allocated.merge(member, parts.get(i), BigDecimal::add);
        }
      }
    }
  }

  private LocalDate earliest(LocalDate current, Instant instant) {
    if (instant == null) {
      return current;
    }
    LocalDate date = clock.dateOf(instant);
    return current == null || date.isBefore(current) ? date : current;
  }

  private boolean fuelAllocationEnabled() {
    return fleetSettings
        .findById(FleetSettings.SINGLETON_ID)
        .map(FleetSettings::isFuelAllocationToTrips)
        .orElse(true);
  }

  private static void add(
      Map<UUID, Map<String, BigDecimal>> totals, UUID shipment, String kind, BigDecimal amount) {
    totals
        .computeIfAbsent(shipment, key -> new LinkedHashMap<>())
        .merge(kind, amount, BigDecimal::add);
  }

  /**
   * Türe göre ham tutarları 2 haneye yuvarlar; sıfır tutarlı türler atlanır, yuvarlama farkı en
   * büyük paya yazılır; paylar toplamı {@code total}'a eşittir (P9-B3). Sıra ham sıradır.
   */
  static List<CostKindShare> breakdown(Map<String, BigDecimal> raw, BigDecimal total) {
    List<String> kinds = new ArrayList<>();
    List<BigDecimal> amounts = new ArrayList<>();
    raw.forEach(
        (kind, amount) -> {
          if (amount.signum() != 0) {
            kinds.add(kind);
            amounts.add(round(amount));
          }
        });
    if (kinds.isEmpty()) {
      return List.of();
    }
    BigDecimal diff = total.subtract(amounts.stream().reduce(BigDecimal.ZERO, BigDecimal::add));
    if (diff.signum() != 0) {
      int largest = 0;
      for (int i = 1; i < amounts.size(); i++) {
        if (amounts.get(i).abs().compareTo(amounts.get(largest).abs()) > 0) {
          largest = i;
        }
      }
      amounts.set(largest, amounts.get(largest).add(diff));
    }
    List<CostKindShare> shares = new ArrayList<>();
    for (int i = 0; i < kinds.size(); i++) {
      shares.add(new CostKindShare(kinds.get(i), amounts.get(i)));
    }
    return shares;
  }

  private static String shareNote(BigDecimal part, BigDecimal total) {
    if (part == null || total == null || total.signum() <= 0) {
      return "";
    }
    BigDecimal pct = part.multiply(new BigDecimal("100")).divide(total, 1, RoundingMode.HALF_UP);
    return " (Tur payı %" + pct.stripTrailingZeros().toPlainString() + ")";
  }

  /** Onaylı sefer harcırahının TL karşılığı (cari hareketinin TL tutarı), sefer başına. */
  private List<?> perDiemTl(List<UUID> ids) {
    return entityManager
        .createNativeQuery(
            "select p.shipment_id, sum(t.tl_amount), p.account_id from per_diem p"
                + " join account_transaction t on t.source_type = 'PER_DIEM'"
                + " and t.source_id = p.id and t.deleted = false"
                + " where p.shipment_id in (:ids) and p.status <> 'REVERSED' and p.deleted = false"
                + " group by p.shipment_id, p.account_id")
        .setParameter("ids", ids)
        .getResultList();
  }

  /** Poliçe/MTV kaydının ürettiği araç masrafları (P7-B6: kârlılığa aylık dağıtımla girer). */
  private Set<UUID> policyExpenses(Set<UUID> vehicleExpenseIds) {
    if (vehicleExpenseIds.isEmpty()) {
      return Set.of();
    }
    Set<UUID> result = new HashSet<>();
    for (Object id :
        entityManager
            .createNativeQuery(
                "select vehicle_expense_id from vehicle_policy where vehicle_expense_id in (:ids)")
            .setParameter("ids", vehicleExpenseIds)
            .getResultList()) {
      result.add(toUuid(id));
    }
    return result;
  }

  /**
   * Toplu faturalardaki geçerli kalemlerin sefer başına TL neti; navlun kalemi olan seferler {@code
   * invoiced} kümesine eklenir.
   */
  private Map<UUID, BigDecimal> bulkRevenue(
      List<UUID> ids, List<TripCost> allCosts, Set<UUID> invoiced) {
    Map<UUID, BigDecimal> result = new HashMap<>();
    for (FreightInvoiceLine line : lines.findByShipmentIdIn(ids)) {
      invoiced.add(line.getShipmentId());
      if (line.getNetTl() != null) {
        result.merge(line.getShipmentId(), line.getNetTl(), BigDecimal::add);
      }
    }
    for (FreightInvoiceLine line : lines.findByChargeShipmentIdIn(ids)) {
      // Tek seferli faturanın ek kalemi boştur (başlık net TL'sinde); toplu faturada doludur.
      if (line.getNetTl() != null) {
        result.merge(line.getChargeShipmentId(), line.getNetTl(), BigDecimal::add);
      }
    }
    Map<UUID, UUID> costShipment =
        allCosts.stream()
            .collect(Collectors.toMap(TripCost::getId, TripCost::getShipmentId, (a, b) -> a));
    if (!costShipment.isEmpty()) {
      for (FreightInvoiceLine line : lines.findByTripCostIdIn(costShipment.keySet())) {
        if (line.getNetTl() != null) {
          result.merge(costShipment.get(line.getTripCostId()), line.getNetTl(), BigDecimal::add);
        }
      }
    }
    return result;
  }

  /** Fatura kesilmeden gelir tahminidir (navlun + ek alacaklar); kur bulunamazsa boş döner. */
  private BigDecimal estimateRevenue(
      Shipment shipment, BigDecimal extras, Map<String, Optional<BigDecimal>> rateCache) {
    Money money = new Money(shipment.getNet().amount().add(extras), shipment.getCurrency());
    LocalDate day = clock.dateOf(shipment.getPlannedPickup());
    // Aynı gün ve para birimi için kur bir kez çözülür (kursuz günde istisna tekrarlanmaz).
    Optional<BigDecimal> rate =
        rateCache.computeIfAbsent(
            money.currency() + "|" + day,
            key -> {
              try {
                return Optional.of(
                    rates.convert(new Money(BigDecimal.ONE, money.currency()), day, null).rate());
              } catch (BusinessException ex) {
                return Optional.empty();
              }
            });
    return rate.map(r -> rates.convert(money, day, r).tlAmount()).orElse(null);
  }

  static List<LegShare> legShares(
      List<ShipmentLeg> legs, BigDecimal billed, BigDecimal estimated, BigDecimal cost) {
    if (legs.isEmpty()) {
      return List.of(new LegShare(null, null, null, null, null, billed, estimated, cost));
    }
    List<BigDecimal> weights = weights(legs);
    List<BigDecimal> billedShares = split(billed, weights);
    List<BigDecimal> estimatedShares = split(estimated, weights);
    List<BigDecimal> costShares = split(cost, weights);
    List<LegShare> shares = new ArrayList<>();
    for (int i = 0; i < legs.size(); i++) {
      ShipmentLeg leg = legs.get(i);
      shares.add(
          new LegShare(
              leg.getId(),
              leg.getVehicleId(),
              leg.getTrailerId(),
              leg.getDriverId(),
              leg.getCarrierAccountId(),
              billedShares.get(i),
              estimatedShares.get(i),
              costShares.get(i)));
    }
    return shares;
  }

  /** Etap ağırlıkları: hepsinin km'si varsa km, yoksa eşit. */
  static List<BigDecimal> weights(List<ShipmentLeg> legs) {
    List<BigDecimal> kms = legs.stream().map(ProfitBasis::km).toList();
    if (kms.stream().allMatch(Objects::nonNull)) {
      return kms;
    }
    return legs.stream().map(leg -> BigDecimal.ONE).toList();
  }

  /** Etabın km'si: gerçek km, yoksa sayaç farkı; ikisi de yoksa ya da sıfırsa boş. */
  static BigDecimal km(ShipmentLeg leg) {
    if (leg.getActualKm() != null && leg.getActualKm().signum() > 0) {
      return leg.getActualKm();
    }
    if (leg.getStartOdometer() != null && leg.getEndOdometer() != null) {
      BigDecimal diff = leg.getEndOdometer().subtract(leg.getStartOdometer());
      return diff.signum() > 0 ? diff : null;
    }
    return null;
  }

  /**
   * Tutarı ağırlık oranında böler (2 hane); yuvarlama farkı son paya yazılır, paylar toplamı tutara
   * eşittir. Tutar boşsa paylar boş.
   */
  static List<BigDecimal> split(BigDecimal amount, List<BigDecimal> weights) {
    List<BigDecimal> shares = new ArrayList<>();
    if (amount == null) {
      weights.forEach(weight -> shares.add(null));
      return shares;
    }
    BigDecimal total = weights.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal allocated = BigDecimal.ZERO;
    for (int i = 0; i < weights.size(); i++) {
      BigDecimal share =
          i == weights.size() - 1
              ? amount.subtract(allocated)
              : amount.multiply(weights.get(i)).divide(total, SCALE, RoundingMode.HALF_UP);
      shares.add(share);
      allocated = allocated.add(share);
    }
    return shares;
  }

  /** Özgün tutarın paya düşen kısmı ({@code part / whole}); bilinmiyorsa boş. */
  private static BigDecimal proportional(BigDecimal original, BigDecimal part, BigDecimal whole) {
    if (original == null || whole == null || whole.signum() == 0) {
      return null;
    }
    return original.multiply(part).divide(whole, 6, RoundingMode.HALF_UP);
  }

  private static BigDecimal round(BigDecimal value) {
    return value.setScale(SCALE, RoundingMode.HALF_UP);
  }

  private static UUID toUuid(Object value) {
    return value instanceof UUID uuid ? uuid : UUID.fromString(value.toString());
  }

  private static BigDecimal toDecimal(Object value) {
    return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
  }
}
