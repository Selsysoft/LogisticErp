import FilterListIcon from "@mui/icons-material/FilterList";
import {
  Alert,
  Box,
  Button,
  Chip,
  Collapse,
  Stack,
  Typography,
  useMediaQuery,
  useTheme,
} from "@mui/material";
import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { ReactNode, useEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { DateField, formatDisplayDate } from "../DateField";
import { CLIENT_LIMIT, type ClientFacetState } from "./clientFacets";
import {
  Facet,
  FacetFilterCard,
  FacetValue,
  FILTER_LABEL_SX,
  FILTER_PANEL_SX,
} from "./FacetFilterCard";

/** Sunucu süzgeç alanı ↔ URL anahtarı ↔ liste ucu parametresi. */
export interface FacetFieldDef {
  /** `facets` yanıtındaki alan adı (ör. `plate`); kart içi aramada `facet=` değeri. */
  field: string;
  /** Paylaşılabilir adresteki anahtar (ör. `plaka`); çoklu değer tekrar edilir. */
  urlKey: string;
  /** Liste ve facets ucundaki parametre (ör. `vehicleId`). */
  apiParam: string;
  label: string;
  /** Değer çoksa kart içinde sunucu araması (`q`) açılır. */
  searchable?: boolean;
  /** Çip satırında tekli seçim (bir duruma tıklayınca diğerini kapatır; aynı çip tekrar tıklanırsa temizler). */
  exclusive?: boolean;
}

export interface DateRangeDef {
  label: string;
  fromKey: string;
  toKey: string;
  fromParam: string;
  toParam: string;
  fromLabel: string;
  toLabel: string;
}

/** Bir listenin süzgeç tanımı; liste sorgusu da aynı tanımla `filterApiParams` üzerinden kurulur. */
export interface FacetFilterConfig {
  /** Üstteki sayaçlı çip satırı (ör. durum grubu). */
  chips?: FacetFieldDef;
  /** Dinamik süzgeç kartları. */
  cards: FacetFieldDef[];
  dateRange?: DateRangeDef;
  /** Bar dışında yönetilen ama süzgeç sayılan anahtarlar (ör. serbest arama); "Temizle" siler. */
  extra?: { urlKey: string; apiParam: string }[];
  /** Herhangi bir süzgeç değişince adresten silinen anahtarlar (ör. sayfa numarası). */
  resetKeys?: string[];
}

function mappings(config: FacetFilterConfig): { urlKey: string; apiParam: string }[] {
  const fields = [...(config.chips ? [config.chips] : []), ...config.cards];
  const dates = config.dateRange
    ? [
        { urlKey: config.dateRange.fromKey, apiParam: config.dateRange.fromParam },
        { urlKey: config.dateRange.toKey, apiParam: config.dateRange.toParam },
      ]
    : [];
  return [...fields, ...dates, ...(config.extra ?? [])];
}

/** Adresteki süzgeç durumunu uç parametrelerine çevirir (boş değerler atlanır). */
export function filterApiParams(search: URLSearchParams, config: FacetFilterConfig) {
  const params = new URLSearchParams();
  for (const { urlKey, apiParam } of mappings(config)) {
    for (const value of search.getAll(urlKey)) {
      if (value.trim() !== "") {
        params.append(apiParam, value);
      }
    }
  }
  return params;
}

/**
 * Ortak dinamik süzgeç çubuğu (DA-1 1.14; Paket 4'te araç, sürücü, cari listelerine yayılır).
 * Üstte sayaçlı çipler, altında alan kartları ve tarih aralığı, en altta etkin süzgeç özeti +
 * "Temizle". Tüm durum adreste tutulur: bağlantı paylaşılabilir, geri tuşu önceki süzgece döner.
 * Sunucu modunda adetler `fetchFacets`'ten gelir; sunucu her alanı kendi süzgeci hariç sayar (kaskad).
 * İstemci modunda (P4-UI1a, `client`) adetler sayfanın `useClientFacets` hesabından gelir, kart içi
 * arama da istemcide yapılır; liste tam yüklenmediyse uyarı gösterilir.
 * P4b-F0: kök `id` + `data-testid="facet-filter-bar"`; değeri ve seçimi olmayan kart çizilmez;
 * `sm` altında kartlar ve tarih aralığı "Süzgeçler (n)" düğmesiyle açılır (çipler ve etkin süzgeç
 * özeti her zaman görünür, tablo ilk ekranda kalır); tarih alanları `DateField` (GG.AA.YYYY).
 */
export function FacetFilterBar({
  id,
  config,
  queryKey = [],
  fetchFacets,
  client,
  toolbarStart,
  toolbarEnd,
  stretchCards = false,
}: {
  id: string;
  config: FacetFilterConfig;
  /** Az sayıda alanı kalan boş sütunlara da yayar. */
  stretchCards?: boolean;
  /**
   * Verilirse en üstte tek satırlık araç çubuğu çizilir: solda bu öğeler (ör. arama, ek seçim),
   * ardından tarih aralığı, sağda `toolbarEnd` (ör. dışa aktarım). Kartlar da sıkı (tek satır) dizilir.
   */
  toolbarStart?: ReactNode;
  toolbarEnd?: ReactNode;
} & (
  | {
      queryKey: readonly unknown[];
      /** `params` uç parametreleridir; kart araması için `facet` ve `q` eklenmiş olarak gelir. */
      fetchFacets: (params: URLSearchParams) => Promise<Facet[]>;
      client?: undefined;
    }
  | { client: ClientFacetState; queryKey?: undefined; fetchFacets?: undefined }
)) {
  const { t } = useTranslation();
  const theme = useTheme();
  const narrow = useMediaQuery(theme.breakpoints.down("sm"));
  const [expanded, setExpanded] = useState(false);
  const [search, setSearch] = useSearchParams();
  const apiParams = filterApiParams(search, config);
  const filterKey = apiParams.toString();
  const facets = useQuery({
    queryKey: [...queryKey, "facets", filterKey],
    queryFn: () => fetchFacets!(apiParams),
    placeholderData: keepPreviousData,
    enabled: client === undefined,
  });
  const byField = new Map((client?.facets ?? facets.data ?? []).map((f) => [f.field, f]));

  // Seçili değerin etiketi, sonraki yanıtlarda (arama, kesilme) görünmese de özette kalır.
  const labels = useRef(new Map<string, string>());
  const facetList = client?.facets ?? facets.data;
  useEffect(() => {
    for (const facet of facetList ?? []) {
      for (const value of facet.values) {
        labels.current.set(`${facet.field}:${value.value}`, value.label);
      }
    }
  }, [facetList]);
  const labelOf = (field: string) => (value: string) =>
    byField.get(field)?.values.find((v) => v.value === value)?.label ??
    labels.current.get(`${field}:${value}`) ??
    value;

  const update = (mutate: (next: URLSearchParams) => void) =>
    setSearch((previous) => {
      const next = new URLSearchParams(previous);
      mutate(next);
      for (const key of config.resetKeys ?? []) {
        next.delete(key);
      }
      return next;
    });
  const toggle = (urlKey: string, value: string, checked: boolean) =>
    update((next) => {
      const values = next.getAll(urlKey).filter((v) => v !== value);
      if (checked) {
        values.push(value);
      }
      next.delete(urlKey);
      values.forEach((v) => next.append(urlKey, v));
    });
  const setSingle = (urlKey: string, value: string) =>
    update((next) => {
      if (value) {
        next.set(urlKey, value);
      } else {
        next.delete(urlKey);
      }
    });
  const clearAll = () =>
    update((next) => mappings(config).forEach(({ urlKey }) => next.delete(urlKey)));

  const facetSearch = (def: FacetFieldDef) => async (q: string) => {
    const params = new URLSearchParams(apiParams);
    params.set("facet", def.field);
    params.set("q", q);
    // Yalnız sunucu modunda çağrılır (istemci modunda kart araması yerelde).
    const result = await fetchFacets!(params);
    const values: FacetValue[] = result.find((facet) => facet.field === def.field)?.values ?? [];
    values.forEach((v) => labels.current.set(`${def.field}:${v.value}`, v.label));
    return values;
  };

  const active: { key: string; name: string; label: string; remove: () => void }[] = [];
  for (const def of [...(config.chips ? [config.chips] : []), ...config.cards]) {
    for (const value of search.getAll(def.urlKey)) {
      const label = labelOf(def.field)(value);
      active.push({
        key: `${def.urlKey}:${value}`,
        name: `${def.label}: ${label}`,
        label: `${def.label}: ${label}`,
        remove: () => toggle(def.urlKey, value, false),
      });
    }
  }
  const range = config.dateRange;
  if (range) {
    for (const [key, label] of [
      [range.fromKey, range.fromLabel],
      [range.toKey, range.toLabel],
    ] as const) {
      const value = search.get(key);
      if (value) {
        active.push({
          key,
          name: `${label}: ${formatDisplayDate(value) || value}`,
          label: `${label}: ${formatDisplayDate(value) || value}`,
          remove: () => setSingle(key, ""),
        });
      }
    }
  }
  for (const { urlKey } of config.extra ?? []) {
    const value = search.get(urlKey);
    if (value) {
      active.push({
        key: urlKey,
        name: `${t("common.filters.search")}: ${value}`,
        label: `${t("common.filters.search")}: ${value}`,
        remove: () => setSingle(urlKey, ""),
      });
    }
  }

  const chips = config.chips;
  const chipFacet = chips ? byField.get(chips.field) : undefined;
  const selectedChips = chips ? search.getAll(chips.urlKey) : [];

  const hasToolbar = toolbarStart !== undefined || toolbarEnd !== undefined;
  const dateBlock = (inGrid: boolean): ReactNode =>
    range ? (
      <Box
        component="section"
        aria-labelledby={`${id}-tarih-baslik`}
        sx={{
          display: "flex",
          minWidth: 0,
          // Izgarada başlık üstte; araç çubuğunda (2026-12-05) tarih alanlarının solunda, aynı hizada.
          ...(inGrid
            ? { flexDirection: "column", gap: 0.5, gridColumn: { sm: "span 2" } }
            : { alignItems: "center", gap: 1, width: { xs: "100%", sm: 440 } }),
        }}
      >
        <Typography
          id={`${id}-tarih-baslik`}
          component="h3"
          sx={{ ...FILTER_LABEL_SX, ...(inGrid ? {} : { whiteSpace: "nowrap", flexShrink: 0 }) }}
        >
          {range.label}
        </Typography>
        <Box sx={{ display: "flex", gap: 1, pt: inGrid ? 0.75 : 0, flex: 1, minWidth: 0 }}>
          <DateField
            id={`${id}-${range.fromKey}`}
            label={range.fromLabel}
            size="small"
            fullWidth
            value={search.get(range.fromKey) ?? ""}
            onChange={(value) => setSingle(range.fromKey, value)}
          />
          <DateField
            id={`${id}-${range.toKey}`}
            label={range.toLabel}
            size="small"
            fullWidth
            value={search.get(range.toKey) ?? ""}
            onChange={(value) => setSingle(range.toKey, value)}
          />
        </Box>
      </Box>
    ) : null;
  const panelId = `${id}-kartlar`;
  // Değeri ve seçimi olmayan kart çizilmez (yüklenirken de; boş kutu kalabalığı olmasın).
  const visibleCards = config.cards.filter(
    (def) =>
      (byField.get(def.field)?.values.length ?? 0) > 0 || search.getAll(def.urlKey).length > 0,
  );
  const grid: ReactNode =
    visibleCards.length > 0 || (range && !hasToolbar) ? (
      <Box
        sx={{
          ...FILTER_PANEL_SX,
          display: "grid",
          columnGap: 2,
          rowGap: 1.5,
          // 2026-12-02: tüm listelerde sıkı ızgara; geniş ekranda kartlar tek satıra sığar.
          gridTemplateColumns: `repeat(${stretchCards ? "auto-fit" : "auto-fill"}, minmax(min(100%, 125px), 1fr))`,
          alignItems: "end",
        }}
      >
        {visibleCards.map((def) => (
          <FacetFilterCard
            key={def.field}
            id={`${id}-${def.urlKey}`}
            title={def.label}
            facet={byField.get(def.field)}
            selected={search.getAll(def.urlKey)}
            onToggle={(value, checked) => toggle(def.urlKey, value, checked)}
            labelOf={labelOf(def.field)}
            search={def.searchable && !client ? facetSearch(def) : undefined}
            searchKey={[...queryKey, "facets", filterKey]}
            clientSearch={client !== undefined}
          />
        ))}
        {range && !hasToolbar && dateBlock(true)}
      </Box>
    ) : null;

  return (
    <Stack id={id} data-testid="facet-filter-bar" spacing={1.5} sx={{ mb: 2 }}>
      {hasToolbar && (
        <Box
          data-testid={`${id}-arac-cubugu`}
          sx={{ display: "flex", flexWrap: "wrap", gap: 1.5, alignItems: "flex-end" }}
        >
          {toolbarStart}
          {dateBlock(false)}
          {toolbarEnd && <Box sx={{ ml: { sm: "auto" } }}>{toolbarEnd}</Box>}
        </Box>
      )}
      {chips && (
        <Box
          role="group"
          aria-label={chips.label}
          sx={{ display: "flex", flexWrap: "wrap", gap: 1 }}
          data-testid={`${id}-cipler`}
        >
          {(chipFacet?.values ?? []).map((value) => {
            const pressed = selectedChips.includes(value.value);
            return (
              <Chip
                key={value.value}
                clickable
                aria-pressed={pressed}
                color={pressed ? "primary" : "default"}
                variant={pressed ? "filled" : "outlined"}
                label={`${value.label} ${value.count}`}
                onClick={() =>
                  chips.exclusive
                    ? setSingle(
                        chips.urlKey,
                        pressed && selectedChips.length === 1 ? "" : value.value,
                      )
                    : toggle(chips.urlKey, value.value, !pressed)
                }
              />
            );
          })}
        </Box>
      )}
      {narrow && grid ? (
        <Box>
          <Button
            size="small"
            variant="outlined"
            startIcon={<FilterListIcon />}
            aria-expanded={expanded}
            aria-controls={panelId}
            onClick={() => setExpanded((open) => !open)}
          >
            {t("common.filters.toggle", { count: active.length })}
          </Button>
          <Box id={panelId}>
            <Collapse in={expanded} unmountOnExit>
              <Box sx={{ pt: 1.5 }}>{grid}</Box>
            </Collapse>
          </Box>
        </Box>
      ) : (
        grid
      )}
      {client && !client.complete && (
        <Alert severity="info" variant="outlined" role="note" data-testid={`${id}-kismi`}>
          {client.serverPaged
            ? t(range ? "common.filters.partialServerDate" : "common.filters.partialServer", {
                limit: CLIENT_LIMIT,
              })
            : t("common.filters.partial", { limit: CLIENT_LIMIT })}
        </Alert>
      )}
      {active.length > 0 && (
        <Box
          role="group"
          aria-label={t("common.filters.active")}
          sx={{ display: "flex", flexWrap: "wrap", gap: 1, alignItems: "center" }}
        >
          <Typography variant="body2" color="text.secondary" component="span">
            {t("common.filters.active")}:
          </Typography>
          {active.map((item) => (
            <Chip
              key={item.key}
              size="small"
              label={item.label}
              aria-label={t("common.a11y.removeFilter", { filter: item.name })}
              onClick={item.remove}
              onDelete={item.remove}
            />
          ))}
          <Button size="small" onClick={clearAll}>
            {t("common.filters.clear")}
          </Button>
        </Box>
      )}
    </Stack>
  );
}
