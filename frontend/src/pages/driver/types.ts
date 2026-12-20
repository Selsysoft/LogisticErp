import { Money } from "../finance/types";

export type TripStatus = "PLANNED" | "LOADED" | "IN_TRANSIT" | "DELIVERED";
export type EventKind =
  | "LOADED"
  | "IN_TRANSIT"
  | "BREAK"
  | "UNLOADED"
  | "ARRIVED_PICKUP"
  | "ARRIVED_DELIVERY"
  | "FINISHED";
/** Sefer adımları (sofor.md §11); DELIVERED teslim tutanağıyla verilir. */
export type StepKind = "ARRIVED_PICKUP" | "LOADED" | "ARRIVED_DELIVERY" | "DELIVERED" | "FINISHED";

export interface TripSteps {
  phase: string;
  allowed: string[];
  undoKind: StepKind | null;
  undoUntil: string | null;
}
export type ExpenseKind = "FUEL" | "TOLL" | "PER_DIEM" | "OTHER";
export type ExpenseStatus = "PENDING" | "APPROVED" | "REJECTED";

export interface Trip {
  id: string;
  number: string;
  status: TripStatus;
  origin: string;
  destination: string;
  plannedPickup: string;
  plannedDelivery: string;
  shipperName: string;
  consigneeName: string;
  legs: {
    sequenceNo: number;
    origin: string;
    destination: string;
    plannedStart: string;
    plannedEnd: string;
    plate: string | null;
  }[];
  cargo: { description: string; weightKg: string | null }[];
  /** Eski önbellekte olmayabilir. */
  steps?: TripSteps;
  /** Seferdeki aracında takip cihazı var: telefondan konum paylaşımı kapalı (SFR-040 c). */
  trackedByDevice?: boolean;
}

export interface MyExpense {
  id: string;
  shipmentId: string;
  kind: ExpenseKind;
  money: Money;
  date: string;
  description: string | null;
  status: ExpenseStatus;
  reviewNote: string | null;
  /** Sırasıyla en çok 6 görsel (eski önbellekte olmayabilir). */
  fileIds?: string[];
  history?: ExpenseHistoryEntry[];
  resubmitsId?: string | null;
  resubmitted?: boolean;
  afterClose?: boolean;
}

export type ExpenseAction = "SUBMITTED" | "RESUBMITTED" | "APPROVED" | "REJECTED";

export interface ExpenseHistoryEntry {
  action: ExpenseAction;
  note: string | null;
  byDriver: boolean;
  at: string;
}

export interface ReviewExpense {
  id: string;
  driverName: string | null;
  shipmentId: string;
  shipmentNumber: string | null;
  kind: ExpenseKind;
  money: Money;
  date: string;
  description: string | null;
  status: ExpenseStatus;
  reviewNote: string | null;
  receiptFileId: string | null;
  fileIds?: string[];
  resubmitsId?: string | null;
  afterClose?: boolean;
}
