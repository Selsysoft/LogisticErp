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
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.domain.VehicleOdometerReading;
import org.ece.blackrose.fleet.repository.FleetRepositories.ComplianceDocumentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.TractorTrailerAssignmentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleDriverAssignmentRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleOdometerReadingRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.web.FleetDtos.AssignDriverRequest;
import org.ece.blackrose.fleet.web.FleetDtos.AssignTrailerRequest;
import org.ece.blackrose.fleet.web.FleetDtos.CreateDriverRequest;
import org.ece.blackrose.fleet.web.FleetDtos.SaveVehicleRequest;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.security.PersonalDataProtector;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.integration.service.CsvRows;
import org.ece.blackrose.organization.Branch;
import org.ece.blackrose.organization.BranchRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Araç, dorse, sürücü, belge bitiş tarihleri ve güncel km için .xlsx toplu içe aktarma (DA-2 2.6).
 *
 * <p>Dosya iki sayfalıdır: "Araçlar" ve "Sürücüler" (biri boş olabilir); ilk satır başlıktır, sütun
 * sırası serbesttir. Seçenekler kodla (TRACTOR) ya da Türkçe adıyla (Çekici) yazılabilir. Önce
 * önizlenir; kayıt ya hep ya hiçtir ve yalnız yeni kayıt açar (kayıtlı plaka ya da sürücü kodu
 * satır hatasıdır). Araç satırındaki sürücü kodu ve dorse plakası içe aktarma günü başlayan
 * geçerlilik tarihli eşleme olur; güncel km "IMPORT" kaynaklı km kaydı olarak yazılır. İş yeri
 * kapsamı satır bazında denetlenir; sınırlı kullanıcı iş yerisiz araç açamaz, kapsamı dışındaki
 * sürücü ve dorseyi göremez. T.C. kimlik no sürücü kartındaki kuralla (algoritma, tekillik,
 * şifreli/hash/maskeli) saklanır.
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
          new Column("Marka", ""),
          new Column("Model", ""),
          new Column("Model yılı", "2021"),
          new Column("Kapasite ton", "24,5"),
          new Column("Kapasite m3", ""),
          new Column("Kapasite palet", ""),
          new Column("Yakıt", ""),
          new Column("Şasi no", ""),
          new Column("Motor no", ""),
          new Column("Ruhsat seri no", ""),
          new Column("Ruhsat tarihi", "gg.aa.yyyy"),
          new Column(
              "Kasa tipi",
              "Tenteli, Kapalı kasa, Frigorifik, Açık kasa, Lowbed, Tanker, Damperli, Konteyner,"
                  + " Diğer"),
          new Column("Soğutmalı", "Evet, Hayır"),
          new Column("Güncel km", ""),
          new Column("Muayene bitiş", "gg.aa.yyyy"),
          new Column("Trafik sigortası bitiş", "gg.aa.yyyy"),
          new Column("Kasko bitiş", "gg.aa.yyyy"),
          new Column("K belgesi bitiş", "gg.aa.yyyy"),
          new Column("Egzoz bitiş", "gg.aa.yyyy"),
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
          new Column("Psikoteknik bitiş", "gg.aa.yyyy"));

  private static final Map<String, DocumentType> VEHICLE_DOCUMENTS =
      orderedMap(
          "Muayene bitiş", DocumentType.INSPECTION,
          "Trafik sigortası bitiş", DocumentType.TRAFFIC_INSURANCE,
          "Kasko bitiş", DocumentType.KASKO,
          "K belgesi bitiş", DocumentType.K_CERTIFICATE,
          "Egzoz bitiş", DocumentType.EXHAUST);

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

  private record VehicleLine(
      ImportRow row,
      SaveVehicleRequest request,
      BigDecimal km,
      Map<DocumentType, LocalDate> documents,
      String driverCode,
      String trailerPlate) {}

  private record DriverLine(
      ImportRow row, CreateDriverRequest request, Map<DocumentType, LocalDate> documents) {}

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
      TractorTrailerAssignmentRepository trailerAssignments) {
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
  public Result preview(String fileName, byte[] content) {
    return result(check(read(fileName, content)), false);
  }

  @Transactional
  public Result apply(String fileName, byte[] content) {
    Checked checked = check(read(fileName, content));
    if (!checked.valid()) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "FLEET_IMPORT_INVALID",
          "Dosyada hatalı satır var; önizlemedeki hataları düzeltip yeniden yükleyin.");
    }
    LocalDate today = clock.today();
    Map<String, UUID> driverIds = new HashMap<>();
    for (DriverLine line : checked.drivers()) {
      Driver driver = atRow(line.row(), () -> registry.createDriver(line.request()));
      driverIds.put(driver.getCode(), driver.getId());
      saveDocuments(SubjectType.DRIVER, driver.getId(), line.documents());
    }
    Map<String, UUID> vehicleIds = new HashMap<>();
    for (VehicleLine line : checked.vehicles()) {
      Vehicle vehicle =
          atRow(
              line.row(),
              () -> {
                Vehicle created = registry.createVehicle(line.request());
                // Plan sınırı sayımı (JDBC) sonraki satırda bu aracı görsün.
                vehicles.flush();
                return created;
              });
      vehicleIds.put(vehicle.getPlate(), vehicle.getId());
      saveDocuments(SubjectType.VEHICLE, vehicle.getId(), line.documents());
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
            + " eşleme");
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
          sheets.put(ImportSheet.VEHICLE, rows(sheet));
        } else if ("SURUCULER".equals(key)) {
          sheets.put(ImportSheet.DRIVER, rows(sheet));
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

  private static SheetRows rows(Sheet sheet) {
    Row first = sheet.getRow(sheet.getFirstRowNum());
    List<String> header = new ArrayList<>();
    if (first != null) {
      for (int i = 0; i < first.getLastCellNum(); i++) {
        Object value = first.getCell(i) == null ? null : value(first.getCell(i));
        header.add(value == null ? "" : columnKey(value.toString()));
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

  private Checked check(Map<ImportSheet, SheetRows> sheets) {
    Map<String, Branch> branchesByCode = new HashMap<>();
    branches.findAll().forEach(b -> branchesByCode.put(b.getCode().toUpperCase(Locale.ROOT), b));
    Set<UUID> allowed = scope.allowedOrNull();

    List<DriverLine> driverLines = new ArrayList<>();
    Set<String> driverCodes = new HashSet<>();
    Set<String> nationalIds = new HashSet<>();
    SheetRows driverSheet = sheets.get(ImportSheet.DRIVER);
    for (Cells c : driverSheet == null ? List.<Cells>of() : driverSheet.rows()) {
      driverLines.add(driverLine(c, branchesByCode, allowed, driverCodes, nationalIds));
    }

    List<Cells> vehicleCells = new ArrayList<>();
    List<VehicleLine> vehicleLines = new ArrayList<>();
    Map<String, VehicleKind> filePlates = new HashMap<>();
    SheetRows vehicleSheet = sheets.get(ImportSheet.VEHICLE);
    for (Cells c : vehicleSheet == null ? List.<Cells>of() : vehicleSheet.rows()) {
      vehicleCells.add(c);
      vehicleLines.add(vehicleLine(c, branchesByCode, allowed, filePlates));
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
              line.trailerPlate()));
    }
    return new Checked(driverLines, resolved);
  }

  private DriverLine driverLine(
      Cells c,
      Map<String, Branch> branchesByCode,
      Set<UUID> allowed,
      Set<String> driverCodes,
      Set<String> nationalIds) {
    String code = c.text("SURUCU_KODU", "Sürücü kodu", 50, true);
    if (code != null) {
      if (!driverCodes.add(code)) {
        c.error("Sürücü kodu dosyada iki kez var: " + code + ".");
      } else if (drivers.findByCode(code).isPresent()
          || accounts.findByCode(DRIVER_ACCOUNT_PREFIX + code).isPresent()) {
        c.error("Sürücü kodu zaten kayıtlı: " + code + ".");
      }
    }
    String fullName = c.text("AD_SOYAD", "Ad soyad", 200, true);
    UUID branchId = branch(c, branchesByCode, allowed, true);
    String phone = c.text("TELEFON", "Telefon", 30, false);
    String licenseClass = c.text("EHLIYET_SINIFI", "Ehliyet sınıfı", 20, false);
    DriverStatus status = c.choice("DURUM", "Durum", DRIVER_STATUSES, DriverStatus.ACTIVE);
    LocalDate hireDate = c.date("ISE_GIRIS", "İşe giriş");
    String nationality = c.text("UYRUK", "Uyruk", 10, false);
    if (nationality != null) {
      nationality = nationality.toUpperCase(Locale.ROOT);
      if (!NATIONALITY.matcher(nationality).matches()) {
        c.error("Uyruk iki harfli ülke kodu olmalı (ör. TR).");
      }
    }
    String nationalId = c.text("TC_KIMLIK_NO", "T.C. kimlik no", 20, false);
    if (nationalId != null) {
      nationalId = WHITESPACE.matcher(nationalId).replaceAll("");
      if (!TaxNumbers.isValidTckn(nationalId)) {
        c.error("T.C. kimlik numarası geçersiz.");
      } else {
        String hash = protector.hash(nationalId);
        if (!nationalIds.add(hash)) {
          c.error("Bu T.C. kimlik numarası dosyada iki kez var.");
        } else if (drivers.findByNationalIdHash(hash).isPresent()) {
          c.error("Bu T.C. kimlik numarası başka bir sürücüde kayıtlı.");
        }
      }
    }
    String address = c.text("ADRES", "Adres", 500, false);
    Map<DocumentType, LocalDate> docs = c.documents(DRIVER_DOCUMENTS);
    CreateDriverRequest request =
        new CreateDriverRequest(
            code,
            fullName,
            phone,
            licenseClass,
            status,
            branchId,
            hireDate,
            nationality,
            nationalId,
            address);
    return new DriverLine(c.row(ImportSheet.DRIVER, code, fullName), request, docs);
  }

  private VehicleLine vehicleLine(
      Cells c,
      Map<String, Branch> branchesByCode,
      Set<UUID> allowed,
      Map<String, VehicleKind> filePlates) {
    String rawPlate = c.text("PLAKA", "Plaka", 20, true);
    String plate = rawPlate == null ? null : plate(rawPlate);
    VehicleKind kind = c.required(c.choice("TUR", "Tür", KINDS, null), "TUR", "Tür");
    if (plate != null) {
      if (filePlates.containsKey(plate)) {
        c.error("Plaka dosyada iki kez var: " + plate + ".");
      } else {
        filePlates.put(plate, kind);
        if (vehicles.findByPlate(plate).isPresent()) {
          c.error("Plaka zaten kayıtlı: " + plate + ".");
        }
      }
    }
    Ownership ownership =
        c.required(c.choice("SAHIPLIK", "Sahiplik", OWNERSHIPS, null), "SAHIPLIK", "Sahiplik");
    VehicleStatus status = c.choice("DURUM", "Durum", VEHICLE_STATUSES, VehicleStatus.ACTIVE);
    UUID branchId = branch(c, branchesByCode, allowed, allowed != null);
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
    Boolean refrigerated = c.choice("SOGUTMALI", "Soğutmalı", BOOLEANS, false);
    BigDecimal km = c.decimal("GUNCEL_KM", "Güncel km", 1);
    if (km != null && km.compareTo(MAX_KM) > 0) {
      c.error("Güncel km çok büyük.");
    }
    Map<DocumentType, LocalDate> docs = c.documents(VEHICLE_DOCUMENTS);
    String driverCode = c.text("SURUCU_KODU", "Sürücü kodu", 50, false);
    String trailer = c.text("DORSE_PLAKA", "Dorse plaka", 20, false);
    String description = c.text("ACIKLAMA", "Açıklama", 1000, false);
    SaveVehicleRequest request =
        new SaveVehicleRequest(
            plate,
            kind,
            brand,
            model,
            modelYear,
            capacityTon,
            capacityM3,
            capacityPallet,
            fuel,
            ownership,
            status,
            branchId,
            null,
            null,
            chassis,
            engine,
            registrationSerial,
            registrationDate,
            bodyType,
            refrigerated,
            description,
            null,
            null,
            null,
            null);
    return new VehicleLine(
        c.row(ImportSheet.VEHICLE, plate, brand),
        request,
        km,
        docs,
        driverCode,
        trailer == null ? null : plate(trailer));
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
    Branch branch = branchesByCode.get(code.toUpperCase(Locale.ROOT));
    if (branch == null) {
      c.error("İş yeri bulunamadı: " + code + ".");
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

  private void saveDocuments(SubjectType type, UUID subjectId, Map<DocumentType, LocalDate> docs) {
    docs.forEach(
        (docType, expiresOn) ->
            documents.save(
                new ComplianceDocument(type, subjectId, docType, null, null, expiresOn)));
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
    int links =
        (int)
            (checked.vehicles().stream().filter(v -> v.driverCode() != null).count()
                + checked.vehicles().stream().filter(v -> v.trailerPlate() != null).count());
    return new Result(
        applied,
        checked.valid(),
        checked.vehicles().size(),
        checked.drivers().size(),
        docs,
        km,
        links,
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

    ImportRow row(ImportSheet sheet, String key, String name) {
      return new ImportRow(
          sheet,
          line,
          key,
          name,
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
