import { QueryClient } from "@tanstack/react-query";
import { ApiError } from "./client";

const MAX_RETRIES = 2;

/**
 * Yeniden deneme ilkesi: istemci hataları (4xx) ve sunucu deyim zaman aşımı (503 QUERY_TIMEOUT) tekrar
 * denenmez; ağır rapor 30 sn sonra 4 kez koşmasın, 403/404 gecikmeden görünsün. Ağ ve diğer 5xx
 * hataları en çok iki kez denenir.
 */
export function shouldRetry(failureCount: number, error: unknown): boolean {
  if (error instanceof ApiError && (error.status < 500 || error.body.code === "QUERY_TIMEOUT")) {
    return false;
  }
  return failureCount < MAX_RETRIES;
}

/**
 * Uygulamanın tek sorgu istemcisi (12.1a §6.13). main.tsx sağlayıcıya verir; authStore çıkışta ve
 * oturum düşünce önbelleği temizler: önceki kullanıcının listeleri ve iş yeri ağacı yeni oturuma taşınmaz.
 */
export const queryClient = new QueryClient({
  defaultOptions: { queries: { retry: shouldRetry } },
});
