package org.ece.blackrose.fleet.domain;

import java.util.Set;

public final class FleetTypes {

  private FleetTypes() {}

  public enum VehicleKind {
    TRACTOR,
    TRUCK,
    VAN,
    TRAILER
  }

  public enum Ownership {
    OWNED,
    LEASED,
    SUBCONTRACTED
  }

  public enum VehicleStatus {
    ACTIVE,
    MAINTENANCE,
    OUT_OF_SERVICE
  }

  /**
   * Araç operasyon durumu (P6-B10). Çoğu türetilir; yalnız EMPTY_RETURN ve AT_GARAGE elle yazılır.
   */
  public enum OperationStatus {
    LOADED_EN_ROUTE,
    UNLOADED_AVAILABLE,
    EMPTY_RETURN,
    AT_GARAGE,
    IN_MAINTENANCE,
    OUT_OF_SERVICE
  }

  /** Kasa tipi; araç uygunluk süzgecinde kullanılır (V44 {@code vehicle_body_type_ck}). */
  public enum BodyType {
    TARPAULIN,
    BOX,
    REFRIGERATED,
    FLATBED,
    LOWBED,
    TANKER,
    TIPPER,
    CONTAINER,
    OTHER
  }

  /** Km kaydının kaynağı (V43 {@code vehicle_odometer_reading_source_ck}). */
  public enum OdometerSource {
    MANUAL,
    LEG_START,
    LEG_END,
    EXPENSE,
    IMPORT,
    PROVIDER
  }

  public enum DriverStatus {
    ACTIVE,
    ON_LEAVE,
    LEFT
  }

  public enum SubjectType {
    VEHICLE,
    DRIVER
  }

  public enum DocumentType {
    INSPECTION,
    TRAFFIC_INSURANCE,
    KASKO,
    K_CERTIFICATE,
    U_ETT,
    EXHAUST,
    VEHICLE_ADR,
    LICENSE,
    SRC,
    PSYCHOTECHNIC,
    DRIVER_ADR,
    HEALTH,
    /** Araç ruhsatı (P4-B1b, karar 43); süresiz olabilir. */
    REGISTRATION,
    /** CMR sigortası (Paket 15 K3); dorsenin varsayılan zorunlu belgesi. */
    CMR_INSURANCE
  }

  /** Araca ait belge tipleri; diğerleri sürücüye aittir. */
  public static final Set<DocumentType> VEHICLE_DOCUMENTS =
      Set.of(
          DocumentType.INSPECTION,
          DocumentType.TRAFFIC_INSURANCE,
          DocumentType.KASKO,
          DocumentType.K_CERTIFICATE,
          DocumentType.U_ETT,
          DocumentType.EXHAUST,
          DocumentType.VEHICLE_ADR,
          DocumentType.REGISTRATION,
          DocumentType.CMR_INSURANCE);

  /** Bitiş tarihi boş bırakılabilen (süresiz) belge tipleri. */
  public static final Set<DocumentType> OPEN_ENDED_DOCUMENTS = Set.of(DocumentType.REGISTRATION);

  /** Belge tipinin konusu (araç ya da sürücü). */
  public static SubjectType subjectOf(DocumentType type) {
    return VEHICLE_DOCUMENTS.contains(type) ? SubjectType.VEHICLE : SubjectType.DRIVER;
  }

  /**
   * Zorunlu belge eksik ya da süresi dolmuşsa atama politikası (DA-1 1.7): {@code BLOCK} atanmaz
   * (422), {@code WARN} uyarıyla atanır. Durum, takvim ve meşguliyet her zaman engeller.
   */
  public enum DocumentPolicy {
    BLOCK,
    WARN
  }

  public enum ExpenseKind {
    MAINTENANCE,
    REPAIR,
    SPARE_PART,
    TIRE,
    FUEL,
    TOLL,
    FINE,
    WASH,
    PARKING,
    INSPECTION,
    CONSUMABLE,
    /** AdBlue (Paket 16b): litreli; depo, km ve L/100 km hesabına girmez. */
    ADBLUE,
    /** Demirbaş / ekipman alımı (yangın söndürücü, zincir, kriko vb.); araca zimmetlenebilir. */
    EQUIPMENT,
    OTHER
  }

  /**
   * Araç masrafını kim ödedi (P4b-B3): tedarikçi carisine borç, banka/kasadan ödeme ya da sürücü
   * kendi cebinden (sürücü carisine alacak, kasa hareketi yok). P7-B1: UTTS (taşıt tanıma) yalnız
   * yakıt tüketim kaydıdır; cari ve kasa hareketi yazılmaz.
   */
  public enum ExpensePayer {
    SUPPLIER,
    FUND,
    DRIVER,
    UTTS
  }

  public enum Availability {
    AVAILABLE,
    WARNING,
    BLOCKED
  }

  public enum ReminderType {
    DOCUMENT,
    MAINTENANCE_DATE,
    MAINTENANCE_KM
  }
}
