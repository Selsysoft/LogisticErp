package org.ece.blackrose.fleet.fuel;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.fleet.domain.VehicleExpense;
import org.ece.blackrose.fleet.domain.VehicleOdometerReading;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Yakıt girişi (P7-B1) depoları. */
public final class FuelRepositories {

  private FuelRepositories() {}

  public interface FuelStationRepository extends JpaRepository<FuelStation, UUID> {

    /** {@code term} küçük harfli LIKE deseni ya da "" ({@code ListFilters.likeTerm}). */
    @Query(
        """
        select s from FuelStation s
        where (:includeInactive = true or s.active = true)
          and (:term = ''
               or lower(s.name) like :term escape '\\'
               or lower(coalesce(s.brand, '')) like :term escape '\\'
               or lower(coalesce(s.city, '')) like :term escape '\\'
               or lower(coalesce(s.district, '')) like :term escape '\\')
        """)
    Page<FuelStation> search(
        @Param("term") String term,
        @Param("includeInactive") boolean includeInactive,
        Pageable pageable);

    /**
     * Aynı ad + il + ilçe (veritabanı {@code lower}, tekil dizinle aynı) {@code selfId} dışındaki
     * bir kartta var mı; boş il/ilçe "" gelir.
     */
    @Query(
        """
        select count(s) > 0 from FuelStation s
        where lower(s.name) = lower(:name)
          and lower(coalesce(s.city, '')) = lower(:city)
          and lower(coalesce(s.district, '')) = lower(:district)
          and s.id <> :selfId
        """)
    boolean nameTaken(
        @Param("name") String name,
        @Param("city") String city,
        @Param("district") String district,
        @Param("selfId") UUID selfId);
  }

  public interface FuelStatementRepository extends JpaRepository<FuelStatement, UUID> {

    /** Ekstre listesi (iptal edilenler hariç); boş liste bayrağı "hepsi" demektir. */
    @Query(
        """
        select s from FuelStatement s
        where (:allStations = true or s.stationId = :stationId)
          and (:allBranches = true or s.branchId in :branchIds)
        """)
    Page<FuelStatement> search(
        @Param("allStations") boolean allStations,
        @Param("stationId") UUID stationId,
        @Param("allBranches") boolean allBranches,
        @Param("branchIds") Collection<UUID> branchIds,
        Pageable pageable);
  }

  /** Ekstre satırı mükerrer denetimi: aynı istasyonun gideri (ters çevrilmişler sayılmaz). */
  public interface FuelLineRepository extends JpaRepository<VehicleExpense, UUID> {

    @Query(
        """
        select count(e) > 0 from VehicleExpense e
        where e.fuelStationId = :station and e.vehicleId = :vehicle and e.expenseDate = :date
          and e.liters = :liters and e.amount = :amount
        """)
    boolean lineExists(
        @Param("station") UUID station,
        @Param("vehicle") UUID vehicle,
        @Param("date") LocalDate date,
        @Param("liters") BigDecimal liters,
        @Param("amount") BigDecimal amount);

    /** {@code receipt} kırpılmış fiş no; büyük/küçük harf duyarsız. */
    @Query(
        """
        select count(e) > 0 from VehicleExpense e
        where e.fuelStationId = :station and e.receiptNo is not null
          and lower(e.receiptNo) = lower(:receipt)
        """)
    boolean receiptUsed(@Param("station") UUID station, @Param("receipt") String receipt);

    /**
     * Ekstre dışı (tekil) yakıt gideri aynı araç ve günde bu istasyona ya da istasyon carisine
     * girilmiş mi: ekstre satırı için engellemeyen "olası mükerrer" uyarısı.
     */
    @Query(
        """
        select count(e) > 0 from VehicleExpense e
        where e.vehicleId = :vehicle and e.expenseDate = :date and e.fuelStatementId is null
          and e.kind = org.ece.blackrose.fleet.domain.FleetTypes.ExpenseKind.FUEL
          and (e.fuelStationId = :station or e.supplierAccountId = :account)
        """)
    boolean singleFuelSameDay(
        @Param("station") UUID station,
        @Param("account") UUID account,
        @Param("vehicle") UUID vehicle,
        @Param("date") LocalDate date);
  }

  /** Km geçmişi (P7-B1): gider bağı ve aynı gün saat sırası sorguları. */
  public interface OdometerHistoryRepository extends JpaRepository<VehicleOdometerReading, UUID> {

    List<VehicleOdometerReading> findByVehicleExpenseId(UUID vehicleExpenseId);

    /** Önceki günler ve aynı gün saatsiz ya da en geç {@code at} saatli kayıtlar; km azalan. */
    @Query(
        """
        select r from VehicleOdometerReading r
        where r.vehicleId = :vehicle
          and (r.readingDate < :date
               or (r.readingDate = :date and (r.readingAt is null or r.readingAt <= :at)))
        order by r.odometerKm desc
        """)
    List<VehicleOdometerReading> previousAt(
        @Param("vehicle") UUID vehicle,
        @Param("date") LocalDate date,
        @Param("at") Instant at,
        Pageable pageable);

    /** Sonraki günler ve aynı gün {@code at}'ten geç saatli kayıtlar; km artan. */
    @Query(
        """
        select r from VehicleOdometerReading r
        where r.vehicleId = :vehicle
          and (r.readingDate > :date or (r.readingDate = :date and r.readingAt > :at))
        order by r.odometerKm asc
        """)
    List<VehicleOdometerReading> nextAt(
        @Param("vehicle") UUID vehicle,
        @Param("date") LocalDate date,
        @Param("at") Instant at,
        Pageable pageable);
  }
}
