package org.ece.blackrose.fleet.service;

import java.util.UUID;

/**
 * Filonun sevkiyat modülüne bağımlı olmadan araç masrafının ters çevrilebilirliğini sormasını
 * sağlar (ör. müşteri faturasına kalem olmuş masraf, 1.40).
 */
public interface VehicleExpenseReverseGuard {

  /** Ters çevrilemiyorsa hata fırlatır. */
  void ensureReversible(UUID vehicleExpenseId);
}
