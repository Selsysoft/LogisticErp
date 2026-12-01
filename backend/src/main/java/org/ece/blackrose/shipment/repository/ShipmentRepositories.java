package org.ece.blackrose.shipment.repository;

import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.shipment.domain.FreightInvoice;
import org.ece.blackrose.shipment.domain.FreightInvoiceLine;
import org.ece.blackrose.shipment.domain.LocationPoint;
import org.ece.blackrose.shipment.domain.ProofOfDelivery;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentCargo;
import org.ece.blackrose.shipment.domain.ShipmentChangeLog;
import org.ece.blackrose.shipment.domain.ShipmentDocument;
import org.ece.blackrose.shipment.domain.ShipmentDocumentType;
import org.ece.blackrose.shipment.domain.ShipmentEvent;
import org.ece.blackrose.shipment.domain.ShipmentFileInfo;
import org.ece.blackrose.shipment.domain.ShipmentLeg;
import org.ece.blackrose.shipment.domain.ShipmentStop;
import org.ece.blackrose.shipment.domain.ShipmentTrackingLink;
import org.ece.blackrose.shipment.domain.ShipmentTypes.DocumentStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.DocumentType;
import org.ece.blackrose.shipment.domain.ShipmentTypes.InvoiceKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.InvoiceStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.domain.TripCost;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public final class ShipmentRepositories {

  private ShipmentRepositories() {}

  private static final String ACTIVE =
      "(org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus.QUOTED,"
          + " org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus.PLANNED,"
          + " org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus.LOADED,"
          + " org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus.IN_TRANSIT)";

  public interface ShipmentRepository extends JpaRepository<Shipment, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Shipment s where s.id = :id")
    Optional<Shipment> findForUpdate(@Param("id") UUID id);

    /** Teklif satırlarından biri daha önce sefere dönüştürüldü mü (DA-1 1.5). */
    boolean existsByQuoteLineIdInAndQuoteIdIsNotNull(Collection<UUID> quoteLineIds);

    @Query(
        """
        select s from Shipment s
        where (:status is null or s.status = :status)
          and (:search = '' or lower(s.number) like concat('%', :search, '%')
               or lower(s.origin) like concat('%', :search, '%')
               or lower(s.destination) like concat('%', :search, '%'))
          and (:allBranches = true or s.branchId in :branchIds)
          and (:vehicleId is null or exists (select 1 from ShipmentLeg l
               where l.shipmentId = s.id
                 and (l.vehicleId = :vehicleId or l.trailerId = :vehicleId)))
          and (:driverId is null or exists (select 1 from ShipmentLeg d
               where d.shipmentId = s.id and d.driverId = :driverId))
        """)
    Page<Shipment> search(
        @Param("status") ShipmentStatus status,
        @Param("search") String search,
        @Param("allBranches") boolean allBranches,
        @Param("branchIds") Collection<UUID> branchIds,
        @Param("vehicleId") UUID vehicleId,
        @Param("driverId") UUID driverId,
        Pageable pageable);

    default Page<Shipment> search(
        ShipmentStatus status, String search, BranchFilter filter, Pageable pageable) {
      return search(status, search, filter, null, null, pageable);
    }

    /** DA-2 2.7: araç (çekici ya da dorse) ve sürücü süzgeci; null = süzgeç yok. */
    default Page<Shipment> search(
        ShipmentStatus status,
        String search,
        BranchFilter filter,
        UUID vehicleId,
        UUID driverId,
        Pageable pageable) {
      return search(
          status, search, filter.allBranches(), filter.branchIds(), vehicleId, driverId, pageable);
    }

    List<Shipment> findByPlannedPickupBetweenOrderByPlannedPickup(Instant from, Instant to);

    long countByStatus(ShipmentStatus status);

    long countByStatusAndBranchIdIn(ShipmentStatus status, Collection<UUID> branchIds);

    /** Sürücünün etabına atandığı etkin seferler ve yakın zamanda teslim edilenler. */
    @Query(
        """
        select s from Shipment s
        where exists (
            select 1 from ShipmentLeg l where l.shipmentId = s.id and l.driverId = :driver)
          and (s.status in :active or (s.status = :delivered and s.updatedAt >= :since))
        order by s.plannedPickup
        """)
    List<Shipment> visibleToDriver(
        @Param("driver") UUID driver,
        @Param("active") Collection<ShipmentStatus> active,
        @Param("delivered") ShipmentStatus delivered,
        @Param("since") Instant since);

    @Query(value = "select nextval('shipment_number_seq')", nativeQuery = true)
    long nextNumber();

    @Query(value = "select nextval('cmr_number_seq')", nativeQuery = true)
    long nextCmrNumber();

    @Query(value = "select nextval('waybill_number_seq')", nativeQuery = true)
    long nextWaybillNumber();
  }

  public interface ShipmentCargoRepository extends JpaRepository<ShipmentCargo, UUID> {

    List<ShipmentCargo> findByShipmentIdOrderByCreatedAt(UUID shipmentId);

    List<ShipmentCargo> findByShipmentIdIn(Collection<UUID> shipmentIds);
  }

  public interface ShipmentStopRepository extends JpaRepository<ShipmentStop, UUID> {

    List<ShipmentStop> findByShipmentIdOrderBySequenceNo(UUID shipmentId);

    /** Seferlerin durakları (P9-B2 ek alacak toplamları). */
    List<ShipmentStop> findByShipmentIdInOrderBySequenceNo(Collection<UUID> shipmentIds);

    boolean existsByShipmentId(UUID shipmentId);
  }

  public interface LocationPointRepository extends JpaRepository<LocationPoint, UUID> {}

  public interface ShipmentLegRepository extends JpaRepository<ShipmentLeg, UUID> {

    List<ShipmentLeg> findByShipmentIdOrderBySequenceNo(UUID shipmentId);

    List<ShipmentLeg> findByShipmentIdIn(Collection<UUID> shipmentIds);

    boolean existsByShipmentIdAndDriverId(UUID shipmentId, UUID driverId);

    /** Aynı anda başka etapta kullanılan kaynağı bulur. Teslim edilen sefer kaynağı bırakır. */
    @Query(
        "select l from ShipmentLeg l, Shipment s where s.id = l.shipmentId and s.status in "
            + ACTIVE
            + " and l.id <> :legId and l.plannedStart < :end and l.plannedEnd > :start"
            + " and (l.vehicleId in :resources or l.trailerId in :resources"
            + " or l.driverId in :resources)")
    List<ShipmentLeg> conflicting(
        @Param("legId") UUID legId,
        @Param("resources") Collection<UUID> resources,
        @Param("start") Instant start,
        @Param("end") Instant end);

    /** Verilen anda aracın bulunduğu, gideri hâlâ yazılabilen sefer etabı. */
    @Query(
        """
        select l from ShipmentLeg l, Shipment s
        where s.id = l.shipmentId
          and s.status not in (
            org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus.CANCELLED,
            org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus.CLOSED)
          and (l.vehicleId = :vehicleId or l.trailerId = :vehicleId)
          and l.plannedStart <= :at and l.plannedEnd >= :at
        """)
    List<ShipmentLeg> billableAt(@Param("vehicleId") UUID vehicleId, @Param("at") Instant at);

    @Query(
        "select l from ShipmentLeg l, Shipment s where s.id = l.shipmentId and s.status in "
            + ACTIVE
            + " and l.plannedStart < :end and l.plannedEnd > :start")
    List<ShipmentLeg> activeBetween(@Param("start") Instant start, @Param("end") Instant end);

    /** Araç etabı yüklü ya da yolda olan seferlerde (P6-B10 operasyon durumu). */
    @Query(
        """
        select l from ShipmentLeg l, Shipment s
        where s.id = l.shipmentId
          and s.status in (
            org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus.LOADED,
            org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus.IN_TRANSIT)
          and l.vehicleId in :vehicleIds
        """)
    List<ShipmentLeg> onRoadLegs(@Param("vehicleIds") Collection<UUID> vehicleIds);

    /**
     * Araç başına son teslim: [araç, etap varışı, teslim zamanı]. Aynı zamanda iki kayıt dönebilir;
     * çağıran ilkini alır.
     */
    @Query(
        """
        select l.vehicleId, l.destination, e.createdAt
        from ShipmentLeg l, Shipment s, ShipmentEvent e
        where s.id = l.shipmentId
          and e.shipmentId = s.id
          and e.toStatus = org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus.DELIVERED
          and s.status in (
            org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus.DELIVERED,
            org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus.INVOICED,
            org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus.CLOSED)
          and l.vehicleId in :vehicleIds
          and e.createdAt = (
            select max(e2.createdAt) from ShipmentEvent e2
            where e2.toStatus =
                org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus.DELIVERED
              and e2.shipmentId in (
                select l2.shipmentId from ShipmentLeg l2 where l2.vehicleId = l.vehicleId))
        """)
    List<Object[]> lastDeliveries(@Param("vehicleIds") Collection<UUID> vehicleIds);
  }

  /** Sefer değişiklik günlüğü (DA-1 1.1). */
  public interface ShipmentChangeLogRepository extends JpaRepository<ShipmentChangeLog, UUID> {

    List<ShipmentChangeLog> findByShipmentIdOrderByCreatedAtAscIdAsc(UUID shipmentId);
  }

  public interface ShipmentEventRepository extends JpaRepository<ShipmentEvent, UUID> {

    List<ShipmentEvent> findByShipmentIdOrderByCreatedAt(UUID shipmentId);
  }

  public interface ShipmentTrackingLinkRepository
      extends JpaRepository<ShipmentTrackingLink, UUID> {

    Optional<ShipmentTrackingLink> findByTokenHash(String tokenHash);

    List<ShipmentTrackingLink> findByShipmentIdAndRevokedAtIsNull(UUID shipmentId);

    /** Görüntüleme sayacı; herkese açık istekte varlık güncellenmez, yarış da olmaz. */
    @Modifying
    @Query(
        "update ShipmentTrackingLink l set l.viewCount = l.viewCount + 1, l.lastViewedAt = :now"
            + " where l.id = :id")
    void markViewed(@Param("id") UUID id, @Param("now") Instant now);
  }

  public interface ShipmentDocumentTypeRepository
      extends JpaRepository<ShipmentDocumentType, UUID> {

    List<ShipmentDocumentType> findAllByOrderByNameAsc();

    List<ShipmentDocumentType> findByActiveTrueOrderByNameAsc();

    boolean existsByCode(String code);

    boolean existsByNameIgnoreCase(String name);
  }

  public interface ShipmentFileInfoRepository extends JpaRepository<ShipmentFileInfo, UUID> {

    List<ShipmentFileInfo> findByFileIdIn(Collection<UUID> fileIds);
  }

  public interface ProofOfDeliveryRepository extends JpaRepository<ProofOfDelivery, UUID> {

    Optional<ProofOfDelivery> findByShipmentId(UUID shipmentId);

    /** Liste satırlarının sonraki adım hesabı için toplu okuma. */
    List<ProofOfDelivery> findByShipmentIdIn(Collection<UUID> shipmentIds);
  }

  public interface ShipmentDocumentRepository extends JpaRepository<ShipmentDocument, UUID> {

    List<ShipmentDocument> findByShipmentIdOrderByType(UUID shipmentId);

    Optional<ShipmentDocument> findByShipmentIdAndType(UUID shipmentId, DocumentType type);

    List<ShipmentDocument> findByTypeAndStatus(DocumentType type, DocumentStatus status);
  }

  public interface FreightInvoiceRepository extends JpaRepository<FreightInvoice, UUID> {

    Optional<FreightInvoice> findByShipmentIdAndStatus(UUID shipmentId, InvoiceStatus status);

    /** Seferin tüm faturaları (iptal edilenler dahil), yeniden eskiye (P4b-B1). */
    List<FreightInvoice> findByShipmentIdOrderByCreatedAtDesc(UUID shipmentId);

    List<FreightInvoice> findByStatus(InvoiceStatus status);

    List<FreightInvoice> findByShipmentIdInAndStatus(
        Collection<UUID> shipmentIds, InvoiceStatus status);

    /** Şirketin bu numaralı faturası (P6-B1: elle girilen numaranın tekrarı / çift gönderim). */
    Optional<FreightInvoice> findByCompanyIdAndNumber(UUID companyId, String number);

    /**
     * Seferin kalem olarak yer aldığı toplu faturalar (iptal edilenler dahil; iptalde kalem silinse
     * de bağ kalır), yeniden eskiye (P6-B1).
     */
    @Query(
        value =
            """
            select fi.* from freight_invoice fi
            where fi.deleted = false and fi.kind = 'BULK'
              and exists (select 1 from freight_invoice_line l
                          where l.invoice_id = fi.id and l.shipment_id = :shipmentId)
            order by fi.created_at desc
            """,
        nativeQuery = true)
    List<FreightInvoice> findBulkOfShipment(@Param("shipmentId") UUID shipmentId);

    /**
     * Seferin giderinin yansıtma kalemi olarak yer aldığı toplu faturalar (seferin kendisi kalem
     * olmasa da; yalnız yansıtma kalemli fatura bu seferden bulunur ve iptal edilir).
     */
    @Query(
        value =
            """
            select fi.* from freight_invoice fi
            where fi.deleted = false and fi.kind = 'BULK'
              and exists (select 1 from freight_invoice_line l
                          join trip_cost c on c.id = l.trip_cost_id
                          where l.invoice_id = fi.id and c.shipment_id = :shipmentId)
            order by fi.created_at desc
            """,
        nativeQuery = true)
    List<FreightInvoice> findBulkRebillingShipment(@Param("shipmentId") UUID shipmentId);

    /**
     * Fatura listesi (P6 inceleme 8): tür, şirket, müşteri, durum ve fatura tarihi süzgeçli; iş
     * yeri kapsamı {@code allBranches}/{@code branchIds} ile. Yeniden eskiye.
     */
    @Query(
        """
        select f from FreightInvoice f
        where f.deleted = false
          and (:kind is null or f.kind = :kind)
          and (:companyId is null or f.companyId = :companyId)
          and (:accountId is null or f.accountId = :accountId)
          and (:status is null or f.status = :status)
          and f.invoiceDate >= :from and f.invoiceDate <= :to
          and (:allBranches = true or f.branchId in :branchIds)
        order by f.invoiceDate desc, f.createdAt desc
        """)
    Page<FreightInvoice> search(
        @Param("kind") InvoiceKind kind,
        @Param("companyId") UUID companyId,
        @Param("accountId") UUID accountId,
        @Param("status") InvoiceStatus status,
        @Param("from") LocalDate from,
        @Param("to") LocalDate to,
        @Param("allBranches") boolean allBranches,
        @Param("branchIds") Collection<UUID> branchIds,
        Pageable pageable);
  }

  /** Navlun faturası kalemleri (P4-B2b); silinmiş kalem görünmez. */
  public interface FreightInvoiceLineRepository extends JpaRepository<FreightInvoiceLine, UUID> {

    List<FreightInvoiceLine> findByInvoiceIdOrderByCreatedAt(UUID invoiceId);

    List<FreightInvoiceLine> findByTripCostIdIn(Collection<UUID> tripCostIds);

    /** Seferlerin geçerli toplu fatura navlun kalemleri (P6-B1). */
    List<FreightInvoiceLine> findByShipmentIdIn(Collection<UUID> shipmentIds);

    /** Seferlerin geçerli ek alacak kalemleri: bekleme ve durak masrafı (P9-B2). */
    List<FreightInvoiceLine> findByChargeShipmentIdIn(Collection<UUID> shipmentIds);

    boolean existsByTripCostId(UUID tripCostId);

    /**
     * Faturanın silinmiş (iptalde serbest bırakılmış) kalemleri dahil tümü; iptal edilmiş faturanın
     * belgesi kesildiği haliyle basılır. Yerel sorgu silme süzgecini uygulamaz.
     */
    @Query(
        value =
            "select * from freight_invoice_line where invoice_id = :invoiceId order by created_at",
        nativeQuery = true)
    List<FreightInvoiceLine> findAllOfInvoiceIncludingReleased(@Param("invoiceId") UUID invoiceId);

    /** Sefere bağlı araç masrafı geçerli bir fatura kaleminde mi (1.40). */
    @Query(
        "select count(l) > 0 from FreightInvoiceLine l, TripCost c"
            + " where c.id = l.tripCostId and c.vehicleExpenseId = :expenseId")
    boolean existsForVehicleExpense(@Param("expenseId") UUID expenseId);
  }

  public interface TripCostRepository extends JpaRepository<TripCost, UUID> {

    List<TripCost> findByShipmentIdOrderByCreatedAt(UUID shipmentId);

    List<TripCost> findByShipmentIdIn(Collection<UUID> shipmentIds);

    /** Cariye bağlı, henüz yazılmamış gider var mı (yoldaki iptal koruması). */
    boolean existsByShipmentIdAndStatusAndAccountIdIsNotNull(
        UUID shipmentId, org.ece.blackrose.shipment.domain.ShipmentTypes.TripCostStatus status);

    Optional<TripCost> findByVehicleExpenseId(UUID vehicleExpenseId);

    List<TripCost> findByVehicleExpenseIdIn(Collection<UUID> vehicleExpenseIds);

    Optional<TripCost> findByLegIdAndKind(
        UUID legId, org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind kind);

    /** Etabın verilen türdeki (silinmemiş) giderleri; dolu kiracıda birden çok olabilir (V39). */
    List<TripCost> findByLegIdAndKindOrderByCreatedAt(
        UUID legId, org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind kind);

    /** Silinmiş/ters çevrilmiş dahil (idempotent ters kayıt için). */
    @Query(value = "select * from trip_cost where id = :id", nativeQuery = true)
    Optional<TripCost> findAnyById(@Param("id") UUID id);

    /** Satırı kilitler; silinmiş/ters çevrilmiş dahil. */
    @Query(value = "select * from trip_cost where id = :id for update", nativeQuery = true)
    Optional<TripCost> lockById(@Param("id") UUID id);

    /** Seferde verilen türde ve durumda silinmemiş gider var mı (sefer iptali, Rev 1 F2). */
    boolean existsByShipmentIdAndKindAndStatus(
        UUID shipmentId,
        org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind kind,
        org.ece.blackrose.shipment.domain.ShipmentTypes.TripCostStatus status);

    /** Seferde verilen cariye, verilen türde, verilen durumda olmayan (silinmemiş) gider var mı. */
    boolean existsByShipmentIdAndKindAndAccountIdAndStatusNot(
        UUID shipmentId,
        org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind kind,
        UUID accountId,
        org.ece.blackrose.shipment.domain.ShipmentTypes.TripCostStatus status);
  }

  /**
   * Sevk Nakliye Masrafları okuması (12.7 §3.4): taşerona verilen etaplar ve SUBCONTRACTOR
   * giderleri. Etap başına bir satır (dolu kiracıda aynı etapta iki gider varsa iki satır); maliyet
   * yoksa maliyet alanları null. Firma özeti bu satırlardan serviste toplanır.
   */
  public interface SubcontractQueryRepository extends Repository<ShipmentLeg, UUID> {

    @Query(
        value =
            """
            select s.id as "shipmentId", s.number as "shipmentNumber",
                   s.status as "shipmentStatus", ca.name as "customerName",
                   (select min(sc.description) from shipment_cargo sc
                     where sc.shipment_id = s.id and sc.deleted = false) as "cargoDescription",
                   (select x.number from (
                      select fi.number, fi.invoice_date, fi.created_at from freight_invoice fi
                       where fi.shipment_id = s.id
                         and fi.deleted = false and fi.status <> 'CANCELLED'
                      union all
                      select fi.number, fi.invoice_date, fi.created_at
                        from freight_invoice_line fl
                        join freight_invoice fi on fi.id = fl.invoice_id
                       where fl.shipment_id = s.id and fl.deleted = false
                         and fi.deleted = false and fi.status <> 'CANCELLED') x
                     order by x.invoice_date desc, x.created_at desc
                     limit 1) as "freightInvoiceNumber",
                   s.branch_id as "branchId", b.name as "branchName",
                   co.short_name as "companyName", l.planned_start as "plannedStart",
                   l.transport_mode as "transportMode", l.id as "legId",
                   l.sequence_no as "legSequenceNo", l.carrier_account_id as "carrierAccountId",
                   l.carrier_plate as "carrierPlate",
                   l.carrier_trailer_plate as "carrierTrailerPlate",
                   l.carrier_driver_name as "carrierDriverName",
                   a.name as "carrierName", a.code as "carrierCode", a.phone as "carrierPhone",
                   a.city as "carrierCity", a.district as "carrierDistrict",
                   c.id as "costId", c.status as "costStatus", c.amount as "amount",
                   c.currency as "currency", c.vat_amount as "vatAmount",
                   c.withholding_amount as "withholdingAmount",
                   c.deduction_amount as "deductionAmount", c.document_no as "documentNo",
                   c.document_type as "documentType", c.cost_date as "costDate",
                   c.exchange_rate as "exchangeRate", c.description as "description",
                   c.posted_at as "postedAt", t.id as "transactionId",
                   t.transaction_date as "transactionDate",
                   t.description as "transactionDescription"
              from shipment_leg l
              join shipment s on s.id = l.shipment_id
              join branch b on b.id = s.branch_id
              join account a on a.id = l.carrier_account_id
              left join company co on co.id = b.company_id
              left join account ca on ca.id = s.account_id
              left join trip_cost c on c.leg_id = l.id and c.kind = 'SUBCONTRACTOR'
                   and c.deleted = false
              left join account_transaction t on t.source_type = 'TRIP_COST'
                   and t.source_id = c.id and t.deleted = false
             where l.deleted = false and s.deleted = false
               and l.carrier_account_id is not null and s.status <> 'CANCELLED'
               and l.planned_start >= :since
               and (:allCompanies = true or b.company_id = :companyId)
               and (:allBranches = true or s.branch_id in (:branchIds))
               and (:allCarriers = true or l.carrier_account_id = :carrierId)
               and (:allLegs = true or l.id = :legId)
             order by l.planned_start desc, s.number, l.sequence_no, c.created_at
            """,
        nativeQuery = true)
    @SuppressWarnings("java:S107")
    List<SubcontractRow> rows(
        @Param("since") Instant since,
        @Param("allCompanies") boolean allCompanies,
        @Param("companyId") UUID companyId,
        @Param("allBranches") boolean allBranches,
        @Param("branchIds") Collection<UUID> branchIds,
        @Param("allCarriers") boolean allCarriers,
        @Param("carrierId") UUID carrierId,
        @Param("allLegs") boolean allLegs,
        @Param("legId") UUID legId);

    /** Süzgeçli liste; {@code carrierId}/{@code legId} null ise süzülmez. */
    default List<SubcontractRow> rows(
        Instant since, BranchFilter filter, UUID carrierId, UUID legId) {
      return rows(
          since,
          filter.companyId() == null,
          filter.companyId() == null ? BranchFilter.NONE : filter.companyId(),
          filter.allBranches(),
          filter.branchIds(),
          carrierId == null,
          carrierId == null ? BranchFilter.NONE : carrierId,
          legId == null,
          legId == null ? BranchFilter.NONE : legId);
    }

    /** Giderin seferi (silinmiş dahil); kilit sırası için sefer kilidinden önce okunur. */
    @Query(value = "select shipment_id from trip_cost where id = :id", nativeQuery = true)
    Optional<UUID> shipmentIdOf(@Param("id") UUID costId);

    /**
     * Gidere bağlı açık ödeme planı var mı ({@code FinanceRepositories.OPEN_PLAN} TRIP_COST dalıyla
     * aynı koşul: kapanışta açılan taslak plan hareketle aynı cari, iş yeri, tutar ve açıklamayı
     * taşır). Taşerondan düşülen pay (DEDUCT) varsa plan "ödenecek − pay" tutarıyla açılmıştır; o
     * tutar da eşleşir.
     */
    @Query(
        value =
            """
            select exists (
              select 1 from account_transaction t
                join payment_plan p on p.account_id = t.account_id
                 and p.branch_id = t.branch_id
                 and (p.amount = t.amount or p.amount = t.amount - (
                   select coalesce(sum(cs.amount), 0) from cost_share cs
                    where cs.offset_cost_id = :costId and cs.status <> 'REVERSED'))
                 and p.currency = t.currency
                 and p.description is not distinct from t.description
               where t.source_type = 'TRIP_COST' and t.source_id = :costId
                 and t.deleted = false and p.purchase_invoice_id is null
                 and p.deleted = false
                 and p.status in ('DRAFT', 'PENDING', 'APPROVED', 'REJECTED'))
            """,
        nativeQuery = true)
    boolean existsOpenPlanForTripCost(@Param("costId") UUID costId);
  }

  /** {@link SubcontractQueryRepository#rows} satırı. */
  public interface SubcontractRow {
    UUID getShipmentId();

    String getShipmentNumber();

    String getShipmentStatus();

    String getCustomerName();

    String getCargoDescription();

    String getFreightInvoiceNumber();

    UUID getBranchId();

    String getBranchName();

    String getCompanyName();

    Instant getPlannedStart();

    String getTransportMode();

    UUID getLegId();

    int getLegSequenceNo();

    UUID getCarrierAccountId();

    /** Taşeron etabının araç bilgisi (DA-2 2.12). */
    String getCarrierPlate();

    String getCarrierTrailerPlate();

    String getCarrierDriverName();

    String getCarrierName();

    String getCarrierCode();

    String getCarrierPhone();

    String getCarrierCity();

    String getCarrierDistrict();

    UUID getCostId();

    String getCostStatus();

    BigDecimal getAmount();

    String getCurrency();

    BigDecimal getVatAmount();

    BigDecimal getWithholdingAmount();

    BigDecimal getDeductionAmount();

    String getDocumentNo();

    String getDocumentType();

    LocalDate getCostDate();

    BigDecimal getExchangeRate();

    String getDescription();

    Instant getPostedAt();

    UUID getTransactionId();

    LocalDate getTransactionDate();

    String getTransactionDescription();
  }
}
