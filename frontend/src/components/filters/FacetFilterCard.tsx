import {
  Box,
  Checkbox,
  FormControlLabel,
  FormGroup,
  InputAdornment,
  TextField,
  Typography,
} from "@mui/material";
import { TOKENS } from "../../theme";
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
    <Box
      component="section"
      aria-labelledby={titleId}
      sx={{ minWidth: 0, display: "flex", flexDirection: "column", gap: 0.75 }}
    >
      <Typography id={titleId} component="h3" sx={FILTER_LABEL_SX}>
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
      <Box sx={FILTER_FIELD_SX}>
        <FormGroup>
          {rows.map((row) => (
            <FormControlLabel
              key={row.value}
              sx={FILTER_OPTION_SX}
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
    </Box>
  );
}

const P = TOKENS.filterPanel;

/** Tüm süzgeç alanlarını saran panel (ZTO `.erp-filter-card`). */
export const FILTER_PANEL_SX = {
  background: P.background,
  border: `1px solid ${P.border}`,
  borderRadius: `${P.radius}px`,
  boxShadow: P.shadow,
  p: "15px",
} as const;

/** Alan başlığı (ZTO `.filter-label`): küçük, kalın, büyük harf, gri. */
export const FILTER_LABEL_SX = {
  fontSize: P.labelSize,
  fontWeight: 600,
  color: P.label,
  textTransform: "uppercase",
  letterSpacing: "0.5px",
  lineHeight: 1.4,
} as const;

/**
 * Değer kutusu (ZTO `.filter-field`): beyaz, ince kenarlı. Sıkı satırlarla 7 değer kaydırmasız
 * sığar; daha çoğunda kutu içinde kaydırılır.
 */
const FILTER_FIELD_SX = {
  background: P.fieldBackground,
  border: `1px solid ${P.fieldBorder}`,
  borderRadius: `${P.fieldRadius}px`,
  px: 1,
  py: 0.5,
  maxHeight: 200,
  overflowY: "auto",
} as const;

const FILTER_OPTION_SX = {
  mr: 0,
  ml: 0,
  "& .MuiCheckbox-root": { p: 0.5 },
  "& .MuiFormControlLabel-label": { fontSize: P.fontSize, lineHeight: 1.3 },
} as const;
