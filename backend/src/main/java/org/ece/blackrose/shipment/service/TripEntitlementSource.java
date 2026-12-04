package org.ece.blackrose.shipment.service;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tur kartındaki şoför ek hak edişleri (sefer ücreti, yemek, karne, T1, diğer; 2026-12-03).
 * Uygulama {@code fleet.tour}'dadır (o paket {@link ProfitBasis}'i kullanır; arayüz döngüyü keser).
 * Yalnız ham veri döner, {@link ProfitBasis}'i asla çağırmaz; dağıtımı {@link ProfitBasis} yapar.
 */
public interface TripEntitlementSource {

  /** Turun sabit payları satırının türü (DA-20b P2): sigorta, kasko, muayene, amortisman, maaş. */
  String FIXED_SHARE = "FIXED_SHARE";

  /**
   * Hak ediş satırının TL karşılığı; {@code kind} {@code EntitlementKind} adıdır ya da turun sabit
   * payları için {@link #FIXED_SHARE}.
   */
  record EntitlementTl(
      UUID tourId,
      String kind,
      BigDecimal amountTl,
      String label,
      String group,
      java.time.LocalDate date,
      String currency,
      BigDecimal originalAmount) {

    /** Ayrıntısız satır. */
    public EntitlementTl(UUID tourId, String kind, BigDecimal amountTl) {
      this(tourId, kind, amountTl, null, null, null, null, null);
    }
  }

  /**
   * Verilen seferlerin turları: tur → üye seferler (eklenme sırasıyla) ve tur → hak edişler. Hak
   * edişi olmayan tur listede olmayabilir.
   */
  record Tours(Map<UUID, List<UUID>> membersByTour, Map<UUID, List<EntitlementTl>> entitlements) {

    public static final Tours EMPTY = new Tours(Map.of(), Map.of());
  }

  Tours forShipments(Collection<UUID> shipmentIds);
}
