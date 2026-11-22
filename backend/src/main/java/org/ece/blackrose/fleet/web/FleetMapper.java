package org.ece.blackrose.fleet.web;

import java.util.List;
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
import org.ece.blackrose.fleet.web.FleetDtos.VehicleResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface FleetMapper {

  @Mapping(target = "missing", expression = "java(java.util.List.of())")
  VehicleResponse toResponse(Vehicle vehicle);

  /** Liste satırı: eksiklerle (P5-B5). */
  @Mapping(target = "missing", source = "missing")
  VehicleResponse toResponse(Vehicle vehicle, List<MissingItem> missing);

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
  DriverResponse toResponse(Driver driver, List<String> missingDocumentTypes, DriverStats stats);

  PersonnelDocumentTypeResponse toResponse(PersonnelDocumentType type);

  TrackingProviderResponse toResponse(TrackingProvider provider);

  @Mapping(target = "expiresOn", source = "displayExpiresOn")
  DocumentResponse toResponse(ComplianceDocument document);

  BlockResponse toResponse(ResourceBlock block);

  VehicleExpenseResponse toResponse(VehicleExpense expense);

  OdometerReadingResponse toResponse(VehicleOdometerReading reading);
}
