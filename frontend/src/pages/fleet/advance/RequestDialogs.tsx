import {
  Box,
  Button,
  CircularProgress,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  List,
  ListItem,
  ListItemText,
  Snackbar,
  Typography,
} from "@mui/material";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { ReactNode, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../../api/client";
import { companyOfBranch, fundsOfCompany } from "../../finance/branchOptions";
import {
  FieldDef,
  FormDialog,
  formatAmount,
  QueryState,
  today,
  useBranches,
  useCan,
  useCurrencies,
} from "../../finance/common";
import { formatDateTime } from "../../operations/common";
import { ShipmentListResponse } from "../../operations/types";
import { Driver, DRIVER_PAYMENT_KINDS, FleetOptions, OFFICE_CHANNELS } from "../types";
import { useAdvanceEvents, useAdvanceSettings } from "./requestApi";
import { AdvanceRequest, LEAVE_TYPES } from "./types";

/**
 * Sürücü talep ve ödeme diyalogları (P4b-F3a). F2'nin ⋮ menüsündeki geçici formların yerine geçer:
 * yükleme göstergesi, sürücüden gelen kilitli iş yeri, başarı bildirimi (`role="status"`), avans
 * talebinde isteğe bağlı sefer. Talep satırı diyalogları: öde/doğrudan öde, reddet, geçmiş.
 */

const D = "fleet.driverOps";
const R = "fleet.requests";

const ADVANCE_KINDS = ["TRIP", "SALARY", "EXPENSE"] as const;

type DialogProps = { driver: Driver; onClose: () => void };

function useFleetOptions() {
  return useQuery({
    queryKey: ["fleet", "options"],
    queryFn: () => apiGet<FleetOptions>("/fleet/options"),
  });
}

/** Bir şirketin banka/kasa seçenekleri (12.1a §6.13); `currency` verilirse yalnız o para birimi. */
function useCompanyFunds(companyId: string | null | undefined, ready = true, currency?: string) {
  const options = useFleetOptions();
  if (!ready || !options.data) return undefined;
  return fundsOfCompany(options.data.funds, companyId).filter(
    (fund) => !currency || fund.currency === currency,
  );
}

/** Sürücünün iş yerinin şirketine ait banka/kasa seçenekleri. */
function useDriverFunds(driver: Driver) {
  const branches = useBranches();
  const companyId = companyOfBranch(branches.data, driver.branchId);
  return useCompanyFunds(companyId, !!branches.data);
}

function useChannelField(): FieldDef {
  const { t } = useTranslation();
  return {
    name: "channel",
    label: t(`${D}.field.channel`),
    type: "select",
    required: true,
    defaultValue: "PHONE",
    options: OFFICE_CHANNELS.map((value) => ({ value, label: t(`${D}.channel.${value}`) })),
  };
}

function useCurrencyField(): FieldDef | null {
  const { t } = useTranslation();
  const currencies = useCurrencies();
  if (!currencies.data) return null;
  return {
    name: "currency",
    label: t("finance.field.currency"),
    type: "select",
    required: true,
    defaultValue: "TRY",
    options: currencies.data.map((item) => ({ value: item.code, label: item.code })),
  };
}

function refreshKeys(client: ReturnType<typeof useQueryClient>) {
  void client.invalidateQueries({ queryKey: ["fleet"] });
  void client.invalidateQueries({ queryKey: ["finance"] });
}

/** Form verisi gelene kadar açık kalan yükleme penceresi (diyalog bir anda belirmez). */
export function LoadingDialog({ title, onClose }: { title: string; onClose: () => void }) {
  const { t } = useTranslation();
  const titleId = useId();
  return (
    <Dialog open fullWidth maxWidth="sm" onClose={onClose} aria-labelledby={titleId}>
      <DialogTitle id={titleId}>{title}</DialogTitle>
      <DialogContent>
        <Box
          role="status"
          sx={{ display: "flex", alignItems: "center", gap: 2, py: 2 }}
          aria-live="polite"
        >
          <CircularProgress size={24} aria-hidden />
          <Typography>{t("common.loading")}</Typography>
        </Box>
      </DialogContent>
      <DialogActions>
        <Button type="button" onClick={onClose}>
          {t("common.cancel")}
        </Button>
      </DialogActions>
    </Dialog>
  );
}

/**
 * Kayıt sonrası bildirim: form kapanır, kısa bir `role="status"` bildirimi görünür, kapanınca
 * `onClose` çağrılır (açan bileşen diyalog durumunu o zaman sıfırlar).
 */
function WithSavedNotice({
  message,
  onClose,
  children,
}: {
  message: string;
  onClose: () => void;
  children: (saved: () => void) => ReactNode;
}) {
  const [done, setDone] = useState(false);
  if (!done) return <>{children(() => setDone(true))}</>;
  return (
    <Snackbar
      open
      autoHideDuration={4000}
      onClose={(_, reason) => {
        if (reason !== "clickaway") onClose();
      }}
      message={message}
      ContentProps={{ role: "status" }}
    />
  );
}

/** Sürücünün iş yeri: alan olarak gösterilmez, formda bilgi olarak kilitli durur. */
function useBranchNotice(driver: Driver) {
  const { t } = useTranslation();
  const branch = useBranches().data?.find((b) => b.id === driver.branchId);
  return () => (
    <Typography variant="body2" color="text.secondary">
      {t(`${R}.branchLocked`, { branch: branch?.name ?? "—" })}
    </Typography>
  );
}

/**
 * Avans öde (FINANCE_PAYMENT_CREATE): eski `POST /fleet/drivers/{id}/advances` ucu ofis kanallı
 * talep açar ve aynı işlemde öder (eşik kuralı sunucuda). İş yeri sürücünün iş yeridir, değiştirilemez.
 */
export function AdvancePayDialog({ driver, onClose }: DialogProps) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const [idempotencyKey] = useState(() => crypto.randomUUID());
  const funds = useDriverFunds(driver);
  const branchNotice = useBranchNotice(driver);
  const canTrips = useCan("SHIPMENT_VIEW");
  const trips = useDriverTripOptions(driver.id, canTrips);
  const tripsReady = !canTrips || trips.data !== undefined || trips.isError;
  const title = t(`${D}.advancePayTitle`, { name: driver.fullName });
  return (
    <WithSavedNotice message={t(`${R}.saved.advancePaid`)} onClose={onClose}>
      {(saved) =>
        !funds || !tripsReady ? (
          <LoadingDialog title={title} onClose={onClose} />
        ) : (
          <FormDialog
            title={title}
            fields={[
              // DA-20b P4: tür zorunlu (varsayılan yok); sefere özel avansta sefer zorunlu.
              {
                name: "kind",
                label: t(`${D}.field.advanceKind`),
                type: "select",
                required: true,
                helperText: t(`${D}.advanceKindHelp`),
                options: ADVANCE_KINDS.map((value) => ({
                  value,
                  label: t(`${D}.advanceKind.${value}`),
                })),
              },
              ...(trips.data
                ? [
                    {
                      name: "shipmentId",
                      label: t(`${D}.field.trip`),
                      type: "select" as const,
                      helperText: t(`${D}.tripRequired`),
                      options: trips.data,
                    },
                  ]
                : []),
              {
                name: "fundAccountId",
                label: t("fleet.field.fund"),
                type: "select",
                required: true,
                helperText: funds.length === 0 ? t(`${R}.noFunds`) : undefined,
                options: funds.map((fund) => ({ value: fund.id, label: fund.label })),
              },
              { name: "amount", label: t("finance.field.amount"), type: "amount", required: true },
              {
                name: "date",
                label: t("finance.field.date"),
                type: "date",
                required: true,
                defaultValue: today(),
              },
              { name: "description", label: t("finance.field.description") },
            ]}
            notice={branchNotice}
            submitLabel={t(`${R}.action.pay`)}
            onClose={onClose}
            onSubmit={(values) =>
              apiRequest(
                "POST",
                `/fleet/drivers/${driver.id}/advances`,
                {
                  branchId: driver.branchId,
                  fundAccountId: values.fundAccountId,
                  money: {
                    amount: values.amount,
                    currency: funds.find((fund) => fund.id === values.fundAccountId)?.currency,
                  },
                  date: values.date,
                  description: values.description || null,
                  kind: values.kind,
                  shipmentId: values.kind === "TRIP" ? values.shipmentId || null : null,
                },
                { "Idempotency-Key": idempotencyKey },
              )
            }
            onSaved={() => {
              refreshKeys(client);
              saved();
            }}
          />
        )
      }
    </WithSavedNotice>
  );
}

/** Sürücünün son seferleri (iptal hariç): avans talebinde isteğe bağlı sefer seçimi. */
function useDriverTripOptions(driverId: string, enabled: boolean) {
  return useQuery({
    queryKey: ["operations", "shipments", "driver", driverId, "advance-options"],
    queryFn: () =>
      apiGet<ShipmentListResponse>(
        `/shipment/shipments?driverId=${driverId}&page=0&size=50&sort=plannedPickup,desc`,
      ),
    select: (page) =>
      page.content
        .filter((row) => row.status !== "CANCELLED")
        .map((row) => ({
          value: row.id,
          label: `${row.number} · ${row.origin} → ${row.destination}`,
        })),
    enabled,
  });
}

/**
 * Avans talebi kaydet (FLEET_EDIT): sürücü telefonla arar ya da ofise gelir, talep onun adına kanal
 * TELEFON/OFİS ile açılır (karar 9). Sefer isteğe bağlıdır (sefer listesi SHIPMENT_VIEW ister).
 */
export function AdvanceRequestDialog({ driver, onClose }: DialogProps) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const channel = useChannelField();
  const currency = useCurrencyField();
  const canTrips = useCan("SHIPMENT_VIEW");
  const trips = useDriverTripOptions(driver.id, canTrips);
  const title = t(`${D}.advanceRequestTitle`, { name: driver.fullName });
  const tripsReady = !canTrips || trips.data !== undefined || trips.isError;
  return (
    <WithSavedNotice message={t(`${R}.saved.advanceRequested`)} onClose={onClose}>
      {(saved) =>
        !currency || !tripsReady ? (
          <LoadingDialog title={title} onClose={onClose} />
        ) : (
          <FormDialog
            title={title}
            fields={[
              {
                name: "kind",
                label: t(`${D}.field.advanceKind`),
                type: "select",
                required: true,
                defaultValue: "TRIP",
                options: ADVANCE_KINDS.map((value) => ({
                  value,
                  label: t(`${D}.advanceKind.${value}`),
                })),
              },
              ...(trips.data
                ? [
                    {
                      name: "shipmentId",
                      label: t(`${D}.field.trip`),
                      type: "select" as const,
                      helperText: t(`${R}.tripHelp`),
                      options: trips.data,
                    },
                  ]
                : []),
              { name: "amount", label: t("finance.field.amount"), type: "amount", required: true },
              currency,
              { name: "reason", label: t(`${D}.field.reason`) },
              channel,
            ]}
            onClose={onClose}
            onSubmit={(values) =>
              apiRequest("POST", `/fleet/drivers/${driver.id}/advance-requests`, {
                kind: values.kind,
                ...(values.shipmentId ? { shipmentId: values.shipmentId } : {}),
                money: { amount: values.amount, currency: values.currency },
                reason: values.reason || null,
                channel: values.channel,
              })
            }
            onSaved={() => {
              refreshKeys(client);
              saved();
            }}
          />
        )
      }
    </WithSavedNotice>
  );
}

/**
 * Maaş/prim/harcırah ödemesi (K-3, FINANCE_PAYMENT_CREATE): tür + tutar + banka/kasa; sunucu aynı
 * tutarda tahakkuk da yazar, sürücü bakiyesi değişmez.
 */
export function DriverPaymentDialog({ driver, onClose }: DialogProps) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const [idempotencyKey] = useState(() => crypto.randomUUID());
  const funds = useDriverFunds(driver);
  const branchNotice = useBranchNotice(driver);
  const title = t(`${D}.paymentTitle`, { name: driver.fullName });
  return (
    <WithSavedNotice message={t(`${R}.saved.paymentPosted`)} onClose={onClose}>
      {(saved) =>
        !funds ? (
          <LoadingDialog title={title} onClose={onClose} />
        ) : (
          <FormDialog
            title={title}
            fields={[
              {
                name: "kind",
                label: t(`${D}.field.paymentKind`),
                type: "select",
                required: true,
                defaultValue: "BONUS",
                helperText: t(`${D}.paymentHelp`),
                options: DRIVER_PAYMENT_KINDS.map((value) => ({
                  value,
                  label: t(`${D}.paymentKind.${value}`),
                })),
              },
              {
                name: "fundAccountId",
                label: t("fleet.field.fund"),
                type: "select",
                required: true,
                helperText: funds.length === 0 ? t(`${R}.noFunds`) : undefined,
                options: funds.map((fund) => ({ value: fund.id, label: fund.label })),
              },
              { name: "amount", label: t("finance.field.amount"), type: "amount", required: true },
              {
                name: "date",
                label: t("finance.field.date"),
                type: "date",
                required: true,
                defaultValue: today(),
              },
              { name: "note", label: t("finance.field.description") },
            ]}
            notice={branchNotice}
            onClose={onClose}
            onSubmit={(values) =>
              apiRequest(
                "POST",
                `/fleet/drivers/${driver.id}/payments`,
                {
                  kind: values.kind,
                  money: {
                    amount: values.amount,
                    currency: funds.find((fund) => fund.id === values.fundAccountId)?.currency,
                  },
                  fundAccountId: values.fundAccountId,
                  date: values.date,
                  note: values.note || null,
                },
                { "Idempotency-Key": idempotencyKey },
              )
            }
            onSaved={() => {
              refreshKeys(client);
              saved();
            }}
          />
        )
      }
    </WithSavedNotice>
  );
}

/** İzin kaydet (FLEET_EDIT): sürücü adına izin talebi (kanal TELEFON/OFİS); onay izin listesinde. */
export function LeaveRequestDialog({ driver, onClose }: DialogProps) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const channel = useChannelField();
  return (
    <WithSavedNotice message={t(`${R}.saved.leaveRequested`)} onClose={onClose}>
      {(saved) => (
        <FormDialog
          title={t(`${D}.leaveTitle`, { name: driver.fullName })}
          fields={[
            {
              name: "leaveType",
              label: t(`${D}.field.leaveType`),
              type: "select",
              required: true,
              defaultValue: "PAID",
              options: LEAVE_TYPES.map((value) => ({
                value,
                label: t(`${D}.leaveType.${value}`),
              })),
            },
            {
              name: "startDate",
              label: t(`${D}.field.startDate`),
              type: "date",
              required: true,
              defaultValue: today(),
            },
            {
              name: "endDate",
              label: t(`${D}.field.endDate`),
              type: "date",
              required: true,
              defaultValue: today(),
            },
            { name: "reason", label: t(`${D}.field.reason`) },
            channel,
          ]}
          onClose={onClose}
          onSubmit={(values) =>
            apiRequest("POST", `/fleet/drivers/${driver.id}/leave-requests`, {
              leaveType: values.leaveType,
              startDate: values.startDate,
              endDate: values.endDate,
              reason: values.reason || null,
              channel: values.channel,
            })
          }
          onSaved={() => {
            refreshKeys(client);
            saved();
          }}
        />
      )}
    </WithSavedNotice>
  );
}

/** Talep tutarı metni. */
export function requestAmount(request: Pick<AdvanceRequest, "amount" | "currency">) {
  return `${formatAmount(request.amount)} ${request.currency}`;
}

/**
 * Talebi öde / doğrudan öde (FINANCE_PAYMENT_CREATE, `POST /fleet/advance-requests/{id}/pay`).
 * Fon talebin şirketinden ve para biriminden seçilir. Onaysız talepte eşik bilgisi gösterilir;
 * eşik üstünde onay izni yoksa sunucu 403 ADVANCE_APPROVAL_REQUIRED döner (form içinde görünür).
 */
export function AdvanceRequestPayDialog({
  request,
  onClose,
}: {
  request: AdvanceRequest;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const funds = useCompanyFunds(request.companyId, true, request.currency);
  const settings = useAdvanceSettings();
  const direct = request.status !== "APPROVED";
  const setting = settings.data?.find((s) => s.companyId === request.companyId);
  const title = t(direct ? `${R}.payDirectTitle` : `${R}.payTitle`, {
    no: request.requestNo,
    name: request.driverName ?? "—",
    amount: requestAmount(request),
  });
  const thresholdText = !direct
    ? null
    : setting?.autoLimit != null
      ? t(`${R}.threshold`, {
          limit: `${formatAmount(setting.autoLimit)} ${setting.currency}`,
        })
      : t(`${R}.thresholdNone`);
  return (
    <WithSavedNotice message={t(`${R}.saved.advancePaid`)} onClose={onClose}>
      {(saved) =>
        !funds ? (
          <LoadingDialog title={title} onClose={onClose} />
        ) : (
          <FormDialog
            title={title}
            submitLabel={t(direct ? `${R}.action.directPay` : `${R}.action.pay`)}
            fields={[
              {
                name: "fundAccountId",
                label: t("fleet.field.fund"),
                type: "select",
                required: true,
                helperText:
                  funds.length === 0
                    ? t(`${R}.noFundsCurrency`, { currency: request.currency })
                    : undefined,
                options: funds.map((fund) => ({ value: fund.id, label: fund.label })),
              },
              {
                name: "date",
                label: t("finance.field.date"),
                type: "date",
                required: true,
                defaultValue: today(),
              },
              { name: "note", label: t(`${R}.field.paymentNote`) },
            ]}
            notice={() => (
              <Typography variant="body2" color="text.secondary">
                {[t(`${R}.branchLocked`, { branch: request.branchName ?? "—" }), thresholdText]
                  .filter(Boolean)
                  .join(" ")}
              </Typography>
            )}
            onClose={onClose}
            onSubmit={(values) =>
              apiRequest("POST", `/fleet/advance-requests/${request.id}/pay`, {
                fundAccountId: values.fundAccountId,
                date: values.date,
                note: values.note || null,
              })
            }
            onSaved={() => {
              refreshKeys(client);
              saved();
            }}
          />
        )
      }
    </WithSavedNotice>
  );
}

/** Talep reddi (gerekçe zorunlu; sürücü ret nedenini görür). */
export function RejectRequestDialog({
  title,
  path,
  onClose,
}: {
  title: string;
  path: string;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  return (
    <WithSavedNotice message={t(`${R}.saved.rejected`)} onClose={onClose}>
      {(saved) => (
        <FormDialog
          title={title}
          submitLabel={t(`${R}.action.reject`)}
          fields={[
            {
              name: "reason",
              label: t(`${R}.field.rejectReason`),
              required: true,
              helperText: t(`${R}.rejectHelp`),
            },
          ]}
          onClose={onClose}
          onSubmit={(values) => apiRequest("POST", path, { reason: values.reason })}
          onSaved={() => {
            void client.invalidateQueries({ queryKey: ["fleet"] });
            saved();
          }}
        />
      )}
    </WithSavedNotice>
  );
}

/** Avans talebinin olay geçmişi (talep, iletme, onay, ret, ödeme, ters kayıt). */
export function AdvanceEventsDialog({
  request,
  onClose,
}: {
  request: AdvanceRequest;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const titleId = useId();
  const events = useAdvanceEvents(request.id);
  return (
    <Dialog open fullWidth maxWidth="sm" onClose={onClose} aria-labelledby={titleId}>
      <DialogTitle id={titleId}>{t(`${R}.historyTitle`, { no: request.requestNo })}</DialogTitle>
      <DialogContent>
        <QueryState isPending={events.isPending} error={events.error} />
        {events.data && events.data.length === 0 && <Typography>{t(`${R}.noHistory`)}</Typography>}
        {events.data && events.data.length > 0 && (
          <List dense disablePadding>
            {events.data.map((event, index) => (
              <ListItem key={`${event.at}-${index}`} disableGutters divider>
                <ListItemText
                  primary={`${t(`${R}.event.${event.action}`)} · ${event.userName ?? "—"}`}
                  secondary={[formatDateTime(event.at), event.note].filter(Boolean).join(" · ")}
                />
              </ListItem>
            ))}
          </List>
        )}
      </DialogContent>
      <DialogActions>
        <Button type="button" onClick={onClose}>
          {t(`${R}.close`)}
        </Button>
      </DialogActions>
    </Dialog>
  );
}
