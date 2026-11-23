import {
  keepPreviousData,
  useInfiniteQuery,
  useQuery,
  useQueryClient,
} from "@tanstack/react-query";
import { CSSProperties, useEffect, useMemo, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import { apiGet, apiRequest } from "../../../../api/client";
import { useCan } from "../../../../pages/finance/common";
import type { Page } from "../../../../pages/finance/types";
import { useBranchTree } from "../../../branch/branchTree";
import {
  ZtoAccessDenied,
  ZtoConfirmModal,
  exportExcel,
  formatMoney,
  useZtoSnackbar,
} from "../../../components";
import {
  ZTO_FINANS_BASE,
  ZTO_SLUGS,
  paymentApprovalPath,
  type PaymentApprovalTab,
} from "../../navItems";
import { useZtoRootClass } from "../../ZtoRootClassContext";
import { todayIso } from "../fundTransactions/fundTransactionsLogic";
import { ApprovalNotesModal, type NotesKind } from "./ApprovalNotesModal";
import { ApprovalPayModal } from "./ApprovalPayModal";
import { InstructionDetailModal } from "./InstructionDetailModal";
import { InstructionModal } from "./InstructionModal";
import {
  SOURCES,
  SOURCE_BADGE,
  STATUS_BADGE,
  STATUS_CARDS,
  branchIdsFor,
  checkState,
  dayLabel,
  defaultFilters,
  excelRow,
  facetPath,
  groupOptions,
  groupRows,
  listPath,
  parseTab,
  rowActions,
  rowKey,
  sendPath,
  statusCounts,
  tabActions,
  toggleKeys,
  workPlaceOptions,
  type ApprovalFacet,
  type ApprovalFilters,
  type ApprovalItem,
  type ApprovalPermissions,
  type ApprovalSource,
  type ApprovalStatus,
  type CheckState,
} from "./paymentApprovalLogic";
import {
  followUpActions,
  singleWorkPlace,
  tabFollowUps,
  type FlowPermissions,
} from "./paymentFlowLogic";

// Index.cshtml satır içi stilleri (ZTO görünümü birebir; ZTO ekranları tema belirteci dışında).
const TITLE: CSSProperties = { fontSize: 15, color: "#1e293b" };
const CRUMB_ACTIVE: CSSProperties = { color: "#3b82f6" };
const FILTER_CARD: CSSProperties = { borderRadius: 4 };
const LABEL_11: CSSProperties = { fontSize: 11 };
const LABEL_10: CSSProperties = { fontSize: 10 };
const ICON_11: CSSProperties = { fontSize: 11 };
const ICON_9: CSSProperties = { fontSize: 9 };
const ICON_10: CSSProperties = { fontSize: 10 };
const DATE_FIELD: CSSProperties = { fontSize: 11, padding: "4px 8px" };
const SELECT_FIELD: CSSProperties = { fontSize: 10, padding: "4px 8px" };
const FILTER_BTN: CSSProperties = { fontSize: 11, padding: "4px 12px", marginTop: 18 };
const CLEAR_BTN: CSSProperties = { fontSize: 11, padding: "4px 12px" };
const LIST_TITLE: CSSProperties = { color: "#475569", fontSize: 12 };
const ACTION_BTN: CSSProperties = { fontSize: 10, padding: "4px 10px" };
const STAT_BUTTON: CSSProperties = {
  display: "block",
  width: "100%",
  padding: 0,
  textAlign: "left",
  font: "inherit",
};
const EMPTY_CARD: CSSProperties = { borderRadius: 4 };
const EMPTY_TEXT: CSSProperties = { fontSize: 12 };
const GROUP_CARD: CSSProperties = { borderRadius: 4, boxShadow: "0 1px 4px rgba(0,0,0,0.05)" };
const GROUP_HEADER: CSSProperties = {
  background: "linear-gradient(135deg, #1e40af, #1e3a8a)",
  color: "white",
  borderRadius: "4px 4px 0 0",
  padding: "8px 12px",
};
const GROUP_CHECK: CSSProperties = { width: 16, height: 16, cursor: "pointer" };
const GROUP_TITLE: CSSProperties = { fontSize: 12 };
const TOTAL_LABEL: CSSProperties = { fontSize: 10, opacity: 0.9 };
const TOTAL_VALUE: CSSProperties = { fontSize: 13 };
const DATE_BAR: CSSProperties = { background: "#f8fafc" };
const DATE_CHECK: CSSProperties = { width: 14, height: 14, cursor: "pointer" };
const DATE_TITLE: CSSProperties = { fontSize: 11 };
const DATE_BADGE: CSSProperties = { fontSize: 8, padding: "2px 5px" };
const THEAD: CSSProperties = { background: "#f1f5f9" };
const W30: CSSProperties = { width: 30 };
const W200: CSSProperties = { width: 200 };
const W150: CSSProperties = { width: 150 };
const W100: CSSProperties = { width: 100 };
const W90: CSSProperties = { width: 90 };
const CODE: CSSProperties = { color: "#1e40af", fontSize: 11 };
const SMALL_9: CSSProperties = { fontSize: 9 };
const STRONG_11: CSSProperties = { fontSize: 11 };
const DESC_CELL: CSSProperties = { fontSize: 9, maxWidth: 150 };
const BADGE_10: CSSProperties = { fontSize: 10 };
const DASH: CSSProperties = { fontSize: 11 };
const PEOPLE: CSSProperties = { fontSize: 9 };

const NONE: ApprovalItem[] = [];

/** Sekme → başarıdan sonra gidilecek sekme (ZTO redirectToStatus). */
const AFTER: Record<"send" | "approve" | "reject", PaymentApprovalTab> = {
  send: "pending",
  approve: "approved",
  reject: "rejected",
};

type Action = "send" | "approve" | "reject";
type FollowUp = { kind: "instruct" | "pay"; items: ApprovalItem[] };
type Pending = { action: Action; items: ApprovalItem[]; note: string };

/**
 * Ödeme Onay Yönetimi (P6-Z1, DA 11.2) — ZTO Views/PaymentApproval/Index.cshtml liste bölümü birebir:
 * başlık (:784-812), durum kartları (:815-894), süzgeç (:897-1059), aksiyon düğmeleri (:1062-1158),
 * hiyerarşik tablo (:1202-1435), not ve onay modalları (:1438-1466, :1602-1627). Talimat ve ödeme
 * (orderDetailModal, instructionProcessModal) talimat/ödeme kartındadır.
 */
export function PaymentApprovalPage() {
  useZtoRootClass("zto-page-payment-approval");
  const approve = useCan("FINANCE_APPROVE");
  const pay = useCan("FINANCE_PAYMENT_CREATE");
  const fleet = useCan("FLEET_EDIT");
  const perms = useMemo<ApprovalPermissions>(
    () => ({ approve, sendPlan: pay, sendAdvance: fleet }),
    [approve, pay, fleet],
  );
  // Okuma: FINANCE_APPROVE ya da FINANCE_PAYMENT_CREATE (ApprovalInboxController READ).
  const flow = useMemo<FlowPermissions>(() => ({ approve, pay }), [approve, pay]);
  if (!approve && !pay) return <ZtoAccessDenied />;
  return <PaymentApprovalBoard perms={perms} flow={flow} />;
}

function PaymentApprovalBoard({
  perms,
  flow,
}: {
  perms: ApprovalPermissions;
  flow: FlowPermissions;
}) {
  const { t } = useTranslation("ztoFinans");
  const p = (key: string, options?: Record<string, unknown>) =>
    t(`paymentApproval.${key}`, options ?? {});
  const navigate = useNavigate();
  const client = useQueryClient();
  const snackbar = useZtoSnackbar();
  const [params] = useSearchParams();
  const tab = parseTab(params.get("statusFilter"));
  const [initial] = useState(() => defaultFilters(todayIso()));
  const [draft, setDraft] = useState<ApprovalFilters>(initial);
  const [applied, setApplied] = useState<ApprovalFilters>(initial);
  const [selected, setSelected] = useState<Set<string>>(() => new Set());
  const [notes, setNotes] = useState<{ kind: NotesKind; items: ApprovalItem[] } | null>(null);
  const [pending, setPending] = useState<Pending | null>(null);
  const [followUp, setFollowUp] = useState<FollowUp | null>(null);
  const [detail, setDetail] = useState<ApprovalItem | null>(null);

  const tree = useBranchTree();
  const branchIds = useMemo(() => branchIdsFor(tree.data, applied), [tree.data, applied]);

  const list = useInfiniteQuery({
    queryKey: ["zto-approvals", tab, applied, branchIds],
    queryFn: ({ pageParam }) =>
      apiGet<Page<ApprovalItem>>(listPath(applied, branchIds, tab, pageParam)),
    initialPageParam: 0,
    getNextPageParam: (last) => (last.page + 1 < last.totalPages ? last.page + 1 : undefined),
    placeholderData: keepPreviousData,
  });
  const facets = useQuery({
    queryKey: ["zto-approvals-facets", applied, branchIds],
    queryFn: () => apiGet<ApprovalFacet[]>(facetPath(applied, branchIds)),
    placeholderData: keepPreviousData,
  });

  const rows = useMemo(() => list.data?.pages.flatMap((page) => page.content) ?? [], [list.data]);
  const total = list.data?.pages[0]?.totalElements ?? 0;
  const groups = useMemo(() => groupRows(rows), [rows]);
  const counts = statusCounts(facets.data);
  const byKey = useMemo(() => new Map(rows.map((row) => [rowKey(row), row])), [rows]);
  const selectedItems = [...selected].flatMap((key) => byKey.get(key) ?? []);
  const bulk = tabActions(tab, perms);
  const next = tabFollowUps(tab, flow);

  // Sekme ya da süzgeç değişince seçim temizlenir (ZTO sayfa yeniden yüklenir).
  useEffect(() => setSelected(new Set()), [tab, applied]);

  const statusLabel = (status: ApprovalStatus) => p(`status.${status}`);
  const sourceLabel = (source: ApprovalSource) => p(`source.${source}`);

  const goTab = (next: PaymentApprovalTab) => navigate(paymentApprovalPath(next));

  const update = (patch: Partial<ApprovalFilters>) => setDraft((d) => ({ ...d, ...patch }));
  const clear = () => {
    setDraft(initial);
    setApplied(initial);
  };

  const requireSelection = (items: ApprovalItem[]) => {
    if (items.length === 0) {
      snackbar.show(p("result.selectOne"), "warning");
      return false;
    }
    return true;
  };

  const startBulk = (action: Action) => {
    const items =
      action === "send"
        ? selectedItems.filter((item) => rowActions(item, perms).send)
        : selectedItems.filter((item) => rowActions(item, perms).approve);
    if (!requireSelection(items)) return;
    if (action === "reject") setNotes({ kind: "reject", items });
    else setPending({ action, items, note: "" });
  };

  const execute = async ({ action, items, note }: Pending) => {
    let ok = 0;
    let firstError = "";
    for (const item of items) {
      try {
        if (action === "send") {
          await apiRequest("POST", sendPath(item)!);
        } else {
          const path = `/finance/approvals/${item.sourceType}/${encodeURIComponent(item.sourceId)}/${action}`;
          await apiRequest("POST", path, action === "reject" ? { reason: note } : { note });
        }
        ok += 1;
      } catch (error) {
        firstError ||= error instanceof Error ? error.message : p("result.failed");
      }
    }
    setPending(null);
    await client.invalidateQueries({ queryKey: ["zto-approvals"] });
    await client.invalidateQueries({ queryKey: ["zto-approvals-facets"] });
    const failed = items.length - ok;
    if (failed === 0) {
      snackbar.show(p(`result.${action === "send" ? "sent" : `${action}d`}`), "success");
      goTab(AFTER[action]);
    } else if (ok === 0 && items.length === 1) {
      snackbar.show(firstError, "error");
    } else {
      snackbar.show(p("result.partial", { ok, failed, message: firstError }), "error");
    }
  };

  /** Talimat Ver / Ödemeyi Kaydet: yalnız uygun satırlar, tek iş yerinden (ZTO tek banka). */
  const startFollowUp = (kind: FollowUp["kind"], items: ApprovalItem[]) => {
    const eligible = items.filter((item) => followUpActions(item, flow)[kind]);
    if (!requireSelection(eligible)) return;
    if (!singleWorkPlace(eligible)) {
      snackbar.show(
        p(kind === "instruct" ? "instruction.singleWorkPlace" : "pay.singleWorkPlace"),
        "warning",
      );
      return;
    }
    setFollowUp({ kind, items: eligible });
  };

  const finishFollowUp = async (target: PaymentApprovalTab) => {
    setFollowUp(null);
    await client.invalidateQueries({ queryKey: ["zto-approvals"] });
    await client.invalidateQueries({ queryKey: ["zto-approvals-facets"] });
    goTab(target);
  };

  const exportSelected = async () => {
    if (!requireSelection(selectedItems)) return;
    const x = (key: string) => p(`excel.${key}`);
    const now = new Date();
    const pad = (n: number) => String(n).padStart(2, "0");
    const stamp = `${now.getFullYear()}${pad(now.getMonth() + 1)}${pad(now.getDate())}_${pad(
      now.getHours(),
    )}${pad(now.getMinutes())}`;
    const headers = [
      "date",
      "reference",
      "subject",
      "requester",
      "receiver",
      "iban",
      "amount",
      "currency",
      "description",
      "workPlace",
      "recordType",
      "status",
    ].map(x);
    snackbar.show(p("result.excelStarted"), "success");
    await exportExcel({
      title: x("title"),
      headers,
      rows: selectedItems.map((item) =>
        excelRow(item, { status: statusLabel, source: sourceLabel }),
      ),
      fileName: `${x("fileName")}_${stamp}`,
    });
  };

  const groupItems = groupOptions(tree.data);
  const workPlaceItems = workPlaceOptions(tree.data, draft.groupId);
  const f = (key: string) => p(`filter.${key}`);
  const a = (key: string, options?: Record<string, unknown>) => p(`actions.${key}`, options);
  const c = (key: string) => p(`table.${key}`);
  const remaining = total - rows.length;

  return (
    <div className="container-fluid">
      {/* ERP HEADER (:784-812) */}
      <div className="card mb-3">
        <div className="card-header bg-white py-2 px-3">
          <div className="d-flex justify-content-between align-items-center flex-wrap">
            <div className="d-flex align-items-center gap-3">
              <div className="erp-header-icon" aria-hidden="true">
                <i className="fas fa-check-circle" />
              </div>
              <div>
                <h1 className="h6 mb-0 font-weight-bold" style={TITLE} id="paymentApprovalTitle">
                  {p("header.title")}
                </h1>
                <div className="erp-breadcrumb">
                  <i className="fas fa-home" aria-hidden="true" /> {p("header.home")}
                  <span className="separator" aria-hidden="true">
                    /
                  </span>
                  <i className="fas fa-coins" aria-hidden="true" /> {p("header.finance")}
                  <span className="separator" aria-hidden="true">
                    /
                  </span>
                  <span style={CRUMB_ACTIVE} aria-current="page">
                    {p("header.crumb")}
                  </span>
                </div>
              </div>
            </div>
            <div className="d-flex align-items-center gap-2">
              <Link
                to={`${ZTO_FINANS_BASE}/${ZTO_SLUGS.accounts}`}
                className="erp-btn erp-btn-secondary"
              >
                <i className="fas fa-arrow-left" aria-hidden="true" />
                <span>{p("header.back")}</span>
              </Link>
            </div>
          </div>
        </div>
      </div>

      {/* İSTATİSTİK KARTLARI (:815-894) */}
      <div className="row mb-3">
        {STATUS_CARDS.map((card) => (
          <div
            key={card.tab}
            className={card.tab === "ordered" ? "col-a6 col-lg mb-2" : "col-6 col-lg mb-2"}
          >
            <button
              type="button"
              className={`approval-stat-card ${card.className}${tab === card.tab ? " active" : ""}`}
              style={STAT_BUTTON}
              aria-pressed={tab === card.tab}
              onClick={() => goTab(card.tab)}
            >
              <div className="approval-stat-content">
                <div className={`approval-stat-icon ${card.iconClass}`} aria-hidden="true">
                  <i className={`fas ${card.icon}`} />
                </div>
                <div className="approval-stat-details">
                  <span className="approval-stat-label">{statusLabel(card.status)}</span>
                  <span className="approval-stat-value">{counts[card.status]}</span>
                </div>
              </div>
            </button>
          </div>
        ))}
      </div>

      {/* FİLTRE BÖLÜMÜ (:897-1059) */}
      <div className="card mb-2" style={FILTER_CARD}>
        <div className="card-body p-2">
          <form
            id="filterForm"
            onSubmit={(event) => {
              event.preventDefault();
              setApplied({ ...draft });
            }}
          >
            <div className="row align-items-end">
              <div className="col-md-1 col-6 mb-2">
                <label className="font-weight-bold" style={LABEL_11} htmlFor="paStartDate">
                  <i className="fas fa-calendar-alt" style={ICON_11} aria-hidden="true" />{" "}
                  {f("start")}
                </label>
                <input
                  type="date"
                  id="paStartDate"
                  name="startDate"
                  className="form-control"
                  style={DATE_FIELD}
                  value={draft.from}
                  onChange={(event) => update({ from: event.target.value })}
                />
              </div>
              <div className="col-md-1 col-6 mb-2">
                <label className="font-weight-bold" style={LABEL_11} htmlFor="paEndDate">
                  <i className="fas fa-calendar-alt" style={ICON_11} aria-hidden="true" />{" "}
                  {f("end")}
                </label>
                <input
                  type="date"
                  id="paEndDate"
                  name="endDate"
                  className="form-control"
                  style={DATE_FIELD}
                  value={draft.to}
                  onChange={(event) => update({ to: event.target.value })}
                />
              </div>
              <div className="col-md-2 col-6 mb-2">
                <label className="font-weight-bold" style={LABEL_10} htmlFor="branchProvinceSelect">
                  <i className="fas fa-map-marker-alt" style={ICON_9} aria-hidden="true" />{" "}
                  {f("branchGroup")}
                </label>
                <select
                  id="branchProvinceSelect"
                  name="branchProvinceId"
                  className="form-control form-control-sm cascade-select"
                  style={SELECT_FIELD}
                  value={draft.groupId}
                  onChange={(event) => update({ groupId: event.target.value, branchId: "" })}
                >
                  <option value="">{f("all")}</option>
                  {groupItems.map((o) => (
                    <option key={o.value} value={o.value}>
                      {o.label}
                    </option>
                  ))}
                </select>
              </div>
              <div className="col-md-2 col-6 mb-2">
                <label className="font-weight-bold" style={LABEL_10} htmlFor="workPlaceSelect">
                  <i className="fas fa-building" style={ICON_9} aria-hidden="true" />{" "}
                  {f("workPlace")}
                </label>
                <select
                  id="workPlaceSelect"
                  name="workPlaceId"
                  className="form-control form-control-sm cascade-select"
                  style={SELECT_FIELD}
                  value={draft.branchId}
                  onChange={(event) => update({ branchId: event.target.value })}
                >
                  <option value="">{f("all")}</option>
                  {workPlaceItems.map((o) => (
                    <option key={o.value} value={o.value}>
                      {o.label}
                    </option>
                  ))}
                </select>
              </div>
              <div className="col-md-2 col-6 mb-2">
                <label className="font-weight-bold" style={LABEL_10} htmlFor="paSourceType">
                  <i className="fas fa-tag" style={ICON_9} aria-hidden="true" /> {f("source")}
                </label>
                <select
                  id="paSourceType"
                  name="sourceType"
                  className="form-control form-control-sm"
                  style={SELECT_FIELD}
                  value={draft.sourceType}
                  onChange={(event) =>
                    update({ sourceType: event.target.value as ApprovalSource | "" })
                  }
                >
                  <option value="">{f("all")}</option>
                  {SOURCES.map((source) => (
                    <option key={source} value={source}>
                      {sourceLabel(source)}
                    </option>
                  ))}
                </select>
              </div>
              <div className="col-md-2 col-12 mb-2 text-right">
                <button type="submit" className="erp-btn erp-btn-primary" style={FILTER_BTN}>
                  <i className="fas fa-filter" style={ICON_11} aria-hidden="true" />
                  <span>{f("apply")}</span>
                </button>{" "}
                <button
                  type="button"
                  className="erp-btn erp-btn-secondary"
                  style={CLEAR_BTN}
                  onClick={clear}
                >
                  <i className="fas fa-times" style={ICON_11} aria-hidden="true" />
                  <span>{f("clear")}</span>
                </button>
              </div>
            </div>
            <div className="row align-items-end mt-1">
              <div className="col-md-12 col-12 mb-2">
                <label className="font-weight-bold" style={LABEL_10} htmlFor="paSearch">
                  <i className="fas fa-search" style={ICON_9} aria-hidden="true" /> {f("search")}
                </label>
                <input
                  type="search"
                  id="paSearch"
                  name="search"
                  className="form-control form-control-sm"
                  style={SELECT_FIELD}
                  placeholder={f("searchPlaceholder")}
                  value={draft.search}
                  onChange={(event) => update({ search: event.target.value })}
                />
              </div>
            </div>
          </form>
        </div>
      </div>

      {/* AKSİYON BUTONLARI (:1062-1158) */}
      <div className="d-flex justify-content-between align-items-center mb-2 flex-wrap gap-2">
        <div>
          <h2 className="h6 mb-0" style={LIST_TITLE} id="paymentApprovalListTitle">
            <i className="fas fa-list" style={ICON_11} aria-hidden="true" /> {p(`listTitle.${tab}`)}
          </h2>
        </div>
        <div className="d-flex gap-2 flex-wrap">
          {rows.length > 0 && (
            <>
              {bulk.send && (
                <button
                  type="button"
                  className="erp-btn erp-btn-primary"
                  style={ACTION_BTN}
                  id="bulkSendToApprovalBtn"
                  disabled={selected.size === 0}
                  onClick={() => startBulk("send")}
                >
                  <i className="fas fa-paper-plane" style={ICON_10} aria-hidden="true" />
                  <span>{a("sendSelected")}</span>
                </button>
              )}
              {bulk.approve && (
                <button
                  type="button"
                  className="erp-btn erp-btn-success"
                  style={ACTION_BTN}
                  id="bulkApproveBtn"
                  disabled={selected.size === 0}
                  onClick={() => startBulk("approve")}
                >
                  <i className="fas fa-check-double" style={ICON_10} aria-hidden="true" />
                  <span>{a("approve")}</span>
                </button>
              )}
              {next.instruct && (
                <button
                  type="button"
                  className="erp-btn erp-btn-primary"
                  style={ACTION_BTN}
                  id="bulkOrderBtn"
                  disabled={selected.size === 0}
                  onClick={() => startFollowUp("instruct", selectedItems)}
                >
                  <i className="fas fa-file-invoice" style={ICON_10} aria-hidden="true" />
                  <span>{a("instructSelected")}</span>
                </button>
              )}
              {next.pay && (
                <button
                  type="button"
                  className="erp-btn erp-btn-primary"
                  style={ACTION_BTN}
                  id="bulkSavePaymentsBtn"
                  disabled={selected.size === 0}
                  onClick={() => startFollowUp("pay", selectedItems)}
                >
                  <i className="fas fa-save" style={ICON_10} aria-hidden="true" />
                  <span>{a("paySelected")}</span>
                </button>
              )}
              {bulk.reject && (
                <button
                  type="button"
                  className="erp-btn erp-btn-danger"
                  style={ACTION_BTN}
                  id="bulkRejectBtn"
                  disabled={selected.size === 0}
                  onClick={() => startBulk("reject")}
                >
                  <i className="fas fa-times-circle" style={ICON_10} aria-hidden="true" />
                  <span>{a("reject")}</span>
                </button>
              )}
              <button
                type="button"
                className="erp-btn erp-btn-info"
                style={ACTION_BTN}
                id="excelExportBtn"
                disabled={selected.size === 0}
                onClick={() => void exportSelected()}
              >
                <i className="fas fa-file-excel" style={ICON_10} aria-hidden="true" />
                <span>{a("excel")}</span>
              </button>
            </>
          )}
          <Link
            to={paymentApprovalPath("all")}
            className="erp-btn erp-btn-secondary"
            style={ACTION_BTN}
          >
            <i className="fas fa-list" style={ICON_10} aria-hidden="true" />
            <span>{a("all")}</span>
          </Link>
        </div>
      </div>

      <div className="sr-only" role="status">
        {list.isSuccess ? p("table.resultCount", { count: total }) : ""}
      </div>

      {rows.length === 0 ? (
        <div className="card" style={EMPTY_CARD}>
          <div className="card-body text-center py-4">
            {list.isPending ? (
              <h6 className="text-muted" style={EMPTY_TEXT}>
                <i className="fas fa-spinner fa-spin mr-2" aria-hidden="true" />
                {c("loading")}
              </h6>
            ) : list.isError ? (
              <h6 className="text-danger" style={EMPTY_TEXT}>
                <i className="fas fa-exclamation-triangle mr-2" aria-hidden="true" />
                {c("loadFailed")}
              </h6>
            ) : (
              <>
                <i className="fas fa-inbox fa-2x text-muted mb-2" aria-hidden="true" />
                <h6 className="text-muted" style={EMPTY_TEXT}>
                  {p(`empty.${tab}`)}
                </h6>
              </>
            )}
          </div>
        </div>
      ) : (
        <>
          {/* HİYERARŞİK YAPI: İŞ YERİ → TARİH → TALEP (:1202-1435) */}
          {groups.map((group) => {
            const groupName = group.companyName
              ? `${group.branchName} - ${group.companyName}`
              : group.branchName;
            return (
              <div className="card mb-2" style={GROUP_CARD} key={group.key}>
                <div className="card-header" style={GROUP_HEADER}>
                  <div className="d-flex justify-content-between align-items-center">
                    <div className="d-flex align-items-center gap-2">
                      <TriCheckbox
                        className="bank-checkbox"
                        style={GROUP_CHECK}
                        state={checkState(group.keys, selected)}
                        label={a("selectGroup", { name: groupName })}
                        onChange={(on) => setSelected((s) => toggleKeys(s, group.keys, on))}
                      />
                      <h6 className="mb-0" style={GROUP_TITLE}>
                        <i className="fas fa-building" style={ICON_11} aria-hidden="true" />{" "}
                        <strong>{group.branchName}</strong>
                        {group.companyName ? ` - ${group.companyName}` : ""}
                      </h6>
                    </div>
                    <div className="text-right">
                      <span style={TOTAL_LABEL}>{c("total")}</span>{" "}
                      {group.totals.map((tot) => (
                        <strong key={tot.currency} style={TOTAL_VALUE} className="ml-1">
                          {formatMoney(tot.amount, tot.currency)}
                        </strong>
                      ))}
                    </div>
                  </div>
                </div>
                <div className="card-body p-0">
                  <div className="date-groups-container" data-bank-id={group.key}>
                    {group.dates.map((day) => (
                      <div className="border-bottom" key={day.date}>
                        <div className="p-2" style={DATE_BAR}>
                          <div className="d-flex align-items-center gap-2">
                            <TriCheckbox
                              className="date-checkbox"
                              style={DATE_CHECK}
                              state={checkState(day.keys, selected)}
                              label={a("selectDate", { date: dayLabel(day.date) })}
                              onChange={(on) => setSelected((s) => toggleKeys(s, day.keys, on))}
                            />
                            <h6 className="mb-0" style={DATE_TITLE}>
                              <i className="fas fa-calendar" style={ICON_10} aria-hidden="true" />{" "}
                              <strong>{dayLabel(day.date)}</strong>
                              <span className="badge badge-secondary ml-1" style={DATE_BADGE}>
                                {day.rows.length}
                              </span>
                            </h6>
                          </div>
                        </div>
                        <div className="table-responsive">
                          <table
                            className="table table-sm table-hover mb-0"
                            aria-labelledby="paymentApprovalListTitle"
                          >
                            <thead style={THEAD}>
                              <tr>
                                <th style={W30} aria-label={c("request")} />
                                <th style={W200}>{c("request")}</th>
                                <th style={W100}>{c("requester")}</th>
                                <th style={W100}>{c("receiver")}</th>
                                <th style={W100}>{c("iban")}</th>
                                <th style={W100}>{c("amount")}</th>
                                <th>{c("description")}</th>
                                <th style={W90}>{c("workPlace")}</th>
                                <th style={W100}>{c("status")}</th>
                                <th style={W100}>{c("recordType")}</th>
                                <th style={W150}>{c("actions")}</th>
                              </tr>
                            </thead>
                            <tbody>
                              {day.rows.map((item) => (
                                <ApprovalRow
                                  key={rowKey(item)}
                                  item={item}
                                  perms={perms}
                                  flow={flow}
                                  checked={selected.has(rowKey(item))}
                                  onCheck={(on) =>
                                    setSelected((s) => toggleKeys(s, [rowKey(item)], on))
                                  }
                                  onSend={() =>
                                    setPending({ action: "send", items: [item], note: "" })
                                  }
                                  onApprove={() => setNotes({ kind: "approve", items: [item] })}
                                  onReject={() => setNotes({ kind: "reject", items: [item] })}
                                  onInstruct={() => startFollowUp("instruct", [item])}
                                  onPay={() => startFollowUp("pay", [item])}
                                  onDetail={() => setDetail(item)}
                                  statusLabel={statusLabel}
                                  sourceLabel={sourceLabel}
                                />
                              ))}
                            </tbody>
                          </table>
                        </div>
                      </div>
                    ))}
                  </div>
                </div>
              </div>
            );
          })}
          {list.hasNextPage && (
            <div className="text-center p-3">
              <button
                type="button"
                className="btn btn-sm btn-outline-primary load-more-dates"
                disabled={list.isFetchingNextPage}
                onClick={() => void list.fetchNextPage()}
              >
                <i className="fas fa-chevron-down mr-2" aria-hidden="true" />
                {a("loadMore", { count: remaining })}
              </button>
            </div>
          )}
        </>
      )}

      <ApprovalNotesModal
        kind={notes?.kind ?? null}
        onHide={() => setNotes(null)}
        onSubmit={(text) => {
          if (!notes) return;
          setPending({ action: notes.kind, items: notes.items, note: text });
          setNotes(null);
        }}
      />
      <ZtoConfirmModal
        show={pending !== null}
        id="confirmModal"
        variant="warning"
        centered
        title={p("confirm.title")}
        message={pending ? p(`confirm.${pending.action}`, { count: pending.items.length }) : ""}
        note={null}
        confirmText={p("confirm.ok")}
        cancelText={p("confirm.cancel")}
        onConfirm={() => (pending ? execute(pending) : undefined)}
        onCancel={() => setPending(null)}
      />
      <InstructionModal
        show={followUp?.kind === "instruct"}
        items={followUp?.kind === "instruct" ? followUp.items : NONE}
        onHide={() => setFollowUp(null)}
        onDone={() => void finishFollowUp("ordered")}
      />
      <ApprovalPayModal
        show={followUp?.kind === "pay"}
        items={followUp?.kind === "pay" ? followUp.items : NONE}
        onHide={() => setFollowUp(null)}
        onDone={() => void finishFollowUp("completed")}
      />
      <InstructionDetailModal item={detail} canUpload={flow.pay} onHide={() => setDetail(null)} />
    </div>
  );
}

type RowProps = {
  item: ApprovalItem;
  perms: ApprovalPermissions;
  flow: FlowPermissions;
  checked: boolean;
  onCheck: (on: boolean) => void;
  onSend: () => void;
  onApprove: () => void;
  onReject: () => void;
  onInstruct: () => void;
  onPay: () => void;
  onDetail: () => void;
  statusLabel: (status: ApprovalStatus) => string;
  sourceLabel: (source: ApprovalSource) => string;
};

/** Talep satırı (Index.cshtml:1283-1414). */
function ApprovalRow({
  item,
  perms,
  flow,
  checked,
  onCheck,
  onSend,
  onApprove,
  onReject,
  onInstruct,
  onPay,
  onDetail,
  statusLabel,
  sourceLabel,
}: RowProps) {
  const { t } = useTranslation("ztoFinans");
  const a = (key: string) =>
    t(`paymentApproval.actions.${key}`, { reference: item.referenceNo ?? item.sourceId });
  const actions = rowActions(item, perms);
  const more = followUpActions(item, flow);
  const person = (key: string, name: string | null) =>
    name ? (
      <small className="d-block text-muted" style={PEOPLE}>
        {t(`paymentApproval.people.${key}`, { name })}
      </small>
    ) : null;
  const dash = <span className="text-muted">-</span>;
  return (
    <tr>
      <td>
        <input
          type="checkbox"
          className="plan-checkbox"
          style={DATE_CHECK}
          checked={checked}
          aria-label={a("selectRow")}
          onChange={(event) => onCheck(event.target.checked)}
        />
      </td>
      <td>
        <strong style={CODE}>{item.referenceNo ?? ""}</strong>
        <br />
        <span style={SMALL_9}>{item.subjectName ?? ""}</span>
      </td>
      <td style={SMALL_9}>{item.requesterName || dash}</td>
      <td>
        {item.instructionHolder ? (
          <strong className="text-primary" style={STRONG_11}>
            {item.instructionHolder}
          </strong>
        ) : (
          dash
        )}
      </td>
      <td>
        {item.instructionIbanMasked ? (
          <strong className="text-primary" style={STRONG_11}>
            {item.instructionIbanMasked}
          </strong>
        ) : (
          dash
        )}
      </td>
      <td>
        <strong className="text-primary" style={STRONG_11}>
          {formatMoney(item.amount, item.currency ?? "TRY")}
        </strong>
      </td>
      <td style={DESC_CELL}>{item.description ? <small>{item.description}</small> : dash}</td>
      <td style={SMALL_9}>{item.branchName ?? ""}</td>
      <td>
        <span className={`badge ${STATUS_BADGE[item.status]}`} style={BADGE_10}>
          {statusLabel(item.status)}
        </span>
        {item.approvedByName !== item.firstApprovedByName &&
          person("firstApprovedBy", item.firstApprovedByName)}
        {person("approvedBy", item.approvedByName)}
        {person("paidBy", item.paidByName)}
      </td>
      <td>
        <span className={`badge record-type ${SOURCE_BADGE[item.sourceType]}`} style={BADGE_10}>
          {sourceLabel(item.sourceType)}
        </span>
      </td>
      <td>
        <div className="d-flex gap-1">
          {actions.send && (
            <button
              type="button"
              className="action-btn action-btn-primary"
              title={t("paymentApproval.actions.send")}
              aria-label={a("rowSend")}
              onClick={onSend}
            >
              <i className="fas fa-paper-plane" aria-hidden="true" />{" "}
              {t("paymentApproval.actions.send")}
            </button>
          )}
          {actions.approve && (
            <button
              type="button"
              className="action-btn action-btn-success"
              title={t("paymentApproval.actions.approve")}
              aria-label={a("rowApprove")}
              onClick={onApprove}
            >
              <i className="fas fa-check" aria-hidden="true" />{" "}
              {t("paymentApproval.actions.approve")}
            </button>
          )}
          {actions.reject && (
            <button
              type="button"
              className="action-btn action-btn-danger"
              title={t("paymentApproval.actions.reject")}
              aria-label={a("rowReject")}
              onClick={onReject}
            >
              <i className="fas fa-times" aria-hidden="true" />{" "}
              {t("paymentApproval.actions.reject")}
            </button>
          )}
          {more.instruct && (
            <button
              type="button"
              className="action-btn action-btn-primary"
              title={t("paymentApproval.actions.instruct")}
              aria-label={a("rowInstruct")}
              onClick={onInstruct}
            >
              <i className="fas fa-file-invoice" aria-hidden="true" />{" "}
              {t("paymentApproval.actions.instruct")}
            </button>
          )}
          {more.pay && (
            <button
              type="button"
              className="action-btn action-btn-success"
              title={t("paymentApproval.actions.pay")}
              aria-label={a("rowPay")}
              onClick={onPay}
            >
              <i className="fas fa-save" aria-hidden="true" /> {t("paymentApproval.actions.pay")}
            </button>
          )}
          {more.detail && (
            <button
              type="button"
              className="action-btn action-btn-primary"
              title={t("paymentApproval.actions.detail")}
              aria-label={a("rowDetail")}
              onClick={onDetail}
            >
              <i className="fas fa-eye" aria-hidden="true" /> {t("paymentApproval.actions.detail")}
            </button>
          )}
          {!actions.send &&
            !actions.approve &&
            !actions.reject &&
            !more.instruct &&
            !more.pay &&
            !more.detail && (
              <span className="text-muted" style={DASH}>
                -
              </span>
            )}
        </div>
      </td>
    </tr>
  );
}

/** Üç durumlu seçim kutusu (ZTO `prop('indeterminate', …)`). */
function TriCheckbox({
  state,
  onChange,
  label,
  className,
  style,
}: {
  state: CheckState;
  onChange: (on: boolean) => void;
  label: string;
  className: string;
  style: CSSProperties;
}) {
  const ref = useRef<HTMLInputElement>(null);
  useEffect(() => {
    if (ref.current) ref.current.indeterminate = state === "some";
  }, [state]);
  return (
    <input
      ref={ref}
      type="checkbox"
      className={className}
      style={style}
      checked={state === "all"}
      aria-label={label}
      onChange={(event) => onChange(event.target.checked)}
    />
  );
}
