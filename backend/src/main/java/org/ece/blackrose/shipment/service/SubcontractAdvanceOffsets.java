package org.ece.blackrose.shipment.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind;
import org.ece.blackrose.shipment.domain.SubcontractAdvance;
import org.ece.blackrose.shipment.domain.SubcontractAdvance.Status;
import org.ece.blackrose.shipment.domain.TripCost;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.TripCostRepository;
import org.ece.blackrose.shipment.repository.SubcontractAdvanceRepository;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Taşeron avansının hakedişe mahsubu (P6-B8). Defter yazmaz: avansın borcu verildiği anda,
 * hakedişin alacağı gider yazılınca cariye düşer; taşeron bakiyesi kendiliğinden "hakediş − avans"
 * olur. Bu sınıf yalnız avansın durumunu tutar ve ödeme planından düşülecek tutarı söyler (masraf
 * payının DEDUCT yolu, {@code CostShareService.deductedFrom}). Bağımlılığı yalnız depolardır (döngü
 * yok).
 */
@Component
public class SubcontractAdvanceOffsets {

  private final SubcontractAdvanceRepository advances;
  private final TripCostRepository costs;
  private final TenantClock clock;

  public SubcontractAdvanceOffsets(
      SubcontractAdvanceRepository advances, TripCostRepository costs, TenantClock clock) {
    this.advances = advances;
    this.costs = costs;
    this.clock = clock;
  }

  /**
   * Taşeron gideri cariye yazılıyor: etabın aynı taşeron ve para birimindeki açık avansları bu
   * gidere mahsup edilir. Bu gidere mahsup edilmiş avansların toplamını döner (tekrar çağrı aynı
   * toplamı döner). Taşeron gideri değilse sıfır.
   */
  @Transactional
  public BigDecimal offsetAgainst(UUID tripCostId) {
    TripCost cost = costs.findById(tripCostId).orElse(null);
    if (cost == null
        || cost.getKind() != CostKind.SUBCONTRACTOR
        || cost.getLegId() == null
        || cost.getAccountId() == null) {
      return BigDecimal.ZERO;
    }
    List<SubcontractAdvance> open =
        advances.findByLegIdAndCarrierAccountIdAndCurrencyAndStatus(
            cost.getLegId(), cost.getAccountId(), cost.getMoney().currency(), Status.OPEN);
    open.forEach(advance -> advance.offset(tripCostId, clock.today()));
    return advances.findByOffsetCostIdAndStatus(tripCostId, Status.OFFSET).stream()
        .map(advance -> advance.getMoney().amount())
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  /** Hakediş iptal edildi ya da düzeltmeyle yeni satıra geçti: mahsup edilen avanslar açılır. */
  @Transactional
  public void release(UUID tripCostId) {
    advances
        .findByOffsetCostIdAndStatus(tripCostId, Status.OFFSET)
        .forEach(SubcontractAdvance::reopen);
  }
}
