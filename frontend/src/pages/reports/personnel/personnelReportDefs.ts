import { col, ExtReportDef } from "../ext/extTypes";

const PAY = { permission: "PAYROLL_VIEW" } as const;
const REVENUE = { financial: true, total: true } as const;
const PAY_TOTAL = { ...PAY, total: true } as const;

/**
 * Personel sekmesi (P11-F5, R.41): maaş performansı. Ciro/kâr FINANCIAL_VIEW, ücret sütunları
 * PAYROLL_VIEW ister; sunucu yetkisiz alanı null gönderir, ekran sütunu hiç çizmez. Tutarlar TL.
 */
export const PERSONNEL_EXT_REPORTS: ExtReportDef[] = [
  {
    id: "salaryPerformance",
    path: "/personnel/performance",
    rowsPath: "rows",
    permissions: ["PERSONNEL_VIEW"],
    reportView: false,
    filters: [{ type: "period", branch: true }],
    columns: [
      col("fullName", "text"),
      col("trips", "int", { total: true }),
      col("km", "decimal", { total: true }),
      col("revenueTl", "money", REVENUE),
      col("marginTl", "money", REVENUE),
      col("salaryTl", "money", PAY_TOTAL),
      col("bonusTl", "money", PAY_TOTAL),
      col("perDiemTl", "money", PAY_TOTAL),
      col("totalPayTl", "money", PAY_TOTAL),
      col("payPerTripTl", "money", PAY),
      col("payPerKmTl", "money", PAY),
      col("payPercentOfRevenue", "decimal", { ...PAY, financial: true }),
    ],
  },
];
