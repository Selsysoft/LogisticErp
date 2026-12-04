/** Uyarı merkezi tipleri (Paket 15, K4 sözleşmesi); `GET /api/v1/alerts*`. */

/** Kötüden iyiye. */
export const ALERT_SEVERITIES = ["MISSING", "OVERDUE", "CRITICAL", "UPCOMING"] as const;
export type AlertSeverity = (typeof ALERT_SEVERITIES)[number];

export const ALERT_CATEGORIES = [
  "VEHICLE_DOCUMENT",
  "DRIVER_DOCUMENT",
  "PERSONNEL_DOCUMENT",
  "MAINTENANCE",
  "POLICY",
  "ASSET_ITEM",
  "TRACKING",
] as const;

export const ALERT_SUBJECT_TYPES = ["VEHICLE", "TRAILER", "DRIVER", "PERSONNEL", "ASSET"] as const;

/** Varsayılan (zil çekmecesi) süzgeci: yaklaşanlar hariç. */
export const ALERT_URGENT: readonly AlertSeverity[] = ["OVERDUE", "CRITICAL", "MISSING"];

export interface AlertItem {
  key: string;
  category: string;
  severity: AlertSeverity;
  subjectType: string;
  subjectId: string;
  subjectName: string;
  code: string;
  label: string | null;
  dueDate: string | null;
  daysLeft: number | null;
  dueKm: number | null;
  kmLeft: number | null;
  branchId: string | null;
}

export interface AlertGroup {
  subjectType: string;
  subjectId: string;
  subjectName: string;
  worstSeverity: AlertSeverity;
  items: AlertItem[];
}

export interface AlertList {
  groups: AlertGroup[];
  itemCount: number;
}

export interface AlertSummary {
  overdue: number;
  critical: number;
  missing: number;
  upcoming: number;
  badgeCount: number;
}

export interface AlertFacetValue {
  value: string;
  label: string;
  count: number;
}

export interface AlertFacet {
  field: string;
  values: AlertFacetValue[];
  truncated: boolean;
}

/** Kart bağlantısı: çekici/dorse → araç kartı, sürücü → sürücü kartı; diğerleri bağlantısız. */
export function subjectPath(subjectType: string, subjectId: string): string | null {
  if (subjectType === "VEHICLE" || subjectType === "TRAILER") return `/fleet/vehicles/${subjectId}`;
  if (subjectType === "DRIVER") return `/fleet/drivers/${subjectId}`;
  return null;
}
