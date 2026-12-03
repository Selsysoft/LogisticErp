package org.ece.blackrose.fleet.service;

import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.DriverDocument;
import org.ece.blackrose.fleet.domain.PersonnelDocumentType;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverDocumentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.PersonnelDocumentTypeRepository;
import org.ece.blackrose.fleet.web.FleetDtos.CreatePersonnelDocumentTypeRequest;
import org.ece.blackrose.fleet.web.FleetDtos.DriverDocumentResponse;
import org.ece.blackrose.fleet.web.FleetDtos.SaveDriverDocumentRequest;
import org.ece.blackrose.fleet.web.FleetDtos.UpdatePersonnelDocumentTypeRequest;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DA-2 2.9: kullanıcı tanımlı personel belge tipi ve sürücünün bu tiplere bağlı belgeleri. Tip
 * tanımı kiracı geneli ayardır (LIMITED kullanıcıya kapalı); sürücü belgesi sürücünün iş yeri
 * kapsamına tabidir. Silme yok: {@code deleted = true} + denetim olayı.
 */
@Service
public class PersonnelDocumentTypeService {

  private static final String SETTINGS = "PERSONNEL_DOCUMENT_TYPES";

  private final PersonnelDocumentTypeRepository types;
  private final DriverDocumentRepository documents;
  private final DriverRepository drivers;
  private final BranchScopeService scope;
  private final AuditService audit;
  private final TenantClock clock;

  public PersonnelDocumentTypeService(
      PersonnelDocumentTypeRepository types,
      DriverDocumentRepository documents,
      DriverRepository drivers,
      BranchScopeService scope,
      AuditService audit,
      TenantClock clock) {
    this.types = types;
    this.documents = documents;
    this.drivers = drivers;
    this.scope = scope;
    this.audit = audit;
    this.clock = clock;
  }

  // --- belge tipi

  @Transactional(readOnly = true)
  public List<PersonnelDocumentType> list(boolean activeOnly) {
    return activeOnly ? types.findByActiveTrueOrderByNameAsc() : types.findAllByOrderByNameAsc();
  }

  @Transactional
  public PersonnelDocumentType create(CreatePersonnelDocumentTypeRequest request) {
    scope.requireAll(SETTINGS);
    if (types.findByCode(request.code()).isPresent()) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "DOCUMENT_TYPE_CODE_TAKEN", "Bu belge tipi kodu kullanımda.");
    }
    String name = request.name().trim();
    if (types.existsByNameIgnoreCase(name)) {
      throw nameTaken();
    }
    PersonnelDocumentType type =
        types.save(
            new PersonnelDocumentType(
                request.code(),
                name,
                request.hasExpiry(),
                request.warningDays(),
                request.required(),
                request.driverOnly()));
    type.updateInternational(
        Boolean.TRUE.equals(request.requiredInternational()), request.internationalCountries());
    audit.record(
        AuditEvent.PERSONNEL_DOCUMENT_TYPE_SAVED, target(type), "CREATE:" + type.getCode());
    return type;
  }

  @Transactional
  public PersonnelDocumentType update(UUID id, UpdatePersonnelDocumentTypeRequest request) {
    scope.requireAll(SETTINGS);
    PersonnelDocumentType type = findType(id);
    String name = request.name().trim();
    if (types.existsByNameIgnoreCaseAndIdNot(name, id)) {
      throw nameTaken();
    }
    type.update(
        name,
        request.hasExpiry(),
        request.warningDays(),
        request.required(),
        request.driverOnly(),
        request.active());
    type.updateInternational(
        Boolean.TRUE.equals(request.requiredInternational()), request.internationalCountries());
    audit.record(
        AuditEvent.PERSONNEL_DOCUMENT_TYPE_SAVED, target(type), "UPDATE:" + type.getCode());
    return type;
  }

  /** Belgesi olan tip silinmez (pasifleştirilir); kullanılmayan tip silinmiş işaretlenir. */
  @Transactional
  public void delete(UUID id) {
    scope.requireAll(SETTINGS);
    PersonnelDocumentType type = findType(id);
    if (documents.existsByDocumentTypeId(id)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "DOCUMENT_TYPE_IN_USE",
          "Bu tipte belge kayıtlı; silmek yerine pasifleştirin.");
    }
    type.markDeleted();
    audit.record(AuditEvent.PERSONNEL_DOCUMENT_TYPE_DELETED, target(type), type.getCode());
  }

  // --- sürücü belgesi

  @Transactional(readOnly = true)
  public List<DriverDocumentResponse> driverDocuments(UUID driverId) {
    visibleDriver(driverId);
    Map<UUID, PersonnelDocumentType> byId = typesById();
    return documents.findByDriverIdOrderByCreatedAtDesc(driverId).stream()
        .map(document -> toResponse(document, byId.get(document.getDocumentTypeId())))
        .toList();
  }

  @Transactional
  public DriverDocumentResponse addDocument(UUID driverId, SaveDriverDocumentRequest request) {
    visibleDriver(driverId);
    PersonnelDocumentType type = validate(request);
    DriverDocument document =
        documents.save(
            new DriverDocument(
                driverId,
                type.getId(),
                blankToNull(request.number()),
                request.issuedOn(),
                request.expiresOn(),
                blankToNull(request.note())));
    return toResponse(document, type);
  }

  /** Belgenin sürücüsü ve tipi değişmez; tip yanlışsa belge silinip yenisi girilir. */
  @Transactional
  public DriverDocumentResponse updateDocument(UUID id, SaveDriverDocumentRequest request) {
    DriverDocument document = findDocument(id);
    if (!document.getDocumentTypeId().equals(request.documentTypeId())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "DOCUMENT_TYPE_CHANGE_NOT_ALLOWED",
          "Belgenin tipi değiştirilemez.");
    }
    PersonnelDocumentType type = validate(request);
    document.update(
        blankToNull(request.number()),
        request.issuedOn(),
        request.expiresOn(),
        blankToNull(request.note()));
    return toResponse(document, type);
  }

  @Transactional
  public void deleteDocument(UUID id) {
    DriverDocument document = findDocument(id);
    document.markDeleted();
    audit.record(
        AuditEvent.DRIVER_DOCUMENT_DELETED,
        "DRIVER_DOCUMENT:" + id,
        "DRIVER:" + document.getDriverId());
  }

  /**
   * Eksik belge rozeti: etkin ve zorunlu tiplerden, sürücünün bugün geçerli (süresiz ya da bitişi
   * bugün veya sonrası) belgesi olmayanların kodları; tip adı sırasıyla.
   */
  @Transactional(readOnly = true)
  public Map<UUID, List<String>> missingFor(Collection<Driver> list) {
    Map<UUID, List<String>> result = new HashMap<>();
    if (list.isEmpty()) {
      return result;
    }
    List<PersonnelDocumentType> required =
        types.findByActiveTrueOrderByNameAsc().stream()
            .filter(PersonnelDocumentType::isRequired)
            .toList();
    LocalDate today = clock.today();
    Map<UUID, List<DriverDocument>> byDriver =
        documents.findByDriverIdIn(list.stream().map(Driver::getId).toList()).stream()
            .filter(d -> d.getExpiresOn() == null || !d.getExpiresOn().isBefore(today))
            .collect(Collectors.groupingBy(DriverDocument::getDriverId));
    for (Driver driver : list) {
      List<DriverDocument> valid = byDriver.getOrDefault(driver.getId(), List.of());
      result.put(
          driver.getId(),
          required.stream()
              .filter(
                  type -> valid.stream().noneMatch(d -> d.getDocumentTypeId().equals(type.getId())))
              .map(PersonnelDocumentType::getCode)
              .toList());
    }
    return result;
  }

  private PersonnelDocumentType validate(SaveDriverDocumentRequest request) {
    PersonnelDocumentType type =
        types
            .findById(request.documentTypeId())
            .filter(PersonnelDocumentType::isActive)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "DOCUMENT_TYPE_INVALID",
                        "Belge tipi bulunamadı ya da pasif."));
    if (type.isHasExpiry() && request.expiresOn() == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "DOCUMENT_EXPIRY_REQUIRED",
          type.getName() + " için bitiş tarihi girilmelidir.");
    }
    if (!type.isHasExpiry() && request.expiresOn() != null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "DOCUMENT_EXPIRY_NOT_ALLOWED",
          type.getName() + " süresiz bir belgedir; bitiş tarihi girilmez.");
    }
    if (request.issuedOn() != null
        && request.expiresOn() != null
        && request.expiresOn().isBefore(request.issuedOn())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "DOCUMENT_DATES_INVALID",
          "Bitiş tarihi düzenleme tarihinden önce olamaz.");
    }
    return type;
  }

  private Driver visibleDriver(UUID driverId) {
    Driver driver =
        drivers
            .findById(driverId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Sürücü bulunamadı."));
    scope.requireVisible(driver.getBranchId());
    return driver;
  }

  private DriverDocument findDocument(UUID id) {
    DriverDocument document =
        documents
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "DOCUMENT_NOT_FOUND", "Belge bulunamadı."));
    visibleDriver(document.getDriverId());
    return document;
  }

  private PersonnelDocumentType findType(UUID id) {
    return types
        .findById(id)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "DOCUMENT_TYPE_NOT_FOUND", "Belge tipi bulunamadı."));
  }

  private Map<UUID, PersonnelDocumentType> typesById() {
    return types.findAll().stream()
        .collect(
            Collectors.toMap(
                PersonnelDocumentType::getId,
                Function.identity(),
                (a, b) -> a,
                LinkedHashMap::new));
  }

  private static DriverDocumentResponse toResponse(
      DriverDocument document, PersonnelDocumentType type) {
    return new DriverDocumentResponse(
        document.getId(),
        document.getDriverId(),
        document.getDocumentTypeId(),
        type != null ? type.getCode() : null,
        type != null ? type.getName() : null,
        document.getNumber(),
        document.getIssuedOn(),
        document.getExpiresOn(),
        document.getNote());
  }

  private static BusinessException nameTaken() {
    return new BusinessException(
        HttpStatus.CONFLICT, "DOCUMENT_TYPE_NAME_TAKEN", "Bu belge tipi adı kullanımda.");
  }

  private static String target(PersonnelDocumentType type) {
    return "PERSONNEL_DOCUMENT_TYPE:" + type.getId();
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
