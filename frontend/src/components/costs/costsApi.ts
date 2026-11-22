import { useQuery } from "@tanstack/react-query";
import { apiGet, apiRequest } from "../../api/client";
import { formatMoney, useCan } from "../../pages/finance/common";
import type { Page } from "../../pages/finance/types";
import type { Driver } from "../../pages/fleet/types";
import type { ShipmentOptions, TripCost } from "../../pages/operations/types";
import type { CostShare, CostShareSet, ShareLine, ShareOptions, ShareSourceType } from "./types";

export const costShareKeys = {
  set: (sourceType: ShareSourceType, sourceId: string) =>
    ["costs", "shares", sourceType, sourceId] as const,
};

export function sharesPath(sourceType: ShareSourceType, sourceId: string) {
  return `/costs/shares?sourceType=${sourceType}&sourceId=${encodeURIComponent(sourceId)}`;
}

export function useCostShareSet(sourceType: ShareSourceType, sourceId: string) {
  return useQuery({
    queryKey: costShareKeys.set(sourceType, sourceId),
    queryFn: () => apiGet<CostShareSet>(sharesPath(sourceType, sourceId)),
  });
}

export function saveCostShares(body: {
  sourceType: ShareSourceType;
  sourceId: string;
  date: string;
  shares: ShareLine[];
}) {
  return apiRequest<CostShareSet>("PUT", "/costs/shares", body);
}

/** Sefersiz müşteri payına yansıtma faturası (`InvoiceShareRequest`). */
export function invoiceShare(
  shareId: string,
  body: { date: string; dueDate: string | null; documentNo: string | null },
) {
  return apiRequest<CostShare>("POST", `/costs/shares/${shareId}/invoice`, body);
}

/** Müşteri payının yansıtma faturasını ters kayıtla iptal eder (`CancelShareInvoiceRequest`). */
export function cancelShareInvoice(shareId: string, body: { date: string; reason: string | null }) {
  return apiRequest<CostShare>("POST", `/costs/shares/${shareId}/invoice/cancel`, body);
}

/** Pay yazma izni (sunucu `CostShareController` EDIT ile aynı). */
export function useCanEditShares() {
  const fleet = useCan("FLEET_EDIT");
  const dispatch = useCan("SHIPMENT_DISPATCH");
  const finance = useCan("FINANCE_MANAGE");
  return fleet || dispatch || finance;
}

/** Sürücü seçenekleri (FLEET_VIEW); 200 kayıtla sınırlı (D-14). */
export function useDriverOptions(enabled = true) {
  const canView = useCan("FLEET_VIEW");
  return useQuery({
    queryKey: ["fleet", "drivers", "options"],
    queryFn: () => apiGet<Page<Driver>>("/fleet/drivers?size=200&sort=fullName"),
    select: (page) => page.content,
    enabled: enabled && canView,
  });
}

/**
 * Pay düzenleyicisinin seçimleri: müşteri ve taşeron carileri (`/shipment/options`, sefer izni),
 * sürücüler (filo izni) ve — masraf sefere bağlıysa — bakiyeden düşülebilecek (henüz cariye
 * yazılmamış) taşeron giderleri.
 * İzni olmayan liste boş kalır; müşteri payında seferin müşterisi varsayılandır.
 */
export function useShareOptions(shipmentId: string | null): {
  ready: boolean;
  options: ShareOptions;
} {
  const canShipment = useCan("SHIPMENT_VIEW");
  const shipmentOptions = useQuery({
    queryKey: ["shipment", "options"],
    queryFn: () => apiGet<ShipmentOptions>("/shipment/options"),
    enabled: canShipment,
  });
  const canFleet = useCan("FLEET_VIEW");
  const drivers = useDriverOptions();
  const costs = useQuery({
    queryKey: ["shipment", "costs", shipmentId],
    queryFn: () => apiGet<TripCost[]>(`/shipment/shipments/${shipmentId}/costs`),
    enabled: canShipment && shipmentId !== null,
  });
  const ready = (!canShipment || !shipmentOptions.isPending) && (!canFleet || !drivers.isPending);
  return {
    ready,
    options: {
      customers: shipmentOptions.data?.customers ?? [],
      carriers: shipmentOptions.data?.carriers ?? [],
      drivers: (drivers.data ?? []).map((driver) => ({
        id: driver.id,
        label: `${driver.fullName} (${driver.code})`,
        accountId: driver.accountId,
      })),
      offsetCosts: (costs.data ?? [])
        .filter(
          (cost) =>
            // Yalnız cariye yazılmamış gider: düşme kapanışta açılan plandan yapılır (P4b inceleme).
            cost.kind === "SUBCONTRACTOR" && cost.status === "OPEN" && cost.accountId !== null,
        )
        .map((cost) => ({
          id: cost.id,
          accountId: cost.accountId as string,
          currency: cost.money.currency,
          label: `${cost.accountName ?? ""} · ${cost.documentNo ?? cost.description ?? ""} · ${formatMoney(cost.money)}`,
        })),
    },
  };
}
