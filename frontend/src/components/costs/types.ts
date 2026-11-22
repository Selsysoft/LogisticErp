import type { Money } from "../../pages/finance/types";

/** Masraf paylaştırma sözlüğü (P4b-B4 `CostShareTypes`). */
export type ShareSourceType = "VEHICLE_EXPENSE" | "TRIP_COST" | "EXPENSE" | "DRIVER_EXPENSE";
export type ShareParty = "CUSTOMER" | "SUBCONTRACTOR" | "DRIVER" | "OURS";
export type ShareBasis = "AMOUNT" | "PERCENT";
export type CarrierMode = "DEDUCT" | "SEPARATE";
export type ShareStatus = "OPEN" | "POSTED" | "INVOICED" | "REVERSED";
export type InvoiceMode = "FREIGHT_INVOICE" | "REFLECTION_INVOICE";

export const SHARE_PARTIES: ShareParty[] = ["CUSTOMER", "SUBCONTRACTOR", "DRIVER", "OURS"];

/** Şema `CostShareResponse`. */
export interface CostShare {
  id: string;
  sourceType: ShareSourceType;
  sourceId: string;
  party: ShareParty;
  accountId: string | null;
  accountName: string | null;
  basis: ShareBasis;
  percent: string | null;
  money: Money;
  tlAmount: string | null;
  carrierMode: CarrierMode | null;
  offsetCostId: string | null;
  status: ShareStatus;
  accountDocumentId: string | null;
  shareDate: string | null;
}

/** Şema `CostShareSetResponse`: kaynağın (kanonik) geçerli payları. */
export interface CostShareSet {
  sourceType: ShareSourceType;
  sourceId: string;
  companyId: string | null;
  branchId: string | null;
  shipmentId: string | null;
  tripCostId: string | null;
  money: Money;
  tlAmount: string | null;
  invoiceMode: InvoiceMode;
  shares: CostShare[];
}

/** Şema `ShareLine` (PUT gövdesi satırı). */
export interface ShareLine {
  party: ShareParty;
  accountId?: string | null;
  driverId?: string | null;
  percent?: string | null;
  amount?: string | null;
  carrierMode?: CarrierMode | null;
  offsetCostId?: string | null;
}

/** Düzenleyicideki pay satırı; `value` boşsa satır kalan tutarı alır. */
export interface ShareDraft {
  key: string;
  party: ShareParty;
  accountId: string;
  driverId: string;
  basis: ShareBasis;
  value: string;
  carrierMode: CarrierMode | "";
  offsetCostId: string;
  /** Kayıtlı payın durumu (yalnız sunucudan gelen satırda). */
  status?: ShareStatus;
}

/** Seçim listeleri. */
export interface ShareOptions {
  customers: { id: string; label: string }[];
  carriers: { id: string; label: string }[];
  drivers: { id: string; label: string; accountId: string | null }[];
  /** Bakiyeden düşülebilecek taşeron giderleri (seferin geçerli taşeron giderleri). */
  offsetCosts: { id: string; accountId: string; label: string; currency: string }[];
}
