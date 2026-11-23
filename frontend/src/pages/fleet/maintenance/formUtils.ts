import { normalizeAmount } from "../../finance/common";

/** Sayı alanı: boş = null; okunamayan/eksi = NaN (doğrulama hata sayar). */
export function parseNumber(text: string): number | null {
  if (text.trim() === "") return null;
  const value = Number(normalizeAmount(text));
  return Number.isFinite(value) && value >= 0 ? value : Number.NaN;
}

/** Gönderimde ilk hatalı alana odaklanır (alan kimlikleri sırayla verilir). */
export function focusFirstError(ids: string[]): void {
  for (const id of ids) {
    const element = document.getElementById(id);
    if (element) {
      element.focus();
      return;
    }
  }
}

/** Boş metni null yapar (istek gövdesi). */
export const blankToNull = (value: string): string | null => (value.trim() === "" ? null : value);
