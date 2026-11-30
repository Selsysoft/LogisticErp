/** P11-B56 yönetim raporu tanımları: uç, izinler ve rapora özel süzgeçler (sunucudakiyle aynı). */
export type ManagementFilterKey =
  "vehicle" | "station" | "driver" | "account" | "lossOnly" | "onlyInactive" | "inactiveDays";

export type ManagementReportDef = {
  /** Başlık anahtarı `managementReports.report.<id>` ve URL değeri. */
  id: string;
  /** Sunucu dışa aktarım türü ve uç adı. */
  kind: string;
  path: string;
  /** REPORT_VIEW'e ek olarak tümü gereken izinler. */
  permissions: string[];
  /** Bunlardan en az biri gereken izinler (harcırah/avans). */
  anyOf?: string[];
  filters: ManagementFilterKey[];
  /** `to` rapor "bitiş ayı/tarihi" olarak kullanılır; başlangıç gönderilmez. */
  toOnly?: boolean;
};

const PERSONNEL_FINANCE = [
  "FINANCE_EMPLOYEE_VIEW",
  "FLEET_EDIT",
  "FINANCE_APPROVE",
  "FINANCE_PAYMENT_CREATE",
];

export const MANAGEMENT_REPORTS: ManagementReportDef[] = [
  {
    id: "tripProfitability",
    kind: "TRIP_PROFITABILITY",
    path: "/reports/management/trip-profitability",
    permissions: ["SHIPMENT_VIEW"],
    filters: ["account", "vehicle", "lossOnly"],
  },
  {
    id: "trailerUsage",
    kind: "TRAILER_USAGE",
    path: "/reports/management/trailer-usage",
    permissions: ["SHIPMENT_VIEW"],
    filters: ["vehicle"],
  },
  {
    id: "internationalTrips",
    kind: "INTERNATIONAL_TRIPS",
    path: "/reports/management/international-trips",
    permissions: ["SHIPMENT_VIEW"],
    filters: ["account"],
  },
  {
    id: "customerTrend",
    kind: "CUSTOMER_TREND",
    path: "/reports/management/customer-trend",
    permissions: ["SHIPMENT_VIEW"],
    filters: ["account", "onlyInactive", "inactiveDays"],
    toOnly: true,
  },
  {
    id: "priceCompliance",
    kind: "PRICE_COMPLIANCE",
    path: "/reports/management/price-compliance",
    permissions: ["SHIPMENT_VIEW"],
    filters: ["account"],
  },
  {
    id: "customerScorecard",
    kind: "CUSTOMER_SCORECARD",
    path: "/reports/management/customer-scorecard",
    permissions: ["SHIPMENT_VIEW"],
    filters: ["account"],
  },
  {
    id: "vehicleTco",
    kind: "VEHICLE_TCO",
    path: "/reports/management/vehicle-tco",
    permissions: ["FLEET_VIEW"],
    filters: ["vehicle"],
    toOnly: true,
  },
  {
    id: "breakdowns",
    kind: "BREAKDOWNS",
    path: "/reports/management/breakdowns",
    permissions: ["FLEET_VIEW"],
    filters: ["vehicle"],
  },
  {
    id: "fuelReconciliation",
    kind: "FUEL_RECONCILIATION",
    path: "/reports/management/fuel-reconciliation",
    permissions: ["FLEET_VIEW"],
    filters: ["station"],
  },
  {
    id: "fuelDiscount",
    kind: "FUEL_DISCOUNT",
    path: "/reports/management/fuel-discount",
    permissions: ["FLEET_VIEW"],
    filters: ["station"],
  },
  {
    id: "driverLedger",
    kind: "DRIVER_LEDGER",
    path: "/reports/management/driver-ledger",
    permissions: ["FLEET_VIEW"],
    filters: ["driver"],
  },
  {
    id: "perDiemAdvance",
    kind: "PER_DIEM_ADVANCE",
    path: "/reports/management/per-diem-advance",
    permissions: ["FLEET_VIEW", "PAYROLL_VIEW"],
    anyOf: PERSONNEL_FINANCE,
    filters: ["driver"],
  },
  {
    id: "incidents",
    kind: "INCIDENTS",
    path: "/reports/management/incidents",
    permissions: ["FLEET_VIEW"],
    filters: ["vehicle", "driver"],
  },
];
