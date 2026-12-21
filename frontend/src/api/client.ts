import { session } from "../auth/session";

export interface ApiErrorBody {
  code: string;
  message: string;
  details: string[];
  traceId: string | null;
}

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly body: ApiErrorBody,
  ) {
    super(body.message);
    this.name = "ApiError";
  }
}

export interface TokenResponse {
  accessToken: string;
  /** Tarayıcıya gövdede verilmez; HttpOnly çerezdedir. */
  refreshToken: string | null;
  expiresInSeconds: number;
}

type Method = "GET" | "POST" | "PUT" | "PATCH" | "DELETE";

/** Sunucuya ulaşılamaması oturumun bittiği anlamına gelmez; çevrimdışı sürücü sistemden düşmemeli. */
export type RefreshResult = "ok" | "rejected" | "unreachable";

const AUTH_PREFIX = "/auth/";
const REFRESH_LOCK = "blackrose.token-refresh";
/** Token gönderilmeyen uçlar. Ping firma bağlamı dışındadır; token ile çağrılırsa 401 döner. */
const PUBLIC_PATHS = ["/ping", "/auth/login", "/auth/refresh", "/auth/password-reset/"];

let sessionExpiredListener: () => void = () => {};
let passwordChangeRequiredListener: () => void = () => {};
let refreshInFlight: Promise<RefreshResult> | null = null;

export function onSessionExpired(listener: () => void) {
  sessionExpiredListener = listener;
}

/**
 * DA 3.14: yönetici "ilk girişte değiştir" dediyse sunucu `/auth/**` dışındaki her uca 403
 * `PASSWORD_CHANGE_REQUIRED` döner; dinleyici zorunlu şifre değiştirme ekranını açar.
 */
export function onPasswordChangeRequired(listener: () => void) {
  passwordChangeRequiredListener = listener;
}

export const PASSWORD_CHANGE_REQUIRED = "PASSWORD_CHANGE_REQUIRED";

function isPublic(path: string) {
  return PUBLIC_PATHS.some((prefix) => path.startsWith(prefix));
}

async function send(
  method: Method,
  path: string,
  body?: unknown,
  extraHeaders?: Record<string, string>,
): Promise<Response> {
  const headers: Record<string, string> = { Accept: "application/json", ...extraHeaders };
  const isForm = body instanceof FormData;
  if (body !== undefined && !isForm) {
    headers["Content-Type"] = "application/json";
  }
  const token = session.getAccessToken();
  if (token && !isPublic(path)) {
    headers.Authorization = `Bearer ${token}`;
  }
  const tenantCode = session.getTenantCode();
  if (tenantCode && path.startsWith(AUTH_PREFIX)) {
    headers["X-Tenant-Code"] = tenantCode;
  }
  return fetch(`/api/v1${path}`, {
    method,
    headers,
    body: isForm ? (body as FormData) : body === undefined ? undefined : JSON.stringify(body),
  });
}

/** Sekmeler yenileme çerezini paylaşır; kilit olmazsa iki sekme aynı token'ı kullanıp oturumu kapatır. */
function withRefreshLock<T>(task: () => Promise<T>): Promise<T> {
  // Kilit yalnız HTTPS ve localhost'ta vardır; yoksa sekme içi tekilleştirme ile devam edilir.
  const locks = globalThis.navigator?.locks;
  return locks ? locks.request(REFRESH_LOCK, task) : task();
}

/**
 * Aynı anda gelen 401'ler tek yenileme isteğini paylaşır; aksi halde token yeniden kullanılmış sayılır.
 * Çerez kilit alındıktan sonra gönderilir, böylece başka sekmenin yenilediği en güncel token kullanılır.
 */
export function refreshSession(): Promise<RefreshResult> {
  refreshInFlight ??= withRefreshLock<RefreshResult>(async () => {
    if (!session.hasSession()) {
      return "rejected";
    }
    try {
      const response = await send("POST", "/auth/refresh");
      // 429 geçicidir; oturum geçersiz sayılırsa kullanıcı sebepsiz yere sistemden düşer.
      if (response.status >= 500 || response.status === 429) {
        return "unreachable";
      }
      if (!response.ok) {
        return "rejected";
      }
      const tokens = (await response.json()) as TokenResponse;
      session.setAccessToken(tokens.accessToken);
      return "ok";
    } catch {
      return "unreachable";
    }
  }).finally(() => {
    refreshInFlight = null;
  });
  return refreshInFlight;
}

/** Yenileyemezse hata fırlatır: oturum bitti (401) veya sunucuya ulaşılamıyor (503). */
async function renewSession() {
  const refreshed = await refreshSession();
  if (refreshed === "rejected") {
    session.clear();
    sessionExpiredListener();
    throw new ApiError(401, {
      code: "SESSION_EXPIRED",
      message: "Oturumunuz sona erdi.",
      details: [],
      traceId: null,
    });
  }
  if (refreshed === "unreachable") {
    throw new ApiError(503, {
      code: "SERVER_UNREACHABLE",
      message: "Sunucuya ulaşılamıyor.",
      details: [],
      traceId: null,
    });
  }
}

async function authorizedFetch(
  method: Method,
  path: string,
  body?: unknown,
  headers?: Record<string, string>,
): Promise<Response> {
  // Erişim token'ı bellektedir. Çevrimdışı açılışta yoktur; önce yenilenmeden istek gönderilmez.
  if (!isPublic(path) && !session.getAccessToken() && session.hasSession()) {
    await renewSession();
  }
  let response = await send(method, path, body, headers);
  if (response.status === 401 && !isPublic(path) && session.hasSession()) {
    await renewSession();
    response = await send(method, path, body, headers);
  }
  if (!response.ok) {
    const error = await readErrorBody(response);
    if (response.status === 403 && error.code === PASSWORD_CHANGE_REQUIRED) {
      passwordChangeRequiredListener();
    }
    throw new ApiError(response.status, error);
  }
  return response;
}

export async function apiRequest<T>(
  method: Method,
  path: string,
  body?: unknown,
  headers?: Record<string, string>,
): Promise<T> {
  const response = await authorizedFetch(method, path, body, headers);
  if (response.status === 204 || response.status === 202) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

export const apiGet = <T>(path: string) => apiRequest<T>("GET", path);

export function apiUpload<T>(path: string, form: FormData) {
  return apiRequest<T>("POST", path, form);
}

/**
 * Oturumla korunan dosyayı (ör. şirket logosu) `blob:` adresi olarak verir; `img src` için. Çağıran
 * işi bitince (useEffect temizliğinde) URL.revokeObjectURL ile bırakır.
 */
export async function apiBlobUrl(path: string): Promise<string> {
  const response = await authorizedFetch("GET", path);
  return URL.createObjectURL(await response.blob());
}

/** Oturumla korunan dosyanın içeriği + üstbilgi adı/türü (önizleme penceresi için). */
export async function apiFileBlob(
  path: string,
): Promise<{ blob: Blob; fileName: string | null; contentType: string }> {
  const response = await authorizedFetch("GET", path);
  const disposition = response.headers.get("Content-Disposition") ?? "";
  const encoded = /filename\*=UTF-8''([^;]+)/i.exec(disposition)?.[1];
  const plain = /filename="([^"]+)"/i.exec(disposition)?.[1];
  const fileName = encoded ? decodeURIComponent(encoded) : (plain ?? null);
  const blob = await response.blob();
  const contentType =
    response.headers.get("Content-Type") || blob.type || "application/octet-stream";
  return { blob, fileName, contentType };
}

/** Oturumla korunan dosyanın içeriği (ör. Web Share ile paylaşmak için). */
export async function apiBlob(path: string): Promise<Blob> {
  const response = await authorizedFetch("GET", path);
  return response.blob();
}

/** Oturumla korunan dosyayı indirir. Dosya adı sunucunun verdiği addır. */
/** `body` verilirse istek POST'tur (ör. ekranda süzülmüş satırların kimlikleri). */
export async function apiDownload(path: string, fallbackName: string, body?: unknown) {
  const response = await authorizedFetch(body === undefined ? "GET" : "POST", path, body);
  const disposition = response.headers.get("Content-Disposition") ?? "";
  const encoded = /filename\*=UTF-8''([^;]+)/i.exec(disposition)?.[1];
  const url = URL.createObjectURL(await response.blob());
  const link = document.createElement("a");
  link.href = url;
  link.download = encoded ? decodeURIComponent(encoded) : fallbackName;
  link.click();
  URL.revokeObjectURL(url);
}

export async function readErrorBody(response: Response): Promise<ApiErrorBody> {
  try {
    return (await response.json()) as ApiErrorBody;
  } catch {
    return {
      code: `HTTP_${response.status}`,
      message: response.statusText || `HTTP ${response.status}`,
      details: [],
      traceId: response.headers.get("X-Trace-Id"),
    };
  }
}
