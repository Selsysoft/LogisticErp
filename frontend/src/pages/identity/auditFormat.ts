/**
 * Denetim günlüğü görünümü (P4b-F5): sunucu hedefi `TÜR:kimlik`, çıplak kimlik, e-posta ya da yol
 * olarak yazar. Ekranda ham enum ve tam UUID gösterilmez: tür Türkçe etiketlenir, kimlik kısaltılır.
 */

const UUID_PATTERN = /[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/gi;
const UUID_ONLY = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const TYPE_CODE = /^[A-Z][A-Z0-9_]+$/;

/** Çıplak kimlikli hedefte türün olay adından çıkarılışı (uzun önek önce). */
const EVENT_PREFIX_TYPES: [string, string][] = [
  ["BRANCH_GROUP_", "BRANCH_GROUP"],
  ["BRANCH_", "BRANCH"],
  ["COMPANY_", "COMPANY"],
  ["SHIPMENT_", "SHIPMENT"],
  ["TRACKING_LINK_", "SHIPMENT"],
  ["CANCELLATION_FEE_", "SHIPMENT"],
  ["LOCATION_POINT_", "LOCATION_POINT"],
  ["TRIP_COST_", "TRIP_COST"],
  ["DRIVER_ADVANCE_", "DRIVER_ADVANCE_REQUEST"],
  ["DRIVER_LEAVE_", "DRIVER_LEAVE"],
  ["USER_", "USER"],
  ["ROLE_", "ROLE"],
  ["TENANT_", "TENANT"],
  ["SAAS_ADMIN_", "SAAS_ADMIN"],
];

export interface AuditTarget {
  /** Hedef türü kodu (ör. `ACCOUNT`); bilinmiyorsa null. */
  type: string | null;
  /** Kayıt kimliği (UUID) varsa. */
  id: string | null;
  /** Türe/kimliğe ayrışmayan hedef (e-posta, yol, serbest metin). */
  text: string | null;
}

export function describeTarget(target: string | null, eventType: string): AuditTarget {
  if (!target) return { type: null, id: null, text: null };
  if (UUID_ONLY.test(target)) {
    const match = EVENT_PREFIX_TYPES.find(([prefix]) => eventType.startsWith(prefix));
    return { type: match ? match[1] : null, id: target, text: null };
  }
  const separator = target.indexOf(":");
  if (separator > 0) {
    const type = target.slice(0, separator);
    const id = target.slice(separator + 1);
    if (TYPE_CODE.test(type) && UUID_ONLY.test(id)) return { type, id, text: null };
  }
  if (TYPE_CODE.test(target)) return { type: target, id: null, text: null };
  return { type: null, id: null, text: target };
}

/** UUID'nin ilk 8 karakteri, `#` önekli (kayıtları ayırt etmeye yeter). */
export function shortId(id: string) {
  return `#${id.slice(0, 8)}`;
}

/** Metindeki UUID'leri kısa kimliğe çevirir (ayrıntı sütunu). */
export function maskIds(text: string | null) {
  return (text ?? "").replace(UUID_PATTERN, (id) => shortId(id));
}

/** Hedefin açılabilir sayfası (yalnız kimlikle açılan ayrıntı sayfaları). */
export function auditTargetRoute(type: string | null, id: string | null) {
  if (!type || !id) return null;
  if (type === "ACCOUNT") return `/finance/accounts/${id}`;
  if (type === "FUND") return `/finance/funds/${id}`;
  return null;
}
