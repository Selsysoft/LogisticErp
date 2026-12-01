package org.ece.blackrose.alert;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.alert.AlertContext.Subject;
import org.ece.blackrose.alert.AlertDtos.AlertItem;
import org.ece.blackrose.alert.AlertTypes.AlertCategory;
import org.ece.blackrose.alert.AlertTypes.AlertSeverity;
import org.ece.blackrose.fleet.domain.ComplianceDocument;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;
import org.ece.blackrose.fleet.domain.FleetTypes.Ownership;
import org.ece.blackrose.fleet.domain.FleetTypes.SubjectType;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.repository.FleetRepositories.ComplianceDocumentRepository;
import org.springframework.stereotype.Component;

/**
 * Araç, dorse ve sürücü uyum belgeleri: her konu ve tür için son belgenin bitişi ve zorunlu kümede
 * hiç belgesi olmayan tür (MISSING). Zorunlu küme eksik kuralıyla ({@code CompletenessRules})
 * aynıdır: araç kendi kümesini, dorse dorse kümesini ({@code requiredForVehicle}), sürücü sürücü
 * kümesini alır; taşeron aracında eksik aranmaz. Poliçenin yenilediği belge (trafik, kasko, CMR)
 * burada sayılır, poliçe sağlayıcısı onu tekrar saymaz. Tek sorgu.
 */
@Component
class ComplianceAlertProvider implements AlertProvider {

  private final ComplianceDocumentRepository documents;

  ComplianceAlertProvider(ComplianceDocumentRepository documents) {
    this.documents = documents;
  }

  @Override
  public List<AlertItem> alerts(AlertContext context) {
    Map<UUID, Set<DocumentType>> present = new HashMap<>();
    List<AlertItem> items = new ArrayList<>();
    for (ComplianceDocument document : documents.latestExpiringBy(ComplianceDocument.OPEN_ENDED)) {
      Subject subject = subjectOf(document, context);
      if (subject == null) {
        continue;
      }
      present
          .computeIfAbsent(subject.id(), id -> EnumSet.noneOf(DocumentType.class))
          .add(document.getDocType());
      AlertSeverity severity =
          document.isOpenEnded() ? null : context.byDate(document.getExpiresOn());
      if (severity != null) {
        items.add(
            context.dated(
                categoryOf(document.getSubjectType()),
                severity,
                subject,
                document.getDocType().name(),
                null,
                document.getExpiresOn()));
      }
    }
    for (Vehicle vehicle : context.vehicles().values()) {
      if (vehicle.getOwnership() != Ownership.SUBCONTRACTED) {
        missing(
            items,
            AlertCategory.VEHICLE_DOCUMENT,
            Subject.of(vehicle),
            context.settings().requiredForVehicle(vehicle.getKind()),
            present.get(vehicle.getId()));
      }
    }
    for (Driver driver : context.drivers().values()) {
      missing(
          items,
          AlertCategory.DRIVER_DOCUMENT,
          Subject.of(driver),
          context.settings().getRequiredDriverDocuments(),
          present.get(driver.getId()));
    }
    return items;
  }

  private static void missing(
      List<AlertItem> items,
      AlertCategory category,
      Subject subject,
      Set<DocumentType> required,
      Set<DocumentType> present) {
    required.stream()
        .filter(type -> present == null || !present.contains(type))
        .sorted()
        .forEach(
            type ->
                items.add(
                    AlertContext.undated(
                        category, AlertSeverity.MISSING, subject, type.name(), null, null, null)));
  }

  private static Subject subjectOf(ComplianceDocument document, AlertContext context) {
    if (document.getSubjectType() == SubjectType.VEHICLE) {
      Vehicle vehicle = context.vehicles().get(document.getSubjectId());
      return vehicle == null ? null : Subject.of(vehicle);
    }
    Driver driver = context.drivers().get(document.getSubjectId());
    return driver == null ? null : Subject.of(driver);
  }

  private static AlertCategory categoryOf(SubjectType type) {
    return type == SubjectType.VEHICLE
        ? AlertCategory.VEHICLE_DOCUMENT
        : AlertCategory.DRIVER_DOCUMENT;
  }
}
