import { normalizeAmount } from "../../finance/common";

/**
 * "Sürücüye yaz" tutarı: boş = olayın tamamı; doluysa sıfırdan büyük ve (toplam biliniyorsa)
 * toplamı aşmayan sayı. Hata kodu `invalid` | `exceeds`, geçerliyse null.
 */
export function shareAmountError(text: string, total: string | null): "invalid" | "exceeds" | null {
  if (text.trim() === "") return null;
  const value = Number(normalizeAmount(text));
  if (!Number.isFinite(value) || value <= 0) return "invalid";
  if (total !== null && value > Number(total)) return "exceeds";
  return null;
}

export function shareRequest(text: string, date: string) {
  return {
    amount: text.trim() === "" ? null : normalizeAmount(text),
    date: date === "" ? null : date,
  };
}
