import { useQuery } from "@tanstack/react-query";
import { CSSProperties, FormEvent, useEffect, useId, useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../../../api/client";
import type { AccountBankAccount, Page } from "../../../../pages/finance/types";
import { exportExcel, formatMoney, useZtoSnackbar, ZtoModal } from "../../../components";
import { formatDate } from "../../../format";
import { todayIso } from "../fundTransactions/fundTransactionsLogic";
import { ErrorBox } from "../settlementModals/parts";
import { rowKey, type ApprovalItem, type ApprovalSource } from "./paymentApprovalLogic";
import {
  bankAccountsPath,
  errorInfo,
  filterBankAccounts,
  formatIban,
  initialInstruction,
  instructionBody,
  instructionErrors,
  itemPath,
  totalsByCurrency,
  type InstructionErrors,
  type InstructionRow,
} from "./paymentFlowLogic";

// #orderDetailModal satır içi stilleri (Index.cshtml:1468-1599; ZTO görünümü birebir).
const HEADER: CSSProperties = { background: "linear-gradient(135deg, #3b82f6, #2563eb)" };
const INFO_CARD: CSSProperties = {
  background: "linear-gradient(135deg, #f8fafc 0%, #f1f5f9 100%)",
  borderBottom: "2px solid #cbd5e1",
};
const CRUMB_ROW: CSSProperties = { borderBottom: "1px solid #e2e8f0" };
const GAP_12: CSSProperties = { gap: 12 };
const GAP_8: CSSProperties = { gap: 8 };
const iconBox = (from: string, to: string): CSSProperties => ({
  width: 36,
  height: 36,
  background: `linear-gradient(135deg, ${from}, ${to})`,
  borderRadius: 8,
  display: "flex",
  alignItems: "center",
  justifyContent: "center",
});
const ICON_WHITE: CSSProperties = { color: "white", fontSize: 16 };
const CRUMB_LABEL: CSSProperties = {
  fontSize: 9,
  color: "#64748b",
  fontWeight: 600,
  textTransform: "uppercase",
  letterSpacing: "0.5px",
};
const CRUMB_VALUE: CSSProperties = { fontSize: 13, color: "#0f172a", fontWeight: 700 };
const CHEVRON: CSSProperties = { color: "#cbd5e1", fontSize: 12 };
const balanceCard = (color: string): CSSProperties => ({
  background: "white",
  borderRadius: 8,
  padding: 12,
  boxShadow: "0 1px 3px rgba(0,0,0,0.08)",
  borderLeft: `3px solid ${color}`,
});
const BALANCE_LABEL: CSSProperties = {
  fontSize: 10,
  color: "#64748b",
  fontWeight: 600,
  textTransform: "uppercase",
  marginBottom: 6,
  letterSpacing: "0.5px",
};
const BALANCE_VALUE: CSSProperties = {
  fontSize: 22,
  color: "#2563eb",
  fontWeight: 700,
  lineHeight: 1,
};
const STAT_WRAP: CSSProperties = {
  height: "100%",
  display: "flex",
  alignItems: "center",
  justifyContent: "center",
};
const STAT_BOX: CSSProperties = {
  padding: 24,
  background: "white",
  borderRadius: 12,
  boxShadow: "0 2px 10px rgba(0,0,0,0.1)",
  textAlign: "center",
  minWidth: 150,
  border: "2px solid #e2e8f0",
};
const STAT_LABEL: CSSProperties = {
  fontSize: 11,
  color: "#64748b",
  fontWeight: 600,
  textTransform: "uppercase",
  marginBottom: 8,
  letterSpacing: "0.5px",
};
const STAT_VALUE: CSSProperties = {
  fontSize: 42,
  color: "#1e293b",
  fontWeight: 700,
  lineHeight: 1,
  marginBottom: 4,
};
const STAT_SUB: CSSProperties = { fontSize: 9, color: "#94a3b8", fontWeight: 500 };
const W = (width: number): CSSProperties => ({ width });
const DATE_INPUT: CSSProperties = { fontSize: 11, padding: "4px 8px" };
const ACCOUNT_CELL: CSSProperties = { fontSize: 11, padding: 8 };
const MUTED: CSSProperties = { color: "#64748b" };
const AMOUNT: CSSProperties = { padding: "6px 10px", fontSize: 13 };
const SEARCH_WRAP: CSSProperties = { position: "relative", marginBottom: 4 };
const SEARCH_INPUT: CSSProperties = { fontSize: 11, padding: "6px 10px", paddingRight: 30 };
const SEARCH_ICON: CSSProperties = {
  position: "absolute",
  right: 10,
  top: "50%",
  transform: "translateY(-50%)",
  color: "#94a3b8",
  fontSize: 11,
  pointerEvents: "none",
};
const OPTIONS: CSSProperties = {
  maxHeight: 100,
  overflowY: "auto",
  border: "2px solid #cbd5e1",
  borderRadius: 6,
  background: "white",
};
const OPTION: CSSProperties = {
  padding: 10,
  borderBottom: "1px solid #e2e8f0",
  cursor: "pointer",
  transition: "all 0.2s",
  display: "block",
  width: "100%",
  textAlign: "left",
  border: 0,
};
const OPTION_IBAN: CSSProperties = {
  fontSize: 11,
  fontWeight: 600,
  color: "#1e40af",
  marginBottom: 4,
};
const OPTION_SUB: CSSProperties = { fontSize: 9, color: "#64748b" };
const OPTION_DESC: CSSProperties = { fontSize: 9, color: "#94a3b8", marginTop: 2 };
const EMPTY_OPTIONS: CSSProperties = { fontSize: 11 };
const SELECTED: CSSProperties = {
  marginTop: 8,
  padding: 8,
  background: "#f8fafc",
  borderRadius: 4,
  minHeight: 36,
};
const SELECTED_TEXT: CSSProperties = { fontSize: 11, fontWeight: 600, color: "#1e40af" };
const CHANGE_BTN: CSSProperties = { fontSize: 9, padding: "2px 8px" };
const MANUAL_WRAP: CSSProperties = { marginTop: 8 };
const MANUAL_INPUT: CSSProperties = { fontSize: 11 };
const MANUAL_CANCEL: CSSProperties = { fontSize: 9 };
const MANUAL_BTN: CSSProperties = { marginTop: 8, fontSize: 10 };
const HOLDER: CSSProperties = { fontSize: 11, color: "#1e293b", fontWeight: 600 };
const BANK: CSSProperties = { fontSize: 10 };
const TEXTAREA: CSSProperties = { fontSize: 11 };
const ERROR_TEXT: CSSProperties = { fontSize: 9 };

type Props = {
  show: boolean;
  items: ApprovalItem[];
  onHide: () => void;
  /** Tüm talimatlar yazıldı (ZTO redirectToStatus('ordered')). */
  onDone: (count: number) => void;
};

/**
 * "Bankaya Talimat Ver" (P6-Z2, DA 11.2) — ZTO #orderDetailModal (Index.cshtml:1468-1599) birebir:
 * mavi başlık, şube › iş yeri bilgi kartı ve toplamlar, satır başına kayıtlı alıcı hesap/IBAN seçimi
 * ya da "Kendim Girmek İstiyorum" elle IBAN, ödeme tarihi ve açıklama; "Bankaya Talimat Ver ve Excel
 * İndir" her talebe POST instruct yazar, ardından ZTO banka Excel'ini indirir (confirmBulkOrder).
 * Blackrose'da bilgi kartında banka/bakiye yoktur (talimat iş yerine verilir; banka ödeme anında seçilir).
 */
export function InstructionModal({ show, items, onHide, onDone }: Props) {
  const { t } = useTranslation("ztoFinans");
  const n = (key: string, options?: Record<string, unknown>) =>
    t(`paymentApproval.instruction.${key}`, options ?? {});
  const snackbar = useZtoSnackbar();
  const titleId = useId();
  const [rows, setRows] = useState<Record<string, InstructionRow>>({});
  const [showErrors, setShowErrors] = useState(false);
  const [pending, setPending] = useState(false);
  const [failures, setFailures] = useState<string[]>([]);

  useEffect(() => {
    if (!show) return;
    const today = todayIso();
    setRows(
      Object.fromEntries(items.map((item) => [rowKey(item), initialInstruction(item, today)])),
    );
    setShowErrors(false);
    setFailures([]);
  }, [show, items]);

  const first = items[0];
  const totals = useMemo(() => totalsByCurrency(items), [items]);
  const sourceLabel = (source: ApprovalSource) => t(`paymentApproval.source.${source}`);
  const update = (key: string, patch: Partial<InstructionRow>) =>
    setRows((current) => ({ ...current, [key]: { ...current[key], ...patch } }));

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const invalid = items.some((item) => {
      const row = rows[rowKey(item)];
      return !row || Object.keys(instructionErrors(row)).length > 0;
    });
    if (invalid) {
      setShowErrors(true);
      snackbar.show(n("fillRequired"), "warning");
      return;
    }
    setPending(true);
    const done: ApprovalItem[] = [];
    const failed: string[] = [];
    for (const item of items) {
      try {
        await apiRequest("POST", itemPath(item, "instruct"), instructionBody(rows[rowKey(item)]));
        done.push(item);
      } catch (error) {
        const info = errorInfo(error, t("paymentApproval.result.failed"));
        failed.push(
          t("paymentApproval.pay.failedLine", {
            reference: item.referenceNo ?? item.sourceId,
            message: info.message,
          }),
        );
      }
    }
    setPending(false);
    if (done.length > 0) {
      await exportExcel({
        title: n("excelTitle"),
        headers: [
          "excelType",
          "excelDate",
          "excelBank",
          "excelBranch",
          "excelIban",
          "excelAmount",
          "excelDescription",
          "excelHolder",
        ].map((key) => n(key)),
        rows: done.map((item) => {
          const row = rows[rowKey(item)];
          return [
            n("eft"),
            formatDate(row.date),
            row.bank || "-",
            row.branch || "-",
            formatIban(row.iban),
            Number(item.amount ?? 0),
            row.note.trim(),
            row.holder || "-",
          ];
        }),
        fileName: n("excelFileName"),
      });
    }
    if (failed.length === 0) {
      snackbar.show(n("done", { count: done.length }), "success");
      onDone(done.length);
    } else {
      setFailures(failed);
    }
  };

  return (
    <ZtoModal
      show={show}
      onHide={onHide}
      bare
      size="xl"
      rootId="orderDetailModal"
      ariaLabelledBy={titleId}
    >
      <div className="modal-header" style={HEADER}>
        <h5 className="modal-title text-white" id={titleId}>
          <i className="fas fa-file-invoice mr-2" aria-hidden="true" />
          {n("title")}
        </h5>
        <button
          type="button"
          className="close text-white"
          aria-label={t("modal.close")}
          onClick={onHide}
        >
          <span aria-hidden="true">&times;</span>
        </button>
      </div>
      <form noValidate onSubmit={(event) => void submit(event)}>
        <div className="modal-body p-0">
          <div id="bankInfoCard" className="p-4" style={INFO_CARD}>
            <div className="row">
              <div className="col-md-9">
                <div className="mb-3 pb-3" style={CRUMB_ROW}>
                  <div className="d-flex align-items-center flex-wrap" style={GAP_12}>
                    <Crumb
                      icon="fa-building"
                      colors={["#3b82f6", "#2563eb"]}
                      label={n("company")}
                      value={first?.companyName ?? "--"}
                    />
                    <i className="fas fa-chevron-right" style={CHEVRON} aria-hidden="true" />
                    <Crumb
                      icon="fa-briefcase"
                      colors={["#10b981", "#059669"]}
                      label={n("workPlace")}
                      value={first?.branchName ?? "--"}
                    />
                    <i className="fas fa-chevron-right" style={CHEVRON} aria-hidden="true" />
                    <Crumb
                      icon="fa-university"
                      colors={["#f59e0b", "#d97706"]}
                      label={n("recordType")}
                      value={[...new Set(items.map((item) => sourceLabel(item.sourceType)))].join(
                        ", ",
                      )}
                    />
                  </div>
                </div>
                <div className="row">
                  <div className="col-12">
                    <div className="balance-card" style={balanceCard("#3b82f6")}>
                      <div style={BALANCE_LABEL}>
                        <i className="fas fa-file-invoice-dollar mr-1" aria-hidden="true" />
                        {n("instructionTotal")}
                      </div>
                      <div id="instructionTotal" style={BALANCE_VALUE}>
                        {totals
                          .map((total) => formatMoney(total.amount, total.currency))
                          .join(" · ")}
                      </div>
                    </div>
                  </div>
                </div>
              </div>
              <div className="col-md-3">
                <div style={STAT_WRAP}>
                  <div style={STAT_BOX}>
                    <div style={STAT_LABEL}>
                      <i className="fas fa-list-ol mr-1" aria-hidden="true" />
                      {n("totalRecords")}
                    </div>
                    <div id="totalRecordCount" style={STAT_VALUE}>
                      {items.length}
                    </div>
                    <div style={STAT_SUB}>{n("requests")}</div>
                  </div>
                </div>
              </div>
            </div>
          </div>

          {failures.length > 0 && (
            <div className="p-3">
              <ErrorBox
                items={[]}
                server={{ title: t("paymentApproval.result.failed"), message: failures.join(" ") }}
              />
            </div>
          )}

          <div className="table-responsive">
            <table className="table table-bordered table-hover mb-0" id="orderDetailTable">
              <thead className="thead-light">
                <tr>
                  <th style={W(100)}>{n("colRecordType")}</th>
                  <th style={W(130)}>
                    {n("colDate")} <span className="text-danger">*</span>
                  </th>
                  <th style={W(160)}>{n("colAccount")}</th>
                  <th style={W(150)}>{n("colAmount")}</th>
                  <th style={W(340)}>
                    {n("colIban")} <span className="text-danger">*</span>
                  </th>
                  <th style={W(180)}>{n("colHolder")}</th>
                  <th style={W(130)}>{n("colBank")}</th>
                  <th style={W(130)}>{n("colBranch")}</th>
                  <th style={W(220)}>
                    {n("colDescription")} <span className="text-danger">*</span>
                  </th>
                </tr>
              </thead>
              <tbody id="orderDetailBody">
                {items.map((item) => {
                  const key = rowKey(item);
                  const row = rows[key];
                  if (!row) return null;
                  return (
                    <InstructionTableRow
                      key={key}
                      item={item}
                      row={row}
                      errors={showErrors ? instructionErrors(row) : {}}
                      onChange={(patch) => update(key, patch)}
                    />
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>
        <div className="modal-footer">
          <button type="button" className="erp-btn erp-btn-secondary" onClick={onHide}>
            <i className="fas fa-times" aria-hidden="true" /> <span>{n("cancel")}</span>
          </button>
          <button type="submit" className="erp-btn erp-btn-primary" disabled={pending}>
            <i className="fas fa-check-double" aria-hidden="true" /> <span>{n("submit")}</span>
          </button>
        </div>
      </form>
    </ZtoModal>
  );
}

function Crumb({
  icon,
  colors,
  label,
  value,
}: {
  icon: string;
  colors: [string, string];
  label: string;
  value: string;
}) {
  return (
    <div className="d-flex align-items-center" style={GAP_8}>
      <div className="icon-box" style={iconBox(colors[0], colors[1])} aria-hidden="true">
        <i className={`fas ${icon}`} style={ICON_WHITE} />
      </div>
      <div>
        <div style={CRUMB_LABEL}>{label}</div>
        <div style={CRUMB_VALUE}>{value}</div>
      </div>
    </div>
  );
}

type RowProps = {
  item: ApprovalItem;
  row: InstructionRow;
  errors: InstructionErrors;
  onChange: (patch: Partial<InstructionRow>) => void;
};

/** Talimat satırı (populateOrderDetailModal :3405-3448). */
function InstructionTableRow({ item, row, errors, onChange }: RowProps) {
  const { t } = useTranslation("ztoFinans");
  const reference = item.referenceNo ?? item.sourceId;
  const n = (key: string) => t(`paymentApproval.instruction.${key}`, { reference });
  const ids = { date: useId(), note: useId(), noteError: useId() };
  return (
    <tr data-id={item.sourceId} data-currency={item.currency ?? "TRY"}>
      <td className="text-center">
        <span className="badge badge-eft">
          <i className="fas fa-exchange-alt" aria-hidden="true" /> {n("eft")}
        </span>
      </td>
      <td className="text-center">
        <input
          type="date"
          id={ids.date}
          aria-label={n("dateLabel")}
          className={`form-control form-control-sm payment-date${errors.date ? " required-field" : ""}`}
          style={DATE_INPUT}
          required
          value={row.date}
          aria-invalid={errors.date ? true : undefined}
          onChange={(event) => onChange({ date: event.target.value })}
        />
      </td>
      <td style={ACCOUNT_CELL}>
        <strong>{reference}</strong>
        <br />
        <span style={MUTED}>{item.subjectName ?? ""}</span>
      </td>
      <td>
        <div className="text-right font-weight-bold text-primary" style={AMOUNT}>
          <span>{formatMoney(item.amount, item.currency ?? "TRY")}</span>
        </div>
      </td>
      <td className="iban-container">
        <IbanPicker item={item} row={row} error={errors.iban} onChange={onChange} />
      </td>
      <td className="text-center account-holder-cell">
        <span className="account-holder-display" style={HOLDER}>
          {row.holder || "-"}
        </span>
      </td>
      <td className="text-center bank-name-cell">
        <span className="bank-display" style={BANK}>
          {row.bank || "-"}
        </span>
      </td>
      <td className="text-center branch-name-cell">
        <span className="branch-display" style={BANK}>
          {row.branch || "-"}
        </span>
      </td>
      <td>
        <textarea
          id={ids.note}
          aria-label={n("descriptionLabel")}
          className={`form-control form-control-sm description-field${errors.note ? " required-field" : ""}`}
          placeholder={n("descriptionPlaceholder")}
          rows={3}
          maxLength={500}
          style={TEXTAREA}
          required
          value={row.note}
          aria-invalid={errors.note ? true : undefined}
          aria-describedby={errors.note ? ids.noteError : undefined}
          onChange={(event) => onChange({ note: event.target.value })}
        />
        {errors.note && (
          <small id={ids.noteError} className="text-danger d-block" style={ERROR_TEXT}>
            {n("noteRequired")}
          </small>
        )}
      </td>
    </tr>
  );
}

/** IBAN arama ve seçim sistemi (:3342-3403, olaylar :3455-3625). */
function IbanPicker({
  item,
  row,
  error,
  onChange,
}: {
  item: ApprovalItem;
  row: InstructionRow;
  error: InstructionErrors["iban"];
  onChange: (patch: Partial<InstructionRow>) => void;
}) {
  const { t } = useTranslation("ztoFinans");
  const reference = item.referenceNo ?? item.sourceId;
  const n = (key: string) => t(`paymentApproval.instruction.${key}`, { reference });
  const [search, setSearch] = useState("");
  const errorId = useId();
  const selected = row.mode === "list" && !!row.iban;
  const accounts = useQuery({
    queryKey: ["zto-approval-bank-accounts", item.subjectName ?? "", item.currency],
    queryFn: () =>
      apiGet<Page<AccountBankAccount>>(bankAccountsPath(item.subjectName ?? "", item.currency)),
    enabled: row.mode === "list",
    staleTime: 60_000,
  });
  const options = filterBankAccounts(accounts.data?.content ?? [], search);
  const describedBy = error ? errorId : undefined;
  const errorText = error ? (
    <small id={errorId} className="text-danger d-block mt-1" style={ERROR_TEXT}>
      {error === "invalid" ? n("ibanInvalid") : n("ibanRequired")}
    </small>
  ) : null;

  if (row.mode === "manual") {
    return (
      <div className="iban-select-container">
        <div className="manual-iban-section" style={MANUAL_WRAP}>
          <div className="input-group">
            <input
              type="text"
              className={`form-control form-control-sm receiver-account-manual${error ? " required-field" : ""}`}
              aria-label={n("manualLabel")}
              placeholder="TR00 0000 0000 0000 0000 0000 00"
              maxLength={32}
              inputMode="text"
              autoComplete="off"
              spellCheck={false}
              style={MANUAL_INPUT}
              value={row.iban}
              aria-invalid={error ? true : undefined}
              aria-describedby={describedBy}
              onChange={(event) => onChange({ iban: event.target.value })}
            />
            <div className="input-group-append">
              <button
                className="btn btn-sm btn-outline-secondary cancel-manual-btn"
                style={MANUAL_CANCEL}
                type="button"
                title={n("manualCancel")}
                aria-label={n("manualCancelLabel")}
                onClick={() =>
                  onChange({ mode: "list", iban: "", holder: "", bank: "", branch: "" })
                }
              >
                <i className="fas fa-times" aria-hidden="true" />
              </button>
            </div>
          </div>
          {errorText}
        </div>
      </div>
    );
  }

  return (
    <div className={`iban-select-container${error ? " required-field" : ""}`}>
      {selected ? (
        <div className="selected-iban-display" style={SELECTED}>
          <div className="d-flex justify-content-between align-items-center">
            <span className="selected-iban-text" style={SELECTED_TEXT}>
              <strong>{formatIban(row.iban)}</strong>
              <br />
              <span style={OPTION_SUB}>
                {row.bank || "-"} | {row.holder || "-"}
              </span>
            </span>
            <button
              type="button"
              className="btn btn-sm btn-outline-danger clear-iban-btn"
              style={CHANGE_BTN}
              onClick={() => onChange({ iban: "", holder: "", bank: "", branch: "" })}
            >
              <i className="fas fa-times" aria-hidden="true" /> {n("change")}
            </button>
          </div>
        </div>
      ) : (
        <>
          <div className="iban-search-wrapper" style={SEARCH_WRAP}>
            <input
              type="text"
              className="form-control form-control-sm iban-search-input"
              aria-label={n("searchLabel")}
              placeholder={n("search")}
              style={SEARCH_INPUT}
              value={search}
              aria-describedby={describedBy}
              onChange={(event) => setSearch(event.target.value)}
            />
            <i className="fas fa-search" style={SEARCH_ICON} aria-hidden="true" />
          </div>
          <div className="iban-options-container" style={OPTIONS}>
            {accounts.isPending ? (
              <div className="text-center text-muted p-3" style={EMPTY_OPTIONS}>
                {n("loading")}
              </div>
            ) : options.length > 0 ? (
              options.map((account) => (
                <button
                  type="button"
                  key={account.id}
                  className="iban-option-item"
                  style={OPTION}
                  onClick={() =>
                    onChange({
                      iban: account.iban ?? "",
                      holder: account.holderName ?? "",
                      bank: account.bankName ?? "",
                      branch: account.branchName ?? "",
                    })
                  }
                >
                  <div style={OPTION_IBAN}>{formatIban(account.iban ?? "")}</div>
                  <div style={OPTION_SUB}>
                    {account.bankName || "-"}
                    {account.branchName ? ` | ${account.branchName}` : ""}
                    {account.holderName ? ` | ${account.holderName}` : ""}
                  </div>
                  {account.description && <div style={OPTION_DESC}>{account.description}</div>}
                </button>
              ))
            ) : (
              <div className="text-center text-muted p-3" style={EMPTY_OPTIONS}>
                <i className="fas fa-exclamation-triangle" aria-hidden="true" /> {n("noAccounts")}
              </div>
            )}
          </div>
          <button
            type="button"
            className="btn btn-sm btn-block btn-outline-warning manual-entry-btn"
            style={MANUAL_BTN}
            onClick={() =>
              onChange({
                mode: "manual",
                iban: "",
                holder: item.subjectName ?? "",
                bank: "",
                branch: "",
              })
            }
          >
            <i className="fas fa-keyboard" aria-hidden="true" /> {n("manual")}
          </button>
          {errorText}
        </>
      )}
    </div>
  );
}
