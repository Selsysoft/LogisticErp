package org.ece.blackrose.fleet.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.alert.AlertTypes.AlertSeverity;
import org.ece.blackrose.common.completeness.CompletenessTypes.MissingItem;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.common.money.RebillOwner;
import org.ece.blackrose.finance.domain.FinanceTypes.FundKind;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.DriverActivity;
import org.ece.blackrose.fleet.domain.FleetTypes.Availability;
import org.ece.blackrose.fleet.domain.FleetTypes.BodyType;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentPolicy;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;
import org.ece.blackrose.fleet.domain.FleetTypes.DriverStatus;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpenseKind;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpensePayer;
import org.ece.blackrose.fleet.domain.FleetTypes.OdometerSource;
import org.ece.blackrose.fleet.domain.FleetTypes.OperationStatus;
import org.ece.blackrose.fleet.domain.FleetTypes.Ownership;
import org.ece.blackrose.fleet.domain.FleetTypes.ReminderType;
import org.ece.blackrose.fleet.domain.FleetTypes.SubjectType;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleKind;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleStatus;
import org.ece.blackrose.fleet.tour.TourTypes.FixedCostAllocation;

public final class FleetDtos {

  private FleetDtos() {}

  public record SaveVehicleRequest(
      @NotBlank @Size(max = 20) String plate,
      @NotNull VehicleKind kind,
      @Size(max = 100) String brand,
      @Size(max = 100) String model,
      @Min(1950) Integer modelYear,
      @PositiveOrZero BigDecimal capacityTon,
      @PositiveOrZero BigDecimal capacityM3,
      @PositiveOrZero Integer capacityPallet,
      @Size(max = 20) String fuelType,
      @NotNull Ownership ownership,
      @NotNull VehicleStatus status,
      UUID branchId,
      UUID trackingProviderId,
      @Size(max = 60) String trackingDeviceSerial,
      @Size(max = 30) String chassisNo,
      @Size(max = 30) String engineNo,
      @Size(max = 30) String registrationSerial,
      LocalDate registrationDate,
      BodyType bodyType,
      /** Boşsa {@code false}. */
      Boolean refrigerated,
      @Size(max = 1000) String description,
      /** Yalnız piyasa (SUBCONTRACTED) aracında: nakliye firması carisi ve şoförü (2.8). */
      UUID carrierAccountId,
      @Size(max = 200) String marketDriverName,
      @Size(max = 30) String marketDriverPhone,
      /** Depo kapasitesi (L, P7-B1); aşan yakıt girişi uyarı verir, engellemez. */
      @Positive @Digits(integer = 7, fraction = 1) BigDecimal tankCapacityLiters,
      /** Paket 15 K3: ruhsatın kayıtlı olduğu şirket ve L2 yetki belgesi sahibi şirket. */
      UUID registeredCompanyId,
      UUID authorityCompanyId,
      /** Serbest "seyir" bilgisi (müşteri Excel'indeki sütun). */
      @Size(max = 100) String seyirInfo,
      /** Dorseye takılı soğutucu ünite; ünite dorseler arasında yer değiştirmez. */
      @Size(max = 100) String coolingUnitBrand,
      @Size(max = 100) String coolingUnitModel,
      @Min(1950) @Max(2100) Integer coolingUnitYear,
      @Size(max = 100) String coolingUnitSerial) {}

  /**
   * Liste satırındaki güncel eşleme (Araçlar "Takımlar" görünümü): çekicide bağlı dorse, dorsede
   * bağlı çekici, araçta sabit sürücü. Güncel = {@code valid_to} boş (V42).
   */
  @Schema(name = "VehiclePairing")
  public record VehiclePairing(
      UUID trailerId,
      String trailerPlate,
      UUID tractorId,
      String tractorPlate,
      UUID driverId,
      String driverName) {}

  public record VehicleResponse(
      UUID id,
      String plate,
      VehicleKind kind,
      String brand,
      String model,
      Integer modelYear,
      BigDecimal capacityTon,
      BigDecimal capacityM3,
      Integer capacityPallet,
      String fuelType,
      Ownership ownership,
      VehicleStatus status,
      UUID branchId,
      BigDecimal odometerKm,
      UUID trackingProviderId,
      String trackingDeviceSerial,
      String chassisNo,
      String engineNo,
      String registrationSerial,
      LocalDate registrationDate,
      BodyType bodyType,
      boolean refrigerated,
      String description,
      UUID carrierAccountId,
      String marketDriverName,
      String marketDriverPhone,
      BigDecimal tankCapacityLiters,
      // Paket 15 K3: kayıtlı şirket, L2 şirketi, seyir ve soğutucu ünite (yalnız tek kayıt).
      UUID registeredCompanyId,
      UUID authorityCompanyId,
      String seyirInfo,
      String coolingUnitBrand,
      String coolingUnitModel,
      Integer coolingUnitYear,
      String coolingUnitSerial,
      // P10-B6: elle fiziki durum değerlendirmesi (1–5) ve tarihi.
      Integer conditionRating,
      LocalDate conditionRatedOn,
      // P6-B10: türetilmiş operasyon durumu; dorsede boş.
      VehicleOperationResponse operation,
      // P5-B5: liste satırında etkin kurallara göre eksikler; tek kayıt yanıtlarında boş.
      List<MissingItem> missing,
      // Takım görünümü: güncel çekici–dorse ve araç–sürücü eşlemesi; yalnız liste satırında dolu.
      VehiclePairing pairing,
      // P6-B2 kayıt izi: ad yalnız tek kayıt yanıtlarında çözülür (listede boş).
      String createdBy,
      String createdByName,
      Instant createdAt,
      String updatedBy,
      String updatedByName,
      Instant updatedAt) {}

  /**
   * Araç LİSTE satırı (P9-B6, D-14): {@link VehicleResponse} ile aynı alanlar, piyasa şoförü
   * telefonu hariç (kişisel veri yalnız detayda). Kayıt izi adları listede çözülmez.
   */
  @Schema(name = "VehicleListResponse")
  public record VehicleListResponse(
      UUID id,
      String plate,
      VehicleKind kind,
      String brand,
      String model,
      Integer modelYear,
      BigDecimal capacityTon,
      BigDecimal capacityM3,
      Integer capacityPallet,
      String fuelType,
      Ownership ownership,
      VehicleStatus status,
      UUID branchId,
      BigDecimal odometerKm,
      UUID trackingProviderId,
      String trackingDeviceSerial,
      String chassisNo,
      String engineNo,
      String registrationSerial,
      LocalDate registrationDate,
      BodyType bodyType,
      boolean refrigerated,
      String description,
      UUID carrierAccountId,
      String marketDriverName,
      BigDecimal tankCapacityLiters,
      VehicleOperationResponse operation,
      List<MissingItem> missing,
      VehiclePairing pairing,
      String createdBy,
      String createdByName,
      Instant createdAt,
      String updatedBy,
      String updatedByName,
      Instant updatedAt,
      // Paket 15 K4: uyarı merkezinden en kötü seviye (uyarısızsa boş) ve uyarı sayısı.
      AlertSeverity worstSeverity,
      int alertCount) {}

  /**
   * Araç operasyon durumu (P6-B10). {@code location}: boşaltıldı - müsaitte son teslim yeri, boş
   * dönüşte hedef notu; {@code note}: garajda notu; {@code since}: durumun başlangıcı; {@code
   * expectedAt/expectedPlace}: yoldaki aracın planlanan teslim saati ve yeri.
   */
  @Schema(name = "VehicleOperationResponse")
  public record VehicleOperationResponse(
      OperationStatus status,
      String location,
      String note,
      Instant since,
      Instant expectedAt,
      String expectedPlace) {}

  /** Elle durum: yalnız EMPTY_RETURN ya da AT_GARAGE (diğerleri 422). */
  @Schema(name = "SetVehicleOperationRequest")
  public record SetVehicleOperationRequest(
      @NotNull OperationStatus status, @Size(max = 200) String note) {}

  /** Araç kartında seçilebilen (etkin) takip sağlayıcısı; bağlantı ayarları DA-5'te. */
  public record TrackingProviderResponse(UUID id, String name) {}

  /**
   * Sürücü kaydı. İş yeri zorunludur (2.11). {@code nationalId} (T.C./YKN, 11 hane, algoritma
   * denetimli) ve {@code address} şifreli saklanır (2.10).
   */
  public record CreateDriverRequest(
      @NotBlank @Size(max = 50) String code,
      @NotBlank @Size(max = 200) String fullName,
      @Size(max = 30) String phone,
      @Size(max = 20) String licenseClass,
      @NotNull DriverStatus status,
      @NotNull UUID branchId,
      LocalDate hireDate,
      @Pattern(regexp = "^[A-Z]{2}$") String nationality,
      @Size(max = 20) String nationalId,
      @Size(max = 500) String address) {}

  /**
   * Güncellemede {@code nationalId}/{@code address} boş (null) gelirse kayıtlı değer korunur (yanıt
   * yalnız maskeli değer taşıdığından); boş metin değeri siler.
   */
  public record UpdateDriverRequest(
      @NotBlank @Size(max = 200) String fullName,
      @Size(max = 30) String phone,
      @Size(max = 20) String licenseClass,
      @NotNull DriverStatus status,
      @NotNull UUID branchId,
      LocalDate hireDate,
      @Pattern(regexp = "^[A-Z]{2}$") String nationality,
      @Size(max = 20) String nationalId,
      @Size(max = 500) String address) {}

  /**
   * Kimlik no yalnız maskeli, adres yalnız "var" bayrağıyla döner. {@code missingDocumentTypes}:
   * zorunlu, etkin personel belge tiplerinden geçerli belgesi olmayanların kodları (eksik rozeti).
   */
  public record DriverResponse(
      UUID id,
      String code,
      String fullName,
      String phone,
      String licenseClass,
      DriverStatus status,
      UUID accountId,
      UUID branchId,
      LocalDate hireDate,
      String nationality,
      String nationalIdMasked,
      boolean hasAddress,
      List<String> missingDocumentTypes,
      // P4b-B2a liste verisi: bugünkü durum (ayrılmış sürücüde boş), güncel araç, bekleyen avans
      // talebi ve masraf onayı sayısı, istenen ayın sürüş günü (çakışan gün bir kez).
      DriverActivity activity,
      UUID currentVehicleId,
      String currentVehiclePlate,
      int pendingAdvanceRequests,
      int pendingExpenseApprovals,
      // P4b-B2b: bekleyen (SUBMITTED) izin talebi sayısı.
      int pendingLeaveRequests,
      int drivingDays,
      // P5-B5: etkin kurallara göre eksikler.
      List<MissingItem> missing,
      // P6-B2 kayıt izi: ad yalnız tek kayıt yanıtlarında çözülür (listede boş).
      String createdBy,
      String createdByName,
      Instant createdAt,
      String updatedBy,
      String updatedByName,
      Instant updatedAt,
      // P7-B2: son 12 ayda yalnız seferlerine düşen yakıt payından L/100 km (sefersiz sürücüde
      // boş).
      BigDecimal fuelLitersPer100Km,
      // P10-B6: son hesaplanan performans puanı (0–100; hesaplanmamış ya da verisizse boş).
      BigDecimal score,
      // Paket 15 K4: uyarı merkezinden en kötü seviye (uyarısızsa boş) ve uyarı sayısı.
      AlertSeverity worstSeverity,
      int alertCount) {}

  /** Düz kişisel veri; yalnız FLEET_EDIT ile ve denetim olayıyla okunur. */
  public record DriverPersonalDataResponse(UUID driverId, String nationalId, String address) {}

  // --- Personel belge tipi ve sürücü belgesi (2.9)

  public record CreatePersonnelDocumentTypeRequest(
      @NotBlank @Pattern(regexp = "^[A-Z0-9_]{1,30}$") String code,
      @NotBlank @Size(max = 100) String name,
      @NotNull Boolean hasExpiry,
      @NotNull @Min(0) @Max(365) Integer warningDays,
      @NotNull Boolean required,
      @NotNull Boolean driverOnly,
      Boolean requiredInternational,
      @Pattern(regexp = "^\\s*([A-Za-z]{2}\\s*(,\\s*[A-Za-z]{2}\\s*)*)?$") @Size(max = 200)
          String internationalCountries) {}

  /** Kod değişmez. */
  public record UpdatePersonnelDocumentTypeRequest(
      @NotBlank @Size(max = 100) String name,
      @NotNull Boolean hasExpiry,
      @NotNull @Min(0) @Max(365) Integer warningDays,
      @NotNull Boolean required,
      @NotNull Boolean driverOnly,
      @NotNull Boolean active,
      Boolean requiredInternational,
      @Pattern(regexp = "^\\s*([A-Za-z]{2}\\s*(,\\s*[A-Za-z]{2}\\s*)*)?$") @Size(max = 200)
          String internationalCountries) {}

  public record PersonnelDocumentTypeResponse(
      UUID id,
      String code,
      String name,
      boolean hasExpiry,
      int warningDays,
      boolean required,
      boolean driverOnly,
      boolean active,
      boolean requiredInternational,
      String internationalCountries) {}

  /** Süreli tipte {@code expiresOn} zorunlu, süresiz tipte boş olmalı. */
  public record SaveDriverDocumentRequest(
      @NotNull UUID documentTypeId,
      @Size(max = 100) String number,
      LocalDate issuedOn,
      LocalDate expiresOn,
      @Size(max = 500) String note) {}

  public record DriverDocumentResponse(
      UUID id,
      UUID driverId,
      UUID documentTypeId,
      String documentTypeCode,
      String documentTypeName,
      String number,
      LocalDate issuedOn,
      LocalDate expiresOn,
      String note) {}

  /** Bitiş tarihi süreli tipte zorunlu; süresiz tipte (ruhsat) boş bırakılabilir. */
  public record SaveDocumentRequest(
      @NotNull DocumentType docType,
      @Size(max = 100) String number,
      LocalDate issuedOn,
      LocalDate expiresOn) {}

  @Schema(name = "ComplianceDocumentResponse")
  public record DocumentResponse(
      UUID id,
      SubjectType subjectType,
      UUID subjectId,
      DocumentType docType,
      String number,
      LocalDate issuedOn,
      LocalDate expiresOn) {}

  public record SaveBlockRequest(
      @NotNull LocalDate startDate, @NotNull LocalDate endDate, @Size(max = 300) String reason) {}

  public record BlockResponse(
      UUID id,
      SubjectType subjectType,
      UUID subjectId,
      LocalDate startDate,
      LocalDate endDate,
      String reason) {}

  /** Gider ya tedarikçi carisine ya da doğrudan banka/kasaya yazılır; ikisinden biri zorunludur. */
  public record SaveVehicleExpenseRequest(
      @NotNull ExpenseKind kind,
      @NotNull LocalDate date,
      @PositiveOrZero BigDecimal odometerKm,
      @Size(max = 500) String description,
      @NotNull @Valid Money money,
      @NotNull UUID branchId,
      UUID supplierAccountId,
      UUID fundAccountId,
      @Positive BigDecimal exchangeRate,
      @Positive BigDecimal liters,
      @Size(max = 100) String station,
      @Size(max = 50) String tirePosition,
      LocalDate nextDueDate,
      @PositiveOrZero BigDecimal nextDueKm,
      /** Masrafın sahibi (1.40); boş = bize ait. Müşteriye yansıtılacaksa müşteri zorunlu. */
      RebillOwner rebill,
      UUID rebillAccountId,
      /**
       * Kim ödedi (P4b-B3); boş = tedarikçi/kasa alanından türetilir. DRIVER: sürücü zorunlu,
       * tedarikçi ve kasa boş.
       */
      ExpensePayer paidBy,
      /** Masrafı yapan sürücü (isteğe bağlı; o günkü eşleme önerilir). */
      UUID driverId,
      /** Verilirse aynı işlemde sefer giderine bağlanır (tek trip_cost). */
      UUID shipmentId,
      UUID legId,
      @Size(max = 50) String receiptNo,
      /** KDV oranı (%); verilirse net tutar sunucuda hesaplanır. */
      @DecimalMin("0") @DecimalMax("100") BigDecimal vatRate,
      /** Aynı fiş no ile mükerrer uyarısını (409 DUPLICATE_RECEIPT) bilerek aşar. */
      Boolean allowDuplicate,
      /** Yakıtta "depo dolmadı" (P7-B1): tüketim bir sonraki tam doluma kadar birleşir. */
      Boolean partialFill,
      /**
       * Yakıt istasyonu kartı (P7-B1). Veresiyede (SUPPLIER) tedarikçi boşsa istasyon carisine
       * yazılır; istasyon adı boşsa karttan alınır.
       */
      UUID fuelStationId,
      /** DA-20b P5b: yakıtın alındığı ülke (ISO iki harf); boşsa istasyon kartının ülkesi. */
      @Pattern(regexp = "[A-Za-z]{2}") String country,
      /** İşaretliyse (veya tür EQUIPMENT ve false değilse) aynı işlemde demirbaş + zimmet açar. */
      Boolean assignAsAsset,
      @Size(max = 120) String assetName,
      @Size(max = 80) String assetCategory,
      @Size(max = 80) String assetSerialNo,
      @Positive Integer assetQuantity,
      LocalDate assetEndDate) {

    /** Zimmet alanları olmadan (eski istemci / testler) alan takımı. */
    @SuppressWarnings("java:S107")
    public SaveVehicleExpenseRequest(
        ExpenseKind kind,
        LocalDate date,
        BigDecimal odometerKm,
        String description,
        Money money,
        UUID branchId,
        UUID supplierAccountId,
        UUID fundAccountId,
        BigDecimal exchangeRate,
        BigDecimal liters,
        String station,
        String tirePosition,
        LocalDate nextDueDate,
        BigDecimal nextDueKm,
        RebillOwner rebill,
        UUID rebillAccountId,
        ExpensePayer paidBy,
        UUID driverId,
        UUID shipmentId,
        UUID legId,
        String receiptNo,
        BigDecimal vatRate,
        Boolean allowDuplicate,
        Boolean partialFill,
        UUID fuelStationId,
        String country) {
      this(
          kind,
          date,
          odometerKm,
          description,
          money,
          branchId,
          supplierAccountId,
          fundAccountId,
          exchangeRate,
          liters,
          station,
          tirePosition,
          nextDueDate,
          nextDueKm,
          rebill,
          rebillAccountId,
          paidBy,
          driverId,
          shipmentId,
          legId,
          receiptNo,
          vatRate,
          allowDuplicate,
          partialFill,
          fuelStationId,
          country,
          null,
          null,
          null,
          null,
          null,
          null);
    }

    /** DA-20b P5b öncesi alan takımı; ülke boş. */
    @SuppressWarnings("java:S107")
    public SaveVehicleExpenseRequest(
        ExpenseKind kind,
        LocalDate date,
        BigDecimal odometerKm,
        String description,
        Money money,
        UUID branchId,
        UUID supplierAccountId,
        UUID fundAccountId,
        BigDecimal exchangeRate,
        BigDecimal liters,
        String station,
        String tirePosition,
        LocalDate nextDueDate,
        BigDecimal nextDueKm,
        RebillOwner rebill,
        UUID rebillAccountId,
        ExpensePayer paidBy,
        UUID driverId,
        UUID shipmentId,
        UUID legId,
        String receiptNo,
        BigDecimal vatRate,
        Boolean allowDuplicate,
        Boolean partialFill,
        UUID fuelStationId) {
      this(
          kind,
          date,
          odometerKm,
          description,
          money,
          branchId,
          supplierAccountId,
          fundAccountId,
          exchangeRate,
          liters,
          station,
          tirePosition,
          nextDueDate,
          nextDueKm,
          rebill,
          rebillAccountId,
          paidBy,
          driverId,
          shipmentId,
          legId,
          receiptNo,
          vatRate,
          allowDuplicate,
          partialFill,
          fuelStationId,
          null);
    }

    /** Eski (P4b-B3 öncesi) alan takımı; yeni alanlar boş. */
    @SuppressWarnings("java:S107")
    public SaveVehicleExpenseRequest(
        ExpenseKind kind,
        LocalDate date,
        BigDecimal odometerKm,
        String description,
        Money money,
        UUID branchId,
        UUID supplierAccountId,
        UUID fundAccountId,
        BigDecimal exchangeRate,
        BigDecimal liters,
        String station,
        String tirePosition,
        LocalDate nextDueDate,
        BigDecimal nextDueKm,
        RebillOwner rebill,
        UUID rebillAccountId) {
      this(
          kind,
          date,
          odometerKm,
          description,
          money,
          branchId,
          supplierAccountId,
          fundAccountId,
          exchangeRate,
          liters,
          station,
          tirePosition,
          nextDueDate,
          nextDueKm,
          rebill,
          rebillAccountId,
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          null);
    }
  }

  public record VehicleExpenseResponse(
      UUID id,
      UUID vehicleId,
      ExpenseKind kind,
      LocalDate expenseDate,
      BigDecimal odometerKm,
      String description,
      Money money,
      BigDecimal tlAmount,
      UUID branchId,
      UUID companyId,
      UUID supplierAccountId,
      UUID fundAccountId,
      UUID settlementId,
      BigDecimal liters,
      String station,
      String tirePosition,
      LocalDate nextDueDate,
      BigDecimal nextDueKm,
      RebillOwner rebill,
      UUID rebillAccountId,
      ExpensePayer paidBy,
      UUID driverId,
      String receiptNo,
      BigDecimal vatRate,
      BigDecimal netAmount,
      /** Sefere bağlıysa sefer gideri kimliği (yalnız oluşturma yanıtında dolu). */
      UUID tripCostId,
      boolean partialFill,
      UUID fuelStationId,
      /** Yakıt ekstresinden geldiyse ekstre (P7-B1); satır tek başına ters çevrilemez. */
      UUID fuelStatementId,
      /** Engellemeyen uyarılar (depo kapasitesi, geriye giden km); yalnız oluşturma yanıtında. */
      List<String> warnings,
      /** DA-20b P5b: yakıtın alındığı ülke; boş = yurt içi. */
      String country,
      /** Masrafla birlikte oluşturulan demirbaş ve zimmet kimlikleri (varsa). */
      UUID fleetAssetId,
      UUID fleetAssetAssignmentId) {}

  public record ReverseExpenseRequest(@NotNull LocalDate date) {}

  public record DriverAdvanceRequest(
      @NotNull UUID branchId,
      @NotNull UUID fundAccountId,
      @NotNull @Valid Money money,
      @NotNull LocalDate date,
      @Size(max = 500) String description,
      @Positive BigDecimal exchangeRate,
      /**
       * DA-20b P4: avans türü (ekranda zorunlu); boşsa maaşa mahsuben (SALARY). TRIP'te {@code
       * shipmentId} zorunlu (422 ADVANCE_TRIP_REQUIRES_SHIPMENT).
       */
      org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceKind kind,
      UUID shipmentId) {

    public DriverAdvanceRequest(
        UUID branchId,
        UUID fundAccountId,
        Money money,
        LocalDate date,
        String description,
        BigDecimal exchangeRate) {
      this(branchId, fundAccountId, money, date, description, exchangeRate, null, null);
    }
  }

  /** Eski uç: ofis kanallı avans talebi açılıp ödenir ({@code requestId}, P4b-B2a). */
  public record DriverAdvanceResponse(UUID settlementId, UUID requestId) {}

  public record FuelConsumptionRow(
      UUID expenseId,
      LocalDate date,
      BigDecimal odometerKm,
      BigDecimal liters,
      BigDecimal distanceKm,
      BigDecimal litersPer100Km,
      boolean anomaly,
      /** Depo dolmadı: tüketimi bir sonraki tam dolumun satırında hesaplanır. */
      boolean partialFill) {}

  public record FuelConsumptionResponse(
      UUID vehicleId, BigDecimal averageLitersPer100Km, List<FuelConsumptionRow> rows) {}

  public record VehicleCostRow(
      UUID vehicleId,
      String plate,
      BigDecimal maintenanceTl,
      BigDecimal repairTl,
      BigDecimal tireTl,
      BigDecimal fuelTl,
      BigDecimal generalExpenseTl,
      BigDecimal totalTl,
      BigDecimal liters,
      BigDecimal distanceKm,
      BigDecimal litersPer100Km,
      BigDecimal costPerKmTl,
      // P4b-B4: etap aracı üzerinden sefer giderleri ve onaylı sürücü masrafları (toplama dahil);
      // geri kazanılanlar ayrı, toplamdan düşmez.
      BigDecimal tripCostTl,
      BigDecimal driverExpenseTl,
      BigDecimal customerRecoveredTl,
      BigDecimal carrierRecoveredTl,
      BigDecimal driverRecoveredTl) {}

  public record ReminderResponse(
      ReminderType type,
      SubjectType subjectType,
      UUID subjectId,
      String subjectName,
      DocumentType docType,
      LocalDate dueDate,
      BigDecimal dueKm,
      BigDecimal currentKm,
      boolean overdue) {}

  public record AvailabilityResponse(
      SubjectType subjectType,
      UUID subjectId,
      String name,
      Availability availability,
      List<String> issues) {}

  /** {@code blockOnExpired} eski istemciler içindir: {@code documentPolicy == BLOCK}. */
  public record FleetSettingsResponse(
      boolean blockOnExpired,
      DocumentPolicy documentPolicy,
      List<DocumentType> requiredVehicleDocuments,
      List<DocumentType> requiredDriverDocuments,
      boolean personnelDocumentsRequired,
      int reminderDays,
      boolean reminderEmail,
      /** Anormal tüketim eşiği (%, P7-B1). */
      BigDecimal fuelAnomalyPct,
      /** Dorsenin zorunlu belge kümesi (Paket 15 K3); diğer araçlar araç kümesini kullanır. */
      List<DocumentType> requiredTrailerDocuments,
      /** Kritik eşik (gün): bitişe bu kadar ya da daha az gün kalan belge kırmızıdır. */
      int criticalDays,
      /** Km oranlı yakıt payı sefer kârına girer mi (Paket 16b, V95). */
      boolean fuelAllocationToTrips,
      /** Sabit giderin tura dağıtımı (K12b): TOUR_MONTHLY ya da DAILY_PRORATA. */
      FixedCostAllocation fixedCostAllocation,
      /** Dinlenme eşiği (gün, K12b): önceki turla arası bundan kısaysa boş günler tura eklenir. */
      int restGapDays) {}

  /**
   * Boş alan mevcut değeri korur. {@code documentPolicy} verilmezse {@code blockOnExpired} (eski
   * biçim) politikayı belirler. Araç kümesinde yalnız araç, sürücü kümesinde yalnız sürücü belge
   * tipleri olur (422 {@code DOCUMENT_TYPE_INVALID}).
   */
  public record SaveFleetSettingsRequest(
      Boolean blockOnExpired,
      DocumentPolicy documentPolicy,
      @Size(max = 20) List<@NotNull DocumentType> requiredVehicleDocuments,
      @Size(max = 20) List<@NotNull DocumentType> requiredDriverDocuments,
      Boolean personnelDocumentsRequired,
      @NotNull @Min(1) Integer reminderDays,
      Boolean reminderEmail,
      /** Anormal tüketim eşiği (%); boşsa mevcut değer korunur. */
      @DecimalMin("1") @DecimalMax("500") BigDecimal fuelAnomalyPct,
      /** Dorse kümesi (yalnız araç belge tipleri); boşsa mevcut değer korunur. */
      @Size(max = 20) List<@NotNull DocumentType> requiredTrailerDocuments,
      /** Kritik eşik (gün, 1–90); boşsa mevcut değer korunur. */
      @Min(1) @Max(90) Integer criticalDays,
      /** Km oranlı yakıt payı sefer kârına; boşsa mevcut değer korunur. */
      Boolean fuelAllocationToTrips,
      /** Sabit gider dağıtımı; boşsa mevcut değer korunur. */
      FixedCostAllocation fixedCostAllocation,
      /** Dinlenme eşiği (gün, 0–60); boşsa mevcut değer korunur. */
      @Min(0) @Max(60) Integer restGapDays) {}

  public record Option(UUID id, String label) {}

  /** Fonun şirketi, ön yüzün seçilen iş yerinin şirketine göre süzmesi içindir. */
  public record FundOption(UUID id, String label, FundKind kind, String currency, UUID companyId) {}

  /** Filo kullanıcısının finans izni olmadan seçim yapabilmesi için yalnız ad ve kimlik döner. */
  public record FleetOptionsResponse(List<Option> suppliers, List<FundOption> funds) {}

  // --- Eşleme ve km (DA-2 2.1, 2.2)

  public record AssignDriverRequest(
      @NotNull UUID driverId, @NotNull LocalDate validFrom, @Size(max = 300) String note) {}

  public record AssignTrailerRequest(
      @NotNull UUID trailerId, @NotNull LocalDate validFrom, @Size(max = 300) String note) {}

  /** Güncel eşlemeyi verilen günle (dahil) kapatır. */
  public record CloseAssignmentRequest(@NotNull LocalDate validTo) {}

  /** Araç–sürücü eşlemesi; {@code validTo} boş = güncel. */
  public record DriverAssignmentResponse(
      UUID id,
      UUID vehicleId,
      String vehiclePlate,
      UUID driverId,
      String driverName,
      LocalDate validFrom,
      LocalDate validTo,
      String note) {}

  /** Çekici–dorse eşlemesi; {@code validTo} boş = güncel. */
  public record TrailerAssignmentResponse(
      UUID id,
      UUID tractorId,
      String tractorPlate,
      UUID trailerId,
      String trailerPlate,
      LocalDate validFrom,
      LocalDate validTo,
      String note) {}

  /** Verilen gün geçerli sürücü ve dorse (etap atamasında varsayılan); yoksa alanlar boş. */
  public record CurrentAssignmentResponse(
      UUID vehicleId,
      LocalDate date,
      UUID driverId,
      String driverName,
      UUID trailerId,
      String trailerPlate) {}

  public record OdometerReadingRequest(
      @NotNull LocalDate readingDate,
      @NotNull @PositiveOrZero @Digits(integer = 11, fraction = 1) BigDecimal odometerKm,
      @Size(max = 300) String note) {}

  public record OdometerReadingResponse(
      UUID id,
      UUID vehicleId,
      LocalDate readingDate,
      BigDecimal odometerKm,
      OdometerSource source,
      UUID shipmentLegId,
      String note) {}

  /** Etap başı/sonu sayaç; ikisi de boşsa etabın km kaydı silinir. */
  public record LegOdometerRequest(
      @PositiveOrZero @Digits(integer = 11, fraction = 1) BigDecimal startOdometer,
      @PositiveOrZero @Digits(integer = 11, fraction = 1) BigDecimal endOdometer) {}

  public record LegOdometerResponse(
      UUID legId,
      UUID vehicleId,
      BigDecimal startOdometer,
      BigDecimal endOdometer,
      BigDecimal actualKm) {}
}
