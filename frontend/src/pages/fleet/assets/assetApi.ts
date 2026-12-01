import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { apiGet } from "../../../api/client";
import type { MissingItem } from "../../../components/completeness/MissingStatusIcon";
import { CLIENT_LIMIT } from "../../../components/filters/clientFacets";
import type { Money, Page } from "../../finance/types";

/** Zimmet kapanışında dosyaların bağlandığı sahip türü (sunucu `AssetAssignmentFilePolicy`). */
export const ASSIGNMENT_OWNER = "ASSET_ASSIGNMENT";
export const CLOSE_OUTCOMES = ["RETURNED", "LOST", "SCRAPPED"] as const;
export type CloseOutcome = (typeof CLOSE_OUTCOMES)[number];

/** Şema `FleetAssetResponse`. `value` FINANCIAL_VIEW yoksa null. */
export interface FleetAsset {
  id: string;
  companyId: string;
  branchId: string;
  category: string;
  code: string | null;
  name: string;
  serialNo: string | null;
  quantity: number;
  assignedQuantity: number;
  availableQuantity: number;
  value: Money | null;
  endDate: string | null;
  notes: string | null;
  status: "ACTIVE" | "PASSIVE";
}

/** Şema `FleetAssetAssignmentResponse`. */
export interface AssetAssignment {
  id: string;
  assetId: string;
  assetName: string;
  assetCategory: string;
  serialNo: string | null;
  companyId: string;
  branchId: string;
  vehicleId: string | null;
  plate: string | null;
  driverId: string | null;
  driverName: string | null;
  quantity: number;
  assignedOn: string;
  closedOn: string | null;
  closureNote: string | null;
  /** Kayıp/hurda kesintisi; mali izin yoksa null. */
  deduction?: Money | null;
  /** Kesinti sürücü carisine borç yazıldı mı. */
  chargeDriver?: boolean;
  /** Kesinti iptal (ters kayıt) tarihi; iptal edilmemişse boş. */
  deductionReversedOn?: string | null;
  notes: string | null;
  status: "ACTIVE" | "RETURNED" | "LOST" | "SCRAPPED";
  missing?: MissingItem[];
}

function listPath(base: string, search: string) {
  const params = new URLSearchParams({ page: "0", size: String(CLIENT_LIMIT) });
  if (search.trim() !== "") params.set("search", search.trim());
  return `/fleet/${base}?${params.toString()}`;
}

export function useAssetList(search: string) {
  return useQuery({
    queryKey: ["fleet", "assets", "list", search],
    queryFn: () => apiGet<Page<FleetAsset>>(listPath("assets", search)),
    placeholderData: keepPreviousData,
  });
}

export function useAssignmentList(search: string) {
  return useQuery({
    queryKey: ["fleet", "assets", "assignments", search],
    queryFn: () => apiGet<Page<AssetAssignment>>(listPath("asset-assignments", search)),
    placeholderData: keepPreviousData,
  });
}

export function useAsset(id: string | null) {
  return useQuery({
    queryKey: ["fleet", "assets", "one", id],
    queryFn: () => apiGet<FleetAsset>(`/fleet/assets/${id}`),
    enabled: id !== null,
  });
}

export function useAssetAssignments(assetId: string) {
  return useQuery({
    queryKey: ["fleet", "assets", "assignments", "asset", assetId],
    queryFn: () =>
      apiGet<Page<AssetAssignment>>(
        `/fleet/asset-assignments?assetId=${assetId}&size=${CLIENT_LIMIT}`,
      ),
    select: (page) => page.content,
  });
}

export function useAssetCategories() {
  return useQuery({
    queryKey: ["fleet", "assets", "categories"],
    queryFn: () => apiGet<string[]>("/fleet/assets/categories"),
  });
}

/** Aktif demirbaşlar (zimmet verme seçimi), eldeki adedi olanlar öne. */
export function useAssignableAssets(enabled: boolean) {
  return useQuery({
    queryKey: ["fleet", "assets", "assignable"],
    queryFn: () => apiGet<Page<FleetAsset>>(`/fleet/assets?status=ACTIVE&size=${CLIENT_LIMIT}`),
    select: (page) => page.content.filter((asset) => asset.availableQuantity > 0),
    enabled,
  });
}

/** Seri numaralı kalem: adet 1, aynı anda tek zimmet. */
export const isSerial = (asset: Pick<FleetAsset, "serialNo">) =>
  asset.serialNo !== null && asset.serialNo.trim() !== "";
