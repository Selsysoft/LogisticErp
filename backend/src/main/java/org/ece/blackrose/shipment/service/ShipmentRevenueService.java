package org.ece.blackrose.shipment.service;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.fleet.service.ShipmentRevenueProvider;
import org.ece.blackrose.shipment.service.ProfitBasis.LegShare;
import org.ece.blackrose.shipment.service.ProfitBasis.ShipmentProfit;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Araç dökümü ve araç kârlılığı (R.24) için sefer gelirini kârlılık tabanının etap paylarından okur
 * (P7-B3, P8 düzeltme): yönetim kârlılık raporunun araç kırılımıyla aynı rakam.
 */
@Service
public class ShipmentRevenueService implements ShipmentRevenueProvider {

  private final ProfitBasis basis;

  public ShipmentRevenueService(@Lazy ProfitBasis basis) {
    this.basis = basis;
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, Map<UUID, BigDecimal>> vehicleShares(Collection<UUID> shipmentIds) {
    Map<UUID, Map<UUID, BigDecimal>> result = new HashMap<>();
    if (shipmentIds.isEmpty()) {
      return result;
    }
    for (ShipmentProfit profit : basis.ofIds(shipmentIds)) {
      if (profit.estimatedRevenueTl() == null) {
        continue;
      }
      Map<UUID, BigDecimal> shares = new HashMap<>();
      for (LegShare leg : profit.legs()) {
        if (leg.vehicleId() != null) {
          shares.merge(
              leg.vehicleId(),
              leg.billedRevenueTl().add(leg.estimatedRevenueTl()),
              BigDecimal::add);
        }
      }
      result.put(profit.shipmentId(), shares);
    }
    return result;
  }
}
