import type { CostShareSet, ShareDraft, ShareLine, ShareOptions, ShareParty } from "./types";

/** Satır hatası (çeviri anahtarı `costs.share.error.<kod>`). */
export type ShareRowError =
  | "accountRequired"
  | "driverRequired"
  | "carrierModeRequired"
  | "offsetRequired"
  | "valueInvalid"
  | "duplicate";

/** Takım hatası: toplam masrafa eşit değil, kalan satırı birden çok, dağıtım masrafı aşıyor. */
export type ShareSumError = "mismatch" | "multipleOpen" | "exceeds";

export interface ShareEvaluation {
  /** Satır başına hesaplanan tutar (geçersiz değerde `null`). */
  amounts: (number | null)[];
  allocated: number;
  /** Masraf − dağıtılan; kalan satırı varsa 0. */
  remaining: number;
  errors: Record<string, ShareRowError>;
  sumError: ShareSumError | null;
  valid: boolean;
}

let sequence = 0;

/** Yeni boş satır; kimlik yalnız React anahtarıdır. */
export function newDraft(party: ShareParty): ShareDraft {
  sequence += 1;
  return {
    key: `pay-${sequence}`,
    party,
    accountId: "",
    driverId: "",
    basis: "AMOUNT",
    value: "",
    carrierMode: "",
    offsetCostId: "",
  };
}

const round2 = (value: number) => Math.round(value * 100) / 100;

/** "1.250,50" değil, "1250,50" / "1250.50" biçimi kabul edilir (`FormDialog` tutar kuralı). */
const DECIMAL = /^\d+([.,]\d{1,4})?$/;

export function parseDecimal(text: string): number | null {
  const value = text.trim();
  return DECIMAL.test(value) ? Number(value.replace(",", ".")) : null;
}

function rowError(row: ShareDraft, hasShipment: boolean): ShareRowError | null {
  if (row.party === "CUSTOMER" && !row.accountId && !hasShipment) return "accountRequired";
  if (row.party === "DRIVER" && !row.driverId) return "driverRequired";
  if (row.party === "SUBCONTRACTOR") {
    if (!row.accountId) return "accountRequired";
    if (!row.carrierMode) return "carrierModeRequired";
    if (row.carrierMode === "DEDUCT" && !row.offsetCostId) return "offsetRequired";
  }
  if (row.value.trim() !== "") {
    const value = parseDecimal(row.value);
    if (value === null || value <= 0 || (row.basis === "PERCENT" && value > 100)) {
      return "valueInvalid";
    }
  }
  return null;
}

/**
 * Pay takımını sunucu kuralıyla (P4b-B4) değerlendirir: en çok bir satır değersiz olabilir ve kalan
 * tutarı alır; yüzde 2 haneye yuvarlanır, yuvarlama farkı yüzdeli pay başına 0,01'e kadar kabul
 * edilir (sunucu farkı "bize ait"e ya da son yüzdeli paya yazar); aksi hâlde Σ pay = masraf.
 */
export function evaluateShares(
  total: number,
  rows: ShareDraft[],
  { hasShipment }: { hasShipment: boolean },
): ShareEvaluation {
  const errors: Record<string, ShareRowError> = {};
  const seen = new Set<string>();
  const amounts: (number | null)[] = [];
  let fixed = 0;
  let openIndex = -1;
  let openCount = 0;
  let percentRows = 0;
  rows.forEach((row, index) => {
    const error = rowError(row, hasShipment);
    const identity = `${row.party}:${row.party === "DRIVER" ? row.driverId : row.accountId}`;
    if (error) {
      errors[row.key] = error;
    } else if (seen.has(identity)) {
      errors[row.key] = "duplicate";
    }
    seen.add(identity);
    if (row.value.trim() === "") {
      openCount += 1;
      openIndex = index;
      amounts.push(null);
      return;
    }
    const value = parseDecimal(row.value);
    if (value === null || errors[row.key] === "valueInvalid") {
      amounts.push(null);
      return;
    }
    const amount = row.basis === "PERCENT" ? round2((total * value) / 100) : round2(value);
    if (row.basis === "PERCENT") percentRows += 1;
    fixed = round2(fixed + amount);
    amounts.push(amount);
  });

  let sumError: ShareSumError | null = null;
  let remaining = round2(total - fixed);
  if (rows.length === 0) {
    remaining = 0;
  } else if (openCount > 1) {
    sumError = "multipleOpen";
  } else if (openCount === 1) {
    if (remaining <= 0) {
      sumError = "exceeds";
    } else {
      amounts[openIndex] = remaining;
      remaining = 0;
    }
  } else if (Math.abs(remaining) > round2(0.01 * percentRows) + 1e-9) {
    sumError = remaining < 0 ? "exceeds" : "mismatch";
  }
  const allocated = round2(amounts.reduce<number>((sum, amount) => sum + (amount ?? 0), 0));
  return {
    amounts,
    allocated,
    remaining,
    errors,
    sumError,
    valid: sumError === null && Object.keys(errors).length === 0,
  };
}

/** Düzenleyici satırlarını `PUT /costs/shares` gövdesine çevirir. */
export function shareLinesOf(rows: ShareDraft[]): ShareLine[] {
  return rows.map((row) => {
    const line: ShareLine = { party: row.party };
    if (row.party === "CUSTOMER" || row.party === "SUBCONTRACTOR") {
      line.accountId = row.accountId || null;
    }
    if (row.party === "DRIVER") line.driverId = row.driverId;
    const value = row.value.trim().replace(",", ".");
    if (value !== "") {
      if (row.basis === "PERCENT") line.percent = value;
      else line.amount = value;
    }
    if (row.party === "SUBCONTRACTOR") {
      line.carrierMode = row.carrierMode || null;
      if (row.carrierMode === "DEDUCT") line.offsetCostId = row.offsetCostId || null;
    }
    return line;
  });
}

/** Kayıtlı payları düzenleyici satırlarına çevirir (sürücü payında cari → sürücü). */
export function draftsOf(set: CostShareSet, drivers: ShareOptions["drivers"]): ShareDraft[] {
  return set.shares.map((share) => {
    const row = newDraft(share.party);
    const driver =
      share.party === "DRIVER" ? drivers.find((item) => item.accountId === share.accountId) : null;
    return {
      ...row,
      accountId: share.party === "DRIVER" || share.party === "OURS" ? "" : (share.accountId ?? ""),
      driverId: driver?.id ?? "",
      basis: share.basis,
      value: share.basis === "PERCENT" ? (share.percent ?? "") : share.money.amount,
      carrierMode: share.carrierMode ?? "",
      offsetCostId: share.offsetCostId ?? "",
      status: share.status,
    };
  });
}
