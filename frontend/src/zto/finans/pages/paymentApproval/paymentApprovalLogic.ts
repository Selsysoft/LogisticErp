import type { BranchTree } from "../../../branch/branchTree";
import type { MissingItem } from "../../../../components/completeness/MissingStatusIcon";
import type { ExportCell } from "../../../export/cells";
import { formatDate, toIsoDate, toNumber } from "../../../format";
import type { PaymentApprovalTab } from "../../navItems";
import { addMonthsIso } from "../fundTransactions/fundTransactionsLogic";

/**
 * Ödeme Onay panosu (P6-Z1, DA 11.2) saf mantığı: ZTO Views/PaymentApproval/Index.cshtml'in durum
 * kartları (:815-894), süzgeç formu (:897-1059), aksiyon düğmeleri (:1062-1158), BANKA → TARİH → HESAP
 * hiyerarşisi (:1202-1435; Blackrose'da İŞ YERİ → TARİH → TALEP) ve hiyerarşik seçim kutuları
 * (:2108-2238, :2351-2427). Veri: GET /finance/approvals (birleşik onay kutusu, P6-B5).
 */

/** Şema `ApprovalItemResponse` kaynak türü; karar 8: ödeme PLANI satırı yok. */
export type ApprovalSource =
  "ADVANCE_REQUEST" | "DRIVER_EXPENSE" | "PAYMENT_REQUEST" | "RISK_LIMIT";

/** ZTO durum adları: Beklemede → Onay Bekliyor → Onaylandı → Talimat Verildi → Tamamlandı / Reddedildi. */
export type ApprovalStatus =
  "PENDING" | "AWAITING_APPROVAL" | "APPROVED" | "INSTRUCTED" | "COMPLETED" | "REJECTED";

/** Şema `ApprovalItemResponse`. */
export interface ApprovalItem {
  sourceType: ApprovalSource;
  sourceId: string;
  referenceNo: string | null;
  status: ApprovalStatus;
  companyId: string | null;
  companyName: string | null;
  branchId: string | null;
  branchName: string | null;
  requestedAt: string | null;
  amount: number | string | null;
  currency: string | null;
  requesterName: string | null;
  subjectName: string | null;
  description: string | null;
  firstApprovedByName: string | null;
  approvedByName: string | null;
  approvedAt: string | null;
  instructedAt: string | null;
  instructionSelf: boolean;
  instructionIbanMasked: string | null;
  instructionHolder: string | null;
  instructionNote: string | null;
  paidByName: string | null;
  paidAt: string | null;
  settlementId: string | null;
  evidenceId: string | null;
  hasReceipt: boolean;
  missing: MissingItem[] | null;
}

/** Şema `ApprovalFacetValueResponse`. */
export interface ApprovalFacetValue {
  value: string;
  label: string;
  count: number;
}

/** Şema `ApprovalFacetResponse`. */
export interface ApprovalFacet {
  field: string;
  values: ApprovalFacetValue[];
  truncated: boolean;
}

export const STATUSES: readonly ApprovalStatus[] = [
  "PENDING",
  "AWAITING_APPROVAL",
  "APPROVED",
  "REJECTED",
  "INSTRUCTED",
  "COMPLETED",
];

export const SOURCES: readonly ApprovalSource[] = [
  "ADVANCE_REQUEST",
  "DRIVER_EXPENSE",
  "PAYMENT_REQUEST",
  "RISK_LIMIT",
];

export type StatusCard = {
  tab: Exclude<PaymentApprovalTab, "all">;
  status: ApprovalStatus;
  className: string;
  icon: string;
  iconClass: string;
};

/** İstatistik kartları (Index.cshtml:815-894) ZTO sırasıyla. */
export const STATUS_CARDS: readonly StatusCard[] = [
  {
    tab: "awaiting",
    status: "PENDING",
    className: "card-awaiting",
    icon: "fa-clock",
    iconClass: "icon-awaiting",
  },
  {
    tab: "pending",
    status: "AWAITING_APPROVAL",
    className: "card-pending",
    icon: "fa-hourglass-half",
    iconClass: "icon-pending",
  },
  {
    tab: "approved",
    status: "APPROVED",
    className: "card-approved",
    icon: "fa-check-circle",
    iconClass: "icon-approved",
  },
  {
    tab: "rejected",
    status: "REJECTED",
    className: "card-rejected",
    icon: "fa-times-circle",
    iconClass: "icon-rejected",
  },
  {
    tab: "ordered",
    status: "INSTRUCTED",
    className: "card-ordered",
    icon: "fa-file-invoice-dollar",
    iconClass: "icon-ordered",
  },
  {
    tab: "completed",
    status: "COMPLETED",
    className: "card-completed",
    icon: "fa-check-double",
    iconClass: "icon-completed",
  },
];

const TABS: readonly PaymentApprovalTab[] = [...STATUS_CARDS.map((c) => c.tab), "all"];

/** `?statusFilter=`; ZTO PaymentApprovalController.Index varsayılanı "pending". */
export function parseTab(value: string | null): PaymentApprovalTab {
  return TABS.find((tab) => tab === value) ?? "pending";
}

function statusOf(tab: PaymentApprovalTab): ApprovalStatus | null {
  return STATUS_CARDS.find((card) => card.tab === tab)?.status ?? null;
}

/** Durum rozeti (Index.cshtml:1356-1363). */
export const STATUS_BADGE: Record<ApprovalStatus, string> = {
  PENDING: "badge-secondary",
  AWAITING_APPROVAL: "badge-warning",
  APPROVED: "badge-success",
  REJECTED: "badge-danger",
  INSTRUCTED: "badge-primary",
  COMPLETED: "badge-secondary",
};

/** Kayıt tipi rozeti (Index.cshtml:1371-1379 kaynak rozetlerinin karşılığı). */
export const SOURCE_BADGE: Record<ApprovalSource, string> = {
  ADVANCE_REQUEST: "badge-info",
  DRIVER_EXPENSE: "badge-warning",
  PAYMENT_REQUEST: "badge-primary",
  RISK_LIMIT: "badge-danger",
};

export type ApprovalFilters = {
  from: string;
  to: string;
  /** Şube (ZTO branchProvinceId) = iş yeri grubu; grupsuzlar `none:<şirket>`. */
  groupId: string;
  /** İş yeri (ZTO workPlaceId). */
  branchId: string;
  sourceType: ApprovalSource | "";
  search: string;
};

/** ZTO varsayılanı: başlangıç bugün −3 ay, bitiş +9 ay. */
export function defaultFilters(today: string): ApprovalFilters {
  return {
    from: addMonthsIso(today, -3),
    to: addMonthsIso(today, 9),
    groupId: "",
    branchId: "",
    sourceType: "",
    search: "",
  };
}

export type Option = { value: string; label: string };

function groupValue(companyId: string | null, groupId: string | null): string {
  return groupId ?? `none:${companyId ?? ""}`;
}

/** Şube seçenekleri (iş yeri grupları, ağaç sırasıyla). */
export function groupOptions(tree: BranchTree | undefined): Option[] {
  return (tree ?? []).flatMap((company) =>
    company.groups.map((group) => ({
      value: groupValue(company.companyId, group.groupId),
      label: group.groupName ?? "",
    })),
  );
}

/** İş yeri seçenekleri; şube seçiliyse yalnız onun iş yerleri (ZTO loadWorkPlacesByBranch). */
export function workPlaceOptions(tree: BranchTree | undefined, groupId: string): Option[] {
  return (tree ?? []).flatMap((company) =>
    company.groups
      .filter((group) => !groupId || groupValue(company.companyId, group.groupId) === groupId)
      .flatMap((group) => group.branches.map((b) => ({ value: b.id, label: b.name }))),
  );
}

/** Sunucuya gidecek iş yerleri: seçili iş yeri, yoksa seçili şubenin iş yerleri, yoksa hepsi ([]). */
export function branchIdsFor(tree: BranchTree | undefined, filters: ApprovalFilters): string[] {
  if (filters.branchId) return [filters.branchId];
  if (!filters.groupId) return [];
  return workPlaceOptions(tree, filters.groupId).map((o) => o.value);
}

export const PAGE_SIZE = 200;

function filterParams(filters: ApprovalFilters, branchIds: string[]): URLSearchParams {
  const params = new URLSearchParams();
  if (filters.sourceType) params.append("sourceType", filters.sourceType);
  for (const id of branchIds) params.append("branchId", id);
  if (filters.from) params.append("from", filters.from);
  if (filters.to) params.append("to", filters.to);
  const search = filters.search.trim();
  if (search) params.append("search", search);
  return params;
}

/** Liste sorgusu; "all" durum süzmez. Eski talep önce (ZTO tarih grupları artan). */
export function listPath(
  filters: ApprovalFilters,
  branchIds: string[],
  tab: PaymentApprovalTab,
  page: number,
): string {
  const params = new URLSearchParams();
  const status = statusOf(tab);
  if (status) params.append("status", status);
  for (const [key, value] of filterParams(filters, branchIds)) params.append(key, value);
  params.append("page", String(page));
  params.append("size", String(PAGE_SIZE));
  params.append("sort", "requestedAt,asc");
  return `/finance/approvals?${params.toString()}`;
}

/** Durum kartlarının sayaçları: aynı süzgeç, durum hariç (sunucu kendi alanını saymaz). */
export function facetPath(filters: ApprovalFilters, branchIds: string[]): string {
  const query = filterParams(filters, branchIds).toString();
  return `/finance/approvals/facets?facet=status${query ? `&${query}` : ""}`;
}

export function statusCounts(facets: ApprovalFacet[] | undefined): Record<ApprovalStatus, number> {
  const counts = Object.fromEntries(STATUSES.map((s) => [s, 0])) as Record<ApprovalStatus, number>;
  const field = facets?.find((f) => f.field === "status");
  for (const value of field?.values ?? []) {
    if (value.value in counts) counts[value.value as ApprovalStatus] = value.count;
  }
  return counts;
}

export function rowKey(item: Pick<ApprovalItem, "sourceType" | "sourceId">): string {
  return `${item.sourceType}:${item.sourceId}`;
}

export type DateGroup = { date: string; rows: ApprovalItem[]; keys: string[] };
export type BranchGroup = {
  key: string;
  branchName: string;
  companyName: string;
  totals: { currency: string; amount: number }[];
  dates: DateGroup[];
  keys: string[];
};

/** İŞ YERİ → TARİH → TALEP (ZTO BANKA → TARİH → HESAP); gelen sıra korunur. */
export function groupRows(rows: readonly ApprovalItem[]): BranchGroup[] {
  const groups = new Map<string, BranchGroup>();
  for (const row of rows) {
    const key = row.branchId ?? "-";
    let group = groups.get(key);
    if (!group) {
      group = {
        key,
        branchName: row.branchName ?? "",
        companyName: row.companyName ?? "",
        totals: [],
        dates: [],
        keys: [],
      };
      groups.set(key, group);
    }
    const date = toIsoDate(row.requestedAt) ?? "";
    let day = group.dates.find((d) => d.date === date);
    if (!day) {
      day = { date, rows: [], keys: [] };
      group.dates.push(day);
    }
    day.rows.push(row);
    day.keys.push(rowKey(row));
    group.keys.push(rowKey(row));
    const currency = row.currency ?? "TRY";
    const total = group.totals.find((t) => t.currency === currency);
    const amount = toNumber(row.amount) ?? 0;
    if (total) total.amount += amount;
    else group.totals.push({ currency, amount });
  }
  return [...groups.values()];
}

const DAY_FORMAT = new Intl.DateTimeFormat("tr-TR", {
  day: "2-digit",
  month: "short",
  year: "numeric",
  timeZone: "UTC",
});

/** Tarih başlığı "dd MMM yyyy" (Index.cshtml:1253). */
export function dayLabel(iso: string): string {
  const [y, m, d] = iso.split("-").map(Number);
  if (!y || !m || !d) return "";
  return DAY_FORMAT.format(new Date(Date.UTC(y, m - 1, d)));
}

export type CheckState = "none" | "some" | "all";

/** Üst seçim kutusu: hiçbiri / bir kısmı (indeterminate) / hepsi (updateDateCheckbox, updateBankCheckbox). */
export function checkState(keys: readonly string[], selected: ReadonlySet<string>): CheckState {
  const count = keys.filter((key) => selected.has(key)).length;
  if (count === 0) return "none";
  return count === keys.length ? "all" : "some";
}

export function toggleKeys(
  selected: ReadonlySet<string>,
  keys: readonly string[],
  on: boolean,
): Set<string> {
  const next = new Set(selected);
  for (const key of keys) {
    if (on) next.add(key);
    else next.delete(key);
  }
  return next;
}

export type ApprovalPermissions = {
  /** FINANCE_APPROVE: onay/ret. */
  approve: boolean;
  /** FINANCE_PAYMENT_CREATE: ödeme talebini onaya gönderme (payment-plans/{id}/submit). */
  sendPlan: boolean;
  /** FLEET_EDIT: avans talebini finansa iletme (advance-requests/{id}/forward). */
  sendAdvance: boolean;
};

/**
 * "Onaya Gönder" (Beklemede → Onay Bekliyor) kaynağın kendi ucuna gider; birleşik kutuda bu geçişin
 * ucu yoktur. Masraf kutuya hep "Onay Bekliyor" düşer.
 */
export function sendPath(item: ApprovalItem): string | null {
  if (item.status !== "PENDING") return null;
  const id = encodeURIComponent(item.sourceId);
  if (item.sourceType === "PAYMENT_REQUEST") return `/finance/payment-plans/${id}/submit`;
  if (item.sourceType === "ADVANCE_REQUEST") return `/fleet/advance-requests/${id}/forward`;
  return null;
}

function canSend(item: ApprovalItem, perms: ApprovalPermissions): boolean {
  if (!sendPath(item)) return false;
  return item.sourceType === "PAYMENT_REQUEST" ? perms.sendPlan : perms.sendAdvance;
}

/** Satır düğmeleri (Index.cshtml:1385-1412). */
export function rowActions(item: ApprovalItem, perms: ApprovalPermissions) {
  const decide = item.status === "AWAITING_APPROVAL" && perms.approve;
  return { send: canSend(item, perms), approve: decide, reject: decide };
}

/** Sekme düğmeleri (Index.cshtml:1085-1111); talimat/ödeme düğmeleri talimat kartında. */
export function tabActions(tab: PaymentApprovalTab, perms: ApprovalPermissions) {
  const decide = tab === "pending" && perms.approve;
  return {
    send: tab === "awaiting" && (perms.sendPlan || perms.sendAdvance),
    approve: decide,
    reject: decide,
  };
}

export type ExcelTexts = {
  status: (status: ApprovalStatus) => string;
  source: (source: ApprovalSource) => string;
};

/** Excel satırı (exportToExcel, Index.cshtml:2612-2652 sütunları; tutar sayı). */
export function excelRow(item: ApprovalItem, texts: ExcelTexts): ExportCell[] {
  return [
    formatDate(item.requestedAt),
    item.referenceNo ?? "",
    item.subjectName ?? "",
    item.requesterName ?? "",
    item.instructionHolder ?? "",
    item.instructionIbanMasked ?? "",
    toNumber(item.amount),
    item.currency ?? "TRY",
    item.description ?? "",
    item.branchName ?? "",
    texts.source(item.sourceType),
    texts.status(item.status),
  ];
}
