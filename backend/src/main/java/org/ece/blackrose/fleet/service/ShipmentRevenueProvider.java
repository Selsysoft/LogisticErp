package org.ece.blackrose.fleet.service;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Filo modülünün sevkiyata bağımlı olmadan seferlerin gelirini öğrenmesini sağlar (P7-B3). Gelir,
 * sefer kârlılığıyla aynı kuraldır (fatura neti, yoksa tahmin; yansıtma dahil).
 */
public interface ShipmentRevenueProvider {

  /** Sefer başına gelir; hesaplanamayan (kur yok) sefer haritada yoktur. Sabit sorgu sayısı. */
  Map<UUID, ShipmentRevenue> revenues(Collection<UUID> shipmentIds);

  /**
   * {@code revenueTl} seferin TL geliri, {@code vehicleCount} seferin etaplarındaki ayrık araç
   * sayısı (gelir araçlar arasında eşit bölünür; en az 1).
   */
  record ShipmentRevenue(BigDecimal revenueTl, int vehicleCount) {}
}
