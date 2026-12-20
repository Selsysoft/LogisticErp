package org.ece.blackrose.driverapp.web;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.driverapp.web.DriverAppDtos.TripCargo;
import org.ece.blackrose.driverapp.web.DriverAppDtos.TripLeg;
import org.ece.blackrose.fleet.asset.AssetTypes.AssignmentStatus;
import org.ece.blackrose.fleet.domain.FleetTypes.DriverStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StopKind;
import org.ece.blackrose.shipment.domain.ShipmentTypes.StopStatus;

/**
 * Sürücü "Hesabım" yanıtları (P4b-B2b). Fiyat, cari ve düz kişisel veri (T.C. no, adres) bilerek
 * yoktur; kimlik yalnız maskeli, adres yalnız "var" bayrağıyla.
 */
public final class DriverSelfDtos {

  private DriverSelfDtos() {}

  /** Gelecek: QUOTED/PLANNED/LOADED/IN_TRANSIT; geçmiş: DELIVERED/INVOICED/CLOSED. */
  public enum TripScope {
    UPCOMING,
    PAST
  }

  public record DriverSelfResponse(
      UUID id,
      String code,
      String fullName,
      String phone,
      String licenseClass,
      DriverStatus status,
      UUID branchId,
      String branchName,
      UUID companyId,
      String companyName,
      String nationalIdMasked,
      boolean hasAddress,
      String currentVehiclePlate,
      List<DriverSelfDocument> documents) {}

  /**
   * Kendi belgesi: uygunluk belgesinde {@code code} belge türü ({@code name} boş), personel
   * belgesinde tip kodu ve adı. {@code expiresOn} süresiz belgede boş.
   */
  public record DriverSelfDocument(String code, String name, LocalDate expiresOn) {}

  /** {@code confirmed=false}: teklif aşamasında, kesinleşmedi. */
  public record DriverTripListItem(
      UUID id,
      String number,
      ShipmentStatus status,
      boolean confirmed,
      String origin,
      String destination,
      Instant plannedPickup,
      Instant plannedDelivery,
      String vehiclePlate,
      DriverTripDestination destinationStop) {}

  /**
   * Seferin gideceği adres: son teslim durağı (P8-B4). Koordinat durakta yoksa null; fiyat ve cari
   * yoktur.
   */
  @Schema(name = "DriverTripDestination")
  public record DriverTripDestination(
      String name,
      String address,
      String city,
      String district,
      BigDecimal latitude,
      BigDecimal longitude) {}

  /**
   * Sürücünün kendi zimmeti (P8-B4): değer, kişi ve iş yeri alanı yok. {@code receivedAt} "teslim
   * aldım" onayı (SFR-F07-001); yoksa null.
   */
  @Schema(name = "DriverOwnAsset")
  public record DriverOwnAsset(
      UUID id,
      String assetName,
      String assetCategory,
      String serialNo,
      int quantity,
      LocalDate assignedOn,
      AssignmentStatus status,
      LocalDate closedOn,
      String notes,
      java.time.Instant receivedAt) {}

  public record DriverTripDetailResponse(
      UUID id,
      String number,
      ShipmentStatus status,
      boolean confirmed,
      String origin,
      String destination,
      Instant plannedPickup,
      Instant plannedDelivery,
      String shipperName,
      String consigneeName,
      List<TripLeg> legs,
      List<TripCargo> cargo,
      List<DriverTripStop> stops,
      List<DriverTripAmount> myFees,
      List<DriverTripExpense> myExpenses) {}

  /** Şoförün bu seferdeki etkin sefer ücreti tahakkuku (sofor.md SFR-014); kâr ve fiyat yok. */
  public record DriverTripAmount(java.math.BigDecimal amount, String currency) {}

  /** Şoförün bu sefere girdiği masraf ve durumu. */
  public record DriverTripExpense(
      String kind,
      java.math.BigDecimal amount,
      String currency,
      String status,
      java.time.LocalDate expenseDate) {}

  /** İrtibat adı/telefonu yalnız gelecek seferde dolu. */
  public record DriverTripStop(
      int sequenceNo,
      StopKind kind,
      StopStatus status,
      String name,
      String address,
      String city,
      String district,
      BigDecimal latitude,
      BigDecimal longitude,
      Instant plannedAt,
      String contactName,
      String contactPhone) {}
}
