import { useQuery, useQueryClient } from "@tanstack/react-query";
import { CSSProperties, ReactNode, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiDownload, apiGet, apiUpload } from "../../../../api/client";
import type { StoredFile } from "../../../../pages/crm/types";
import { formatMoney, useZtoSnackbar, ZtoModal } from "../../../components";
import { formatDateTime } from "../../../format";
import { STATUS_BADGE, type ApprovalItem } from "./paymentApprovalLogic";
import { errorInfo } from "./paymentFlowLogic";

const HEADER: CSSProperties = { background: "linear-gradient(135deg, #3b82f6, #2563eb)" };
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
const LABEL: CSSProperties = {
  fontSize: 10,
  color: "#64748b",
  fontWeight: 600,
  textTransform: "uppercase",
  marginBottom: 6,
  letterSpacing: "0.5px",
};
const VALUE: CSSProperties = { fontSize: 16, color: "#0f172a", fontWeight: 700, lineHeight: 1.2 };
const TH: CSSProperties = { width: 180, fontSize: 11 };
const TD: CSSProperties = { fontSize: 12 };
const BADGE: CSSProperties = { fontSize: 10 };
const IBAN: CSSProperties = { color: "#1e40af" };
const LINK: CSSProperties = { fontSize: 12 };

type Props = {
  item: ApprovalItem | null;
  /** FINANCE_PAYMENT_CREATE: eksik dekont yüklenebilir. */
  canUpload: boolean;
  onHide: () => void;
};

/**
 * Talimat detayı (P6-Z2): ZTO #orderDetailModal'ın salt okunur karşılığı — bilgi kartı (iş yeri,
 * tutar, talimat tarihi, durum), alıcı/IBAN (maskeli), açıklama, onaylayan(lar), ödeyen ve dekontlar
 * (`GET /files?ownerType=PAYMENT_EVIDENCE`). Dekontu eksik ödenmiş talebe ödeme yetkilisi yükler.
 */
export function InstructionDetailModal({ item, canUpload, onHide }: Props) {
  const { t } = useTranslation("ztoFinans");
  const d = (key: string) => t(`paymentApproval.detail.${key}`);
  const client = useQueryClient();
  const snackbar = useZtoSnackbar();
  const titleId = useId();
  const fileId = useId();
  const [uploading, setUploading] = useState(false);
  const evidenceId = item?.evidenceId ?? null;
  const files = useQuery({
    queryKey: ["zto-approval-receipts", evidenceId],
    queryFn: () =>
      apiGet<StoredFile[]>(
        `/files?ownerType=PAYMENT_EVIDENCE&ownerId=${encodeURIComponent(evidenceId ?? "")}`,
      ),
    enabled: !!evidenceId,
  });

  const upload = async (file: File | undefined) => {
    if (!file || !evidenceId) return;
    setUploading(true);
    try {
      const data = new FormData();
      data.append("file", file);
      await apiUpload(
        `/files?ownerType=PAYMENT_EVIDENCE&ownerId=${encodeURIComponent(evidenceId)}`,
        data,
      );
      snackbar.show(d("uploaded"), "success");
      await client.invalidateQueries({ queryKey: ["zto-approval-receipts", evidenceId] });
      await client.invalidateQueries({ queryKey: ["zto-approvals"] });
    } catch (error) {
      snackbar.show(errorInfo(error, t("paymentApproval.result.failed")).message, "error");
    } finally {
      setUploading(false);
    }
  };

  const receipts = files.data ?? [];
  const dash = <span className="text-muted">-</span>;
  const row = (label: string, value: ReactNode) => (
    <tr>
      <th scope="row" style={TH} className="bg-light">
        {label}
      </th>
      <td style={TD}>{value || dash}</td>
    </tr>
  );

  return (
    <ZtoModal
      show={item !== null}
      onHide={onHide}
      bare
      size="lg"
      rootId="instructionDetailModal"
      ariaLabelledBy={titleId}
    >
      <div className="modal-header" style={HEADER}>
        <h5 className="modal-title text-white" id={titleId}>
          <i className="fas fa-file-invoice mr-2" aria-hidden="true" />
          {d("title")}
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
      {item && (
        <div className="modal-body p-0">
          <div className="p-4" style={INFO_CARD}>
            <div className="row">
              <div className="col-md-4 mb-2">
                <div className="balance-card" style={balanceCard("#3b82f6")}>
                  <div style={LABEL}>
                    <i className="fas fa-briefcase mr-1" aria-hidden="true" />
                    {t("paymentApproval.instruction.workPlace")}
                  </div>
                  <div style={VALUE}>
                    {item.branchName ?? "--"}
                    {item.companyName ? ` - ${item.companyName}` : ""}
                  </div>
                </div>
              </div>
              <div className="col-md-4 mb-2">
                <div className="balance-card" style={balanceCard("#10b981")}>
                  <div style={LABEL}>
                    <i className="fas fa-money-bill-wave mr-1" aria-hidden="true" />
                    {d("amount")}
                  </div>
                  <div style={VALUE}>{formatMoney(item.amount, item.currency ?? "TRY")}</div>
                </div>
              </div>
              <div className="col-md-4 mb-2">
                <div className="balance-card" style={balanceCard("#8b5cf6")}>
                  <div style={LABEL}>
                    <i className="fas fa-info-circle mr-1" aria-hidden="true" />
                    {d("status")}
                  </div>
                  <div style={VALUE}>
                    <span className={`badge ${STATUS_BADGE[item.status]}`} style={BADGE}>
                      {t(`paymentApproval.status.${item.status}`)}
                    </span>
                  </div>
                </div>
              </div>
            </div>
          </div>
          <div className="table-responsive">
            <table className="table table-bordered mb-0" aria-labelledby={titleId}>
              <tbody>
                {row(
                  t("paymentApproval.table.request"),
                  `${item.referenceNo ?? ""} ${item.subjectName ?? ""}`.trim(),
                )}
                {row(d("instructedAt"), formatDateTime(item.instructedAt))}
                {row(d("receiver"), item.instructionHolder)}
                {row(
                  d("iban"),
                  item.instructionSelf ? (
                    <span className="text-muted">{d("self")}</span>
                  ) : item.instructionIbanMasked ? (
                    <strong style={IBAN}>{item.instructionIbanMasked}</strong>
                  ) : null,
                )}
                {row(d("note"), item.instructionNote)}
                {item.firstApprovedByName && row(d("firstApprovedBy"), item.firstApprovedByName)}
                {row(d("approvedBy"), item.approvedByName)}
                {row(d("approvedAt"), formatDateTime(item.approvedAt))}
                {row(d("paidBy"), item.paidByName)}
                {row(d("paidAt"), formatDateTime(item.paidAt))}
                {row(
                  d("receipts"),
                  receipts.length > 0 ? (
                    <ul className="list-unstyled mb-0">
                      {receipts.map((file) => (
                        <li key={file.id}>
                          <button
                            type="button"
                            className="btn btn-link p-0"
                            style={LINK}
                            onClick={() =>
                              void apiDownload(`/files/${file.id}/content`, file.fileName)
                            }
                          >
                            <i className="fas fa-file-download mr-1" aria-hidden="true" />
                            {file.fileName}
                          </button>
                        </li>
                      ))}
                    </ul>
                  ) : evidenceId && files.isPending ? (
                    <span className="text-muted">{t("paymentApproval.table.loading")}</span>
                  ) : (
                    <span className={item.status === "COMPLETED" ? "text-danger" : "text-muted"}>
                      {item.status === "COMPLETED" && (
                        <i className="fas fa-exclamation-triangle mr-1" aria-hidden="true" />
                      )}
                      {item.status === "COMPLETED" ? d("receiptMissing") : d("noReceipt")}
                    </span>
                  ),
                )}
              </tbody>
            </table>
          </div>
          {canUpload && evidenceId && item.status === "COMPLETED" && (
            <div className="p-3 border-top">
              <label htmlFor={fileId} className="font-weight-bold mb-1" style={LINK}>
                <i className="fas fa-upload mr-1" aria-hidden="true" />
                {d("upload")}
              </label>
              <input
                id={fileId}
                type="file"
                className="form-control-file"
                accept="application/pdf,image/*"
                disabled={uploading}
                onChange={(event) => void upload(event.target.files?.[0])}
              />
            </div>
          )}
        </div>
      )}
      <div className="modal-footer">
        <button type="button" className="erp-btn erp-btn-secondary" onClick={onHide}>
          <i className="fas fa-times" aria-hidden="true" /> <span>{d("close")}</span>
        </button>
      </div>
    </ZtoModal>
  );
}
