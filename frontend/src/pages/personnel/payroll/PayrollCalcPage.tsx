import {
  Alert,
  Box,
  Button,
  Chip,
  ChipProps,
  Paper,
  Snackbar,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { keepPreviousData, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { UrlSearchField } from "../../../components/filters/UrlSearchField";
import { PageHeader } from "../../../components/PageHeader";
import { DataTable, formatAmount, QueryState, useCan } from "../../finance/common";
import { AccrueDialog, payrollListQuery } from "./AccrueDialog";
import { PayDialog } from "./PayDialog";
import {
  currentPeriod,
  DEFAULT_CURRENCY,
  isPeriod,
  PAYROLL_STATUSES,
  payableParts,
  PayrollRow,
  PayrollStatus,
  periodLabel,
  periodOptions,
} from "./payrollModel";

const PERIOD_KEY = "donem";
const SEARCH_KEY = "ara";
const STATUS_KEY = "durum";

/** Durum → etiket rengi (tek yerden; etiket her zaman metin taşır). */
const STATUS_COLOR: Record<PayrollStatus, ChipProps["color"]> = {
  NOT_ACCRUED: "default",
  ACCRUED: "warning",
  OFFICIAL_PAID: "info",
  CASH_PAID: "info",
  PAID: "success",
};

/**
 * Maaş hesapla ve ödeme (P8-F2; 9.8, 9.3, 9.28, 9.1). Maaş dışarıda hesaplanır: personel başına iki
 * net tutar — Ana ödeme (resmi) ve Ek ödeme (elden); brüt/SGK/vergi sütunu yoktur. Dönem listesi
 * aramalı (sunucu) ve durum süzgeçli (sayılı, istemci). PAYROLL_MANAGE yoksa "Maaş hesapla" ve "Öde"
 * düğmeleri görünmez; rota PAYROLL_VIEW ister (App.tsx).
 */
export function PayrollCalcPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canManage = useCan("PAYROLL_MANAGE");
  const [search, setSearch] = useSearchParams();
  const urlPeriod = search.get(PERIOD_KEY);
  const period = isPeriod(urlPeriod) ? urlPeriod : currentPeriod();
  const text = (search.get(SEARCH_KEY) ?? "").trim();
  const statusParam = search.get(STATUS_KEY) as PayrollStatus | null;
  const status = statusParam && PAYROLL_STATUSES.includes(statusParam) ? statusParam : null;

  const list = useQuery({ ...payrollListQuery(period, text), placeholderData: keepPreviousData });
  const [accrueOpen, setAccrueOpen] = useState(false);
  const [paying, setPaying] = useState<PayrollRow | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const all = list.data ?? [];
  const rows = status ? all.filter((row) => row.status === status) : all;
  const counts = new Map<PayrollStatus, number>();
  all.forEach((row) => counts.set(row.status, (counts.get(row.status) ?? 0) + 1));

  const setParam = (key: string, value: string | null) =>
    setSearch((previous) => {
      const next = new URLSearchParams(previous);
      if (value === null) next.delete(key);
      else next.set(key, value);
      return next;
    });
  const refresh = () => client.invalidateQueries({ queryKey: ["personnel", "payroll"] });

  const money = (row: PayrollRow, value: number | null) =>
    value === null ? "—" : `${formatAmount(value)} ${row.currency ?? DEFAULT_CURRENCY}`;
  const sum = (pick: (row: PayrollRow) => number | null) =>
    rows.reduce((total, row) => total + Number(pick(row) ?? 0), 0);
  const currencies = new Set(rows.map((row) => row.currency ?? DEFAULT_CURRENCY));
  const totalCurrency = currencies.size === 1 ? [...currencies][0] : null;
  const caption = (content: string, color = "text.secondary") => (
    <Typography variant="caption" color={color} display="block">
      {content}
    </Typography>
  );
  const accrueButton = canManage ? (
    <Button variant="contained" onClick={() => setAccrueOpen(true)}>
      {t("payroll.calculate")}
    </Button>
  ) : undefined;
  const filtered = status !== null || text !== "";

  return (
    <>
      <PageHeader
        title={t("payroll.title")}
        subtitle={t("payroll.subtitle")}
        module={t("nav.personnel")}
        actions={accrueButton}
      />
      <Stack spacing={2}>
        <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
          <TextField
            id="maas-donem"
            select
            size="small"
            label={t("payroll.period")}
            value={period}
            onChange={(event) => setParam(PERIOD_KEY, event.target.value)}
            SelectProps={{ native: true }}
            sx={{ minWidth: { sm: 200 } }}
          >
            {periodOptions().map((value) => (
              <option key={value} value={value}>
                {periodLabel(value)}
              </option>
            ))}
          </TextField>
          <UrlSearchField
            id="maas-hesap-ara"
            urlKey={SEARCH_KEY}
            label={t("payroll.search")}
            helperText={t("payroll.searchHint")}
          />
        </Stack>
        <Box
          role="group"
          aria-label={t("payroll.statusFilter")}
          sx={{ display: "flex", flexWrap: "wrap", gap: 1 }}
        >
          <Chip
            label={t("payroll.allStatuses", { count: all.length })}
            color={status === null ? "primary" : "default"}
            variant={status === null ? "filled" : "outlined"}
            onClick={() => setParam(STATUS_KEY, null)}
          />
          {PAYROLL_STATUSES.filter((value) => counts.has(value)).map((value) => (
            <Chip
              key={value}
              label={`${t(`payroll.status.${value}`)} (${counts.get(value)})`}
              color={status === value ? "primary" : "default"}
              variant={status === value ? "filled" : "outlined"}
              aria-pressed={status === value}
              onClick={() => setParam(STATUS_KEY, status === value ? null : value)}
            />
          ))}
        </Box>
        {!canManage && <Alert severity="info">{t("payroll.readOnly")}</Alert>}
        {rows.length > 0 && totalCurrency && (
          <Paper sx={{ p: 2 }}>
            <Box
              sx={{
                display: "grid",
                gridTemplateColumns: { xs: "1fr 1fr", md: "repeat(4, 1fr)" },
                gap: 2,
              }}
            >
              {(
                [
                  ["official", sum((row) => row.official)],
                  ["cash", sum((row) => row.cash)],
                  ["paid", sum((row) => row.paid)],
                  ["remaining", sum((row) => row.remaining)],
                ] as const
              ).map(([key, value]) => (
                <Box key={key}>
                  <Typography variant="caption" color="text.secondary">
                    {t(`payroll.totals.${key}`)}
                  </Typography>
                  <Typography fontWeight={600} sx={{ fontVariantNumeric: "tabular-nums" }}>
                    {formatAmount(value)} {totalCurrency}
                  </Typography>
                </Box>
              ))}
            </Box>
          </Paper>
        )}
        <Paper sx={{ p: 0 }}>
          <QueryState isPending={list.isPending} error={list.error} />
          {list.data && (
            <DataTable
              rows={rows}
              rowKey={(row) => row.personnelId}
              empty={
                filtered
                  ? { title: t("payroll.emptyFiltered") }
                  : {
                      title: t("payroll.empty"),
                      description: t("payroll.emptyHint"),
                      action: accrueButton,
                    }
              }
              columns={[
                {
                  id: "person",
                  header: t("payroll.columns.person"),
                  render: (row) => (
                    <>
                      {row.fullName}
                      {row.position && caption(row.position)}
                    </>
                  ),
                },
                {
                  id: "official",
                  header: t("payroll.columns.official"),
                  align: "right",
                  render: (row) => money(row, row.official),
                },
                {
                  id: "cash",
                  header: t("payroll.columns.cash"),
                  align: "right",
                  render: (row) => money(row, row.cash),
                },
                {
                  id: "deduction",
                  header: t("payroll.columns.deduction"),
                  align: "right",
                  render: (row) => (
                    <>
                      {row.deduction > 0 ? money(row, row.deduction) : "—"}
                      {row.leaveDays > 0 &&
                        caption(t("payroll.leaveDays", { count: row.leaveDays }))}
                      {row.carry > 0 &&
                        caption(
                          t("payroll.carry", { amount: money(row, row.carry) }),
                          "warning.main",
                        )}
                    </>
                  ),
                },
                {
                  id: "advance",
                  header: t("payroll.columns.advance"),
                  align: "right",
                  render: (row) => (
                    <>
                      {row.advanceOffset > 0 ? money(row, row.advanceOffset) : "—"}
                      {row.debtOffset > 0 &&
                        caption(t("payroll.debtOffset", { amount: money(row, row.debtOffset) }))}
                      {row.openAdvance > 0 &&
                        caption(t("payroll.openAdvance", { amount: money(row, row.openAdvance) }))}
                      {row.openDebt > 0 &&
                        caption(
                          t("payroll.openDebt", { amount: money(row, row.openDebt) }),
                          "warning.main",
                        )}
                    </>
                  ),
                },
                {
                  id: "bonus",
                  header: t("payroll.columns.bonus"),
                  align: "right",
                  render: (row) => (row.bonus > 0 ? money(row, row.bonus) : "—"),
                },
                {
                  id: "paid",
                  header: t("payroll.columns.paid"),
                  align: "right",
                  render: (row) => (row.paid > 0 ? money(row, row.paid) : "—"),
                },
                {
                  id: "remaining",
                  header: t("payroll.columns.remaining"),
                  align: "right",
                  render: (row) => (row.remaining > 0 ? money(row, row.remaining) : "—"),
                },
                {
                  id: "status",
                  header: t("payroll.columns.status"),
                  render: (row) => (
                    <Chip
                      size="small"
                      color={STATUS_COLOR[row.status]}
                      variant={row.status === "NOT_ACCRUED" ? "outlined" : "filled"}
                      label={t(`payroll.status.${row.status}`)}
                    />
                  ),
                },
                ...(canManage
                  ? [
                      {
                        id: "actions",
                        header: t("payroll.columns.actions"),
                        render: (row: PayrollRow) =>
                          payableParts(row).length > 0 ? (
                            <Button
                              size="small"
                              variant="outlined"
                              onClick={() => setPaying(row)}
                              aria-label={t("payroll.payFor", { name: row.fullName })}
                            >
                              {t("payroll.pay.submit")}
                            </Button>
                          ) : null,
                      },
                    ]
                  : []),
              ]}
            />
          )}
        </Paper>
      </Stack>
      {accrueOpen && (
        <AccrueDialog
          open
          initialPeriod={period}
          onClose={() => setAccrueOpen(false)}
          onDone={(done, count) => {
            setAccrueOpen(false);
            setParam(PERIOD_KEY, done);
            setNotice(t("payroll.accrue.done", { count }));
            void refresh();
          }}
        />
      )}
      {paying && (
        <PayDialog
          key={paying.personnelId}
          row={paying}
          onClose={() => setPaying(null)}
          onPaid={(message) => {
            setPaying(null);
            setNotice(message);
            void refresh();
          }}
        />
      )}
      <Snackbar
        open={notice !== null}
        autoHideDuration={4000}
        onClose={() => setNotice(null)}
        message={notice ?? ""}
        ContentProps={{ role: "status" }}
      />
    </>
  );
}
