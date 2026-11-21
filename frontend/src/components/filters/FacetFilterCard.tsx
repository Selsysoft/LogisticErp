import {
  Box,
  Checkbox,
  FormControlLabel,
  FormGroup,
  InputAdornment,
  Paper,
  TextField,
  Typography,
} from "@mui/material";
import SearchIcon from "@mui/icons-material/Search";
import { useQuery } from "@tanstack/react-query";
import { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { matchesTerm } from "./clientFacets";

/** Süzgeç alanının bir değeri (sunucu `FacetValue`): kimlik/enum değeri, etiket ve eşleşen kayıt adedi. */
export interface FacetValue {
  value: string;
  label: string;
  count: number;
}

/** Bir süzgeç alanının değerleri (sunucu `*Facet`); `truncated` = sınırdan fazla değer var. */
export interface Facet {
  field: string;
  values: FacetValue[];
  truncated: boolean;
}

/** Kart içi arama bu sayıdan çok değerde (ya da sunucu listeyi kestiyse) görünür. */
export const SEARCH_THRESHOLD = 8;
const SEARCH_DELAY_MS = 300;

/**
 * Tek süzgeç alanı kartı (DA-1 1.14): çoklu seçim kutuları, değer adedi; değer çoksa kart içinde
 * sunucu araması (`search(q)` ör. `?facet=plate&q=34`). Seçili değer aramada görünmese de listede
 * kalır, böylece kaldırılabilir. Etiket bilinmiyorsa `labelOf` (önbellek) kullanılır.
 * İstemci modunda (`clientSearch`, P4-UI1a) arama sunucuya gitmez; eldeki değerler etikette süzülür.
 */
export function FacetFilterCard({
  id,
  title,
  facet,
  selected,
  onToggle,
  labelOf,
  search,
  searchKey,
  clientSearch = false,
}: {
  /** Kararlı kimlik; başlık ve arama alanı kimlikleri bundan türer. */
  id: string;
  title: string;
  facet: Facet | undefined;
  selected: string[];
  onToggle: (value: string, checked: boolean) => void;
  labelOf: (value: string) => string;
  /** Kart içi sunucu araması; verilmezse arama alanı çıkmaz. */
  search?: (q: string) => Promise<FacetValue[]>;
  /** Arama sorgusunun önbellek anahtarı (süzgeç durumu dahil). */
  searchKey: readonly unknown[];
  /** Değerlerin tamamı eldeyse kart içi arama istemcide (gecikmesiz) yapılır. */
  clientSearch?: boolean;
}) {
  const { t } = useTranslation();
  const [text, setText] = useState("");
  const [term, setTerm] = useState("");
  useEffect(() => {
    const timer = setTimeout(() => setTerm(text.trim()), SEARCH_DELAY_MS);
    return () => clearTimeout(timer);
  }, [text]);

  const values = facet?.values ?? [];
  const searchable =
    (clientSearch || search !== undefined) &&
    (values.length > SEARCH_THRESHOLD || Boolean(facet?.truncated));
  const serverSearch = searchable && !clientSearch;
  const found = useQuery({
    queryKey: [...searchKey, "facet-search", id, term],
    queryFn: () => search!(term),
    enabled: serverSearch && term.length > 0,
  });
  const shown = !searchable
    ? values
    : clientSearch
      ? values.filter((value) => matchesTerm(value.label, text))
      : term.length > 0
        ? (found.data ?? [])
        : values;
  const missing = selected
    .filter((value) => !shown.some((v) => v.value === value))
    .map((value) => ({
      value,
      label: labelOf(value),
      count: values.find((v) => v.value === value)?.count ?? null,
    }));
  const rows: { value: string; label: string; count: number | null }[] = [...missing, ...shown];
  const titleId = `${id}-baslik`;

  return (
    <Paper
      component="section"
      aria-labelledby={titleId}
      sx={{ p: 1.5, minWidth: 0, display: "flex", flexDirection: "column", gap: 1 }}
    >
      <Typography id={titleId} component="h3" variant="subtitle2" sx={{ fontWeight: 600 }}>
        {title}
        {selected.length > 0 && ` (${selected.length})`}
      </Typography>
      {searchable && (
        <TextField
          id={`${id}-ara`}
          label={t("common.filters.searchIn", { name: title })}
          value={text}
          onChange={(event) => setText(event.target.value)}
          inputProps={{ spellCheck: false }}
          InputProps={{
            startAdornment: (
              <InputAdornment position="start">
                <SearchIcon fontSize="small" aria-hidden />
              </InputAdornment>
            ),
          }}
        />
      )}
      <Box sx={{ maxHeight: 220, overflowY: "auto" }}>
        <FormGroup>
          {rows.map((row) => (
            <FormControlLabel
              key={row.value}
              sx={{ mr: 0 }}
              control={
                <Checkbox
                  size="small"
                  checked={selected.includes(row.value)}
                  onChange={(event) => onToggle(row.value, event.target.checked)}
                />
              }
              label={row.count === null ? row.label : `${row.label} (${row.count})`}
            />
          ))}
        </FormGroup>
        {rows.length === 0 && (
          <Typography variant="body2" color="text.secondary">
            {found.isFetching ? t("common.loading") : t("common.filters.noValues")}
          </Typography>
        )}
      </Box>
      {facet?.truncated && !(searchable && term.length > 0) && (
        <Typography variant="caption" color="text.secondary">
          {t("common.filters.truncated")}
        </Typography>
      )}
    </Paper>
  );
}
