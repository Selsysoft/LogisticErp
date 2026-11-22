package org.ece.blackrose.notification;

import org.ece.blackrose.fleet.service.DriverAdvanceRequestedEvent;
import org.ece.blackrose.organization.BranchScopeService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Yeni sürücü avans talebinin anlık e-postası (P4b-B2a): talebi finansa iletecek filo yetkilileri,
 * yalnız kapsamlarındaki iş yerinin talebini alır.
 */
@Component
public class AdvanceRequestNotifier {

  private final InstantMail mail;
  private final BranchScopeService scope;

  public AdvanceRequestNotifier(InstantMail mail, BranchScopeService scope) {
    this.mail = mail;
    this.scope = scope;
  }

  @EventListener
  public void on(DriverAdvanceRequestedEvent event) {
    String summary = event.driverName() + " — " + PlanDecisionNotifier.money(event.money());
    mail.send(
        NotificationTopic.DRIVER_ADVANCE,
        event.actorEmail(),
        user -> scope.allows(user, event.branchId()),
        "Yeni avans talebi: " + summary,
        "Talep no: "
            + event.requestNo()
            + "\nSürücü: "
            + event.driverName()
            + "\nTutar: "
            + PlanDecisionNotifier.money(event.money())
            + "\n\nTalebi incelemek için:\n"
            + mail.link("/fleet/drivers"));
  }
}
