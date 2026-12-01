package org.ece.blackrose.shipment.domain;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.Set;

public final class ShipmentTypes {

  private ShipmentTypes() {}

  public enum ShipmentStatus {
    QUOTED,
    PLANNED,
    LOADED,
    IN_TRANSIT,
    DELIVERED,
    INVOICED,
    CLOSED,
    CANCELLED
  }

  public enum EventType {
    STATUS,
    EXCEPTION,
    NOTE
  }

  public enum DocumentType {
    CMR,
    WAYBILL
  }

  public enum DocumentStatus {
    DRAFT,
    ISSUED
  }

  public enum InvoiceStatus {
    ISSUED,
    CANCELLED
  }

  public enum CostKind {
    FUEL,
    TOLL,
    PER_DIEM,
    SUBCONTRACTOR,
    BORDER_FEE,
    OTHER,
    /** Aracı komisyonu (P9-B3, 1.20). */
    COMMISSION,
    /** AdBlue (Paket 16b); şirketin sefer kârından düşer, depo hesabına girmez. */
    ADBLUE
  }

  /** Sefer giderinin cari durumu: OPEN yazılmadı, POSTED cariye yazıldı, REVERSED ters çevrildi. */
  public enum TripCostStatus {
    OPEN,
    POSTED,
    REVERSED
  }

  /** Etabın nakliye türü (ZTO "Sevk Nakliye" / "Gemi Nakliye"). */
  public enum TransportMode {
    ROAD,
    SEA,
    RAIL,
    AIR
  }

  /** Duruma göre sefer düzenleme düzeyi (DA-1 1.1); kural tablosu {@code ShipmentTransitions}. */
  public enum EditLevel {
    FULL,
    RESTRICTED,
    NOTES_ONLY
  }

  /**
   * Sonraki adımın nasıl yapıldığı: durum ucu, fatura kesme, kapanış ya da kısmi bedelle iptal
   * ({@code POST /shipments/{id}/cancel-with-costs}, P4-B1a).
   */
  public enum StepAction {
    STATUS,
    INVOICE,
    CLOSE,
    CANCEL_WITH_COSTS
  }

  /**
   * Navlun faturasının türü: seferin navlunu, müşteri iptal bedeli (P4-B1a, V52) ya da çok seferli
   * toplu fatura (P6-B1, V64; başlık sefere bağlı değildir, her sefer bir kalemdir).
   */
  public enum InvoiceKind {
    FREIGHT("Navlun Faturası", "Navlun bedeli"),
    CANCELLATION_FEE("İptal Bedeli Faturası", "İptal bedeli"),
    BULK("Toplu Navlun Faturası", "Navlun bedeli");

    private final String title;
    private final String lineName;

    InvoiceKind(String title, String lineName) {
      this.title = title;
      this.lineName = lineName;
    }

    /** Belge başlığı (PDF). */
    public String title() {
      return title;
    }

    /** Ana kalemin adı (PDF ve e-belge); yapılmamış taşıma "navlun" diye basılmaz. */
    public String lineName() {
      return lineName;
    }
  }

  /** Değişiklik günlüğü satırının ait olduğu kayıt. */
  public enum ChangeEntity {
    SHIPMENT,
    CARGO,
    LEG,
    STOP
  }

  /**
   * Seferin navlun dışı ek alacağı (P9-B2): bekleme (saat × ücret) ya da durakta müşteriye yazılan
   * masraf. Faturada ayrı kalemdir.
   */
  public enum ChargeKind {
    WAITING,
    STOP_CHARGE
  }

  /** Durak tipi (DA-1 1.17): yükleme (alım) ya da teslim. */
  public enum StopKind {
    PICKUP,
    DELIVERY
  }

  /**
   * Durak durumu. PENDING → ARRIVED → COMPLETED; bekleyen ya da varılan durak SKIPPED olabilir.
   * COMPLETED ve SKIPPED son durumdur; o durak düzenlenmez, silinmez, yeri değişmez.
   */
  public enum StopStatus {
    PENDING,
    ARRIVED,
    COMPLETED,
    SKIPPED;

    public boolean isFinal() {
      return this == COMPLETED || this == SKIPPED;
    }
  }

  /**
   * Sefer listesinin durum grubu çipleri (DA-1 1.14). Gruplar örtüşebilir: "teslim edilmedi"
   * planlanan ve yoldaki seferlerin birleşimidir (ZTO "Teslimat Bekliyor").
   */
  public enum StatusGroup {
    PLANNED(EnumSet.of(ShipmentStatus.QUOTED, ShipmentStatus.PLANNED)),
    IN_TRANSIT(EnumSet.of(ShipmentStatus.LOADED, ShipmentStatus.IN_TRANSIT)),
    NOT_DELIVERED(
        EnumSet.of(
            ShipmentStatus.QUOTED,
            ShipmentStatus.PLANNED,
            ShipmentStatus.LOADED,
            ShipmentStatus.IN_TRANSIT)),
    DELIVERED(EnumSet.of(ShipmentStatus.DELIVERED, ShipmentStatus.INVOICED, ShipmentStatus.CLOSED)),
    CANCELLED(EnumSet.of(ShipmentStatus.CANCELLED));

    private final Set<ShipmentStatus> statuses;

    StatusGroup(Set<ShipmentStatus> statuses) {
      this.statuses = statuses;
    }

    public Set<ShipmentStatus> statuses() {
      return EnumSet.copyOf(statuses);
    }
  }

  /** Seferin taşıma biçimi: hiçbir etabı taşerona verilmemiş (özmal) ya da en az biri taşeronda. */
  public enum Ownership {
    OWN,
    SUBCONTRACTED
  }

  /** Seferin kaynağı: tekliften dönüştürülmüş ya da elle açılmış. */
  public enum ShipmentSource {
    QUOTE,
    MANUAL
  }

  /** Sefer hareketinin türü (P6-B3, DA 1.19). */
  public enum MovementType {
    FREIGHT_INVOICE,
    BULK_INVOICE_LINE,
    TRIP_COST,
    SUBCONTRACT,
    EXPENSE,
    COLLECTION,
    PAYMENT,
    DRIVER_ADVANCE,
    COST_SHARE
  }

  /**
   * Teslim sorunu (P3 K6, DA 1.33): teslim kanıtından türetilir, saklanmaz. Eksik = eksik miktar
   * &gt; 0; hasarlı = hasar işareti. Teslim kanıtı yoksa ya da ikisi de yoksa {@code NONE}.
   */
  public enum DeliveryIssue {
    NONE,
    SHORT,
    DAMAGED,
    SHORT_AND_DAMAGED;

    public static DeliveryIssue of(BigDecimal missingQuantity, boolean damaged) {
      boolean shortage = missingQuantity != null && missingQuantity.signum() > 0;
      if (shortage) {
        return damaged ? SHORT_AND_DAMAGED : SHORT;
      }
      return damaged ? DAMAGED : NONE;
    }
  }

  /** Hareketin kâra etkisi: gelir, gider ya da yok (tahsilat, avans, pay bilgisi). */
  public enum MovementEffect {
    REVENUE,
    COST,
    NONE
  }
}
