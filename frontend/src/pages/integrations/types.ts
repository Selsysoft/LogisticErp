import { Money } from "../finance/types";

export interface EDocumentSettings {
  taxNumber: string | null;
  taxOffice: string | null;
  address: string | null;
  provider: string;
  testProvider: boolean;
}

export interface EDocument {
  id: string;
  kind: string;
  sourceType: string;
  sourceId: string;
  sourceNo: string;
  ettn: string;
  provider: string;
  status: "SENT" | "ACCEPTED" | "REJECTED" | "CANCELLED";
  message: string | null;
  /** Belgeyi kesen şirket (12.1a §5.5). */
  companyId: string;
}

export interface EDocumentCandidate {
  id: string;
  sourceType: "FREIGHT_INVOICE" | "WAYBILL";
  label: string;
}

export interface ImportBatch {
  id: string;
  kind: "TOLL" | "FUEL";
  fileName: string;
  accountName: string;
  duplicates: number;
  createdAt: string;
}

export interface ImportRow {
  id: string;
  lineNo: number;
  plate: string | null;
  occurredAt: string | null;
  place: string | null;
  money: Money | null;
  liters: number | null;
  shipmentNumber: string | null;
  status: "MATCHED" | "UNMATCHED" | "ERROR" | "POSTED" | "IGNORED";
  message: string | null;
}

export interface ImportDetail {
  batch: ImportBatch;
  rows: ImportRow[];
}

export interface VehiclePosition {
  vehicleId: string;
  plate: string;
  recordedAt: string;
  latitude: number;
  longitude: number;
  speedKmh: number | null;
  shipmentId: string | null;
  shipmentNumber: string | null;
  /** DA-21b: sağlayıcıdan gelen yön (derece) ve adres. */
  course?: number | null;
  address?: string | null;
}

export interface Geofence {
  id: string;
  name: string;
  latitude: number;
  longitude: number;
  radiusM: number;
}

export interface GeofenceEvent {
  id: string;
  geofenceName: string;
  plate: string;
  shipmentNumber: string | null;
  type: "ENTER" | "EXIT";
  occurredAt: string;
}

export interface StatementLine {
  id: string;
  date: string;
  amount: number;
  description: string | null;
  reference: string | null;
  status: "UNMATCHED" | "MATCHED" | "IGNORED";
  matchedDescription: string | null;
}

export interface OpenTransaction {
  id: string;
  date: string;
  amount: number;
  description: string | null;
}

export interface Reconciliation {
  matched: number;
  unmatched: number;
  ignored: number;
  unmatchedTotal: number;
}

export interface StatementImportResult {
  imported: number;
  duplicates: number;
  matched: number;
  errors: string[];
}

export interface RouteDistance {
  id: string;
  origin: string;
  destination: string;
  distanceKm: number;
  minutes: number;
}

export interface IntegrationOptions {
  shipments: { id: string; label: string }[];
  accounts: { id: string; label: string }[];
  /** Banka fonları; şirketi (12.1 §3.13) aktif şirkete göre süzmek için. */
  bankAccounts: { id: string; label: string; companyId: string | null }[];
}

/** DA-21c tahmini varış (`GET /integration/gps/shipments/{id}/eta`). */
export interface ShipmentEta {
  shipmentId: string;
  status: "ON_TIME" | "DELAYED" | "NO_PLAN" | "NO_POSITION" | "NO_TARGET" | "NOT_ON_ROAD";
  vehicleId: string | null;
  plate: string | null;
  positionAt: string | null;
  stopId: string | null;
  stopName: string | null;
  distanceKm: number | null;
  speedKmh: number;
  eta: string | null;
  plannedAt: string | null;
  delayMinutes: number | null;
  delayThresholdMinutes: number;
}

/** DA-21c takipten km (`GET /integration/gps/vehicles/{id}/odometer`); yalnız öneri. */
export interface TrackingOdometer {
  vehicleId: string;
  from: string;
  to: string;
  startKm: number | null;
  endKm: number | null;
  distanceKm: number | null;
  readings: number;
}
