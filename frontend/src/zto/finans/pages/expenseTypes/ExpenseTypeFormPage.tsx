import { FormEvent, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { useNavigate } from "react-router-dom";
import { ZtoDefinitionBreadcrumb, useZtoSnackbar } from "../../../components";
import { ZTO_FINANS_BASE } from "../../navItems";
import { useZtoRootClass } from "../../ZtoRootClassContext";
import {
  EXPENSE_TYPES_SLUG,
  NAME_MAX_LENGTH,
  findDuplicate,
  uniqueCode,
  useCreateExpenseType,
  useExpenseTypes,
} from "./expenseTypesLogic";

const MESSAGE_STYLE = { fontSize: "0.875em", marginTop: 5 } as const;
const REQUIRED_STAR = { color: "red" } as const;

/**
 * Yeni masraf türü (ZTO Views/ExpenseTypes/Add.cshtml). Ad tekilliği yerel listeyle denetlenir
 * (Türkçe harf duyarsız); hata `blur` ve gönderimde görünür. "Anahtar" ZTO'da gizlidir: addan
 * türetilir. Rota FINANCE_MANAGE ile korunur (App.tsx).
 */
export function ExpenseTypeFormPage() {
  useZtoRootClass("zto-page-expense-types");
  const { t } = useTranslation("ztoFinans");
  const k = (key: string, options?: Record<string, unknown>) =>
    t(`expenseTypes.form.${key}`, options);
  const navigate = useNavigate();
  const snackbar = useZtoSnackbar();
  const types = useExpenseTypes();
  const save = useCreateExpenseType();
  const [name, setName] = useState("");
  const [touched, setTouched] = useState(false);
  const nameRef = useRef<HTMLInputElement>(null);

  const all = types.data ?? [];
  const trimmed = name.trim();
  const duplicate = findDuplicate(all, trimmed) !== null;
  const error =
    touched && duplicate ? k("duplicate") : touched && !trimmed ? k("nameRequired") : "";
  const success = !error && trimmed ? k("available") : "";
  const enabled = !!trimmed && !duplicate && !save.isPending;

  const onSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (save.isPending) return;
    if (!trimmed || duplicate) {
      setTouched(true);
      nameRef.current?.focus();
      return;
    }
    try {
      await save.mutateAsync({ name: trimmed, code: uniqueCode(all, trimmed) });
      snackbar.show(k("created"), "success");
      navigate(`${ZTO_FINANS_BASE}/${EXPENSE_TYPES_SLUG}`);
    } catch (e) {
      snackbar.show(k("error", { message: e instanceof Error ? e.message : String(e) }), "error");
    }
  };

  return (
    <>
      <br />
      <ZtoDefinitionBreadcrumb
        items={[
          { label: k("breadcrumbRoot"), to: `${ZTO_FINANS_BASE}/${EXPENSE_TYPES_SLUG}` },
          { label: k("breadcrumbNew") },
        ]}
        title={k("title")}
        icon="fas fa-tags"
        showHr
      />
      <form onSubmit={onSubmit} aria-busy={save.isPending || undefined}>
        <div className="col-md-12">
          <label htmlFor="name" className="form-label">
            {k("name")}: <span style={REQUIRED_STAR}>*</span>
          </label>
          <input
            ref={nameRef}
            type="text"
            className={`form-control${error ? " is-invalid" : success ? " is-valid" : ""}`}
            id="name"
            name="name"
            required
            maxLength={NAME_MAX_LENGTH}
            placeholder={k("namePlaceholder")}
            autoComplete="off"
            spellCheck={false}
            aria-invalid={error ? true : undefined}
            aria-describedby="nameError nameSuccess"
            value={name}
            onChange={(event) => setName(event.target.value)}
            onBlur={() => setTouched(true)}
          />
          <div
            id="nameError"
            className="text-danger"
            aria-live="polite"
            style={{ ...MESSAGE_STYLE, display: error ? "block" : "none" }}
          >
            {error && (
              <>
                <i className="fas fa-exclamation-triangle" aria-hidden="true" /> {error}
              </>
            )}
          </div>
          <div
            id="nameSuccess"
            className="text-success"
            aria-live="polite"
            style={{ ...MESSAGE_STYLE, display: success ? "block" : "none" }}
          >
            {success && (
              <>
                <i className="fas fa-check-circle" aria-hidden="true" /> {success}
              </>
            )}
          </div>
        </div>
        <br />
        <div className="col-md-12">
          <button
            type="submit"
            id="submitButton"
            className={`btn btn-primary col-md-12 ${enabled ? "btn-enabled" : "btn-disabled"}`}
            disabled={!enabled}
          >
            <i className="fas fa-plus" aria-hidden="true" />{" "}
            {save.isPending ? (
              <>
                {k("submitting")} <i className="fas fa-spinner fa-spin" aria-hidden="true" />
              </>
            ) : (
              k("submit")
            )}
          </button>
        </div>
      </form>
    </>
  );
}
