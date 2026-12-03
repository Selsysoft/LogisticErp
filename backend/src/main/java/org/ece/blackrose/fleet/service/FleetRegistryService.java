package org.ece.blackrose.fleet.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.ece.blackrose.common.TaxNumbers;
import org.ece.blackrose.common.changelog.ChangeSubject;
import org.ece.blackrose.common.changelog.EntityChangeLogDtos.EntityChangeLogResponse;
import org.ece.blackrose.common.changelog.EntityChangeLogService;
import org.ece.blackrose.common.changelog.FieldSnapshot;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.fleet.domain.ComplianceDocument;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.FleetSettings;
import org.ece.blackrose.fleet.domain.FleetTypes;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentPolicy;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;
import org.ece.blackrose.fleet.domain.FleetTypes.Ownership;
import org.ece.blackrose.fleet.domain.FleetTypes.SubjectType;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleKind;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleStatus;
import org.ece.blackrose.fleet.domain.ResourceBlock;
import org.ece.blackrose.fleet.domain.TrackingProvider;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.repository.FleetRepositories.ComplianceDocumentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.FleetSettingsRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.ResourceBlockRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.TrackingProviderRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.web.FleetDtos.CreateDriverRequest;
import org.ece.blackrose.fleet.web.FleetDtos.DriverPersonalDataResponse;
import org.ece.blackrose.fleet.web.FleetDtos.SaveBlockRequest;
import org.ece.blackrose.fleet.web.FleetDtos.SaveDocumentRequest;
import org.ece.blackrose.fleet.web.FleetDtos.SaveFleetSettingsRequest;
import org.ece.blackrose.fleet.web.FleetDtos.SaveVehicleRequest;
import org.ece.blackrose.fleet.web.FleetDtos.UpdateDriverRequest;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.security.PersonalDataProtector;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyRepository;
import org.ece.blackrose.organization.CompanyResolver;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Araç ve sürücü kütüğü, belgeleri, takvim kapatmaları ve filo ayarları. */
@Service
public class FleetRegistryService {

  private static final String DRIVER_ACCOUNT_PREFIX = "SRC-";
  private static final Pattern NATIONAL_ID_SEARCH = Pattern.compile("^[0-9]{11}$");
  private static final Pattern WHITESPACE = Pattern.compile("\\s+");

  private final VehicleRepository vehicles;
  private final DriverRepository drivers;
  private final ComplianceDocumentRepository documents;
  private final ResourceBlockRepository blocks;
  private final FleetSettingsRepository settings;
  private final AccountRepository accounts;
  private final org.ece.blackrose.saas.service.PlanLimitService planLimits;
  private final BranchScopeService scope;
  private final TrackingProviderRepository trackingProviders;
  private final PersonalDataProtector protector;
  private final AuditService audit;
  private final CompanyResolver companies;
  private final EntityChangeLogService changeLog;
  private final CompanyRepository companyRepository;

  @SuppressWarnings("java:S107")
  public FleetRegistryService(
      VehicleRepository vehicles,
      DriverRepository drivers,
      ComplianceDocumentRepository documents,
      ResourceBlockRepository blocks,
      FleetSettingsRepository settings,
      AccountRepository accounts,
      org.ece.blackrose.saas.service.PlanLimitService planLimits,
      BranchScopeService scope,
      TrackingProviderRepository trackingProviders,
      PersonalDataProtector protector,
      AuditService audit,
      CompanyResolver companies,
      EntityChangeLogService changeLog,
      CompanyRepository companyRepository) {
    this.changeLog = changeLog;
    this.companyRepository = companyRepository;
    this.companies = companies;
    this.scope = scope;
    this.trackingProviders = trackingProviders;
    this.protector = protector;
    this.audit = audit;
    this.planLimits = planLimits;
    this.vehicles = vehicles;
    this.drivers = drivers;
    this.documents = documents;
    this.blocks = blocks;
    this.settings = settings;
    this.accounts = accounts;
  }

  @Transactional(readOnly = true)
  public Page<Vehicle> listVehicles(
      String search, VehicleKind kind, VehicleStatus status, Pageable pageable) {
    return vehicles.search(
        normalizeSearch(search), kind, status, scope.filter(null, null), pageable);
  }

  @Transactional(readOnly = true)
  public Vehicle getVehicle(UUID id) {
    Vehicle vehicle = findVehicle(id);
    scope.requireVisible(vehicle.getBranchId());
    return vehicle;
  }

  @Transactional
  public Vehicle createVehicle(SaveVehicleRequest request) {
    planLimits.require(org.ece.blackrose.saas.domain.SaasTypes.LimitedResource.VEHICLES);
    String plate = normalizePlate(request.plate());
    if (vehicles.findByPlate(plate).isPresent()) {
      throw new BusinessException(HttpStatus.CONFLICT, "PLATE_TAKEN", "Bu plaka zaten kayıtlı.");
    }
    Vehicle.Details details = details(request, null, null);
    Vehicle.CardInfo cardInfo = cardInfo(request);
    Vehicle vehicle = new Vehicle(plate, request);
    vehicle.updateDetails(details);
    vehicle.updateCardInfo(cardInfo);
    return vehicles.save(vehicle);
  }

  @Transactional
  public Vehicle updateVehicle(UUID id, SaveVehicleRequest request) {
    Vehicle vehicle = findVehicle(id);
    scope.requireVisible(vehicle.getBranchId());
    scope.requireForUpdate(request.branchId(), vehicle.getBranchId());
    String plate = normalizePlate(request.plate());
    vehicles
        .findByPlate(plate)
        .filter(other -> !other.getId().equals(id))
        .ifPresent(
            other -> {
              throw new BusinessException(
                  HttpStatus.CONFLICT, "PLATE_TAKEN", "Bu plaka zaten kayıtlı.");
            });
    Vehicle.Details details = details(request, id, vehicle.getTrackingProviderId());
    Vehicle.CardInfo cardInfo = cardInfo(request);
    FieldSnapshot before = vehicleSnapshot(vehicle);
    vehicle.update(plate, request);
    vehicle.updateDetails(details);
    vehicle.updateCardInfo(cardInfo);
    changeLog.record(ChangeSubject.VEHICLE, id, before, vehicleSnapshot(vehicle));
    return vehicle;
  }

  /** Etkin takip sağlayıcıları (araç kartındaki seçim; yönetim ekranı DA-5). */
  @Transactional(readOnly = true)
  public List<TrackingProvider> trackingProviders() {
    return trackingProviders.findByEnabledTrueOrderByNameAsc();
  }

  /**
   * Araç kartı ayrıntıları (2.3–2.5, 2.8): cihaz seri no sağlayıcı ister ve sağlayıcıda tekildir;
   * nakliye firması carisi ve piyasa şoförü yalnız SUBCONTRACTED araçta. Sağlayıcının etkinliği
   * yalnız seçim değiştiğinde aranır: sonradan pasife alınan sağlayıcıdaki araç kaydedilebilir.
   */
  private Vehicle.Details details(
      SaveVehicleRequest request, UUID vehicleId, UUID currentProviderId) {
    String serial = blankToNull(request.trackingDeviceSerial());
    UUID providerId = request.trackingProviderId();
    if (providerId != null
        && !providerId.equals(currentProviderId)
        && trackingProviders.findById(providerId).filter(TrackingProvider::isEnabled).isEmpty()) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "TRACKING_PROVIDER_INVALID",
          "Takip sağlayıcısı bulunamadı ya da etkin değil.");
    }
    if (serial != null && providerId == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "TRACKING_PROVIDER_REQUIRED",
          "Cihaz seri numarası için takip sağlayıcısı seçilmelidir.");
    }
    if (serial != null) {
      vehicles
          .findFirstByTrackingProviderIdAndTrackingDeviceSerial(providerId, serial)
          .filter(other -> !other.getId().equals(vehicleId))
          .ifPresent(
              other -> {
                // Kapsam dışı aracın plakası gösterilmez (iş yeri kapsamı sızıntısı).
                Set<UUID> allowed = scope.allowedOrNull();
                boolean visible =
                    other.getBranchId() == null
                        || allowed == null
                        || allowed.contains(other.getBranchId());
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "TRACKING_DEVICE_TAKEN",
                    visible
                        ? "Bu takip cihazı başka bir araçta kayıtlı: " + other.getPlate()
                        : "Bu takip cihazı başka bir araçta kayıtlı.");
              });
    }
    String marketDriverName = blankToNull(request.marketDriverName());
    String marketDriverPhone = blankToNull(request.marketDriverPhone());
    boolean market =
        request.carrierAccountId() != null || marketDriverName != null || marketDriverPhone != null;
    if (market && request.ownership() != Ownership.SUBCONTRACTED) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "MARKET_VEHICLE_FIELDS_INVALID",
          "Nakliye firması ve piyasa şoförü yalnız piyasa (taşeron) aracında girilir.");
    }
    if (request.carrierAccountId() != null
        && accounts
            .findById(request.carrierAccountId())
            .filter(
                account ->
                    account.getType() == AccountType.CARRIER
                        || account.getType() == AccountType.SUPPLIER)
            .isEmpty()) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "CARRIER_INVALID",
          "Seçilen cari nakliye firması değil.");
    }
    return new Vehicle.Details(
        providerId,
        serial,
        blankToNull(request.chassisNo()),
        blankToNull(request.engineNo()),
        blankToNull(request.registrationSerial()),
        request.registrationDate(),
        request.bodyType(),
        Boolean.TRUE.equals(request.refrigerated()),
        blankToNull(request.description()),
        request.carrierAccountId(),
        marketDriverName,
        marketDriverPhone);
  }

  /**
   * Paket 15 K3: kayıtlı şirket ve L2 şirketi kiracının (silinmemiş) şirketi olmalı (422 {@code
   * COMPANY_INVALID}); metin alanlarında boşluk boş sayılır.
   */
  private Vehicle.CardInfo cardInfo(SaveVehicleRequest request) {
    requireCompany(request.registeredCompanyId(), "Kayıtlı şirket");
    requireCompany(request.authorityCompanyId(), "L2 yetki belgesi şirketi");
    return new Vehicle.CardInfo(
        request.registeredCompanyId(),
        request.authorityCompanyId(),
        blankToNull(request.seyirInfo()),
        blankToNull(request.coolingUnitBrand()),
        blankToNull(request.coolingUnitModel()),
        request.coolingUnitYear(),
        blankToNull(request.coolingUnitSerial()));
  }

  private void requireCompany(UUID companyId, String label) {
    if (companyId != null && !companyRepository.existsById(companyId)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY, "COMPANY_INVALID", label + " bulunamadı.");
    }
  }

  /** 11 haneli arama metni kimlik no sayılır ve hash ile aranır (2.10). */
  @Transactional(readOnly = true)
  public Page<Driver> listDrivers(String search, Pageable pageable) {
    String normalized = normalizeSearch(search);
    if (NATIONAL_ID_SEARCH.matcher(normalized).matches()) {
      Set<UUID> allowed = scope.allowedOrNull();
      List<Driver> found =
          drivers
              .findByNationalIdHash(protector.hash(normalized))
              .filter(driver -> allowed == null || allowed.contains(driver.getBranchId()))
              .map(List::of)
              .orElse(List.of());
      // Tek sonuç ilk sayfadadır; sonraki sayfalar boş döner.
      List<Driver> content = pageable.isPaged() && pageable.getPageNumber() > 0 ? List.of() : found;
      return new PageImpl<>(content, pageable, found.size());
    }
    return drivers.search(normalized, scope.filter(null, null), pageable);
  }

  /** Düz kimlik no ve adres; her okuma denetim olayı yazar (ayrıntıda düz değer yok). */
  @Transactional(readOnly = true)
  public DriverPersonalDataResponse personalData(UUID id) {
    Driver driver = getDriver(id);
    audit.record(AuditEvent.DRIVER_PERSONAL_DATA_VIEWED, "DRIVER:" + id, driver.getCode());
    return new DriverPersonalDataResponse(
        id,
        protector.decrypt(driver.getNationalIdEnc()),
        protector.decrypt(driver.getAddressEnc()));
  }

  @Transactional(readOnly = true)
  public Driver getDriver(UUID id) {
    Driver driver = findDriver(id);
    scope.requireVisible(driver.getBranchId());
    return driver;
  }

  /** Sürücüyle birlikte harcırah ve avans için personel carisi açılır. */
  @Transactional
  public Driver createDriver(CreateDriverRequest request) {
    if (drivers.findByCode(request.code()).isPresent()) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "DRIVER_CODE_TAKEN", "Bu sürücü kodu kullanımda.");
    }
    String accountCode = DRIVER_ACCOUNT_PREFIX + request.code();
    if (accounts.findByCode(accountCode).isPresent()) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "ACCOUNT_CODE_TAKEN", "Bu sürücü için cari kodu kullanımda.");
    }
    String nationalId = normalizeNationalId(request.nationalId());
    requireNationalIdFree(nationalId, null);
    Account account =
        accounts.save(
            new Account(
                accountCode, request.fullName(), AccountType.EMPLOYEE, null, request.branchId()));
    Driver driver =
        new Driver(
            request.code(),
            request.fullName(),
            request.phone(),
            request.licenseClass(),
            request.status(),
            account.getId(),
            request.branchId());
    driver.updatePersonalInfo(request.hireDate(), request.nationality());
    applyNationalId(driver, nationalId);
    driver.changeAddress(protector.encrypt(blankToNull(request.address())));
    return drivers.save(driver);
  }

  @Transactional
  public Driver updateDriver(UUID id, UpdateDriverRequest request) {
    Driver driver = findDriver(id);
    scope.requireVisible(driver.getBranchId());
    scope.requireForUpdate(request.branchId(), driver.getBranchId());
    requireSameEmployeeCompany(driver, request.branchId());
    FieldSnapshot before = driverSnapshot(driver);
    driver.update(
        request.fullName(),
        request.phone(),
        request.licenseClass(),
        request.status(),
        request.branchId());
    driver.updatePersonalInfo(request.hireDate(), request.nationality());
    if (request.nationalId() != null) {
      String nationalId = normalizeNationalId(request.nationalId());
      requireNationalIdFree(nationalId, id);
      applyNationalId(driver, nationalId);
    }
    if (request.address() != null) {
      driver.changeAddress(protector.encrypt(blankToNull(request.address())));
    }
    changeLog.record(ChangeSubject.DRIVER, id, before, driverSnapshot(driver));
    return driver;
  }

  /** Araç kartının izlenen alanları (P9-B1); şoför adı/telefonu kişisel veri sayılır. */
  private static FieldSnapshot vehicleSnapshot(Vehicle v) {
    return FieldSnapshot.create()
        .put("plate", v.getPlate())
        .put("kind", v.getKind())
        .put("brand", v.getBrand())
        .put("model", v.getModel())
        .put("modelYear", v.getModelYear())
        .put("capacityTon", v.getCapacityTon())
        .put("capacityM3", v.getCapacityM3())
        .put("capacityPallet", v.getCapacityPallet())
        .put("fuelType", v.getFuelType())
        .put("ownership", v.getOwnership())
        .put("status", v.getStatus())
        .put("branchId", v.getBranchId())
        .put("tankCapacityLiters", v.getTankCapacityLiters())
        .put("trackingProviderId", v.getTrackingProviderId())
        .put("trackingDeviceSerial", v.getTrackingDeviceSerial())
        .put("chassisNo", v.getChassisNo())
        .put("engineNo", v.getEngineNo())
        .put("registrationSerial", v.getRegistrationSerial())
        .put("registrationDate", v.getRegistrationDate())
        .put("bodyType", v.getBodyType())
        .put("refrigerated", v.isRefrigerated())
        .put("description", v.getDescription())
        .put("carrierAccountId", v.getCarrierAccountId())
        .put("registeredCompanyId", v.getRegisteredCompanyId())
        .put("authorityCompanyId", v.getAuthorityCompanyId())
        .put("seyirInfo", v.getSeyirInfo())
        .put("coolingUnitBrand", v.getCoolingUnitBrand())
        .put("coolingUnitModel", v.getCoolingUnitModel())
        .put("coolingUnitYear", v.getCoolingUnitYear())
        .put("coolingUnitSerial", v.getCoolingUnitSerial())
        .personal("marketDriverName", v.getMarketDriverName())
        .personal("marketDriverPhone", v.getMarketDriverPhone());
  }

  /** Sürücü kartının izlenen alanları (P9-B1); T.C. no, telefon, adres kişisel veridir. */
  private FieldSnapshot driverSnapshot(Driver d) {
    return FieldSnapshot.create()
        .put("fullName", d.getFullName())
        .personal("phone", d.getPhone())
        .put("licenseClass", d.getLicenseClass())
        .put("status", d.getStatus())
        .put("branchId", d.getBranchId())
        .put("hireDate", d.getHireDate())
        .put("nationality", d.getNationality())
        .personal("nationalId", d.getNationalIdHash())
        .personal("address", protector.decrypt(d.getAddressEnc()));
  }

  /** Aracın alan günlüğü (P9-B1); araç iş yeri kapsamda olmalı. */
  @Transactional(readOnly = true)
  public List<EntityChangeLogResponse> vehicleChangeLog(UUID id) {
    getVehicle(id);
    return changeLog.list(ChangeSubject.VEHICLE, id);
  }

  /** Sürücünün alan günlüğü (P9-B1); sürücü iş yeri kapsamda olmalı. */
  @Transactional(readOnly = true)
  public List<EntityChangeLogResponse> driverChangeLog(UUID id) {
    getDriver(id);
    return changeLog.list(ChangeSubject.DRIVER, id);
  }

  /**
   * P5-B4: personel carisi bir şirkete bağlı sürücü başka şirketin iş yerine taşınamaz; aksi halde
   * ödeme ve avanslar 422 COMPANY_MISMATCH ile kilitlenirdi. Şirket değişimi yeni personel kartı
   * (ve carisi) gerektirir.
   */
  private void requireSameEmployeeCompany(Driver driver, UUID newBranchId) {
    if (newBranchId == null
        || newBranchId.equals(driver.getBranchId())
        || driver.getAccountId() == null) {
      return;
    }
    UUID bound = accounts.findById(driver.getAccountId()).map(Account::getCompanyId).orElse(null);
    if (bound != null && !bound.equals(companies.companyOf(newBranchId))) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "DRIVER_COMPANY_LOCKED",
          "Sürücünün personel carisi başka şirkete bağlı; sürücü bu şirketin iş yerine taşınamaz.");
    }
  }

  /** Boş metin → null; dolu değer T.C./YKN algoritmasıyla denetlenir. */
  private static String normalizeNationalId(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String value = WHITESPACE.matcher(raw).replaceAll("");
    if (!TaxNumbers.isValidTckn(value)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY, "NATIONAL_ID_INVALID", "T.C. kimlik numarası geçersiz.");
    }
    return value;
  }

  private void requireNationalIdFree(String nationalId, UUID driverId) {
    if (nationalId == null) {
      return;
    }
    drivers
        .findByNationalIdHash(protector.hash(nationalId))
        .filter(other -> !other.getId().equals(driverId))
        .ifPresent(
            other -> {
              throw new BusinessException(
                  HttpStatus.CONFLICT,
                  "NATIONAL_ID_TAKEN",
                  "Bu T.C. kimlik numarası başka bir sürücüde kayıtlı.");
            });
  }

  private void applyNationalId(Driver driver, String nationalId) {
    if (nationalId == null) {
      driver.changeNationalId(null, null, null);
    } else {
      driver.changeNationalId(
          protector.encrypt(nationalId),
          protector.hash(nationalId),
          PersonalDataProtector.maskTaxNumber(nationalId));
    }
  }

  @Transactional(readOnly = true)
  public List<ComplianceDocument> listDocuments(SubjectType type, UUID subjectId) {
    ensureSubject(type, subjectId);
    return documents.findBySubjectTypeAndSubjectIdOrderByExpiresOnDesc(type, subjectId);
  }

  @Transactional
  public ComplianceDocument addDocument(
      SubjectType type, UUID subjectId, SaveDocumentRequest request) {
    ensureSubject(type, subjectId);
    if (request.expiresOn() == null
        && !FleetTypes.OPEN_ENDED_DOCUMENTS.contains(request.docType())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "DOCUMENT_EXPIRY_REQUIRED",
          "Bu belge için bitiş tarihi zorunludur.");
    }
    if (request.issuedOn() != null
        && request.expiresOn() != null
        && request.expiresOn().isBefore(request.issuedOn())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "DOCUMENT_DATES_INVALID",
          "Bitiş tarihi düzenleme tarihinden önce olamaz.");
    }
    return documents.save(
        new ComplianceDocument(
            type,
            subjectId,
            request.docType(),
            request.number(),
            request.issuedOn(),
            request.expiresOn()));
  }

  @Transactional
  public void deleteDocument(UUID id) {
    documents
        .findById(id)
        .ifPresent(
            document -> {
              requireSubjectVisible(document.getSubjectType(), document.getSubjectId());
              document.markDeleted();
            });
  }

  @Transactional(readOnly = true)
  public List<ResourceBlock> listBlocks(SubjectType type, UUID subjectId) {
    ensureSubject(type, subjectId);
    return blocks.findBySubjectTypeAndSubjectIdOrderByStartDateDesc(type, subjectId);
  }

  @Transactional
  public ResourceBlock addBlock(SubjectType type, UUID subjectId, SaveBlockRequest request) {
    ensureSubject(type, subjectId);
    LocalDate start = request.startDate();
    if (request.endDate().isBefore(start)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "BLOCK_DATES_INVALID", "Bitiş tarihi başlangıçtan önce olamaz.");
    }
    return blocks.save(
        new ResourceBlock(type, subjectId, start, request.endDate(), request.reason()));
  }

  @Transactional
  public void deleteBlock(UUID id) {
    blocks
        .findById(id)
        .ifPresent(
            block -> {
              requireSubjectVisible(block.getSubjectType(), block.getSubjectId());
              block.markDeleted();
            });
  }

  @Transactional(readOnly = true)
  public FleetSettings settings() {
    return settings.findById(FleetSettings.SINGLETON_ID).orElseThrow();
  }

  /**
   * Boş alan mevcut değeri korur; {@code documentPolicy} yoksa {@code blockOnExpired} (eski biçim)
   * politikayı belirler. Ayar kiracı genelidir: LIMITED kullanıcı değiştiremez.
   */
  @Transactional
  public FleetSettings updateSettings(SaveFleetSettingsRequest request) {
    scope.requireAll("FLEET_SETTINGS");
    FleetSettings current = settings();
    DocumentPolicy policy = current.getDocumentPolicy();
    if (request.documentPolicy() != null) {
      policy = request.documentPolicy();
    } else if (request.blockOnExpired() != null) {
      policy = request.blockOnExpired() ? DocumentPolicy.BLOCK : DocumentPolicy.WARN;
    }
    List<DocumentType> vehicleDocs =
        request.requiredVehicleDocuments() != null
            ? requireSubject(request.requiredVehicleDocuments(), SubjectType.VEHICLE)
            : List.copyOf(current.getRequiredVehicleDocuments());
    List<DocumentType> driverDocs =
        request.requiredDriverDocuments() != null
            ? requireSubject(request.requiredDriverDocuments(), SubjectType.DRIVER)
            : List.copyOf(current.getRequiredDriverDocuments());
    current.update(
        policy,
        vehicleDocs,
        driverDocs,
        request.personnelDocumentsRequired() != null
            ? request.personnelDocumentsRequired()
            : current.isPersonnelDocumentsRequired(),
        request.reminderDays(),
        request.reminderEmail() != null ? request.reminderEmail() : current.isReminderEmail());
    if (request.fuelAnomalyPct() != null) {
      current.setFuelAnomalyPct(request.fuelAnomalyPct());
    }
    current.updateTrailer(
        request.requiredTrailerDocuments() != null
            ? requireSubject(request.requiredTrailerDocuments(), SubjectType.VEHICLE)
            : List.copyOf(current.getRequiredTrailerDocuments()),
        request.criticalDays() != null ? request.criticalDays() : current.getCriticalDays());
    if (request.fuelAllocationToTrips() != null) {
      current.setFuelAllocationToTrips(request.fuelAllocationToTrips());
    }
    current.updateFixedCostAllocation(
        request.fixedCostAllocation() != null
            ? request.fixedCostAllocation()
            : current.getFixedCostAllocation(),
        request.restGapDays() != null ? request.restGapDays() : current.getRestGapDays());
    audit.record(
        AuditEvent.FLEET_SETTINGS_UPDATED,
        "FLEET_SETTINGS",
        "policy="
            + policy
            + " vehicle="
            + current.getRequiredVehicleDocuments()
            + " driver="
            + current.getRequiredDriverDocuments()
            + " personnel="
            + current.isPersonnelDocumentsRequired()
            + " trailer="
            + current.getRequiredTrailerDocuments()
            + " criticalDays="
            + current.getCriticalDays()
            + " fuelAnomalyPct="
            + current.getFuelAnomalyPct().toPlainString()
            + " fuelAllocationToTrips="
            + current.isFuelAllocationToTrips()
            + " fixedCostAllocation="
            + current.getFixedCostAllocation()
            + " restGapDays="
            + current.getRestGapDays());
    return current;
  }

  private static List<DocumentType> requireSubject(List<DocumentType> types, SubjectType subject) {
    types.stream()
        .filter(type -> FleetTypes.subjectOf(type) != subject)
        .findFirst()
        .ifPresent(
            type -> {
              throw new BusinessException(
                  HttpStatus.UNPROCESSABLE_ENTITY,
                  "DOCUMENT_TYPE_INVALID",
                  (subject == SubjectType.VEHICLE ? "Araç" : "Sürücü")
                      + " zorunlu belgelerinde "
                      + type
                      + " olamaz.");
            });
    return types;
  }

  /** Konu yoksa 404; şubesi kapsam dışıysa 403 {@code BRANCH_OUT_OF_SCOPE} (şubesiz görünür). */
  private void ensureSubject(SubjectType type, UUID id) {
    scope.requireVisible(
        type == SubjectType.VEHICLE ? findVehicle(id).getBranchId() : findDriver(id).getBranchId());
  }

  /**
   * Belge, takvim kapatması ve dosyalar için konunun iş yeri kapsamı; konu silinmişse/yoksa bir şey
   * yapmaz.
   */
  @Transactional(readOnly = true)
  public void requireSubjectVisible(SubjectType type, UUID id) {
    (type == SubjectType.VEHICLE
            ? vehicles.findById(id).map(Vehicle::getBranchId)
            : drivers.findById(id).map(Driver::getBranchId))
        .ifPresent(scope::requireVisible);
  }

  private Vehicle findVehicle(UUID id) {
    return vehicles
        .findById(id)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "VEHICLE_NOT_FOUND", "Araç bulunamadı."));
  }

  private Driver findDriver(UUID id) {
    return drivers
        .findById(id)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Sürücü bulunamadı."));
  }

  /**
   * Araç kütüğünün plaka biçimi (boşluksuz, Türkçe büyük harf); etap taşeron plakası da bunu
   * kullanır.
   */
  public static String normalizePlate(String plate) {
    return plate.replaceAll("\\s+", "").toUpperCase(Locale.forLanguageTag("tr"));
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private static String normalizeSearch(String search) {
    return search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
  }
}
