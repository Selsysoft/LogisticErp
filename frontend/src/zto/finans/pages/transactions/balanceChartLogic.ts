import type {
  AccountTransactionRow,
  AccountTransferHistoryRow,
  BalanceBreakdownRow,
  TransactionKind,
} from "../../../../pages/finance/types";
import { kindTotals } from "./transactionsLogic";

/** "Son 30 Hareket - Bakiye Grafiği" (ZTO transactions.js `lastCount`). */
export const BALANCE_CHART_LIMIT = 30;

export type BalancePoint = {
  id: string;
  /** ZTO x ekseni etiketi "AA YY". */
  label: string;
  balance: number;
  kind: TransactionKind;
  amount: number;
};

/**
 * Grafiğin noktaları: en yeni {@link BALANCE_CHART_LIMIT} hareket (satırlar sunucu sırasıyla en yeni
 * önce gelir), soldan sağa kronolojik. Bakiye tablodaki yürüyen bakiyedir (`runningBalances`).
 */
export function lastBalanceSeries(
  rows: readonly AccountTransactionRow[],
  balances: ReadonlyMap<string, number>,
): { points: BalancePoint[] } {
  const points = rows
    .slice(0, BALANCE_CHART_LIMIT)
    .reverse()
    .map((row) => {
      const [year, month] = row.transactionDate.split("-");
      return {
        id: row.id,
        label: `${month} ${year.slice(2)}`,
        balance: Number((balances.get(row.id) ?? 0).toFixed(2)),
        kind: row.kind,
        amount: row.amount,
      };
    });
  return { points };
}

/**
 * ZTO iki renkli çizgi: yeşil (≥ 0, "Borçlu Durumda") ve turuncu (< 0, "Alacaklı Durumda") diziler;
 * işaret değişiminde komşu iki nokta iki diziye de yazılır ki çizgi kopmasın.
 */
export function splitBySign(values: readonly number[]): {
  positive: Array<number | null>;
  negative: Array<number | null>;
} {
  const positive = values.map((v) => (v >= 0 ? v : null));
  const negative = values.map((v) => (v < 0 ? v : null));
  for (let i = 1; i < values.length; i++) {
    const prev = values[i - 1];
    const curr = values[i];
    if ((prev >= 0 && curr < 0) || (prev < 0 && curr >= 0)) {
      positive[i] = curr;
      positive[i - 1] = prev;
      negative[i] = curr;
      negative[i - 1] = prev;
    }
  }
  return { positive, negative };
}

const POINT_COLORS: Record<TransactionKind, string> = {
  DEBT: "#dc3545",
  PAYMENT: "#198754",
  RECEIVABLE: "#0d6efd",
  COLLECTION: "#fd7e14",
};

/** ZTO `pointColorByType`: Borç kırmızı, Ödeme yeşil, Alacak mavi, Tahsilat turuncu. */
export function pointColor(kind: TransactionKind): string {
  return POINT_COLORS[kind];
}

/** Sağ eksen etiketi (ZTO): 1.5M, 12.3K, 950. */
export function balanceTick(value: number): string {
  const abs = Math.abs(value);
  if (abs >= 1_000_000) return `${(value / 1_000_000).toFixed(1).replace(/\.0$/, "")}M`;
  if (abs >= 1000) return `${(value / 1000).toFixed(1).replace(/\.0$/, "")}K`;
  return String(Math.round(value));
}

/** Eksen sınırı: en küçük/büyük ± %10 (düz seride 5000). */
export function yBounds(values: readonly number[]): { min: number; max: number } {
  if (values.length === 0) return { min: -5000, max: 5000 };
  const min = Math.min(...values);
  const max = Math.max(...values);
  const pad = (max - min) * 0.1 || 5000;
  return { min: min - pad, max: max + pad };
}

/**
 * Devir öncesi bakiye (ZTO GetDevirBalances `preBalance`): her sezonun kendi devrinden önceki
 * ("BEFORE") bakiyesi, seçili para biriminde. Yanıtı gelmemiş sezon haritada yoktur.
 */
export function preBalances(
  seasons: ReadonlyArray<{ id: string; rows: readonly BalanceBreakdownRow[] | undefined }>,
  currency: string,
): Map<string, number> {
  const map = new Map<string, number>();
  for (const season of seasons) {
    if (season.rows) map.set(season.id, kindTotals(season.rows, currency, "BEFORE").balance);
  }
  return map;
}

/**
 * Taşınan (gelen) satırın kaynak cari kodu: taşıma satırı kimliği (gelen hareketin `sourceId`'si) →
 * kaynak carinin kodu. Yalnız bu cariye gelen taşımalar.
 */
export function transferSourceCodes(
  history: readonly AccountTransferHistoryRow[] | undefined,
  accountId: string,
): Map<string, string> {
  const map = new Map<string, string>();
  for (const row of history ?? []) {
    if (row.toAccountId === accountId) map.set(row.lineId, row.fromAccountCode);
  }
  return map;
}
