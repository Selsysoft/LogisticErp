import {
  Alert,
  Box,
  Button,
  Checkbox,
  FormControlLabel,
  MenuItem,
  Paper,
  Snackbar,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useSearchParams } from "react-router-dom";
import { apiGet, apiRequest } from "../../../api/client";
import { DateField, formatDisplayDate } from "../../../components/DateField";
import { ErrorState } from "../../../components/ErrorState";
import {
  FacetFilterBar,
  FacetFilterConfig,
  filterApiParams,
} from "../../../components/filters/FacetFilterBar";
import { Facet } from "../../../components/filters/FacetFilterCard";
import { UrlSearchField } from "../../../components/filters/UrlSearchField";
import { PageHeader } from "../../../components/PageHeader";
import {
  DataTable,
  formatAmount,
  normalizeAmount,
  QueryState,
  today,
  useCan,
} from "../../finance/common";
import { Page } from "../../finance/types";
import { useListEmpty } from "../../operations/listTools";

/** Liste satırı (SalaryDefinitionRowResponse); açık borç yalnız kayıt yanıtında gelir (`debts`). */
export interface SalaryRow {
  personnelId: string;
  fullName: string;
  position: string | null;
  companyName: string | null;
  branchName: string | null;
  definitionId: string | null;
  officialNet: number | null;
  cashNet: number | null;
  currency: string | null;
  validFrom: string | null;
  validTo: string | null;
  /** DA-20b P3: MONTHLY (boş) ya da TRIP_FEE (sefer ücreti her şey dahil). */
  payModel?: "MONTHLY" | "TRIP_FEE" | null;
  tripFee?: number | null;
  /** DA-23: sefer ücretinin parası (resmi maaş `currency`). */
  tripFeeCurrency?: string | null;
}

interface BulkResponse {
  saved: number;
  rows: { personnelId: string; openDebt: number | null }[];
}

interface Draft {
  official: string;
  cash: string;
  validFrom: string;
  trip: boolean;
  tripFee: string;
  tripFeeCurrency: string;
  currency: string;
}

const CURRENCIES = ["TRY", "USD", "EUR"];

const SEARCH_KEY = "ara";
const PAGE_KEY = "sayfa";
const SIZE_KEY = "boyut";
const DEFAULT_CURRENCY = "TRY";
/** Yurt dışı şoförün sefer ücreti varsayılan olarak döviz. */
const TRIP_FEE_CURRENCY = "USD";

const fetchFacets = (params: URLSearchParams) =>
  apiGet<Facet[]>(`/personnel/salary-definitions/facets?${params}`);

/** Girilen tutar metni (ondalık virgül ya da nokta, en çok 2 hane); geçersizse null. */
export function parseMoneyInput(text: string): number | null {
  const normalized = normalizeAmount(text);
  return /^\d+(\.\d{1,2})?$/.test(normalized) ? Number(normalized) : null;
}

const toText = (value: number | null | undefined) =>
  value === null || value === undefined ? "" : String(value).replace(".", ",");

const baseDraft = (row: SalaryRow): Draft => ({
  official: toText(row.officialNet),
  cash: toText(row.cashNet),
  validFrom: row.validFrom ?? today(),
  trip: row.payModel === "TRIP_FEE",
  tripFee: toText(row.tripFee),
  tripFeeCurrency: row.tripFeeCurrency ?? TRIP_FEE_CURRENCY,
  currency: row.currency ?? "TRY",
});

const sameDraft = (a: Draft, b: Draft) =>
  a.official === b.official &&
  a.cash === b.cash &&
  a.validFrom === b.validFrom &&
  a.trip === b.trip &&
  a.tripFee === b.tripFee &&
  a.tripFeeCurrency === b.tripFeeCurrency &&
  a.currency === b.currency;

function useSalaryFilters(): FacetFilterConfig {
  const { t } = useTranslation();
  const label = (name: string) => t(`salary.filters.${name}`);
  return {
    chips: { field: "defined", urlKey: "tanim", apiParam: "defined", label: label("defined") },
    cards: [
      { field: "company", urlKey: "sirket", apiParam: "companyId", label: label("company") },
      { field: "branch", urlKey: "is-yeri", apiParam: "branchId", label: label("branch") },
      { field: "position", urlKey: "gorev", apiParam: "position", label: label("position") },
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
    resetKeys: [PAGE_KEY],
  };
}

/**
 * Maaş tanımı (P8-F1, 9.4/9.23): aramalı dinamik süzgeçli liste; tabloda satır içi düzenleme
 * (Ana ödeme = resmi net, Ek ödeme = elden net, geçerlilik başlangıcı) ve tek istekte toplu kayıt.
 * PAYROLL_MANAGE yoksa salt okunur. Defter yazılmaz; açık borç yalnız bilgi notudur.
 */
export function SalaryDefinitionPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canManage = useCan("PAYROLL_MANAGE");
  const config = useSalaryFilters();
  const listEmpty = useListEmpty(config);
  const [search, setSearch] = useSearchParams();
  const page = Math.max(0, Number(search.get(PAGE_KEY) ?? 0) || 0);
  const size = Number(search.get(SIZE_KEY) ?? 20) || 20;
  const params = filterApiParams(search, config);
  params.set("page", String(page));
  params.set("size", String(size));
  params.set("sort", "fullName,asc");

  const list = useQuery({
    queryKey: ["personnel", "salary-definitions", "list", params.toString()],
    queryFn: () => apiGet<Page<SalaryRow>>(`/personnel/salary-definitions?${params}`),
    placeholderData: keepPreviousData,
  });
  const [drafts, setDrafts] = useState<Record<string, Draft>>({});
  const [names, setNames] = useState<Record<string, string>>({});
  const [debts, setDebts] = useState<Record<string, number | null>>({});
  const [problems, setProblems] = useState<string[]>([]);
  const [fieldErrors, setFieldErrors] = useState<Record<string, Set<string>>>({});
  const [notice, setNotice] = useState<string | null>(null);
  const rows = list.data?.content ?? [];

  const draftOf = (row: SalaryRow) => drafts[row.personnelId] ?? baseDraft(row);
  const edit = (row: SalaryRow, patch: Partial<Draft>) => {
    setProblems([]);
    setFieldErrors((current) => {
      if (!current[row.personnelId]) return current;
      const copy = { ...current };
      delete copy[row.personnelId];
      return copy;
    });
    setNames((current) => ({ ...current, [row.personnelId]: row.fullName }));
    const next = { ...draftOf(row), ...patch };
    setDrafts((current) => {
      const copy = { ...current };
      if (sameDraft(next, baseDraft(row))) delete copy[row.personnelId];
      else copy[row.personnelId] = next;
      return copy;
    });
  };
  const dirtyCount = Object.keys(drafts).length;

  const save = useMutation({
    mutationFn: (body: { rows: unknown[] }) =>
      apiRequest<BulkResponse>("POST", "/personnel/salary-definitions/bulk", body),
    onSuccess: (result) => {
      setDebts((current) => ({
        ...current,
        ...Object.fromEntries(result.rows.map((row) => [row.personnelId, row.openDebt])),
      }));
      setDrafts({});
      setNotice(t("salary.saved", { count: result.saved }));
      void client.invalidateQueries({ queryKey: ["personnel", "salary-definitions"] });
    },
  });

  const submit = () => {
    const errors: string[] = [];
    const bad: Record<string, Set<string>> = {};
    const mark = (id: string, ...keys: string[]) => {
      bad[id] ??= new Set();
      keys.forEach((k) => bad[id].add(k));
    };
    const body: Record<string, unknown>[] = [];
    for (const [id, draft] of Object.entries(drafts)) {
      const name = names[id] ?? id;
      const official = draft.official.trim() === "" ? 0 : parseMoneyInput(draft.official);
      const cash = draft.cash.trim() === "" ? 0 : parseMoneyInput(draft.cash);
      const tripFee = draft.trip ? parseMoneyInput(draft.tripFee) : null;
      if (official === null || cash === null) {
        errors.push(t("salary.errors.amount", { name }));
        if (official === null) mark(id, "official");
        if (cash === null) mark(id, "cash");
      } else if (draft.trip && (tripFee === null || tripFee <= 0)) {
        errors.push(t("salary.errors.tripFee", { name }));
        mark(id, "tripFee");
      } else if (draft.trip && cash !== 0) {
        errors.push(t("salary.errors.tripFeeCash", { name }));
        mark(id, "cash");
      } else if (!draft.trip && draft.official.trim() === "" && draft.cash.trim() === "") {
        errors.push(t("salary.errors.bothEmpty", { name }));
        mark(id, "official", "cash");
      } else if (!draft.validFrom) {
        errors.push(t("salary.errors.validFrom", { name }));
        mark(id, "validFrom");
      } else {
        body.push({
          personnelId: id,
          officialNet: official,
          cashNet: cash,
          currency: draft.currency,
          validFrom: draft.validFrom,
          validTo: null,
          payModel: draft.trip ? "TRIP_FEE" : "MONTHLY",
          tripFee: draft.trip ? tripFee : null,
          tripFeeCurrency: draft.trip ? draft.tripFeeCurrency : null,
        });
      }
    }
    setProblems(errors);
    setFieldErrors(bad);
    if (errors.length === 0 && body.length > 0) save.mutate({ rows: body });
  };

  const setParam = (key: string, value: string | null) =>
    setSearch((previous) => {
      const next = new URLSearchParams(previous);
      if (value === null) next.delete(key);
      else next.set(key, value);
      return next;
    });

  // Sunucu etiketi "true/false" olan tanım durumu çipi Türkçe gösterilir.
  const facets = async (query: URLSearchParams) =>
    (await fetchFacets(query)).map((facet) =>
      facet.field === "defined"
        ? {
            ...facet,
            values: facet.values.map((value) => ({
              ...value,
              label: t(
                value.value === "true"
                  ? "salary.filters.definedTrue"
                  : "salary.filters.definedFalse",
              ),
            })),
          }
        : facet,
    );

  const money = (row: SalaryRow, value: number | null) =>
    value === null ? "—" : `${formatAmount(value)} ${row.currency ?? DEFAULT_CURRENCY}`;
  const amountCell = (row: SalaryRow, key: "official" | "cash") => {
    if (!canManage) return money(row, key === "official" ? row.officialNet : row.cashNet);
    const text = draftOf(row)[key];
    return (
      <TextField
        size="small"
        value={text}
        onChange={(event) => edit(row, { [key]: event.target.value })}
        error={
          (text.trim() !== "" && parseMoneyInput(text) === null) ||
          Boolean(fieldErrors[row.personnelId]?.has(key))
        }
        inputProps={{
          inputMode: "decimal",
          "aria-label": `${t(`salary.columns.${key}`)} — ${row.fullName}`,
        }}
        sx={{ minWidth: 120 }}
      />
    );
  };
  const debtOf = (row: SalaryRow) => Number(debts[row.personnelId] ?? 0);
  const tripCell = (row: SalaryRow) => {
    if (!canManage) {
      return row.payModel === "TRIP_FEE" && row.tripFee != null
        ? `${formatAmount(row.tripFee)} ${row.tripFeeCurrency ?? row.currency ?? DEFAULT_CURRENCY}`
        : "—";
    }
    const draft = draftOf(row);
    return (
      <Stack direction="row" spacing={1} alignItems="center" justifyContent="flex-end">
        <FormControlLabel
          control={
            <Checkbox
              size="small"
              checked={draft.trip}
              inputProps={{ "aria-label": `${t("salary.tripFeeSwitch")} — ${row.fullName}` }}
              onChange={(event) =>
                edit(row, {
                  trip: event.target.checked,
                  ...(event.target.checked ? { cash: "0" } : { tripFee: "" }),
                })
              }
            />
          }
          label={t("salary.tripFeeSwitch")}
        />
        {draft.trip && (
          <TextField
            size="small"
            value={draft.tripFee}
            onChange={(event) => edit(row, { tripFee: event.target.value })}
            error={
              (draft.tripFee.trim() !== "" && parseMoneyInput(draft.tripFee) === null) ||
              Boolean(fieldErrors[row.personnelId]?.has("tripFee"))
            }
            inputProps={{
              inputMode: "decimal",
              "aria-label": `${t("salary.columns.tripFee")} — ${row.fullName}`,
            }}
            sx={{ minWidth: 110 }}
          />
        )}
        {draft.trip && (
          <TextField
            select
            size="small"
            value={draft.tripFeeCurrency}
            onChange={(event) => edit(row, { tripFeeCurrency: event.target.value })}
            inputProps={{
              "aria-label": `${t("salary.tripFeeCurrency")} — ${row.fullName}`,
            }}
            sx={{ minWidth: 80 }}
          >
            {CURRENCIES.map((code) => (
              <MenuItem key={code} value={code}>
                {code}
              </MenuItem>
            ))}
          </TextField>
        )}
      </Stack>
    );
  };
  const currencyCell = (row: SalaryRow) =>
    canManage ? (
      <TextField
        select
        size="small"
        value={draftOf(row).currency}
        onChange={(event) => edit(row, { currency: event.target.value })}
        inputProps={{ "aria-label": `${t("salary.columns.currency")} — ${row.fullName}` }}
        sx={{ minWidth: 80 }}
      >
        {CURRENCIES.map((code) => (
          <MenuItem key={code} value={code}>
            {code}
          </MenuItem>
        ))}
      </TextField>
    ) : (
      (row.currency ?? DEFAULT_CURRENCY)
    );

  return (
    <>
      <PageHeader
        title={t("salary.title")}
        subtitle={t("salary.subtitle")}
        module={t("nav.personnel")}
        actions={
          canManage ? (
            <Button
              variant="contained"
              disabled={dirtyCount === 0 || save.isPending}
              onClick={submit}
            >
              {dirtyCount > 0
                ? t("salary.saveAllCount", { count: dirtyCount })
                : t("salary.saveAll")}
            </Button>
          ) : undefined
        }
      />
      <Stack spacing={2}>
        <UrlSearchField
          id="maas-ara"
          urlKey={SEARCH_KEY}
          label={t("salary.search")}
          helperText={t("salary.searchHint")}
        />
        <FacetFilterBar
          id="maas-suzgec"
          config={config}
          queryKey={["personnel", "salary-definitions"]}
          fetchFacets={facets}
        />
        {!canManage && <Alert severity="info">{t("salary.readOnly")}</Alert>}
        <Alert severity="info">{t("salary.tripFeeHint")}</Alert>
        {problems.length > 0 && (
          <Alert severity="error">
            {problems.map((problem) => (
              <div key={problem}>{problem}</div>
            ))}
          </Alert>
        )}
        {save.error && <ErrorState error={save.error} />}
        <Paper sx={{ p: 0 }}>
          <QueryState isPending={list.isPending} error={list.error} />
          {list.data && (
            <DataTable
              rows={rows}
              rowKey={(row) => row.personnelId}
              empty={listEmpty({
                title: t("salary.empty"),
                description: t("salary.emptyHint"),
                action: (
                  <Button component={RouterLink} to="/personnel" variant="contained">
                    {t("salary.toPersonnel")}
                  </Button>
                ),
              })}
              pagination={{
                count: list.data.totalElements,
                page,
                size,
                onPage: (next) => setParam(PAGE_KEY, next > 0 ? String(next) : null),
                onSize: (next) => setParam(SIZE_KEY, String(next)),
              }}
              columns={[
                { id: "person", header: t("salary.columns.person"), render: (r) => r.fullName },
                {
                  id: "place",
                  header: t("salary.columns.place"),
                  render: (r) => [r.companyName, r.branchName].filter(Boolean).join(" › ") || "—",
                },
                {
                  id: "position",
                  header: t("salary.columns.position"),
                  render: (r) => r.position ?? "—",
                },
                {
                  id: "official",
                  header: t("salary.columns.official"),
                  align: "right",
                  render: (r) => amountCell(r, "official"),
                },
                {
                  id: "cash",
                  header: t("salary.columns.cash"),
                  align: "right",
                  render: (r) => (
                    <Box>
                      {amountCell(r, "cash")}
                      {debtOf(r) > 0 && (
                        <Typography variant="caption" color="warning.main" display="block">
                          {t("salary.debt", {
                            amount: `${formatAmount(debtOf(r))} ${r.currency ?? DEFAULT_CURRENCY}`,
                          })}
                        </Typography>
                      )}
                    </Box>
                  ),
                },
                {
                  id: "tripFee",
                  header: t("salary.columns.tripFee"),
                  align: "right",
                  render: (r) => tripCell(r),
                },
                {
                  id: "currency",
                  header: t("salary.columns.currency"),
                  render: (r) => currencyCell(r),
                },
                {
                  id: "validFrom",
                  header: t("salary.columns.validFrom"),
                  render: (r) =>
                    canManage ? (
                      <DateField
                        size="small"
                        label={`${t("salary.columns.validFrom")} — ${r.fullName}`}
                        value={draftOf(r).validFrom}
                        error={
                          !draftOf(r).validFrom ||
                          Boolean(fieldErrors[r.personnelId]?.has("validFrom"))
                        }
                        onChange={(iso) => edit(r, { validFrom: iso })}
                      />
                    ) : r.validFrom ? (
                      formatDisplayDate(r.validFrom)
                    ) : (
                      t("salary.undefined")
                    ),
                },
              ]}
            />
          )}
        </Paper>
      </Stack>
      <Snackbar
        open={notice !== null}
        autoHideDuration={4000}
        onClose={() => setNotice(null)}
        message={notice ?? ""}
      />
    </>
  );
}
