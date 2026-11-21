import { useState } from "react";
import { useSearchParams } from "react-router-dom";
import type { FacetFieldDef, FacetFilterConfig } from "./FacetFilterBar";
import type { Facet, FacetValue } from "./FacetFilterCard";

/**
 * İstemci modu sınırı (P4-UI1a): liste tek istekte en çok bu kadar kayıt getirir (sunucu
 * `max-page-size`). Toplam bu sayıyı aşmıyorsa liste tamdır; süzgeç ve adetler istemcide hesaplanır.
 */
export const CLIENT_LIMIT = 200;

/** Bir süzgeç alanının satırdan okunuşu (istemci modu). */
export interface ClientFacetField<T> {
  /** Satırın bu alandaki değer(ler)i; boş değer süzgeçte görünmez. */
  value: (row: T) => string | readonly string[] | null | undefined;
  /** Değer etiketi (varsayılan: değerin kendisi). */
  label?: (value: string) => string;
  /** Adedi 0 olsa da bu sırayla gösterilen değerler (ör. durumlar). */
  options?: readonly string[];
}

export interface ClientFacetAccessors<T> {
  /** `FacetFieldDef.field` → satır okuyucu. Tanımlanmamış alan süzülmez. */
  fields: Record<string, ClientFacetField<T>>;
  /** Tarih aralığı süzgecinin okuduğu tarih (`YYYY-MM-DD…`). */
  date?: (row: T) => string | null | undefined;
  /** İstemcide aranan serbest metin; `urlKey` adresteki arama anahtarıdır. */
  text?: { urlKey: string; of: (row: T) => string };
}

/** `FacetFilterBar`'ın istemci modu girdisi. */
export interface ClientFacetState {
  facets: Facet[];
  /** Liste tam yüklendi mi (toplam ≤ `CLIENT_LIMIT`); değilse çubuk uyarı gösterir. */
  complete: boolean;
  /** Tablo sunucu sayfalı mı (`useHybridList`); uyarı metni adetlerin kısmi olduğunu söyler. */
  serverPaged?: boolean;
}

type Predicate<T> = { field: string | null; test: (row: T) => boolean };

const normalize = (value: string) => value.toLocaleLowerCase("tr-TR").trim();

function valuesOf<T>(accessor: ClientFacetField<T>, row: T): string[] {
  const raw = accessor.value(row);
  if (raw === null || raw === undefined) return [];
  const list = typeof raw === "string" ? [raw] : [...raw];
  return list.filter((value) => value !== "");
}

function fieldDefs(config: FacetFilterConfig): FacetFieldDef[] {
  return [...(config.chips ? [config.chips] : []), ...config.cards];
}

function predicates<T>(
  config: FacetFilterConfig,
  accessors: ClientFacetAccessors<T>,
  search: URLSearchParams,
): Predicate<T>[] {
  const result: Predicate<T>[] = [];
  for (const def of fieldDefs(config)) {
    const accessor = accessors.fields[def.field];
    const selected = search.getAll(def.urlKey).filter((value) => value.trim() !== "");
    if (accessor && selected.length > 0) {
      result.push({
        field: def.field,
        test: (row) => valuesOf(accessor, row).some((value) => selected.includes(value)),
      });
    }
  }
  const range = config.dateRange;
  if (range && accessors.date) {
    const dateOf = accessors.date;
    const from = search.get(range.fromKey) ?? "";
    const to = search.get(range.toKey) ?? "";
    if (from || to) {
      result.push({
        field: null,
        test: (row) => {
          const date = (dateOf(row) ?? "").slice(0, 10);
          return date !== "" && (!from || date >= from) && (!to || date <= to);
        },
      });
    }
  }
  if (accessors.text) {
    const { urlKey, of } = accessors.text;
    const term = normalize(search.get(urlKey) ?? "");
    if (term) {
      result.push({ field: null, test: (row) => normalize(of(row)).includes(term) });
    }
  }
  return result;
}

/**
 * İstemci faseti (P4-UI1a): süzülmüş satırlar ve her alanın değer/adetleri. Bir alanın adetleri o
 * alanın kendi seçimi hariç diğer tüm süzgeçlerden geçen satırlarla sayılır (sunucudaki kaskadın aynısı);
 * böylece aynı alanda ikinci bir değer de seçilebilir.
 */
export function computeClientFacets<T>(
  rows: readonly T[],
  config: FacetFilterConfig,
  accessors: ClientFacetAccessors<T>,
  search: URLSearchParams,
): { rows: T[]; facets: Facet[] } {
  const all = predicates(config, accessors, search);
  const passes = (row: T, except: string | null) =>
    all.every((p) => (except !== null && p.field === except) || p.test(row));
  const filtered = rows.filter((row) => passes(row, null));

  const facets: Facet[] = [];
  for (const def of fieldDefs(config)) {
    const accessor = accessors.fields[def.field];
    if (!accessor) continue;
    const counts = new Map<string, number>();
    for (const option of accessor.options ?? []) counts.set(option, 0);
    for (const row of rows) {
      const values = valuesOf(accessor, row);
      const counted = passes(row, def.field);
      for (const value of new Set(values)) {
        counts.set(value, (counts.get(value) ?? 0) + (counted ? 1 : 0));
      }
    }
    const label = accessor.label ?? ((value: string) => value);
    const fixed = new Set(accessor.options ?? []);
    const values: FacetValue[] = [...counts.entries()]
      // Sabit seçenek dışındaki 0 adetli değer (başka süzgeçle elenmiş) listeyi kalabalıklaştırmaz.
      .filter(([value, count]) => fixed.has(value) || count > 0)
      .map(([value, count]) => ({ value, label: label(value), count }));
    const order = accessor.options ?? [];
    values.sort((a, b) => {
      const ia = order.indexOf(a.value);
      const ib = order.indexOf(b.value);
      if (ia !== -1 || ib !== -1) {
        return (ia === -1 ? order.length : ia) - (ib === -1 ? order.length : ib);
      }
      return b.count - a.count || a.label.localeCompare(b.label, "tr-TR");
    });
    facets.push({ field: def.field, values, truncated: false });
  }
  return { rows: filtered, facets };
}

/** Kart içi istemci araması: etikette Türkçe büyük/küçük harf duyarsız içerme. */
export function matchesTerm(label: string, term: string): boolean {
  const needle = normalize(term);
  return needle === "" || normalize(label).includes(needle);
}

/**
 * Sayfadaki istemci listesinin süzgeci: adresteki süzgeç durumunu okur, süzülmüş satırları ve
 * `FacetFilterBar`'a verilecek faset durumunu döner. `total` sunucunun bildirdiği toplam kayıttır.
 */
export function useClientFacets<T>(
  rows: readonly T[] | undefined,
  total: number | undefined,
  config: FacetFilterConfig,
  accessors: ClientFacetAccessors<T>,
) {
  const [search] = useSearchParams();
  const key = search.toString();
  // ≤ 200 satırda her çizimde yeniden hesap ucuzdur; etiketler çeviriye bağlı olduğundan önbelleklenmez.
  const result = computeClientFacets(rows ?? [], config, accessors, search);
  const loaded = rows?.length ?? 0;
  const state: ClientFacetState = {
    facets: result.facets,
    complete: total === undefined || total <= loaded,
  };
  return { rows: result.rows, state, filterKey: key };
}

/**
 * İstemci tarafı sayfalama: süzgeç (adres) değişince ilk sayfaya döner; sayfa sayısı küçülünce
 * son geçerli sayfaya çekilir. `DataTable.pagination` ile aynı biçimi döner.
 */
export function useClientPaging<T>(rows: readonly T[], filterKey: string, initialSize = 20) {
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(initialSize);
  const [pagedKey, setPagedKey] = useState(filterKey);
  if (pagedKey !== filterKey) {
    // Çizim sırasında durum düzeltme deseni (usePaging ile aynı): eski sayfa numarası boş sayfa açmaz.
    setPagedKey(filterKey);
    setPage(0);
  }
  const lastPage = Math.max(0, Math.ceil(rows.length / size) - 1);
  const current = Math.min(page, lastPage);
  return {
    pageRows: rows.slice(current * size, current * size + size),
    pagination: {
      count: rows.length,
      page: current,
      size,
      onPage: setPage,
      onSize: (next: number) => {
        setSize(next);
        setPage(0);
      },
    },
  };
}
