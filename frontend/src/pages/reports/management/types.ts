/** P11-B56 yönetim raporlarının ortak yanıtı (backend `ReportGridResponse`). */
export interface ReportGridColumn {
  id: string;
  label: string;
  /** text, number, money, percent ya da date. */
  type: string;
}

export interface ReportGrid {
  report: string;
  title: string;
  period: string;
  columns: ReportGridColumn[];
  /** Hücreler sütun sırasıyla; tarih ISO metni, boş değer null. */
  rows: (string | number | null)[][];
  totals: (string | number | null)[] | null;
  notes: string[];
}
