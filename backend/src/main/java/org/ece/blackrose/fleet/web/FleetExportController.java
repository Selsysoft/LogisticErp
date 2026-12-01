package org.ece.blackrose.fleet.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpenseKind;
import org.ece.blackrose.fleet.domain.FleetTypes.OperationStatus;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleKind;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleStatus;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.service.FleetRegistryService;
import org.ece.blackrose.fleet.service.VehicleExpenseService;
import org.ece.blackrose.fleet.service.VehicleOperationStatusService;
import org.ece.blackrose.fleet.web.FleetDtos.VehicleExpenseResponse;
import org.ece.blackrose.reporting.service.ExportBranding;
import org.ece.blackrose.reporting.service.ExportPaging;
import org.ece.blackrose.reporting.service.TableDownload;
import org.ece.blackrose.reporting.service.TableExporter.Table;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Araç, sürücü ve araç gideri listelerinin dosya çıktısı (P11-B4): liste uçlarıyla aynı servis ve
 * süzgeç, sayfalama yok ({@code format=xlsx|csv|pdf}, en çok 50.000 satır). Mali sütunlar {@code
 * FINANCIAL_VIEW} yoksa dosyada hiç yoktur; iş yeri kapsamı liste servislerinde uygulanır.
 *
 * <p>Araç ve sürücü listelerinin süzgeci ekranda (istemcide) çalışır; ekran süzülmüşse aynı uçlara
 * POST ile ekrandaki satırların kimlikleri gönderilir. Kimlikler yalnız daraltır: satırlar yine
 * liste servisinden (iş yeri kapsamıyla) okunur, kapsam dışı kimlik dosyaya girmez.
 */
@RestController
@RequestMapping("/api/v1/fleet")
public class FleetExportController {

  private static final String VIEW = "hasAuthority('FLEET_VIEW')";
  private static final String SCOPE_TEXT = "Süzgeçli tüm satırlar";
  private static final String SELECTION_TEXT = "Ekrandaki satırlar";

  /**
   * Ekranda süzülmüş satırların kimlikleri (en çok 1.000; liste ekranı en çok 200 satır yükler).
   */
  @Schema(name = "FleetExportSelectionRequest")
  public record ExportSelectionRequest(@NotNull @Size(max = 1000) List<UUID> ids) {}

  private final FleetRegistryService registry;
  private final VehicleOperationStatusService operations;
  private final VehicleExpenseService expenses;
  private final VehicleRepository vehicles;
  private final FleetMapper mapper;
  private final ExportBranding branding;

  public FleetExportController(
      FleetRegistryService registry,
      VehicleOperationStatusService operations,
      VehicleExpenseService expenses,
      VehicleRepository vehicles,
      FleetMapper mapper,
      ExportBranding branding) {
    this.registry = registry;
    this.operations = operations;
    this.expenses = expenses;
    this.vehicles = vehicles;
    this.mapper = mapper;
    this.branding = branding;
  }

  @GetMapping("/vehicles/export")
  @PreAuthorize(VIEW)
  @Transactional(readOnly = true)
  public ResponseEntity<byte[]> vehicles(
      @RequestParam String format,
      @RequestParam(required = false) String search,
      @RequestParam(required = false) VehicleKind kind,
      @RequestParam(required = false) VehicleStatus status,
      @RequestParam(required = false) Set<OperationStatus> operationStatus) {
    return vehicleFile(format, search, kind, status, operationStatus, null);
  }

  @PostMapping("/vehicles/export")
  @PreAuthorize(VIEW)
  @Transactional(readOnly = true)
  public ResponseEntity<byte[]> selectedVehicles(
      @RequestParam String format,
      @RequestParam(required = false) String search,
      @Valid @RequestBody ExportSelectionRequest selection) {
    return vehicleFile(format, search, null, null, null, new HashSet<>(selection.ids()));
  }

  private ResponseEntity<byte[]> vehicleFile(
      String format,
      String search,
      VehicleKind kind,
      VehicleStatus status,
      Set<OperationStatus> operationStatus,
      Set<UUID> ids) {
    TableDownload.requireFormat(format);
    List<Vehicle> all =
        ExportPaging.collect(
                Sort.by("plate"),
                page -> operations.list(search, kind, status, operationStatus, page).page())
            .stream()
            .filter(v -> ids == null || ids.contains(v.getId()))
            .toList();
    var ops = operations.resolve(all);
    List<List<Object>> rows = new ArrayList<>();
    for (Vehicle v : all) {
      var response = mapper.toListResponse(v, List.of(), ops.get(v.getId()), null, null);
      var op = response.operation();
      rows.add(
          row(
              response.plate(),
              response.kind(),
              response.brand(),
              response.model(),
              response.modelYear(),
              response.ownership(),
              response.status(),
              op == null ? null : op.status(),
              response.capacityTon(),
              response.odometerKm()));
    }
    Table table =
        new Table(
            "Araç listesi",
            ids == null ? SCOPE_TEXT : SELECTION_TEXT,
            List.of(
                "Plaka",
                "Tür",
                "Marka",
                "Model",
                "Model yılı",
                "Mülkiyet",
                "Durum",
                "Operasyon durumu",
                "Kapasite (ton)",
                "Km"),
            rows);
    return TableDownload.respond(
        branding.brand(
            table,
            null,
            ExportBranding.summary(
                "Arama",
                search,
                "Tür",
                kind,
                "Durum",
                status,
                "Operasyon",
                operationStatus,
                SELECTION_TEXT,
                ids == null ? null : rows.size())),
        format,
        "arac-listesi");
  }

  @GetMapping("/drivers/export")
  @PreAuthorize(VIEW)
  @Transactional(readOnly = true)
  public ResponseEntity<byte[]> drivers(
      @RequestParam String format, @RequestParam(required = false) String search) {
    return driverFile(format, search, null);
  }

  @PostMapping("/drivers/export")
  @PreAuthorize(VIEW)
  @Transactional(readOnly = true)
  public ResponseEntity<byte[]> selectedDrivers(
      @RequestParam String format,
      @RequestParam(required = false) String search,
      @Valid @RequestBody ExportSelectionRequest selection) {
    return driverFile(format, search, new HashSet<>(selection.ids()));
  }

  private ResponseEntity<byte[]> driverFile(String format, String search, Set<UUID> ids) {
    TableDownload.requireFormat(format);
    List<Driver> all =
        ExportPaging.collect(Sort.by("fullName"), page -> registry.listDrivers(search, page))
            .stream()
            .filter(d -> ids == null || ids.contains(d.getId()))
            .toList();
    List<List<Object>> rows = new ArrayList<>();
    for (Driver d : all) {
      rows.add(
          row(
              d.getCode(),
              d.getFullName(),
              d.getLicenseClass(),
              d.getStatus(),
              d.getHireDate() == null ? null : d.getHireDate().toString()));
    }
    Table table =
        new Table(
            "Sürücü listesi",
            ids == null ? SCOPE_TEXT : SELECTION_TEXT,
            List.of("Kod", "Ad soyad", "Ehliyet sınıfı", "Durum", "İşe giriş"),
            rows);
    return TableDownload.respond(
        branding.brand(
            table,
            null,
            ExportBranding.summary(
                "Arama", search, SELECTION_TEXT, ids == null ? null : rows.size())),
        format,
        "surucu-listesi");
  }

  @GetMapping("/expenses/export")
  @PreAuthorize(VIEW)
  @Transactional(readOnly = true)
  @SuppressWarnings("java:S107")
  public ResponseEntity<byte[]> expenses(
      @RequestParam String format,
      @RequestParam(required = false) List<UUID> vehicleId,
      @RequestParam(required = false) List<ExpenseKind> kind,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) String search) {
    TableDownload.requireFormat(format);
    var query = new VehicleExpenseService.ListQuery(vehicleId, kind, branchId, from, to, search);
    List<VehicleExpenseResponse> all =
        ExportPaging.collect(
                Sort.by(Sort.Direction.DESC, "expenseDate"), page -> expenses.list(query, page))
            .stream()
            .map(mapper::toResponse)
            .toList();
    Map<UUID, String> plates =
        vehicles
            .findAllById(all.stream().map(VehicleExpenseResponse::vehicleId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(Vehicle::getId, Vehicle::getPlate));
    boolean money = FinancialMask.visible();
    List<List<Object>> rows = new ArrayList<>();
    BigDecimal total = BigDecimal.ZERO;
    for (VehicleExpenseResponse e : all) {
      List<Object> cells =
          row(
              e.expenseDate() == null ? null : e.expenseDate().toString(),
              plates.get(e.vehicleId()),
              e.kind(),
              e.description(),
              e.liters(),
              e.station(),
              e.receiptNo());
      if (money) {
        cells.add(e.money() == null ? null : e.money().amount());
        cells.add(e.money() == null ? null : e.money().currency());
        cells.add(e.tlAmount());
        total = total.add(e.tlAmount() == null ? BigDecimal.ZERO : e.tlAmount());
      }
      rows.add(cells);
    }
    List<String> headers =
        new ArrayList<>(
            List.of("Tarih", "Plaka", "Tür", "Açıklama", "Litre", "İstasyon", "Fiş no"));
    if (money) {
      headers.addAll(List.of("Tutar", "Para birimi", "TL karşılığı"));
    }
    Table table = new Table("Araç gider listesi", SCOPE_TEXT, headers, rows);
    if (money) {
      table =
          table.withTotals(row("Toplam", null, null, null, null, null, null, null, null, total));
    }
    return TableDownload.respond(
        branding.brand(
            table,
            null,
            ExportBranding.summary("Tür", kind, "Başlangıç", from, "Bitiş", to, "Arama", search)),
        format,
        "arac-giderleri");
  }

  /** Null içerebilen değişken satır; enum değerleri metne çevrilir. */
  private static List<Object> row(Object... values) {
    List<Object> cells = new ArrayList<>();
    for (Object value : values) {
      cells.add(value instanceof Enum<?> e ? e.name() : value);
    }
    return cells;
  }
}
