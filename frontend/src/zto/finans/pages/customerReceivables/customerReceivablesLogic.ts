import type { CustomerReceivableRow } from "../../../../pages/finance/customerReceivablesApi";

export type ReceivableTotals = {
  currency: string;
  receivable: number;
  collection: number;
  net: number;
};

const round2 = (value: number) => Math.round(value * 100) / 100;

/**
 * ZTO footerCallback (AccountCredits/Index.cshtml): Toplam Tutar, Tahsilatlar ve Net Alacak para
 * birimi başına toplanır; para birimleri alfabetik.
 */
export function totalsByCurrency(rows: readonly CustomerReceivableRow[]): ReceivableTotals[] {
  const map = new Map<string, ReceivableTotals>();
  for (const row of rows) {
    const t = map.get(row.currency) ?? {
      currency: row.currency,
      receivable: 0,
      collection: 0,
      net: 0,
    };
    t.receivable = round2(t.receivable + row.receivableTotal);
    t.collection = round2(t.collection + row.collectionTotal);
    t.net = round2(t.net + row.netAmount);
    map.set(row.currency, t);
  }
  return [...map.values()].sort((a, b) => a.currency.localeCompare(b.currency));
}

/** Kayıt Sayısı sütun toplamı. */
export function totalRecords(rows: readonly CustomerReceivableRow[]): number {
  return rows.reduce((sum, row) => sum + row.recordCount, 0);
}

/** Net Alacak rengi (ZTO): pozitif text-danger, negatif text-warning, sıfır text-muted. */
export function netClass(amount: number): "text-danger" | "text-warning" | "text-muted" {
  return amount > 0 ? "text-danger" : amount < 0 ? "text-warning" : "text-muted";
}

/** Satır kimliği: cari × para birimi. */
export function rowId(row: Pick<CustomerReceivableRow, "accountId" | "currency">): string {
  return `${row.accountId}:${row.currency}`;
}
