import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { useSearchParams } from "react-router-dom";
import {
  CLIENT_LIMIT,
  type ClientFacetAccessors,
  type ClientFacetState,
  useClientFacets,
  useClientPaging,
} from "./clientFacets";
import { filterApiParams, type FacetFilterConfig } from "./FacetFilterBar";

/** Liste ucunun sayfa yanıtından kullanılan alanlar. */
export interface ListPage<T> {
  content: T[];
  totalElements: number;
}

/** `page`, `size`, `sort` önde olmak üzere sorgu dizgesi kurar (sıralamadaki virgül kodlanmaz). */
export function listQuery(params: URLSearchParams, page: number, size: number, sort?: string) {
  const head = `page=${page}&size=${size}${sort ? `&sort=${sort}` : ""}`;
  const rest = params.toString();
  return rest ? `${head}&${rest}` : head;
}

/** `base` üzerine `overrides` anahtarlarını yazar (aynı anahtarın tüm değerleri değişir). */
export function mergeParams(base: URLSearchParams, overrides: URLSearchParams) {
  const merged = new URLSearchParams(base);
  for (const key of new Set(overrides.keys())) {
    merged.delete(key);
    overrides.getAll(key).forEach((value) => merged.append(key, value));
  }
  return merged;
}

/**
 * Karma liste (Paket 4 düzeltmesi). Önce süzgeçsiz ilk `CLIENT_LIMIT` kayıt istenir:
 * - Toplam bu sayıyı aşmıyorsa liste tamdır; süzgeç, adet ve sayfalama istemcidedir (P4-UI1a).
 * - Aşıyorsa adresteki süzgeç `filterApiParams` ile uca da gönderilir. Süzülmüş küme sığıyorsa yine
 *   istemci kipi (adetler süzülmüş küme üzerinde); sığmıyorsa tablo sunucu sayfalıdır ve tüm
 *   kayıtlara ulaşılır, adetler süzülmüş kümenin ilk `CLIENT_LIMIT` kaydına göredir (uyarı görünür).
 */
export function useHybridList<T>({
  queryKey,
  fetchPage,
  sort,
  baseParams = new URLSearchParams(),
  config,
  accessors,
  toApiParams = (params) => params,
}: {
  /** Liste sorgularının anahtar öneki (ör. `["fleet", "expenses"]`; aktif şirket dahil). */
  queryKey: readonly unknown[];
  /** `query` sayfa, boyut, sıralama ve süzgeç parametrelerini içeren sorgu dizgesidir. */
  fetchPage: (query: string) => Promise<ListPage<T>>;
  sort?: string;
  /** Her istekte giden parametreler (ör. sunucu araması). */
  baseParams?: URLSearchParams;
  config: FacetFilterConfig;
  /** Satır okuyucuları; işlev verilirse yüklü satırlarla çağrılır (etiketi satırdan okunan alanlar). */
  accessors:
    ClientFacetAccessors<T> | ((rows: readonly T[] | undefined) => ClientFacetAccessors<T>);
  /** Süzgeç parametrelerini uca özgü biçime çevirir (ör. durum → `active=true`). */
  toApiParams?: (params: URLSearchParams) => URLSearchParams;
}) {
  const [search] = useSearchParams();
  const base = useQuery({
    queryKey: [...queryKey, "list", baseParams.toString()],
    queryFn: () => fetchPage(listQuery(baseParams, 0, CLIENT_LIMIT, sort)),
    placeholderData: keepPreviousData,
  });
  // Süzgeçsiz liste sığmıyorsa süzgeç sunucuya da gider; sığıyorsa aynı sorgu (tek istek) kullanılır.
  const serverFilter =
    base.data !== undefined && base.data.totalElements > base.data.content.length;
  const scopedParams = serverFilter
    ? mergeParams(baseParams, toApiParams(filterApiParams(search, config)))
    : baseParams;
  const scopedKey = scopedParams.toString();
  const scoped = useQuery({
    queryKey: [...queryKey, "list", scopedKey],
    queryFn: () => fetchPage(listQuery(scopedParams, 0, CLIENT_LIMIT, sort)),
    placeholderData: keepPreviousData,
    enabled: base.data !== undefined,
  });
  const facets = useClientFacets(
    scoped.data?.content,
    scoped.data?.totalElements,
    config,
    typeof accessors === "function" ? accessors(scoped.data?.content) : accessors,
  );
  const clientPaging = useClientPaging(facets.rows, facets.filterKey);

  // Sunucu sayfalama: süzgeç ya da liste değişince ilk sayfaya dönülür (çizim sırasında düzeltme).
  const resetKey = `${JSON.stringify(queryKey)}|${scopedKey}`;
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [pagedKey, setPagedKey] = useState(resetKey);
  if (pagedKey !== resetKey) {
    setPagedKey(resetKey);
    setPage(0);
  }
  const complete = facets.state.complete;
  const loaded = scoped.data?.content ?? [];
  // Yüklü ilk CLIENT_LIMIT kaydın içindeki sayfa ek istek gerektirmez (aynı süzgeç ve sıralama).
  const inLoaded = (page + 1) * size <= loaded.length;
  const paged = useQuery({
    queryKey: [...queryKey, "list", scopedKey, page, size],
    queryFn: () => fetchPage(listQuery(scopedParams, page, size, sort)),
    placeholderData: keepPreviousData,
    enabled: scoped.data !== undefined && !complete && !inLoaded,
  });
  const serverRows = inLoaded
    ? loaded.slice(page * size, page * size + size)
    : (paged.data?.content ?? []);
  const state: ClientFacetState = { ...facets.state, serverPaged: !complete };

  return {
    isPending: base.isPending || scoped.isPending,
    error: base.error ?? scoped.error ?? paged.error,
    /** Liste verisi geldi mi (tablo çizilebilir). */
    ready: scoped.data !== undefined,
    /** Faset hesabına giren yüklü satırlar (etiket çözümü için). */
    loadedRows: scoped.data?.content,
    state,
    /** Sunucu sayfalama kipinde mi (toplam > `CLIENT_LIMIT`). */
    serverPaged: !complete,
    rows: complete ? clientPaging.pageRows : serverRows,
    pagination: complete
      ? clientPaging.pagination
      : {
          count: scoped.data?.totalElements ?? 0,
          page,
          size,
          onPage: setPage,
          onSize: (next: number) => {
            setSize(next);
            setPage(0);
          },
        },
  };
}
