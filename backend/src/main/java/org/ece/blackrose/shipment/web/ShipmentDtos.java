package org.ece.blackrose.shipment.web;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.crm.web.CrmDtos.PriceBreakdown;
import org.ece.blackrose.fleet.web.FleetDtos.AvailabilityResponse;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ChangeEntity;
import org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.DocumentStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.DocumentType;
import org.ece.blackrose.shipment.domain.ShipmentTypes.EventType;
import org.ece.blackrose.shipment.domain.ShipmentTypes.InvoiceStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StepAction;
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
      @NotBlank @Size(max = 100) String origin,
      @NotBlank @Size(max = 100) String destination,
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
      List<@Valid CargoRequest> cargo) {}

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
      BigDecimal actualKm) {}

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
      List<NextStep> nextSteps) {}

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
      List<NextStep> nextSteps) {}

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
      @NotNull Instant plannedEnd) {}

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

  public record SavePodRequest(
      @NotBlank @Size(max = 200) String recipientName,
      @NotNull Instant deliveredAt,
      BigDecimal latitude,
      BigDecimal longitude,
      @Size(max = 500) String note) {}

  public record PodResponse(
      UUID id,
      UUID shipmentId,
      String recipientName,
      Instant deliveredAt,
      BigDecimal latitude,
      BigDecimal longitude,
      String note,
      String createdBy) {}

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

  public record IssueInvoiceRequest(
      @NotNull LocalDate invoiceDate,
      @NotNull LocalDate dueDate,
      @Positive BigDecimal exchangeRate) {}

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
      InvoiceStatus status) {}

  /** Cari seçilirse kapanışta borç yazılır; araç gideri seçilirse yalnız kârlılıkta sayılır. */
  public record SaveCostRequest(
      @NotNull CostKind kind,
      UUID legId,
      UUID accountId,
      UUID vehicleExpenseId,
      @Valid Money money,
      @Positive BigDecimal exchangeRate,
      LocalDate date,
      @Size(max = 500) String description) {}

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
      LocalDate costDate) {}

  public record LinkableExpense(UUID id, String plate, LocalDate date, String kind, Money money) {}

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
      boolean invoiced) {}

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
