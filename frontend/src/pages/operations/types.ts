import type { MissingItem } from "../../components/completeness/MissingStatusIcon";
import { Money } from "../finance/types";
import { PriceBreakdown } from "../crm/types";
import { AvailabilityRow } from "../fleet/types";
import type { RiskLimitSummary } from "../finance/riskLimitApi";

export type ShipmentStatus =
  | "QUOTED"
  | "PLANNED"
  | "LOADED"
  | "IN_TRANSIT"
  | "DELIVERED"
  | "INVOICED"
  | "CLOSED"
  | "CANCELLED";

export interface Cargo {
  id: string;
  description: string;
  quantity: number | null;
  packaging: string | null;
  weightKg: number | null;
  volumeM3: number | null;
  adrClass: string | null;
  unNumber: string | null;
  /** DA-1 1.3/1.16: kantar tartımı; `weightKg` nettir (brüt ve dara verilirse net = brüt − dara). */
  grossWeightKg: number | null;
  tareWeightKg: number | null;
  receiptNo: string | null;
  weighbridgeNo: string | null;
}

export interface Leg {
  id: string;
  sequenceNo: number;
  origin: string;
  destination: string;
  plannedStart: string;
  plannedEnd: string;
  vehicleId: string | null;
  vehiclePlate: string | null;
  trailerId: string | null;
  trailerPlate: string | null;
  driverId: string | null;
  driverName: string | null;
  carrierAccountId: string | null;
  carrierName: string | null;
  /** 12.7: nakliye türü (ZTO "Sevk Nakliye" / "Gemi Nakliye"); varsayılan ROAD. */
  transportMode: TransportMode;
  /** DA-2 2.12: taşeron etabında plaka, dorse, şoför adı ve telefonu (serbest metin). */
  carrierPlate: string | null;
  carrierTrailerPlate: string | null;
  carrierDriverName: string | null;
  carrierDriverPhone: string | null;
  /** D-10: etap başı/sonu araç sayacı ve fiili km. */
  startOdometer: number | null;
  endOdometer: number | null;
  actualKm: number | null;
  /** P6-B4 (1.38): taşıma ayrıntıları (konteyner, konşimento, takip, kantar, ikinci nakliyeci). */
  containerNo?: string | null;
  containerType?: string | null;
  vesselDepartureDate?: string | null;
  billOfLadingType?: string | null;
  insuranceType?: string | null;
  deliveryNo?: string | null;
  batchNo?: string | null;
  palletCount?: number | null;
  boxCount?: number | null;
  emptyWeightKg?: number | null;
  emptyWeighedAt?: string | null;
  fullWeightKg?: number | null;
  fullWeighedAt?: string | null;
  grossKg?: number | null;
  netKg?: number | null;
  trackingCompany?: string | null;
  trackingNo?: string | null;
  trackingUrl?: string | null;
  secondCarrierName?: string | null;
  /** Mali veri: `FINANCIAL_VIEW` yoksa boş. */
  secondCarrierAmount?: Money | null;
}

/** DA-1 1.2: sıradaki durum adımı (`ShipmentTransitions` kural tablosundan). */
export interface NextStep {
  target: ShipmentStatus;
  /** P4-B1a: `CANCEL_WITH_COSTS` kısmi bedelle iptal (giderleri onayla/reddet, iptal bedeli). */
  action: "STATUS" | "INVOICE" | "CLOSE" | "CANCEL_WITH_COSTS";
  primary: boolean;
  allowed: boolean;
  reasonCode: string | null;
  reason: string | null;
}

/** DA-1 1.1: sefer değişiklik günlüğü satırı (eski → yeni). */
export interface ChangeLog {
  id: string;
  entity: "SHIPMENT" | "CARGO" | "LEG" | "STOP";
  entityId: string;
  field: string;
  oldValue: string | null;
  newValue: string | null;
  reason: string | null;
  createdBy: string;
  createdAt: string;
}

/** P9-B5: fatura önizleme kalemi; mali tutarlar `FINANCIAL_VIEW` yoksa null. */
export interface FreightInvoicePreviewLine {
  kind: "FREIGHT" | "REBILL" | "CHARGE";
  description: string | null;
  tripCostId?: string | null;
  chargeKind?: "WAITING" | "STOP_CHARGE" | null;
  net: Money | null;
  vat: Money | null;
  withholding: Money | null;
  total: Money | null;
}

/** P9-B5: `POST /shipment/shipments/{id}/invoice/preview` yanıtı (hiçbir şey yazılmaz). */
export interface FreightInvoicePreview {
  shipmentId: string;
  currency: string;
  lines: FreightInvoicePreviewLine[];
  net: Money | null;
  vat: Money | null;
  withholding: Money | null;
  total: Money | null;
}

/** 12.7 (§2.2): etap nakliye türü. */
export type TransportMode = "ROAD" | "SEA" | "RAIL" | "AIR";
/** 12.7 (§2.2): sefer gideri durumu; taşeron gideri kaydedilince POSTED (Y6). */
export type TripCostStatus = "OPEN" | "POSTED" | "REVERSED";

export interface ShipmentSummary {
  id: string;
  number: string;
  accountId: string;
  accountName: string;
  status: ShipmentStatus;
  origin: string;
  destination: string;
  plannedPickup: string;
  plannedDelivery: string;
  net: Money;
  total: Money;
}

/** Sefer listesi satırı (`ShipmentSummary` şeması); sefer detayında bu alanlar yoktur. */
export interface ShipmentListRow extends ShipmentSummary {
  /** P5-B5: etkin kurallara göre eksikler (yalnız liste yanıtında; detay yanıtı taşımaz). */
  missing?: MissingItem[];
  /** DA-2 2.7: etaplardaki araç, dorse plakaları ve sürücü adları (etap sırasıyla, tekrarsız). */
  vehiclePlates: string[];
  trailerPlates: string[];
  driverNames: string[];
  /** P16 (1.33): teslim sorunu; teslim kanıtı yoksa NONE. */
  deliveryIssue: DeliveryIssue;
  /** DA-1 1.14: kalemlerin net ağırlığından tonaj; kalem ağırlığı yoksa null. */
  tonnage: number | null;
  /** DA-1 1.14: sıradaki adımlar (toplu hesaplanır); satırda yalnız birincil adım düğmesi. */
  nextSteps: NextStep[];
  /** P4-B1b: seferin araç tipi ve etaplardaki taşeron plakaları. */
  vehicleType: string | null;
  carrierPlates: string[];
}

/** P4-B1b: süzgecin tamamına ait gelir/gider/marj (TL); yalnız mali veri izninde gelir. */
export interface ShipmentListTotals {
  revenueTl: number;
  costTl: number;
  marginTl: number;
  /** Kuru bulunamadığı için gelire katılmayan sefer sayısı. */
  unpricedShipments: number;
}

/** `GET /shipment/shipments` yanıtı (şema `ShipmentListResponse`). */
export interface ShipmentListResponse {
  content: ShipmentListRow[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  totals?: ShipmentListTotals | null;
}

/** `POST /shipment/shipments/{id}/cancel-with-costs` gövdesi (P4-B1a). */
export interface CancelWithCostsRequest {
  reason: string;
  date: string;
  dueDate: string;
  /** `amount` verilirse düzeltilmiş net tutar; KDV/tevkifat/kesinti aynı oranda ölçeklenir. */
  approvedCosts: { costId: string; amount?: number }[];
  discardedCostIds: string[];
  fee?: { net: number; taxRateId: string; date: string; dueDate: string };
}

export interface Shipment extends ShipmentSummary {
  /** P6-B2: kayıt izi (oluşturan / son güncelleyen adı ve zamanı). */
  createdByName?: string | null;
  createdAt?: string | null;
  updatedByName?: string | null;
  updatedAt?: string | null;
  branchId: string;
  shipperName: string | null;
  shipperAddress: string | null;
  consigneeName: string | null;
  consigneeAddress: string | null;
  vehicleType: string | null;
  distanceKm: number | null;
  vat: Money;
  withholding: Money;
  breakdown: PriceBreakdown;
  notes: string | null;
  cargo: Cargo[];
  legs: Leg[];
  international: boolean;
  originCountry: string | null;
  destinationCountry: string | null;
  incoterm: string | null;
  liabilityPolicy: string | null;
  senderInstructions: string | null;
  attachedDocuments: string | null;
  /** DA-1 1.3: kalemlerin net ağırlık toplamı (kg) ve tonajı. */
  totalWeightKg: number | null;
  tonnage: number | null;
  /** DA-1 1.2: sıradaki adımlar; izin verilmeyende neden dolu. */
  nextSteps: NextStep[];
  /** P4-B2a (1.17): duraklar (sıra no'ya göre) ve rota özeti; durak yoksa boş/sıfır. */
  stops?: Stop[];
  routeSummary?: RouteSummary | null;
  /** P4-B2b (1.40): faturalanmamış müşteriye yansıtılacak giderler (kapanış uyarısı). */
  unbilledRebill?: RebillSummary | null;
  /** P9-B2: bekleme saati (mali değil); ücret, tutar ve toplamlar `FINANCIAL_VIEW` yoksa boş. */
  waitingHours?: number | null;
  waitingHourlyRate?: Money | null;
  waitingAmount?: Money | null;
  stopCharges?: Money | null;
  /** Sefer alacağı = navlun net + bekleme + durak masrafları. */
  receivable?: Money | null;
  /** P16 (1.33): teslim özeti; teslim kanıtı yoksa null. */
  delivery?: ShipmentDeliverySummary | null;
}

// ---------------------------------------------------------------------------------------------
// P4-B2a (1.17/1.18) — sefer durakları ve yükleme/teslim noktası kartı.
// ---------------------------------------------------------------------------------------------

export type StopKind = "PICKUP" | "DELIVERY";
export type StopStatus = "PENDING" | "ARRIVED" | "COMPLETED" | "SKIPPED";

/** Şema `StopResponse`. */
export interface Stop {
  id: string;
  sequenceNo: number;
  kind: StopKind;
  status: StopStatus;
  locationPointId: string | null;
  accountId: string | null;
  accountName: string | null;
  name: string | null;
  address: string | null;
  city: string | null;
  district: string | null;
  latitude: number | null;
  longitude: number | null;
  contactName: string | null;
  contactPhone: string | null;
  plannedAt: string | null;
  arrivedAt: string | null;
  completedAt: string | null;
  notes: string | null;
  cargoIds: string[];
  /** P9-B2: durakta müşteriye yazılacak masraf (maskeli olabilir) ve açıklaması. */
  charge?: Money | null;
  chargeDescription?: string | null;
}

/** Şema `StopRequest` (`POST /shipments/{id}/stops`, `PUT /stops/{id}`). */
export interface StopRequest {
  kind: StopKind;
  locationPointId: string | null;
  accountId: string | null;
  name: string | null;
  address: string | null;
  city: string | null;
  district: string | null;
  latitude: number | null;
  longitude: number | null;
  contactName: string | null;
  contactPhone: string | null;
  plannedAt: string | null;
  notes: string | null;
  cargoIds: string[];
  /** P9-B2: boş tutar masrafı temizler; para birimi boşsa seferinki. */
  chargeAmount?: number | null;
  chargeCurrency?: string | null;
  chargeDescription?: string | null;
}

/** Şema `RouteSummary`; `pendingStops` = PENDING + ARRIVED. */
export interface RouteSummary {
  stopCount: number;
  completedStops: number;
  pendingStops: number;
  deliveryStops: number;
  deliveredStops: number;
}

/** Şema `LocationPointResponse`; `branchId` boşsa tüm iş yerlerinde geçerli. */
export interface LocationPoint {
  id: string;
  name: string;
  address: string | null;
  city: string | null;
  district: string | null;
  latitude: number | null;
  longitude: number | null;
  accountId: string | null;
  accountName: string | null;
  contactName: string | null;
  contactPhone: string | null;
  branchId: string | null;
  branchName: string | null;
  active: boolean;
  updatedAt: string;
}

/** Şema `SaveLocationPointRequest` (PUT tüm alanları değiştirir). */
export interface SaveLocationPointRequest {
  name: string;
  address: string | null;
  city: string | null;
  district: string | null;
  latitude: number | null;
  longitude: number | null;
  accountId: string | null;
  contactName: string | null;
  contactPhone: string | null;
  branchId: string | null;
  active: boolean;
}

// ---------------------------------------------------------------------------------------------
// P4-B2b (1.40) — masrafın sahibi, müşteriden tahsil edilecekler, fatura kalemleri.
// ---------------------------------------------------------------------------------------------

export type RebillOwner = "CUSTOMER" | "OURS";

/** Şema `RebillSummary`; tutarlar ondalık metin. */
export interface RebillSummary {
  count: number;
  totals: { currency: string; amount: string }[];
  totalTl: string;
}

/** Şema `RebillCostResponse` (müşteriden tahsil edilecekler satırı). */
export interface RebillCost {
  id: string;
  source: "TRIP_COST" | "VEHICLE_EXPENSE";
  shipmentId: string | null;
  shipmentNumber: string | null;
  shipmentStatus: ShipmentStatus | null;
  accountId: string | null;
  accountName: string | null;
  branchId: string | null;
  branchName: string | null;
  vehicleId: string | null;
  plate: string | null;
  kind: string;
  description: string | null;
  money: Money;
  tlAmount: string | null;
  paidOn: string | null;
  pendingDays: number;
  /** Sefer DELIVERED: navlun faturasına eklenebilir. */
  invoiceable: boolean;
  /** Müşteri payı (P4b-B4); sefersiz payda yansıtma faturası bununla kesilir. */
  shareId?: string | null;
  invoiceMode?: "FREIGHT_INVOICE" | "REFLECTION_INVOICE";
}

/** Şema `InvoiceLineResponse`; `tripCostId` boşsa navlun satırı. */
export interface InvoiceLine {
  id: string;
  tripCostId: string | null;
  /** P6-B1: toplu faturada kalemin seferi. */
  shipmentId: string | null;
  /** P9-B2: bekleme ya da durak masrafı kalemi ve seferi. */
  chargeKind?: "WAITING" | "STOP_CHARGE" | null;
  chargeShipmentId?: string | null;
  description: string;
  net: Money;
  vat: Money;
  withholding: Money;
  total: Money;
}

export interface ShipmentEvent {
  id: string;
  type: "STATUS" | "EXCEPTION" | "NOTE";
  fromStatus: ShipmentStatus | null;
  toStatus: ShipmentStatus | null;
  message: string | null;
  createdBy: string;
  createdAt: string;
}

export interface Candidates {
  vehicles: AvailabilityRow[];
  trailers: AvailabilityRow[];
  drivers: AvailabilityRow[];
}

export interface BoardRow {
  shipmentId: string;
  shipmentNumber: string;
  status: ShipmentStatus;
  leg: Leg;
}

/** Şema `DeliveryIssue` (P16, 1.33). */
export type DeliveryIssue = "NONE" | "SHORT" | "DAMAGED" | "SHORT_AND_DAMAGED";

export interface Pod {
  id: string;
  recipientName: string;
  deliveredAt: string;
  note: string | null;
  createdBy: string;
  deliveredQuantity: number | null;
  missingQuantity: number | null;
  deliveredWeightKg: number | null;
  damaged: boolean;
  damageNote: string | null;
  deliveryIssue: DeliveryIssue;
}

/** Sefer yanıtındaki teslim özeti (şema `ShipmentDeliverySummary`); teslim kanıtı yoksa null. */
export interface ShipmentDeliverySummary {
  issue: DeliveryIssue;
  recipientName: string | null;
  deliveredAt: string | null;
  loadQuantity: number | null;
  deliveredQuantity: number | null;
  missingQuantity: number | null;
  deliveredWeightKg: number | null;
  damaged: boolean;
  damageNote: string | null;
}

export interface ShipmentDocument {
  id: string;
  type: "CMR" | "WAYBILL";
  number: string;
  status: "DRAFT" | "ISSUED";
}

export interface FreightInvoice {
  id: string;
  number: string;
  /** Faturanın müşterisi (toplu fatura listesinde ad için). */
  accountId?: string;
  invoiceDate: string;
  dueDate: string;
  net: Money;
  vat: Money;
  withholding: Money;
  total: Money;
  status: "ISSUED" | "CANCELLED";
  /** K7: kesim sonrası risk limiti aşımı ya da kur eksiği (aksi hâlde yok). */
  riskWarning?: RiskLimitSummary | null;
  /** P4-B1a: navlun ya da müşteri iptal bedeli faturası; P6-B1: toplu (çok seferli) fatura. */
  kind: "FREIGHT" | "CANCELLATION_FEE" | "BULK";
}

export interface TripCost {
  id: string;
  kind: string;
  /** Cari (tedarikçi); boşsa gider cariye yazılmaz. */
  accountId: string | null;
  accountName: string | null;
  vehicleExpenseId: string | null;
  money: Money;
  tlAmount: number;
  description: string | null;
  postedAt: string | null;
  // 12.7 (§4.3): taşeron gideri alanları; tutarlar ondalık metin. `money` net, cariye yazılan
  // `payableAmount` = net + KDV − tevkifat − kesinti (OK-12.7-3).
  status: TripCostStatus;
  vatAmount: string;
  withholdingAmount: string;
  deductionAmount: string;
  payableAmount: string;
  documentNo: string | null;
  documentType: string | null;
  /** Takvim tarihi `"YYYY-MM-DD"`. */
  costDate: string | null;
  /** P4-B2b (1.40): masrafın sahibi, yansıtılacak müşteri ve (faturadaysa) fatura kimliği. */
  rebill?: RebillOwner | null;
  rebillAccountId?: string | null;
  rebillInvoiceId?: string | null;
  /** P9-B3 (1.20): KDV oranı (yüzde) ve brüt (net + KDV); mali izin yoksa boş. */
  vatRate?: string | null;
  grossAmount?: string | null;
}

export interface LinkableExpense {
  id: string;
  plate: string;
  date: string;
  kind: string;
  money: Money;
}

export interface Profit {
  shipmentId: string;
  number: string;
  accountName: string;
  status: ShipmentStatus;
  revenueTl: number | null;
  costTl: number;
  marginTl: number | null;
  marginPercent: number | null;
  invoiced: boolean;
  /** P4-B1a: iptal edilen seferin gideri ya da iptal bedeli var ("iptal zararı"). */
  cancellationLoss: boolean;
  /** P9-B3: gider türü kırılımı (toplamı = `costTl`); mali izin yoksa boş. */
  costBreakdown?: ProfitCostKind[] | null;
}

/**
 * Şema `ProfitCostKindResponse` (P9-B3): gider türü payı. `kind` sefer gideri türü, `EXPENSE`
 * (kayıtlı masraf) ya da `PER_DIEM` (onaylı harcırah dahil).
 */
export interface ProfitCostKind {
  kind: string;
  costTl: number;
}

export interface ShipmentOptions {
  customers: { id: string; label: string }[];
  carriers: { id: string; label: string }[];
  costAccounts: { id: string; label: string }[];
  tariffs: { id: string; label: string }[];
  taxRates: { id: string; label: string }[];
  /** Kabul edilmiş teklif satırları; şirketi (12.1 §3.13) seçili iş yerinin şirketine göre süzülür. */
  acceptedQuoteLines: { id: string; label: string; accountId: string; companyId: string | null }[];
}

// ---------------------------------------------------------------------------------------------
// 12.7 — Sevk Nakliye Masrafları / taşeron gideri (12.7_TASARIM §4.3). Ad kuralı: TS adı = record
// adı − `Response`; `CurrencyAmount` kullanılmaz (Rev 1 F3). Tutarlar ondalık metin; tarihler
// takvim tarihi `"YYYY-MM-DD"`.
// ---------------------------------------------------------------------------------------------

/** Şema `SubcontractCurrencyAmountResponse`. */
export interface SubcontractCurrencyAmount {
  currency: string;
  amount: string;
}

/** Şema `SubcontractCarrierRowResponse` (STI firma satırı). */
export interface SubcontractCarrierRow {
  accountId: string;
  accountName: string;
  accountCode: string | null;
  /** Seferlerin şirket adları (OK-12.7-12). */
  companyNames: string | null;
  phone: string | null;
  city: string | null;
  district: string | null;
  legCount: number;
  netTotals: SubcontractCurrencyAmount[];
  payableTotals: SubcontractCurrencyAmount[];
}

/** Şema `SubcontractSummaryResponse` (`GET /shipment/subcontract-costs/summary`). */
export interface SubcontractSummary {
  carriers: SubcontractCarrierRow[];
  carrierCount: number;
  legCount: number;
  netTotals: SubcontractCurrencyAmount[];
}

/** Şema `SubcontractLedgerRefResponse` (cariye yazılan hareket). */
export interface SubcontractLedgerRef {
  transactionId: string;
  transactionDate: string;
  description: string | null;
}

/**
 * Şema `SubcontractCostRowResponse` (CSD satırı = taşerona verilen etap). Gider yoksa `costId` ve
 * sonrası null. `totalAmount` = net + KDV; `advanceAmount` her zaman 0 (OK-12.7-7).
 */
export interface SubcontractCostRow {
  shipmentId: string;
  shipmentNumber: string;
  legId: string;
  legSequenceNo: number;
  shipmentStatus: ShipmentStatus;
  customerName: string | null;
  cargoDescription: string | null;
  freightInvoiceNumber: string | null;
  vehiclePlate: string | null;
  trailerPlate: string | null;
  driverName: string | null;
  branchId: string;
  branchName: string;
  loadingDate: string | null;
  transportMode: TransportMode;
  carrierAccountId: string | null;
  carrierName: string | null;
  costId: string | null;
  status: TripCostStatus | null;
  money: Money | null;
  vatAmount: string | null;
  withholdingAmount: string | null;
  deductionAmount: string | null;
  totalAmount: string | null;
  payableAmount: string | null;
  advanceAmount: string | null;
  documentNo: string | null;
  documentType: string | null;
  costDate: string | null;
  exchangeRate: string | null;
  description: string | null;
  postedAt: string | null;
  ledger: SubcontractLedgerRef | null;
}

/** Şema `SubcontractCarrierDetailResponse` (`GET /shipment/subcontract-costs?carrierAccountId`). */
export interface SubcontractCarrierDetail {
  accountId: string;
  accountName: string;
  accountCode: string | null;
  rows: SubcontractCostRow[];
  netTotals: SubcontractCurrencyAmount[];
  payableTotals: SubcontractCurrencyAmount[];
}

/** `PUT /shipment/shipments/{id}/legs/{legId}/subcontract-cost` (kaydet + cariye işle, Y6). */
export type SaveSubcontractCostRequest = {
  /** Net tutar. */
  money: Money;
  vatAmount: string;
  withholdingAmount: string;
  deductionAmount: string;
  documentNo?: string | null;
  documentType?: string | null;
  costDate: string;
  exchangeRate?: string | null;
  description?: string | null;
  /** ZTO formu göndermez; API için (§3.3.1 #9). */
  transportMode?: TransportMode | null;
};

/** `POST /shipment/subcontract-costs/{costId}/reverse` (`ReverseCostRequest`). */
export type ReverseCostRequest = { date: string; reason: string };
