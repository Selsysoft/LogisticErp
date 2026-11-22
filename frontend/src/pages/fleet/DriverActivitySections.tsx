import { Alert, Box, Button, Link, Paper, Stack, Typography } from "@mui/material";
import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { ReactNode, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { apiGet } from "../../api/client";
import { DateField } from "../../components/DateField";
import {
  DataTable,
  formatAmount,
  formatDate,
  formatMoney,
  QueryState,
  SectionHeader,
  shiftDays,
  today,
  useBranches,
  useCan,
  usePaging,
} from "../finance/common";
import { Account, Page, Statement } from "../finance/types";
import { ShipmentListResponse } from "../operations/types";
import { DriverActivityChip } from "./DriverRowParts";
import { ReviewExpense } from "../driver/types";
import { Driver } from "./types";

/** `GET /shipment/driver-expenses` satırı (`ReviewExpenseResponse`; P4b-B3 fiş no dahil). */
type DriverExpenseRow = ReviewExpense & { receiptNo: string | null };

// Sürücü kartının P4b-F2 bölümleri: genel özet, seferler, masraflar, cari ekstre.

const D = "fleet.driverOps";

/**
 * Sekme görünürlüğü: seferler/masraflar SHIPMENT_VIEW, ekstre FINANCE_VIEW + FINANCE_EMPLOYEE_VIEW;
 * P4b-F3a avanslar FLEET_EDIT | FINANCE_APPROVE | FINANCE_PAYMENT_CREATE (avans okuma izni),
 * izinler FLEET_VIEW.
 */
export function useDriverTabAccess() {
  const canShipments = useCan("SHIPMENT_VIEW");
  const canFinance = useCan("FINANCE_VIEW");
  const canEmployees = useCan("FINANCE_EMPLOYEE_VIEW");
  const canFleetView = useCan("FLEET_VIEW");
  const canFleetEdit = useCan("FLEET_EDIT");
  const canApprove = useCan("FINANCE_APPROVE");
  const canPay = useCan("FINANCE_PAYMENT_CREATE");
  return {
    seferler: canShipments,
    masraflar: canShipments,
    avanslar: canFleetEdit || canApprove || canPay,
    izinler: canFleetView,
    ekstre: canFinance && canEmployees,
  } as Record<string, boolean>;
}

function SummaryItem({ label, children }: { label: string; children: ReactNode }) {
  return (
    <Box>
      <Typography component="dt" variant="body2" color="text.secondary">
        {label}
      </Typography>
      <Typography component="dd" variant="body2" sx={{ m: 0 }}>
        {children}
      </Typography>
    </Box>
  );
}

function useDriverAccount(accountId: string, enabled: boolean) {
  return useQuery({
    queryKey: ["finance", "accounts", "detail", accountId, "driver-card"],
    queryFn: () => apiGet<Account>(`/finance/accounts/${accountId}`),
    enabled,
  });
}

/**
 * Genel sekmesi özeti: telefon, ehliyet, iş yeri, güncel araç, bugünkü durum, bu ayın sürüş günü,
 * bekleyen talepler ve (izinliyse) cari bakiye. Artı bakiye sürücünün borcudur (açık avans).
 */
export function DriverSummary({ driver }: { driver: Driver }) {
  const { t } = useTranslation();
  const branch = useBranches().data?.find((b) => b.id === driver.branchId);
  const access = useDriverTabAccess();
  const account = useDriverAccount(driver.accountId, access.ekstre);
  const balances = (account.data?.balances ?? []).filter((b) => Number(b.balance) !== 0);
  const pending = [
    driver.pendingAdvanceRequests
      ? t(`${D}.signal.advance`, { count: driver.pendingAdvanceRequests })
      : null,
    driver.pendingExpenseApprovals
      ? t(`${D}.signal.expense`, { count: driver.pendingExpenseApprovals })
      : null,
    driver.pendingLeaveRequests
      ? t(`${D}.signal.leave`, { count: driver.pendingLeaveRequests })
      : null,
  ].filter(Boolean);
  return (
    <Paper variant="outlined" sx={{ p: 2 }}>
      <Box
        component="dl"
        aria-label={t(`${D}.summary`)}
        sx={{
          m: 0,
          display: "grid",
          gap: 1.5,
          gridTemplateColumns: { xs: "1fr 1fr", sm: "repeat(3, 1fr)" },
        }}
      >
        <SummaryItem label={t("crm.field.phone")}>{driver.phone || "—"}</SummaryItem>
        <SummaryItem label={t("fleet.field.licenseClass")}>
          {driver.licenseClass || "—"}
        </SummaryItem>
        <SummaryItem label={t("finance.field.branch")}>{branch?.name ?? "—"}</SummaryItem>
        <SummaryItem label={t(`${D}.field.currentVehicle`)}>
          {driver.currentVehicleId ? (
            <Link component={RouterLink} to={`/fleet/vehicles?arac=${driver.currentVehicleId}`}>
              {driver.currentVehiclePlate ?? "—"}
            </Link>
          ) : (
            "—"
          )}
        </SummaryItem>
        <SummaryItem label={t(`${D}.field.activity`)}>
          <DriverActivityChip driver={driver} />
        </SummaryItem>
        <SummaryItem label={t(`${D}.field.drivingDaysThisMonth`)}>
          {driver.drivingDays ?? 0}
        </SummaryItem>
        <SummaryItem label={t(`${D}.field.pending`)}>
          {pending.length > 0 ? pending.join(" · ") : t(`${D}.noPending`)}
        </SummaryItem>
        {access.ekstre && (
          <SummaryItem label={t(`${D}.field.balance`)}>
            {account.data
              ? balances.length > 0
                ? balances.map((b) => `${formatAmount(b.balance)} ${b.currency}`).join(" · ")
                : formatAmount(0)
              : "…"}
          </SummaryItem>
        )}
      </Box>
      {access.ekstre && (
        <Typography variant="caption" color="text.secondary" sx={{ display: "block", mt: 1 }}>
          {t(`${D}.balanceHelp`)}
        </Typography>
      )}
    </Paper>
  );
}

/** Seferler sekmesi: sürücünün etap aldığı seferler (en yeni yükleme önce), sefer listesine bağlantı. */
export function DriverTripsTab({ driver }: { driver: Driver }) {
  const { t } = useTranslation();
  const paging = usePaging(10);
  const trips = useQuery({
    queryKey: ["operations", "shipments", "driver", driver.id, paging.page, paging.size],
    queryFn: () =>
      apiGet<ShipmentListResponse>(
        `/shipment/shipments?driverId=${driver.id}&page=${paging.page}&size=${paging.size}&sort=plannedPickup,desc`,
      ),
    placeholderData: keepPreviousData,
  });
  return (
    <Stack spacing={1}>
      <SectionHeader title={t(`${D}.tripsTitle`)}>
        <Button component={RouterLink} to={`/operations?surucu=${driver.id}`} variant="outlined">
          {t(`${D}.openTrips`)}
        </Button>
      </SectionHeader>
      <QueryState isPending={trips.isPending} error={trips.error} />
      {trips.data && (
        <DataTable
          rows={trips.data.content}
          rowKey={(row) => row.id}
          empty={{ title: t(`${D}.noTrips`), description: t(`${D}.noTripsHelp`) }}
          columns={[
            {
              id: "number",
              header: t(`${D}.field.trip`),
              render: (r) => (
                <Link component={RouterLink} to={`/operations?sefer=${r.id}`}>
                  {r.number}
                </Link>
              ),
            },
            {
              id: "route",
              header: t(`${D}.field.route`),
              render: (r) => `${r.origin} → ${r.destination}`,
            },
            {
              id: "pickup",
              header: t(`${D}.field.pickup`),
              render: (r) => formatDate(r.plannedPickup),
            },
            {
              id: "status",
              header: t("finance.field.status"),
              render: (r) => t(`operations.status.${r.status}`),
            },
            {
              id: "vehicle",
              header: t("fleet.card.vehicle"),
              render: (r) => r.vehiclePlates.join(", ") || "—",
            },
          ]}
          pagination={{
            count: trips.data.totalElements,
            page: paging.page,
            size: paging.size,
            onPage: paging.setPage,
            onSize: (size) => {
              paging.setSize(size);
              paging.setPage(0);
            },
          }}
        />
      )}
    </Stack>
  );
}

const EXPENSE_STATUSES = ["PENDING", "APPROVED", "REJECTED"] as const;

/** Masraflar sekmesi: sürücü masrafları (PWA + ofis), her durumda; onay sürücü masrafları ekranında. */
export function DriverExpensesTab({ driver }: { driver: Driver }) {
  const { t } = useTranslation();
  const paging = usePaging(10);
  const statuses = EXPENSE_STATUSES.map((s) => `status=${s}`).join("&");
  const expenses = useQuery({
    queryKey: ["operations", "driver-expenses", "driver", driver.id, paging.page, paging.size],
    queryFn: () =>
      apiGet<Page<DriverExpenseRow>>(
        `/shipment/driver-expenses?driverId=${driver.id}&${statuses}&page=${paging.page}&size=${paging.size}&sort=date,desc`,
      ),
    placeholderData: keepPreviousData,
  });
  return (
    <Stack spacing={1}>
      <SectionHeader title={t(`${D}.expensesTitle`)}>
        <Button component={RouterLink} to="/operations/driver-expenses" variant="outlined">
          {t(`${D}.openExpenseReview`)}
        </Button>
      </SectionHeader>
      <QueryState isPending={expenses.isPending} error={expenses.error} />
      {expenses.data && (
        <DataTable
          rows={expenses.data.content}
          rowKey={(row) => row.id}
          empty={{ title: t(`${D}.noExpenses`), description: t(`${D}.noExpensesHelp`) }}
          columns={[
            { id: "date", header: t("finance.field.date"), render: (r) => formatDate(r.date) },
            {
              id: "kind",
              header: t("operations.field.costKind"),
              render: (r) => t(`operations.costKind.${r.kind}`, { defaultValue: r.kind }),
            },
            {
              id: "amount",
              header: t("finance.field.amount"),
              align: "right",
              render: (r) => formatMoney(r.money),
            },
            {
              id: "trip",
              header: t(`${D}.field.trip`),
              render: (r) => r.shipmentNumber ?? "—",
            },
            {
              id: "receiptNo",
              header: t(`${D}.field.receiptNo`),
              render: (r) => r.receiptNo ?? "—",
            },
            {
              id: "status",
              header: t("finance.field.status"),
              render: (r) => t(`${D}.expenseStatus.${r.status}`),
            },
          ]}
          pagination={{
            count: expenses.data.totalElements,
            page: paging.page,
            size: paging.size,
            onPage: paging.setPage,
            onSize: (size) => {
              paging.setSize(size);
              paging.setPage(0);
            },
          }}
        />
      )}
    </Stack>
  );
}

/** Cari ekstre sekmesi: sürücünün personel carisi (TRY), son 90 gün; tam ekstre cari kartında. */
export function DriverStatementTab({ driver }: { driver: Driver }) {
  const { t } = useTranslation();
  const [from, setFrom] = useState(shiftDays(today(), -90));
  const [to, setTo] = useState(today());
  const paging = usePaging(20);
  const statement = useQuery({
    queryKey: ["finance", "statement", driver.accountId, "TRY", from, to, paging.page, paging.size],
    queryFn: () =>
      apiGet<Statement>(
        `/finance/accounts/${driver.accountId}/statement?currency=TRY&from=${from}&to=${to}&page=${paging.page}&size=${paging.size}`,
      ),
    enabled: !!from && !!to,
    placeholderData: keepPreviousData,
  });
  return (
    <Stack spacing={1}>
      <SectionHeader title={t("finance.action.statement")}>
        <DateField label={t("finance.field.from")} value={from} onChange={setFrom} size="small" />
        <DateField label={t("finance.field.to")} value={to} onChange={setTo} size="small" />
        <Button
          component={RouterLink}
          to={`/finance/accounts/${driver.accountId}`}
          variant="outlined"
        >
          {t(`${D}.openAccount`)}
        </Button>
      </SectionHeader>
      <QueryState isPending={statement.isPending} error={statement.error} />
      {statement.data && (
        <>
          <Alert severity="info" icon={false}>
            {t("finance.openingBalance")}: {formatAmount(statement.data.openingBalance)}{" "}
            {statement.data.currency}
          </Alert>
          <DataTable
            rows={statement.data.lines}
            rowKey={(line) => line.id}
            empty={{ title: t(`${D}.noStatement`) }}
            columns={[
              { id: "date", header: t("finance.field.date"), render: (l) => formatDate(l.date) },
              {
                id: "description",
                header: t("finance.field.description"),
                render: (l) => l.description ?? t(`finance.source.${l.sourceType}`),
              },
              {
                id: "debit",
                header: t(`${D}.field.debit`),
                align: "right",
                render: (l) => (l.direction === "DEBIT" ? formatAmount(l.amount) : ""),
              },
              {
                id: "credit",
                header: t(`${D}.field.credit`),
                align: "right",
                render: (l) => (l.direction === "CREDIT" ? formatAmount(l.amount) : ""),
              },
              {
                id: "balance",
                header: t(`${D}.field.balance`),
                align: "right",
                render: (l) => formatAmount(l.balance),
              },
            ]}
            pagination={{
              count: statement.data.totalElements,
              page: paging.page,
              size: paging.size,
              onPage: paging.setPage,
              onSize: (size) => {
                paging.setSize(size);
                paging.setPage(0);
              },
            }}
          />
        </>
      )}
    </Stack>
  );
}
