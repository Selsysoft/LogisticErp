import { parseDisplayDate } from "../../../components/DateField";

/** Ekstre tablosunun bir satırı: alanlar yazıldığı gibi (metin) tutulur, gönderimde sayıya çevrilir. */
export interface StatementRow {
  key: string;
  plate: string;
  /** ISO tarih ya da boş. */
  date: string;
  liters: string;
  amount: string;
  odometerKm: string;
  receiptNo: string;
  partialFill: boolean;
}

export interface StatementLineBody {
  plate: string;
  date: string;
  liters: number;
  amount: number;
  odometerKm: number | null;
  receiptNo: string | null;
  partialFill: boolean;
}

let counter = 0;

export function emptyRow(): StatementRow {
  counter += 1;
  return {
    key: `row-${counter}`,
    plate: "",
    date: "",
    liters: "",
    amount: "",
    odometerKm: "",
    receiptNo: "",
    partialFill: false,
  };
}

/** Satır hiçbir veri taşımıyor mu (yapıştırmada boş satırın üzerine yazılır). */
export function isBlankRow(row: StatementRow): boolean {
  return !row.plate && !row.date && !row.liters && !row.amount && !row.odometerKm && !row.receiptNo;
}

/**
 * Excel/TR sayısını okur: `1.234,56` (binlik nokta + ondalık virgül), `45,5`, `12.5`. Tek nokta
 * üç haneli gruplarla (`1.200`) binlik ayraç, aksi hâlde ondalık sayılır (`12.5`). Boş ya da bozuk metin `NaN`.
 */
export function parseDecimal(text: string): number {
  const value = text.trim().replace(/\s/g, "");
  if (!/^-?[\d.,]+$/.test(value)) return Number.NaN;
  const lastComma = value.lastIndexOf(",");
  const lastDot = value.lastIndexOf(".");
  let normalized: string;
  if (lastComma >= 0) {
    normalized = value.replace(/\./g, "").replace(",", ".");
  } else if (
    lastDot >= 0 &&
    (value.indexOf(".") !== lastDot || /^-?\d{1,3}(\.\d{3})+$/.test(value))
  ) {
    normalized = value.replace(/\./g, "");
  } else {
    normalized = value;
  }
  const parsed = Number(normalized);
  return Number.isFinite(parsed) ? parsed : Number.NaN;
}

/**
 * Excel'den kopyalanan sekme ayraçlı metni satırlara böler. Sütun sırası: plaka, tarih, litre, tutar,
 * km, fiş no. Başlık satırı (tarihi ve litresi okunamayan ilk satır) ve boş satırlar atlanır; geçersiz
 * tarih boş bırakılır ve satırda hata olarak görünür.
 */
export function parsePastedRows(text: string): StatementRow[] {
  const lines = text.split(/\r\n|\n|\r/).filter((line) => line.trim() !== "");
  const rows: StatementRow[] = [];
  lines.forEach((line, index) => {
    const cells = line.split("\t").map((cell) => cell.trim());
    const [plate = "", date = "", liters = "", amount = "", km = "", receipt = ""] = cells;
    const dateIso = parseDisplayDate(date) ?? "";
    if (index === 0 && !dateIso && Number.isNaN(parseDecimal(liters))) return;
    const kmValue = parseDecimal(km);
    const row = emptyRow();
    rows.push({
      ...row,
      plate: plate.replace(/\s/g, "").toUpperCase(),
      date: dateIso,
      liters,
      amount,
      odometerKm: Number.isNaN(kmValue) ? "" : km,
      receiptNo: receipt,
    });
  });
  return rows;
}

/** Toplam litre ve tutar; okunamayan hücreler 0 sayılır. */
export function rowsTotals(rows: readonly StatementRow[]): { liters: number; amount: number } {
  const sum = (pick: (row: StatementRow) => string) =>
    rows.reduce((total, row) => {
      const value = parseDecimal(pick(row));
      return Number.isNaN(value) ? total : total + value;
    }, 0);
  return { liters: sum((row) => row.liters), amount: sum((row) => row.amount) };
}

/** Önizleme ve kayıt gövdesinin satırları (`FuelStatementLineRequest`). */
export function toRequestLines(rows: readonly StatementRow[]): StatementLineBody[] {
  return rows.map((row) => {
    const km = parseDecimal(row.odometerKm);
    return {
      plate: row.plate.replace(/\s/g, "").toUpperCase(),
      date: row.date,
      liters: parseDecimal(row.liters),
      amount: parseDecimal(row.amount),
      odometerKm: Number.isNaN(km) ? null : km,
      receiptNo: row.receiptNo.trim() === "" ? null : row.receiptNo.trim(),
      partialFill: row.partialFill,
    };
  });
}

/** Sunucu ayrıntıları (`line=N: ileti`) → satır numarası (1'den) → ileti. Diğer ayrıntılar atlanır. */
export function splitErrorDetails(details: readonly string[]): Map<number, string> {
  const result = new Map<number, string>();
  for (const detail of details) {
    const match = /^line=(\d+):\s*(.*)$/.exec(detail);
    if (match) result.set(Number(match[1]), match[2]);
  }
  return result;
}
