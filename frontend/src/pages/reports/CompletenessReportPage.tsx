import { Button, Chip, Link, MenuItem, Paper, Stack, TextField, Typography } from "@mui/material";
import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useSearchParams } from "react-router-dom";
import { apiGet } from "../../api/client";
import { missingCodeLabel, sortMissing } from "../../components/completeness/completenessFacets";
import type { MissingItem } from "../../components/completeness/MissingStatusIcon";
import { EmptyState } from "../../components/EmptyState";
import completenessTr from "../../locales/tr/completeness";
import { paymentApprovalPath } from "../../zto/finans/navItems";
import { DataTable, QueryState } from "../finance/common";

export const COMPLETENESS_SUBJECTS = [
  "SHIPMENT",
  "VEHICLE",
  "DRIVER",
  "PERSONNEL",
  "ACCOUNT",
  "EXPENSE",
  "PAYMENT_EVIDENCE",
  "ASSET_ASSIGNMENT",
] as const;
export type CompletenessSubject = (typeof COMPLETENESS_SUBJECTS)[number];

export interface CompletenessReportRow {
  id: string;
  name: string;
  missing: MissingItem[];
}

export interface CompletenessReportGroup {
  subject: CompletenessSubject;
  total: number;
  truncated: boolean;
  rows: CompletenessReportRow[];
}

const SUBJECT_KEY = "tur";
const CODE_KEY = "kod";
const SEARCH_KEY = "ara";
const FILTER_KEYS = [SUBJECT_KEY, CODE_KEY, SEARCH_KEY];

/** Satırdan ilgili kartın adresi (çekmece/ayrıntı sayfası). */
export function cardPath(subject: CompletenessSubject, id: string): string {
  switch (subject) {
    case "SHIPMENT":
      return `/operations/shipments/${id}`;
    case "VEHICLE":
      return `/fleet/vehicles?arac=${id}`;
    case "DRIVER":
      return `/fleet/drivers?surucu=${id}`;
    case "ACCOUNT":
      return `/crm/customers/${id}`;
    case "EXPENSE":
      return "/fleet/expenses";
    case "PAYMENT_EVIDENCE":
      // P6-B5: onay kutusundan ödenen talebin dekontu Ödeme Onay ekranında yüklenir.
      return paymentApprovalPath("completed");
    case "ASSET_ASSIGNMENT":
      return "/fleet/assignments";
    default:
      return "/personnel";
  }
}

/** Eksik kodları: kuralların kod kataloğu `completeness.codes` altındadır. */
const CODE_OPTIONS = Object.keys(completenessTr.codes);

/**
 * Eksikler raporu (P5-F4): varlık türüne göre gruplu; satırdan ilgili karta gidilir. Süzgeç adreste
 * (`?tur=&kod=&ara=`); eksik giderilince ilgili sorgular geçersizleşir, satır kaybolur.
 */
export function CompletenessReportPage() {
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const subjects = params.getAll(SUBJECT_KEY);
  const codes = params.getAll(CODE_KEY);
  const search = params.get(SEARCH_KEY) ?? "";
  const filtered = FILTER_KEYS.some((key) => params.has(key));

  const query = new URLSearchParams();
  subjects.forEach((value) => query.append("subject", value));
  codes.forEach((value) => query.append("code", value));
  if (search.trim()) query.set("search", search.trim());
  const report = useQuery({
    queryKey: ["reports", "completeness", query.toString()],
    queryFn: () =>
      apiGet<CompletenessReportGroup[]>(
        `/reports/completeness${query.size > 0 ? `?${query}` : ""}`,
      ),
    placeholderData: keepPreviousData,
  });

  const setMulti = (key: string, values: string[]) =>
    setParams(
      (previous) => {
        const next = new URLSearchParams(previous);
        next.delete(key);
        values.forEach((value) => next.append(key, value));
        return next;
      },
      { replace: true },
    );
  const setSearch = (value: string) =>
    setParams(
      (previous) => {
        const next = new URLSearchParams(previous);
        if (value) next.set(SEARCH_KEY, value);
        else next.delete(SEARCH_KEY);
        return next;
      },
      { replace: true },
    );
  const reset = () =>
    setParams(
      (previous) => {
        const next = new URLSearchParams(previous);
        FILTER_KEYS.forEach((key) => next.delete(key));
        return next;
      },
      { replace: true },
    );

  const groups = (report.data ?? []).filter((group) => group.rows.length > 0);

  return (
    <Stack spacing={2}>
      <div>
        <Typography variant="h6" component="h2">
          {t("completeness.report.title")}
        </Typography>
        <Typography color="text.secondary">{t("completeness.report.subtitle")}</Typography>
      </div>
      <Paper sx={{ p: 2 }}>
        <Stack
          direction="row"
          spacing={1}
          useFlexGap
          sx={{ flexWrap: "wrap", alignItems: "center" }}
        >
          <TextField
            id="eksik-ara"
            size="small"
            label={t("completeness.report.search")}
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            slotProps={{ htmlInput: { spellCheck: false } }}
            sx={{ minWidth: 0, flex: "1 1 14rem" }}
          />
          <TextField
            id="eksik-tur"
            select
            size="small"
            label={t("completeness.report.type")}
            value={subjects}
            onChange={(event) => setMulti(SUBJECT_KEY, [event.target.value].flat())}
            sx={{ minWidth: 0, flex: "1 1 12rem" }}
            slotProps={{
              select: {
                multiple: true,
                renderValue: (value) =>
                  (value as string[]).map((item) => t(`completeness.subject.${item}`)).join(", "),
              },
            }}
          >
            {COMPLETENESS_SUBJECTS.map((subject) => (
              <MenuItem key={subject} value={subject}>
                {t(`completeness.subject.${subject}`)}
              </MenuItem>
            ))}
          </TextField>
          <TextField
            id="eksik-kod"
            select
            size="small"
            label={t("completeness.report.code")}
            value={codes}
            onChange={(event) => setMulti(CODE_KEY, [event.target.value].flat())}
            sx={{ minWidth: 0, flex: "1 1 14rem" }}
            slotProps={{
              select: {
                multiple: true,
                renderValue: (value) =>
                  (value as string[]).map((item) => missingCodeLabel(t, item)).join(", "),
              },
            }}
          >
            {CODE_OPTIONS.map((code) => (
              <MenuItem key={code} value={code}>
                {missingCodeLabel(t, code)}
              </MenuItem>
            ))}
          </TextField>
          {filtered && (
            <Button type="button" onClick={reset}>
              {t("completeness.report.reset")}
            </Button>
          )}
        </Stack>
      </Paper>
      <QueryState isPending={report.isPending} error={report.error} />
      {report.data && groups.length === 0 && (
        <Paper>
          <EmptyState
            title={filtered ? t("completeness.report.emptyFiltered") : t("completeness.empty")}
            description={
              filtered ? t("completeness.report.emptyFilteredHint") : t("completeness.emptyHint")
            }
            action={
              filtered ? (
                <Button type="button" variant="outlined" onClick={reset}>
                  {t("completeness.report.reset")}
                </Button>
              ) : undefined
            }
          />
        </Paper>
      )}
      {groups.map((group) => (
        <Paper key={group.subject} sx={{ p: 2, overflowX: "auto" }}>
          <Stack direction="row" spacing={1} sx={{ alignItems: "center", mb: 1 }}>
            <Typography
              id={`eksik-grup-${group.subject}`}
              variant="subtitle1"
              component="h3"
              sx={{ fontWeight: 600 }}
            >
              {t(`completeness.subject.${group.subject}`)}
            </Typography>
            <Chip size="small" label={t("completeness.report.total", { count: group.total })} />
          </Stack>
          {group.truncated && (
            <Typography role="status" color="text.secondary" sx={{ mb: 1 }}>
              {t("completeness.report.truncated")}
            </Typography>
          )}
          <DataTable
            rows={group.rows}
            rowKey={(row) => row.id}
            columns={[
              {
                id: "name",
                header: t("completeness.report.name"),
                render: (row) => (
                  <Link
                    component={RouterLink}
                    to={cardPath(group.subject, row.id)}
                    aria-label={`${row.name}: ${t("completeness.report.open")}`}
                  >
                    {row.name}
                  </Link>
                ),
              },
              {
                id: "missing",
                header: t("completeness.report.missing"),
                render: (row) => (
                  <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: "wrap" }}>
                    {sortMissing(row.missing).map((item) => (
                      <Chip
                        key={item.code}
                        size="small"
                        color={item.severity === "CRITICAL" ? "error" : "warning"}
                        variant="outlined"
                        label={`${missingCodeLabel(t, item.code)} (${t(
                          `completeness.severity.${item.severity}`,
                        )})`}
                      />
                    ))}
                  </Stack>
                ),
              },
            ]}
          />
        </Paper>
      ))}
    </Stack>
  );
}
