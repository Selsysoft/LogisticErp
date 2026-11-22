/**
 * Karma liste (`useHybridList`) sunucu kipi için: yalnız ucun tek değerli olarak desteklediği
 * parametreler gönderilir; birden çok değer seçiliyse (uç tekil aldığından) hiç gönderilmez ve süzgeç
 * yüklü kayıtlarda kalır. Desteklenmeyen parametreler de gönderilmez (P4b-F1).
 */
export function singleValueParams(params: URLSearchParams, supported: readonly string[]) {
  const result = new URLSearchParams();
  for (const key of supported) {
    const values = params.getAll(key);
    if (values.length === 1) result.set(key, values[0]);
  }
  return result;
}
