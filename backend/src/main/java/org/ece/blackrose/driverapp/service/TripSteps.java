package org.ece.blackrose.driverapp.service;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.driverapp.domain.DriverEvent.Kind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;

/**
 * Şoförün sefer adımları (sofor.md SFR-010…013, §11): yükleme noktasına ulaştım → yükleme
 * tamamlandı → müşteriye ulaştım → teslimat tamamlandı (teslim tutanağı) → seferi bitirdim. Sıra
 * zorunludur; birden fazla yükleme durağında "yükleme noktasına ulaştım" tekrar edilebilir. Aşama,
 * düzeltilmemiş son adım olayından ve sevkiyat durumundan (ofisin ilerlettiği sefer) hesaplanır;
 * saklanmaz.
 *
 * <p>Geri alma: yalnız son adım, sunucu kayıt zamanından 10 dakika içinde ve yalnız durak varışı
 * ile seferi bitirdim. Yükleme tamamlandı sevkiyat durumunu, teslim tutanak belgesini değiştirdiği
 * için şoför geri alamaz; ofis düzeltir.
 */
public final class TripSteps {

  public enum Phase {
    START,
    AT_PICKUP,
    LOADED,
    AT_DELIVERY,
    DELIVERED,
    FINISHED
  }

  /** Sıradaki adımlar. */
  public static final Set<Kind> STEP_KINDS =
      EnumSet.of(
          Kind.ARRIVED_PICKUP, Kind.LOADED, Kind.ARRIVED_DELIVERY, Kind.DELIVERED, Kind.FINISHED);

  public static final Duration UNDO_WINDOW = Duration.ofMinutes(10);

  private static final Set<Kind> UNDOABLE =
      EnumSet.of(Kind.ARRIVED_PICKUP, Kind.ARRIVED_DELIVERY, Kind.FINISHED);

  private static final Set<ShipmentStatus> CLOSED =
      EnumSet.of(ShipmentStatus.CLOSED, ShipmentStatus.CANCELLED);

  private static final Map<Kind, Phase> PHASE_OF =
      Map.of(
          Kind.ARRIVED_PICKUP, Phase.AT_PICKUP,
          Kind.LOADED, Phase.LOADED,
          Kind.ARRIVED_DELIVERY, Phase.AT_DELIVERY,
          Kind.DELIVERED, Phase.DELIVERED,
          Kind.FINISHED, Phase.FINISHED);

  /** Olay özeti (kayıt sırasıyla verilir). */
  public record StepEvent(UUID id, Kind kind, UUID correctsEventId, Instant recordedAt) {}

  /** Ekran ve sunucu kontrolü için görünüm. */
  public record View(
      Phase phase, List<Kind> allowed, UUID undoEventId, Kind undoKind, Instant undoUntil) {}

  private TripSteps() {}

  public static boolean isClosed(ShipmentStatus status) {
    return CLOSED.contains(status);
  }

  public static View view(
      ShipmentStatus status, List<StepEvent> events, boolean pickupPending, Instant now) {
    Set<UUID> corrected = new HashSet<>();
    for (StepEvent event : events) {
      if (event.kind() == Kind.CORRECTION && event.correctsEventId() != null) {
        corrected.add(event.correctsEventId());
      }
    }
    StepEvent last = null;
    for (StepEvent event : events) {
      if (STEP_KINDS.contains(event.kind()) && !corrected.contains(event.id())) {
        last = event;
      }
    }
    Phase fromEvents = last == null ? Phase.START : PHASE_OF.get(last.kind());
    Phase phase = max(fromEvents, fromStatus(status));
    if (isClosed(status)) {
      return new View(phase, List.of(), null, null, null);
    }
    List<Kind> allowed =
        switch (phase) {
          case START -> List.of(Kind.ARRIVED_PICKUP);
          case AT_PICKUP -> List.of(Kind.LOADED);
          case LOADED ->
              pickupPending
                  ? List.of(Kind.ARRIVED_PICKUP, Kind.ARRIVED_DELIVERY)
                  : List.of(Kind.ARRIVED_DELIVERY);
          case AT_DELIVERY -> List.of(Kind.DELIVERED);
          case DELIVERED -> List.of(Kind.FINISHED);
          case FINISHED -> List.of();
        };
    if (last != null
        && UNDOABLE.contains(last.kind())
        && fromEvents == phase
        && last.recordedAt() != null
        && now.isBefore(last.recordedAt().plus(UNDO_WINDOW))) {
      return new View(phase, allowed, last.id(), last.kind(), last.recordedAt().plus(UNDO_WINDOW));
    }
    return new View(phase, allowed, null, null, null);
  }

  private static Phase fromStatus(ShipmentStatus status) {
    return switch (status) {
      case LOADED, IN_TRANSIT -> Phase.LOADED;
      case DELIVERED, INVOICED, CLOSED -> Phase.DELIVERED;
      default -> Phase.START;
    };
  }

  private static Phase max(Phase a, Phase b) {
    return a.ordinal() >= b.ordinal() ? a : b;
  }
}
