package org.ece.blackrose.fleet.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.fleet.domain.VehicleExpense;

/**
 * Araç masrafını, filonun sevkiyat modülüne bağımlı olmadan aynı işlemde sefer giderine bağlar
 * (P4b-B3). Sefer kapalı/iptalse ya da masraf başka sefere bağlıysa hata fırlatır; işlem geri
 * alınır. P7-B2: yakıt paylaştırması için etapların sayaç aralıklarını da buradan okur.
 */
public interface VehicleExpenseTripLink {

  /** Dönen değer oluşan sefer giderinin ({@code trip_cost}) kimliği. */
  UUID link(UUID shipmentId, UUID legId, VehicleExpense expense);

  /**
   * Verilen araçların başlangıç ve bitiş sayacı girilmiş (bitiş &gt; başlangıç), silinmemiş
   * etapları; planlanan aralığı {@code [from, to)} ile kesişenler. Araç ve başlangıç sayacına göre
   * sıralı. Tek sorgu.
   */
  List<LegOdometer> odometerLegs(Collection<UUID> vehicleIds, Instant from, Instant to);

  /**
   * Verilen sürücülerin herhangi bir etapta kullandığı araçların {@link #odometerLegs} kümesi (o
   * araçlardaki başka sürücülerin etapları dahil; depo payı tüm etaplara göre bölünür). Tek sorgu.
   */
  List<LegOdometer> odometerLegsOfDrivers(Collection<UUID> driverIds, Instant from, Instant to);

  /** Etabın sayaç aralığı; {@code driverId} boş olabilir. */
  record LegOdometer(
      UUID legId,
      UUID shipmentId,
      String shipmentNumber,
      UUID vehicleId,
      UUID driverId,
      Instant plannedStart,
      BigDecimal startKm,
      BigDecimal endKm) {}
}
