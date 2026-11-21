package org.ece.blackrose.shipment.service;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StopKind;

/**
 * Duraklardan seferin çıkış/varış metnini türetir (P4-B2a, DA-1 1.17): çıkış ilk yükleme durağı,
 * varış son teslim durağı; yer adı il, il yoksa durak adı (sefer sütunu 100 karakter). İlgili tipte
 * durak yoksa mevcut değer kalır.
 */
public final class StopRoutes {

  static final int ROUTE_WIDTH = 100;

  @Schema(name = "StopRoutesPlace")
  public record Place(StopKind kind, String name, String city) {}

  @Schema(name = "StopRoutesRoute")
  public record Route(String origin, String destination) {}

  private StopRoutes() {}

  public static Route derive(List<Place> ordered, String origin, String destination) {
    String derivedOrigin = origin;
    String derivedDestination = destination;
    for (Place place : ordered) {
      if (place.kind() == StopKind.PICKUP) {
        derivedOrigin = label(place);
        break;
      }
    }
    for (int i = ordered.size() - 1; i >= 0; i--) {
      if (ordered.get(i).kind() == StopKind.DELIVERY) {
        derivedDestination = label(ordered.get(i));
        break;
      }
    }
    return new Route(derivedOrigin, derivedDestination);
  }

  static String label(Place place) {
    String value =
        place.city() != null && !place.city().isBlank() ? place.city().trim() : place.name().trim();
    return value.length() > ROUTE_WIDTH ? value.substring(0, ROUTE_WIDTH) : value;
  }
}
