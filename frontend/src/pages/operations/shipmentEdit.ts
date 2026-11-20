import { ShipmentStatus } from "./types";

/**
 * DA-1 1.1 düzenleme düzeyi; sunucudaki `ShipmentTransitions.editLevel` ve `ShipmentService`
 * alan kurallarının ekran karşılığı. Sunucu yine son sözü söyler (422 FIELD_NOT_EDITABLE).
 */
export type EditLevel = "FULL" | "RESTRICTED" | "NOTES_ONLY";

export function editLevel(status: ShipmentStatus): EditLevel {
  switch (status) {
    case "QUOTED":
    case "PLANNED":
      return "FULL";
    case "LOADED":
    case "IN_TRANSIT":
      return "RESTRICTED";
    default:
      return "NOTES_ONLY";
  }
}

/** `PATCH /shipments/{id}` alanları. */
export type ShipmentField =
  | "accountId"
  | "shipperName"
  | "shipperAddress"
  | "consigneeName"
  | "consigneeAddress"
  | "origin"
  | "destination"
  | "plannedPickup"
  | "plannedDelivery"
  | "vehicleType"
  | "distanceKm"
  | "price"
  | "notes";

const RESTRICTED_FIELDS: ShipmentField[] = [
  "consigneeName",
  "consigneeAddress",
  "plannedDelivery",
  "notes",
  "price",
];

/** Yüklenmiş/yoldaki seferde yük kaleminde değişebilen tartım alanları. */
export const RESTRICTED_CARGO_FIELDS = [
  "quantity",
  "weightKg",
  "grossWeightKg",
  "tareWeightKg",
  "receiptNo",
  "weighbridgeNo",
];

/**
 * Alan kilitliyse nedenin i18n anahtarı (`operations.lock.*`), düzenlenebilirse null. Fatura kesilmiş
 * (INVOICED/CLOSED) seferde fiyat kilitlidir; DELIVERED seferde kesilmiş fatura varsa sunucu 422 döner.
 */
export function lockReason(status: ShipmentStatus, field: ShipmentField): string | null {
  if (field === "price") {
    if (status === "CANCELLED") {
      return "operations.lock.cancelled";
    }
    if (status === "INVOICED" || status === "CLOSED") {
      return "operations.lock.invoiced";
    }
    return null;
  }
  switch (editLevel(status)) {
    case "FULL":
      return null;
    case "RESTRICTED":
      return RESTRICTED_FIELDS.includes(field) ? null : "operations.lock.restricted";
    default:
      return field === "notes" ? null : "operations.lock.notesOnly";
  }
}

/** Yük kalemi alanının kilit nedeni; null düzenlenebilir. */
export function cargoLockReason(status: ShipmentStatus, field: string): string | null {
  switch (editLevel(status)) {
    case "FULL":
      return null;
    case "RESTRICTED":
      return RESTRICTED_CARGO_FIELDS.includes(field) ? null : "operations.lock.cargoRestricted";
    default:
      return "operations.lock.cargoClosed";
  }
}

/** ISO anını `datetime-local` alanının beklediği yerel metne çevirir. */
export function toLocalInput(iso: string) {
  const date = new Date(iso);
  return new Date(date.getTime() - date.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
}
