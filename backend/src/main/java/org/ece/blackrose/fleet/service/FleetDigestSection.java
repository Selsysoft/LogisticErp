package org.ece.blackrose.fleet.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.ece.blackrose.fleet.asset.FleetAssetService;
import org.ece.blackrose.fleet.asset.FleetAssetService.AssetReminder;
import org.ece.blackrose.fleet.domain.FleetSettings;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;
import org.ece.blackrose.fleet.incident.FleetIncidentService;
import org.ece.blackrose.fleet.incident.FleetIncidentService.DiscountReminder;
import org.ece.blackrose.fleet.repository.FleetRepositories.FleetSettingsRepository;
import org.ece.blackrose.fleet.web.FleetDtos.ReminderResponse;
import org.ece.blackrose.notification.DigestSection;
import org.ece.blackrose.notification.NotificationTopic;
import org.ece.blackrose.organization.BranchFilter;
import org.springframework.stereotype.Component;

/** Belge bitişi ve bakım hatırlatmaları. Firma filo ayarından kapatabilir. */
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
          Map.entry(DocumentType.REGISTRATION, "Ruhsat"));

  private final FleetSettingsRepository settings;
  private final FleetInsightService insights;
  private final FleetIncidentService incidents;
  private final FleetAssetService assets;

  public FleetDigestSection(
      FleetSettingsRepository settings,
      FleetInsightService insights,
      FleetIncidentService incidents,
      FleetAssetService assets) {
    this.assets = assets;
    this.settings = settings;
    this.insights = insights;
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
    List<ReminderResponse> reminders =
        insights.reminders(
            today, null, filter.allBranches() ? null : Set.copyOf(filter.branchIds()));
    // P7-B4: indirimli ödeme günü 3 gün içinde olan ödenmemiş cezalar aynı bölüme düşer.
    List<DiscountReminder> fines = incidents.discountReminders(today, filter);
    // P11-B2: yangın tüpü, takograf kartı gibi tarihli demirbaş kalemleri aynı bölüme düşer.
    List<AssetReminder> dated =
        assets.reminders(
            today,
            settings.findById(FleetSettings.SINGLETON_ID).orElseThrow().getReminderDays(),
            filter);
    if (reminders.isEmpty() && fines.isEmpty() && dated.isEmpty()) {
      return Optional.empty();
    }
    String datedTitle = "%d demirbaş kaleminin tarihi yaklaşıyor".formatted(dated.size());
    long overdue = reminders.stream().filter(ReminderResponse::overdue).count();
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
                    + (reminder.overdue() ? " (SÜRESİ GEÇTİ)" : "")));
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
                item.name()
                    + (item.serialNo() == null ? "" : " (" + item.serialNo() + ")")
                    + " — demirbaş, bitiş "
                    + DATE.format(item.endDate())
                    + (item.overdue() ? " (SÜRESİ GEÇTİ)" : "")));
    return Optional.of(new Content(title, lines, "/fleet"));
  }

  private static String describe(ReminderResponse reminder) {
    return switch (reminder.type()) {
      case DOCUMENT ->
          DOC_LABELS.getOrDefault(reminder.docType(), String.valueOf(reminder.docType()))
              + ", bitiş "
              + DATE.format(reminder.dueDate());
      case MAINTENANCE_DATE -> "Bakım, tarih " + DATE.format(reminder.dueDate());
      case MAINTENANCE_KM ->
          "Bakım, %s km (şu an %s km)"
              .formatted(reminder.dueKm().toPlainString(), reminder.currentKm().toPlainString());
    };
  }
}
