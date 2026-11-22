package org.ece.blackrose.fleet.service;

import java.util.UUID;
import org.ece.blackrose.fleet.domain.VehicleExpense;

/**
 * Araç masrafını, filonun sevkiyat modülüne bağımlı olmadan aynı işlemde sefer giderine bağlar
 * (P4b-B3). Sefer kapalı/iptalse ya da masraf başka sefere bağlıysa hata fırlatır; işlem geri
 * alınır.
 */
public interface VehicleExpenseTripLink {

  /** Dönen değer oluşan sefer giderinin ({@code trip_cost}) kimliği. */
  UUID link(UUID shipmentId, UUID legId, VehicleExpense expense);
}
