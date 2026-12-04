/**
 * "Sefer Hesabı" tur kartı tipleri (P3 Paket 17 K12; 14 §5.8). Ad kuralı: şema adından "Response"
 * atılmış hâli (contract.test). Tutarlar turun görüntü para biriminde sayıdır; FINANCIAL_VIEW
 * olmayana sunucu tutarları boş (null) gönderir, litreler görünür kalır.
 */

import type { ShipmentStatus } from "../../operations/types";

export const TOUR_STATUSES = ["DRAFT", "CLOSED"] as const;
export type TourStatus = (typeof TOUR_STATUSES)[number];

export const ENTITLEMENT_KINDS = ["TRIP_FEE", "MEAL", "CARNET", "T1", "OTHER"] as const;
export type EntitlementKind = (typeof ENTITLEMENT_KINDS)[number];

export const FIXED_COST_SCOPES = ["VEHICLE", "DRIVER", "TENANT"] as const;
export const FIXED_COST_KINDS = [
  "INSURANCE_KASKO",
  "DRIVER_INSURANCE",
  "MAINTENANCE_SHARE",
  "TOLL_TAX_INSPECTION",
  "DEPRECIATION",
  "DRIVER_WAGE",
  "OTHER",
] as const;
export const FIXED_COST_PERIODS = ["YEAR", "MONTH", "TOUR"] as const;
export const FIXED_COST_ALLOCATIONS = ["TOUR_MONTHLY", "DAILY_PRORATA"] as const;
export type FixedCostAllocation = (typeof FIXED_COST_ALLOCATIONS)[number];

/** Şema `VehicleTourResponse`. */
export interface VehicleTour {
  id: string;
  tourNo: string;
  companyId: string | null;
  branchId: string;
  tractorId: string;
  tractorPlate: string | null;
  trailerId: string | null;
  trailerPlate: string | null;
  driverId: string | null;
  driverName: string | null;
  startDate: string;
  endDate: string;
  displayCurrency: string;
  startTankLiters: number | null;
  endTankLiters: number | null;
  tankPrice: number | null;
  tankPriceCurrency: string | null;
  telemetryLiters: number | null;
  telemetryKm: number | null;
  reeferHours: number | null;
  reeferDays: number | null;
  reeferLitersPerUnit: number | null;
  heaterLiters: number | null;
  shortageToleranceLiters: number | null;
  /** K12b: yakıt açığının elle değerleri (fiyat mali alan). */
  shortageLitersManual: number | null;
  shortagePriceManual: number | null;
  shortagePriceCurrency: string | null;
  note: string | null;
  status: TourStatus;
  shipmentCount: number;
  fuelDeductionId: string | null;
  /** K12b: net kâr (görüntü para biriminde); kapalı turda kapanış anlık görüntüsü; mali izin yoksa boş. */
  net: number | null;
  closedAt: string | null;
  closedBy: string | null;
  createdAt: string | null;
  createdBy: string | null;
  updatedAt: string | null;
  updatedBy: string | null;
}

/** Şema `VehicleTourShipmentResponse` (tura bağlı ya da aday sefer). */
export interface VehicleTourShipment {
  shipmentId: string;
  number: string;
  customerId: string | null;
  customerName: string | null;
  origin: string | null;
  destination: string | null;
  pickupDate: string | null;
  status: string;
  tourId: string | null;
  tourNo: string | null;
}

/** Şema `VehicleTourEntitlementResponse`. */
export interface VehicleTourEntitlement {
  id: string;
  kind: EntitlementKind;
  /** Türün sunucudaki ekran adı (T1 → "Sınır geçiş ücreti (T1)"). */
  label: string | null;
  amount: number | null;
  currency: string | null;
  date: string | null;
  note: string | null;
  paidByCompany: boolean;
}

/** Şema `VehicleTourFuelChargeResponse`. */
export interface VehicleTourFuelCharge {
  tourId: string;
  deductionId: string | null;
  amount: number | null;
  currency: string | null;
  date: string | null;
  status: string | null;
}

/** Şema `TourSheetIncome`. */
export interface TourSheetIncome {
  shipmentId: string;
  number: string;
  route: string | null;
  customerName: string | null;
  date: string | null;
  originalAmount: number | null;
  originalCurrency: string | null;
  invoiced: boolean;
  amount: number | null;
}

/** Şema `TourSheetOutput`; `source` DRIVER_EXPENSE, PER_DIEM ya da ENTITLEMENT. */
export interface TourSheetOutput {
  source: string;
  sourceId: string | null;
  kind: string | null;
  description: string | null;
  date: string | null;
  originalAmount: number | null;
  originalCurrency: string | null;
  amount: number | null;
  customerShare: number | null;
  driverShare: number | null;
  paidByCompany: boolean;
}

/** Şema `TourSheetFuelLine`; `kind` FUEL, ADBLUE ya da SHIP. */
export interface TourSheetFuelLine {
  sourceId: string | null;
  kind: string;
  date: string | null;
  station: string | null;
  abroad: boolean;
  liters: number | null;
  originalAmount: number | null;
  originalCurrency: string | null;
  amount: number | null;
  unitPrice: number | null;
  paidByDriver: boolean;
}

/** Şema `TourSheetTank`; `priceSource` MANUAL, WEIGHTED_ABROAD, LAST_ABROAD ya da null. */
export interface TourSheetTank {
  startLiters: number | null;
  endLiters: number | null;
  price: number | null;
  priceSource: string | null;
  adjustment: number | null;
}

/** Şema `TourSheetFuelCheck`. */
export interface TourSheetFuelCheck {
  purchased: number | null;
  consumed: number | null;
  telemetryLiters: number | null;
  reeferLiters: number | null;
  heaterLiters: number | null;
  expected: number | null;
  toleranceLiters: number | null;
  shortageLiters: number | null;
  shortagePrice: number | null;
  shortageAmount: number | null;
  litersPer100Km: number | null;
  chargedDeductionId: string | null;
  chargedAmount: number | null;
  /** Sistemin hesapladığı açık tutarı (öneri); `shortageLiters`/`shortagePrice` da öneridir. */
  suggestedAmount: number | null;
  /** Elle açık değeri varsa `shortageAmount` elle litre × elle fiyattır. */
  manual: boolean;
  manualLiters: number | null;
  manualPrice: number | null;
  manualPriceCurrency: string | null;
  /** Elle fiyatın görüntü para birimindeki karşılığı. */
  manualPriceDisplay: number | null;
}

/** Şema `TourSheetFixedShare`; `definitionId` boşsa varsayılan amortisman. */
export interface TourSheetFixedShare {
  definitionId: string | null;
  kind: string;
  label: string | null;
  period: string | null;
  originalAmount: number | null;
  originalCurrency: string | null;
  amount: number | null;
  /** DAILY_PRORATA'da tanımın pay aldığı gün; aylık payda boş. */
  days: number | null;
}

/** Şema `TourSheetPayableLine`; `direction` ENTITLEMENT (+) ya da DEDUCTION (−). */
export interface TourSheetPayableLine {
  direction: string;
  kind: string;
  sourceId: string | null;
  description: string | null;
  date: string | null;
  originalAmount: number | null;
  originalCurrency: string | null;
  amount: number | null;
  proposed: boolean;
}

/** Şema `TourSheetWarning`. */
export interface TourSheetWarning {
  code: string;
  message: string;
}

/** Şema `TourSheetResponse`. */
export interface TourSheet {
  tourId: string;
  tourNo: string;
  status: TourStatus;
  displayCurrency: string;
  startDate: string;
  endDate: string;
  tractorPlate: string | null;
  trailerPlate: string | null;
  driverName: string | null;
  inputs: TourSheetIncome[];
  inputsTotal: number | null;
  outputs: TourSheetOutput[];
  outputsTotal: number | null;
  outputsRecovered: number | null;
  fuelCard: TourSheetFuelLine[];
  fuelCardLiters: number | null;
  fuelCardTotal: number | null;
  tank: TourSheetTank;
  fuelCheck: TourSheetFuelCheck;
  fixedShares: TourSheetFixedShare[];
  fixedTotal: number | null;
  payable: TourSheetPayableLine[];
  payableTotal: number | null;
  net: number | null;
  warnings: TourSheetWarning[];
  /** Sabit pay yöntemi (TOUR_MONTHLY, DAILY_PRORATA); anlık görüntüden okunduysa boş. */
  fixedAllocation: FixedCostAllocation | null;
  /** DAILY_PRORATA'da dinlenme günleri dahil tur günü. */
  allocationDays: number | null;
  /** Kapalı turun sabit payları kapanış anlık görüntüsünden. */
  fixedFromSnapshot: boolean;
}

/** Şema `FixedCostResponse`. */
export interface FixedCost {
  id: string;
  companyId: string | null;
  scope: (typeof FIXED_COST_SCOPES)[number];
  vehicleId: string | null;
  vehiclePlate: string | null;
  driverId: string | null;
  driverName: string | null;
  kind: (typeof FIXED_COST_KINDS)[number];
  label: string;
  amount: number | null;
  currency: string | null;
  period: (typeof FIXED_COST_PERIODS)[number];
  validFrom: string;
  validTo: string | null;
  updatedAt: string | null;
  updatedBy: string | null;
  /** DA-20b P1: POLICY ise aracın poliçe kaydından gelir, burada düzenlenmez. */
  source?: "MANUAL" | "POLICY";
  vehiclePolicyId?: string | null;
}

/** Şema `VehiclePurchaseResponse`. */
export interface VehiclePurchase {
  vehicleId: string;
  price: number | null;
  currency: string | null;
  purchaseDate: string | null;
  monthlyDepreciation: number | null;
}

/** Şema `FixedCostReconciliationRow` (araç-ay sabit gider mutabakatı satırı, K12b). */
export interface FixedCostReconciliationRow {
  vehicleId: string;
  plate: string | null;
  companyId: string | null;
  tourCount: number;
  tourDays: number;
  idleDays: number;
  utilizationPct: number | null;
  fixedCost: number | null;
  allocated: number | null;
  /** DA-22: ay kalanından tursuz seferlere dağıtılan (sefer kârındaki sabit payla aynı). */
  shipmentAllocated: number | null;
  idleShipments: number;
  difference: number | null;
}

/** Şema `FixedCostReconciliationResponse`: F ayın sabit gideri, Y turlara yazılan, fark F − Y. */
export interface FixedCostReconciliation {
  month: string;
  currency: string;
  monthDays: number;
  allocation: FixedCostAllocation | null;
  rows: FixedCostReconciliationRow[];
  fixedTotal: number | null;
  allocatedTotal: number | null;
  shipmentAllocatedTotal: number | null;
  differenceTotal: number | null;
  warnings: string[];
}

/** Şema `TourShipmentDraft` (DA-22): "Yeni tur" sefer seçimi; alanlar turu önceden doldurur. */
export interface TourShipmentDraft {
  shipmentId: string;
  number: string;
  origin: string | null;
  destination: string | null;
  customerName: string | null;
  status: ShipmentStatus;
  branchId: string | null;
  tractorId: string | null;
  tractorPlate: string | null;
  trailerId: string | null;
  trailerPlate: string | null;
  driverId: string | null;
  driverName: string | null;
  startDate: string | null;
  endDate: string | null;
}
