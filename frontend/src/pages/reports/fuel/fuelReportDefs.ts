import { col, ExtReportDef, MONEY } from "../ext/extTypes";

/** Yakıt sekmesi: R.31 yakıt alım dökümü, R.32 tüketim ve fiyat. */
export const FUEL_REPORTS: ExtReportDef[] = [
  {
    id: "fuelPurchases",
    path: "/reports/fleet/fuel-purchases",
    rowsPath: "rows",
    permissions: ["FLEET_VIEW"],
    filters: [{ type: "period", branch: true }, { type: "vehicle" }, { type: "station" }],
    exportPath: "/reports/fleet/export",
    exportParams: { report: "FUEL_PURCHASES" },
    columns: [
      col("date", "date"),
      col("plate", "text"),
      col("station", "text"),
      col("liters", "decimal", { total: true }),
      col("amountTl", "money", MONEY),
      col("netTl", "money", MONEY),
      col("tlPerLiter", "money", { financial: true }),
      col("paymentMethod", "enum", { enumPrefix: "paymentMethod" }),
      col("receiptNo", "text"),
      col("odometerKm", "decimal"),
    ],
  },
  {
    id: "fuelConsumption",
    path: "/reports/fleet/fuel-consumption",
    rowsPath: "rows",
    permissions: ["FLEET_VIEW"],
    filters: [{ type: "period", branch: true }, { type: "vehicle" }],
    exportPath: "/reports/fleet/export",
    exportParams: { report: "FUEL_CONSUMPTION" },
    columns: [
      col("plate", "text"),
      col("km", "decimal", { total: true }),
      col("liters", "decimal", { total: true }),
      col("litersPer100Km", "decimal"),
      col("amountTl", "money", MONEY),
      col("tlPerLiter", "money", { financial: true }),
      col("tlPerKm", "money", { financial: true }),
    ],
  },
];
