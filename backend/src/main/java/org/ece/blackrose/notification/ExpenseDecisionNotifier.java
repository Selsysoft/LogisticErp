package org.ece.blackrose.notification;

import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.driverapp.domain.DriverExpense;
import org.ece.blackrose.driverapp.service.DriverExpenseEvent;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.notification.push.AppNotification;
import org.ece.blackrose.notification.push.AppNotifier;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Sürücü masrafının anlık e-postaları. Girilen masraf, sefer yetkisi olanlara (onaylayacak ofis);
 * onay ve ret kararı, sürücünün bağlı hesabına gider (ret gerekçesiyle).
 */
@Component
public class ExpenseDecisionNotifier {

  private static final Map<CostKind, String> KINDS =
      Map.of(
          CostKind.FUEL, "Yakıt",
          CostKind.ADBLUE, "AdBlue",
          CostKind.TOLL, "Geçiş",
          CostKind.PER_DIEM, "Harcırah",
          CostKind.SUBCONTRACTOR, "Taşeron",
          CostKind.BORDER_FEE, "Sınır geçişi",
          CostKind.OTHER, "Diğer");

  private final InstantMail mail;
  private final DriverRepository drivers;
  private final ShipmentRepository shipments;
  private final BranchScopeService scope;
  private final AppNotifier appNotifier;

  public ExpenseDecisionNotifier(
      InstantMail mail,
      DriverRepository drivers,
      ShipmentRepository shipments,
      BranchScopeService scope,
      AppNotifier appNotifier) {
    this.appNotifier = appNotifier;
    this.mail = mail;
    this.drivers = drivers;
    this.shipments = shipments;
    this.scope = scope;
  }

  @EventListener
  public void on(DriverExpenseEvent event) {
    DriverExpense expense = event.expense();
    Driver driver = drivers.findById(expense.getDriverId()).orElse(null);
    if (driver == null) {
      return;
    }
    String summary =
        KINDS.getOrDefault(expense.getKind(), expense.getKind().name())
            + " — "
            + PlanDecisionNotifier.money(new Money(expense.getAmount(), expense.getCurrency()));
    String details =
        "Sürücü: "
            + driver.getFullName()
            + "\nSefer: "
            + (expense.getShipmentId() == null
                ? "—"
                : shipments.findById(expense.getShipmentId()).map(s -> s.getNumber()).orElse("—"))
            + "\nTür: "
            + KINDS.getOrDefault(expense.getKind(), expense.getKind().name())
            + "\nTutar: "
            + PlanDecisionNotifier.money(new Money(expense.getAmount(), expense.getCurrency()))
            + "\nTarih: "
            + PlanDecisionNotifier.DATE.format(expense.getExpenseDate())
            + (expense.getDescription() == null ? "" : "\nAçıklama: " + expense.getDescription());

    if (expense.getStatus() == DriverExpense.Status.PENDING) {
      // Onaycı yalnız kapsamındaki iş yerinin seferine ait masrafı duyar.
      // Sefersiz masrafta (P4b-B3) iş yeri sürücünün iş yeridir; kayıtta tutulur.
      UUID branchId = expense.getBranchId();
      mail.send(
          NotificationTopic.DRIVER_EXPENSE_APPROVAL,
          event.actorEmail(),
          user -> scope.allows(user, branchId),
          "Onay bekleyen sürücü masrafı: " + driver.getFullName() + " — " + summary,
          details
              + "\n\nOnaylamak veya reddetmek için:\n"
              + mail.link("/operations/driver-expenses"));
      return;
    }
    UUID driverUser = driver.getUserId();
    if (driverUser == null) {
      return;
    }
    boolean approved = expense.getStatus() == DriverExpense.Status.APPROVED;
    // Uygulama içi bildirim + push (sofor.md SFR-003): e-posta tercihinden bağımsız.
    appNotifier.notify(
        new AppNotifier.Notice(
            driverUser,
            AppNotification.Kind.EXPENSE_DECISION,
            (approved ? "Masrafınız onaylandı: " : "Masrafınız reddedildi: ") + summary,
            approved ? null : "Ret gerekçesi: " + expense.getReviewNote(),
            "/driver/expenses",
            "DRIVER_EXPENSE",
            expense.getId(),
            false));
    mail.send(
        NotificationTopic.EXPENSE_DECISION,
        event.actorEmail(),
        user -> user.getId().equals(driverUser),
        (approved ? "Masrafınız onaylandı: " : "Masrafınız reddedildi: ") + summary,
        details
            + (approved
                ? "\n\nMasraf sefer giderine yazıldı."
                : "\nRet gerekçesi: " + expense.getReviewNote())
            + "\n\nMasraflarınız:\n"
            + mail.link("/driver/expenses"));
  }
}
