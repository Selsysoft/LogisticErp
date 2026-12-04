package org.ece.blackrose.alert;

import java.time.Duration;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.ece.blackrose.alert.AlertContext.Subject;
import org.ece.blackrose.alert.AlertDtos.AlertItem;
import org.ece.blackrose.alert.AlertTypes.AlertCategory;
import org.ece.blackrose.alert.AlertTypes.AlertSeverity;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.integration.tracking.TrackingEtaService;
import org.ece.blackrose.integration.tracking.TrackingEtaService.Eta;
import org.springframework.stereotype.Component;

/**
 * DA-21c gecikme uyarısı: kapsamdaki araçlarla yolda olan seferlerden tahmini varışı planı eşikten
 * (1 sa) fazla aşanlar. Konu araç; kalem metni sefer no, durak ve gecikme süresi; tarih planlanan
 * varış günü. Seviye kritik (rozete girer). Uyarı önbelleği (60 sn) kadar gecikebilir.
 */
@Component
class TrackingDelayAlertProvider implements AlertProvider {

  static final String CODE = "TRACKING_DELAY";

  private static final ZoneId ISTANBUL = ZoneId.of("Europe/Istanbul");

  private final TrackingEtaService etas;

  TrackingDelayAlertProvider(TrackingEtaService etas) {
    this.etas = etas;
  }

  @Override
  public List<AlertItem> alerts(AlertContext context) {
    List<AlertItem> items = new ArrayList<>();
    for (Eta eta : etas.delayed(context.vehicles().keySet())) {
      Vehicle vehicle = context.vehicles().get(eta.vehicleId());
      if (vehicle == null) {
        continue;
      }
      AlertItem base =
          context.dated(
              AlertCategory.TRACKING,
              AlertSeverity.CRITICAL,
              Subject.of(vehicle),
              CODE + ":" + eta.shipmentId(),
              label(eta),
              eta.plannedAt().atZone(ISTANBUL).toLocalDate());
      items.add(
          new AlertItem(
              base.key(),
              base.category(),
              base.severity(),
              base.subjectType(),
              base.subjectId(),
              base.subjectName(),
              CODE,
              base.label(),
              base.dueDate(),
              base.daysLeft(),
              null,
              null,
              base.branchId()));
    }
    return items;
  }

  static String label(Eta eta) {
    Duration delay = Duration.ofMinutes(eta.delayMinutes());
    String hours = delay.toHours() > 0 ? delay.toHours() + " sa " : "";
    String target = eta.stopName() == null ? "" : " → " + eta.stopName();
    return "Gecikme: "
        + eta.shipmentNumber()
        + target
        + " (~"
        + hours
        + delay.toMinutesPart()
        + " dk)";
  }
}
