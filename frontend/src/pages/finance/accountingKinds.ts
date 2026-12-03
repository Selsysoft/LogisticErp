import type { TFunction } from "i18next";
import { EXPENSE_PREFIX, FIXED_KINDS } from "./accountingApi";

/** Kaynak türünün Türkçe etiketi; gider kalemleri "Gider: KOD", bilinmeyen tür kodun kendisi. */
export function kindLabel(t: TFunction, kind: string): string {
  if ((FIXED_KINDS as readonly string[]).includes(kind)) return t(`accounting.kinds.${kind}`);
  if (kind.startsWith(EXPENSE_PREFIX)) {
    return t("accounting.kinds.expensePrefixed", { code: kind.slice(EXPENSE_PREFIX.length) });
  }
  return kind;
}
