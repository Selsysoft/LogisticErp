package org.ece.blackrose.fleet.maintenance;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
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
import org.ece.blackrose.fleet.domain.FleetTypes.ExpenseKind;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpensePayer;
import org.ece.blackrose.fleet.maintenance.MaintenanceTypes.BreakdownLocation;
import org.ece.blackrose.fleet.maintenance.MaintenanceTypes.BreakdownType;
import org.ece.blackrose.fleet.maintenance.MaintenanceTypes.MaintenanceState;
import org.ece.blackrose.fleet.maintenance.MaintenanceTypes.ServiceStatus;
import org.ece.blackrose.fleet.maintenance.MaintenanceTypes.ServiceType;

/** Servis, lastik ve arıza uçlarının istek/yanıtları (P7-B5). */
public final class MaintenanceDtos {

  private MaintenanceDtos() {}

  // --- servis

  /** Parça satırı; garanti bitişi boşsa servis tarihinden bir yıl sonra. */
  @Schema(name = "ServicePartRequest")
  public record PartRequest(
      @NotBlank @Size(max = 150) String name,
      @NotNull @Positive @Digits(integer = 10, fraction = 2) BigDecimal quantity,
      @NotNull @PositiveOrZero BigDecimal unitPrice,
      LocalDate warrantyUntil) {}

  /**
   * Servis kaydı; bir araç masrafı üretir (tedarikçi carisi, banka/kasa ya da sürücü ödedi; masraf
   * kuralları geçerlidir). Sonraki bakım km'si boşsa periyodik bakımda önceki aralıktan önerilir.
   */
  @Schema(name = "CreateServiceRecordRequest")
  public record CreateServiceRequest(
      @NotNull UUID vehicleId,
      @NotNull UUID branchId,
      @NotNull ServiceType type,
      @NotNull LocalDate date,
      @NotNull @PositiveOrZero @Digits(integer = 11, fraction = 1) BigDecimal odometerKm,
      @Size(max = 150) String serviceName,
      @NotNull @Valid Money money,
      UUID supplierAccountId,
      UUID fundAccountId,
      @Positive BigDecimal exchangeRate,
      ExpensePayer paidBy,
      UUID driverId,
      @Size(max = 50) String documentNo,
      @Size(max = 500) String description,
      @PositiveOrZero @Digits(integer = 11, fraction = 1) BigDecimal nextDueKm,
      LocalDate nextDueDate,
      @Valid @Size(max = 50) List<PartRequest> parts) {}

  @Schema(name = "ServiceRecordDateRequest")
  public record DateRequest(LocalDate date) {}

  @Schema(name = "ServicePartResponse")
  public record PartResponse(
      String name,
      BigDecimal quantity,
      BigDecimal unitPrice,
      BigDecimal total,
      LocalDate warrantyUntil,
      boolean underWarranty) {}

  @Schema(name = "ServiceRecordResponse")
  public record ServiceResponse(
      UUID id,
      UUID vehicleId,
      String plate,
      UUID branchId,
      UUID companyId,
      ServiceType type,
      LocalDate date,
      BigDecimal odometerKm,
      /** Önceki periyodik bakımın km'si ve o bakımdan bu yana km (yoksa boş). */
      BigDecimal previousKm,
      BigDecimal kmSincePrevious,
      String serviceName,
      Money money,
      BigDecimal nextDueKm,
      /** Sonraki bakım km'si girilmedi, önceki aralıktan önerildi. */
      boolean nextDueKmSuggested,
      LocalDate nextDueDate,
      String description,
      List<PartResponse> parts,
      UUID vehicleExpenseId,
      ExpenseKind expenseKind,
      ServiceStatus status,
      LocalDate reversedOn,
      /** Masraf yolunun uyarıları (geriye giden km gibi); yalnız kayıt yanıtında. */
      List<String> warnings) {}

  /** Yeni servis formu için öneri: önceki bakım, aradaki km, sonraki bakım km'si, garanti. */
  @Schema(name = "ServiceSuggestionResponse")
  public record SuggestionResponse(
      UUID previousServiceId,
      LocalDate previousDate,
      BigDecimal previousKm,
      BigDecimal kmSincePrevious,
      BigDecimal suggestedNextDueKm,
      LocalDate defaultWarrantyUntil) {}

  // --- lastik

  @Schema(name = "CreateTyreRequest")
  public record CreateTyreRequest(
      @NotNull UUID branchId,
      @NotBlank @Size(max = 60) String brand,
      @NotBlank @Size(max = 30) String size,
      @Size(max = 50) String serialNo,
      @Positive Integer quantity,
      LocalDate purchasedOn,
      /** Alım masrafı (lastik türünde araç masrafı); isteğe bağlı. */
      UUID vehicleExpenseId,
      @Size(max = 300) String note) {}

  @Schema(name = "TyreMountRequest")
  public record MountRequest(
      @NotNull UUID vehicleId,
      @NotNull LocalDate date,
      @NotNull @PositiveOrZero @Digits(integer = 11, fraction = 1) BigDecimal km,
      @Size(max = 30) String position) {}

  @Schema(name = "TyreUnmountRequest")
  public record UnmountRequest(
      @NotNull LocalDate date,
      @NotNull @PositiveOrZero @Digits(integer = 11, fraction = 1) BigDecimal km) {}

  @Schema(name = "TyreMountResponse")
  public record MountResponse(
      UUID id,
      UUID vehicleId,
      String plate,
      LocalDate mountedOn,
      BigDecimal mountKm,
      String position,
      LocalDate removedOn,
      BigDecimal removeKm,
      /** Bu takmada kat edilen km (takılıysa güncel km'ye kadar). */
      BigDecimal kmUsed,
      boolean open) {}

  @Schema(name = "TyreResponse")
  public record TyreResponse(
      UUID id,
      UUID branchId,
      String brand,
      String size,
      String serialNo,
      int quantity,
      LocalDate purchasedOn,
      UUID vehicleExpenseId,
      String note,
      boolean mounted,
      UUID currentVehicleId,
      String currentPlate,
      String currentPosition,
      /** Tüm takmalarda kat edilen km. */
      BigDecimal totalKm,
      List<MountResponse> mounts) {}

  // --- arıza/duruş

  @Schema(name = "SaveBreakdownRequest")
  public record SaveBreakdownRequest(
      @NotNull UUID vehicleId,
      @NotNull UUID branchId,
      @NotNull BreakdownType type,
      @NotNull Instant occurredAt,
      @NotNull BreakdownLocation locationKind,
      @Size(max = 200) String location,
      Instant serviceInAt,
      Instant serviceOutAt,
      /** Etkilenen sefer (isteğe bağlı). */
      UUID shipmentId,
      @Size(max = 500) String description) {}

  @Schema(name = "BreakdownResponse")
  public record BreakdownResponse(
      UUID id,
      UUID branchId,
      UUID vehicleId,
      String plate,
      BreakdownType type,
      Instant occurredAt,
      BreakdownLocation locationKind,
      String location,
      Instant serviceInAt,
      Instant serviceOutAt,
      UUID shipmentId,
      String shipmentNumber,
      String description,
      /** Duruş sürüyor (servisten çıkış yok). */
      boolean open,
      /** Duruş süresi: olaydan servisten çıkışa, sürüyorsa şimdiye (dakika). */
      long downtimeMinutes) {}

  // --- araç bakım durumu

  @Schema(name = "MountedTyreResponse")
  public record MountedTyre(
      UUID tyreId,
      String brand,
      String size,
      String serialNo,
      String position,
      LocalDate mountedOn,
      BigDecimal mountKm,
      BigDecimal kmUsed) {}

  @Schema(name = "OpenBreakdownResponse")
  public record OpenBreakdown(
      UUID id, BreakdownType type, Instant occurredAt, long downtimeMinutes) {}

  /**
   * Araç detayındaki bakım/lastik/duruş özeti. Son periyodik bakım ve planı; {@code state}
   * yaklaşıyor eşiği 1.000 km ya da 15 gün.
   */
  @Schema(name = "VehicleMaintenanceResponse")
  public record VehicleMaintenanceResponse(
      UUID vehicleId,
      String plate,
      BigDecimal currentKm,
      UUID lastServiceId,
      LocalDate lastServiceDate,
      BigDecimal lastServiceKm,
      BigDecimal kmSinceLastService,
      BigDecimal nextDueKm,
      LocalDate nextDueDate,
      BigDecimal kmRemaining,
      Long daysRemaining,
      MaintenanceState state,
      List<MountedTyre> mountedTyres,
      /** Takılı lastiklerin bu araçta kat ettiği km toplamı. */
      BigDecimal tyreUsageKm,
      OpenBreakdown openBreakdown) {}
}
