import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { apiGet, apiRequest } from "../../../../api/client";
import type { ExpenseType } from "../../../../pages/finance/types";

/** Masraf türü ad uzunluğu üst sınırı (SaveExpenseTypeRequest.name). */
export const NAME_MAX_LENGTH = 100;
/** Anahtar (kod) uzunluğu üst sınırı (SaveExpenseTypeRequest.code). */
export const CODE_MAX_LENGTH = 50;

export const EXPENSE_TYPES_SLUG = "tanimlar/masraf-turleri";
export const EXPENSE_TYPES_KEY = ["finance", "expense-types"] as const;

const TR_MAP: Record<string, string> = {
  ç: "C",
  ğ: "G",
  ı: "I",
  i: "I",
  ö: "O",
  ş: "S",
  ü: "U",
};

/** Ad karşılaştırması: baş/son boşluk ve Türkçe büyük/küçük harf duyarsız. */
export function sameName(a: string, b: string): boolean {
  return a.trim().toLocaleLowerCase("tr") === b.trim().toLocaleLowerCase("tr");
}

/** Listede aynı adlı tür var mı. */
export function findDuplicate(types: readonly ExpenseType[], name: string): ExpenseType | null {
  const value = name.trim();
  if (!value) return null;
  return types.find((type) => sameName(type.name, value)) ?? null;
}

/**
 * ZTO formu "Anahtar" alanını gizler; sunucu `code` ister. Anahtar addan türetilir: Türkçe harfler
 * ASCII'ye, harf/rakam dışı her dizi tek alt çizgiye çevrilir, büyük harf, 50 karaktere kesilir.
 */
export function codeFromName(name: string): string {
  const ascii = Array.from(name.trim().toLocaleLowerCase("tr"))
    .map((ch) => TR_MAP[ch] ?? ch.toUpperCase())
    .join("");
  const code = ascii
    .replace(/[^A-Z0-9]+/g, "_")
    .replace(/^_+|_+$/g, "")
    .slice(0, CODE_MAX_LENGTH)
    .replace(/_+$/g, "");
  return code || "TUR";
}

/** Anahtar çakışmasın diye listedeki kodlarla karşılaştırır; gerekirse `_2`, `_3` ekler. */
export function uniqueCode(types: readonly ExpenseType[], name: string): string {
  const base = codeFromName(name);
  const taken = new Set(types.map((type) => type.code.toLocaleUpperCase("tr")));
  if (!taken.has(base)) return base;
  for (let n = 2; ; n += 1) {
    const suffix = `_${n}`;
    const candidate = `${base.slice(0, CODE_MAX_LENGTH - suffix.length)}${suffix}`;
    if (!taken.has(candidate)) return candidate;
  }
}

export function useExpenseTypes() {
  return useQuery({
    queryKey: EXPENSE_TYPES_KEY,
    queryFn: () => apiGet<ExpenseType[]>("/finance/expense-types"),
  });
}

export function useCreateExpenseType() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (body: { code: string; name: string }) =>
      apiRequest<ExpenseType>("POST", "/finance/expense-types", body),
    onSuccess: () => client.invalidateQueries({ queryKey: EXPENSE_TYPES_KEY }),
  });
}
