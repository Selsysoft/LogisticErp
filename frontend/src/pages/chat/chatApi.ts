import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { apiGet, apiRequest, apiUpload } from "../../api/client";

/** Şoför sohbeti (sofor.md §15): şoför ve ofis aynı mesaj satırlarını görür. */
export type MessageKind = "MESSAGE" | "ANNOUNCEMENT" | "SYSTEM" | "EMERGENCY";
export type ContextType =
  | "DRIVER_EXPENSE"
  | "DRIVER_ADVANCE"
  | "DRIVER_DOCUMENT"
  | "ASSET_REQUEST"
  | "EMERGENCY_LOCATION"
  | "DRIVER_RECONCILIATION";

export interface ChatMessage {
  id: string;
  driverId: string;
  fromDriver: boolean;
  mine: boolean;
  senderName: string;
  kind: MessageKind;
  body: string | null;
  shipmentId: string | null;
  shipmentNumber: string | null;
  contextType: ContextType | null;
  contextId: string | null;
  fileName: string | null;
  fileType: string | null;
  createdAt: string;
  editedAt: string | null;
  retracted: boolean;
  editable: boolean;
  seen: boolean;
}

/** Hangi konuşma ve süzgeç: şoför kendi konuşmasını, ofis bir şoförünkini görür. */
export interface ChatScope {
  side: "driver" | "office";
  driverId?: string;
  shipmentId?: string;
  contextType?: ContextType;
  contextId?: string;
}

const REFRESH_MILLIS = 60_000;

function base(scope: ChatScope) {
  return scope.side === "driver" ? "/driver/messages" : `/fleet/drivers/${scope.driverId}/messages`;
}

function query(scope: ChatScope) {
  const params = new URLSearchParams();
  if (scope.shipmentId) params.set("shipmentId", scope.shipmentId);
  if (scope.contextType && scope.contextId) {
    params.set("contextType", scope.contextType);
    params.set("contextId", scope.contextId);
  }
  const text = params.toString();
  return text ? `?${text}` : "";
}

export const chatKey = (scope: ChatScope) =>
  [
    "chat",
    scope.side,
    scope.driverId ?? "me",
    scope.shipmentId ?? "",
    scope.contextId ?? "",
  ] as const;

export function useMessages(scope: ChatScope, enabled = true) {
  return useQuery({
    queryKey: chatKey(scope),
    queryFn: () => apiGet<ChatMessage[]>(`${base(scope)}${query(scope)}`),
    refetchInterval: REFRESH_MILLIS,
    enabled: enabled && (scope.side === "driver" || !!scope.driverId),
  });
}

export function useSendMessage(scope: ChatScope) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: ({
      body,
      file,
      clientId,
    }: {
      body: string;
      file: File | null;
      clientId?: string;
    }) => {
      const form = new FormData();
      form.set("clientId", clientId ?? crypto.randomUUID());
      if (body.trim()) form.set("body", body.trim());
      if (scope.shipmentId) form.set("shipmentId", scope.shipmentId);
      if (scope.contextType && scope.contextId) {
        form.set("contextType", scope.contextType);
        form.set("contextId", scope.contextId);
      }
      if (file) form.set("file", file);
      return apiUpload<ChatMessage>(base(scope), form);
    },
    onSettled: () => client.invalidateQueries({ queryKey: ["chat"] }),
  });
}

export function useEditMessage() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: ({ id, body }: { id: string; body: string }) =>
      apiRequest<ChatMessage>("PUT", `/messages/${id}`, { body }),
    onSettled: () => client.invalidateQueries({ queryKey: ["chat"] }),
  });
}

export function useRetractMessage() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => apiRequest<ChatMessage>("POST", `/messages/${id}/retract`),
    onSettled: () => client.invalidateQueries({ queryKey: ["chat"] }),
  });
}

/** Konuşmanın karşı taraftan gelen mesajlarını okundu sayar. */
export function useMarkChatRead(scope: ChatScope) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: () =>
      apiRequest(
        "POST",
        scope.side === "driver"
          ? "/driver/messages/read"
          : `/fleet/drivers/${scope.driverId}/messages/read`,
      ),
    onSettled: () => {
      void client.invalidateQueries({ queryKey: ["chat-unread"] });
      void client.invalidateQueries({ queryKey: ["chat-desk"] });
    },
  });
}

export function useDriverChatUnread() {
  return useQuery({
    queryKey: ["chat-unread", "driver"],
    queryFn: () => apiGet<{ count: number }>("/driver/messages/unread-count"),
    refetchInterval: REFRESH_MILLIS,
  });
}

export const fileUrl = (messageId: string) => `/messages/${messageId}/file`;
