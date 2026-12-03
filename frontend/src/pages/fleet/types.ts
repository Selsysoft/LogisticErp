import type { MissingItem } from "../../components/completeness/MissingStatusIcon";
import type { AlertSeverity } from "./alerts/alertTypes";
import { Money } from "../finance/types";

export interface Vehicle {
  id: string;
  /** P6-B2: kayıt izi. */
  createdByName?: string | null;
  createdAt?: string | null;
  updatedByName?: string | null;
  updatedAt?: string | null;
  /** P5-B5: etkin kurallara göre eksikler (yalnız liste satırında dolu). */
  missing?: MissingItem[];
  plate: string;
  kind: string;
  brand: string | null;
  model: string | null;
  modelYear: number | null;
  capacityTon: number | null;
  capacityM3: number | null;
  capacityPallet: number | null;
  fuelType: string | null;
  ownership: string;
  status: string;
  branchId: string | null;
  odometerKm: number | null;
  /** P7-B1: depo kapasitesi (litre); yakıt girişinde kapasite aşımı uyarısı için. */
  tankCapacityLiters?: number | null;
  /** P10-B6: elle fiziki durum değerlendirmesi (1–5) ve tarihi. */
  conditionRating?: number | null;
  conditionRatedOn?: string | null;
  /** DA-2 2.3: takip cihazı (sağlayıcı yalnız etkin olanlardan seçilir). */
  trackingProviderId: string | null;
  trackingDeviceSerial: string | null;
  /** DA-2 2.4: şasi/motor/ruhsat. */
  chassisNo: string | null;
  engineNo: string | null;
  registrationSerial: string | null;
  registrationDate: string | null;
  /** DA-2 2.5: kasa tipi ve frigorifik. */
  bodyType: string | null;
  refrigerated: boolean;
  description: string | null;
  /** DA-2 2.8: yalnız taşeron (SUBCONTRACTED) araçta nakliye firması carisi ve piyasa şoförü. */
  carrierAccountId: string | null;
  marketDriverName: string | null;
  marketDriverPhone: string | null;
  /** Paket 15 K3: ruhsatın kayıtlı olduğu şirket ve L2 yetki belgesi sahibi şirket (yalnız detay). */
  registeredCompanyId?: string | null;
  authorityCompanyId?: string | null;
  /** Serbest "seyir" bilgisi. */
  seyirInfo?: string | null;
  /** Dorseye takılı soğutucu ünite (dorseler arasında yer değiştirmez). */
  coolingUnitBrand?: string | null;
  coolingUnitModel?: string | null;
  coolingUnitYear?: number | null;
  coolingUnitSerial?: string | null;
  /** P6-B10: operasyon durumu. */
  operation?: VehicleOperation | null;
  /** Liste satırında güncel çekici–dorse ve sürücü eşlemesi (Takımlar görünümü). */
  pairing?: VehiclePairing | null;
}

/** Sunucu `VehiclePairing`: çekicide dorse, dorsede çekici, araçta sabit sürücü. */
export interface VehiclePairing {
  trailerId: string | null;
  trailerPlate: string | null;
  tractorId: string | null;
  tractorPlate: string | null;
  driverId: string | null;
  driverName: string | null;
}

/** DA-2 2.3: etkin takip sağlayıcısı (bağlantı ayarları DA-5). */
export interface TrackingProvider {
  id: string;
  name: string;
}

/**
 * DA-2 2.1: araç–sürücü eşlemesi; `validTo` boş = güncel. Kullanıcının iş yeri kapsamı dışındaki
 * araç/sürücünün kimliği ve adı boş gelir.
 */
export interface DriverAssignment {
  id: string;
  vehicleId: string | null;
  vehiclePlate: string | null;
  driverId: string | null;
  driverName: string | null;
  validFrom: string;
  validTo: string | null;
  note: string | null;
}

/** DA-2 2.1: çekici–dorse eşlemesi; `validTo` boş = güncel. */
export interface TrailerAssignment {
  id: string;
  tractorId: string | null;
  tractorPlate: string | null;
  trailerId: string | null;
  trailerPlate: string | null;
  validFrom: string;
  validTo: string | null;
  note: string | null;
}

/** DA-2 2.2: km kaydı. */
export interface OdometerReading {
  id: string;
  vehicleId: string;
  readingDate: string;
  odometerKm: number;
  source: string;
  shipmentLegId: string | null;
  note: string | null;
}

/** Araç liste satırı (`VehicleListResponse`): Paket 15 uyarı özeti. */
export type VehicleListRow = Vehicle & {
  /** En kötü uyarı seviyesi (yoksa null) ve uyarı adedi. */
  worstSeverity?: AlertSeverity | null;
  alertCount?: number;
};

export interface Driver {
  id: string;
  /** P6-B2: kayıt izi. */
  createdByName?: string | null;
  createdAt?: string | null;
  updatedByName?: string | null;
  updatedAt?: string | null;
  /** P5-B5: etkin kurallara göre eksikler. */
  missing?: MissingItem[];
  worstSeverity?: AlertSeverity | null;
  alertCount?: number;
  code: string;
  fullName: string;
  phone: string | null;
  licenseClass: string | null;
  status: string;
  accountId: string;
  branchId: string | null;
  /** DA-2 2.4/2.10: işe giriş, uyruk (ISO-2), maskeli T.C. no, adres var mı. */
  hireDate: string | null;
  nationality: string | null;
  nationalIdMasked: string | null;
  hasAddress: boolean;
  /** DA-2 2.9: zorunlu ve etkin tiplerden bugün geçerli belgesi olmayanların kodları. */
  missingDocumentTypes: string[];
  /**
   * P4b-B2a/B2b liste verisi: bugünkü durum (ayrılmış sürücüde null), güncel araç, bekleyen avans
   * talebi / masraf onayı / izin talebi sayıları ve istenen ayın sürüş günü.
   */
  activity?: DriverActivity | null;
  currentVehicleId?: string | null;
  currentVehiclePlate?: string | null;
  pendingAdvanceRequests?: number;
  pendingExpenseApprovals?: number;
  pendingLeaveRequests?: number;
  drivingDays?: number;
  /** P7-B2: son 12 ay, yalnız seferlere düşen yakıt payından L/100 km. */
  fuelLitersPer100Km?: number | null;
  /** P10-B6: son hesaplanan performans puanı (0–100); hesaplanmamış ya da verisizse boş. */
  score?: number | null;
}

export type DriverActivity = "ON_TRIP" | "AVAILABLE" | "ON_LEAVE";

/**
 * `POST /fleet/drivers/{id}/payments` türleri (K-3 basit ödeme). Maaş (SALARY_*) P8'den beri
 * yalnız Maaş hesapla ekranından ödenir; bu uç maaş türünde 409 döner.
 */
export const DRIVER_PAYMENT_KINDS = ["BONUS", "PER_DIEM"] as const;

/** Ofis kayıt kanalları (karar 9): sürücü telefonla arar ya da ofise gelir. */
export const OFFICE_CHANNELS = ["PHONE", "OFFICE"] as const;

export interface ComplianceDocument {
  id: string;
  docType: string;
  number: string | null;
  issuedOn: string | null;
  /** P4-B1b: süresiz ruhsatta null. */
  expiresOn: string | null;
}

export interface ResourceBlock {
  id: string;
  startDate: string;
  endDate: string;
  reason: string | null;
}

export interface VehicleExpense {
  id: string;
  vehicleId: string;
  kind: string;
  expenseDate: string;
  odometerKm: number | null;
  description: string | null;
  money: Money;
  tlAmount: number;
  liters: number | null;
  station: string | null;
  tirePosition: string | null;
  nextDueDate: string | null;
  nextDueKm: number | null;
}

export interface Reminder {
  type: "DOCUMENT" | "MAINTENANCE_DATE" | "MAINTENANCE_KM";
  subjectType: "VEHICLE" | "DRIVER";
  subjectId: string;
  subjectName: string;
  docType: string | null;
  dueDate: string | null;
  dueKm: number | null;
  currentKm: number | null;
  overdue: boolean;
}

export interface AvailabilityRow {
  subjectType: "VEHICLE" | "DRIVER";
  subjectId: string;
  name: string;
  availability: "AVAILABLE" | "WARNING" | "BLOCKED";
  issues: string[];
}

export interface FuelConsumption {
  averageLitersPer100Km: number | null;
  rows: {
    expenseId: string;
    date: string;
    odometerKm: string;
    liters: string;
    distanceKm: string | null;
    litersPer100Km: string | null;
    anomaly: boolean;
  }[];
}

export interface VehicleCost {
  vehicleId: string;
  plate: string;
  maintenanceTl: number;
  repairTl: number;
  tireTl: number;
  fuelTl: number;
  /** 12.8 (OK-12.8-12): araca bağlanan genel masrafların (VEHICLE bağlamı) KDV hariç TL toplamı. */
  generalExpenseTl: number;
  totalTl: number;
  liters: number;
  distanceKm: number;
  litersPer100Km: number | null;
  costPerKmTl: number | null;
}

export interface FleetOptions {
  suppliers: { id: string; label: string }[];
  /** Fonun şirketi (12.1 §3.13): seçenekler iş yerinin şirketine göre süzülür. */
  funds: { id: string; label: string; kind: string; currency: string; companyId: string | null }[];
}

export type DocumentPolicy = "BLOCK" | "WARN";

export interface FleetSettings {
  /** Eski alan: documentPolicy === "BLOCK". */
  blockOnExpired: boolean;
  /** DA-1 1.7: zorunlu belge eksik/süresi dolmuşsa atama engellenir ya da uyarı verilir. */
  documentPolicy: DocumentPolicy;
  requiredVehicleDocuments: string[];
  requiredDriverDocuments: string[];
  /** Açıksa etkin ve zorunlu personel belge tipleri de sürücü atamasında aranır. */
  personnelDocumentsRequired: boolean;
  reminderDays: number;
  reminderEmail: boolean;
  /** Paket 15 K3: dorsenin zorunlu belge kümesi (diğer araçlar `requiredVehicleDocuments`). */
  requiredTrailerDocuments: string[];
  /** Kritik eşik (gün): bitişe bu kadar ya da daha az gün kalan belge kırmızıdır. */
  criticalDays: number;
  /** Paket 16b: km oranlı yakıt payı sefer kârına girer. */
  fuelAllocationToTrips: boolean;
  /** K12b: sabit giderin tura dağıtımı. */
  fixedCostAllocation: "TOUR_MONTHLY" | "DAILY_PRORATA";
  /** K12b: önceki turla arası bundan kısaysa dinlenme günleri tura eklenir (yalnız günlük oranda). */
  restGapDays: number;
}

/** P6-B10: aracın operasyon durumu (müsait/yolda/boş dönüşte/garajda…); `VehicleOperationResponse`. */
export interface VehicleOperation {
  status:
    | "LOADED_EN_ROUTE"
    | "UNLOADED_AVAILABLE"
    | "EMPTY_RETURN"
    | "AT_GARAGE"
    | "IN_MAINTENANCE"
    | "OUT_OF_SERVICE";
  location?: string | null;
  note?: string | null;
  since?: string | null;
  expectedAt?: string | null;
  expectedPlace?: string | null;
}

/** P9-B1: kart alan günlüğü satırı; `valueHidden` ise değerler boştur (kişisel ya da mali alan). */
export interface EntityChangeLog {
  id: string;
  field: string;
  oldValue: string | null;
  newValue: string | null;
  valueHidden: boolean;
  createdBy: string | null;
  createdAt: string;
}

/** P10-B6 performans puanının konusu. */
export type ScoreSubject = "DRIVER" | "VEHICLE";

/** Sunucu `ScoreComponentResponse`: bileşen dökümü satırı; veri yoksa alt puan boş. */
export interface ScoreComponent {
  component: string;
  label: string;
  rawValue: string;
  subScore: number | null;
  weight: number;
  effectiveWeight: number;
  noData: boolean;
}

/** Sunucu `PerformanceScoreResponse`: güncel veriyle hesaplanan puan ve dökümü (son 6 ay). */
export interface PerformanceScore {
  subjectType: ScoreSubject;
  subjectId: string;
  name: string;
  score: number | null;
  periodFrom: string;
  periodTo: string;
  components: ScoreComponent[];
}

/** Sunucu `ScoreWeightResponse`: firma ayarındaki bileşen ağırlığı. */
export interface ScoreWeight {
  component: string;
  subjectType: ScoreSubject;
  label: string;
  weight: number;
}

/** Sunucu `ScoreThresholdsResponse`: firma ayarındaki performans puanı eşikleri (D-27). */
export interface ScoreThresholds {
  tripTarget: number;
  longHaulKm: number;
  documentPenalty: number;
  incidentPenalty: number;
  ageZeroYears: number;
  fuelZeroPercent: number;
  repairZeroTlPerKm: number;
}

/** Sunucu `ScoreRecalculationResponse`. */
export interface ScoreRecalculation {
  drivers: number;
  vehicles: number;
}
