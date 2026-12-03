package org.ece.blackrose.shipment.web;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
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
import org.ece.blackrose.common.completeness.CompletenessTypes.MissingItem;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.common.money.RebillOwner;
import org.ece.blackrose.common.web.NullableInSchema;
import org.ece.blackrose.crm.web.CrmDtos.PriceBreakdown;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementChannel;
import org.ece.blackrose.finance.domain.FinanceTypes.SettlementMethod;
import org.ece.blackrose.finance.web.FinanceDtos.AllocationRequest;
import org.ece.blackrose.finance.web.FinanceDtos.NewInstrument;
import org.ece.blackrose.finance.web.RiskLimitDtos.RiskLimitSummary;
import org.ece.blackrose.fleet.web.FleetDtos.AvailabilityResponse;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ChangeEntity;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ChargeKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.DeliveryIssue;
import org.ece.blackrose.shipment.domain.ShipmentTypes.DocumentStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.DocumentType;
import org.ece.blackrose.shipment.domain.ShipmentTypes.EventType;
import org.ece.blackrose.shipment.domain.ShipmentTypes.InvoiceKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.InvoiceStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.MovementEffect;
import org.ece.blackrose.shipment.domain.ShipmentTypes.MovementType;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StepAction;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StopKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StopStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.TransportMode;
import org.ece.blackrose.shipment.domain.ShipmentTypes.TripCostStatus;

public final class ShipmentDtos {

  private ShipmentDtos() {}

  /**
   * Yük kalemi (DA-1 1.3, 1.16). {@code weightKg} net ağırlıktır; kantar brüt ve darası verilirse
   * net = brüt − dara (verilen net çelişemez). Sefer tonajı kalemlerin net ağırlığından hesaplanır.
   */
  public record CargoRequest(
      @NotBlank @Size(max = 300) String description,
      @PositiveOrZero BigDecimal quantity,
      @Size(max = 50) String packaging,
      @PositiveOrZero BigDecimal weightKg,
      @PositiveOrZero BigDecimal volumeM3,
      @Size(max = 20) String adrClass,
      @Size(max = 10) String unNumber,
      @PositiveOrZero BigDecimal grossWeightKg,
      @PositiveOrZero BigDecimal tareWeightKg,
      @Size(max = 50) String receiptNo,
      @Size(max = 50) String weighbridgeNo) {}

  public record CargoResponse(
      UUID id,
      String description,
      BigDecimal quantity,
      String packaging,
      BigDecimal weightKg,
      BigDecimal volumeM3,
      String adrClass,
      String unNumber,
      BigDecimal grossWeightKg,
      BigDecimal tareWeightKg,
      String receiptNo,
      String weighbridgeNo) {}

  /** Fiyat düzeltmesi: net tutar; vergi oranı verilmezse seferin KDV/tevkifat oranı korunur. */
  public record PriceChange(@NotNull @PositiveOrZero BigDecimal net, UUID taxRateId) {}

  /**
   * Sefer düzenleme (DA-1 1.1). {@code null} alan değişmez, boş metin alanı temizler. Hangi alanın
   * hangi durumda değişebileceği {@code ShipmentService.update} içindeki tabloda; her değişiklik
   * eski/yeni değerle değişiklik günlüğüne yazılır.
   */
  public record UpdateShipmentRequest(
      UUID accountId,
      @Size(max = 200) String shipperName,
      @Size(max = 500) String shipperAddress,
      @Size(max = 200) String consigneeName,
      @Size(max = 500) String consigneeAddress,
      @Size(max = 100) String origin,
      @Size(max = 100) String destination,
      Instant plannedPickup,
      Instant plannedDelivery,
      @Size(max = 50) String vehicleType,
      @PositiveOrZero BigDecimal distanceKm,
      @Valid PriceChange price,
      @Size(max = 1000) String notes,
      @Size(max = 500) String reason) {}

  /** Alan düzeyi değişiklik günlüğü satırı (eski/yeni değer metin olarak). */
  public record ChangeLogResponse(
      UUID id,
      ChangeEntity entity,
      UUID entityId,
      String field,
      String oldValue,
      String newValue,
      String reason,
      String createdBy,
      Instant createdAt) {}

  /**
   * Durum tablosundan sonraki adım: {@code primary} listede gösterilen sıradaki adım; izin yoksa
   * {@code reasonCode}/{@code reason} pasif düğmenin nedeni.
   */
  public record NextStep(
      ShipmentStatus target,
      StepAction action,
      boolean primary,
      boolean allowed,
      String reasonCode,
      String reason) {}

  /**
   * Yoldaki (yüklenmiş/yolda) seferde araç, dorse ve sürücü değişimi (DA-1 1.2). Etap planlanan
   * başlangıcını geçtiyse değişim anında bölünür: eski etap {@code location}'da kapanır, yeni
   * kaynaklarla yeni etap açılır. Boş sürücü/dorse kalıcı eşlemeden gelir ({@code
   * useFleetDefaults}).
   */
  /**
   * Yoldaki değişim. {@code plannedEnd}: yeni etabın tahmini varışı; etabın plan bitişi geçmişse
   * zorunlu (yeni kaynak bu ana kadar dolu sayılır), değilse boş bırakılırsa eski plan bitişi.
   */
  public record SwapLegRequest(
      @NotNull UUID vehicleId,
      UUID trailerId,
      UUID driverId,
      Boolean useFleetDefaults,
      @Size(max = 100) String location,
      @NotBlank @Size(max = 500) String reason,
      Instant plannedEnd) {}

  /**
   * Fiyat önceliği: onaylı teklif satırı, elle net tutar, tarife. Tarifede sözleşmeli müşterinin
   * fiyatı otomatik gelir.
   */
  public record CreateShipmentRequest(
      @NotNull UUID accountId,
      @NotNull UUID branchId,
      @Size(max = 200) String shipperName,
      @Size(max = 500) String shipperAddress,
      @Size(max = 200) String consigneeName,
      @Size(max = 500) String consigneeAddress,
      @Size(max = 100) String origin,
      @Size(max = 100) String destination,
      @NotNull Instant plannedPickup,
      @NotNull Instant plannedDelivery,
      @Size(max = 50) String vehicleType,
      @PositiveOrZero BigDecimal distanceKm,
      @PositiveOrZero BigDecimal waitingHours,
      @PositiveOrZero Integer extraStops,
      @PositiveOrZero Integer pallets,
      @PositiveOrZero BigDecimal tollAmount,
      boolean adr,
      UUID quoteLineId,
      UUID tariffId,
      UUID taxRateId,
      @PositiveOrZero BigDecimal manualNet,
      @Size(min = 3, max = 3) String currency,
      @Size(max = 1000) String notes,
      List<@Valid CargoRequest> cargo,
      @Size(max = 50) List<@Valid StopRequest> stops,
      /**
       * P9-B5: aynı gün, aynı müşteri ve güzergâhta başka iş yerinde sefer varsa 409 {@code
       * DUPLICATE_TRIP_OTHER_BRANCH}; {@code true} ile tekrarlanan istek geçer.
       */
      Boolean confirmDuplicate) {

    /** Duraklardan türetilen güzergâhla aynı istek (P4-B2a). */
    public CreateShipmentRequest withRoute(String origin, String destination) {
      return new CreateShipmentRequest(
          accountId,
          branchId,
          shipperName,
          shipperAddress,
          consigneeName,
          consigneeAddress,
          origin,
          destination,
          plannedPickup,
          plannedDelivery,
          vehicleType,
          distanceKm,
          waitingHours,
          extraStops,
          pallets,
          tollAmount,
          adr,
          quoteLineId,
          tariffId,
          taxRateId,
          manualNet,
          currency,
          notes,
          cargo,
          stops,
          confirmDuplicate);
    }
  }

  /**
   * Sefer durağı (DA-1 1.17, P4-B2a). {@code locationPointId} verilirse yer, cari ve irtibat
   * bilgisi nokta kartından kopyalanır (istekte dolu alan kartın önüne geçer); verilmezse {@code
   * name} zorunludur (400 {@code STOP_PLACE_REQUIRED}). Koordinat birlikte verilir. {@code
   * cargoIds} yalnız bu seferin yük kalemleri (422 {@code CARGO_NOT_IN_SHIPMENT}). P9-B2: {@code
   * chargeAmount} durakta müşteriye yazılacak masraftır (seferin para biriminde; para birimi boşsa
   * seferinki, farklıysa 422 {@code STOP_CHARGE_CURRENCY_MISMATCH}); boş tutar masrafı temizler.
   * Seferde en çok üç durak olur (422 {@code STOP_LIMIT_EXCEEDED}).
   */
  public record StopRequest(
      @NotNull StopKind kind,
      UUID locationPointId,
      UUID accountId,
      @Size(max = 200) String name,
      @Size(max = 500) String address,
      @Size(max = 100) String city,
      @Size(max = 100) String district,
      @DecimalMin("-90") @DecimalMax("90") @Digits(integer = 3, fraction = 6) BigDecimal latitude,
      @DecimalMin("-180") @DecimalMax("180") @Digits(integer = 3, fraction = 6)
          BigDecimal longitude,
      @Size(max = 200) String contactName,
      @Size(max = 50) String contactPhone,
      Instant plannedAt,
      @Size(max = 1000) String notes,
      List<UUID> cargoIds,
      @Positive @Digits(integer = 15, fraction = 4) BigDecimal chargeAmount,
      @Pattern(regexp = "^[A-Z]{3}$") String chargeCurrency,
      @Size(max = 500) String chargeDescription) {}

  /** Durak masrafı (P9-B2); tutar boşsa masraf temizlenir. Fatura kesilene kadar değişir. */
  @Schema(name = "StopChargeRequest")
  public record StopChargeRequest(
      @Positive @Digits(integer = 15, fraction = 4) BigDecimal amount,
      @Pattern(regexp = "^[A-Z]{3}$") String currency,
      @Size(max = 500) String description) {}

  /**
   * Bekleme (P9-B2): saat × saat ücreti (seferin para biriminde) müşteriye yazılır. İkisi birlikte
   * verilir (400 {@code WAITING_INCOMPLETE}); ikisi de boşsa bekleme temizlenir. Fatura kesilene
   * kadar değişir (422 {@code CHARGE_NOT_EDITABLE}).
   */
  @Schema(name = "ShipmentWaitingRequest")
  public record WaitingRequest(
      @Positive @Digits(integer = 7, fraction = 2) BigDecimal hours,
      @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal hourlyRate) {}

  public record StopResponse(
      UUID id,
      int sequenceNo,
      StopKind kind,
      StopStatus status,
      UUID locationPointId,
      UUID accountId,
      String accountName,
      String name,
      String address,
      String city,
      String district,
      BigDecimal latitude,
      BigDecimal longitude,
      String contactName,
      String contactPhone,
      Instant plannedAt,
      Instant arrivedAt,
      Instant completedAt,
      String notes,
      List<UUID> cargoIds,
      /** Durakta müşteriye yazılacak masraf (P9-B2); {@code FINANCIAL_VIEW} yoksa boş. */
      Money charge,
      String chargeDescription) {}

  /** Durakların yeni sırası: seferin tüm etkin durakları, her biri bir kez. */
  public record ReorderStopsRequest(
      @NotNull @Size(min = 1, max = 50) List<@NotNull UUID> stopIds) {}

  /** Durak durumu; {@code at} boşsa şimdi. */
  public record StopStatusRequest(@NotNull StopStatus status, Instant at) {}

  /**
   * Rota özeti: durak sayısı, tamamlanan/bekleyen (atlanan bekleyen sayılmaz), teslim durağı sayısı
   * ve tamamlanan teslim durakları.
   */
  public record RouteSummary(
      int stopCount, int completedStops, int pendingStops, int deliveryStops, int deliveredStops) {}

  public record LegResponse(
      UUID id,
      int sequenceNo,
      String origin,
      String destination,
      Instant plannedStart,
      Instant plannedEnd,
      UUID vehicleId,
      String vehiclePlate,
      UUID trailerId,
      String trailerPlate,
      UUID driverId,
      String driverName,
      UUID carrierAccountId,
      String carrierName,
      TransportMode transportMode,
      String carrierPlate,
      String carrierTrailerPlate,
      String carrierDriverName,
      String carrierDriverPhone,
      BigDecimal startOdometer,
      BigDecimal endOdometer,
      BigDecimal actualKm,
      String containerNo,
      String containerType,
      String billOfLadingType,
      String insuranceType,
      String trackingNo,
      String trackingCompany,
      String trackingUrl,
      String batchNo,
      String deliveryNo,
      BigDecimal emptyWeightKg,
      Instant emptyWeighedAt,
      BigDecimal fullWeightKg,
      Instant fullWeighedAt,
      Integer palletCount,
      Integer boxCount,
      BigDecimal netKg,
      BigDecimal grossKg,
      String secondCarrierName,
      Money secondCarrierAmount,
      LocalDate vesselDepartureDate) {}

  public record ShipmentSummary(
      UUID id,
      String number,
      UUID accountId,
      String accountName,
      ShipmentStatus status,
      String origin,
      String destination,
      Instant plannedPickup,
      Instant plannedDelivery,
      Money net,
      Money total,
      List<String> vehiclePlates,
      List<String> trailerPlates,
      List<String> driverNames,
      BigDecimal tonnage,
      List<NextStep> nextSteps,
      String vehicleType,
      List<String> carrierPlates,
      // P5-B5: etkin kurallara göre eksikler (kod + ciddiyet); eksik yoksa boş.
      List<MissingItem> missing,
      // P3 K6: teslim kanıtından türetilen teslim sorunu (kanıt yoksa NONE).
      DeliveryIssue deliveryIssue) {}

  /**
   * Sefer listesi sayfası (P4-B1b): {@code PageResponse} alanları + süzgecin tamamının mali alt
   * toplamı. {@code totals} yalnız {@code FINANCE_VIEW} ve {@code FINANCIAL_VIEW} izninde döner;
   * izin yoksa alan yanıtta yer almaz.
   */
  public record ShipmentListResponse(
      List<ShipmentSummary> content,
      int page,
      int size,
      long totalElements,
      int totalPages,
      @JsonInclude(JsonInclude.Include.NON_NULL)
          @Schema(requiredMode = Schema.RequiredMode.NOT_REQUIRED)
          ShipmentListTotals totals) {}

  /**
   * Süzgecin tamamının gelir/gider/marj alt toplamı (TL), sefer kâr hesabıyla aynı kurallar:
   * faturalı seferde fatura net TL'si, iptal edilmiş faturasız seferde 0, diğerlerinde tahmin; kuru
   * bulunamayan sefer gelire katılmaz ve {@code unpricedShipments}'ta sayılır.
   */
  public record ShipmentListTotals(
      BigDecimal revenueTl, BigDecimal costTl, BigDecimal marginTl, long unpricedShipments) {}

  /** Sefer listesi süzgeç alanı (DA-1 1.14); adetler alanın kendi süzgeci hariç sayılır. */
  public record ShipmentFacet(String field, List<FacetValue> values, boolean truncated) {}

  /** Süzgeç değeri: kimlik ya da enum adı, okunur etiket, sefer adedi. */
  public record FacetValue(String value, String label, long count) {}

  public record ShipmentResponse(
      UUID id,
      String number,
      UUID accountId,
      String accountName,
      UUID branchId,
      ShipmentStatus status,
      String shipperName,
      String shipperAddress,
      String consigneeName,
      String consigneeAddress,
      String origin,
      String destination,
      Instant plannedPickup,
      Instant plannedDelivery,
      String vehicleType,
      BigDecimal distanceKm,
      Money net,
      Money vat,
      Money withholding,
      Money total,
      PriceBreakdown breakdown,
      String notes,
      List<CargoResponse> cargo,
      List<LegResponse> legs,
      boolean international,
      String originCountry,
      String destinationCountry,
      String incoterm,
      String liabilityPolicy,
      String senderInstructions,
      String attachedDocuments,
      BigDecimal totalWeightKg,
      BigDecimal tonnage,
      List<NextStep> nextSteps,
      List<StopResponse> stops,
      RouteSummary routeSummary,
      /** Faturalanmamış müşteriye yansıtılacak giderler (1.40): kapanışta uyarı. */
      RebillSummary unbilledRebill,
      /** Bekleme saati (P9-B2); mali değil, her zaman görünür. */
      BigDecimal waitingHours,
      /**
       * Saat ücreti, bekleme tutarı, durak masrafları toplamı: {@code FINANCIAL_VIEW} yoksa boş.
       */
      Money waitingHourlyRate,
      Money waitingAmount,
      Money stopCharges,
      /** Sefer alacağı (P9-B2) = navlun net + bekleme + durak masrafları (KDV hariç). */
      Money receivable,
      /** Kayıt izi (P6-B2): kullanıcı adı çözülmüş. */
      String createdBy,
      String createdByName,
      Instant createdAt,
      String updatedBy,
      String updatedByName,
      Instant updatedAt,
      /** Teslim özeti (P3 K6, DA 1.33): teslim kanıtı yoksa boş. */
      @NullableInSchema DeliverySummary delivery,
      /**
       * Risk limiti uyarısı (P3 K7, DA 11.7/11.33): yalnız sefer açılışının yanıtında ve limit
       * aşıldığında (ya da kur yokken "bilinmiyor") dolar; işlem engellenmez.
       */
      @NullableInSchema RiskLimitSummary riskWarning) {

    /** Aynı yanıt, risk uyarısıyla (P3 K7). */
    public ShipmentResponse withRiskWarning(RiskLimitSummary warning) {
      return new ShipmentResponse(
          id,
          number,
          accountId,
          accountName,
          branchId,
          status,
          shipperName,
          shipperAddress,
          consigneeName,
          consigneeAddress,
          origin,
          destination,
          plannedPickup,
          plannedDelivery,
          vehicleType,
          distanceKm,
          net,
          vat,
          withholding,
          total,
          breakdown,
          notes,
          cargo,
          legs,
          international,
          originCountry,
          destinationCountry,
          incoterm,
          liabilityPolicy,
          senderInstructions,
          attachedDocuments,
          totalWeightKg,
          tonnage,
          nextSteps,
          stops,
          routeSummary,
          unbilledRebill,
          waitingHours,
          waitingHourlyRate,
          waitingAmount,
          stopCharges,
          receivable,
          createdBy,
          createdByName,
          createdAt,
          updatedBy,
          updatedByName,
          updatedAt,
          delivery,
          warning);
    }
  }

  public record SaveInternationalRequest(
      @NotBlank @Size(min = 2, max = 2) String originCountry,
      @NotBlank @Size(min = 2, max = 2) String destinationCountry,
      @Size(max = 10) String incoterm,
      @Size(max = 100) String liabilityPolicy,
      @Size(max = 500) String senderInstructions,
      @Size(max = 500) String attachedDocuments) {}

  public record ChangeStatusRequest(
      @NotNull ShipmentStatus status, @Size(max = 500) String message) {}

  public record AddEventRequest(
      @NotNull EventType type, @NotBlank @Size(max = 500) String message) {}

  public record EventResponse(
      UUID id,
      EventType type,
      ShipmentStatus fromStatus,
      ShipmentStatus toStatus,
      String message,
      String createdBy,
      Instant createdAt) {}

  public record SaveLegRequest(
      @NotBlank @Size(max = 100) String origin,
      @NotBlank @Size(max = 100) String destination,
      @NotNull Instant plannedStart,
      @NotNull Instant plannedEnd,
      @Valid TransportDetailsRequest transport) {}

  /**
   * Etap taşıma bilgileri (P6-B4, 1.38). Hepsi isteğe bağlıdır; güncellemede grup bütün olarak
   * değişir (boş alan temizler), yalnız {@code transportMode} boşsa mevcut şekil korunur. {@code
   * secondCarrierAmount} yalnız bilgidir: gider ya da cari hareketi oluşturmaz.
   */
  @Schema(name = "LegTransportDetailsRequest")
  public record TransportDetailsRequest(
      TransportMode transportMode,
      @Size(max = 30) String containerNo,
      @Size(max = 50) String containerType,
      @Size(max = 50) String billOfLadingType,
      @Size(max = 50) String insuranceType,
      @Size(max = 100) String trackingNo,
      @Size(max = 100) String trackingCompany,
      @Size(max = 500) @Pattern(regexp = "(?i)^https?://\\S+$") String trackingUrl,
      @Size(max = 50) String batchNo,
      @Size(max = 50) String deliveryNo,
      @PositiveOrZero @Digits(integer = 11, fraction = 3) BigDecimal emptyWeightKg,
      Instant emptyWeighedAt,
      @PositiveOrZero @Digits(integer = 11, fraction = 3) BigDecimal fullWeightKg,
      Instant fullWeighedAt,
      @PositiveOrZero Integer palletCount,
      @PositiveOrZero Integer boxCount,
      @PositiveOrZero @Digits(integer = 11, fraction = 3) BigDecimal netKg,
      @PositiveOrZero @Digits(integer = 11, fraction = 3) BigDecimal grossKg,
      @Size(max = 200) String secondCarrierName,
      @Valid Money secondCarrierAmount,
      LocalDate vesselDepartureDate) {}

  /**
   * Ya araç + sürücü (dorse isteğe bağlı) ya da taşeron + maliyet verilir. {@code transportMode}
   * isteğe bağlıdır; yalnız taşeron atamasında etaba yazılır (12.7 §3.3.3).
   */
  /**
   * Taşeron atamasında {@code carrier*} araç bilgisi (2.12): dördü de boşsa etaptaki bilgi korunur;
   * plaka bir piyasa aracının kartıyla eşleşirse boş şoför adı/telefonu karttan gelir (2.8).
   */
  public record AssignLegRequest(
      UUID vehicleId,
      UUID trailerId,
      UUID driverId,
      UUID carrierAccountId,
      @Valid Money carrierCost,
      TransportMode transportMode,
      @Size(max = 20) String carrierPlate,
      @Size(max = 20) String carrierTrailerPlate,
      @Size(max = 200) String carrierDriverName,
      @Size(max = 30) String carrierDriverPhone,
      Boolean useFleetDefaults) {}

  public record AssignmentResponse(LegResponse leg, List<String> warnings) {}

  public record CandidatesResponse(
      List<AvailabilityResponse> vehicles,
      List<AvailabilityResponse> trailers,
      List<AvailabilityResponse> drivers) {}

  public record BoardRow(
      UUID shipmentId, String shipmentNumber, ShipmentStatus status, LegResponse leg) {}

  /**
   * Teslim kanıtı. P3 K6 (DA 1.33): teslim edilen/eksik miktar, teslim edilen ağırlık, hasar
   * işareti ve notu. Negatif miktar 422 {@code POD_QUANTITY_INVALID}; eksik miktar yükün toplam
   * miktarını aşamaz (aynı kod). {@code damaged} boşsa (sürücü uygulaması) mevcut teslim sorunu
   * bilgisi korunur; web formu {@code damaged}'ı her zaman gönderir ve grup bütün olarak değişir.
   */
  public record SavePodRequest(
      @NotBlank @Size(max = 200) String recipientName,
      @NotNull Instant deliveredAt,
      BigDecimal latitude,
      BigDecimal longitude,
      @Size(max = 500) String note,
      @Digits(integer = 11, fraction = 3) BigDecimal deliveredQuantity,
      @Digits(integer = 11, fraction = 3) BigDecimal missingQuantity,
      @Digits(integer = 11, fraction = 3) BigDecimal deliveredWeightKg,
      Boolean damaged,
      @Size(max = 1000) String damageNote) {

    /** Teslim sorunu bilgisi olmadan (sürücü uygulaması): mevcut bilgi korunur. */
    public SavePodRequest(
        String recipientName,
        Instant deliveredAt,
        BigDecimal latitude,
        BigDecimal longitude,
        String note) {
      this(recipientName, deliveredAt, latitude, longitude, note, null, null, null, null, null);
    }
  }

  public record PodResponse(
      UUID id,
      UUID shipmentId,
      String recipientName,
      Instant deliveredAt,
      BigDecimal latitude,
      BigDecimal longitude,
      String note,
      String createdBy,
      @NullableInSchema BigDecimal deliveredQuantity,
      @NullableInSchema BigDecimal missingQuantity,
      @NullableInSchema BigDecimal deliveredWeightKg,
      boolean damaged,
      @NullableInSchema String damageNote,
      DeliveryIssue deliveryIssue) {}

  /**
   * Sefer detayındaki teslim özeti (P3 K6): teslim kanıtından; {@code loadQuantity} yük
   * kalemlerinin toplam miktarıdır (miktar girilmemişse boş). Teslim kanıtı yoksa alan boştur.
   */
  @Schema(name = "ShipmentDeliverySummary")
  public record DeliverySummary(
      DeliveryIssue issue,
      String recipientName,
      Instant deliveredAt,
      @NullableInSchema BigDecimal loadQuantity,
      @NullableInSchema BigDecimal deliveredQuantity,
      @NullableInSchema BigDecimal missingQuantity,
      @NullableInSchema BigDecimal deliveredWeightKg,
      boolean damaged,
      @NullableInSchema String damageNote) {}

  /** CMR ve irsaliyenin alanları; belge düzenlendiği andaki bilgiyi saklar. */
  public record DocumentContent(
      String senderName,
      String senderAddress,
      String consigneeName,
      String consigneeAddress,
      String carrierName,
      String plates,
      String drivers,
      String origin,
      String destination,
      LocalDate loadingDate,
      List<CargoResponse> goods,
      BigDecimal totalWeightKg,
      boolean international,
      String originCountry,
      String destinationCountry,
      String incoterm,
      String liabilityPolicy,
      String senderInstructions,
      String attachedDocuments) {}

  @Schema(name = "ShipmentDocumentResponse")
  public record DocumentResponse(
      UUID id,
      UUID shipmentId,
      DocumentType type,
      String number,
      DocumentStatus status,
      DocumentContent content) {}

  /**
   * Navlun faturası. {@code rebillCostIds}: faturaya kalem olarak eklenecek müşteriye yansıtılacak
   * sefer giderleri (1.40); KDV {@code rebillTaxRateId} ile, boşsa seferin KDV yüzdesiyle.
   */
  public record IssueInvoiceRequest(
      @NotNull LocalDate invoiceDate,
      @NotNull LocalDate dueDate,
      @Positive BigDecimal exchangeRate,
      @Size(max = 100) List<@NotNull UUID> rebillCostIds,
      UUID rebillTaxRateId) {}

  /**
   * Fatura önizlemesi (P9-B5, 1.31): kesilecek faturanın kalemleri ve toplamı, seferin para
   * biriminde; hiçbir şey yazılmaz. Mali tutarlar {@code FINANCIAL_VIEW}'siz {@code null}.
   */
  @Schema(name = "FreightInvoicePreview")
  public record FreightInvoicePreview(
      UUID shipmentId,
      String currency,
      List<FreightInvoicePreviewLine> lines,
      Money net,
      Money vat,
      Money withholding,
      Money total) {}

  /**
   * Önizleme kalemi: {@code FREIGHT} navlun, {@code REBILL} müşteriye yansıtılan gider ({@code
   * tripCostId}), {@code CHARGE} bekleme ya da durak masrafı ({@code chargeKind}).
   */
  @Schema(name = "FreightInvoicePreviewLine")
  public record FreightInvoicePreviewLine(
      @Schema(allowableValues = {"FREIGHT", "REBILL", "CHARGE"}) String kind,
      String description,
      UUID tripCostId,
      ChargeKind chargeKind,
      Money net,
      Money vat,
      Money withholding,
      Money total) {}

  /**
   * Fatura kalemi: müşteriye yansıtılan sefer gideri (P4-B2b, {@code tripCostId}) ya da toplu
   * faturada seferin navlunu (P6-B1, {@code shipmentId}).
   */
  public record InvoiceLineResponse(
      UUID id,
      UUID tripCostId,
      String description,
      Money net,
      Money vat,
      Money withholding,
      Money total,
      UUID shipmentId,
      /** P9-B2: seferin ek alacağı kalemi (bekleme ya da durak masrafı) ve seferi. */
      ChargeKind chargeKind,
      UUID chargeShipmentId) {}

  /**
   * Toplu (çok seferli) navlun faturası (P6-B1). Seferler aynı müşterinin, şirketin ve para
   * biriminin teslim edilmiş seferleridir; {@code rebillShareIds} açık müşteri paylarıdır (faturası
   * kesilmiş seferin kalan yansıtma kalemi dahil). KDV {@code rebillTaxRateId} ile, boşsa payın
   * seferinin KDV yüzdesiyle. Numara elle girilir (e-belge P3); aynı numarayla aynı istek aynı
   * faturayı döner.
   */
  @Schema(name = "BulkFreightInvoiceRequest")
  public record BulkInvoiceRequest(
      @NotNull UUID accountId,
      @NotNull UUID companyId,
      @NotNull @Pattern(regexp = "^[A-Z]{3}$") String currency,
      @NotBlank @Size(max = 30) String number,
      @NotNull LocalDate invoiceDate,
      @NotNull LocalDate dueDate,
      @Positive BigDecimal exchangeRate,
      @Size(max = 100) List<@NotNull UUID> shipmentIds,
      @Size(max = 100) List<@NotNull UUID> rebillShareIds,
      UUID rebillTaxRateId) {}

  /** Toplu faturaya aday sefer: tutarlar {@code FINANCIAL_VIEW} yoksa boş. */
  @Schema(name = "UninvoicedShipmentResponse")
  public record UninvoicedShipment(
      UUID id,
      String number,
      String origin,
      String destination,
      Instant plannedPickup,
      Instant plannedDelivery,
      UUID branchId,
      String branchName,
      String plates,
      Money net,
      Money vat,
      Money withholding,
      Money total,
      /** P9-B2: faturaya ayrı kalem olarak girecek bekleme + durak masrafları (KDV hariç). */
      Money charges) {}

  /** Toplu faturaya aday açık müşteri payı (yansıtılacak gider); tutar maskeli olabilir. */
  @Schema(name = "UninvoicedRebillResponse")
  public record UninvoicedRebill(
      UUID shareId,
      UUID tripCostId,
      UUID shipmentId,
      String shipmentNumber,
      String kind,
      String description,
      Money amount,
      LocalDate paidOn) {}

  /** Toplu fatura adayları: seferler ve açık yansıtma kalemleri (P6-B1). */
  @Schema(name = "UninvoicedResponse")
  public record Uninvoiced(List<UninvoicedShipment> shipments, List<UninvoicedRebill> rebills) {}

  public record CancelInvoiceRequest(@NotNull LocalDate date) {}

  @Schema(name = "FreightInvoiceResponse")
  public record InvoiceResponse(
      UUID id,
      String number,
      UUID shipmentId,
      UUID accountId,
      UUID companyId,
      LocalDate invoiceDate,
      LocalDate dueDate,
      Money net,
      Money vat,
      Money withholding,
      Money total,
      InvoiceStatus status,
      InvoiceKind kind,
      /**
       * Risk limiti uyarısı (P3 K7): yalnız fatura kesiminin yanıtında, limit aşıldığında dolar.
       */
      @NullableInSchema RiskLimitSummary riskWarning) {

    /** Aynı fatura, risk uyarısıyla (P3 K7). */
    public InvoiceResponse withRiskWarning(RiskLimitSummary warning) {
      return new InvoiceResponse(
          id,
          number,
          shipmentId,
          accountId,
          companyId,
          invoiceDate,
          dueDate,
          net,
          vat,
          withholding,
          total,
          status,
          kind,
          warning);
    }
  }

  /**
   * Cari seçilirse kapanışta borç yazılır; araç gideri seçilirse yalnız kârlılıkta sayılır. {@code
   * money} NET tutardır; KDV oranı ya da tutarı ayrı verilir (P9-B3, brüt = net + KDV). Harcırah
   * türünde cari boşsa etap sürücüsünün carisi seçilir.
   */
  public record SaveCostRequest(
      @NotNull CostKind kind,
      UUID legId,
      UUID accountId,
      UUID vehicleExpenseId,
      @Valid Money money,
      @Positive BigDecimal exchangeRate,
      LocalDate date,
      @Size(max = 500) String description,
      /** Masrafın sahibi (1.40); boş = bize ait (araç giderinde araç giderininki). */
      RebillOwner rebill,
      /** Yansıtılacak müşteri; boşsa seferin müşterisi. */
      UUID rebillAccountId,
      /** KDV oranı (yüzde); boşsa KDV tutarından türetilir. */
      @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal vatRate,
      /** KDV tutarı (gider parasında); boşsa nettan oranla hesaplanır. */
      @PositiveOrZero @Digits(integer = 15, fraction = 2) BigDecimal vatAmount) {

    /** KDV'siz gider (araç gideri bağlama, sürücü masrafı, gümrük, içe aktarma yolları). */
    public SaveCostRequest(
        CostKind kind,
        UUID legId,
        UUID accountId,
        UUID vehicleExpenseId,
        Money money,
        BigDecimal exchangeRate,
        LocalDate date,
        String description,
        RebillOwner rebill,
        UUID rebillAccountId) {
      this(
          kind,
          legId,
          accountId,
          vehicleExpenseId,
          money,
          exchangeRate,
          date,
          description,
          rebill,
          rebillAccountId,
          null,
          null);
    }

    /** Cari verilmiş kopya (harcırahta etap sürücüsünün carisi). */
    public SaveCostRequest withAccount(UUID account) {
      return new SaveCostRequest(
          kind,
          legId,
          account,
          vehicleExpenseId,
          money,
          exchangeRate,
          date,
          description,
          rebill,
          rebillAccountId,
          vatRate,
          vatAmount);
    }
  }

  /** Sefer giderinin sahibini değiştirir (faturaya eklenmemiş giderde). */
  public record SaveRebillRequest(@NotNull RebillOwner rebill, UUID rebillAccountId) {}

  public record CostResponse(
      UUID id,
      UUID legId,
      CostKind kind,
      UUID accountId,
      String accountName,
      UUID vehicleExpenseId,
      Money money,
      BigDecimal tlAmount,
      String description,
      Instant postedAt,
      TripCostStatus status,
      @JsonFormat(shape = JsonFormat.Shape.STRING) @Schema(type = "string", format = "decimal")
          BigDecimal vatAmount,
      @JsonFormat(shape = JsonFormat.Shape.STRING) @Schema(type = "string", format = "decimal")
          BigDecimal withholdingAmount,
      @JsonFormat(shape = JsonFormat.Shape.STRING) @Schema(type = "string", format = "decimal")
          BigDecimal deductionAmount,
      @JsonFormat(shape = JsonFormat.Shape.STRING) @Schema(type = "string", format = "decimal")
          BigDecimal payableAmount,
      String documentNo,
      String documentType,
      LocalDate costDate,
      RebillOwner rebill,
      UUID rebillAccountId,
      /** Gider bir faturanın geçerli kalemindeyse o fatura. */
      UUID rebillInvoiceId,
      /** P9-B3: KDV oranı (yüzde); {@code money} net, brüt = net + KDV. */
      @JsonFormat(shape = JsonFormat.Shape.STRING) @Schema(type = "string", format = "decimal")
          BigDecimal vatRate,
      @JsonFormat(shape = JsonFormat.Shape.STRING) @Schema(type = "string", format = "decimal")
          BigDecimal grossAmount) {}

  /** Para birimi başına tutar. */
  public record RebillAmount(
      String currency,
      @JsonFormat(shape = JsonFormat.Shape.STRING) @Schema(type = "string", format = "decimal")
          BigDecimal amount) {}

  /** Faturalanmamış müşteriye yansıtılacak giderlerin sayısı ve tutarı (uyarı alanı). */
  public record RebillSummary(
      long count,
      List<RebillAmount> totals,
      @JsonFormat(shape = JsonFormat.Shape.STRING) @Schema(type = "string", format = "decimal")
          BigDecimal totalTl) {}

  /**
   * "Müşteriden tahsil edilecekler" satırı. {@code source}: TRIP_COST (sefer gideri) ya da
   * VEHICLE_EXPENSE (sefere bağlanmamış araç masrafı; faturalanmak için sefere bağlanmalı). {@code
   * paidOn}: gider tarihi; {@code pendingDays}: o günden bugüne. {@code invoiceable}: seferi teslim
   * edilmiş, faturası kesilebilir.
   */
  public record RebillCostResponse(
      UUID id,
      String source,
      UUID shipmentId,
      String shipmentNumber,
      ShipmentStatus shipmentStatus,
      UUID accountId,
      String accountName,
      UUID branchId,
      String branchName,
      UUID vehicleId,
      String plate,
      String kind,
      String description,
      Money money,
      @JsonFormat(shape = JsonFormat.Shape.STRING) @Schema(type = "string", format = "decimal")
          BigDecimal tlAmount,
      LocalDate paidOn,
      long pendingDays,
      boolean invoiceable,
      // P4b-B4: müşteri payı ve faturalanma yolu (sefere bağlı → navlun faturası kalemi).
      UUID shareId,
      org.ece.blackrose.costshare.domain.CostShareTypes.InvoiceMode invoiceMode) {}

  public record RebillFacet(String field, List<FacetValue> values, boolean truncated) {}

  /** P5 D-22: {@code money} {@code FINANCIAL_VIEW} olmadan null. */
  public record LinkableExpense(UUID id, String plate, LocalDate date, String kind, Money money) {}

  /**
   * Seferin bir para hareketi (P6-B3, DA 1.19). {@code id} satır kimliğidir ({@code KAYNAK:kimlik},
   * ters satırda sonuna {@code :R}); {@code pairId} ters kayıt eşinin satır kimliği. Ters satırın
   * tutarı eksidir. {@code amount}/{@code tlAmount} {@code FINANCIAL_VIEW} olmadan null.
   */
  @Schema(name = "ShipmentMovementResponse")
  public record ShipmentMovementResponse(
      String id,
      MovementType type,
      String source,
      UUID sourceId,
      @NullableInSchema String subtype,
      LocalDate date,
      @NullableInSchema String description,
      @NullableInSchema UUID accountId,
      @NullableInSchema String accountName,
      @NullableInSchema BigDecimal amount,
      String currency,
      @NullableInSchema BigDecimal tlAmount,
      String status,
      MovementEffect effect,
      boolean reversal,
      @NullableInSchema String pairId,
      /**
       * DA-20b USD görünümü: satırın USD karşılığı — USD satırda tutarın kendisi, diğerinde TL
       * karşılığı satır tarihindeki USD kuruna (günlük elle kur, yoksa TCMB) bölünür. Kur yoksa ya
       * da mali izin yoksa null. Kayıt değil, gösterimdir.
       */
      @NullableInSchema BigDecimal usdAmount,
      /** Çevrimde kullanılan USD kuru (USD satırda kendi kuru); yoksa null. */
      @NullableInSchema BigDecimal usdRate) {

    public ShipmentMovementResponse withUsd(BigDecimal amountUsd, BigDecimal rate) {
      return new ShipmentMovementResponse(
          id,
          type,
          source,
          sourceId,
          subtype,
          date,
          description,
          accountId,
          accountName,
          amount,
          currency,
          tlAmount,
          status,
          effect,
          reversal,
          pairId,
          amountUsd,
          rate);
    }
  }

  @Schema(name = "ShipmentMovementTypeCountResponse")
  public record ShipmentMovementTypeCountResponse(MovementType type, long count) {}

  /**
   * Sefer hareketleri: kronolojik satırlar, tür sayıları (süzgeçten bağımsız) ve gösterilen
   * satırların TL toplamları. Süzgeçsiz faturalı seferde toplamlar kâr kartına eşittir; toplamlar
   * {@code FINANCIAL_VIEW} olmadan null.
   */
  @Schema(name = "ShipmentMovementListResponse")
  public record ShipmentMovementListResponse(
      List<ShipmentMovementResponse> items,
      List<ShipmentMovementTypeCountResponse> typeCounts,
      @NullableInSchema BigDecimal revenueTl,
      @NullableInSchema BigDecimal costTl,
      @NullableInSchema BigDecimal marginTl,
      /** DA-20b: yükleme ya da varış ülkesi TR dışı (ekran USD görünümüyle açılır). */
      boolean international,
      /** Gösterilen satırların USD toplamları (satır tarihindeki kurla); mali izin yoksa null. */
      @NullableInSchema BigDecimal revenueUsd,
      @NullableInSchema BigDecimal costUsd,
      @NullableInSchema BigDecimal marginUsd,
      /** USD karşılığı bulunamayan (kursuz) satır sayısı; toplamlara girmez. */
      int usdMissing) {

    public ShipmentMovementListResponse(
        List<ShipmentMovementResponse> items,
        List<ShipmentMovementTypeCountResponse> typeCounts,
        BigDecimal revenueTl,
        BigDecimal costTl,
        BigDecimal marginTl) {
      this(items, typeCounts, revenueTl, costTl, marginTl, false, null, null, null, 0);
    }
  }

  /**
   * Sefer çekmecesinden tahsilat (P6-B3): cari seferin müşterisi, iş yeri (ve şirket) seferinki;
   * kayıt {@code SettlementService} tahsilat yolundan geçer.
   */
  @Schema(name = "ShipmentCollectionRequest")
  public record ShipmentCollectionRequest(
      @NotNull SettlementMethod method,
      @NullableInSchema UUID fundAccountId,
      @NullableInSchema @Valid NewInstrument instrument,
      @NotNull @Valid Money money,
      @NotNull LocalDate date,
      @NullableInSchema @Size(max = 500) String description,
      @NullableInSchema @Positive BigDecimal exchangeRate,
      @NullableInSchema Boolean confirmWarnings,
      @NullableInSchema @Size(max = 50) String documentNo,
      @NullableInSchema SettlementChannel channel,
      @NullableInSchema UUID counterpartyBankAccountId,
      @NullableInSchema @Size(max = 50) List<@NotNull @Valid AllocationRequest> allocations) {}

  public record CloseShipmentRequest(@NotNull LocalDate date, @NotNull LocalDate dueDate) {}

  public record ProfitResponse(
      UUID shipmentId,
      String number,
      String accountName,
      ShipmentStatus status,
      BigDecimal revenueTl,
      BigDecimal costTl,
      BigDecimal marginTl,
      BigDecimal marginPercent,
      boolean invoiced,
      /** İptal edilmiş sefer: gelir yalnız iptal bedeli (yoksa 0), gider gerçekleşen (P4-B1a). */
      boolean cancellationLoss,
      /** P8-B5: kesilmiş fatura (ve toplu fatura kalemi) net TL; gelir = faturalı + tahmini. */
      BigDecimal billedRevenueTl,
      /** P8-B5: faturası kesilmemiş seferin tahmini geliri; fatura kesilince 0, kur yoksa boş. */
      BigDecimal estimatedRevenueTl,
      /** P9-B3: gider türü kırılımı (toplamı = {@code costTl}); mali izin yoksa boş. */
      List<ProfitCostKindResponse> costBreakdown,
      /**
       * Paket 16b: sürücü/taşeron masraf payı (geri kazanım); {@code costTl}'den düşülmüştür
       * (kırılımda {@code RECOVERED} eksi satırı). Mali izin yoksa boş.
       */
      BigDecimal recoveredTl,
      /**
       * Paket 16b: km oranlı yakıt payı (kırılımda {@code FUEL_ALLOCATED}); {@code costTl}'e
       * dahildir. Mali izin yoksa boş.
       */
      BigDecimal fuelAllocatedTl) {}

  /**
   * Kâr kartında gider türü payı (P9-B3): sefer gideri türü ({@code CostKind} adı), {@code EXPENSE}
   * (sefer bağlamlı kayıtlı masraf), {@code PER_DIEM} (onaylı harcırah dahil), {@code
   * FUEL_ALLOCATED} (km oranlı yakıt payı) ya da {@code RECOVERED} (sürücü/taşeron payı, eksi).
   */
  @Schema(name = "ProfitCostKindResponse")
  public record ProfitCostKindResponse(String kind, BigDecimal costTl) {}

  /**
   * Kısmi bedelle iptal (P4-B1a, D-15). Seferin cariye bağlı her açık gideri ya onaylanır ({@code
   * approvedCosts}, isteğe bağlı düzeltilmiş net tutarla) ya da reddedilir ({@code
   * discardedCostIds}); onaylananlar {@code date} tarihinde cariye ve {@code dueDate} vadeli ödeme
   * planına yazılır. {@code fee} doluysa müşteriye iptal bedeli faturası kesilir.
   */
  public record CancelWithCostsRequest(
      @NotBlank @Size(max = 500) String reason,
      @NotNull LocalDate date,
      @NotNull LocalDate dueDate,
      @NotNull List<@Valid @NotNull ApprovedCost> approvedCosts,
      @NotNull List<@NotNull UUID> discardedCostIds,
      @Valid CancellationFee fee) {}

  /** Onaylanan gider; {@code amount} boşsa kayıtlı net tutar yazılır. */
  public record ApprovedCost(@NotNull UUID costId, @Positive BigDecimal amount) {}

  /** Müşteri iptal bedeli: net tutar seferin para biriminde, KDV oranı kullanıcı seçer. */
  public record CancellationFee(
      @NotNull @Positive BigDecimal net,
      @NotNull UUID taxRateId,
      @NotNull LocalDate date,
      @NotNull LocalDate dueDate) {}

  public record Option(UUID id, String label) {}

  /** Kabul edilmiş teklif satırı; şirket, seferin iş yerinin şirketine göre süzmek içindir. */
  public record QuoteLineOption(UUID id, String label, UUID accountId, UUID companyId) {}

  /** Operasyon kullanıcısının finans ve CRM izni olmadan seçim yapabilmesi için. */
  public record ShipmentOptionsResponse(
      List<Option> customers,
      List<Option> carriers,
      List<Option> costAccounts,
      List<Option> tariffs,
      List<Option> taxRates,
      List<QuoteLineOption> acceptedQuoteLines) {}

  // 12.7 Sevk Nakliye Masrafları (taşeron gideri, §4.1, §4.3)

  /**
   * Taşeron giderini kaydeder ve hemen cariye işler (Y6). {@code money} NET tutardır; cariye
   * yazılan = net + KDV − tevkifat − kesinti.
   */
  public record SaveSubcontractCostRequest(
      @NotNull @Valid Money money,
      @NotNull @PositiveOrZero @Schema(type = "string", format = "decimal") BigDecimal vatAmount,
      @NotNull @PositiveOrZero @Schema(type = "string", format = "decimal")
          BigDecimal withholdingAmount,
      @NotNull @PositiveOrZero @Schema(type = "string", format = "decimal")
          BigDecimal deductionAmount,
      @Size(max = 50) String documentNo,
      @Size(max = 40) String documentType,
      @NotNull LocalDate costDate,
      @Positive @Schema(type = "string", format = "decimal") BigDecimal exchangeRate,
      @Size(max = 500) String description,
      TransportMode transportMode) {}

  public record ReverseCostRequest(
      @NotNull LocalDate date, @NotBlank @Size(max = 500) String reason) {}

  /**
   * Sefer giderinin onayı (P5-B6, DA 1.10): gider {@code date} tarihinde cariye, {@code dueDate}
   * vadeli taslak ödeme planına yazılır.
   */
  @Schema(name = "ApproveTripCostRequest")
  public record ApproveCostRequest(@NotNull LocalDate date, @NotNull LocalDate dueDate) {}

  public record SubcontractCurrencyAmountResponse(
      String currency,
      @JsonFormat(shape = JsonFormat.Shape.STRING) @Schema(type = "string", format = "decimal")
          BigDecimal amount) {}

  /** STI firma satırı; adres şifreli olduğu için gönderilmez. */
  public record SubcontractCarrierRowResponse(
      UUID accountId,
      String accountName,
      String accountCode,
      String companyNames,
      String phone,
      String city,
      String district,
      long legCount,
      List<SubcontractCurrencyAmountResponse> netTotals,
      List<SubcontractCurrencyAmountResponse> payableTotals) {}

  public record SubcontractSummaryResponse(
      List<SubcontractCarrierRowResponse> carriers,
      long carrierCount,
      long legCount,
      List<SubcontractCurrencyAmountResponse> netTotals) {}

  public record SubcontractLedgerRefResponse(
      UUID transactionId, LocalDate transactionDate, String description) {}

  /**
   * CSD satırı = taşerona verilen etap. Gider yoksa {@code costId} ve sonrası null. {@code
   * totalAmount} = net + KDV; {@code advanceAmount} her zaman 0 (OK-12.7-7).
   */
  public record SubcontractCostRowResponse(
      UUID shipmentId,
      String shipmentNumber,
      UUID legId,
      int legSequenceNo,
      ShipmentStatus shipmentStatus,
      String customerName,
      String cargoDescription,
      String freightInvoiceNumber,
      String vehiclePlate,
      String trailerPlate,
      String driverName,
      UUID branchId,
      String branchName,
      LocalDate loadingDate,
      TransportMode transportMode,
      UUID carrierAccountId,
      String carrierName,
      UUID costId,
      TripCostStatus status,
      Money money,
      @JsonFormat(shape = JsonFormat.Shape.STRING) @Schema(type = "string", format = "decimal")
          BigDecimal vatAmount,
      @JsonFormat(shape = JsonFormat.Shape.STRING) @Schema(type = "string", format = "decimal")
          BigDecimal withholdingAmount,
      @JsonFormat(shape = JsonFormat.Shape.STRING) @Schema(type = "string", format = "decimal")
          BigDecimal deductionAmount,
      @JsonFormat(shape = JsonFormat.Shape.STRING) @Schema(type = "string", format = "decimal")
          BigDecimal totalAmount,
      @JsonFormat(shape = JsonFormat.Shape.STRING) @Schema(type = "string", format = "decimal")
          BigDecimal payableAmount,
      @JsonFormat(shape = JsonFormat.Shape.STRING) @Schema(type = "string", format = "decimal")
          BigDecimal advanceAmount,
      String documentNo,
      String documentType,
      LocalDate costDate,
      @JsonFormat(shape = JsonFormat.Shape.STRING) @Schema(type = "string", format = "decimal")
          BigDecimal exchangeRate,
      String description,
      Instant postedAt,
      SubcontractLedgerRefResponse ledger) {}

  public record SubcontractCarrierDetailResponse(
      UUID accountId,
      String accountName,
      String accountCode,
      List<SubcontractCostRowResponse> rows,
      List<SubcontractCurrencyAmountResponse> netTotals,
      List<SubcontractCurrencyAmountResponse> payableTotals) {}
}
