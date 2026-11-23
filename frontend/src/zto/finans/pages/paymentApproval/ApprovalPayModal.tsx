import { CSSProperties, FormEvent, useEffect, useId, useMemo, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiRequest, apiUpload } from "../../../../api/client";
import { useFundList } from "../../../../pages/finance/fundApi";
import { currencySymbol, formatMoney, useZtoSnackbar, ZtoModal } from "../../../components";
import { todayIso } from "../fundTransactions/fundTransactionsLogic";
import { ErrorBox } from "../settlementModals/parts";
import { fundLabel } from "../settlementModals/settlementFormLogic";
import type { ApprovalItem } from "./paymentApprovalLogic";
import {
  errorInfo,
  itemPath,
  mixedCurrencies,
  needsRate,
  payBody,
  payErrors,
  totalsByCurrency,
  type PayErrors,
  type PayForm,
} from "./paymentFlowLogic";

// ZTO #orderDetailModal bakiye kartı ve ödeme modalı (.erp-modal) satır içi stilleri.
const HEADER: CSSProperties = { background: "linear-gradient(135deg, #10b981, #059669)" };
const INFO_CARD: CSSProperties = {
  background: "linear-gradient(135deg, #f8fafc 0%, #f1f5f9 100%)",
  borderBottom: "2px solid #cbd5e1",
};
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
const balanceValue = (color: string): CSSProperties => ({
  fontSize: 22,
  color,
  fontWeight: 700,
  lineHeight: 1,
});
const SMALL: CSSProperties = { fontSize: 11 };
const AMOUNT: CSSProperties = { fontSize: 13 };
const ADDON: CSSProperties = { fontSize: 13 };

const EMPTY: PayForm = { fundId: "", date: "", rate: "", note: "", file: null };

type Props = {
  show: boolean;
  items: ApprovalItem[];
  onHide: () => void;
  /** Tüm ödemeler kaydedildi (sayfa "Tamamlandı" sekmesine geçer). */
  onDone: (count: number) => void;
};

/**
 * "Ödemeyi Kaydet" (P6-Z2, DA 11.2/11.1) — ZTO bulkSaveInstructionPayments (Index.cshtml:3047-3126)
 * talimatları banka işlemleri ekranına taşır; Blackrose'da ödeme bu modalda kaydedilir: banka/kasa
 * (iş yerinin aktif hesapları, ZTO bakiye kartı: güncel bakiye / ödeme toplamı / kalan), tarih, tutar
 * (talepten, salt okunur), çapraz kurda kur, açıklama ve DEKONT. Her talebe POST pay (para yalnız
 * SettlementService), ardından dekont `POST /files?ownerType=PAYMENT_EVIDENCE&ownerId={evidenceId}`.
 * 409 (onaysız ödeme eşiği, zaten ödendi) ve uyarı satırları (details) ZTO uyarı kutusunda.
 */
export function ApprovalPayModal({ show, items, onHide, onDone }: Props) {
  const { t } = useTranslation("ztoFinans");
  const m = (key: string, options?: Record<string, unknown>) =>
    t(`paymentApproval.pay.${key}`, options ?? {});
  const snackbar = useZtoSnackbar();
  const titleId = useId();
  const ids = {
    fund: useId(),
    date: useId(),
    rate: useId(),
    note: useId(),
    file: useId(),
    amount: useId(),
  };
  const fileRef = useRef<HTMLInputElement>(null);
  const [form, setForm] = useState<PayForm>(EMPTY);
  const [errors, setErrors] = useState<PayErrors>({});
  const [server, setServer] = useState<{
    title: string;
    message: string;
    details: string[];
  } | null>(null);
  const [pending, setPending] = useState(false);

  useEffect(() => {
    if (!show) return;
    setForm({ ...EMPTY, date: todayIso() });
    setErrors({});
    setServer(null);
    if (fileRef.current) fileRef.current.value = "";
  }, [show, items]);

  const first = items[0];
  const funds = useFundList(
    {
      branchIds: first?.branchId ? [first.branchId] : undefined,
      companyId: first?.companyId ?? undefined,
      active: true,
    },
    { enabled: show && !!first?.branchId },
  );
  const fundList = useMemo(() => (funds.data ?? []).filter((fund) => fund.active), [funds.data]);
  const fund = fundList.find((item) => item.id === form.fundId) ?? null;
  const totals = useMemo(() => totalsByCurrency(items), [items]);
  const mixed = mixedCurrencies(items);
  const cross = needsRate(items, fund);
  const ownTotal = fund ? totals.find((total) => total.currency === fund.currency) : undefined;
  const remaining = fund && ownTotal && !cross ? fund.currentBalance - ownTotal.amount : null;

  const patch = (next: Partial<PayForm>) => {
    setForm((current) => ({ ...current, ...next }));
    setErrors((current) => {
      const fixed = payErrors({ ...form, ...next });
      return Object.fromEntries(
        Object.keys(current)
          .filter((key) => key in fixed)
          .map((key) => [key, current[key as keyof PayErrors]]),
      ) as PayErrors;
    });
  };

  const titleOf = (code: string) =>
    code === "PAYMENT_APPROVAL_REQUIRED"
      ? m("approvalRequired")
      : code === "APPROVAL_ALREADY_PAID"
        ? m("alreadyPaid")
        : m("errorTitle");

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const found = payErrors(form);
    setErrors(found);
    if (Object.keys(found).length > 0) {
      const firstInvalid = found.fund ? ids.fund : found.date ? ids.date : ids.rate;
      document.getElementById(firstInvalid)?.focus();
      return;
    }
    if (cross && mixed) {
      setServer({ title: m("errorTitle"), message: m("mixedCurrency"), details: [] });
      return;
    }
    setPending(true);
    setServer(null);
    const body = payBody(form);
    let paid = 0;
    const lines: string[] = [];
    const details: string[] = [];
    let title = m("errorTitle");
    let receiptError = "";
    for (const item of items) {
      const reference = item.referenceNo ?? item.sourceId;
      try {
        const saved = await apiRequest<ApprovalItem>("POST", itemPath(item, "pay"), body);
        paid += 1;
        const evidenceId = saved?.evidenceId ?? item.evidenceId;
        if (form.file && evidenceId) {
          try {
            const data = new FormData();
            data.append("file", form.file);
            await apiUpload(
              `/files?ownerType=PAYMENT_EVIDENCE&ownerId=${encodeURIComponent(evidenceId)}`,
              data,
            );
          } catch (error) {
            receiptError ||= errorInfo(error, t("paymentApproval.result.failed")).message;
          }
        }
      } catch (error) {
        const info = errorInfo(error, t("paymentApproval.result.failed"));
        if (lines.length === 0) title = titleOf(info.code);
        lines.push(
          items.length > 1 ? m("failedLine", { reference, message: info.message }) : info.message,
        );
        details.push(...info.details);
      }
    }
    setPending(false);
    if (receiptError) snackbar.show(m("receiptFailed", { message: receiptError }), "warning");
    if (lines.length === 0) {
      if (!receiptError) snackbar.show(m("done", { count: paid }), "success");
      onDone(paid);
      return;
    }
    setServer({ title, message: lines.join(" "), details });
  };

  const symbol = currencySymbol(first?.currency ?? "TRY");

  return (
    <ZtoModal
      show={show}
      onHide={onHide}
      bare
      size="lg"
      rootId="approvalPayModal"
      className="erp-modal"
      ariaLabelledBy={titleId}
      closeDisabled={pending}
    >
      <div className="modal-header" style={HEADER}>
        <h5 className="modal-title text-white" id={titleId}>
          <i className="fas fa-save mr-2" aria-hidden="true" />
          {m("title")}
        </h5>
        <button
          type="button"
          className="close text-white"
          aria-label={t("modal.close")}
          onClick={onHide}
          disabled={pending}
        >
          <span aria-hidden="true">&times;</span>
        </button>
      </div>
      <form noValidate onSubmit={(event) => void submit(event)}>
        <div className="modal-body">
          {server && (
            <>
              <ErrorBox items={[]} server={{ title: server.title, message: server.message }} />
              {server.details.length > 0 && (
                <div className="alert alert-warning settlement-warning-lines" role="status">
                  {server.details.map((line) => (
                    <small key={line} role="note" className="d-block text-warning">
                      {line}
                    </small>
                  ))}
                </div>
              )}
            </>
          )}
          {(() => {
            const invalid = Object.entries(errors).map(([field, kind]) => ({
              id: `${ids[field as "fund" | "date" | "rate"]}-error`,
              text: m(kind === "invalid" ? `${field}Invalid` : `${field}Required`),
            }));
            return <ErrorBox items={invalid} />;
          })()}

          <div className="p-3 mb-3" style={INFO_CARD}>
            <div className="row">
              <div className="col-4">
                <div className="balance-card" style={balanceCard("#10b981")}>
                  <div style={BALANCE_LABEL}>
                    <i className="fas fa-wallet mr-1" aria-hidden="true" />
                    {m("currentBalance")}
                  </div>
                  <div id="currentBalance" style={balanceValue("#059669")}>
                    {fund ? formatMoney(fund.currentBalance, fund.currency) : "-"}
                  </div>
                </div>
              </div>
              <div className="col-4">
                <div className="balance-card" style={balanceCard("#3b82f6")}>
                  <div style={BALANCE_LABEL}>
                    <i className="fas fa-file-invoice-dollar mr-1" aria-hidden="true" />
                    {m("paymentTotal")}
                  </div>
                  <div id="instructionTotal" style={balanceValue("#2563eb")}>
                    {totals.map((total) => formatMoney(total.amount, total.currency)).join(" · ")}
                  </div>
                </div>
              </div>
              <div className="col-4">
                <div className="balance-card" style={balanceCard("#8b5cf6")}>
                  <div style={BALANCE_LABEL}>
                    <i className="fas fa-balance-scale mr-1" aria-hidden="true" />
                    {m("remainingBalance")}
                  </div>
                  <div
                    id="remainingBalance"
                    style={balanceValue(
                      remaining !== null && remaining < 0 ? "#dc2626" : "#059669",
                    )}
                  >
                    {remaining !== null && fund ? formatMoney(remaining, fund.currency) : "-"}
                  </div>
                </div>
              </div>
            </div>
          </div>

          <div className="form-row">
            <div className="col-md-6">
              <div className="form-group">
                <label htmlFor={ids.fund} className="required-field">
                  <i className="fas fa-university" aria-hidden="true" /> {m("fund")}
                </label>
                <select
                  id={ids.fund}
                  className={`form-control${errors.fund ? " is-invalid" : ""}`}
                  value={form.fundId}
                  aria-invalid={errors.fund ? true : undefined}
                  aria-describedby={errors.fund ? `${ids.fund}-error` : undefined}
                  onChange={(event) => patch({ fundId: event.target.value })}
                >
                  <option value="">{m("fundPlaceholder")}</option>
                  {(["BANK", "CASH"] as const).map((kind) => {
                    const group = fundList.filter((item) => item.kind === kind);
                    if (group.length === 0) return null;
                    return (
                      <optgroup key={kind} label={m(kind === "BANK" ? "fundBanks" : "fundCashes")}>
                        {group.map((item) => (
                          <option key={item.id} value={item.id}>
                            {fundLabel(item)}
                          </option>
                        ))}
                      </optgroup>
                    );
                  })}
                </select>
              </div>
            </div>
            <div className="col-md-3">
              <div className="form-group">
                <label htmlFor={ids.date} className="required-field">
                  <i className="fas fa-calendar-alt" aria-hidden="true" /> {m("date")}
                </label>
                <input
                  type="date"
                  id={ids.date}
                  className={`form-control${errors.date ? " is-invalid" : ""}`}
                  value={form.date}
                  aria-invalid={errors.date ? true : undefined}
                  aria-describedby={errors.date ? `${ids.date}-error` : undefined}
                  onChange={(event) => patch({ date: event.target.value })}
                />
              </div>
            </div>
            <div className="col-md-3">
              <div className="form-group">
                <label htmlFor={ids.amount}>
                  <i className="fas fa-money-bill-wave" aria-hidden="true" /> {m("amount")}
                </label>
                <div className="input-group">
                  <input
                    id={ids.amount}
                    className="form-control text-right font-weight-bold"
                    style={AMOUNT}
                    readOnly
                    value={totals
                      .map((total) => formatMoney(total.amount, total.currency))
                      .join(" · ")}
                  />
                  {!mixed && (
                    <div className="input-group-append">
                      <span className="input-group-text" style={ADDON}>
                        {symbol}
                      </span>
                    </div>
                  )}
                </div>
              </div>
            </div>
          </div>

          {cross && (
            <div className="form-row">
              <div className="col-md-12">
                <div className="alert alert-warning" role="note" style={SMALL}>
                  <i className="fas fa-exchange-alt" aria-hidden="true" />{" "}
                  {mixed ? m("mixedCurrency") : m("crossCurrency", { fund: fund?.currency })}
                </div>
              </div>
              <div className="col-md-4">
                <div className="form-group">
                  <label htmlFor={ids.rate}>
                    <i className="fas fa-percentage" aria-hidden="true" /> {m("rate")}
                  </label>
                  <input
                    id={ids.rate}
                    type="text"
                    inputMode="decimal"
                    autoComplete="off"
                    className={`form-control${errors.rate ? " is-invalid" : ""}`}
                    value={form.rate}
                    aria-invalid={errors.rate ? true : undefined}
                    aria-describedby={`${ids.rate}-help${errors.rate ? ` ${ids.rate}-error` : ""}`}
                    onChange={(event) => patch({ rate: event.target.value })}
                  />
                  <small id={`${ids.rate}-help`} className="form-text text-muted">
                    {m("rateHelp")}
                  </small>
                </div>
              </div>
            </div>
          )}

          <div className="form-group">
            <label htmlFor={ids.note}>
              <i className="fas fa-align-left" aria-hidden="true" /> {m("description")}
            </label>
            <textarea
              id={ids.note}
              className="form-control"
              rows={2}
              maxLength={500}
              placeholder={m("descriptionPlaceholder")}
              value={form.note}
              onChange={(event) => patch({ note: event.target.value })}
            />
          </div>

          <div className="form-group mb-0">
            <label htmlFor={ids.file}>
              <i className="fas fa-paperclip" aria-hidden="true" /> {m("receipt")}
            </label>
            <input
              ref={fileRef}
              id={ids.file}
              type="file"
              className="form-control-file"
              accept="application/pdf,image/*"
              aria-describedby={`${ids.file}-help`}
              onChange={(event) => patch({ file: event.target.files?.[0] ?? null })}
            />
            <small id={`${ids.file}-help`} className="form-text text-muted">
              {m("receiptHelp")}
            </small>
          </div>
        </div>
        <div className="modal-footer">
          <button
            type="button"
            className="erp-btn erp-btn-secondary"
            onClick={onHide}
            disabled={pending}
          >
            <i className="fas fa-times" aria-hidden="true" /> <span>{m("cancel")}</span>
          </button>
          <button type="submit" className="erp-btn erp-btn-success" disabled={pending}>
            <i className={`fas ${pending ? "fa-spinner fa-spin" : "fa-save"}`} aria-hidden="true" />{" "}
            <span>{pending ? m("saving") : m("submit")}</span>
          </button>
        </div>
      </form>
    </ZtoModal>
  );
}
