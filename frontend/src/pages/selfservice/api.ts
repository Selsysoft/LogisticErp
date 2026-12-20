import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiError, apiGet, apiRequest, apiUpload } from "../../api/client";
import { useAuthStore } from "../../auth/authStore";
import { queueOwner, useDriverQueue } from "../driver/driverQueue";
import { CachedRead, readThrough } from "../driver/offlineQueue";
import type { Page } from "../finance/types";
import type {
  AdvanceKind,
  AssetRequestKind,
  AssetRequestResponse,
  DocumentSubmissionResponse,
  DriverAccountSummary,
  MyDocumentRow,
  DriverEarnings,
  DriverOwnAsset,
  MyAdvanceEvent,
  DriverSelf,
  DriverTripDetail,
  DriverTripListItem,
  LeaveType,
  MyAdvanceRequest,
  MyLeaveRequest,
  MyReconciliation,
  ReconciliationState,
  TripScope,
} from "./types";

/**
 * Hesabım sorguları (P4b-F3b). Hepsi oturumdaki sürücüye kilitli `/driver/**` uçlarıdır (kimlik
 * parametresi yok). Yalnız cari özeti IndexedDB okuma önbelleğine yazılır (SFR-F10-002); diğerlerinde
 * ağ yoksa hata görünür.
 */
const ROOT = ["driver-self"] as const;

export const selfKeys = {
  all: ROOT,
  me: [...ROOT, "me"] as const,
  summary: [...ROOT, "summary"] as const,
  trips: (scope: TripScope, page: number) => [...ROOT, "trips", scope, page] as const,
  trip: (id: string) => [...ROOT, "trip", id] as const,
  advances: [...ROOT, "advances"] as const,
  leaves: [...ROOT, "leaves"] as const,
  earnings: (from: string, to: string) => [...ROOT, "earnings", from, to] as const,
  assets: [...ROOT, "assets"] as const,
  assetRequests: [...ROOT, "asset-requests"] as const,
  documents: [...ROOT, "documents"] as const,
  reconciliation: [...ROOT, "reconciliation"] as const,
};

/** Bağsız `DRIVER_APP` kullanıcısının 403'ü: hata değil "bağlı değil" durumu. */
export function isNotLinked(error: unknown): boolean {
  return error instanceof ApiError && error.body.code === "DRIVER_NOT_LINKED";
}

/** 403/404 yeniden denenmez (başkasının kaydı, bağsız kullanıcı). */
function retry(count: number, error: unknown) {
  if (error instanceof ApiError && error.status >= 400 && error.status < 500) return false;
  return count < 2;
}

export function useSelfProfile() {
  return useQuery({
    queryKey: selfKeys.me,
    queryFn: () => apiGet<DriverSelf>("/driver/me"),
    retry,
  });
}

/** Cari özeti: bağlantı yoksa son alınan özet, alındığı zamanla birlikte döner. */
export function useAccountSummary(enabled = true) {
  const owner = queueOwner(useAuthStore((state) => state.me));
  const store = useDriverQueue((state) => state.store);
  return useQuery({
    queryKey: [...selfKeys.summary, owner],
    queryFn: (): Promise<CachedRead<DriverAccountSummary>> => {
      const load = () => apiGet<DriverAccountSummary>("/driver/account-summary");
      return owner
        ? readThrough(store, owner, "account-summary", load)
        : load().then((value) => ({ value, savedAt: Date.now(), stale: false }));
    },
    enabled,
    retry,
  });
}

export const TRIP_PAGE_SIZE = 10;

export function useSelfTrips(scope: TripScope, page: number, size = TRIP_PAGE_SIZE) {
  return useQuery({
    queryKey: [...selfKeys.trips(scope, page), size],
    queryFn: () =>
      apiGet<Page<DriverTripListItem>>(
        `/driver/trips/list?scope=${scope}&page=${page}&size=${size}`,
      ),
    placeholderData: keepPreviousData,
    retry,
  });
}

export function useSelfTrip(id: string) {
  return useQuery({
    queryKey: selfKeys.trip(id),
    queryFn: () => apiGet<DriverTripDetail>(`/driver/trips/${encodeURIComponent(id)}/detail`),
    retry,
  });
}

export function useMyAdvances() {
  return useQuery({
    queryKey: selfKeys.advances,
    queryFn: () => apiGet<MyAdvanceRequest[]>("/driver/advance-requests"),
    retry,
  });
}

/** Avans talebinin durum geçmişi (SFR-F06-004); yalnız açıldığında okunur. */
export function useMyAdvanceEvents(id: string, enabled: boolean) {
  return useQuery({
    queryKey: [...selfKeys.advances, id, "events"],
    queryFn: () => apiGet<MyAdvanceEvent[]>(`/driver/advance-requests/${id}/events`),
    enabled,
    retry,
  });
}

export function useMyLeaves() {
  return useQuery({
    queryKey: selfKeys.leaves,
    queryFn: () => apiGet<MyLeaveRequest[]>("/driver/leave-requests"),
    retry,
  });
}

export type AdvanceInput = {
  kind: AdvanceKind;
  shipmentId?: string;
  money: { amount: string; currency: string };
  reason?: string;
  /** Çift gönderim anahtarı: aynı anahtar ilk talebi döner. */
  clientId: string;
};

export type LeaveInput = {
  leaveType: LeaveType;
  startDate: string;
  endDate: string;
  reason?: string;
  clientId: string;
};

function useSelfMutation<V, R>(fn: (variables: V) => Promise<R>) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: fn,
    onSuccess: () => client.invalidateQueries({ queryKey: selfKeys.all }),
  });
}

export function useCreateAdvance() {
  return useSelfMutation((input: AdvanceInput) =>
    apiRequest<MyAdvanceRequest>("POST", "/driver/advance-requests", input),
  );
}

export function useCancelAdvance() {
  return useSelfMutation((id: string) =>
    apiRequest<MyAdvanceRequest>(
      "POST",
      `/driver/advance-requests/${encodeURIComponent(id)}/cancel`,
    ),
  );
}

export function useCreateLeave() {
  return useSelfMutation((input: LeaveInput) =>
    apiRequest<MyLeaveRequest>("POST", "/driver/leave-requests", input),
  );
}

export function useCancelLeave() {
  return useSelfMutation((id: string) =>
    apiRequest<MyLeaveRequest>("POST", `/driver/leave-requests/${encodeURIComponent(id)}/cancel`),
  );
}

/** Tarayıcı desteklemiyorsa da tekil kalan istemci anahtarı. */
export function newClientId(): string {
  if (typeof crypto !== "undefined" && typeof crypto.randomUUID === "function") {
    return crypto.randomUUID();
  }
  return `${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 12)}`;
}

/** Hesabım › Kazançlarım: dönem boşsa sunucu içinde bulunulan ayı alır. */
export function useMyEarnings(from: string, to: string) {
  const params = new URLSearchParams();
  if (from) params.set("from", from);
  if (to) params.set("to", to);
  const query = params.toString();
  return useQuery({
    queryKey: selfKeys.earnings(from, to),
    queryFn: () => apiGet<DriverEarnings>(`/driver/earnings${query ? `?${query}` : ""}`),
    placeholderData: keepPreviousData,
    retry,
  });
}

export function useMyAssets() {
  return useQuery({
    queryKey: selfKeys.assets,
    queryFn: () => apiGet<DriverOwnAsset[]>("/driver/assets"),
    retry,
  });
}

export function useMyAssetRequests() {
  return useQuery({
    queryKey: selfKeys.assetRequests,
    queryFn: () => apiGet<AssetRequestResponse[]>("/driver/asset-requests"),
    retry,
  });
}

/** "Teslim aldım": fotoğraf ya da belge zorunlu (SFR-F07-001). */
export function useReceiveAsset() {
  return useSelfMutation(({ id, file }: { id: string; file: File }) => {
    const form = new FormData();
    form.append("file", file);
    return apiUpload(`/driver/assets/${id}/receive`, form);
  });
}

interface AssetRequestInput {
  id: string;
  clientId: string;
  kind: AssetRequestKind;
  note: string;
  file: File | null;
}

/** İade/hasar/kayıp talebi (SFR-F07-002); dosya isteğe bağlı. */
export function useCreateAssetRequest() {
  return useSelfMutation((input: AssetRequestInput) => {
    const form = new FormData();
    form.append("clientId", input.clientId);
    form.append("kind", input.kind);
    if (input.note.trim()) form.append("note", input.note.trim());
    if (input.file) form.append("file", input.file);
    return apiUpload<AssetRequestResponse>(`/driver/assets/${input.id}/requests`, form);
  });
}

export function useMyDocuments() {
  return useQuery({
    queryKey: selfKeys.documents,
    queryFn: () => apiGet<MyDocumentRow[]>("/driver/documents"),
    retry,
  });
}

/** Başvuruda seçilebilen personel evrakı türleri. */
export function useSubmittableDocumentTypes(enabled: boolean) {
  return useQuery({
    queryKey: [...selfKeys.documents, "types"],
    queryFn: () => apiGet<MyDocumentRow[]>("/driver/documents/types"),
    enabled,
    retry,
  });
}

interface DocumentSubmissionInput {
  clientId: string;
  complianceType: string | null;
  personnelTypeId: string | null;
  number: string;
  issuedOn: string;
  expiresOn: string;
  note: string;
  files: File[];
}

/** Belge başvurusu (SFR-F08-002): en az bir, en çok üç dosya. */
export function useSubmitDocument() {
  return useSelfMutation((input: DocumentSubmissionInput) => {
    const form = new FormData();
    form.append("clientId", input.clientId);
    if (input.complianceType) form.append("complianceType", input.complianceType);
    if (input.personnelTypeId) form.append("personnelTypeId", input.personnelTypeId);
    if (input.number.trim()) form.append("number", input.number.trim());
    if (input.issuedOn) form.append("issuedOn", input.issuedOn);
    if (input.expiresOn) form.append("expiresOn", input.expiresOn);
    if (input.note.trim()) form.append("note", input.note.trim());
    input.files.forEach((file) => form.append("file", file));
    return apiUpload<DocumentSubmissionResponse>("/driver/documents/submissions", form);
  });
}

/** Ayrılış mutabakatı (SFR-F11): istenmediyse durum boş gelir. */
export function useMyReconciliation(enabled = true) {
  return useQuery({
    queryKey: selfKeys.reconciliation,
    queryFn: () => apiGet<MyReconciliation>("/driver/reconciliation"),
    enabled,
    retry,
  });
}

export function useAnswerReconciliation() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (body: {
      clientId: string;
      decision: Exclude<ReconciliationState, "REQUESTED">;
      note?: string;
    }) => apiRequest<MyReconciliation>("POST", "/driver/reconciliation", body),
    onSuccess: (data) => client.setQueryData(selfKeys.reconciliation, data),
  });
}
