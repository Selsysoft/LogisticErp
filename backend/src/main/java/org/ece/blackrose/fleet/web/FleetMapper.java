package org.ece.blackrose.fleet.web;

import java.math.BigDecimal;
import java.util.List;
import org.ece.blackrose.alert.AlertDtos.AlertBadge;
import org.ece.blackrose.common.audit.AuditNames;
import org.ece.blackrose.common.completeness.CompletenessTypes.MissingItem;
import org.ece.blackrose.fleet.domain.ComplianceDocument;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.PersonnelDocumentType;
import org.ece.blackrose.fleet.domain.ResourceBlock;
import org.ece.blackrose.fleet.domain.TrackingProvider;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.domain.VehicleExpense;
import org.ece.blackrose.fleet.domain.VehicleOdometerReading;
import org.ece.blackrose.fleet.service.DriverOverviewService.DriverStats;
import org.ece.blackrose.fleet.web.FleetDtos.BlockResponse;
import org.ece.blackrose.fleet.web.FleetDtos.DocumentResponse;
import org.ece.blackrose.fleet.web.FleetDtos.DriverResponse;
import org.ece.blackrose.fleet.web.FleetDtos.OdometerReadingResponse;
import org.ece.blackrose.fleet.web.FleetDtos.PersonnelDocumentTypeResponse;
import org.ece.blackrose.fleet.web.FleetDtos.TrackingProviderResponse;
import org.ece.blackrose.fleet.web.FleetDtos.VehicleExpenseResponse;
import org.ece.blackrose.fleet.web.FleetDtos.VehicleListResponse;
import org.ece.blackrose.fleet.web.FleetDtos.VehicleOperationResponse;
import org.ece.blackrose.fleet.web.FleetDtos.VehiclePairing;
import org.ece.blackrose.fleet.web.FleetDtos.VehicleResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(uses = AuditNames.class)
public interface FleetMapper {

  @Mapping(target = "missing", expression = "java(java.util.List.of())")
  @Mapping(target = "operation", ignore = true)
  @Mapping(target = "pairing", ignore = true)
  @Mapping(target = "createdByName", source = "createdBy", qualifiedByName = AuditNames.QUALIFIER)
  @Mapping(target = "updatedByName", source = "updatedBy", qualifiedByName = AuditNames.QUALIFIER)
  VehicleResponse toResponse(Vehicle vehicle);

  /** Tek kayıt: operasyon durumuyla (P6-B10). */
  @Mapping(target = "missing", expression = "java(java.util.List.of())")
  @Mapping(target = "operation", source = "operation")
  @Mapping(target = "pairing", ignore = true)
  @Mapping(target = "status", source = "vehicle.status")
  @Mapping(
      target = "createdByName",
      source = "vehicle.createdBy",
      qualifiedByName = AuditNames.QUALIFIER)
  @Mapping(
      target = "updatedByName",
      source = "vehicle.updatedBy",
      qualifiedByName = AuditNames.QUALIFIER)
  VehicleResponse toResponse(Vehicle vehicle, VehicleOperationResponse operation);

  /**
   * Liste satırı: eksiklerle (P5-B5); kayıt izi adı çözülmez (N+1 olmasın); piyasa şoförü telefonu
   * yok (D-14).
   */
  @Mapping(target = "missing", source = "missing")
  @Mapping(target = "operation", source = "operation")
  @Mapping(target = "pairing", source = "pairing")
  @Mapping(target = "status", source = "vehicle.status")
  @Mapping(target = "createdByName", ignore = true)
  @Mapping(target = "updatedByName", ignore = true)
  @Mapping(target = "worstSeverity", source = "alert.worstSeverity")
  @Mapping(target = "alertCount", source = "alert.alertCount")
  VehicleListResponse toListResponse(
      Vehicle vehicle,
      List<MissingItem> missing,
      VehicleOperationResponse operation,
      VehiclePairing pairing,
      AlertBadge alert);

  /** Kimlik no yalnız maskeli; adres yalnız "var" bayrağı (2.10). */
  @Mapping(target = "hasAddress", expression = "java(driver.getAddressEnc() != null)")
  @Mapping(target = "missingDocumentTypes", source = "missingDocumentTypes")
  @Mapping(target = "activity", source = "stats.activity")
  @Mapping(target = "currentVehicleId", source = "stats.currentVehicleId")
  @Mapping(target = "currentVehiclePlate", source = "stats.currentVehiclePlate")
  @Mapping(target = "pendingAdvanceRequests", source = "stats.pendingAdvanceRequests")
  @Mapping(target = "pendingExpenseApprovals", source = "stats.pendingExpenseApprovals")
  @Mapping(target = "pendingLeaveRequests", source = "stats.pendingLeaveRequests")
  @Mapping(target = "drivingDays", source = "stats.drivingDays")
  @Mapping(target = "missing", source = "stats.missing")
  @Mapping(target = "createdByName", ignore = true)
  @Mapping(target = "updatedByName", ignore = true)
  @Mapping(target = "fuelLitersPer100Km", source = "fuelLitersPer100Km")
  @Mapping(target = "score", source = "score")
  @Mapping(target = "worstSeverity", source = "alert.worstSeverity")
  @Mapping(target = "alertCount", source = "alert.alertCount")
  DriverResponse toResponse(
      Driver driver,
      List<String> missingDocumentTypes,
      DriverStats stats,
      BigDecimal fuelLitersPer100Km,
      BigDecimal score,
      AlertBadge alert);

  /** Tek kayıt: kayıt izi adları çözülür (P6-B2). */
  @Mapping(target = "hasAddress", expression = "java(driver.getAddressEnc() != null)")
  @Mapping(target = "missingDocumentTypes", source = "missingDocumentTypes")
  @Mapping(target = "activity", source = "stats.activity")
  @Mapping(target = "currentVehicleId", source = "stats.currentVehicleId")
  @Mapping(target = "currentVehiclePlate", source = "stats.currentVehiclePlate")
  @Mapping(target = "pendingAdvanceRequests", source = "stats.pendingAdvanceRequests")
  @Mapping(target = "pendingExpenseApprovals", source = "stats.pendingExpenseApprovals")
  @Mapping(target = "pendingLeaveRequests", source = "stats.pendingLeaveRequests")
  @Mapping(target = "drivingDays", source = "stats.drivingDays")
  @Mapping(target = "missing", source = "stats.missing")
  @Mapping(
      target = "createdByName",
      source = "driver.createdBy",
      qualifiedByName = AuditNames.QUALIFIER)
  @Mapping(
      target = "updatedByName",
      source = "driver.updatedBy",
      qualifiedByName = AuditNames.QUALIFIER)
  @Mapping(target = "fuelLitersPer100Km", source = "fuelLitersPer100Km")
  @Mapping(target = "score", source = "score")
  @Mapping(target = "worstSeverity", source = "alert.worstSeverity")
  @Mapping(target = "alertCount", source = "alert.alertCount")
  DriverResponse toDetailResponse(
      Driver driver,
      List<String> missingDocumentTypes,
      DriverStats stats,
      BigDecimal fuelLitersPer100Km,
      BigDecimal score,
      AlertBadge alert);

  PersonnelDocumentTypeResponse toResponse(PersonnelDocumentType type);

  TrackingProviderResponse toResponse(TrackingProvider provider);

  @Mapping(target = "expiresOn", source = "displayExpiresOn")
  DocumentResponse toResponse(ComplianceDocument document);

  BlockResponse toResponse(ResourceBlock block);

  VehicleExpenseResponse toResponse(VehicleExpense expense);

  OdometerReadingResponse toResponse(VehicleOdometerReading reading);
}
