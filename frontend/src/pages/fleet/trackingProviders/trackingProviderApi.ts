import { useQuery } from "@tanstack/react-query";
import { apiGet } from "../../../api/client";

export type TrackingKind = "ARVENTO" | "SEYIR" | "OTHER" | "MANUAL";
export const TRACKING_KINDS: TrackingKind[] = ["ARVENTO", "SEYIR", "OTHER", "MANUAL"];
export const ARVENTO_DEFAULT_URL = "http://ws.arvento.com/v1/report.asmx";

/** DA-21a: sağlayıcı ayarı; PIN'ler dönmez, yalnız `hasPassword`. */
export interface TrackingProviderAdmin {
  id: string;
  name: string;
  kind: TrackingKind;
  enabled: boolean;
  endpointUrl: string | null;
  username: string | null;
  hasPassword: boolean;
  pollingEnabled: boolean;
  pollMinutes: number;
  lastPolledAt: string | null;
  lastStatus: "OK" | "FAILED" | null;
  lastMessage: string | null;
  lastCount: number | null;
  vehicleCount: number;
  vehiclesWithDevice: number;
}

export interface TrackingPollResult {
  ok: boolean;
  message: string | null;
  received: number;
  stored: number;
  duplicates: number;
  unknownVehicles: number;
  events: number;
}

export const TRACKING_PROVIDERS_KEY = ["integration", "tracking-providers"] as const;

export function useTrackingProviders() {
  return useQuery({
    queryKey: TRACKING_PROVIDERS_KEY,
    queryFn: () => apiGet<TrackingProviderAdmin[]>("/integration/tracking-providers"),
  });
}
