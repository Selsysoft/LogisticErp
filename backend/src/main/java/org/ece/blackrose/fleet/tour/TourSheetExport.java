package org.ece.blackrose.fleet.tour;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.ece.blackrose.fleet.tour.TourSheetDtos.TourSheetFixedShare;
import org.ece.blackrose.fleet.tour.TourSheetDtos.TourSheetFuelLine;
import org.ece.blackrose.fleet.tour.TourSheetDtos.TourSheetIncome;
import org.ece.blackrose.fleet.tour.TourSheetDtos.TourSheetOutput;
import org.ece.blackrose.fleet.tour.TourSheetDtos.TourSheetPayableLine;
import org.ece.blackrose.fleet.tour.TourSheetDtos.TourSheetResponse;
import org.ece.blackrose.fleet.tour.TourSheetDtos.TourSheetWarning;
import org.ece.blackrose.reporting.service.TableExporter.Table;

/**
 * Tur hesabının dosya tablosu, müşteri tablosunun düzeninde: GİRDİLER, ÇIKTILAR, MAZOT KARTI, MAZOT
 * HESABI, SABİT PAYLAR, ŞOFÖR (hak ediş/kesinti), HESAP ÖZETİ, uyarılar. Metin hücrelerinin formül
 * kaçışı {@code TableExporter}'dadır (SpreadsheetSafe); logolu başlık {@code ExportBranding}.
 */
final class TourSheetExport {

  private TourSheetExport() {}

  static Table table(TourSheetResponse s) {
    String cur = s.displayCurrency();
    List<String> headers =
        List.of("Bölüm", "Kalem", "Tarih", "Litre", "Tutar", "Para birimi", "Tutar (" + cur + ")");
    List<List<Object>> rows = new ArrayList<>();

    for (TourSheetIncome i : s.inputs()) {
      rows.add(
          row(
              "GİRDİLER",
              i.number()
                  + " · "
                  + i.route()
                  + (i.customerName() == null ? "" : " · " + i.customerName()),
              i.date(),
              null,
              i.originalAmount(),
              i.originalCurrency(),
              i.amount()));
    }
    rows.add(row("GİRDİLER", "Toplam", null, null, null, null, s.inputsTotal()));

    for (TourSheetOutput o : s.outputs()) {
      String text = o.description();
      if (o.customerShare() != null && o.customerShare().signum() != 0) {
        text += " · müşteri payı " + o.customerShare().toPlainString();
      }
      if (o.driverShare() != null && o.driverShare().signum() != 0) {
        text += " · şoför payı " + o.driverShare().toPlainString();
      }
      if (o.paidByCompany()) {
        text += " · şirket ödedi";
      }
      rows.add(
          row(
              "ÇIKTILAR",
              text,
              o.date(),
              null,
              o.originalAmount(),
              o.originalCurrency(),
              o.amount()));
    }
    rows.add(row("ÇIKTILAR", "Toplam", null, null, null, null, s.outputsTotal()));
    rows.add(
        row(
            "ÇIKTILAR",
            "Müşteri/şoför payı (kârdan düşmez)",
            null,
            null,
            null,
            null,
            s.outputsRecovered()));

    for (TourSheetFuelLine f : s.fuelCard()) {
      String text =
          f.kind()
              + (f.station() == null ? "" : " · " + f.station())
              + (f.abroad() ? " · yurt dışı" : "");
      rows.add(
          row(
              "MAZOT KARTI",
              text,
              f.date(),
              f.liters(),
              f.originalAmount(),
              f.originalCurrency(),
              f.amount()));
    }
    rows.add(
        row(
            "MAZOT KARTI",
            "Toplam (litre yalnız yakıt)",
            null,
            s.fuelCardLiters(),
            null,
            null,
            s.fuelCardTotal()));

    var tank = s.tank();
    var fuel = s.fuelCheck();
    rows.add(row("MAZOT HESABI", "Gidiş depo", null, tank.startLiters(), null, null, null));
    rows.add(row("MAZOT HESABI", "Dönüş depo", null, tank.endLiters(), null, null, null));
    rows.add(
        row(
            "MAZOT HESABI",
            "Depo fiyatı (" + nz(tank.priceSource()) + ")",
            null,
            null,
            tank.price(),
            cur,
            null));
    rows.add(row("MAZOT HESABI", "Depo farkı tutarı", null, null, null, null, tank.adjustment()));
    rows.add(row("MAZOT HESABI", "Alınan", null, fuel.purchased(), null, null, null));
    rows.add(row("MAZOT HESABI", "Tüketilen", null, fuel.consumed(), null, null, null));
    rows.add(row("MAZOT HESABI", "Seyir tüketimi", null, fuel.telemetryLiters(), null, null, null));
    rows.add(row("MAZOT HESABI", "Frigo", null, fuel.reeferLiters(), null, null, null));
    rows.add(row("MAZOT HESABI", "Webasto", null, fuel.heaterLiters(), null, null, null));
    rows.add(
        row("MAZOT HESABI", "Tolerans (bilgi)", null, fuel.toleranceLiters(), null, null, null));
    rows.add(row("MAZOT HESABI", "Beklenen", null, fuel.expected(), null, null, null));
    rows.add(
        row(
            "MAZOT HESABI",
            fuel.manual() ? "Yakıt açığı (öneri)" : "Yakıt açığı",
            null,
            fuel.shortageLiters(),
            fuel.shortagePrice(),
            cur,
            fuel.suggestedAmount()));
    if (fuel.manual()) {
      rows.add(
          row(
              "MAZOT HESABI",
              "Yakıt açığı (elle)",
              null,
              fuel.manualLiters(),
              fuel.manualPrice(),
              fuel.manualPriceCurrency(),
              fuel.shortageAmount()));
    }
    rows.add(row("MAZOT HESABI", "100 km'de litre", null, fuel.litersPer100Km(), null, null, null));

    for (TourSheetFixedShare f : s.fixedShares()) {
      rows.add(
          row(
              "SABİT PAYLAR",
              f.label()
                  + " ("
                  + f.period()
                  + (f.days() == null ? "" : " · " + f.days() + " gün")
                  + ")",
              null,
              null,
              f.originalAmount(),
              f.originalCurrency(),
              f.amount()));
    }
    rows.add(row("SABİT PAYLAR", "Toplam", null, null, null, null, s.fixedTotal()));

    for (TourSheetPayableLine p : s.payable()) {
      boolean minus = TourSheetService.DEDUCTION.equals(p.direction());
      rows.add(
          row(
              minus ? "ŞOFÖR · KESİNTİ" : "ŞOFÖR · HAK EDİŞ",
              p.description() + (p.proposed() ? " (öneri)" : ""),
              p.date(),
              null,
              p.originalAmount(),
              p.originalCurrency(),
              p.amount() == null ? null : minus ? p.amount().negate() : p.amount()));
    }
    rows.add(row("ŞOFÖR", "Ödenecek", null, null, null, null, s.payableTotal()));

    rows.add(row("HESAP ÖZETİ", "Girdiler", null, null, null, null, s.inputsTotal()));
    rows.add(
        row(
            "HESAP ÖZETİ",
            "Çıktılar (paylar düşülmüş)",
            null,
            null,
            null,
            null,
            minus(s.outputsTotal(), s.outputsRecovered())));
    rows.add(row("HESAP ÖZETİ", "Mazot kartı", null, null, null, null, s.fuelCardTotal()));
    rows.add(row("HESAP ÖZETİ", "Sabit paylar", null, null, null, null, s.fixedTotal()));
    rows.add(row("HESAP ÖZETİ", "Depo farkı", null, null, null, null, tank.adjustment()));
    rows.add(row("HESAP ÖZETİ", "NET KÂR", null, null, null, null, s.net()));

    for (TourSheetWarning w : s.warnings()) {
      rows.add(row("UYARI", w.message(), null, null, null, null, null));
    }
    String subtitle =
        s.tourNo()
            + " · "
            + nz(s.tractorPlate())
            + (s.trailerPlate() == null ? "" : " / " + s.trailerPlate())
            + (s.driverName() == null ? "" : " · " + s.driverName())
            + " · "
            + s.startDate()
            + " – "
            + s.endDate();
    return new Table("Sefer Hesabı", subtitle, headers, rows);
  }

  private static List<Object> row(
      String section,
      String item,
      LocalDate date,
      BigDecimal liters,
      BigDecimal original,
      String currency,
      BigDecimal amount) {
    return Arrays.asList(
        section, item, date == null ? null : date.toString(), liters, original, currency, amount);
  }

  private static BigDecimal minus(BigDecimal a, BigDecimal b) {
    if (a == null) {
      return null;
    }
    return b == null ? a : a.subtract(b);
  }

  private static String nz(String value) {
    return value == null ? "—" : value;
  }
}
