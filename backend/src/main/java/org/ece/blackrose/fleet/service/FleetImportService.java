package org.ece.blackrose.fleet.service;

import io.swagger.v3.oas.annotations.media.Schema;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.ece.blackrose.common.TaxNumbers;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.files.FileScanner;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.fleet.domain.ComplianceDocument;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.FleetTypes.BodyType;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;
import org.ece.blackrose.fleet.domain.FleetTypes.DriverStatus;
import org.ece.blackrose.fleet.domain.FleetTypes.OdometerSource;
import org.ece.blackrose.fleet.domain.FleetTypes.Ownership;
import org.ece.blackrose.fleet.domain.FleetTypes.SubjectType;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleKind;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleStatus;
import org.ece.blackrose.fleet.domain.PersonnelDocumentType;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.domain.VehicleOdometerReading;
import org.ece.blackrose.fleet.repository.FleetRepositories.ComplianceDocumentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverDocumentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.PersonnelDocumentTypeRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.TrackingProviderRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.TractorTrailerAssignmentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleDriverAssignmentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleOdometerReadingRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.web.FleetDtos.AssignDriverRequest;
import org.ece.blackrose.fleet.web.FleetDtos.AssignTrailerRequest;
import org.ece.blackrose.fleet.web.FleetDtos.CreateDriverRequest;
import org.ece.blackrose.fleet.web.FleetDtos.SaveDriverDocumentRequest;
import org.ece.blackrose.fleet.web.FleetDtos.SaveVehicleRequest;
import org.ece.blackrose.fleet.web.FleetDtos.UpdateDriverRequest;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.security.PersonalDataProtector;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.integration.service.CsvRows;
import org.ece.blackrose.organization.Branch;
import org.ece.blackrose.organization.BranchRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.Company;
import org.ece.blackrose.organization.CompanyRepository;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Araç, dorse, sürücü, belge bitiş tarihleri ve güncel km için .xlsx toplu içe aktarma (DA-2 2.6).
 *
 * <p>Dosya iki sayfalıdır: "Araçlar" ve "Sürücüler" (biri boş olabilir); ilk satır başlıktır, sütun
 * sırası serbesttir. Seçenekler kodla (TRACTOR) ya da Türkçe adıyla (Çekici) yazılabilir. Önce
 * önizlenir; kayıt ya hep ya hiçtir. Varsayılan olarak yalnız yeni kayıt açar (kayıtlı plaka ya da
 * sürücü kodu satır hatasıdır); "eşleşirse güncelle" (P9-B6) açıkken plakası ya da T.C. kimlik no /
 * sürücü kodu eşleşen satır mevcut kaydı günceller (boş hücre mevcut değeri korur), eşleşmeyen
 * eklenir. Sürücü sayfasındaki belge türü / no / bitiş sütunları kullanıcı tanımlı personel belgesi
 * açar. Araç satırındaki sürücü kodu ve dorse plakası içe aktarma günü başlayan geçerlilik tarihli
 * eşleme olur; güncel km "IMPORT" kaynaklı km kaydı olarak yazılır. İş yeri kapsamı satır bazında
 * denetlenir; sınırlı kullanıcı iş yerisiz araç açamaz, kapsamı dışındaki sürücü ve dorseyi
 * göremez. T.C. kimlik no sürücü kartındaki kuralla (algoritma, tekillik, şifreli/hash/maskeli)
 * saklanır.
 */
@Service
public class FleetImportService {

  public static final String CONTENT_TYPE =
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
  public static final String TEMPLATE_NAME = "filo-ice-aktarma-sablonu.xlsx";
  static final long MAX_BYTES = 5L * 1024 * 1024;
  static final int MAX_ROWS = 2000;
  private static final String NOTE = "İçe aktarma";
  private static final String DRIVER_ACCOUNT_PREFIX = "SRC-";
  private static final String VEHICLE_SHEET = "Araçlar";
  private static final String DRIVER_SHEET = "Sürücüler";
  private static final Pattern NATIONALITY = Pattern.compile("^[A-Z]{2}$");
  private static final Pattern WHITESPACE = Pattern.compile("\\s+");
  private static final BigDecimal MAX_KM = new BigDecimal("99999999999.9");

  public enum ImportSheet {
    VEHICLE,
    DRIVER
  }

  public enum RowStatus {
    READY,
    ERROR
  }

  /** Satırın kayıttaki karşılığı: yeni kayıt ya da eşleşen mevcut kaydın güncellenmesi. */
  public enum RowAction {
    CREATE,
    UPDATE
  }

  /**
   * Önizleme satırı: araçta anahtar plaka, sürücüde kod. Hatalar ve uyarılar boşlukla birleşir;
   * uyarı satırı engellemez (ör. kayıtlı sürücünün/dorsenin mevcut eşlemesi kapanacak).
   */
  @Schema(name = "FleetImportRow")
  public record ImportRow(
      ImportSheet sheet,
      int line,
      String key,
      String name,
      RowAction action,
      RowStatus status,
      String error,
      String warning) {}

  @Schema(name = "FleetImportResult")
  public record Result(
      boolean applied,
      boolean valid,
      int vehicles,
      int drivers,
      int documents,
      int odometerReadings,
      int assignments,
      int updated,
      List<ImportRow> rows) {}

  // --- Sütunlar (şablon ve okuma aynı tanımdan)

  private record Column(String label, String hint) {
    String key() {
      return columnKey(label);
    }
  }

  private static final List<Column> VEHICLE_COLUMNS =
      List.of(
          new Column("Plaka*", "34ABC123"),
          new Column("Tür*", "Çekici, Kamyon, Kamyonet, Dorse"),
          new Column("Sahiplik*", "Özmal, Kiralık, Taşeron"),
          new Column("Durum", "Aktif (boşsa), Bakımda, Hizmet dışı"),
          new Column("İş yeri kodu", "İş yeri kartındaki kod"),
          new Column(
              "Kayıtlı firma",
              "Ruhsatın kayıtlı olduğu şirketin kodu ya da adı (başlık \"Firma\" da olur)"),
          new Column("Marka", ""),
          new Column("Model", ""),
          new Column("Model yılı", "2021"),
          new Column("Kapasite ton", "24,5"),
          new Column("Kapasite m3", ""),
          new Column("Kapasite palet", ""),
          new Column("Yakıt", ""),
          new Column("Şasi no", "Başlık \"Şase no\" da olur"),
          new Column("Motor no", ""),
          new Column("Ruhsat seri no", "Başlık \"Seri no\" da olur"),
          new Column("Ruhsat tarihi", "gg.aa.yyyy"),
          new Column(
              "L2 firması",
              "L2 yetki belgesi sahibi şirketin kodu ya da adı (başlık \"L2 firma\" da olur)"),
          new Column("Seyir", "Serbest bilgi"),
          new Column(
              "Kasa tipi",
              "Tenteli, Kapalı kasa, Frigorifik, Açık kasa, Lowbed, Tanker, Damperli, Konteyner,"
                  + " Diğer"),
          new Column("Soğutmalı", "Evet, Hayır"),
          new Column(
              "Soğutucu marka",
              "Dorsedeki soğutucu ünitenin markası (başlık \"Thermoking kimde takıldığı\" da olur)"),
          new Column(
              "Soğutucu model",
              "Ünite modeli, ör. SLX E300 (başlık \"Takılan emtia (motor)\" da olur)"),
          new Column("Soğutucu yıl", "2019"),
          new Column("Soğutucu seri", "Ünite seri no"),
          new Column("Güncel km", ""),
          new Column("Muayene bitiş", "gg.aa.yyyy (başlık \"Muayene tarihi\" da olur)"),
          new Column(
              "Trafik sigortası bitiş", "gg.aa.yyyy (başlık \"Trafik bitiş tarihi\" da olur)"),
          new Column("Kasko bitiş", "gg.aa.yyyy (başlık \"Kasko bitiş tarihi\" da olur)"),
          new Column("K belgesi bitiş", "gg.aa.yyyy"),
          new Column("Egzoz bitiş", "gg.aa.yyyy"),
          new Column("CMR bitiş", "gg.aa.yyyy; CMR sigortası"),
          new Column(
              "CMR sigortacısı",
              "Sigorta şirketi (başlık \"CMR\" da olur); bitiş varsa belge no olur, yoksa"
                  + " açıklamaya yazılır"),
          new Column("Takip sağlayıcı", "Takip sağlayıcısının adı (ör. Arvento)"),
          new Column("Takip cihaz no", "Aynı sağlayıcıda tekil"),
          new Column("Sürücü kodu", "Sorumlu sürücü (Sürücüler sayfasından ya da kayıtlı)"),
          new Column("Dorse plaka", "Çekicinin çektiği dorse"),
          new Column("Açıklama", ""));

  private static final List<Column> DRIVER_COLUMNS =
      List.of(
          new Column("Sürücü kodu*", "S001"),
          new Column("Ad soyad*", ""),
          new Column("İş yeri kodu*", "İş yeri kartındaki kod"),
          new Column("Telefon", ""),
          new Column("Ehliyet sınıfı", "E"),
          new Column("Durum", "Aktif (boşsa), İzinli, Ayrıldı"),
          new Column("İşe giriş", "gg.aa.yyyy"),
          new Column("Uyruk", "TR"),
          new Column("T.C. kimlik no", "11 hane"),
          new Column("Adres", ""),
          new Column("Ehliyet bitiş", "gg.aa.yyyy"),
          new Column("SRC bitiş", "gg.aa.yyyy"),
          new Column("Psikoteknik bitiş", "gg.aa.yyyy"),
          new Column("Belge türü", "Personel belge türünün kodu ya da adı (Ayarlar)"),
          new Column("Belge no", ""),
          new Column("Belge bitiş", "gg.aa.yyyy; süresiz tipte boş"));

  private static final Map<String, DocumentType> VEHICLE_DOCUMENTS =
      orderedMap(
          "Muayene bitiş", DocumentType.INSPECTION,
          "Trafik sigortası bitiş", DocumentType.TRAFFIC_INSURANCE,
          "Kasko bitiş", DocumentType.KASKO,
          "K belgesi bitiş", DocumentType.K_CERTIFICATE,
          "Egzoz bitiş", DocumentType.EXHAUST,
          "CMR bitiş", DocumentType.CMR_INSURANCE);

  /**
   * Müşteri Excel başlıklarının şablon sütunu karşılığı (Paket 15 K3); büyük/küçük harf ve Türkçe
   * karakter duyarsız ({@link #columnKey}).
   */
  private static final Map<String, String> VEHICLE_ALIASES =
      aliases(
          "Firma", "Kayıtlı firma",
          "L2 firma", "L2 firması",
          "Şase no", "Şasi no",
          "Seri no", "Ruhsat seri no",
          "Muayene tarihi", "Muayene bitiş",
          "Muayene bitiş tarihi", "Muayene bitiş",
          "Trafik bitiş", "Trafik sigortası bitiş",
          "Trafik bitiş tarihi", "Trafik sigortası bitiş",
          "Kasko bitiş tarihi", "Kasko bitiş",
          "Thermoking kimde takıldığı", "Soğutucu marka",
          "Takılan emtia (motor)", "Soğutucu model",
          "CMR", "CMR sigortacısı",
          "CMR bitiş tarihi", "CMR bitiş");

  private static final Map<String, DocumentType> DRIVER_DOCUMENTS =
      orderedMap(
          "Ehliyet bitiş", DocumentType.LICENSE,
          "SRC bitiş", DocumentType.SRC,
          "Psikoteknik bitiş", DocumentType.PSYCHOTECHNIC);

  static final Map<String, VehicleKind> KINDS =
      choices(
          VehicleKind.values(),
          Map.of(
              "CEKICI", VehicleKind.TRACTOR,
              "KAMYON", VehicleKind.TRUCK,
              "KAMYONET", VehicleKind.VAN,
              "DORSE", VehicleKind.TRAILER));
  static final Map<String, Ownership> OWNERSHIPS =
      choices(
          Ownership.values(),
          Map.of(
              "OZMAL", Ownership.OWNED,
              "OZ_MAL", Ownership.OWNED,
              "KIRALIK", Ownership.LEASED,
              "TASERON", Ownership.SUBCONTRACTED,
              "PIYASA", Ownership.SUBCONTRACTED));
  static final Map<String, VehicleStatus> VEHICLE_STATUSES =
      choices(
          VehicleStatus.values(),
          Map.of(
              "AKTIF", VehicleStatus.ACTIVE,
              "BAKIMDA", VehicleStatus.MAINTENANCE,
              "HIZMET_DISI", VehicleStatus.OUT_OF_SERVICE));
  static final Map<String, DriverStatus> DRIVER_STATUSES =
      choices(
          DriverStatus.values(),
          Map.of(
              "AKTIF", DriverStatus.ACTIVE,
              "IZINLI", DriverStatus.ON_LEAVE,
              "AYRILDI", DriverStatus.LEFT));
  static final Map<String, BodyType> BODY_TYPES =
      choices(
          BodyType.values(),
          Map.of(
              "TENTELI", BodyType.TARPAULIN,
              "KAPALI_KASA", BodyType.BOX,
              "FRIGORIFIK", BodyType.REFRIGERATED,
              "ACIK_KASA", BodyType.FLATBED,
              "DAMPERLI", BodyType.TIPPER,
              "KONTEYNER", BodyType.CONTAINER,
              "DIGER", BodyType.OTHER));
  static final Map<String, Boolean> BOOLEANS =
      Map.of(
          "EVET", true, "E", true, "TRUE", true, "1", true, "VAR", true, "HAYIR", false, "H", false,
          "FALSE", false, "0", false, "YOK", false);

  // --- İç modeller

  /** {@code cmrInsurer}: CMR bitişi varsa belgenin numarası olarak yazılan sigortacı. */
  private record VehicleLine(
      ImportRow row,
      SaveVehicleRequest request,
      BigDecimal km,
      Map<DocumentType, LocalDate> documents,
      String driverCode,
      String trailerPlate,
      UUID existingId,
      String cmrInsurer) {}

  /**
   * Araç satırlarının ortak aramaları: şirket (kod/kısa ad/unvan anahtarı → kimlik), etkin takip
   * sağlayıcısı (ad anahtarı → kimlik) ve dosyada görülen sağlayıcı + cihaz no çiftleri.
   */
  private record VehicleLookups(
      Map<String, UUID> companies, Map<String, UUID> providers, Set<String> devices) {}

  /** Satırdaki kullanıcı tanımlı personel belgesi (tür + no + bitiş). */
  private record PersonnelDoc(UUID typeId, String number, LocalDate expiresOn) {}

  /** {@code existingId} doluysa satır mevcut sürücüyü {@code update} ile günceller. */
  private record DriverLine(
      ImportRow row,
      CreateDriverRequest request,
      UpdateDriverRequest update,
      UUID existingId,
      Map<DocumentType, LocalDate> documents,
      PersonnelDoc personnelDoc) {}

  private record Checked(List<DriverLine> drivers, List<VehicleLine> vehicles) {
    boolean valid() {
      return drivers.stream().allMatch(d -> d.row().status() == RowStatus.READY)
          && vehicles.stream().allMatch(v -> v.row().status() == RowStatus.READY);
    }
  }

  private final VehicleRepository vehicles;
  private final DriverRepository drivers;
  private final ComplianceDocumentRepository documents;
  private final VehicleOdometerReadingRepository readings;
  private final AccountRepository accounts;
  private final BranchRepository branches;
  private final FleetRegistryService registry;
  private final AssignmentService assignments;
  private final BranchScopeService scope;
  private final PersonalDataProtector protector;
  private final FileScanner scanner;
  private final AuditService audit;
  private final TenantClock clock;
  private final VehicleDriverAssignmentRepository driverAssignments;
  private final TractorTrailerAssignmentRepository trailerAssignments;
  private final PersonnelDocumentTypeRepository personnelTypes;
  private final PersonnelDocumentTypeService personnelDocuments;
  private final DriverDocumentRepository driverDocuments;
  private final CompanyRepository companies;
  private final TrackingProviderRepository trackingProviders;

  @SuppressWarnings("java:S107")
  public FleetImportService(
      VehicleRepository vehicles,
      DriverRepository drivers,
      ComplianceDocumentRepository documents,
      VehicleOdometerReadingRepository readings,
      AccountRepository accounts,
      BranchRepository branches,
      FleetRegistryService registry,
      AssignmentService assignments,
      BranchScopeService scope,
      PersonalDataProtector protector,
      FileScanner scanner,
      AuditService audit,
      TenantClock clock,
      VehicleDriverAssignmentRepository driverAssignments,
      TractorTrailerAssignmentRepository trailerAssignments,
      PersonnelDocumentTypeRepository personnelTypes,
      PersonnelDocumentTypeService personnelDocuments,
      DriverDocumentRepository driverDocuments,
      CompanyRepository companies,
      TrackingProviderRepository trackingProviders) {
    this.companies = companies;
    this.trackingProviders = trackingProviders;
    this.personnelTypes = personnelTypes;
    this.personnelDocuments = personnelDocuments;
    this.driverDocuments = driverDocuments;
    this.driverAssignments = driverAssignments;
    this.trailerAssignments = trailerAssignments;
    this.vehicles = vehicles;
    this.drivers = drivers;
    this.documents = documents;
    this.readings = readings;
    this.accounts = accounts;
    this.branches = branches;
    this.registry = registry;
    this.assignments = assignments;
    this.scope = scope;
    this.protector = protector;
    this.scanner = scanner;
    this.audit = audit;
    this.clock = clock;
  }

  /**
   * Boş şablon: iki veri sayfası (başlık + açıklama satırı yok) ve seçenekleri anlatan "Kodlar".
   */
  public byte[] template() {
    try (XSSFWorkbook workbook = new XSSFWorkbook();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      CellStyle bold = workbook.createCellStyle();
      Font font = workbook.createFont();
      font.setBold(true);
      bold.setFont(font);
      header(workbook.createSheet(VEHICLE_SHEET), VEHICLE_COLUMNS, bold);
      header(workbook.createSheet(DRIVER_SHEET), DRIVER_COLUMNS, bold);
      Sheet codes = workbook.createSheet("Kodlar");
      Row title = codes.createRow(0);
      title.createCell(0).setCellValue("Sayfa");
      title.createCell(1).setCellValue("Sütun");
      title.createCell(2).setCellValue("Değer / açıklama");
      title.forEach(cell -> cell.setCellStyle(bold));
      int r = 1;
      for (Column column : VEHICLE_COLUMNS) {
        r = hint(codes, r, VEHICLE_SHEET, column);
      }
      for (Column column : DRIVER_COLUMNS) {
        r = hint(codes, r, DRIVER_SHEET, column);
      }
      codes.createRow(r + 1).createCell(0).setCellValue("* zorunlu sütun");
      codes.setColumnWidth(1, 28 * 256);
      codes.setColumnWidth(2, 90 * 256);
      workbook.write(out);
      return out.toByteArray();
    } catch (IOException ex) {
      throw new UncheckedIOException(ex);
    }
  }

  @Transactional(readOnly = true)
  public Result preview(String fileName, byte[] content, boolean updateExisting) {
    return result(check(read(fileName, content), updateExisting), false);
  }

  @Transactional
  public Result apply(String fileName, byte[] content, boolean updateExisting) {
    Checked checked = check(read(fileName, content), updateExisting);
    if (!checked.valid()) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "FLEET_IMPORT_INVALID",
          "Dosyada hatalı satır var; önizlemedeki hataları düzeltip yeniden yükleyin.");
    }
    LocalDate today = clock.today();
    Map<String, UUID> driverIds = new HashMap<>();
    for (DriverLine line : checked.drivers()) {
      Driver driver =
          atRow(
              line.row(),
              () ->
                  line.existingId() == null
                      ? registry.createDriver(line.request())
                      : registry.updateDriver(line.existingId(), line.update()));
      driverIds.put(driver.getCode(), driver.getId());
      driverIds.put(line.request().code(), driver.getId());
      saveDocuments(
          SubjectType.DRIVER,
          driver.getId(),
          line.documents(),
          Map.of(),
          line.existingId() != null);
      savePersonnelDoc(line, driver.getId());
    }
    Map<String, UUID> vehicleIds = new HashMap<>();
    for (VehicleLine line : checked.vehicles()) {
      Vehicle vehicle =
          atRow(
              line.row(),
              () -> {
                Vehicle saved =
                    line.existingId() == null
                        ? registry.createVehicle(line.request())
                        : registry.updateVehicle(line.existingId(), line.request());
                // Plan sınırı sayımı (JDBC) sonraki satırda bu aracı görsün.
                vehicles.flush();
                return saved;
              });
      vehicleIds.put(vehicle.getPlate(), vehicle.getId());
      saveDocuments(
          SubjectType.VEHICLE,
          vehicle.getId(),
          line.documents(),
          line.cmrInsurer() == null
              ? Map.of()
              : Map.of(DocumentType.CMR_INSURANCE, line.cmrInsurer()),
          line.existingId() != null);
      if (line.km() != null) {
        readings.save(
            new VehicleOdometerReading(
                vehicle.getId(), today, line.km(), OdometerSource.IMPORT, null, NOTE));
        vehicle.recordOdometer(line.km());
      }
    }
    for (VehicleLine line : checked.vehicles()) {
      UUID vehicleId = vehicleIds.get(plate(line.request().plate()));
      if (line.driverCode() != null) {
        UUID driverId =
            driverIds.computeIfAbsent(
                line.driverCode(), code -> drivers.findByCode(code).orElseThrow().getId());
        atRow(
            line.row(),
            () ->
                assignments.assignDriver(
                    vehicleId, new AssignDriverRequest(driverId, today, NOTE)));
      }
      if (line.trailerPlate() != null) {
        UUID trailerId =
            vehicleIds.computeIfAbsent(
                line.trailerPlate(), p -> vehicles.findByPlate(p).orElseThrow().getId());
        atRow(
            line.row(),
            () ->
                assignments.assignTrailer(
                    vehicleId, new AssignTrailerRequest(trailerId, today, NOTE)));
      }
    }
    Result result = result(checked, true);
    audit.record(
        AuditEvent.FLEET_IMPORTED,
        "FLEET_IMPORT",
        result.vehicles()
            + " araç, "
            + result.drivers()
            + " sürücü, "
            + result.documents()
            + " belge, "
            + result.assignments()
            + " eşleme, "
            + result.updated()
            + " güncelleme");
    return result;
  }

  // --- Dosya okuma

  private record SheetRows(List<Cells> rows, Set<String> header) {}

  private Map<ImportSheet, SheetRows> read(String fileName, byte[] content) {
    if (fileName == null || !fileName.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "FLEET_IMPORT_FILE_TYPE",
          "Yalnız .xlsx (Excel) dosyası yüklenebilir; şablonu indirip doldurun.");
    }
    if (content == null || content.length == 0) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "FLEET_IMPORT_FILE_EMPTY", "Dosya boş.");
    }
    if (content.length > MAX_BYTES) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "FLEET_IMPORT_FILE_TOO_LARGE",
          "Dosya en çok " + MAX_BYTES / (1024 * 1024) + " MB olabilir.");
    }
    requireClean(fileName, content);
    Map<ImportSheet, SheetRows> sheets = new EnumMap<>(ImportSheet.class);
    try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(content))) {
      for (Sheet sheet : workbook) {
        String key = columnKey(sheet.getSheetName());
        if ("ARACLAR".equals(key)) {
          sheets.put(ImportSheet.VEHICLE, rows(sheet, VEHICLE_ALIASES));
        } else if ("SURUCULER".equals(key)) {
          sheets.put(ImportSheet.DRIVER, rows(sheet, Map.of()));
        }
      }
    } catch (IOException | RuntimeException ex) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "FLEET_IMPORT_FILE_INVALID",
          "Dosya okunamadı; Excel'de .xlsx olarak kaydedip yeniden deneyin.");
    }
    if (sheets.isEmpty()) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "FLEET_IMPORT_HEADER",
          "Dosyada \"Araçlar\" ya da \"Sürücüler\" sayfası bulunamadı.");
    }
    requireHeader(sheets.get(ImportSheet.VEHICLE), VEHICLE_SHEET, VEHICLE_COLUMNS);
    requireHeader(sheets.get(ImportSheet.DRIVER), DRIVER_SHEET, DRIVER_COLUMNS);
    int total = sheets.values().stream().mapToInt(s -> s.rows().size()).sum();
    if (total == 0) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "FLEET_IMPORT_EMPTY", "Dosyada başlıktan sonra satır yok.");
    }
    if (sheets.values().stream().anyMatch(s -> s.rows().size() > MAX_ROWS)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "FLEET_IMPORT_TOO_LARGE",
          "Bir sayfada en çok " + MAX_ROWS + " satır olabilir.");
    }
    return sheets;
  }

  private void requireClean(String fileName, byte[] content) {
    String threat;
    try {
      threat = scanner.findThreat(new ByteArrayInputStream(content));
    } catch (IOException ex) {
      throw new BusinessException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "FILE_SCAN_UNAVAILABLE",
          "Dosya şu anda taranamıyor. Lütfen biraz sonra tekrar deneyin.");
    }
    if (threat != null) {
      audit.record(AuditEvent.FILE_REJECTED, fileName, threat);
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "FILE_INFECTED",
          "Dosyada zararlı içerik bulundu, yüklenmedi.");
    }
  }

  private static SheetRows rows(Sheet sheet, Map<String, String> aliases) {
    Row first = sheet.getRow(sheet.getFirstRowNum());
    List<String> header = new ArrayList<>();
    if (first != null) {
      for (int i = 0; i < first.getLastCellNum(); i++) {
        Object value = first.getCell(i) == null ? null : value(first.getCell(i));
        String key = value == null ? "" : columnKey(value.toString());
        header.add(aliases.getOrDefault(key, key));
      }
    }
    List<Cells> rows = new ArrayList<>();
    for (int r = sheet.getFirstRowNum() + 1; r <= sheet.getLastRowNum(); r++) {
      Row row = sheet.getRow(r);
      if (row == null) {
        continue;
      }
      Map<String, Object> values = new HashMap<>();
      for (int i = 0; i < header.size(); i++) {
        Cell cell = row.getCell(i);
        Object value = cell == null ? null : value(cell);
        if (value != null && !header.get(i).isEmpty()) {
          values.putIfAbsent(header.get(i), value);
        }
      }
      if (!values.isEmpty()) {
        rows.add(new Cells(r + 1, values));
      }
    }
    return new SheetRows(rows, new HashSet<>(header));
  }

  private static void requireHeader(SheetRows sheet, String name, List<Column> columns) {
    if (sheet == null || sheet.rows().isEmpty()) {
      return;
    }
    List<String> missing =
        columns.stream()
            .filter(column -> column.label().endsWith("*"))
            .filter(column -> !sheet.header().contains(column.key()))
            .map(column -> column.label().replace("*", ""))
            .toList();
    if (!missing.isEmpty()) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "FLEET_IMPORT_HEADER",
          name + " sayfasında şu sütunlar bulunamadı: " + String.join(", ", missing) + ".");
    }
  }

  private static Object value(Cell cell) {
    CellType type =
        cell.getCellType() == CellType.FORMULA
            ? cell.getCachedFormulaResultType()
            : cell.getCellType();
    return switch (type) {
      case NUMERIC ->
          DateUtil.isCellDateFormatted(cell)
              ? cell.getLocalDateTimeCellValue().toLocalDate()
              : BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros();
      case STRING -> {
        String text = cell.getStringCellValue().strip();
        yield text.isEmpty() ? null : text;
      }
      case BOOLEAN -> cell.getBooleanCellValue();
      default -> null;
    };
  }

  // --- Denetim

  private Checked check(Map<ImportSheet, SheetRows> sheets, boolean updateExisting) {
    Map<String, PersonnelDocumentType> docTypes = new HashMap<>();
    personnelTypes
        .findByActiveTrueOrderByNameAsc()
        .forEach(
            type -> {
              docTypes.put(columnKey(type.getCode()), type);
              docTypes.putIfAbsent(columnKey(type.getName()), type);
            });
    Map<String, Branch> branchesByCode = branchKeys(branches.findAll(), companies.findAll());
    Set<UUID> allowed = scope.allowedOrNull();

    List<DriverLine> driverLines = new ArrayList<>();
    Set<String> driverCodes = new HashSet<>();
    Set<String> nationalIds = new HashSet<>();
    SheetRows driverSheet = sheets.get(ImportSheet.DRIVER);
    for (Cells c : driverSheet == null ? List.<Cells>of() : driverSheet.rows()) {
      driverLines.add(
          driverLine(
              c, branchesByCode, allowed, driverCodes, nationalIds, updateExisting, docTypes));
    }

    List<Cells> vehicleCells = new ArrayList<>();
    List<VehicleLine> vehicleLines = new ArrayList<>();
    Map<String, VehicleKind> filePlates = new HashMap<>();
    SheetRows vehicleSheet = sheets.get(ImportSheet.VEHICLE);
    VehicleLookups lookups = vehicleSheet == null ? null : vehicleLookups();
    for (Cells c : vehicleSheet == null ? List.<Cells>of() : vehicleSheet.rows()) {
      vehicleCells.add(c);
      vehicleLines.add(
          vehicleLine(c, branchesByCode, allowed, filePlates, updateExisting, lookups));
    }
    // Sürücü ve dorse başvuruları tüm satırlar okunduktan sonra (dorse dosyada sonra gelebilir).
    Set<String> usedDrivers = new HashSet<>();
    Set<String> usedTrailers = new HashSet<>();
    List<VehicleLine> resolved = new ArrayList<>();
    for (int i = 0; i < vehicleLines.size(); i++) {
      Cells c = vehicleCells.get(i);
      VehicleLine line = vehicleLines.get(i);
      VehicleKind kind = line.request() == null ? null : line.request().kind();
      if (line.driverCode() != null) {
        checkDriverReference(c, line.driverCode(), kind, driverCodes, allowed, usedDrivers);
      }
      if (line.trailerPlate() != null) {
        checkTrailerReference(c, line.trailerPlate(), kind, filePlates, allowed, usedTrailers);
      }
      resolved.add(
          new VehicleLine(
              c.row(ImportSheet.VEHICLE, line.row().key(), line.row().name()),
              line.request(),
              line.km(),
              line.documents(),
              line.driverCode(),
              line.trailerPlate(),
              line.existingId(),
              line.cmrInsurer()));
    }
    return new Checked(driverLines, resolved);
  }

  /**
   * Şirket kodu, kısa adı ve unvanı ile etkin takip sağlayıcısı adı anahtarlanır; aynı anahtar iki
   * şirkette varsa kod önce gelir (kod tekildir).
   */
  private VehicleLookups vehicleLookups() {
    Map<String, UUID> byKey = new HashMap<>();
    List<Company> all = companies.findAll();
    all.forEach(company -> byKey.put(columnKey(company.getCode()), company.getId()));
    all.forEach(
        company -> {
          byKey.putIfAbsent(columnKey(company.getShortName()), company.getId());
          byKey.putIfAbsent(columnKey(company.getTitle()), company.getId());
        });
    Map<String, UUID> providers = new HashMap<>();
    trackingProviders
        .findByEnabledTrueOrderByNameAsc()
        .forEach(provider -> providers.put(columnKey(provider.getName()), provider.getId()));
    return new VehicleLookups(byKey, providers, new HashSet<>());
  }

  private DriverLine driverLine(
      Cells c,
      Map<String, Branch> branchesByCode,
      Set<UUID> allowed,
      Set<String> driverCodes,
      Set<String> nationalIds,
      boolean updateExisting,
      Map<String, PersonnelDocumentType> docTypes) {
    String code = c.text("SURUCU_KODU", "Sürücü kodu", 50, true);
    if (code != null) {
      if (!driverCodes.add(code)) {
        c.error("Sürücü kodu dosyada iki kez var: " + code + ".");
      } else if (!updateExisting
          && (drivers.findByCode(code).isPresent()
              || accounts.findByCode(DRIVER_ACCOUNT_PREFIX + code).isPresent())) {
        c.error("Sürücü kodu zaten kayıtlı: " + code + ".");
      }
    }
    String fullName = c.text("AD_SOYAD", "Ad soyad", 200, true);
    UUID branchId = branch(c, branchesByCode, allowed, true);
    String phone = c.text("TELEFON", "Telefon", 30, false);
    String licenseClass = c.text("EHLIYET_SINIFI", "Ehliyet sınıfı", 20, false);
    DriverStatus statusCell = c.choice("DURUM", "Durum", DRIVER_STATUSES, null);
    LocalDate hireDate = c.date("ISE_GIRIS", "İşe giriş");
    String nationality = c.text("UYRUK", "Uyruk", 10, false);
    if (nationality != null) {
      nationality = nationality.toUpperCase(Locale.ROOT);
      if (!NATIONALITY.matcher(nationality).matches()) {
        c.error("Uyruk iki harfli ülke kodu olmalı (ör. TR).");
      }
    }
    String nationalId = c.text("TC_KIMLIK_NO", "T.C. kimlik no", 20, false);
    Driver byHash = null;
    if (nationalId != null) {
      nationalId = WHITESPACE.matcher(nationalId).replaceAll("");
      if (!TaxNumbers.isValidTckn(nationalId)) {
        c.error("T.C. kimlik numarası geçersiz.");
      } else {
        String hash = protector.hash(nationalId);
        byHash = drivers.findByNationalIdHash(hash).orElse(null);
        if (!nationalIds.add(hash)) {
          c.error("Bu T.C. kimlik numarası dosyada iki kez var.");
        } else if (byHash != null && !updateExisting) {
          c.error("Bu T.C. kimlik numarası başka bir sürücüde kayıtlı.");
        }
      }
    }
    String address = c.text("ADRES", "Adres", 500, false);
    Map<DocumentType, LocalDate> docs = c.documents(DRIVER_DOCUMENTS);
    PersonnelDoc personnelDoc = personnelDoc(c, docTypes);
    Driver match = updateExisting ? matchDriver(c, code, byHash, allowed) : null;
    UpdateDriverRequest update = null;
    if (match != null) {
      c.update();
      update =
          new UpdateDriverRequest(
              fullName,
              phone != null ? phone : match.getPhone(),
              licenseClass != null ? licenseClass : match.getLicenseClass(),
              statusCell != null ? statusCell : match.getStatus(),
              branchId,
              hireDate != null ? hireDate : match.getHireDate(),
              nationality != null ? nationality : match.getNationality(),
              nationalId,
              address);
    }
    CreateDriverRequest request =
        new CreateDriverRequest(
            code,
            fullName,
            phone,
            licenseClass,
            statusCell == null ? DriverStatus.ACTIVE : statusCell,
            branchId,
            hireDate,
            nationality,
            nationalId,
            address);
    return new DriverLine(
        c.row(ImportSheet.DRIVER, match != null ? match.getCode() : code, fullName),
        request,
        update,
        match == null ? null : match.getId(),
        docs,
        personnelDoc);
  }

  /**
   * "Eşleşirse güncelle": önce T.C. kimlik no, yoksa sürücü kodu. İkisi farklı sürücüye çıkarsa ya
   * da sürücü kapsam dışındaysa satır hatalıdır; hiçbiri eşleşmezse satır yeni kayıttır.
   */
  private Driver matchDriver(Cells c, String code, Driver byHash, Set<UUID> allowed) {
    Driver byCode = code == null ? null : drivers.findByCode(code).orElse(null);
    if (byHash != null && byCode != null && !byHash.getId().equals(byCode.getId())) {
      c.error("Sürücü kodu ve T.C. kimlik no farklı sürücülere ait.");
      return null;
    }
    Driver match = byHash != null ? byHash : byCode;
    if (match == null) {
      if (code != null && accounts.findByCode(DRIVER_ACCOUNT_PREFIX + code).isPresent()) {
        c.error("Sürücü cari kodu zaten kayıtlı: " + code + ".");
      }
      return null;
    }
    if (!visible(match.getBranchId(), allowed)) {
      c.error("Eşleşen sürücü iş yeri kapsamınız dışında: " + match.getCode() + ".");
      return null;
    }
    if (code != null && !match.getCode().equals(code)) {
      c.warning("T.C. kimlik no " + match.getCode() + " sürücüsüyle eşleşti; kod değişmez.");
    }
    return match;
  }

  /**
   * Belge türü / no / bitiş sütunları: tür yoksa diğer ikisi boş olmalı; tür kuralları kayıttakiyle
   * aynı.
   */
  private PersonnelDoc personnelDoc(Cells c, Map<String, PersonnelDocumentType> docTypes) {
    String typeText = c.text("BELGE_TURU", "Belge türü", 100, false);
    String number = c.text("BELGE_NO", "Belge no", 100, false);
    LocalDate expiresOn = c.date("BELGE_BITIS", "Belge bitiş");
    if (typeText == null) {
      if (number != null || expiresOn != null) {
        c.error("Belge türü boş; belge no ve bitiş için tür yazılmalı.");
      }
      return null;
    }
    PersonnelDocumentType type = docTypes.get(columnKey(typeText));
    if (type == null) {
      c.error("Belge türü bulunamadı ya da pasif: " + typeText + ".");
      return null;
    }
    if (type.isHasExpiry() && expiresOn == null) {
      c.error(type.getName() + " için belge bitiş tarihi girilmelidir.");
    } else if (!type.isHasExpiry() && expiresOn != null) {
      c.error(type.getName() + " süresiz bir belgedir; belge bitiş tarihi girilmez.");
    }
    return new PersonnelDoc(type.getId(), number, expiresOn);
  }

  private VehicleLine vehicleLine(
      Cells c,
      Map<String, Branch> branchesByCode,
      Set<UUID> allowed,
      Map<String, VehicleKind> filePlates,
      boolean updateExisting,
      VehicleLookups lookups) {
    String rawPlate = c.text("PLAKA", "Plaka", 20, true);
    String plate = rawPlate == null ? null : plate(rawPlate);
    VehicleKind kind = c.required(c.choice("TUR", "Tür", KINDS, null), "TUR", "Tür");
    Vehicle match = null;
    if (plate != null) {
      if (filePlates.containsKey(plate)) {
        c.error("Plaka dosyada iki kez var: " + plate + ".");
      } else {
        filePlates.put(plate, kind);
        Vehicle found = vehicles.findByPlate(plate).orElse(null);
        if (found != null) {
          match = matchVehicle(c, found, kind, updateExisting, allowed);
        }
      }
    }
    Ownership ownership =
        c.required(c.choice("SAHIPLIK", "Sahiplik", OWNERSHIPS, null), "SAHIPLIK", "Sahiplik");
    VehicleStatus statusCell = c.choice("DURUM", "Durum", VEHICLE_STATUSES, null);
    UUID branchCell = branch(c, branchesByCode, allowed, allowed != null && match == null);
    String brand = c.text("MARKA", "Marka", 100, false);
    String model = c.text("MODEL", "Model", 100, false);
    Integer modelYear = c.integer("MODEL_YILI", "Model yılı", 1950, clock.today().getYear() + 1);
    BigDecimal capacityTon = c.decimal("KAPASITE_TON", "Kapasite ton", 3);
    BigDecimal capacityM3 = c.decimal("KAPASITE_M3", "Kapasite m3", 3);
    Integer capacityPallet = c.integer("KAPASITE_PALET", "Kapasite palet", 0, 1000);
    String fuel = c.text("YAKIT", "Yakıt", 20, false);
    String chassis = c.text("SASI_NO", "Şasi no", 30, false);
    String engine = c.text("MOTOR_NO", "Motor no", 30, false);
    String registrationSerial = c.text("RUHSAT_SERI_NO", "Ruhsat seri no", 30, false);
    LocalDate registrationDate = c.date("RUHSAT_TARIHI", "Ruhsat tarihi");
    BodyType bodyType = c.choice("KASA_TIPI", "Kasa tipi", BODY_TYPES, null);
    Boolean refrigeratedCell = c.choice("SOGUTMALI", "Soğutmalı", BOOLEANS, null);
    BigDecimal km = c.decimal("GUNCEL_KM", "Güncel km", 1);
    if (km != null && km.compareTo(MAX_KM) > 0) {
      c.error("Güncel km çok büyük.");
    }
    if (km != null
        && match != null
        && match.getOdometerKm() != null
        && km.compareTo(match.getOdometerKm()) <= 0) {
      c.warning("Güncel km kayıtlı sayaçtan büyük değil; km güncellenmedi.");
      km = null;
    }
    Map<DocumentType, LocalDate> docs = c.documents(VEHICLE_DOCUMENTS);
    String driverCode = c.text("SURUCU_KODU", "Sürücü kodu", 50, false);
    String trailer = c.text("DORSE_PLAKA", "Dorse plaka", 20, false);
    String description = c.text("ACIKLAMA", "Açıklama", 1000, false);
    UUID registeredCompany = company(c, lookups, "KAYITLI_FIRMA", "Kayıtlı firma");
    UUID authorityCompany = company(c, lookups, "L2_FIRMASI", "L2 firması");
    String seyir = c.text("SEYIR", "Seyir", 100, false);
    String coolingBrand = c.text("SOGUTUCU_MARKA", "Soğutucu marka", 100, false);
    String coolingModel = c.text("SOGUTUCU_MODEL", "Soğutucu model", 100, false);
    Integer coolingYear =
        c.integer("SOGUTUCU_YIL", "Soğutucu yıl", 1950, clock.today().getYear() + 1);
    String coolingSerial = c.text("SOGUTUCU_SERI", "Soğutucu seri", 100, false);
    Tracking tracking = tracking(c, lookups, match);
    String cmrInsurer = c.text("CMR_SIGORTACISI", "CMR sigortacısı", 100, false);
    if (cmrInsurer != null && !docs.containsKey(DocumentType.CMR_INSURANCE)) {
      description = cmrNote(c, cmrInsurer, pick(description, match, Vehicle::getDescription));
      cmrInsurer = null;
    }
    // Güncellemede boş hücre mevcut değeri korur; dosyada olmayan alanlar (takip, taşeron, depo)
    // da.
    SaveVehicleRequest request =
        new SaveVehicleRequest(
            plate,
            kind,
            pick(brand, match, Vehicle::getBrand),
            pick(model, match, Vehicle::getModel),
            pick(modelYear, match, Vehicle::getModelYear),
            pick(capacityTon, match, Vehicle::getCapacityTon),
            pick(capacityM3, match, Vehicle::getCapacityM3),
            pick(capacityPallet, match, Vehicle::getCapacityPallet),
            pick(fuel, match, Vehicle::getFuelType),
            ownership,
            statusCell != null
                ? statusCell
                : match != null ? match.getStatus() : VehicleStatus.ACTIVE,
            pick(branchCell, match, Vehicle::getBranchId),
            pick(tracking.providerId(), match, Vehicle::getTrackingProviderId),
            pick(tracking.serial(), match, Vehicle::getTrackingDeviceSerial),
            pick(chassis, match, Vehicle::getChassisNo),
            pick(engine, match, Vehicle::getEngineNo),
            pick(registrationSerial, match, Vehicle::getRegistrationSerial),
            pick(registrationDate, match, Vehicle::getRegistrationDate),
            pick(bodyType, match, Vehicle::getBodyType),
            refrigeratedCell != null ? refrigeratedCell : match != null && match.isRefrigerated(),
            pick(description, match, Vehicle::getDescription),
            pick(null, match, Vehicle::getCarrierAccountId),
            pick(null, match, Vehicle::getMarketDriverName),
            pick(null, match, Vehicle::getMarketDriverPhone),
            pick(null, match, Vehicle::getTankCapacityLiters),
            pick(registeredCompany, match, Vehicle::getRegisteredCompanyId),
            pick(authorityCompany, match, Vehicle::getAuthorityCompanyId),
            pick(seyir, match, Vehicle::getSeyirInfo),
            pick(coolingBrand, match, Vehicle::getCoolingUnitBrand),
            pick(coolingModel, match, Vehicle::getCoolingUnitModel),
            pick(coolingYear, match, Vehicle::getCoolingUnitYear),
            pick(coolingSerial, match, Vehicle::getCoolingUnitSerial));
    return new VehicleLine(
        c.row(ImportSheet.VEHICLE, plate, brand),
        request,
        km,
        docs,
        driverCode,
        trailer == null ? null : plate(trailer),
        match == null ? null : match.getId(),
        cmrInsurer);
  }

  /**
   * Bitişsiz CMR sigortacısı yalnız bilgidir: açıklamaya bir kez eklenir (yeniden yüklemede
   * çoğalmaz), satır uyarı taşır; açıklama 1000 karakteri aşacaksa yazılmaz.
   */
  private static String cmrNote(Cells c, String insurer, String description) {
    String note = "CMR sigortacısı: " + insurer;
    if (description != null && description.contains(note)) {
      return description;
    }
    String joined = description == null ? note : description + " · " + note;
    if (joined.length() > 1000) {
      c.warning("CMR bitiş tarihi yok; açıklama dolu olduğundan sigortacı yazılmadı.");
      return description;
    }
    c.warning("CMR bitiş tarihi yok; sigortacı açıklamaya yazıldı.");
    return joined;
  }

  /**
   * Şirket kodu ya da adı (büyük/küçük harf, Türkçe karakter duyarsız); bulunamazsa satır hatası.
   */
  private static UUID company(Cells c, VehicleLookups lookups, String key, String label) {
    String text = c.text(key, label, 300, false);
    if (text == null) {
      return null;
    }
    UUID id = lookups.companies().get(columnKey(text));
    if (id == null) {
      c.error(label + " bulunamadı: " + text + " (şirket kodu ya da adı).");
    }
    return id;
  }

  /** Satırdaki takip sağlayıcısı ve cihaz no; ikisi de boşsa boş. */
  private record Tracking(UUID providerId, String serial) {}

  /**
   * Takip sağlayıcısı ada göre (etkin olanlar) bulunur; cihaz no sağlayıcı ister (hücre boşsa
   * güncellenen aracın sağlayıcısı) ve aynı sağlayıcıda tekildir: dosyada iki kez ya da başka
   * kayıtlı araçta olamaz.
   */
  private Tracking tracking(Cells c, VehicleLookups lookups, Vehicle match) {
    String providerText = c.text("TAKIP_SAGLAYICI", "Takip sağlayıcı", 100, false);
    String serial = c.text("TAKIP_CIHAZ_NO", "Takip cihaz no", 60, false);
    UUID providerId = null;
    if (providerText != null) {
      providerId = lookups.providers().get(columnKey(providerText));
      if (providerId == null) {
        c.error("Takip sağlayıcı bulunamadı ya da etkin değil: " + providerText + ".");
        return new Tracking(null, null);
      }
    }
    if (serial == null) {
      return new Tracking(providerId, null);
    }
    UUID effective = providerId;
    if (effective == null && match != null) {
      effective = match.getTrackingProviderId();
    }
    if (effective == null) {
      c.error("Takip cihaz no için takip sağlayıcı girilmelidir.");
      return new Tracking(null, null);
    }
    UUID own = match == null ? null : match.getId();
    if (!lookups.devices().add(effective + "|" + serial)) {
      c.error("Takip cihazı dosyada iki kez var: " + serial + ".");
    } else if (vehicles
        .findFirstByTrackingProviderIdAndTrackingDeviceSerial(effective, serial)
        .filter(other -> !other.getId().equals(own))
        .isPresent()) {
      c.error("Takip cihazı başka bir araçta kayıtlı: " + serial + ".");
    }
    return new Tracking(effective, serial);
  }

  /** Hücre doluysa hücre, değilse (güncellemede) mevcut kaydın değeri. */
  private static <T> T pick(T cell, Vehicle existing, Function<Vehicle, T> getter) {
    return cell != null || existing == null ? cell : getter.apply(existing);
  }

  /**
   * Plakası kayıtlı araç: "eşleşirse güncelle" kapalıysa hata; açıkken kapsam ve tür denetlenir,
   * uygunsa satır güncelleme olur.
   */
  private Vehicle matchVehicle(
      Cells c, Vehicle found, VehicleKind kind, boolean updateExisting, Set<UUID> allowed) {
    if (!updateExisting) {
      c.error("Plaka zaten kayıtlı: " + found.getPlate() + ".");
      return null;
    }
    if (!visible(found.getBranchId(), allowed)) {
      c.error("Plaka iş yeri kapsamınız dışında: " + found.getPlate() + ".");
      return null;
    }
    if (kind != null && kind != found.getKind()) {
      c.error("Kayıtlı aracın türü değiştirilemez: " + found.getPlate() + ".");
      return null;
    }
    c.update();
    return found;
  }

  private void checkDriverReference(
      Cells c,
      String code,
      VehicleKind kind,
      Set<String> fileDrivers,
      Set<UUID> allowed,
      Set<String> used) {
    if (kind == VehicleKind.TRAILER) {
      c.error("Dorseye sürücü atanmaz.");
      return;
    }
    Driver existing =
        fileDrivers.contains(code)
            ? null
            : drivers
                .findByCode(code)
                .filter(d -> allowed == null || allowed.contains(d.getBranchId()))
                .orElse(null);
    if (existing == null && !fileDrivers.contains(code)) {
      c.error("Sürücü bulunamadı: " + code + ".");
    } else if (!used.add(code)) {
      c.error("Sürücü dosyada birden çok araca atanmış: " + code + ".");
    } else if (existing != null) {
      driverAssignments
          .findFirstByDriverIdAndValidToIsNull(existing.getId())
          .ifPresent(
              current ->
                  c.warning(
                      code
                          + " sürücüsü şu an "
                          + plateFor(current.getVehicleId(), allowed)
                          + " aracında; kayıtta o eşleme kapanır."));
    }
  }

  private void checkTrailerReference(
      Cells c,
      String trailerPlate,
      VehicleKind kind,
      Map<String, VehicleKind> filePlates,
      Set<UUID> allowed,
      Set<String> used) {
    if (kind == VehicleKind.TRAILER) {
      c.error("Dorseye dorse bağlanamaz.");
      return;
    }
    VehicleKind trailerKind;
    Vehicle existing = null;
    if (filePlates.containsKey(trailerPlate)) {
      trailerKind = filePlates.get(trailerPlate);
    } else {
      existing =
          vehicles
              .findByPlate(trailerPlate)
              .filter(v -> visible(v.getBranchId(), allowed))
              .orElse(null);
      if (existing == null) {
        c.error("Dorse bulunamadı: " + trailerPlate + ".");
        return;
      }
      trailerKind = existing.getKind();
    }
    if (trailerKind != VehicleKind.TRAILER) {
      c.error(trailerPlate + " dorse değil.");
    } else if (!used.add(trailerPlate)) {
      c.error("Dorse dosyada birden çok çekiciye bağlanmış: " + trailerPlate + ".");
    } else if (existing != null) {
      trailerAssignments
          .findFirstByTrailerIdAndValidToIsNull(existing.getId())
          .ifPresent(
              current ->
                  c.warning(
                      trailerPlate
                          + " dorsesi şu an "
                          + plateFor(current.getTractorId(), allowed)
                          + " çekicisinde; kayıtta o eşleme kapanır."));
    }
  }

  /** Uyarıdaki araç plakası; kullanıcının kapsamı dışındaki araç için genel ifade. */
  private String plateFor(UUID vehicleId, Set<UUID> allowed) {
    return vehicles
        .findById(vehicleId)
        .filter(v -> visible(v.getBranchId(), allowed))
        .map(Vehicle::getPlate)
        .orElse("başka bir");
  }

  private static boolean visible(UUID branchId, Set<UUID> allowed) {
    return branchId == null || allowed == null || allowed.contains(branchId);
  }

  /**
   * "İş yeri kodu" hücresinin anahtarları (2026-12-05): önce iş yeri kodu, sonra etkin iş yerinin
   * adı, en son tek etkin iş yeri olan şirketin kodu, kısa adı ve unvanı. Müşteri dosyalarında bu
   * sütuna çoğu kez şirket adı yazılır ("RKV Lojistik"); şirketin tek iş yeri varsa o seçilir,
   * birden çok iş yeri varsa şirket adı belirsizdir ve eşlenmez. Büyük/küçük harf ve Türkçe
   * karakter duyarsız ({@link #columnKey}).
   */
  static Map<String, Branch> branchKeys(List<Branch> all, List<Company> companyList) {
    Map<String, Branch> keys = new HashMap<>();
    all.forEach(branch -> keys.put(columnKey(branch.getCode()), branch));
    List<Branch> active = all.stream().filter(Branch::isActive).toList();
    active.forEach(branch -> keys.putIfAbsent(columnKey(branch.getName()), branch));
    Map<UUID, List<Branch>> byCompany = new HashMap<>();
    active.forEach(
        branch ->
            byCompany.computeIfAbsent(branch.getCompanyId(), id -> new ArrayList<>()).add(branch));
    for (Company company : companyList) {
      List<Branch> own = byCompany.getOrDefault(company.getId(), List.of());
      if (own.size() != 1) {
        continue;
      }
      for (String name :
          new String[] {company.getCode(), company.getShortName(), company.getTitle()}) {
        if (name != null && !name.isBlank()) {
          keys.putIfAbsent(columnKey(name), own.get(0));
        }
      }
    }
    return keys;
  }

  /** İş yeri koduyla: var mı, kapsamda mı, aktif mi (şirketi dahil). */
  private UUID branch(
      Cells c, Map<String, Branch> branchesByCode, Set<UUID> allowed, boolean required) {
    String code = c.text("IS_YERI_KODU", "İş yeri kodu", 50, false);
    if (code == null) {
      if (required) {
        c.error(
            allowed != null
                ? "İş yeri kodu boş; yalnız kendi iş yerlerinize kayıt açabilirsiniz."
                : "İş yeri kodu boş.");
      }
      return null;
    }
    Branch branch = branchesByCode.get(columnKey(code));
    if (branch == null) {
      c.error(
          "İş yeri bulunamadı: "
              + code
              + " (iş yeri kodu ya da adı; tek iş yeri olan şirketin adı da olur).");
      return null;
    }
    if (allowed != null && !allowed.contains(branch.getId())) {
      c.error("İş yeri kapsamınız dışında: " + code + ".");
      return null;
    }
    try {
      scope.requireNew(branch.getId());
    } catch (BusinessException ex) {
      c.error(ex.getMessage());
      return null;
    }
    return branch.getId();
  }

  // --- Kayıt yardımcıları

  /**
   * Belge bitişleri: yenilenen belge yeni kayıttır. Güncellemede kayıtlı aynı tür + aynı bitişli
   * belge tekrar yazılmaz.
   */
  private void saveDocuments(
      SubjectType type,
      UUID subjectId,
      Map<DocumentType, LocalDate> docs,
      Map<DocumentType, String> numbers,
      boolean existing) {
    List<ComplianceDocument> current =
        existing ? registry.listDocuments(type, subjectId) : List.of();
    docs.forEach(
        (docType, expiresOn) -> {
          boolean same =
              current.stream()
                  .anyMatch(d -> d.getDocType() == docType && expiresOn.equals(d.getExpiresOn()));
          if (!same) {
            documents.save(
                new ComplianceDocument(
                    type, subjectId, docType, numbers.get(docType), null, expiresOn));
          }
        });
  }

  /** Satırdaki kullanıcı tanımlı belge; kayıtlı aynı tür + no + bitiş tekrar yazılmaz. */
  private void savePersonnelDoc(DriverLine line, UUID driverId) {
    PersonnelDoc doc = line.personnelDoc();
    if (doc == null) {
      return;
    }
    boolean same =
        line.existingId() != null
            && driverDocuments.findByDriverIdOrderByCreatedAtDesc(driverId).stream()
                .anyMatch(
                    d ->
                        d.getDocumentTypeId().equals(doc.typeId())
                            && java.util.Objects.equals(d.getNumber(), doc.number())
                            && java.util.Objects.equals(d.getExpiresOn(), doc.expiresOn()));
    if (!same) {
      atRow(
          line.row(),
          () ->
              personnelDocuments.addDocument(
                  driverId,
                  new SaveDriverDocumentRequest(
                      doc.typeId(), doc.number(), null, doc.expiresOn(), NOTE)));
    }
  }

  /** Kayıt sırasında çıkan iş kuralı hatası hangi satırda olduğunu söyler; işlem geri alınır. */
  private static <T> T atRow(ImportRow row, Supplier<T> work) {
    try {
      return work.get();
    } catch (BusinessException ex) {
      throw new BusinessException(
          ex.getStatus(),
          ex.getCode(),
          (row.sheet() == ImportSheet.VEHICLE ? VEHICLE_SHEET : DRIVER_SHEET)
              + " satır "
              + row.line()
              + ": "
              + ex.getMessage());
    }
  }

  private static Result result(Checked checked, boolean applied) {
    List<ImportRow> rows = new ArrayList<>();
    checked.drivers().forEach(d -> rows.add(d.row()));
    checked.vehicles().forEach(v -> rows.add(v.row()));
    int docs =
        checked.drivers().stream().mapToInt(d -> d.documents().size()).sum()
            + checked.vehicles().stream().mapToInt(v -> v.documents().size()).sum();
    int km = (int) checked.vehicles().stream().filter(v -> v.km() != null).count();
    docs += (int) checked.drivers().stream().filter(d -> d.personnelDoc() != null).count();
    int links =
        (int)
            (checked.vehicles().stream().filter(v -> v.driverCode() != null).count()
                + checked.vehicles().stream().filter(v -> v.trailerPlate() != null).count());
    int updated =
        (int)
            (checked.drivers().stream().filter(d -> d.existingId() != null).count()
                + checked.vehicles().stream().filter(v -> v.existingId() != null).count());
    return new Result(
        applied,
        checked.valid(),
        checked.vehicles().size(),
        checked.drivers().size(),
        docs,
        km,
        links,
        updated,
        rows);
  }

  private static void header(Sheet sheet, List<Column> columns, CellStyle bold) {
    Row row = sheet.createRow(0);
    for (int i = 0; i < columns.size(); i++) {
      Cell cell = row.createCell(i);
      cell.setCellValue(columns.get(i).label());
      cell.setCellStyle(bold);
      sheet.setColumnWidth(i, Math.max(12, columns.get(i).label().length() + 4) * 256);
    }
    sheet.createFreezePane(0, 1);
  }

  private static int hint(Sheet sheet, int r, String sheetName, Column column) {
    Row row = sheet.createRow(r);
    row.createCell(0).setCellValue(sheetName);
    row.createCell(1).setCellValue(column.label());
    row.createCell(2).setCellValue(column.hint());
    return r + 1;
  }

  // --- Saf yardımcılar (birim testli)

  /** Başlık, sayfa ve seçenek karşılaştırması: "T.C. kimlik no*" → "TC_KIMLIK_NO". */
  static String columnKey(String value) {
    return CsvRows.normalize(value.replace("*", "").replace(".", "").replaceAll("\\s+", " "));
  }

  /** Araç sayfası başlığının anahtarı; müşteri başlığı takma adla şablon sütununa eşlenir. */
  static String vehicleHeaderKey(String header) {
    String key = columnKey(header);
    return VEHICLE_ALIASES.getOrDefault(key, key);
  }

  static String plate(String value) {
    return FleetRegistryService.normalizePlate(value);
  }

  private static <E extends Enum<E>> Map<String, E> choices(E[] values, Map<String, E> labels) {
    Map<String, E> map = new HashMap<>(labels);
    for (E value : values) {
      map.put(value.name(), value);
    }
    return Map.copyOf(map);
  }

  private static Map<String, String> aliases(String... pairs) {
    Map<String, String> map = new HashMap<>();
    for (int i = 0; i < pairs.length; i += 2) {
      map.put(columnKey(pairs[i]), columnKey(pairs[i + 1]));
    }
    return Map.copyOf(map);
  }

  private static <V> Map<String, V> orderedMap(Object... pairs) {
    Map<String, V> map = new LinkedHashMap<>();
    for (int i = 0; i < pairs.length; i += 2) {
      @SuppressWarnings("unchecked")
      V value = (V) pairs[i + 1];
      map.put((String) pairs[i], value);
    }
    return map;
  }

  /** Bir veri satırı; okuma hataları satıra toplanır, ilk hatada durulmaz. */
  private static final class Cells {
    private final int line;
    private final Map<String, Object> values;
    private final List<String> errors = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private RowAction action = RowAction.CREATE;

    Cells(int line, Map<String, Object> values) {
      this.line = line;
      this.values = values;
    }

    void error(String message) {
      errors.add(message);
    }

    void warning(String message) {
      warnings.add(message);
    }

    void update() {
      action = RowAction.UPDATE;
    }

    ImportRow row(ImportSheet sheet, String key, String name) {
      return new ImportRow(
          sheet,
          line,
          key,
          name,
          action,
          errors.isEmpty() ? RowStatus.READY : RowStatus.ERROR,
          errors.isEmpty() ? null : String.join(" ", errors),
          warnings.isEmpty() ? null : String.join(" ", warnings));
    }

    String text(String key, String label, int max, boolean required) {
      Object value = values.get(key);
      String text =
          switch (value) {
            case null -> null;
            case BigDecimal number -> number.toPlainString();
            case LocalDate date -> date.toString();
            default -> value.toString().strip();
          };
      if (text == null || text.isEmpty()) {
        if (required) {
          error(label + " boş.");
        }
        return null;
      }
      if (text.length() > max) {
        error(label + " en çok " + max + " karakter olabilir.");
        return null;
      }
      return text;
    }

    LocalDate date(String key, String label) {
      Object value = values.get(key);
      if (value == null || value instanceof LocalDate) {
        return (LocalDate) value;
      }
      try {
        return CsvRows.date(value.toString());
      } catch (RuntimeException ex) {
        error(label + " okunamadı: " + value + " (gg.aa.yyyy).");
        return null;
      }
    }

    BigDecimal decimal(String key, String label, int scale) {
      Object value = values.get(key);
      if (value == null) {
        return null;
      }
      BigDecimal number;
      try {
        number =
            value instanceof BigDecimal d
                ? d
                : CsvRows.amount(value.toString(), label).stripTrailingZeros();
      } catch (RuntimeException ex) {
        error(label + " okunamadı: " + value + ".");
        return null;
      }
      if (number.signum() < 0) {
        error(label + " eksi olamaz.");
        return null;
      }
      if (number.scale() > scale) {
        error(label + " en çok " + scale + " ondalık olabilir.");
        return null;
      }
      return number.scale() < 0 ? number.setScale(0) : number;
    }

    Integer integer(String key, String label, int min, int max) {
      BigDecimal number = decimal(key, label, Integer.MAX_VALUE);
      if (number == null) {
        return null;
      }
      if (number.scale() > 0) {
        error(label + " tam sayı olmalı.");
        return null;
      }
      if (number.compareTo(BigDecimal.valueOf(min)) < 0
          || number.compareTo(BigDecimal.valueOf(max)) > 0) {
        error(label + " " + min + " ile " + max + " arasında olmalı.");
        return null;
      }
      return number.intValueExact();
    }

    <V> V choice(String key, String label, Map<String, V> options, V fallback) {
      String text = text(key, label, 50, false);
      if (text == null) {
        return fallback;
      }
      V value = options.get(columnKey(text));
      if (value == null) {
        error(label + " geçersiz: " + text + ".");
      }
      return value == null ? fallback : value;
    }

    /** Seçenek boşsa (geçersiz değer zaten hatadır) zorunlu alan hatası. */
    <V> V required(V value, String key, String label) {
      if (value == null && !values.containsKey(key)) {
        error(label + " boş.");
      }
      return value;
    }

    Map<DocumentType, LocalDate> documents(Map<String, DocumentType> columns) {
      Map<DocumentType, LocalDate> docs = new EnumMap<>(DocumentType.class);
      columns.forEach(
          (label, type) -> {
            LocalDate date = date(columnKey(label), label);
            if (date != null) {
              docs.put(type, date);
            }
          });
      return docs;
    }
  }
}
