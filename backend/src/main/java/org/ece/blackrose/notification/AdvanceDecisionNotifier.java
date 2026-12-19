package org.ece.blackrose.notification;

import java.util.Set;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceAction;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.service.DriverAdvanceChangedEvent;
import org.ece.blackrose.notification.push.AppNotification;
import org.ece.blackrose.notification.push.AppNotifier;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Avans kararını şoföre uygulama içi bildirim ve push ile duyurur (sofor.md SFR-003): onay, ret
 * (gerekçesiyle) ve ödeme. Onaylandı ile ödendi ayrı bildirimdir.
 */
@Component
public class AdvanceDecisionNotifier {

  private static final Set<AdvanceAction> DECISIONS =
      Set.of(AdvanceAction.APPROVED, AdvanceAction.REJECTED, AdvanceAction.PAID);

  private final DriverRepository drivers;
  private final AppNotifier notifier;

  public AdvanceDecisionNotifier(DriverRepository drivers, AppNotifier notifier) {
    this.drivers = drivers;
    this.notifier = notifier;
  }

  @EventListener
  public void on(DriverAdvanceChangedEvent event) {
    if (!DECISIONS.contains(event.action())) {
      return;
    }
    drivers
        .findById(event.driverId())
        .filter(driver -> driver.getUserId() != null)
        .ifPresent(
            driver ->
                notifier.notify(
                    new AppNotifier.Notice(
                        driver.getUserId(),
                        AppNotification.Kind.ADVANCE_DECISION,
                        title(event),
                        event.action() == AdvanceAction.REJECTED
                            ? "Ret gerekçesi: " + event.rejectReason()
                            : null,
                        "/hesabim/avanslar",
                        "DRIVER_ADVANCE",
                        event.requestId(),
                        false)));
  }

  private static String title(DriverAdvanceChangedEvent event) {
    return switch (event.action()) {
      case APPROVED -> "Avans talebiniz onaylandı: " + event.requestNo();
      case REJECTED -> "Avans talebiniz reddedildi: " + event.requestNo();
      default -> "Avansınız ödendi: " + event.requestNo();
    };
  }
}
