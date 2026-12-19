import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useEffect } from "react";
import { apiGet, apiRequest } from "../api/client";

/** Uygulama içi bildirim (sofor.md SFR-F02-006); ekran açıkken 60 sn'de bir yenilenir. */
export interface AppNotification {
  id: string;
  kind: string;
  title: string;
  body: string | null;
  link: string | null;
  refType: string | null;
  refId: string | null;
  urgent: boolean;
  createdAt: string;
  readAt: string | null;
}

interface Page<T> {
  content: T[];
  totalElements: number;
}

const REFRESH_MILLIS = 60_000;
export const NOTIFICATIONS_KEY = ["notifications"] as const;

/** Uygulama simgesindeki sayı (destekleyen cihazda). */
function setBadge(count: number) {
  const nav = navigator as Navigator & {
    setAppBadge?: (n?: number) => Promise<void>;
    clearAppBadge?: () => Promise<void>;
  };
  if (count > 0) void nav.setAppBadge?.(count)?.catch(() => undefined);
  else void nav.clearAppBadge?.()?.catch(() => undefined);
}

export function useUnreadCount() {
  const query = useQuery({
    queryKey: [...NOTIFICATIONS_KEY, "unread"],
    queryFn: () => apiGet<{ count: number }>("/notifications/inbox/unread-count"),
    refetchInterval: REFRESH_MILLIS,
  });
  const count = query.data?.count ?? 0;
  useEffect(() => {
    if (query.isSuccess) setBadge(count);
  }, [count, query.isSuccess]);
  return count;
}

export function useInbox() {
  return useQuery({
    queryKey: [...NOTIFICATIONS_KEY, "inbox"],
    queryFn: () => apiGet<Page<AppNotification>>("/notifications/inbox?size=50"),
    refetchInterval: REFRESH_MILLIS,
  });
}

export function useMarkRead() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => apiRequest("POST", `/notifications/inbox/${id}/read`),
    onSettled: () => client.invalidateQueries({ queryKey: NOTIFICATIONS_KEY }),
  });
}

export function useReadAll() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: () => apiRequest("POST", "/notifications/inbox/read-all"),
    onSettled: () => client.invalidateQueries({ queryKey: NOTIFICATIONS_KEY }),
  });
}
