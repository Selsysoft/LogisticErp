package org.ece.blackrose.fleet.incident;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpenseKind;
import org.ece.blackrose.fleet.domain.FleetTypes.ExpensePayer;
import org.ece.blackrose.fleet.incident.IncidentTypes.IncidentStatus;
import org.ece.blackrose.fleet.incident.IncidentTypes.IncidentType;

/** Ceza ve hasar/kaza uçlarının istek/yanıtları (P7-B4). */
public final class FleetIncidentDtos {

  private FleetIncidentDtos() {}

  /**
   * Yeni olay. Ödeyen alanları araç masrafıyla aynıdır: SUPPLIER (ör. vergi dairesi carisine borç),
   * FUND (banka/kasadan ödendi), DRIVER (sürücü cebinden ödedi). FUND ve DRIVER'da olay ödenmiş
   * sayılır. {@code driverId} öneri ucundan doldurulur, değiştirilebilir.
   */
  @Schema(name = "CreateFleetIncidentRequest")
  public record CreateIncidentRequest(
      @NotNull IncidentType type,
      @NotNull LocalDate date,
      @Size(max = 200) String location,
      @NotNull UUID vehicleId,
      UUID driverId,
      @NotNull @Valid Money money,
      @Positive BigDecimal exchangeRate,
      LocalDate discountDeadline,
      @NotNull UUID branchId,
      ExpensePayer paidBy,
      UUID supplierAccountId,
      UUID fundAccountId,
      @Size(max = 50) String documentNo,
      @Size(max = 500) String description) {}

  /** Sürücüye yaz: tutar boşsa olayın tamamı; tarih cari tarihi (boşsa bugün). */
  @Schema(name = "FleetIncidentDriverShareRequest")
  public record DriverShareRequest(@Positive BigDecimal amount, LocalDate date) {}

  /** Ödendi işareti ya da iptal tarihi (boşsa bugün). */
  @Schema(name = "FleetIncidentDateRequest")
  public record IncidentDateRequest(LocalDate date) {}

  /**
   * Olay. Mali alanlar ({@code money}, {@code driverShare}) {@code FINANCIAL_VIEW} izni yoksa null.
   * {@code discountDueSoon}: ödenmemiş ve indirimli ödeme gününe 3 gün ya da daha az kaldı.
   */
  @Schema(name = "FleetIncidentResponse")
  public record IncidentResponse(
      UUID id,
      IncidentType type,
      LocalDate date,
      String location,
      UUID vehicleId,
      String plate,
      UUID driverId,
      String driverName,
      Money money,
      LocalDate discountDeadline,
      boolean discountDueSoon,
      boolean paid,
      LocalDate paidOn,
      String documentNo,
      String description,
      UUID companyId,
      UUID branchId,
      UUID vehicleExpenseId,
      ExpenseKind expenseKind,
      UUID driverShareId,
      Money driverShare,
      IncidentStatus status,
      LocalDate reversedOn) {}

  /** O tarihteki araç–sürücü eşlemesi; eşleme yoksa sürücü alanları null. */
  @Schema(name = "FleetIncidentDriverSuggestionResponse")
  public record DriverSuggestionResponse(
      UUID vehicleId,
      LocalDate date,
      UUID driverId,
      String driverName,
      UUID assignmentId,
      LocalDate validFrom,
      LocalDate validTo) {}
}
