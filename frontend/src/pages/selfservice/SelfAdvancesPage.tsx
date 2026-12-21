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
  MenuItem,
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
import { ContextChatButton } from "../chat/ContextChatButton";
import { useSearchParams } from "react-router-dom";
import { ErrorState } from "../../components/ErrorState";
import { EmptyState } from "../../components/EmptyState";
import { ConfirmDialog, normalizeAmount } from "../finance/common";
import { formatDateTime } from "../operations/common";
import {
  newClientId,
  useAccountSummary,
  useCancelAdvance,
  useCreateAdvance,
  useMyAdvanceEvents,
  useMyAdvances,
  useSelfTrips,
} from "./api";
import { AdvanceStatusChip, BalanceAmount, formatSelfAmount, Section, SelfError } from "./parts";
import { SelfListFilterBar, SelfListPagination, useSelfListFilter } from "./SelfListControls";
import type { AdvanceKind, AdvanceStatus, MyAdvanceRequest } from "./types";
import { FieldGrid } from "../../components/FieldGrid";

const CURRENCIES = ["TRY", "EUR", "USD"];
/** Sürücünün geri çekebileceği durumlar (sunucu kuralı: aksi 409 ADVANCE_STATUS_INVALID). */
const CANCELLABLE: AdvanceStatus[] = ["SUBMITTED", "SENT_TO_FINANCE"];
const NEW_PARAM = "yeni";

/** Tutar metni geçerli mi (virgül ya da nokta, en çok 2 ondalık, sıfırdan büyük). */
export function validAmount(text: string): boolean {
  const value = normalizeAmount(text);
  return /^\d+(\.\d{1,2})?$/.test(value) && Number(value) > 0;
}

function AdvanceDialog({ open, onClose }: { open: boolean; onClose: (sent: boolean) => void }) {
  const { t } = useTranslation();
  const theme = useTheme();
  const fullScreen = useMediaQuery(theme.breakpoints.down("sm"));
  const titleId = useId();
  const [kind, setKind] = useState<AdvanceKind>("TRIP");
  const [shipmentId, setShipmentId] = useState("");
  const [amount, setAmount] = useState("");
  const [currency, setCurrency] = useState("TRY");
  const [reason, setReason] = useState("");
  const [touched, setTouched] = useState(false);
  // Diyalog açıldıkça bir anahtar: çift dokunuş ya da yeniden deneme aynı talebi döner.
  const [clientId] = useState(newClientId);
  const trips = useSelfTrips("UPCOMING", 0, 50);
  const create = useCreateAdvance();
  const amountError = touched && !validAmount(amount);

  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (!validAmount(amount)) return;
    create.mutate(
      {
        kind,
        shipmentId: kind === "TRIP" && shipmentId ? shipmentId : undefined,
        money: { amount: normalizeAmount(amount), currency },
        reason: reason.trim() || undefined,
        clientId,
      },
      { onSuccess: () => onClose(true) },
    );
  };

  return (
    <Dialog
      open={open}
      onClose={() => onClose(false)}
      fullScreen={fullScreen}
      fullWidth
      maxWidth="sm"
      aria-labelledby={titleId}
    >
      <Box component="form" noValidate onSubmit={submit}>
        <DialogTitle id={titleId}>{t("driverSelf.advances.new")}</DialogTitle>
        <DialogContent>
          <FieldGrid>
            <FormControl>
              <FormLabel id={`${titleId}-kind`}>{t("driverSelf.advances.kindLabel")}</FormLabel>
              <RadioGroup
                row
                aria-labelledby={`${titleId}-kind`}
                value={kind}
                onChange={(event) => setKind(event.target.value as AdvanceKind)}
              >
                <FormControlLabel
                  value="TRIP"
                  control={<Radio />}
                  label={t("driverSelf.advances.kind.TRIP")}
                />
                <FormControlLabel
                  value="SALARY"
                  control={<Radio />}
                  label={t("driverSelf.advances.kind.SALARY")}
                />
              </RadioGroup>
            </FormControl>
            {kind === "TRIP" && (
              <TextField
                select
                label={t("driverSelf.advances.shipment")}
                value={shipmentId}
                onChange={(event) => setShipmentId(event.target.value)}
              >
                <MenuItem value="">{t("driverSelf.advances.shipmentNone")}</MenuItem>
                {trips.data?.content.map((trip) => (
                  <MenuItem key={trip.id} value={trip.id}>
                    {trip.number} · {trip.origin} → {trip.destination}
                  </MenuItem>
                ))}
              </TextField>
            )}
            <Stack direction="row" spacing={1}>
              <TextField
                label={t("driverSelf.advances.amount")}
                value={amount}
                required
                onChange={(event) => setAmount(event.target.value)}
                onBlur={() => setTouched(true)}
                error={amountError}
                helperText={amountError ? t("driverSelf.advances.amountInvalid") : undefined}
                slotProps={{ htmlInput: { inputMode: "decimal" } }}
                sx={{ flex: 2 }}
              />
              <TextField
                select
                label={t("driverSelf.advances.currency")}
                value={currency}
                onChange={(event) => setCurrency(event.target.value)}
                sx={{ flex: 1 }}
              >
                {CURRENCIES.map((code) => (
                  <MenuItem key={code} value={code}>
                    {code}
                  </MenuItem>
                ))}
              </TextField>
            </Stack>
            <TextField
              label={t("driverSelf.advances.reason")}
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
            {t("driverSelf.advances.send")}
          </Button>
        </DialogActions>
      </Box>
    </Dialog>
  );
}

function AdvanceHistory({ id }: { id: string }) {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);
  const events = useMyAdvanceEvents(id, open);
  return (
    <>
      <Button size="small" onClick={() => setOpen(!open)} sx={{ mt: 1, px: 0 }}>
        {open ? t("driverSelf.advances.historyHide") : t("driverSelf.advances.history")}
      </Button>
      {open && <SelfError error={events.error} />}
      {open && events.data && (
        <Box component="ol" sx={{ pl: 2.5, my: 0.5 }}>
          {events.data.map((event, index) => (
            <li key={`${event.action}-${index}`}>
              <Typography variant="caption">
                {t(`driverSelf.advances.action.${event.action}`)} · {formatDateTime(event.at)}
                {event.note ? ` · ${event.note}` : ""}
              </Typography>
            </li>
          ))}
        </Box>
      )}
    </>
  );
}

function AdvanceCard({
  request,
  onCancel,
}: {
  request: MyAdvanceRequest;
  onCancel: (request: MyAdvanceRequest) => void;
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
            {formatSelfAmount(request.amount, request.currency)}
          </Typography>
          <AdvanceStatusChip status={request.status} />
        </Stack>
        <Typography variant="body2">
          {request.requestNo} · {t(`driverSelf.advances.kind.${request.kind}`)}
          {request.shipmentNumber ? ` · ${request.shipmentNumber}` : ""} ·{" "}
          {t(`driverSelf.channel.${request.channel}`)}
        </Typography>
        {request.reason && (
          <Typography variant="body2" color="text.secondary" sx={{ overflowWrap: "anywhere" }}>
            {request.reason}
          </Typography>
        )}
        <Typography variant="body2" color="text.secondary">
          {t("driverSelf.advances.requestedAt", { date: formatDateTime(request.requestedAt) })}
          {request.paidAt
            ? ` · ${t("driverSelf.advances.paidAt", { date: formatDateTime(request.paidAt) })}`
            : ""}
        </Typography>
        {request.status === "REJECTED" && request.rejectReason && (
          <Alert severity="error" sx={{ mt: 1 }}>
            {t("driverSelf.advances.rejectReason", { reason: request.rejectReason })}
          </Alert>
        )}
        <AdvanceHistory id={request.id} />
        <ContextChatButton
          title={`${t("chat.context")} · ${request.requestNo}`}
          scope={{ side: "driver", contextType: "DRIVER_ADVANCE", contextId: request.id }}
        />
        {CANCELLABLE.includes(request.status) && (
          <Button color="error" onClick={() => onCancel(request)} sx={{ mt: 1, px: 0 }}>
            {t("driverSelf.advances.cancel")}
          </Button>
        )}
      </CardContent>
    </Card>
  );
}

/** Hesabım › Avanslarım: açık avans, talepler (ret nedeniyle), "Avans talep et" (`?yeni=1`). */
export function SelfAdvancesPage() {
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const summary = useAccountSummary();
  const advances = useMyAdvances();
  const cancel = useCancelAdvance();
  const [pending, setPending] = useState<MyAdvanceRequest | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const dialogOpen = params.get(NEW_PARAM) === "1";
  const open = summary.data?.value.balances.filter((line) => line.amount > 0) ?? [];
  const list = useSelfListFilter(advances.data, {
    dateOf: (r) => r.requestedAt,
    searchOf: (r) =>
      [r.requestNo, r.shipmentNumber, r.reason, r.amount, r.currency].filter(Boolean).join(" "),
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
      {t("driverSelf.advances.new")}
    </Button>
  );

  return (
    <Stack spacing={2}>
      {notice && (
        <Alert severity="success" onClose={() => setNotice(null)}>
          {notice}
        </Alert>
      )}
      <Section title={t("driverSelf.advances.balance")} action={newButton}>
        <SelfError error={summary.error} />
        {summary.data &&
          (open.length ? (
            open.map((line) => <BalanceAmount key={line.currency} line={line} />)
          ) : (
            <Typography color="text.secondary">{t("driverSelf.summary.advanceNone")}</Typography>
          ))}
      </Section>
      <SelfError error={advances.error} />
      {cancel.error && <ErrorState error={cancel.error} />}
      {advances.data && advances.data.length === 0 && (
        <EmptyState
          dense
          title={t("driverSelf.advances.empty")}
          description={t("driverSelf.advances.emptyHint")}
        />
      )}
      {advances.data && advances.data.length > 0 && (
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
              {list.pageItems.map((request) => (
                <AdvanceCard key={request.id} request={request} onCancel={setPending} />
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
        <AdvanceDialog
          open
          onClose={(sent) => {
            setDialog(false);
            if (sent) setNotice(t("driverSelf.advances.sent"));
          }}
        />
      )}
      <ConfirmDialog
        open={pending !== null}
        title={t("driverSelf.advances.cancelTitle")}
        confirmLabel={t("driverSelf.advances.cancel")}
        cancelLabel={t("driverSelf.keep")}
        onCancel={() => setPending(null)}
        onConfirm={() => {
          const request = pending;
          setPending(null);
          if (request) {
            cancel.mutate(request.id, {
              onSuccess: () => setNotice(t("driverSelf.advances.cancelled")),
            });
          }
        }}
      >
        {pending && t("driverSelf.advances.cancelBody", { no: pending.requestNo })}
      </ConfirmDialog>
    </Stack>
  );
}
