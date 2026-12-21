package org.ece.blackrose.driverapp.document;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.driverapp.chat.DriverMessage.ContextType;
import org.ece.blackrose.driverapp.chat.DriverMessage.Kind;
import org.ece.blackrose.driverapp.chat.DriverMessageService;
import org.ece.blackrose.files.FileService;
import org.ece.blackrose.fleet.domain.ComplianceDocument;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.DriverDocument;
import org.ece.blackrose.fleet.domain.FleetSettings;
import org.ece.blackrose.fleet.domain.FleetTypes;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;
import org.ece.blackrose.fleet.domain.FleetTypes.SubjectType;
import org.ece.blackrose.fleet.domain.PersonnelDocumentType;
import org.ece.blackrose.fleet.repository.FleetRepositories.ComplianceDocumentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverDocumentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.FleetSettingsRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.PersonnelDocumentTypeRepository;
import org.ece.blackrose.fleet.service.CurrentDriver;
import org.ece.blackrose.fleet.service.FleetRegistryService;
import org.ece.blackrose.fleet.service.PersonnelDocumentTypeService;
import org.ece.blackrose.fleet.web.FleetDtos.SaveDocumentRequest;
import org.ece.blackrose.fleet.web.FleetDtos.SaveDriverDocumentRequest;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.ece.blackrose.notification.push.AppNotification;
import org.ece.blackrose.notification.push.AppNotifier;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Evraklarım (sofor.md §17, SFR-F08-001…003, 005). İki belge sistemi birleştirilmez, yalnız tek
 * listede okunur: uygunluk belgesinin şoför türleri ve personel evrakı türleri. Şoför yükler →
 * başvuru (SUBMITTED, "incelemede"); FLEET_EDIT (Filo Müdürü; PATRON tüm izinlere sahip) onaylar ya
 * da gerekçeyle reddeder. Onay mevcut belge servisinin kurallarıyla yeni kayıt ekler; eskisi
 * silinmez. Süre durumu tarihten hesaplanır, saklanmaz.
 */
@Service
public class DocumentSubmissionService {

  static final String FILE_OWNER = "DRIVER_DOCUMENT";
  static final int MAX_FILES = 3;
  static final int MAX_FILE = 10 * 1024 * 1024;

  /** Şoföre ait uygunluk belgesi türleri (araç türleri hariç). */
  static final List<DocumentType> DRIVER_COMPLIANCE =
      java.util.Arrays.stream(DocumentType.values())
          .filter(type -> !FleetTypes.VEHICLE_DOCUMENTS.contains(type))
          .toList();

  public interface DocumentSubmissionRepository extends JpaRepository<DocumentSubmission, UUID> {
    Optional<DocumentSubmission> findByClientId(UUID clientId);

    List<DocumentSubmission> findByDriverIdOrderByCreatedAtDesc(UUID driverId);

    List<DocumentSubmission> findByStatusOrderByCreatedAtAsc(DocumentSubmission.Status status);

    List<DocumentSubmission> findTop200ByOrderByCreatedAtDesc();

    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from DocumentSubmission s where s.id = :id")
    Optional<DocumentSubmission> findForUpdate(@Param("id") UUID id);
  }

  /** Süre durumu; tarihten hesaplanır. */
  public enum ExpiryState {
    VALID,
    EXPIRING,
    EXPIRED,
    NO_EXPIRY,
    MISSING
  }

  public enum Source {
    COMPLIANCE,
    PERSONNEL
  }

  @Schema(name = "DocumentSubmissionResponse")
  public record SubmissionResponse(
      UUID id,
      UUID driverId,
      String driverName,
      Source source,
      String code,
      String name,
      boolean hasExpiry,
      String number,
      LocalDate issuedOn,
      LocalDate expiresOn,
      String note,
      DocumentSubmission.Status status,
      String decisionNote,
      Instant createdAt,
      Instant decidedAt,
      List<UUID> fileIds) {}

  /**
   * Evraklarım satırı: belge türü başına geçerli (en geç bitişli) belge ve son başvuru. {@code
   * name} personel evrakında tür adı; uygunluk belgesinde null (ön yüz {@code code}'dan
   * adlandırır).
   */
  @Schema(name = "MyDocumentRow")
  public record MyDocumentRow(
      Source source,
      String code,
      String name,
      UUID personnelTypeId,
      boolean hasExpiry,
      boolean required,
      int warningDays,
      UUID documentId,
      String number,
      LocalDate issuedOn,
      LocalDate expiresOn,
      ExpiryState state,
      SubmissionResponse latest) {}

  @Schema(name = "DocumentDecisionBody")
  public record DecisionBody(
      @Size(max = 500) String note,
      @Size(max = 100) String number,
      LocalDate issuedOn,
      LocalDate expiresOn,
      Boolean clearIssuedOn,
      Boolean clearExpiresOn) {}

  @Schema(name = "DocumentRejectBody")
  public record RejectBody(@NotBlank @Size(max = 500) String note) {}

  @PersistenceContext private EntityManager entityManager;
  private final DocumentSubmissionRepository submissions;
  private final ComplianceDocumentRepository compliance;
  private final DriverDocumentRepository personnel;
  private final PersonnelDocumentTypeRepository personnelTypes;
  private final FleetSettingsRepository settings;
  private final DriverRepository drivers;
  private final CurrentDriver currentDriver;
  private final FleetRegistryService registry;
  private final PersonnelDocumentTypeService personnelService;
  private final FileService files;
  private final DriverMessageService chat;
  private final AppNotifier notifier;
  private final TenantClock clock;

  @SuppressWarnings("java:S107")
  public DocumentSubmissionService(
      DocumentSubmissionRepository submissions,
      ComplianceDocumentRepository compliance,
      DriverDocumentRepository personnel,
      PersonnelDocumentTypeRepository personnelTypes,
      FleetSettingsRepository settings,
      DriverRepository drivers,
      CurrentDriver currentDriver,
      FleetRegistryService registry,
      PersonnelDocumentTypeService personnelService,
      FileService files,
      DriverMessageService chat,
      AppNotifier notifier,
      TenantClock clock) {
    this.submissions = submissions;
    this.compliance = compliance;
    this.personnel = personnel;
    this.personnelTypes = personnelTypes;
    this.settings = settings;
    this.drivers = drivers;
    this.currentDriver = currentDriver;
    this.registry = registry;
    this.personnelService = personnelService;
    this.files = files;
    this.chat = chat;
    this.notifier = notifier;
    this.clock = clock;
  }

  // --- şoför

  /**
   * Tek liste (SFR-F08-001): şoför uygunluk türlerinin hepsi (eksikse MISSING), personel evrakında
   * zorunlu türler ile belgesi ya da başvurusu olanlar.
   */
  @Transactional(readOnly = true)
  public List<MyDocumentRow> mine() {
    Driver driver = currentDriver.require();
    LocalDate today = clock.today();
    int complianceDays = complianceReminderDays();
    List<DocumentSubmission> own = submissions.findByDriverIdOrderByCreatedAtDesc(driver.getId());
    Map<UUID, List<UUID>> fileIds = fileIds(own.stream().map(DocumentSubmission::getId).toList());
    Map<String, DocumentSubmission> latest = new HashMap<>();
    for (DocumentSubmission s : own) {
      latest.putIfAbsent(targetKey(s.getComplianceType(), s.getPersonnelTypeId()), s);
    }
    Map<UUID, PersonnelDocumentType> types =
        personnelTypes.findAll().stream()
            .collect(Collectors.toMap(PersonnelDocumentType::getId, Function.identity()));

    List<MyDocumentRow> rows = new ArrayList<>();
    Map<DocumentType, ComplianceDocument> current = new LinkedHashMap<>();
    for (ComplianceDocument doc :
        compliance.findBySubjectTypeAndSubjectIdOrderByExpiresOnDesc(
            SubjectType.DRIVER, driver.getId())) {
      current.putIfAbsent(doc.getDocType(), doc);
    }
    for (DocumentType type : DRIVER_COMPLIANCE) {
      ComplianceDocument doc = current.get(type);
      DocumentSubmission last = latest.get(targetKey(type, null));
      LocalDate expires = doc == null ? null : doc.getDisplayExpiresOn();
      rows.add(
          new MyDocumentRow(
              Source.COMPLIANCE,
              type.name(),
              null,
              null,
              !FleetTypes.OPEN_ENDED_DOCUMENTS.contains(type),
              false,
              complianceDays,
              doc == null ? null : doc.getId(),
              doc == null ? null : doc.getNumber(),
              doc == null ? null : doc.getIssuedOn(),
              expires,
              doc == null ? ExpiryState.MISSING : state(expires, complianceDays, today),
              last == null ? null : response(last, driver, types, fileIds)));
    }
    Map<UUID, DriverDocument> currentPersonnel = new LinkedHashMap<>();
    for (DriverDocument doc : personnel.findByDriverIdOrderByCreatedAtDesc(driver.getId())) {
      currentPersonnel.merge(
          doc.getDocumentTypeId(),
          doc,
          (a, b) -> laterExpiry(a.getExpiresOn(), b.getExpiresOn()) ? a : b);
    }
    types.values().stream()
        .filter(PersonnelDocumentType::isActive)
        .filter(
            type ->
                type.isRequired()
                    || currentPersonnel.containsKey(type.getId())
                    || latest.containsKey(targetKey(null, type.getId())))
        .sorted(Comparator.comparing(PersonnelDocumentType::getName))
        .forEach(
            type -> {
              DriverDocument doc = currentPersonnel.get(type.getId());
              DocumentSubmission last = latest.get(targetKey(null, type.getId()));
              ExpiryState state =
                  doc == null
                      ? ExpiryState.MISSING
                      : type.isHasExpiry()
                          ? state(doc.getExpiresOn(), type.getWarningDays(), today)
                          : ExpiryState.NO_EXPIRY;
              rows.add(
                  new MyDocumentRow(
                      Source.PERSONNEL,
                      type.getCode(),
                      type.getName(),
                      type.getId(),
                      type.isHasExpiry(),
                      type.isRequired(),
                      type.getWarningDays(),
                      doc == null ? null : doc.getId(),
                      doc == null ? null : doc.getNumber(),
                      doc == null ? null : doc.getIssuedOn(),
                      doc == null ? null : doc.getExpiresOn(),
                      state,
                      last == null ? null : response(last, driver, types, fileIds)));
            });
    return rows;
  }

  /** Personel evrakı türleri: şoförün başvuru penceresinde seçebileceği etkin türler. */
  @Transactional(readOnly = true)
  public List<MyDocumentRow> submittableTypes() {
    currentDriver.require();
    List<MyDocumentRow> rows = new ArrayList<>();
    for (PersonnelDocumentType type : personnelTypes.findByActiveTrueOrderByNameAsc()) {
      rows.add(
          new MyDocumentRow(
              Source.PERSONNEL,
              type.getCode(),
              type.getName(),
              type.getId(),
              type.isHasExpiry(),
              type.isRequired(),
              type.getWarningDays(),
              null,
              null,
              null,
              null,
              ExpiryState.MISSING,
              null));
    }
    return rows;
  }

  /**
   * Başvuru (SFR-F08-002): en az bir, en çok üç dosya (JPEG/PNG/PDF); aynı türde bekleyen başvuru
   * varken yenisi 409 {@code DOCUMENT_SUBMISSION_OPEN}. Tarih kuralları onayda belge servisinde de
   * denetlenir; burada erken uyarı verilir.
   */
  @Transactional
  @SuppressWarnings("java:S107")
  public SubmissionResponse submit(
      UUID clientId,
      DocumentType complianceType,
      UUID personnelTypeId,
      String number,
      LocalDate issuedOn,
      LocalDate expiresOn,
      String note,
      List<MultipartFile> uploads) {
    Driver driver = currentDriver.require();
    Optional<DocumentSubmission> existing = submissions.findByClientId(clientId);
    if (existing.isPresent()) {
      if (!existing.get().getDriverId().equals(driver.getId())) {
        throw new BusinessException(
            HttpStatus.CONFLICT, "CLIENT_ID_CONFLICT", "İşlem kimliği başka bir kayda ait.");
      }
      return single(existing.get());
    }
    if ((complianceType == null) == (personnelTypeId == null)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "DOCUMENT_TARGET_INVALID",
          "Belge türü olarak ya uygunluk belgesi ya da personel evrakı seçin.");
    }
    if (complianceType != null && !DRIVER_COMPLIANCE.contains(complianceType)) {
      throw typeInvalid();
    }
    if (personnelTypeId != null
        && personnelTypes
            .findById(personnelTypeId)
            .filter(PersonnelDocumentType::isActive)
            .isEmpty()) {
      throw typeInvalid();
    }
    if (issuedOn != null && expiresOn != null && expiresOn.isBefore(issuedOn)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "DOCUMENT_DATES_INVALID",
          "Bitiş tarihi düzenleme tarihinden önce olamaz.");
    }
    List<MultipartFile> parts =
        uploads == null ? List.of() : uploads.stream().filter(u -> !u.isEmpty()).toList();
    if (parts.isEmpty()) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "FILE_REQUIRED", "Belgenin fotoğrafını ya da PDF'ini ekleyin.");
    }
    if (parts.size() > MAX_FILES) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "TOO_MANY_FILES", "En çok 3 dosya eklenebilir.");
    }
    String key = targetKey(complianceType, personnelTypeId);
    boolean open =
        submissions.findByDriverIdOrderByCreatedAtDesc(driver.getId()).stream()
            .anyMatch(
                s ->
                    s.getStatus() == DocumentSubmission.Status.SUBMITTED
                        && key.equals(targetKey(s.getComplianceType(), s.getPersonnelTypeId())));
    if (open) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "DOCUMENT_SUBMISSION_OPEN",
          "Bu belge için incelemede bir başvurunuz var.");
    }
    boolean openEnded = !hasExpiry(complianceType, personnelTypeId);
    LocalDate normalizedExpiresOn = openEnded ? null : expiresOn;
    DocumentSubmission submission =
        new DocumentSubmission(
            clientId,
            driver.getId(),
            complianceType,
            personnelTypeId,
            trim(number, 100),
            issuedOn,
            normalizedExpiresOn,
            trim(note, 500),
            Instant.now());
    submissions.saveAndFlush(submission);
    int seq = 1;
    for (MultipartFile part : parts) {
      UUID fileId = store(submission.getId(), part);
      entityManager
          .createNativeQuery(
              "insert into driver_document_submission_file (submission_id, seq, file_id)"
                  + " values (:s, :n, :f)")
          .setParameter("s", submission.getId())
          .setParameter("n", seq++)
          .setParameter("f", fileId)
          .executeUpdate();
    }
    chat.system(
        driver,
        driver.getUserId(),
        true,
        Kind.SYSTEM,
        "Belge yükledi: " + label(submission),
        null,
        ContextType.DRIVER_DOCUMENT,
        submission.getId());
    return single(submission);
  }

  /** Şoför kendi başvurusunun dosyasını açar; başkasınınki 404. */
  @Transactional(readOnly = true)
  public FileService.Download myFile(UUID submissionId, UUID fileId) {
    Driver driver = currentDriver.require();
    DocumentSubmission submission =
        submissions
            .findById(submissionId)
            .filter(s -> s.getDriverId().equals(driver.getId()))
            .orElseThrow(DocumentSubmissionService::notFound);
    if (!fileIds(List.of(submission.getId()))
        .getOrDefault(submission.getId(), List.of())
        .contains(fileId)) {
      throw notFound();
    }
    return files.openGenerated(fileId);
  }

  // --- ofis

  /** Şoför Masası kuyruğu (SFR-F08-005): {@code open} ise incelemedekiler, değilse son 200. */
  @Transactional(readOnly = true)
  public List<SubmissionResponse> list(boolean open) {
    List<DocumentSubmission> rows =
        open
            ? submissions.findByStatusOrderByCreatedAtAsc(DocumentSubmission.Status.SUBMITTED)
            : submissions.findTop200ByOrderByCreatedAtDesc();
    return responses(rows);
  }

  /**
   * Onay (SFR-F08-003): mevcut belge servisi (aynı tarih kuralları, iş yeri kapsamı) yeni kayıt
   * ekler; eskisi silinmez.
   */
  @Transactional
  public SubmissionResponse approve(UUID id, DecisionBody body) {
    DocumentSubmission submission = openSubmission(id);
    String note = body == null ? null : trim(body.note(), 500);
    if (body != null) {
      String nextNumber = body.number() != null ? trim(body.number(), 100) : submission.getNumber();
      LocalDate nextIssuedOn =
          Boolean.TRUE.equals(body.clearIssuedOn())
              ? null
              : (body.issuedOn() != null ? body.issuedOn() : submission.getIssuedOn());
      LocalDate nextExpiresOn =
          Boolean.TRUE.equals(body.clearExpiresOn())
              ? null
              : (body.expiresOn() != null ? body.expiresOn() : submission.getExpiresOn());
      if (nextIssuedOn != null && nextExpiresOn != null && nextExpiresOn.isBefore(nextIssuedOn)) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "DOCUMENT_DATES_INVALID",
            "Bitiş tarihi düzenleme tarihinden önce olamaz.");
      }
      submission.updateDetails(nextNumber, nextIssuedOn, nextExpiresOn, submission.getNote());
    }
    if (submission.getComplianceType() != null) {
      ComplianceDocument doc =
          registry.addDocument(
              SubjectType.DRIVER,
              submission.getDriverId(),
              new SaveDocumentRequest(
                  submission.getComplianceType(),
                  submission.getNumber(),
                  submission.getIssuedOn(),
                  submission.getExpiresOn()));
      submission.approveAsCompliance(doc.getId(), note, me(), Instant.now());
    } else {
      UUID documentId =
          personnelService
              .addDocument(
                  submission.getDriverId(),
                  new SaveDriverDocumentRequest(
                      submission.getPersonnelTypeId(),
                      submission.getNumber(),
                      submission.getIssuedOn(),
                      submission.getExpiresOn(),
                      submission.getNote()))
              .id();
      submission.approveAsPersonnel(documentId, note, me(), Instant.now());
    }
    tellDriver(submission, "Belgeniz onaylandı", label(submission) + " onaylandı.");
    return single(submission);
  }

  @Transactional
  public SubmissionResponse reject(UUID id, RejectBody body) {
    DocumentSubmission submission = openSubmission(id);
    submission.reject(body.note().strip(), me(), Instant.now());
    tellDriver(
        submission,
        "Belgeniz reddedildi",
        label(submission) + " reddedildi: " + submission.getDecisionNote());
    return single(submission);
  }

  // --- yardımcılar

  static ExpiryState state(LocalDate expiresOn, int warningDays, LocalDate today) {
    if (expiresOn == null || ComplianceDocument.OPEN_ENDED.equals(expiresOn)) {
      return ExpiryState.NO_EXPIRY;
    }
    if (expiresOn.isBefore(today)) {
      return ExpiryState.EXPIRED;
    }
    return expiresOn.isAfter(today.plusDays(Math.max(warningDays, 0)))
        ? ExpiryState.VALID
        : ExpiryState.EXPIRING;
  }

  int complianceReminderDays() {
    return settings
        .findById(FleetSettings.SINGLETON_ID)
        .map(FleetSettings::getReminderDays)
        .orElse(30);
  }

  private DocumentSubmission openSubmission(UUID id) {
    DocumentSubmission submission =
        submissions.findForUpdate(id).orElseThrow(DocumentSubmissionService::notFound);
    if (submission.getStatus() != DocumentSubmission.Status.SUBMITTED) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "DOCUMENT_SUBMISSION_DECIDED", "Başvuru zaten sonuçlandı.");
    }
    return submission;
  }

  private void tellDriver(DocumentSubmission submission, String title, String text) {
    Driver driver = drivers.findById(submission.getDriverId()).orElseThrow();
    chat.system(
        driver,
        me(),
        false,
        Kind.SYSTEM,
        text,
        null,
        ContextType.DRIVER_DOCUMENT,
        submission.getId());
    if (driver.getUserId() != null) {
      notifier.notify(
          new AppNotifier.Notice(
              driver.getUserId(),
              AppNotification.Kind.DOCUMENT_DECISION,
              title,
              text,
              "/hesabim/evraklarim",
              "DRIVER_DOCUMENT",
              submission.getId(),
              false));
    }
  }

  private UUID store(UUID submissionId, MultipartFile upload) {
    try {
      byte[] content = upload.getBytes();
      if (content.length > MAX_FILE) {
        throw new BusinessException(
            HttpStatus.PAYLOAD_TOO_LARGE, "FILE_TOO_LARGE", "Dosya en çok 10 MB olabilir.");
      }
      String type = DriverMessageService.sniff(content);
      String extension = type.endsWith("pdf") ? "pdf" : type.endsWith("png") ? "png" : "jpg";
      String name =
          "evrak-%s.%s".formatted(UUID.randomUUID().toString().substring(0, 8), extension);
      return files.storeSubmitted(FILE_OWNER, submissionId, name, type, content).getId();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @SuppressWarnings("unchecked")
  private Map<UUID, List<UUID>> fileIds(Collection<UUID> ids) {
    Map<UUID, List<UUID>> out = new HashMap<>();
    if (ids.isEmpty()) {
      return out;
    }
    List<Object[]> rows =
        entityManager
            .createNativeQuery(
                "select submission_id, file_id from driver_document_submission_file"
                    + " where submission_id in (:ids) order by submission_id, seq")
            .setParameter("ids", ids)
            .getResultList();
    for (Object[] r : rows) {
      out.computeIfAbsent((UUID) r[0], k -> new ArrayList<>()).add((UUID) r[1]);
    }
    return out;
  }

  private SubmissionResponse single(DocumentSubmission submission) {
    return responses(List.of(submission)).get(0);
  }

  private List<SubmissionResponse> responses(List<DocumentSubmission> rows) {
    if (rows.isEmpty()) {
      return List.of();
    }
    Map<UUID, Driver> people =
        drivers.findAllById(rows.stream().map(DocumentSubmission::getDriverId).toList()).stream()
            .collect(Collectors.toMap(Driver::getId, Function.identity()));
    Map<UUID, PersonnelDocumentType> types =
        personnelTypes.findAll().stream()
            .collect(Collectors.toMap(PersonnelDocumentType::getId, Function.identity()));
    Map<UUID, List<UUID>> fileIds = fileIds(rows.stream().map(DocumentSubmission::getId).toList());
    return rows.stream()
        .map(s -> response(s, people.get(s.getDriverId()), types, fileIds))
        .toList();
  }

  private static SubmissionResponse response(
      DocumentSubmission s,
      Driver driver,
      Map<UUID, PersonnelDocumentType> types,
      Map<UUID, List<UUID>> fileIds) {
    PersonnelDocumentType type =
        s.getPersonnelTypeId() == null ? null : types.get(s.getPersonnelTypeId());
    boolean hasExpiry =
        s.getComplianceType() != null
            ? !FleetTypes.OPEN_ENDED_DOCUMENTS.contains(s.getComplianceType())
            : type == null || type.isHasExpiry();
    return new SubmissionResponse(
        s.getId(),
        s.getDriverId(),
        driver == null ? null : driver.getFullName(),
        s.getComplianceType() != null ? Source.COMPLIANCE : Source.PERSONNEL,
        s.getComplianceType() != null
            ? s.getComplianceType().name()
            : type == null ? null : type.getCode(),
        type == null ? null : type.getName(),
        hasExpiry,
        s.getNumber(),
        s.getIssuedOn(),
        s.getExpiresOn(),
        s.getNote(),
        s.getStatus(),
        s.getDecisionNote(),
        s.getCreatedAt(),
        s.getDecidedAt(),
        fileIds.getOrDefault(s.getId(), List.of()));
  }

  private boolean hasExpiry(DocumentType complianceType, UUID personnelTypeId) {
    if (complianceType != null) {
      return !FleetTypes.OPEN_ENDED_DOCUMENTS.contains(complianceType);
    }
    return personnelTypes
        .findById(personnelTypeId)
        .map(PersonnelDocumentType::isHasExpiry)
        .orElse(true);
  }

  private String label(DocumentSubmission s) {
    if (s.getComplianceType() != null) {
      return complianceLabel(s.getComplianceType());
    }
    return personnelTypes
        .findById(s.getPersonnelTypeId())
        .map(PersonnelDocumentType::getName)
        .orElse("Belge");
  }

  static String complianceLabel(DocumentType type) {
    return switch (type) {
      case LICENSE -> "Ehliyet";
      case SRC -> "SRC belgesi";
      case PSYCHOTECHNIC -> "Psikoteknik";
      case DRIVER_ADR -> "ADR (sürücü)";
      case HEALTH -> "Sağlık raporu";
      default -> type.name();
    };
  }

  private static String targetKey(DocumentType compliance, UUID personnelType) {
    return compliance != null ? "C:" + compliance.name() : "P:" + personnelType;
  }

  private static boolean laterExpiry(LocalDate a, LocalDate b) {
    if (a == null) {
      return true;
    }
    return b != null && !a.isBefore(b);
  }

  private static BusinessException typeInvalid() {
    return new BusinessException(
        HttpStatus.UNPROCESSABLE_ENTITY,
        "DOCUMENT_TYPE_INVALID",
        "Belge türü bulunamadı ya da pasif.");
  }

  private static BusinessException notFound() {
    return new BusinessException(
        HttpStatus.NOT_FOUND, "DOCUMENT_SUBMISSION_NOT_FOUND", "Başvuru bulunamadı.");
  }

  private static UUID me() {
    return AuthenticatedUser.require().id();
  }

  private static String trim(String text, int max) {
    if (text == null || text.isBlank()) {
      return null;
    }
    String value = text.strip();
    return value.length() <= max ? value : value.substring(0, max);
  }
}
