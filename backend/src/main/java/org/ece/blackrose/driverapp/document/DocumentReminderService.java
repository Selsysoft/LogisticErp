package org.ece.blackrose.driverapp.document;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.driverapp.document.DocumentSubmissionService.ExpiryState;
import org.ece.blackrose.fleet.domain.ComplianceDocument;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.DriverDocument;
import org.ece.blackrose.fleet.domain.FleetTypes.SubjectType;
import org.ece.blackrose.fleet.domain.PersonnelDocumentType;
import org.ece.blackrose.fleet.repository.FleetRepositories.ComplianceDocumentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverDocumentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.PersonnelDocumentTypeRepository;
import org.ece.blackrose.notification.push.AppNotification;
import org.ece.blackrose.notification.push.AppNotifier;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Belge süresi hatırlatması (sofor.md SFR-F08-004, SFR-052 a): hesabı olan her şoförün geçerli
 * belgesi uyarı penceresine girince bir kez push. Personel evrakında türün {@code warning_days}
 * değeri, uygunluk belgesinde firma ayarı {@code reminderDays} (F00-004). Belge ve bitiş tarihi
 * başına tek kayıt ({@code driver_document_reminder}); yenilenen belge yeni bitişle yeniden
 * hatırlatılır. Süresi dolmuş belge için hatırlatma pencerede gönderilmediyse bir kez gider.
 */
@Service
public class DocumentReminderService {

  @PersistenceContext private EntityManager entityManager;
  private final DriverRepository drivers;
  private final ComplianceDocumentRepository compliance;
  private final DriverDocumentRepository personnel;
  private final PersonnelDocumentTypeRepository personnelTypes;
  private final DocumentSubmissionService documents;
  private final AppNotifier notifier;
  private final TenantClock clock;

  public DocumentReminderService(
      DriverRepository drivers,
      ComplianceDocumentRepository compliance,
      DriverDocumentRepository personnel,
      PersonnelDocumentTypeRepository personnelTypes,
      DocumentSubmissionService documents,
      AppNotifier notifier,
      TenantClock clock) {
    this.drivers = drivers;
    this.compliance = compliance;
    this.personnel = personnel;
    this.personnelTypes = personnelTypes;
    this.documents = documents;
    this.notifier = notifier;
    this.clock = clock;
  }

  /** Geçerli kiracıda gönderilen hatırlatma sayısı. */
  @Transactional
  public int remindAll() {
    LocalDate today = clock.today();
    int complianceDays = documents.complianceReminderDays();
    Map<UUID, PersonnelDocumentType> types =
        personnelTypes.findAll().stream()
            .collect(Collectors.toMap(PersonnelDocumentType::getId, Function.identity()));
    List<Driver> linked = drivers.findAll().stream().filter(d -> d.getUserId() != null).toList();
    if (linked.isEmpty()) {
      return 0;
    }
    Map<UUID, Driver> byId =
        linked.stream().collect(Collectors.toMap(Driver::getId, Function.identity()));
    int sent = 0;

    Map<String, ComplianceDocument> currentCompliance = new LinkedHashMap<>();
    for (ComplianceDocument doc :
        compliance.findBySubjectTypeAndSubjectIdIn(SubjectType.DRIVER, byId.keySet())) {
      currentCompliance.merge(
          doc.getSubjectId() + ":" + doc.getDocType(),
          doc,
          (a, b) -> a.getExpiresOn().isBefore(b.getExpiresOn()) ? b : a);
    }
    for (ComplianceDocument doc : currentCompliance.values()) {
      ExpiryState state =
          DocumentSubmissionService.state(doc.getExpiresOn(), complianceDays, today);
      if (due(state) && mark("COMPLIANCE", doc.getId(), doc.getExpiresOn())) {
        notify(
            byId.get(doc.getSubjectId()),
            DocumentSubmissionService.complianceLabel(doc.getDocType()),
            doc.getExpiresOn(),
            state,
            doc.getId());
        sent++;
      }
    }

    Map<String, DriverDocument> currentPersonnel = new LinkedHashMap<>();
    for (DriverDocument doc : personnel.findByDriverIdIn(byId.keySet())) {
      if (doc.getExpiresOn() == null) {
        continue;
      }
      currentPersonnel.merge(
          doc.getDriverId() + ":" + doc.getDocumentTypeId(),
          doc,
          (a, b) -> a.getExpiresOn().isBefore(b.getExpiresOn()) ? b : a);
    }
    for (DriverDocument doc : currentPersonnel.values()) {
      PersonnelDocumentType type = types.get(doc.getDocumentTypeId());
      if (type == null || !type.isActive() || !type.isHasExpiry()) {
        continue;
      }
      ExpiryState state =
          DocumentSubmissionService.state(doc.getExpiresOn(), type.getWarningDays(), today);
      if (due(state) && mark("PERSONNEL", doc.getId(), doc.getExpiresOn())) {
        notify(byId.get(doc.getDriverId()), type.getName(), doc.getExpiresOn(), state, doc.getId());
        sent++;
      }
    }
    return sent;
  }

  private static boolean due(ExpiryState state) {
    return state == ExpiryState.EXPIRING || state == ExpiryState.EXPIRED;
  }

  /** İlk kez işaretlendiyse true; aynı belge ve bitiş için tekrar göndermez. */
  private boolean mark(String source, UUID documentId, LocalDate expiresOn) {
    return entityManager
            .createNativeQuery(
                "insert into driver_document_reminder (source, document_id, expires_on, sent_at)"
                    + " values (:s, :d, :e, :at) on conflict do nothing")
            .setParameter("s", source)
            .setParameter("d", documentId)
            .setParameter("e", expiresOn)
            .setParameter("at", Instant.now())
            .executeUpdate()
        == 1;
  }

  private void notify(
      Driver driver, String name, LocalDate expiresOn, ExpiryState state, UUID documentId) {
    String date = expiresOn.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy"));
    String text =
        state == ExpiryState.EXPIRED
            ? name
                + " belgenizin süresi "
                + date
                + " tarihinde doldu. Yenisini Evraklarım'dan yükleyin."
            : name
                + " belgenizin süresi "
                + date
                + " tarihinde doluyor. Yenisini Evraklarım'dan yükleyin.";
    notifier.notify(
        new AppNotifier.Notice(
            driver.getUserId(),
            AppNotification.Kind.DOCUMENT_EXPIRY,
            "Belge süresi",
            text,
            "/hesabim/evraklarim",
            "DRIVER_DOCUMENT",
            documentId,
            state == ExpiryState.EXPIRED));
  }
}
