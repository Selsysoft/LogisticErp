package org.ece.blackrose.fleet.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.ece.blackrose.alert.AlertDtos.AlertItem;
import org.ece.blackrose.alert.AlertService;
import org.ece.blackrose.alert.AlertTypes.AlertCategory;
import org.ece.blackrose.alert.AlertTypes.AlertSeverity;
import org.ece.blackrose.fleet.domain.FleetSettings;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;
import org.ece.blackrose.fleet.incident.FleetIncidentService;
import org.ece.blackrose.fleet.incident.FleetIncidentService.DiscountReminder;
import org.ece.blackrose.fleet.policy.PolicyTypes.PolicyType;
import org.ece.blackrose.fleet.repository.FleetRepositories.FleetSettingsRepository;
import org.ece.blackrose.notification.DigestSection;
import org.ece.blackrose.notification.NotificationTopic;
import org.ece.blackrose.organization.BranchFilter;
import org.springframework.stereotype.Component;

/**
 * Belge bitişi, bakım, poliçe ve süreli demirbaş hatırlatmaları. Kalemler uyarı merkezinden ({@link
 * AlertService#digestItems}) okunur: ekranla aynı kaynak; eksik belge e-postaya girmez. Firma filo
 * ayarından kapatabilir.
 */
@Component
public class FleetDigestSection implements DigestSection {

  private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
  private static final Map<DocumentType, String> DOC_LABELS =
      Map.ofEntries(
          Map.entry(DocumentType.INSPECTION, "Muayene"),
          Map.entry(DocumentType.TRAFFIC_INSURANCE, "Trafik sigortası"),
          Map.entry(DocumentType.KASKO, "Kasko"),
          Map.entry(DocumentType.K_CERTIFICATE, "K belgesi"),
          Map.entry(DocumentType.U_ETT, "U-ETT"),
          Map.entry(DocumentType.EXHAUST, "Egzoz"),
          Map.entry(DocumentType.VEHICLE_ADR, "Araç ADR"),
          Map.entry(DocumentType.LICENSE, "Ehliyet"),
          Map.entry(DocumentType.SRC, "SRC"),
          Map.entry(DocumentType.PSYCHOTECHNIC, "Psikoteknik"),
          Map.entry(DocumentType.DRIVER_ADR, "Sürücü ADR"),
          Map.entry(DocumentType.HEALTH, "Sağlık raporu"),
          Map.entry(DocumentType.REGISTRATION, "Ruhsat"),
          Map.entry(DocumentType.CMR_INSURANCE, "CMR sigortası"));

  private final FleetSettingsRepository settings;
  private final AlertService alerts;
  private final FleetIncidentService incidents;

  public FleetDigestSection(
      FleetSettingsRepository settings, AlertService alerts, FleetIncidentService incidents) {
    this.settings = settings;
    this.alerts = alerts;
    this.incidents = incidents;
  }

  @Override
  public NotificationTopic topic() {
    return NotificationTopic.FLEET_REMINDERS;
  }

  @Override
  public Optional<Content> build(LocalDate today, BranchFilter filter) {
    if (!settings.findById(FleetSettings.SINGLETON_ID).orElseThrow().isReminderEmail()) {
      return Optional.empty();
    }
    List<AlertItem> items =
        alerts.digestItems(today, filter.allBranches() ? null : Set.copyOf(filter.branchIds()));
    List<AlertItem> reminders =
        items.stream().filter(item -> item.category() != AlertCategory.ASSET_ITEM).toList();
    // P11-B2: yangın tüpü, takograf kartı gibi tarihli demirbaş kalemleri aynı bölüme düşer.
    List<AlertItem> dated =
        items.stream().filter(item -> item.category() == AlertCategory.ASSET_ITEM).toList();
    // P7-B4: indirimli ödeme günü 3 gün içinde olan ödenmemiş cezalar aynı bölüme düşer.
    List<DiscountReminder> fines = incidents.discountReminders(today, filter);
    if (reminders.isEmpty() && fines.isEmpty() && dated.isEmpty()) {
      return Optional.empty();
    }
    String datedTitle = "%d demirbaş kaleminin tarihi yaklaşıyor".formatted(dated.size());
    long overdue = reminders.stream().filter(FleetDigestSection::overdue).count();
    String fineTitle = "%d cezanın indirimli ödeme günü yaklaşıyor".formatted(fines.size());
    String title;
    if (reminders.isEmpty() && fines.isEmpty()) {
      title = "Filo hatırlatması: " + datedTitle;
    } else if (reminders.isEmpty()) {
      title = "Filo hatırlatması: " + fineTitle + (dated.isEmpty() ? "" : " · " + datedTitle);
    } else {
      title =
          overdue > 0
              ? "Filo hatırlatması: %d kayıt, %d tanesinin süresi geçti"
                  .formatted(reminders.size(), overdue)
              : "Filo hatırlatması: %d kayıt yaklaşıyor".formatted(reminders.size());
      if (!fines.isEmpty()) {
        title += " · " + fineTitle;
      }
      if (!dated.isEmpty()) {
        title += " · " + datedTitle;
      }
    }
    List<String> lines = new ArrayList<>();
    reminders.forEach(
        reminder ->
            lines.add(
                reminder.subjectName()
                    + " — "
                    + describe(reminder)
                    + (overdue(reminder) ? " (SÜRESİ GEÇTİ)" : "")));
    fines.forEach(
        fine ->
            lines.add(
                fine.plate()
                    + " — "
                    + fine.type().label()
                    + ", indirimli ödeme son günü "
                    + DATE.format(fine.deadline())
                    + (fine.driverName() == null ? "" : " (" + fine.driverName() + ")")));
    dated.forEach(
        item ->
            lines.add(
                item.subjectName()
                    + " — demirbaş, bitiş "
                    + DATE.format(item.dueDate())
                    + (overdue(item) ? " (SÜRESİ GEÇTİ)" : "")));
    return Optional.of(new Content(title, lines, "/fleet"));
  }

  private static boolean overdue(AlertItem item) {
    return item.severity() == AlertSeverity.OVERDUE;
  }

  private static String describe(AlertItem item) {
    return switch (item.category()) {
      case VEHICLE_DOCUMENT, DRIVER_DOCUMENT ->
          DOC_LABELS.getOrDefault(DocumentType.valueOf(item.code()), item.code())
              + ", bitiş "
              + DATE.format(item.dueDate());
      case PERSONNEL_DOCUMENT ->
          (item.label() == null ? item.code() : item.label())
              + ", bitiş "
              + DATE.format(item.dueDate());
      case POLICY -> policyLabel(item.code()) + ", bitiş " + DATE.format(item.dueDate());
      default ->
          item.dueDate() != null
              ? "Bakım, tarih " + DATE.format(item.dueDate())
              : "Bakım, %s km (şu an %s km)"
                  .formatted(
                      item.dueKm().toPlainString(), AlertService.currentKm(item).toPlainString());
    };
  }

  private static String policyLabel(String code) {
    try {
      return PolicyType.valueOf(code).label();
    } catch (IllegalArgumentException unknown) {
      return code;
    }
  }
}
