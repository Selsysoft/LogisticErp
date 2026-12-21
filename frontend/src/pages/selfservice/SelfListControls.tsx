import SearchIcon from "@mui/icons-material/Search";
import {
  Alert,
  Box,
  Button,
  InputAdornment,
  MenuItem,
  Pagination,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { DateField } from "../../components/DateField";

export const SELF_PAGE_SIZES = [10, 25, 50, 100] as const;

interface SelfListFilterOptions<T> {
  dateOf?: (item: T) => string | null | undefined;
  searchOf?: (item: T) => string;
  defaultSize?: number;
}

/**
 * Şoför ekranları ortak istemci filtre ve sayfalama kancası: başlangıç/bitiş tarihi, metin arama ve
 * 10/25/50/100 satır seçimi. Filtre değiştiğinde sayfa 1'e döner.
 */
export function useSelfListFilter<T>(
  items: readonly T[] | undefined,
  { dateOf, searchOf, defaultSize = 10 }: SelfListFilterOptions<T> = {},
) {
  const [from, setFromState] = useState("");
  const [to, setToState] = useState("");
  const [query, setQueryState] = useState("");
  const [pageSize, setPageSizeState] = useState(defaultSize);
  const [page, setPage] = useState(1);

  const setFrom = (value: string) => {
    setFromState(value);
    setPage(1);
  };
  const setTo = (value: string) => {
    setToState(value);
    setPage(1);
  };
  const setQuery = (value: string) => {
    setQueryState(value);
    setPage(1);
  };
  const setPageSize = (value: number) => {
    setPageSizeState(value);
    setPage(1);
  };
  const clear = () => {
    setFromState("");
    setToState("");
    setQueryState("");
    setPage(1);
  };

  const normalizedQuery = query.trim().toLocaleLowerCase("tr-TR");
  const filtered = useMemo(() => {
    const source = items ?? [];
    if (!from && !to && !normalizedQuery) return [...source];
    return source.filter((item) => {
      if ((from || to) && dateOf) {
        const raw = (dateOf(item) ?? "").slice(0, 10);
        if (!raw) return false;
        if (from && raw < from) return false;
        if (to && raw > to) return false;
      }
      if (normalizedQuery && searchOf) {
        const hay = searchOf(item).toLocaleLowerCase("tr-TR");
        if (!hay.includes(normalizedQuery)) return false;
      }
      return true;
    });
  }, [items, from, to, normalizedQuery, dateOf, searchOf]);

  const total = filtered.length;
  const totalPages = Math.max(1, Math.ceil(total / pageSize));
  const currentPage = Math.min(page, totalPages);
  const startIndex = total === 0 ? 0 : (currentPage - 1) * pageSize;
  const pageItems = useMemo(
    () => filtered.slice(startIndex, startIndex + pageSize),
    [filtered, startIndex, pageSize],
  );
  const hasFilter = Boolean(from || to || query.trim());

  return {
    from,
    setFrom,
    to,
    setTo,
    query,
    setQuery,
    page: currentPage,
    setPage,
    pageSize,
    setPageSize,
    clear,
    hasFilter,
    filtered,
    pageItems,
    total,
    totalPages,
    start: total === 0 ? 0 : startIndex + 1,
    end: Math.min(startIndex + pageSize, total),
  };
}

/** Tarih aralığı + arama + sayfa boyutu (10/25/50/100) şeridi; dar telefonda kayma yapmaz. */
export function SelfListFilterBar({
  from,
  onFromChange,
  to,
  onToChange,
  query,
  onQueryChange,
  pageSize,
  onPageSizeChange,
  hasFilter,
  onClear,
  showDate = true,
  showSearch = true,
  searchPlaceholder,
}: {
  from: string;
  onFromChange: (value: string) => void;
  to: string;
  onToChange: (value: string) => void;
  query: string;
  onQueryChange: (value: string) => void;
  pageSize: number;
  onPageSizeChange: (value: number) => void;
  hasFilter: boolean;
  onClear: () => void;
  showDate?: boolean;
  showSearch?: boolean;
  searchPlaceholder?: string;
}) {
  const { t } = useTranslation();
  return (
    <Box
      sx={{
        p: 1.25,
        borderRadius: 1.5,
        border: "1px solid",
        borderColor: "divider",
        bgcolor: "#f8fafc",
      }}
    >
      <Stack spacing={1}>
        {showSearch && (
          <TextField
            size="small"
            fullWidth
            label={t("driverSelf.listControls.search")}
            placeholder={searchPlaceholder ?? t("driverSelf.listControls.searchPlaceholder")}
            value={query}
            onChange={(event) => onQueryChange(event.target.value)}
            sx={{ bgcolor: "#ffffff" }}
            InputProps={{
              startAdornment: (
                <InputAdornment position="start">
                  <SearchIcon fontSize="small" sx={{ color: "text.secondary" }} />
                </InputAdornment>
              ),
            }}
          />
        )}
        <Box
          sx={{
            display: "grid",
            gridTemplateColumns: showDate
              ? {
                  xs: "minmax(0, 1fr) minmax(0, 1fr)",
                  sm: "minmax(0, 1fr) minmax(0, 1fr) 110px auto",
                }
              : { xs: "minmax(0, 1fr) auto", sm: "130px auto" },
            gap: 1,
            alignItems: "center",
          }}
        >
          {showDate && (
            <>
              <DateField
                size="small"
                label={t("driverSelf.listControls.from")}
                value={from}
                onChange={onFromChange}
                fullWidth
              />
              <DateField
                size="small"
                label={t("driverSelf.listControls.to")}
                value={to}
                onChange={onToChange}
                fullWidth
              />
            </>
          )}
          <TextField
            select
            size="small"
            label={t("driverSelf.listControls.pageSize")}
            value={pageSize}
            onChange={(event) => onPageSizeChange(Number(event.target.value))}
            sx={{ bgcolor: "#ffffff", minWidth: 96 }}
          >
            {SELF_PAGE_SIZES.map((size) => (
              <MenuItem key={size} value={size}>
                {size}
              </MenuItem>
            ))}
          </TextField>
          {hasFilter && (
            <Button
              size="small"
              variant="outlined"
              onClick={onClear}
              sx={{ whiteSpace: "nowrap", minHeight: 40 }}
            >
              {t("driverSelf.listControls.clear")}
            </Button>
          )}
        </Box>
      </Stack>
    </Box>
  );
}

/** Kayıt sayacı + sayfa numaraları; filtre sonucu boşsa açık bilgi verir. */
export function SelfListPagination({
  total,
  start,
  end,
  page,
  totalPages,
  onPageChange,
  hasFilter,
}: {
  total: number;
  start: number;
  end: number;
  page: number;
  totalPages: number;
  onPageChange: (page: number) => void;
  hasFilter: boolean;
}) {
  const { t } = useTranslation();
  if (total === 0) {
    return hasFilter ? <Alert severity="info">{t("driverSelf.listControls.noMatch")}</Alert> : null;
  }
  return (
    <Stack
      direction={{ xs: "column", sm: "row" }}
      spacing={1}
      sx={{ alignItems: "center", justifyContent: "space-between", pt: 0.5 }}
    >
      <Typography variant="caption" color="text.secondary">
        {t("driverSelf.listControls.showing", { total, start, end })}
      </Typography>
      {totalPages > 1 && (
        <Pagination
          count={totalPages}
          page={page}
          onChange={(_, value) => onPageChange(value)}
          size="small"
          shape="rounded"
          color="primary"
        />
      )}
    </Stack>
  );
}
