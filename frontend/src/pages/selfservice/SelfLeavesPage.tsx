import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControl,
  FormControlLabel,
  FormLabel,
  Radio,
  RadioGroup,
  Stack,
  TextField,
  Typography,
  useMediaQuery,
  useTheme,
} from "@mui/material";
import { FormEvent, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { DateField } from "../../components/DateField";
import { EmptyState } from "../../components/EmptyState";
import { ErrorState } from "../../components/ErrorState";
import { ConfirmDialog, formatDate, today } from "../finance/common";
import { newClientId, useCancelLeave, useCreateLeave, useMyLeaves } from "./api";
import { LeaveStatusChip, SelfError } from "./parts";
import { SelfListFilterBar, SelfListPagination, useSelfListFilter } from "./SelfListControls";
import type { LeaveType, MyLeaveRequest } from "./types";
import { FieldGrid } from "../../components/FieldGrid";

const NEW_PARAM = "yeni";

/**
 * Sürücü geri çekebilir mi: onay bekleyen ya da henüz başlamamış onaylı izin (sunucu kuralı; aksi
 * 409 LEAVE_STATUS_INVALID). Gün tarayıcı günüdür; sınır gününde sunucu son sözü söyler.
 */
export function canCancelLeave(leave: MyLeaveRequest, day = today()): boolean {
  return leave.status === "SUBMITTED" || (leave.status === "APPROVED" && leave.startDate > day);
}

function rangeOf(leave: Pick<MyLeaveRequest, "startDate" | "endDate">) {
  return { start: formatDate(leave.startDate), end: formatDate(leave.endDate) };
}

function LeaveDialog({ onClose }: { onClose: (sent: boolean) => void }) {
  const { t } = useTranslation();
  const theme = useTheme();
  const fullScreen = useMediaQuery(theme.breakpoints.down("sm"));
  const titleId = useId();
  const [leaveType, setLeaveType] = useState<LeaveType>("PAID");
  const [startDate, setStartDate] = useState("");
  const [endDate, setEndDate] = useState("");
  const [reason, setReason] = useState("");
  const [touched, setTouched] = useState(false);
  const [clientId] = useState(newClientId);
  const create = useCreateLeave();
  const orderError = !!startDate && !!endDate && endDate < startDate;
  const missingStart = touched && !startDate;
  const missingEnd = touched && !endDate;

  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (!startDate || !endDate || orderError) return;
    create.mutate(
      { leaveType, startDate, endDate, reason: reason.trim() || undefined, clientId },
      { onSuccess: () => onClose(true) },
    );
  };

  return (
    <Dialog
      open
      onClose={() => onClose(false)}
      fullScreen={fullScreen}
      fullWidth
      maxWidth="sm"
      aria-labelledby={titleId}
    >
      <Box component="form" noValidate onSubmit={submit}>
        <DialogTitle id={titleId}>{t("driverSelf.leaves.new")}</DialogTitle>
        <DialogContent>
          <FieldGrid>
            <FormControl>
              <FormLabel id={`${titleId}-type`}>{t("driverSelf.leaves.typeLabel")}</FormLabel>
              <RadioGroup
                row
                aria-labelledby={`${titleId}-type`}
                value={leaveType}
                onChange={(event) => setLeaveType(event.target.value as LeaveType)}
              >
                <FormControlLabel
                  value="PAID"
                  control={<Radio />}
                  label={t("driverSelf.leaves.type.PAID")}
                />
                <FormControlLabel
                  value="UNPAID"
                  control={<Radio />}
                  label={t("driverSelf.leaves.type.UNPAID")}
                />
              </RadioGroup>
            </FormControl>
            <DateField
              label={t("driverSelf.leaves.start")}
              value={startDate}
              onChange={setStartDate}
              required
              error={missingStart}
              helperText={missingStart ? t("common.required") : undefined}
              fullWidth
            />
            <DateField
              label={t("driverSelf.leaves.end")}
              value={endDate}
              onChange={setEndDate}
              required
              min={startDate || undefined}
              error={missingEnd || orderError}
              helperText={
                orderError
                  ? t("driverSelf.leaves.endBeforeStart")
                  : missingEnd
                    ? t("common.required")
                    : undefined
              }
              fullWidth
            />
            <TextField
              label={t("driverSelf.leaves.reason")}
              value={reason}
              onChange={(event) => setReason(event.target.value)}
              multiline
              minRows={2}
              slotProps={{ htmlInput: { maxLength: 500 } }}
            />
            {create.error && <ErrorState error={create.error} />}
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => onClose(false)}>{t("driverSelf.keep")}</Button>
          <Button type="submit" variant="contained" disabled={create.isPending}>
            {t("driverSelf.leaves.send")}
          </Button>
        </DialogActions>
      </Box>
    </Dialog>
  );
}

function LeaveCard({
  leave,
  onCancel,
}: {
  leave: MyLeaveRequest;
  onCancel: (leave: MyLeaveRequest) => void;
}) {
  const { t } = useTranslation();
  return (
    <Card variant="outlined" component="li">
      <CardContent>
        <Stack
          direction="row"
          sx={{ alignItems: "center", justifyContent: "space-between", gap: 1, flexWrap: "wrap" }}
        >
          <Typography variant="subtitle1" component="span" sx={{ fontWeight: 600 }}>
            {t("driverSelf.leaves.range", rangeOf(leave))}
          </Typography>
          <LeaveStatusChip status={leave.status} />
        </Stack>
        <Typography variant="body2">
          {t(`driverSelf.leaves.type.${leave.leaveType}`)} ·{" "}
          {t("driverSelf.leaves.days", { count: leave.days })} ·{" "}
          {t(`driverSelf.channel.${leave.channel}`)}
        </Typography>
        {leave.reason && (
          <Typography variant="body2" color="text.secondary" sx={{ overflowWrap: "anywhere" }}>
            {leave.reason}
          </Typography>
        )}
        {leave.status === "REJECTED" && leave.rejectReason && (
          <Alert severity="error" sx={{ mt: 1 }}>
            {t("driverSelf.leaves.rejectReason", { reason: leave.rejectReason })}
          </Alert>
        )}
        {canCancelLeave(leave) && (
          <Button color="error" onClick={() => onCancel(leave)} sx={{ mt: 1, px: 0 }}>
            {t("driverSelf.leaves.cancel")}
          </Button>
        )}
      </CardContent>
    </Card>
  );
}

/** Hesabım › İzinlerim: talepler (ret nedeniyle), "İzin talep et" (`?yeni=1`), geri çekme. */
export function SelfLeavesPage() {
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const leaves = useMyLeaves();
  const cancel = useCancelLeave();
  const [pending, setPending] = useState<MyLeaveRequest | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const dialogOpen = params.get(NEW_PARAM) === "1";
  const list = useSelfListFilter(leaves.data, {
    dateOf: (l) => l.startDate,
    searchOf: (l) => [l.reason, l.startDate, l.endDate, l.rejectReason].filter(Boolean).join(" "),
  });

  const setDialog = (value: boolean) => {
    const next = new URLSearchParams(params);
    if (value) next.set(NEW_PARAM, "1");
    else next.delete(NEW_PARAM);
    setParams(next, { replace: true });
  };

  const newButton = (
    <Button
      variant="contained"
      onClick={() => {
        setNotice(null);
        setDialog(true);
      }}
    >
      {t("driverSelf.leaves.new")}
    </Button>
  );

  return (
    <Stack spacing={2}>
      {notice && (
        <Alert severity="success" onClose={() => setNotice(null)}>
          {notice}
        </Alert>
      )}
      <Box sx={{ display: "flex", justifyContent: "flex-end" }}>{newButton}</Box>
      <SelfError error={leaves.error} />
      {cancel.error && <ErrorState error={cancel.error} />}
      {leaves.data && leaves.data.length === 0 && (
        <EmptyState
          dense
          title={t("driverSelf.leaves.empty")}
          description={t("driverSelf.leaves.emptyHint")}
        />
      )}
      {leaves.data && leaves.data.length > 0 && (
        <>
          <SelfListFilterBar
            from={list.from}
            onFromChange={list.setFrom}
            to={list.to}
            onToChange={list.setTo}
            query={list.query}
            onQueryChange={list.setQuery}
            pageSize={list.pageSize}
            onPageSizeChange={list.setPageSize}
            hasFilter={list.hasFilter}
            onClear={list.clear}
          />
          {list.pageItems.length > 0 && (
            <Stack component="ul" spacing={1.5} sx={{ listStyle: "none", m: 0, p: 0 }}>
              {list.pageItems.map((leave) => (
                <LeaveCard key={leave.id} leave={leave} onCancel={setPending} />
              ))}
            </Stack>
          )}
          <SelfListPagination
            total={list.total}
            start={list.start}
            end={list.end}
            page={list.page}
            totalPages={list.totalPages}
            onPageChange={list.setPage}
            hasFilter={list.hasFilter}
          />
        </>
      )}
      {dialogOpen && (
        <LeaveDialog
          onClose={(sent) => {
            setDialog(false);
            if (sent) setNotice(t("driverSelf.leaves.sent"));
          }}
        />
      )}
      <ConfirmDialog
        open={pending !== null}
        title={t("driverSelf.leaves.cancelTitle")}
        confirmLabel={t("driverSelf.leaves.cancel")}
        cancelLabel={t("driverSelf.keep")}
        onCancel={() => setPending(null)}
        onConfirm={() => {
          const leave = pending;
          setPending(null);
          if (leave) {
            cancel.mutate(leave.id, {
              onSuccess: () => setNotice(t("driverSelf.leaves.cancelled")),
            });
          }
        }}
      >
        {pending &&
          t("driverSelf.leaves.cancelBody", {
            range: t("driverSelf.leaves.range", rangeOf(pending)),
          })}
      </ConfirmDialog>
    </Stack>
  );
}
