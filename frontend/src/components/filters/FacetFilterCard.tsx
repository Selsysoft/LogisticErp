import {
  Box,
  ButtonBase,
  Checkbox,
  ClickAwayListener,
  FormControlLabel,
  FormGroup,
  InputAdornment,
  Paper,
  Popper,
  TextField,
  Typography,
} from "@mui/material";
import { TOKENS } from "../../theme";
import ArrowDropDownIcon from "@mui/icons-material/ArrowDropDown";
import SearchIcon from "@mui/icons-material/Search";
import { useQuery } from "@tanstack/react-query";
import { useEffect, useRef, useState } from "react";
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
  const summaryId = `${id}-ozet`;
  const listId = `${id}-liste`;
  const triggerRef = useRef<HTMLButtonElement>(null);
  const [open, setOpen] = useState(false);
  const summary =
    selected.length === 0
      ? t("common.filters.all")
      : selected.length === 1
        ? labelOf(selected[0])
        : t("common.filters.selectedCount", { count: selected.length });

  return (
    <Box
      component="section"
      aria-labelledby={titleId}
      sx={{ minWidth: 0, display: "flex", flexDirection: "column", gap: 0.5 }}
    >
      <Typography id={titleId} component="h3" sx={FILTER_LABEL_SX}>
        {title}
        {selected.length > 0 && ` (${selected.length})`}
      </Typography>
      {/* ZTO `.filter-field`: tek satır açılır kutu; değerler tıklanınca açılan listede. */}
      <ButtonBase
        ref={triggerRef}
        type="button"
        aria-haspopup="dialog"
        aria-expanded={open}
        aria-controls={open ? listId : undefined}
        aria-labelledby={`${titleId} ${summaryId}`}
        onClick={() => setOpen((value) => !value)}
        sx={FILTER_TRIGGER_SX(selected.length > 0)}
      >
        <Box
          component="span"
          id={summaryId}
          sx={{ overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" }}
        >
          {summary}
        </Box>
        <ArrowDropDownIcon fontSize="small" aria-hidden />
      </ButtonBase>
      <Popper
        open={open}
        anchorEl={triggerRef.current}
        placement="bottom-start"
        // Değerler alanın kendi bölümünde çizilir (ekran okuyucu ve testler için alanın parçası).
        disablePortal
        sx={{ zIndex: (theme) => theme.zIndex.modal }}
      >
        <ClickAwayListener
          onClickAway={(event) => {
            if (triggerRef.current?.contains(event.target as Node)) return;
            setOpen(false);
          }}
        >
          <Paper
            id={listId}
            role="dialog"
            aria-labelledby={titleId}
            elevation={6}
            onKeyDown={(event) => {
              if (event.key === "Escape") {
                setOpen(false);
                triggerRef.current?.focus();
              }
            }}
            sx={{
              mt: 0.5,
              p: 1,
              width: Math.max(triggerRef.current?.offsetWidth ?? 0, 240),
              maxWidth: "calc(100vw - 32px)",
              display: "flex",
              flexDirection: "column",
              gap: 1,
            }}
          >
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
            <Box sx={FILTER_LIST_SX}>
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
          </Paper>
        </ClickAwayListener>
      </Popper>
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
 * Açılır kutu (ZTO `.filter-field`): beyaz, ince kenarlı tek satır; seçim varsa kenar birincil
 * renkte. Odakta birincil kenar + halka (ZTO `.filter-field:focus`).
 */
const FILTER_TRIGGER_SX = (active: boolean) =>
  ({
    width: "100%",
    minWidth: 0,
    justifyContent: "space-between",
    gap: 0.5,
    background: P.fieldBackground,
    border: `1px solid ${active ? TOKENS.primary.main : P.fieldBorder}`,
    borderRadius: `${P.fieldRadius}px`,
    px: 1.25,
    py: 0.75,
    fontSize: P.fontSize,
    lineHeight: 1.5,
    color: TOKENS.text.primary,
    fontWeight: active ? 600 : 400,
    textAlign: "left",
    "&:hover": { borderColor: TOKENS.primary.main },
    "&.Mui-focusVisible, &:focus-visible": {
      borderColor: TOKENS.primary.main,
      outline: `2px solid ${TOKENS.focusRing}`,
      outlineOffset: 1,
    },
  }) as const;

/** Açılan listedeki değerler: sıkı satırlar, uzun listede kaydırma. */
const FILTER_LIST_SX = {
  maxHeight: 280,
  overflowY: "auto",
} as const;

const FILTER_OPTION_SX = {
  mr: 0,
  ml: 0,
  "& .MuiCheckbox-root": { p: 0.5 },
  "& .MuiFormControlLabel-label": { fontSize: P.fontSize, lineHeight: 1.3 },
} as const;
