import { FormEvent, useEffect, useId, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { ZtoModal } from "../../../components";

export type NotesKind = "approve" | "reject";

type Props = {
  kind: NotesKind | null;
  onHide: () => void;
  /** Not (onayda isteğe bağlı) ya da ret gerekçesi (zorunlu; sunucu @NotBlank). */
  onSubmit: (text: string) => void;
};

/**
 * Not giriş modalı (ZTO Views/PaymentApproval/Index.cshtml:1438-1466 #notesModal, approveItem /
 * rejectItem :2654-2692). Blackrose'da ret gerekçesi zorunludur (ApprovalRejectRequest.reason).
 */
export function ApprovalNotesModal({ kind, onHide, onSubmit }: Props) {
  const { t } = useTranslation("ztoFinans");
  const n = (key: string) => t(`paymentApproval.notes.${key}`);
  const [text, setText] = useState("");
  const [error, setError] = useState(false);
  const formId = useId();
  const fieldId = useId();
  const errorId = useId();
  const field = useRef<HTMLTextAreaElement>(null);
  const reject = kind === "reject";

  useEffect(() => {
    if (kind) {
      setText("");
      setError(false);
    }
  }, [kind]);

  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (reject && !text.trim()) {
      setError(true);
      field.current?.focus();
      return;
    }
    onSubmit(text.trim());
  };

  return (
    <ZtoModal
      show={kind !== null}
      onHide={onHide}
      id="notesModal"
      className="erp-modal"
      title={
        reject ? (
          <>
            <i className="fas fa-times-circle text-danger" aria-hidden="true" /> {n("rejectTitle")}
          </>
        ) : (
          <>
            <i className="fas fa-check-circle text-success" aria-hidden="true" />{" "}
            {n("approveTitle")}
          </>
        )
      }
      footer={
        <>
          <button type="button" className="erp-btn erp-btn-secondary" onClick={onHide}>
            <i className="fas fa-times" aria-hidden="true" /> <span>{n("cancel")}</span>
          </button>
          <button type="submit" form={formId} className="erp-btn erp-btn-success">
            <i className="fas fa-check" aria-hidden="true" /> <span>{n("ok")}</span>
          </button>
        </>
      }
    >
      <form id={formId} onSubmit={submit} noValidate>
        <div className="form-group mb-0">
          <label htmlFor={fieldId}>
            <i className="fas fa-sticky-note" aria-hidden="true" />{" "}
            {reject ? n("reason") : n("note")}
          </label>
          <textarea
            ref={field}
            id={fieldId}
            className={`form-control${error ? " is-invalid" : ""}`}
            rows={3}
            maxLength={500}
            placeholder={n("placeholder")}
            value={text}
            required={reject}
            aria-invalid={error || undefined}
            aria-describedby={error ? errorId : undefined}
            onChange={(event) => {
              setText(event.target.value);
              if (error && event.target.value.trim()) setError(false);
            }}
          />
          {error && (
            <div id={errorId} className="invalid-feedback d-block" role="alert">
              {n("reasonRequired")}
            </div>
          )}
        </div>
      </form>
    </ZtoModal>
  );
}
