package org.ece.blackrose.fleet.service;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** Filo modülünün sevkiyata bağımlı olmadan araçların sefer durumunu öğrenmesini sağlar. */
public interface VehicleTripFactsProvider {

  /**
   * Araç başına sefer gerçekleri; hiç seferi olmayan araç haritada yoktur. Sabit sorgu sayısı (araç
   * sayısından bağımsız).
   */
  Map<UUID, TripFacts> tripFacts(Collection<UUID> vehicleIds);

  /**
   * {@code onRoad}: etap LOADED/IN_TRANSIT seferinde; {@code expectedAt/expectedPlace}: etabın
   * planlanan teslim saati ve yeri. {@code lastDeliveredAt/lastDeliveredPlace}: son teslimin zamanı
   * ve etap varış yeri.
   */
  record TripFacts(
      boolean onRoad,
      Instant expectedAt,
      String expectedPlace,
      Instant lastDeliveredAt,
      String lastDeliveredPlace) {}
}
