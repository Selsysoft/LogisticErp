package org.ece.blackrose.reporting.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.ece.blackrose.fleet.web.FleetReportDtos.FleetInventoryReportResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.FleetInventoryRowResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.FuelConsumptionReportResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.FuelConsumptionRowResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.FuelPurchaseRowResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.FuelPurchasesReportResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.MaintenanceCostRowResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.MaintenanceCostsReportResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.MaintenancePlanReportResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.MaintenancePlanRowResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.VehicleDriverTripRowResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.VehicleProfitRowResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.VehicleProfitabilityReportResponse;
import org.ece.blackrose.fleet.web.FleetReportDtos.VehicleTripsReportResponse;
import org.ece.blackrose.fleet.web.LedgerDtos.DriverLedgerResponse;
import org.ece.blackrose.fleet.web.LedgerDtos.LedgerEntryResponse;
import org.ece.blackrose.fleet.web.LedgerDtos.VehicleLedgerResponse;
import org.ece.blackrose.reporting.service.TableExporter.Table;

/**
 * Araç, yakıt ve bakım raporlarının (P8-B7) dışa aktarım tabloları. Ekranla aynı rakamlar: tablo
 * aynı yanıt nesnesinden kurulur. Mali yetkisi olmayanda tutar sütunları hiç yazılmaz.
 */
public final class FleetReportTables {

  private FleetReportTables() {}

  public static Table profitability(
      VehicleProfitabilityReportResponse report, String subtitle, boolean money) {
    List<String> headers =
        headers(
            money,
            List.of("Plaka", "Tür", "Sefer", "Km", "Litre", "L/100 km"),
            List.of(
                "Gelir (TL)",
                "Yakıt + AdBlue (TL)",
                "Bakım-onarım (TL)",
                "Lastik (TL)",
                "Poliçe (TL)",
                "Ceza/hasar (TL)",
                "Diğer (TL)",
                "Geri kazanım (TL)",
                "Gider (TL)",
                "Net kâr (TL)"));
    List<List<Object>> rows = new ArrayList<>();
    for (VehicleProfitRowResponse r : report.rows()) {
      List<Object> cells = cells(r.plate(), r.kind(), r.tripCount(), r.totalKm(), r.totalLiters());
      cells.add(r.litersPer100Km());
      if (money) {
        cells.addAll(
            cells(
                r.revenueTl(),
                r.fuelTl(),
                r.maintenanceTl(),
                r.tyreTl(),
                r.policyTl(),
                r.fineTl(),
                r.otherTl(),
                r.recoveredTl(),
                r.expenseTl(),
                r.netProfitTl()));
      }
      rows.add(cells);
    }
    List<Object> total = cells("Toplam", null, report.tripCount(), report.totalKm());
    total.addAll(cells(report.totalLiters(), null));
    if (money) {
      total.addAll(
          cells(
              report.revenueTl(),
              report.fuelTl(),
              report.maintenanceTl(),
              report.tyreTl(),
              report.policyTl(),
              report.fineTl(),
              report.otherTl(),
              report.recoveredTl(),
              report.expenseTl(),
              report.netProfitTl()));
    }
    rows.add(total);
    return new Table("Araç kârlılığı", subtitle, headers, rows);
  }

  public static Table ledger(VehicleLedgerResponse report, String subtitle, boolean money) {
    List<String> headers =
        headers(
            money,
            List.of("Tarih", "Tür", "Belge", "Açıklama", "Plaka", "Sürücü", "Km", "Litre"),
            List.of("Tutar (TL)", "Durum"));
    if (!money) {
      headers.add("Durum");
    }
    List<List<Object>> rows = new ArrayList<>();
    for (LedgerEntryResponse e : report.content()) {
      List<Object> cells =
          cells(
              e.date(),
              e.type(),
              e.reference(),
              e.description(),
              e.plate(),
              e.driverName(),
              e.km(),
              e.liters());
      if (money) {
        cells.add(e.amountTl());
      }
      cells.add(e.status());
      rows.add(cells);
    }
    String plate = report.summary().plate();
    return new Table("Araç dökümü · " + plate, subtitle, headers, rows);
  }

  public static Table driverLedger(DriverLedgerResponse report, String subtitle, boolean money) {
    List<String> headers =
        headers(
            money,
            List.of("Tarih", "Tür", "Belge", "Açıklama", "Plaka", "Sürücü", "Km", "Litre"),
            List.of("Tutar (TL)"));
    headers.add("Durum");
    List<List<Object>> rows = new ArrayList<>();
    for (LedgerEntryResponse e : report.content()) {
      List<Object> cells =
          cells(
              e.date(),
              e.type(),
              e.reference(),
              e.description(),
              e.plate(),
              e.driverName(),
              e.km(),
              e.liters());
      if (money) {
        cells.add(e.amountTl());
      }
      cells.add(e.status());
      rows.add(cells);
    }
    return new Table("Sürücü dökümü · " + report.summary().driverName(), subtitle, headers, rows);
  }

  public static Table inventory(FleetInventoryReportResponse report, boolean money) {
    List<String> headers =
        headers(
            money,
            List.of(
                "Grup",
                "Kod / plaka",
                "Ad",
                "Tür",
                "Durum",
                "Sahiplik",
                "İş yeri",
                "Adet",
                "Zimmet / bağlı"),
            List.of("Değer", "Para birimi"));
    List<List<Object>> rows = new ArrayList<>();
    for (FleetInventoryRowResponse r : report.rows()) {
      List<Object> cells =
          cells(
              r.category(),
              r.code(),
              r.name(),
              r.type(),
              r.status(),
              r.ownership(),
              r.branchName(),
              r.quantity(),
              r.holders());
      if (money) {
        cells.addAll(cells(r.valueAmount(), r.currency()));
      }
      rows.add(cells);
    }
    return new Table(
        "Envanter",
        report.vehicles()
            + " araç, "
            + report.trailers()
            + " dorse, "
            + report.assets()
            + " demirbaş",
        headers,
        rows);
  }

  public static Table vehicleTrips(VehicleTripsReportResponse report, boolean money) {
    List<String> headers =
        headers(
            money,
            List.of("Plaka", "Sürücü", "Sefer", "Km", "Litre", "L/100 km"),
            List.of("Yakıt (TL)", "Sürücü masrafı (TL)"));
    List<List<Object>> rows = new ArrayList<>();
    for (VehicleDriverTripRowResponse r : report.rows()) {
      List<Object> cells = cells(r.plate(), r.driverName(), r.tripCount(), r.km(), r.liters());
      cells.add(r.litersPer100Km());
      if (money) {
        cells.addAll(cells(r.fuelTl(), r.driverExpenseTl()));
      }
      rows.add(cells);
    }
    return new Table("Araç × sürücü seferleri", report.from() + " - " + report.to(), headers, rows);
  }

  public static Table fuelPurchases(FuelPurchasesReportResponse report, boolean money) {
    List<String> headers =
        headers(
            money,
            List.of("Tarih", "Plaka", "Litre"),
            List.of("Tutar (TL)", "KDV hariç (TL)", "TL/L"));
    headers.addAll(List.of("İstasyon", "Ödeme şekli", "Fiş no", "Km", "Ekstre satırı"));
    List<List<Object>> rows = new ArrayList<>();
    for (FuelPurchaseRowResponse r : report.rows()) {
      List<Object> cells = cells(r.date(), r.plate(), r.liters());
      if (money) {
        cells.addAll(cells(r.amountTl(), r.netTl(), r.tlPerLiter()));
      }
      cells.addAll(
          cells(
              r.station(),
              r.paymentMethod(),
              r.receiptNo(),
              r.odometerKm(),
              r.statementLine() ? "Evet" : "Hayır"));
      rows.add(cells);
    }
    List<Object> total = cells("Toplam", null, report.liters());
    if (money) {
      total.addAll(cells(report.amountTl(), report.netTl(), report.tlPerLiter()));
    }
    rows.add(total);
    return new Table("Yakıt alım dökümü", report.from() + " - " + report.to(), headers, rows);
  }

  public static Table fuelConsumption(FuelConsumptionReportResponse report, boolean money) {
    List<String> headers =
        headers(
            money,
            List.of("Plaka", "Km", "Litre", "L/100 km"),
            List.of("Tutar (TL)", "TL/L", "TL/km"));
    List<List<Object>> rows = new ArrayList<>();
    for (FuelConsumptionRowResponse r : report.rows()) {
      List<Object> cells = cells(r.plate(), r.km(), r.liters(), r.litersPer100Km());
      if (money) {
        cells.addAll(cells(r.amountTl(), r.tlPerLiter(), r.tlPerKm()));
      }
      rows.add(cells);
    }
    List<Object> total = cells("Filo", report.km(), report.liters(), report.litersPer100Km());
    if (money) {
      total.addAll(cells(report.amountTl(), report.tlPerLiter(), report.tlPerKm()));
    }
    rows.add(total);
    return new Table("Yakıt tüketimi ve fiyat", report.from() + " - " + report.to(), headers, rows);
  }

  public static Table maintenancePlan(MaintenancePlanReportResponse report) {
    List<String> headers =
        new ArrayList<>(
            List.of(
                "Plaka",
                "Bakım tarihi",
                "Bakım km",
                "Planlanan km",
                "Planlanan tarih",
                "Yapılan km",
                "Yapılan tarih",
                "Km farkı",
                "Gün farkı",
                "Durum"));
    List<List<Object>> rows = new ArrayList<>();
    for (MaintenancePlanRowResponse r : report.rows()) {
      rows.add(
          cells(
              r.plate(),
              r.serviceDate(),
              r.serviceKm(),
              r.plannedKm(),
              r.plannedDate(),
              r.doneKm(),
              r.doneDate(),
              r.kmDelta(),
              r.dayDelta(),
              r.state()));
    }
    String subtitle =
        report.from()
            + " - "
            + report.to()
            + (report.compliancePercent() == null
                ? ""
                : " · uyum %" + report.compliancePercent().toPlainString());
    return new Table("Bakım planı uyumu", subtitle, headers, rows);
  }

  public static Table maintenanceCosts(MaintenanceCostsReportResponse report, boolean money) {
    List<String> headers =
        headers(
            money,
            List.of("Tarih", "Plaka", "Tür", "Servis", "Tedarikçi", "Açıklama", "Km", "Belge no"),
            List.of("Tutar (TL)", "KDV hariç (TL)"));
    List<List<Object>> rows = new ArrayList<>();
    for (MaintenanceCostRowResponse r : report.rows()) {
      List<Object> cells =
          cells(
              r.date(),
              r.plate(),
              r.kind(),
              r.serviceName(),
              r.supplier(),
              r.description(),
              r.odometerKm(),
              r.receiptNo());
      if (money) {
        cells.addAll(cells(r.grossTl(), r.netTl()));
      }
      rows.add(cells);
    }
    if (money) {
      rows.add(
          cells(
              "Toplam",
              null,
              null,
              null,
              null,
              null,
              null,
              null,
              report.grossTl(),
              report.netTl()));
    }
    return new Table("Bakım-onarım giderleri", report.from() + " - " + report.to(), headers, rows);
  }

  private static List<String> headers(boolean money, List<String> plain, List<String> moneyOnly) {
    List<String> headers = new ArrayList<>(plain);
    if (money) {
      headers.addAll(moneyOnly);
    }
    return headers;
  }

  private static List<Object> cells(Object... values) {
    List<Object> cells = new ArrayList<>(values.length);
    Arrays.stream(values)
        .forEach(
            v ->
                cells.add(
                    v instanceof Enum<?> e
                        ? e.name()
                        : v instanceof java.time.LocalDate d ? d.toString() : v));
    return cells;
  }
}
