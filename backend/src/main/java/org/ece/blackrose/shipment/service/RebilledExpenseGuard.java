package org.ece.blackrose.shipment.service;

import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.service.VehicleExpenseReverseGuard;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.FreightInvoiceLineRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Sefere bağlanıp müşteri faturasına kalem olmuş araç masrafı (1.40) ters çevrilemez: önce fatura
 * iptal edilir. Aksi halde gider kârlılıktan düşer ama müşteri faturasında kalır.
 */
@Component
class RebilledExpenseGuard implements VehicleExpenseReverseGuard {

  private final FreightInvoiceLineRepository lines;

  RebilledExpenseGuard(FreightInvoiceLineRepository lines) {
    this.lines = lines;
  }

  @Override
  public void ensureReversible(UUID vehicleExpenseId) {
    if (lines.existsForVehicleExpense(vehicleExpenseId)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "REBILL_ALREADY_INVOICED",
          "Müşteri faturasına eklenmiş masraf ters çevrilemez; önce faturayı iptal edin.");
    }
  }
}
