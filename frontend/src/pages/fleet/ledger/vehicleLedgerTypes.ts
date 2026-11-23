/** Araç dökümü uçlarının yanıtları (openapi: VehicleLedgerResponse ve ilişkili şemalar). */
export interface VehicleLedgerEntry {
  id: string;
  date: string;
  type: string;
  description: string | null;
  status: string | null;
  reference: string | null;
  driverId: string | null;
  driverName: string | null;
  shipmentId: string | null;
  km: number | null;
  liters: number | null;
  amountTl: number | null;
  expense: boolean;
}

export interface VehicleLedgerSummary {
  from: string;
  to: string;
  tripCount: number;
  totalKm: number | null;
  totalLiters: number | null;
  litersPer100Km: number | null;
  costPerKm: number | null;
  fuelTlPerKm: number | null;
  revenueTl: number | null;
  expenseTl: number | null;
  netProfitTl: number | null;
}

export interface VehicleLedger {
  content: VehicleLedgerEntry[];
  page: number;
  size: number;
  totalElements: number;
  summary: VehicleLedgerSummary;
}

export interface VehicleDriverBreakdown {
  driverId: string | null;
  driverName: string | null;
  tripCount: number;
  km: number | null;
  liters: number | null;
  litersPer100Km: number | null;
  fuelAmountTl: number | null;
  driverExpenseTl: number | null;
}

export interface FuelTrip {
  legId: string;
  shipmentId: string;
  shipmentNumber: string | null;
  driverId: string | null;
  driverName: string | null;
  km: number | null;
  liters: number | null;
  litersPer100Km: number | null;
  driverLitersPer100Km: number | null;
  amountTl: number | null;
  tlPerKm: number | null;
}

export interface FuelAllocation {
  trips: FuelTrip[];
}
