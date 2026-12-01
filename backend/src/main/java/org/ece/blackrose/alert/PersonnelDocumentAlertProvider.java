package org.ece.blackrose.alert;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.ece.blackrose.alert.AlertContext.Subject;
import org.ece.blackrose.alert.AlertDtos.AlertItem;
import org.ece.blackrose.alert.AlertTypes.AlertCategory;
import org.ece.blackrose.alert.AlertTypes.AlertSeverity;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.DriverDocument;
import org.ece.blackrose.fleet.domain.PersonnelDocumentType;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverDocumentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.PersonnelDocumentTypeRepository;
import org.springframework.stereotype.Component;

/**
 * Sürücünün personel belge tipleri (firmanın tanımladığı türler, 2.9): etkin türün son bitişi ve
 * zorunlu türde hiç belge yoksa MISSING (eksik kuralıyla aynı). Süresiz belgesi olan tür uyarı
 * üretmez. Yaklaşan eşiği türün uyarı günü, tanımsızsa firma hatırlatma günü. İki sorgu.
 */
@Component
class PersonnelDocumentAlertProvider implements AlertProvider {

  private final PersonnelDocumentTypeRepository types;
  private final DriverDocumentRepository documents;

  PersonnelDocumentAlertProvider(
      PersonnelDocumentTypeRepository types, DriverDocumentRepository documents) {
    this.types = types;
    this.documents = documents;
  }

  /** Sürücü ve tür başına durum: hiç belge yok, süresiz belge var ya da en geç bitiş. */
  private record Latest(boolean openEnded, LocalDate expiresOn) {}

  @Override
  public List<AlertItem> alerts(AlertContext context) {
    if (context.drivers().isEmpty()) {
      return List.of();
    }
    List<PersonnelDocumentType> active = types.findByActiveTrueOrderByNameAsc();
    if (active.isEmpty()) {
      return List.of();
    }
    Map<String, Latest> latest = new HashMap<>();
    for (DriverDocument document : documents.findByDriverIdIn(context.drivers().keySet())) {
      latest.merge(
          document.getDriverId() + ":" + document.getDocumentTypeId(),
          new Latest(document.getExpiresOn() == null, document.getExpiresOn()),
          PersonnelDocumentAlertProvider::later);
    }
    List<AlertItem> items = new ArrayList<>();
    for (Driver driver : context.drivers().values()) {
      Subject subject = Subject.of(driver);
      for (PersonnelDocumentType type : active) {
        add(items, context, subject, type, latest.get(driver.getId() + ":" + type.getId()));
      }
    }
    return items;
  }

  private static void add(
      List<AlertItem> items,
      AlertContext context,
      Subject subject,
      PersonnelDocumentType type,
      Latest latest) {
    if (latest == null) {
      if (type.isRequired()) {
        items.add(
            AlertContext.undated(
                AlertCategory.PERSONNEL_DOCUMENT,
                AlertSeverity.MISSING,
                subject,
                type.getCode(),
                type.getName(),
                null,
                null));
      }
      return;
    }
    if (latest.openEnded()) {
      return;
    }
    int upcoming = type.getWarningDays() > 0 ? type.getWarningDays() : context.window();
    AlertSeverity severity = context.byDate(latest.expiresOn(), upcoming);
    if (severity != null) {
      items.add(
          context.dated(
              AlertCategory.PERSONNEL_DOCUMENT,
              severity,
              subject,
              type.getCode(),
              type.getName(),
              latest.expiresOn()));
    }
  }

  private static Latest later(Latest a, Latest b) {
    if (a.openEnded() || b.openEnded()) {
      return new Latest(true, null);
    }
    return a.expiresOn().isAfter(b.expiresOn()) ? a : b;
  }
}
