/** Toplu içe aktarma önizleme satırı (DA-2 2.6); araçta anahtar plaka, sürücüde kod. */
export interface FleetImportRow {
  sheet: "VEHICLE" | "DRIVER";
  line: number;
  key: string | null;
  name: string | null;
  /** P9-B6: satır yeni kayıt mı, eşleşen kaydın güncellemesi mi. */
  action: "CREATE" | "UPDATE";
  status: "READY" | "ERROR";
  error: string | null;
  /** Engellemeyen uyarı (ör. kayıtlı sürücünün/dorsenin mevcut eşlemesi kapanacak). */
  warning: string | null;
}

export interface FleetImportResult {
  applied: boolean;
  valid: boolean;
  vehicles: number;
  drivers: number;
  documents: number;
  odometerReadings: number;
  assignments: number;
  /** Eşleşip güncellenen satır sayısı (yalnız "eşleşirse güncelle" açıkken). */
  updated: number;
  rows: FleetImportRow[];
}
