package org.ece.blackrose.fleet.service;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Filo modülünün sevkiyata bağımlı olmadan seferlerin gelirini öğrenmesini sağlar (P7-B3). Gelir,
 * kârlılık tabanıyla (ProfitBasis, P8-B5) aynı kuraldır: fatura neti, yoksa tahmin; yansıtma dahil;
 * etaplara km oranında dağıtılır.
 */
public interface ShipmentRevenueProvider {

  /**
   * Sefer → çekici aracı → o aracın etap paylarının TL geliri (faturalı + tahmini). Dorse etap payı
   * almaz (gelir yalnız çekiciye yazılır, filo toplamında çift sayım yok); geliri bilinmeyen (kur
   * yok) sefer haritada yoktur. Sabit sorgu sayısı.
   */
  Map<UUID, Map<UUID, BigDecimal>> vehicleShares(Collection<UUID> shipmentIds);
}
