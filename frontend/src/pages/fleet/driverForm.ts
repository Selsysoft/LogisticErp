// DA-2 (2.4, 2.10): sürücü formu değerlerinden istek gövdesi. Saf fonksiyonlar; testte doğrudan sınanır.

const orNull = (value: string | undefined) => (value && value.trim() ? value.trim() : null);

/**
 * Yeni sürücü ve güncelleme gövdesi. İş yeri zorunludur (sunucu da @NotNull ister).
 *
 * T.C. no ve adres için sunucu kuralı: güncellemede `null` kayıtlı değeri korur, `""` siler. Formda
 * düz değer gösterilmez; boş bırakılan alan korunur (`null`), "sil" kutusu işaretliyse `""` gider.
 * Yeni kayıtta boş alan `null`dır.
 */
export function driverPayload(values: Record<string, string>, flags: Record<string, boolean> = {}) {
  const nationalId = values.nationalId?.replace(/\s+/g, "") ?? "";
  const address = values.address?.trim() ?? "";
  return {
    fullName: values.fullName,
    phone: orNull(values.phone),
    licenseClass: orNull(values.licenseClass),
    status: values.status,
    branchId: values.branchId,
    hireDate: orNull(values.hireDate),
    nationality: orNull(values.nationality?.toUpperCase()),
    nationalId: flags.clearNationalId ? "" : nationalId || null,
    address: flags.clearAddress ? "" : address || null,
  };
}

/** Arama kutusu: 11 haneli metin T.C. no aramasıdır; sunucuya boşluksuz gider. */
export function driverSearchTerm(input: string) {
  const digits = input.replace(/\s+/g, "");
  return /^\d{11}$/.test(digits) ? digits : input.trim();
}
