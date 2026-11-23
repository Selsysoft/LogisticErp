package org.ece.blackrose.fleet.maintenance;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.maintenance.MaintenanceRepositories.BreakdownRepository;
import org.ece.blackrose.fleet.maintenance.MaintenanceRepositories.ServiceRecordRepository;
import org.ece.blackrose.fleet.maintenance.MaintenanceRepositories.TyreMountRepository;
import org.ece.blackrose.fleet.maintenance.MaintenanceRepositories.TyreRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.service.LedgerEntry;
import org.ece.blackrose.fleet.service.LedgerEntrySource;
import org.ece.blackrose.fleet.service.LedgerEntryType;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.stereotype.Component;

/**
 * Araç dökümünün servis, lastik ve arıza kaynağı (P7-B5). Satırlar bilgi satırıdır (tutar yok):
 * servisin tutarı bağlı bakım/onarım masrafı satırındadır, ikinci kez sayılmaz.
 */
@Component
class MaintenanceLedgerSource implements LedgerEntrySource {

  private final ServiceRecordRepository services;
  private final TyreMountRepository mounts;
  private final TyreRepository tyres;
  private final BreakdownRepository breakdowns;
  private final VehicleRepository vehicles;
  private final TenantClock clock;

  MaintenanceLedgerSource(
      ServiceRecordRepository services,
      TyreMountRepository mounts,
      TyreRepository tyres,
      BreakdownRepository breakdowns,
      VehicleRepository vehicles,
      TenantClock clock) {
    this.services = services;
    this.mounts = mounts;
    this.tyres = tyres;
    this.breakdowns = breakdowns;
    this.vehicles = vehicles;
    this.clock = clock;
  }

  @Override
  public Set<LedgerEntryType> types() {
    return Set.of(
        LedgerEntryType.SERVICE_RECORD, LedgerEntryType.TYRE_MOUNT, LedgerEntryType.BREAKDOWN);
  }

  @Override
  public List<LedgerEntry> vehicleEntries(UUID vehicleId, LocalDate from, LocalDate to) {
    String plate = vehicles.findById(vehicleId).map(Vehicle::getPlate).orElse(null);
    List<LedgerEntry> entries = new ArrayList<>();
    for (ServiceRecord s : services.forLedger(vehicleId, from, to)) {
      entries.add(
          entry(
              s.getServiceDate(),
              LedgerEntryType.SERVICE_RECORD,
              s.getId(),
              s.getServiceName(),
              s.getType().label() + partsText(s),
              vehicleId,
              plate,
              s.getOdometerKm(),
              s.getType().name()));
    }
    for (TyreMount m : mounts.forLedger(vehicleId, from, to)) {
      String tyre =
          tyres.findById(m.getTyreId()).map(t -> t.getBrand() + " " + t.getSize()).orElse("Lastik");
      String text =
          "Lastik takıldı: " + tyre + (m.getPosition() == null ? "" : " · " + m.getPosition());
      if (!m.isOpen()) {
        text +=
            " · söküldü "
                + m.getRemovedOn()
                + ", "
                + MaintenanceRules.tyreKm(m.getMountKm(), m.getRemoveKm(), null).toPlainString()
                + " km";
      }
      entries.add(
          entry(
              m.getMountedOn(),
              LedgerEntryType.TYRE_MOUNT,
              m.getId(),
              null,
              text,
              vehicleId,
              plate,
              m.getMountKm(),
              m.isOpen() ? "MOUNTED" : "REMOVED"));
    }
    Instant now = Instant.now();
    for (Breakdown b :
        breakdowns.forLedger(vehicleId, clock.startOf(from), clock.startOf(to.plusDays(1)))) {
      long minutes = MaintenanceRules.minutes(b.getOccurredAt(), b.getServiceOutAt(), now);
      entries.add(
          entry(
              clock.dateOf(b.getOccurredAt()),
              LedgerEntryType.BREAKDOWN,
              b.getId(),
              null,
              b.getType().label()
                  + (b.getLocation() == null ? "" : " · " + b.getLocation())
                  + " · duruş "
                  + minutes / 60
                  + " sa "
                  + minutes % 60
                  + " dk",
              vehicleId,
              plate,
              null,
              b.getServiceOutAt() == null ? "OPEN" : "CLOSED"));
    }
    return entries;
  }

  private static String partsText(ServiceRecord s) {
    List<ServiceRecord.Part> parts = s.getParts();
    if (parts.isEmpty()) {
      return "";
    }
    StringBuilder text = new StringBuilder(" · ");
    for (int i = 0; i < parts.size(); i++) {
      text.append(i == 0 ? "" : ", ").append(parts.get(i).getName());
    }
    return text.toString();
  }

  @SuppressWarnings("java:S107")
  private static LedgerEntry entry(
      LocalDate date,
      LedgerEntryType type,
      UUID id,
      String reference,
      String description,
      UUID vehicleId,
      String plate,
      BigDecimal km,
      String status) {
    return new LedgerEntry(
        date,
        type,
        id,
        reference,
        description,
        null,
        vehicleId,
        plate,
        null,
        null,
        km,
        null,
        null,
        status);
  }
}
