import { Alert, Box, Button, Chip, Link, Stack, Typography } from "@mui/material";
import type { ChipProps } from "@mui/material";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { ReactNode, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { apiRequest } from "../../../api/client";
import { ErrorState } from "../../../components/ErrorState";
import { Column, DataTable, formatDate, useCan } from "../../finance/common";
import { formatDateTime } from "../../operations/common";
import {
  AdvanceAction,
  advanceActions,
  LeaveAction,
  leaveActions,
  RequestAccess,
} from "./requestApi";
import { InstallmentPlanDialog } from "./InstallmentPlanDialog";
import {
  AdvanceEventsDialog,
  AdvanceRequestPayDialog,
  RejectRequestDialog,
  requestAmount,
} from "./RequestDialogs";
import type {
  AdvanceRequest,
  AdvanceRequestStatus,
  LeaveRequest,
  LeaveRequestStatus,
} from "./types";

const R = "fleet.requests";
const D = "fleet.driverOps";

type Tone = ChipProps["color"];

type TablePaging = {
  count: number;
  page: number;
  size: number;
  onPage: (page: number) => void;
  onSize: (size: number) => void;
};

const ADVANCE_TONE: Record<AdvanceRequestStatus, Tone> = {
  SUBMITTED: "info",
  SENT_TO_FINANCE: "warning",
  APPROVED: "primary",
  PAID: "success",
  REJECTED: "error",
  CANCELLED: "default",
};

const LEAVE_TONE: Record<LeaveRequestStatus, Tone> = {
  SUBMITTED: "info",
  APPROVED: "success",
  REJECTED: "error",
  CANCELLED: "default",
};

/** Durum etiketi (metinli; renk yalnız destek). */
export function AdvanceStatusTag({ status }: { status: AdvanceRequestStatus }) {
  const { t } = useTranslation();
  return (
    <Chip
      size="small"
      variant="outlined"
      color={ADVANCE_TONE[status]}
      label={t(`${R}.advanceStatus.${status}`)}
    />
  );
}

export function LeaveStatusTag({ status }: { status: LeaveRequestStatus }) {
  const { t } = useTranslation();
  return (
    <Chip
      size="small"
      variant="outlined"
      color={LEAVE_TONE[status]}
      label={t(`${R}.leaveStatus.${status}`)}
    />
  );
}

/** Durum + (varsa) ret nedeni / ödeyen: sürücüye gösterilen bilgiyle aynı. */
function StatusCell({ tag, detail }: { tag: ReactNode; detail?: string | null }) {
  return (
    <Stack spacing={0.5} sx={{ alignItems: "flex-start" }}>
      {tag}
      {detail && (
        <Typography variant="caption" color="text.secondary">
          {detail}
        </Typography>
      )}
    </Stack>
  );
}

function DriverLink({
  driverId,
  name,
  tab,
}: {
  driverId: string;
  name: string | null;
  tab: string;
}) {
  return (
    <Link component={RouterLink} to={`/fleet/drivers?surucu=${driverId}&sekme=${tab}`}>
      {name ?? "—"}
    </Link>
  );
}

type AdvanceDialog = { kind: "pay" | "reject" | "history" | "installments"; row: AdvanceRequest };

/**
 * Avans talepleri tablosu (P4b-F3a): sürücü çekmecesinin "Avanslar" sekmesi ve Operasyon > Sürücü
 * talepleri listesi aynı tabloyu kullanır. Eylemler durum × izne göre (`advanceActions`); ilet ve
 * onay doğrudan, öde/doğrudan öde ve reddet diyalogla.
 */
export function AdvanceRequestTable({
  rows,
  access,
  showDriver = false,
  empty,
  pagination,
}: {
  rows: AdvanceRequest[];
  access: RequestAccess;
  showDriver?: boolean;
  empty: { title?: string; description?: ReactNode; action?: ReactNode };
  pagination?: TablePaging;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const [dialog, setDialog] = useState<AdvanceDialog | null>(null);
  const [done, setDone] = useState<string | null>(null);
  // K9: taksit planı ödenmiş avansta; düzenleme finans onayı ya da maaş yönetimiyle.
  const canApprove = useCan("FINANCE_APPROVE");
  const canPayroll = useCan("PAYROLL_MANAGE");
  const canPlan = canApprove || canPayroll;
  const transition = useMutation({
    mutationFn: ({ row, action }: { row: AdvanceRequest; action: "forward" | "approve" }) =>
      apiRequest("POST", `/fleet/advance-requests/${row.id}/${action}`),
    onSuccess: (_, { row, action }) => {
      setDone(t(`${R}.saved.${action}`, { no: row.requestNo }));
      void client.invalidateQueries({ queryKey: ["fleet"] });
    },
  });
  const run = (row: AdvanceRequest, action: AdvanceAction) => {
    setDone(null);
    if (action === "forward" || action === "approve") transition.mutate({ row, action });
    else if (action === "reject") setDialog({ kind: "reject", row });
    else setDialog({ kind: "pay", row });
  };
  const columns: Column<AdvanceRequest>[] = [
    { id: "requestNo", header: t(`${R}.field.requestNo`), render: (r) => r.requestNo },
    ...(showDriver
      ? [
          {
            id: "driver",
            header: t(`${R}.field.driver`),
            render: (r: AdvanceRequest) => (
              <DriverLink driverId={r.driverId} name={r.driverName} tab="avanslar" />
            ),
          },
          {
            id: "branch",
            header: t("finance.field.branch"),
            render: (r: AdvanceRequest) => r.branchName ?? "—",
          },
        ]
      : []),
    {
      id: "requestedAt",
      header: t(`${R}.field.requestedAt`),
      render: (r) => formatDateTime(r.requestedAt),
    },
    {
      id: "kind",
      header: t(`${D}.field.advanceKind`),
      render: (r) =>
        [t(`${D}.advanceKind.${r.kind}`), r.shipmentNumber].filter(Boolean).join(" · "),
    },
    { id: "amount", header: t("finance.field.amount"), align: "right", render: requestAmount },
    {
      id: "channel",
      header: t(`${D}.field.channel`),
      render: (r) => t(`${D}.channel.${r.channel}`),
    },
    { id: "reason", header: t(`${D}.field.reason`), render: (r) => r.reason ?? "—" },
    {
      id: "status",
      header: t("finance.field.status"),
      render: (r) => (
        <StatusCell
          tag={<AdvanceStatusTag status={r.status} />}
          detail={
            r.status === "REJECTED"
              ? r.rejectReason
              : r.status === "PAID" && r.paidByName
                ? t(`${R}.paidBy`, { name: r.paidByName })
                : null
          }
        />
      ),
    },
    {
      id: "actions",
      header: t(`${D}.field.actions`),
      render: (r) => (
        <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: "wrap" }}>
          {advanceActions(r, access).map((action) => (
            <Button
              key={action}
              size="small"
              color={action === "reject" ? "error" : "primary"}
              disabled={transition.isPending}
              aria-label={t(`${R}.actionLabel.${action}`, { no: r.requestNo })}
              onClick={() => run(r, action)}
            >
              {t(`${R}.action.${action}`)}
            </Button>
          ))}
          {r.status === "PAID" && (
            <Button
              size="small"
              aria-label={t("payroll.installments.actionLabel", { no: r.requestNo })}
              onClick={() => setDialog({ kind: "installments", row: r })}
            >
              {t("payroll.installments.action")}
            </Button>
          )}
          <Button
            size="small"
            aria-label={t(`${R}.actionLabel.history`, { no: r.requestNo })}
            onClick={() => setDialog({ kind: "history", row: r })}
          >
            {t(`${R}.action.history`)}
          </Button>
        </Stack>
      ),
    },
  ];
  return (
    <Box>
      {transition.isError && <ErrorState error={transition.error} />}
      {done && (
        <Alert severity="success" role="status" onClose={() => setDone(null)} sx={{ mb: 1 }}>
          {done}
        </Alert>
      )}
      <DataTable
        rows={rows}
        rowKey={(r) => r.id}
        columns={columns}
        empty={empty}
        pagination={pagination}
      />
      {dialog?.kind === "pay" && (
        <AdvanceRequestPayDialog request={dialog.row} onClose={() => setDialog(null)} />
      )}
      {dialog?.kind === "reject" && (
        <RejectRequestDialog
          title={t(`${R}.rejectAdvanceTitle`, {
            no: dialog.row.requestNo,
            name: dialog.row.driverName ?? "—",
          })}
          path={`/fleet/advance-requests/${dialog.row.id}/reject`}
          onClose={() => setDialog(null)}
        />
      )}
      {dialog?.kind === "history" && (
        <AdvanceEventsDialog request={dialog.row} onClose={() => setDialog(null)} />
      )}
      {dialog?.kind === "installments" && (
        <InstallmentPlanDialog
          advanceId={dialog.row.id}
          requestNo={dialog.row.requestNo}
          canEdit={canPlan}
          onClose={() => setDialog(null)}
        />
      )}
    </Box>
  );
}

/** İzin süresi: "GG.AA.YYYY – GG.AA.YYYY (n gün)". */
function leavePeriod(r: LeaveRequest, days: string) {
  return `${formatDate(r.startDate)} – ${formatDate(r.endDate)} (${days})`;
}

/**
 * İzin talepleri tablosu (P4b-F3a): onay yalnız SUBMITTED'da, ret SUBMITTED/APPROVED'da (FLEET_EDIT).
 * Onaylı izinle kesişen onay 409 LEAVE_OVERLAP döner ve tablo üstünde görünür.
 */
export function LeaveRequestTable({
  rows,
  access,
  showDriver = false,
  empty,
  pagination,
}: {
  rows: LeaveRequest[];
  access: RequestAccess;
  showDriver?: boolean;
  empty: { title?: string; description?: ReactNode; action?: ReactNode };
  pagination?: TablePaging;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const [rejecting, setRejecting] = useState<LeaveRequest | null>(null);
  const [done, setDone] = useState<string | null>(null);
  const approve = useMutation({
    mutationFn: (row: LeaveRequest) =>
      apiRequest("POST", `/fleet/leave-requests/${row.id}/approve`),
    onSuccess: () => {
      setDone(t(`${R}.saved.leaveApproved`));
      void client.invalidateQueries({ queryKey: ["fleet"] });
    },
  });
  const run = (row: LeaveRequest, action: LeaveAction) => {
    setDone(null);
    if (action === "approve") approve.mutate(row);
    else setRejecting(row);
  };
  const who = (r: LeaveRequest) => `${r.driverName ?? "—"} ${formatDate(r.startDate)}`;
  const columns: Column<LeaveRequest>[] = [
    ...(showDriver
      ? [
          {
            id: "driver",
            header: t(`${R}.field.driver`),
            render: (r: LeaveRequest) => (
              <DriverLink driverId={r.driverId} name={r.driverName} tab="izinler" />
            ),
          },
          {
            id: "branch",
            header: t("finance.field.branch"),
            render: (r: LeaveRequest) => r.branchName ?? "—",
          },
        ]
      : []),
    {
      id: "period",
      header: t(`${R}.field.period`),
      render: (r) => leavePeriod(r, t(`${R}.days`, { count: r.days })),
    },
    {
      id: "leaveType",
      header: t(`${D}.field.leaveType`),
      render: (r) => t(`${D}.leaveType.${r.leaveType}`),
    },
    {
      id: "channel",
      header: t(`${D}.field.channel`),
      render: (r) => t(`${D}.channel.${r.channel}`),
    },
    { id: "reason", header: t(`${D}.field.reason`), render: (r) => r.reason ?? "—" },
    {
      id: "requestedAt",
      header: t(`${R}.field.requestedAt`),
      render: (r) => formatDateTime(r.requestedAt),
    },
    {
      id: "status",
      header: t("finance.field.status"),
      render: (r) => (
        <StatusCell
          tag={<LeaveStatusTag status={r.status} />}
          detail={
            r.status === "REJECTED"
              ? r.rejectReason
              : r.status === "APPROVED" && r.decidedByName
                ? t(`${R}.decidedBy`, { name: r.decidedByName })
                : null
          }
        />
      ),
    },
    {
      id: "actions",
      header: t(`${D}.field.actions`),
      render: (r) => (
        <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: "wrap" }}>
          {leaveActions(r, access).map((action) => (
            <Button
              key={action}
              size="small"
              color={action === "reject" ? "error" : "primary"}
              disabled={approve.isPending}
              aria-label={t(`${R}.leaveActionLabel.${action}`, { who: who(r) })}
              onClick={() => run(r, action)}
            >
              {t(`${R}.action.${action}`)}
            </Button>
          ))}
        </Stack>
      ),
    },
  ];
  return (
    <Box>
      {approve.isError && <ErrorState error={approve.error} />}
      {done && (
        <Alert severity="success" role="status" onClose={() => setDone(null)} sx={{ mb: 1 }}>
          {done}
        </Alert>
      )}
      <DataTable
        rows={rows}
        rowKey={(r) => r.id}
        columns={columns}
        empty={empty}
        pagination={pagination}
      />
      {rejecting && (
        <RejectRequestDialog
          title={t(`${R}.rejectLeaveTitle`, { who: who(rejecting) })}
          path={`/fleet/leave-requests/${rejecting.id}/reject`}
          onClose={() => setRejecting(null)}
        />
      )}
    </Box>
  );
}
