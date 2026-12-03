/** Şema `ShipmentMovementResponse.type` (P6-B3). */
export const MOVEMENT_TYPES = [
  "FREIGHT_INVOICE",
  "BULK_INVOICE_LINE",
  "TRIP_COST",
  "SUBCONTRACT",
  "EXPENSE",
  "COLLECTION",
  "PAYMENT",
  "DRIVER_ADVANCE",
  "COST_SHARE",
] as const;
export type MovementType = (typeof MOVEMENT_TYPES)[number];

/** Şema `ShipmentMovementResponse`: seferin tek hareket listesi satırı. */
export interface ShipmentMovement {
  id: string;
  type: MovementType;
  subtype: string | null;
  date: string;
  accountId: string | null;
  accountName: string | null;
  description: string | null;
  amount: number | null;
  currency: string | null;
  tlAmount: number | null;
  effect: "REVENUE" | "COST" | "NONE";
  status: string | null;
  reversal: boolean;
  pairId: string | null;
  source: string | null;
  sourceId: string | null;
  /** DA-20b: satır tarihindeki kurla USD karşılığı (gösterim). */
  usdAmount?: number | null;
  usdRate?: number | null;
}

/** Şema `ShipmentMovementListResponse`. */
export interface ShipmentMovementList {
  items: ShipmentMovement[];
  typeCounts: { type: MovementType; count: number }[];
  revenueTl: number | null;
  costTl: number | null;
  marginTl: number | null;
  /** DA-20b: yükleme ya da varış ülkesi TR dışı. */
  international?: boolean;
  revenueUsd?: number | null;
  costUsd?: number | null;
  marginUsd?: number | null;
  usdMissing?: number;
}

export function movementsPath(id: string, types: MovementType[], q: string): string {
  const params = new URLSearchParams();
  types.forEach((type) => params.append("types", type));
  if (q.trim()) params.set("q", q.trim());
  const query = params.toString();
  return `/shipment/shipments/${id}/movements${query ? `?${query}` : ""}`;
}

/**
 * Ters kayıt çiftleri yan yana: aynı `pairId`'li satırlar ilk görünen yerde toplanır, asıl kayıt
 * önce, ters kayıt hemen altında. Çifti olmayan satırın yeri değişmez.
 */
export function pairRows(rows: ShipmentMovement[]): ShipmentMovement[] {
  const groups = new Map<string, ShipmentMovement[]>();
  const order: (ShipmentMovement | string)[] = [];
  for (const row of rows) {
    if (!row.pairId) {
      order.push(row);
      continue;
    }
    const group = groups.get(row.pairId);
    if (group) {
      group.push(row);
    } else {
      groups.set(row.pairId, [row]);
      order.push(row.pairId);
    }
  }
  return order.flatMap((entry) => {
    if (typeof entry !== "string") return [entry];
    const group = groups.get(entry) ?? [];
    return [...group.filter((r) => !r.reversal), ...group.filter((r) => r.reversal)];
  });
}
