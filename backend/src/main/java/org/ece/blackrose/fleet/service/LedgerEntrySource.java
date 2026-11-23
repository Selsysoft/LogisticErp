package org.ece.blackrose.fleet.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Araç ve sürücü dökümüne satır veren kaynak (P7-B3). Her kaynak bir {@code @Component}'tir ve
 * dökümler bunları toplar; yeni kaynak (ceza P7-B4, servis/lastik/arıza P7-B5, zimmet P7-B7) yalnız
 * yeni bir sınıf ekleyerek bağlanır. Dönem {@code [from, to]} uçları dahildir; kapsam denetimi
 * çağıran serviste yapılmıştır.
 */
public interface LedgerEntrySource {

  /** Bu kaynağın üretebildiği türler; tür süzgecinde ilgisiz kaynak hiç sorgulanmaz. */
  Set<LedgerEntryType> types();

  /** Aracın (dorse dahil) satırları. */
  default List<LedgerEntry> vehicleEntries(UUID vehicleId, LocalDate from, LocalDate to) {
    return List.of();
  }

  /** Sürücünün satırları. */
  default List<LedgerEntry> driverEntries(UUID driverId, LocalDate from, LocalDate to) {
    return List.of();
  }
}
