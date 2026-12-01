import type { AccountBankAccount } from "../../../../pages/finance/types";
import { toNumber } from "../../../format";
import type { PaymentApprovalTab } from "../../navItems";
import type { ApprovalItem } from "./paymentApprovalLogic";

/**
 * Ödeme Onay talimat ve ödeme akışı (P6-Z2, DA 11.2/11.1) saf mantığı: ZTO
 * Views/PaymentApproval/Index.cshtml "Bankaya Talimat Ver" (#orderDetailModal :1468-1599,
 * bulkGiveOrder :2489-2568, IBAN seçimi :3159-3626, confirmBulkOrder :3850-4029) ve "Ödemeyi Kaydet"
 * (bulkSaveInstructionPayments :3047-3126). Uçlar: POST /finance/approvals/{tür}/{id}/instruct|pay,
 * dekont POST /files?ownerType=PAYMENT_EVIDENCE.
 */

export type FlowPermissions = {
  /** FINANCE_APPROVE: talimat (instruct ucu). */
  approve: boolean;
  /** FINANCE_PAYMENT_CREATE: ödeme ve dekont. */
  pay: boolean;
};

/** Satır düğmeleri: Talimat Ver, Ödemeyi Kaydet, Talimat Detayı. */
export function followUpActions(item: ApprovalItem, perms: FlowPermissions) {
  // Risk limiti onayı para hareketi değildir: talimat, ödeme ve talimat detayı yok.
  if (item.sourceType === "RISK_LIMIT") return { instruct: false, pay: false, detail: false };
  const approved = item.status === "APPROVED";
  return {
    instruct: approved && perms.approve,
    pay: (approved || item.status === "INSTRUCTED") && perms.pay,
    detail: item.status === "INSTRUCTED" || item.status === "COMPLETED",
  };
}

/** Sekme düğmeleri (Index.cshtml:1113-1143): Onaylanan → Talimat Ver; Talimat Verilen → Ödemeyi Kaydet. */
export function tabFollowUps(tab: PaymentApprovalTab, perms: FlowPermissions) {
  return {
    instruct: tab === "approved" && perms.approve,
    pay: (tab === "approved" || tab === "ordered") && perms.pay,
  };
}

export function itemPath(item: ApprovalItem, action: "instruct" | "pay"): string {
  return `/finance/approvals/${item.sourceType}/${encodeURIComponent(item.sourceId)}/${action}`;
}

/** ZTO "tek bir bankadan" kuralının karşılığı: seçim tek iş yerinden olmalı. */
export function singleWorkPlace(items: readonly ApprovalItem[]): boolean {
  return new Set(items.map((item) => item.branchId ?? "-")).size <= 1;
}

export function totalsByCurrency(
  items: readonly ApprovalItem[],
): { currency: string; amount: number }[] {
  const totals: { currency: string; amount: number }[] = [];
  for (const item of items) {
    const currency = item.currency ?? "TRY";
    const amount = toNumber(item.amount) ?? 0;
    const total = totals.find((t) => t.currency === currency);
    if (total) total.amount += amount;
    else totals.push({ currency, amount });
  }
  return totals;
}

export function mixedCurrencies(items: readonly ApprovalItem[]): boolean {
  return new Set(items.map((item) => item.currency ?? "TRY")).size > 1;
}

// --- IBAN

export function compactIban(value: string): string {
  return value.replace(/\s/g, "").toUpperCase();
}

/** TR00 0000 0000 … (ZTO `replace(/(.{4})/g, '$1 ')`). */
export function formatIban(value: string): string {
  return compactIban(value)
    .replace(/(.{4})/g, "$1 ")
    .trim();
}

/** ZTO confirmBulkOrder: "TR" ile başlar ve en az 26 karakter; tam doğrulama sunucuda (IBAN_INVALID). */
export function ibanLooksValid(value: string): boolean {
  const iban = compactIban(value);
  return iban.startsWith("TR") && iban.length >= 26;
}

/** Kayıtlı alıcı hesapları (ZTO GetBankAccountsByReference): talep sahibi adı + para birimi. */
export function bankAccountsPath(search: string, currency: string | null): string {
  const params = new URLSearchParams();
  const q = search.trim();
  if (q) params.append("q", q);
  if (currency) params.append("currency", currency);
  params.append("active", "true");
  params.append("page", "0");
  params.append("size", "50");
  return `/finance/bank-accounts?${params.toString()}`;
}

/** ZTO `.iban-search-input` süzgeci: IBAN (boşluksuz), banka, şube, hesap sahibi, açıklama. */
export function filterBankAccounts(
  list: readonly AccountBankAccount[],
  term: string,
): AccountBankAccount[] {
  const needle = term.toLowerCase().replace(/\s/g, "");
  return list.filter((account) => {
    if (!account.iban) return false;
    if (!needle) return true;
    const text = [
      account.iban.replace(/\s/g, ""),
      account.bankName,
      account.branchName,
      account.holderName,
      account.description,
    ]
      .map((part) => (part ?? "").toLowerCase().replace(/\s/g, ""))
      .join(" ");
    return text.includes(needle);
  });
}

// --- talimat satırı

export type InstructionRow = {
  /** "list": kayıtlı hesaptan seçim; "manual": "Kendim Girmek İstiyorum". */
  mode: "list" | "manual";
  iban: string;
  holder: string;
  bank: string;
  branch: string;
  /** Excel'deki ÖDEME TARİHİ (ZTO .payment-date). */
  date: string;
  note: string;
};

export function initialInstruction(item: ApprovalItem, today: string): InstructionRow {
  return {
    mode: "list",
    iban: "",
    holder: "",
    bank: "",
    branch: "",
    date: today,
    note: item.description ?? "",
  };
}

export type InstructionErrors = {
  iban?: "required" | "invalid";
  note?: "required";
  date?: "required";
};

export function instructionErrors(row: InstructionRow): InstructionErrors {
  const errors: InstructionErrors = {};
  if (!row.iban.trim()) errors.iban = "required";
  else if (row.mode === "manual" && !ibanLooksValid(row.iban)) errors.iban = "invalid";
  if (!row.note.trim()) errors.note = "required";
  if (!row.date) errors.date = "required";
  return errors;
}

export function instructionBody(row: InstructionRow) {
  return {
    iban: compactIban(row.iban),
    holder: row.holder.trim() || undefined,
    note: row.note.trim(),
    self: false,
  };
}

// --- ödeme formu

export type PayForm = {
  fundId: string;
  date: string;
  rate: string;
  note: string;
  file: File | null;
};

export type PayErrors = { fund?: "required"; date?: "required"; rate?: "invalid" };

/** Boş → null (sunucu günlük kuru kullanır); geçersiz → NaN. */
export function parseRate(value: string): number | null {
  const text = value.trim();
  if (!text) return null;
  return /^\d+([.,]\d+)?$/.test(text) ? Number(text.replace(",", ".")) : Number.NaN;
}

export function payErrors(form: PayForm): PayErrors {
  const errors: PayErrors = {};
  if (!form.fundId) errors.fund = "required";
  if (!form.date) errors.date = "required";
  const rate = parseRate(form.rate);
  if (rate !== null && !(rate > 0)) errors.rate = "invalid";
  return errors;
}

export function payBody(form: PayForm) {
  return {
    fundAccountId: form.fundId,
    date: form.date,
    exchangeRate: parseRate(form.rate) ?? undefined,
    note: form.note.trim() || undefined,
  };
}

/** Çapraz kur: talebin para birimi seçilen banka/kasanınkinden farklı. */
export function needsRate(
  items: readonly ApprovalItem[],
  fund: { currency: string } | null | undefined,
): boolean {
  if (!fund) return false;
  return items.some((item) => (item.currency ?? fund.currency) !== fund.currency);
}

// --- hata

export type ErrorInfo = { status: number; code: string; message: string; details: string[] };

/** ApiError (ve testteki benzeri) gövdesinden kod, ileti ve uyarı satırları. */
export function errorInfo(error: unknown, fallback: string): ErrorInfo {
  if (!(error instanceof Error)) return { status: 0, code: "", message: fallback, details: [] };
  const { status, body } = error as Error & {
    status?: number;
    body?: { code?: string; details?: string[] };
  };
  return {
    status: status ?? 0,
    code: body?.code ?? "",
    message: error.message || fallback,
    details: body?.details ?? [],
  };
}
