export type TariffKind = "DAILY" | "TRIP";
export type TariffScope = "DOMESTIC" | "ABROAD";
export type PerDiemStatus = "APPROVED" | "PAID" | "REVERSED";

export const PER_DIEM_CURRENCIES = ["USD", "EUR", "RUB", "TRY"] as const;

/** Şema `PerDiemTariffResponse`. */
export interface PerDiemTariff {
  id: string;
  companyId: string | null;
  kind: TariffKind;
  scope: TariffScope;
  amount: number;
  currency: string;
  validFrom: string;
  validTo: string | null;
  note: string | null;
}

/** Şema `PerDiemSuggestion`. */
export interface PerDiemSuggestion {
  driverId: string;
  driverName: string;
  kind: TariffKind | null;
  days: number;
  tariffId: string | null;
  tariffAmount: number | null;
  suggestedAmount: number | null;
  currency: string | null;
  perDiemId: string | null;
  status: PerDiemStatus | null;
  approvedAmount: number | null;
}

/** Şema `ShipmentPerDiemResponse`. */
export interface ShipmentPerDiem {
  shipmentId: string;
  shipmentNumber: string;
  shipmentStatus: string;
  delivered: boolean;
  scope: TariffScope | null;
  drivers: PerDiemSuggestion[];
}

export const TARIFFS_KEY = ["personnel", "per-diem-tariffs"] as const;
export const shipmentPerDiemKey = (shipmentId: string) =>
  ["shipment", "per-diem", shipmentId] as const;
