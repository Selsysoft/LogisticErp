/** Sefer ve müşteri rapor sekmelerinin (P8-F5) rapor tanımları: uç, süzgeçler ve sütunlar. */
export type ColumnKind = "text" | "int" | "money" | "percent" | "decimal" | "date" | "status";

export interface ReportColumn {
  /** Kararlı sütun kimliği (05 §5). */
  id: string;
  field: string;
  kind: ColumnKind;
  /** FINANCIAL_VIEW yoksa sütun gösterilmez (sunucu değeri zaten boş gönderir). */
  financial?: boolean;
  /** Toplam satırında toplanır. */
  total?: boolean;
}

export interface ReportDef {
  /** `reportsExt.report.<id>` başlık anahtarı ve seçici değeri. */
  id: string;
  /** `/reports/...` uç yolu. */
  path: string;
  /** Dışa aktarım ucundaki `report` değeri. */
  exportKind: string;
  /** REPORT_VIEW'e ek olarak gereken izinler (sunucudaki ile aynı). */
  permissions: string[];
  period: boolean;
  branch?: boolean;
  account?: boolean;
  status?: boolean;
  /** Kırılım seçenekleri; ilk sütun kırılım etiketidir. */
  groups?: string[];
  /** Dışa aktarım ucunda kırılımın parametre adı (rapor ucu `group`, dışa aktarım başka ad). */
  exportGroupParam?: "tonnageGroup" | "orgGroup";
  columns: ReportColumn[];
}

const col = (field: string, kind: ColumnKind, extra: Partial<ReportColumn> = {}): ReportColumn => ({
  id: field,
  field,
  kind,
  ...extra,
});

const MONEY = { financial: true, total: true } as const;

export const TRIP_REPORTS: ReportDef[] = [
  {
    id: "trips",
    path: "/reports/trips",
    exportKind: "TRIPS",
    permissions: ["SHIPMENT_VIEW"],
    period: true,
    branch: true,
    account: true,
    status: true,
    columns: [
      col("number", "text"),
      col("plannedPickup", "date"),
      col("customer", "text"),
      col("route", "text"),
      col("vehicle", "text"),
      col("trailer", "text"),
      col("driver", "text"),
      col("cargo", "text"),
      col("status", "status"),
      col("tonnage", "money", { total: true }),
      col("revenueTl", "money", MONEY),
      col("costTl", "money", MONEY),
      col("marginTl", "money", MONEY),
      // R.15 (P9-B2): bekleme ve müşteri masrafları (seferin para biriminde; toplam alınmaz).
      col("waitingHours", "money", { total: true }),
      col("waitingHourlyRate", "money", { financial: true }),
      col("waitingAmount", "money", { financial: true }),
      col("stopCharges", "money", { financial: true }),
      col("currency", "text", { financial: true }),
    ],
  },
  {
    id: "profitTonnage",
    path: "/reports/profit-tonnage",
    exportKind: "PROFIT_TONNAGE",
    permissions: ["SHIPMENT_VIEW"],
    period: true,
    branch: true,
    account: true,
    groups: [
      "CUSTOMER",
      "ROUTE",
      "MONTH",
      "VEHICLE",
      "DRIVER",
      "TONNAGE_CLASS",
      "PICKUP_POINT",
      "DELIVERY_POINT",
    ],
    exportGroupParam: "tonnageGroup",
    columns: [
      col("label", "text"),
      col("shipments", "int", { total: true }),
      col("tonnage", "money", { total: true }),
      col("revenueTl", "money", MONEY),
      col("costTl", "money", MONEY),
      col("marginTl", "money", MONEY),
      col("marginPercent", "percent", { financial: true }),
      col("revenuePerTonTl", "money", { financial: true }),
      col("fuelLiters", "money", { total: true }),
      col("fuelKm", "money", { total: true }),
      col("fuelLitersPerKm", "decimal"),
    ],
  },
  {
    id: "punctuality",
    path: "/reports/punctuality",
    exportKind: "PUNCTUALITY",
    permissions: ["SHIPMENT_VIEW"],
    period: true,
    branch: true,
    account: true,
    columns: [
      col("number", "text"),
      col("customer", "text"),
      col("route", "text"),
      col("status", "status"),
      col("plannedPickup", "date"),
      col("actualPickup", "date"),
      col("pickupDelayMinutes", "int"),
      col("plannedDelivery", "date"),
      col("actualDelivery", "date"),
      col("deliveryDelayMinutes", "int"),
    ],
  },
  {
    id: "exceptions",
    path: "/reports/exceptions",
    exportKind: "EXCEPTIONS",
    permissions: ["SHIPMENT_VIEW"],
    period: true,
    branch: true,
    account: true,
    columns: [
      col("number", "text"),
      col("kind", "text"),
      col("customer", "text"),
      col("route", "text"),
      col("status", "status"),
      col("plannedPickup", "date"),
      col("costTl", "money", MONEY),
      col("cancellationFeeTl", "money", MONEY),
      col("note", "text"),
    ],
  },
  {
    id: "transitQuota",
    path: "/reports/transit-quota",
    exportKind: "TRANSIT_QUOTA",
    permissions: ["CUSTOMS_VIEW"],
    period: true,
    columns: [
      col("number", "text"),
      col("country", "text"),
      col("kind", "text"),
      col("validFrom", "date"),
      col("validTo", "date"),
      col("quota", "int", { total: true }),
      col("used", "int", { total: true }),
      col("remaining", "int", { total: true }),
    ],
  },
  {
    id: "vehicleDaily",
    path: "/reports/vehicle-daily",
    exportKind: "VEHICLE_DAILY",
    permissions: ["FLEET_VIEW"],
    period: false,
    columns: [
      col("plate", "text"),
      col("status", "text"),
      col("since", "date"),
      col("location", "text"),
      col("expectedPlace", "text"),
      col("expectedAt", "date"),
      col("note", "text"),
    ],
  },
];

export const CUSTOMER_REPORTS: ReportDef[] = [
  {
    id: "customerProfit",
    path: "/reports/customer-profitability",
    exportKind: "CUSTOMER_PROFITABILITY",
    permissions: ["SHIPMENT_VIEW", "FINANCE_VIEW"],
    period: true,
    branch: true,
    account: true,
    columns: [
      col("customer", "text"),
      col("shipments", "int", { total: true }),
      col("revenueTl", "money", MONEY),
      col("costTl", "money", MONEY),
      col("marginTl", "money", MONEY),
      col("marginPercent", "percent", { financial: true }),
      col("invoices", "int", { total: true }),
      col("invoicedTl", "money", MONEY),
      col("collectedTl", "money", MONEY),
      col("overdueInvoices", "int", { total: true }),
      col("overdueTl", "money", MONEY),
      col("averageCollectionDays", "money", { financial: true }),
      col("averageDelayDays", "money", { financial: true }),
    ],
  },
  {
    id: "quoteConversion",
    path: "/reports/quote-conversion",
    exportKind: "QUOTE_CONVERSION",
    permissions: ["CRM_VIEW"],
    period: true,
    account: true,
    columns: [
      col("number", "text"),
      col("version", "int"),
      col("customer", "text"),
      col("createdAt", "date"),
      col("validUntil", "date"),
      col("netAmount", "money", { financial: true }),
      col("currency", "text"),
      col("outcome", "text"),
      col("shipmentNumber", "text"),
    ],
  },
  {
    id: "orgProfit",
    path: "/reports/org-profitability",
    exportKind: "ORG_PROFITABILITY",
    permissions: ["SHIPMENT_VIEW"],
    period: true,
    branch: true,
    groups: ["COMPANY", "BRANCH_GROUP", "BRANCH"],
    exportGroupParam: "orgGroup",
    columns: [
      col("label", "text"),
      col("shipments", "int", { total: true }),
      col("tonnage", "money", { total: true }),
      col("revenueTl", "money", MONEY),
      col("costTl", "money", MONEY),
      col("marginTl", "money", MONEY),
      col("marginPercent", "percent", { financial: true }),
    ],
  },
];
