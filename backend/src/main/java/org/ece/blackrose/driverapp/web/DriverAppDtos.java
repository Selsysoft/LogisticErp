package org.ece.blackrose.driverapp.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.costshare.web.CostShareDtos.ShareLine;
import org.ece.blackrose.driverapp.domain.DriverEvent;
import org.ece.blackrose.driverapp.domain.DriverExpense;
import org.ece.blackrose.driverapp.service.DriverExpenseHistory;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceChannel;
import org.ece.blackrose.shipment.domain.ShipmentTypes.CostKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;

public final class DriverAppDtos {

  private DriverAppDtos() {}

  /** Fiyat, cari ve kâr bilgisi bilerek yoktur. */
  public record TripResponse(
      UUID id,
      String number,
      ShipmentStatus status,
      String origin,
      String destination,
      Instant plannedPickup,
      Instant plannedDelivery,
      String shipperName,
      String consigneeName,
      List<TripLeg> legs,
      List<TripCargo> cargo,
      TripStepsView steps,
      /** Seferdeki aracında takip cihazı var: telefondan konum paylaşımı kapalı (SFR-040 c). */
      boolean trackedByDevice) {}

  /**
   * Sefer adımları (sofor.md §11): aşama, şu an yapılabilecek adımlar ve varsa geri alınabilecek
   * son adımla geri alma süresinin sonu (sunucu zamanı).
   */
  public record TripStepsView(
      String phase, List<DriverEvent.Kind> allowed, DriverEvent.Kind undoKind, Instant undoUntil) {}

  public record UndoStepRequest(@NotNull UUID clientId) {}

  public record TripLeg(
      int sequenceNo,
      String origin,
      String destination,
      Instant plannedStart,
      Instant plannedEnd,
      String plate) {}

  public record TripCargo(String description, BigDecimal weightKg) {}

  public record TripEventRequest(
      @NotNull UUID clientId,
      @NotNull DriverEvent.Kind kind,
      @NotNull Instant occurredAt,
      @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
      @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
      @Size(max = 500) String note) {}

  public record ClientOpResponse(UUID id, boolean duplicate) {}

  public record DriverPositionRequest(
      @NotNull Instant recordedAt,
      @NotNull @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
      @NotNull @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
      @PositiveOrZero BigDecimal speedKmh) {}

  public record MyExpenseResponse(
      UUID id,
      UUID shipmentId,
      CostKind kind,
      Money money,
      LocalDate date,
      String description,
      DriverExpense.Status status,
      String reviewNote,
      /** Sırasıyla en çok 6 görsel (SFR-021). */
      List<UUID> fileIds,
      /** Ekleme-yalnız durum geçmişi, eskiden yeniye (SFR-F06-004). */
      List<ExpenseHistoryEntry> history,
      /** Bu kayıt reddedilen hangi masrafın yeniden gönderimi. */
      UUID resubmitsId,
      /** Reddedildiyse yeniden gönderildi mi (bir kez). */
      boolean resubmitted,
      /** Ofisin kapattığı sefere girildi (SFR-022). */
      boolean afterClose) {}

  public record ExpenseHistoryEntry(
      DriverExpenseHistory.Action action, String note, boolean byDriver, Instant at) {}

  public record ReviewExpenseResponse(
      UUID id,
      String driverName,
      String driverCode,
      UUID shipmentId,
      String shipmentNumber,
      CostKind kind,
      Money money,
      LocalDate date,
      String description,
      DriverExpense.Status status,
      String reviewNote,
      UUID receiptFileId,
      UUID driverId,
      UUID vehicleId,
      String vehiclePlate,
      UUID branchId,
      AdvanceChannel channel,
      String receiptNo,
      /** Sefere bağlı onaylanmış masrafın sefer gideri; sefersiz onayda boş. */
      UUID tripCostId,
      /** Sırasıyla en çok 6 görsel (SFR-021); ilki {@code receiptFileId}. */
      List<UUID> fileIds,
      /** Reddedilen hangi masrafın yeniden gönderimi (SFR-022). */
      UUID resubmitsId,
      /** Ofisin kapattığı sefere girildi (SFR-022). */
      boolean afterClose) {}

  /**
   * Ofisten sürücü adına masraf (P4b-B3, karar 9): kanal OFFICE ya da PHONE; sefer ve araç isteğe
   * bağlı. Onaya düşer; {@code approve=true} ise aynı işlemde onaylanır ve {@code shares} verilirse
   * paylaştırılır (2026-12-03, operasyon hızlı masraf). Pay verilip onay istenmezse 400.
   */
  public record CreateDriverExpenseRequest(
      @NotNull UUID driverId,
      UUID shipmentId,
      UUID vehicleId,
      @NotNull CostKind kind,
      @NotNull @Valid Money money,
      @NotNull LocalDate date,
      @Size(max = 500) String description,
      @Size(max = 50) String receiptNo,
      @NotNull AdvanceChannel channel,
      /** Aynı fiş no ile mükerrer uyarısını (409 DUPLICATE_RECEIPT) bilerek aşar. */
      Boolean allowDuplicate,
      /** Kayıtla birlikte onay (ikinci onay düzeyi açıksa 409 APPROVAL_INBOX_REQUIRED). */
      Boolean approve,
      /** Onaydan sonra kaydedilecek pay takımı (boş ya da yok = tamamı bize ait). */
      @Size(max = 20) List<@Valid @NotNull ShareLine> shares) {

    /** Yalnız kayıt (eski çağıranlar ve sürücü uygulaması dışı testler). */
    public CreateDriverExpenseRequest(
        UUID driverId,
        UUID shipmentId,
        UUID vehicleId,
        CostKind kind,
        Money money,
        LocalDate date,
        String description,
        String receiptNo,
        AdvanceChannel channel,
        Boolean allowDuplicate) {
      this(
          driverId,
          shipmentId,
          vehicleId,
          kind,
          money,
          date,
          description,
          receiptNo,
          channel,
          allowDuplicate,
          null,
          null);
    }
  }

  /**
   * Onay seçeneği: {@code withoutTrip=true} kapalı/iptal seferdeki masrafı sefere bağlamadan sürücü
   * carisine yazar.
   */
  public record ApproveExpenseRequest(Boolean withoutTrip) {}

  @Schema(name = "DriverExpenseFacet")
  public record ExpenseFacet(String field, List<ExpenseFacetValue> values, boolean truncated) {}

  @Schema(name = "DriverExpenseFacetValue")
  public record ExpenseFacetValue(String value, String label, long count) {}

  public record RejectExpenseRequest(@NotBlank @Size(max = 500) String note) {}

  public record LinkDriverUserRequest(@Size(max = 254) String email) {}

  public record DriverUserResponse(String email) {}

  /** Şoför kartından hesap açma (dar yol): yalnız e-posta; ad ve telefon karttan gelir. */
  public record OpenDriverAccountRequest(@NotBlank @Email @Size(max = 254) String email) {}

  /** Açılan hesap: davet e-postası gider, durum {@code INVITED}. */
  public record DriverAccountResponse(String email, String status) {}
}
