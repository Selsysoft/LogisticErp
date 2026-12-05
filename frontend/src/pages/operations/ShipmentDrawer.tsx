import CloseIcon from "@mui/icons-material/Close";
import {
  Alert,
  Box,
  Button,
  Chip,
  Drawer,
  IconButton,
  Link,
  MenuItem,
  Stack,
  Tab,
  Tabs,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient, UseQueryResult } from "@tanstack/react-query";
import { FormEvent, KeyboardEvent, useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { SIDE_DRAWER_PAPER_OFFSET } from "../../components/sideDrawer";
import { TOKENS } from "../../theme";
import { apiGet, apiRequest } from "../../api/client";
import { MissingStatusIcon } from "../../components/completeness/MissingStatusIcon";
import { ErrorState } from "../../components/ErrorState";
import { RecordTrail } from "../../components/RecordTrail";
import { DataTable, formatMoney, QueryState, useCan } from "../finance/common";
import { Page } from "../finance/types";
import { CancelMode, CancelShipmentDialog } from "./CancelShipmentDialog";
import { CargoSection } from "./CargoSection";
import { formatDateTime, STATUS_COLORS, toInstant, useShipmentOptions } from "./common";
import { LegsSection } from "./LegsSection";
import { MovementsTab } from "./MovementsTab";
import { PerDiemSection } from "./PerDiemSection";
import { PodSection } from "./PodSection";
import { DRAWER_TABS, DrawerTab, useShipmentDrawer } from "./shipmentDrawerParams";
import { lockReason, ShipmentField, toLocalInput } from "./shipmentEdit";
import { ShipmentFilesSection } from "./ShipmentFilesSection";
import { StopsSection } from "./StopsSection";
import { ChangeLog, NextStep, Shipment, ShipmentListRow } from "./types";

type FieldKind = "text" | "select" | "datetime" | "number";

type GeneralField = Exclude<ShipmentField, "price">;

/** Genel sekmesi ızgarası (2026-12-05): ilişkili alanlar yan yana çift, araç tipi/not/neden üçlü. */
const GENERAL_FIELDS: { name: GeneralField; kind: FieldKind }[] = [
  { name: "accountId", kind: "select" },
  { name: "distanceKm", kind: "number" },
  { name: "shipperName", kind: "text" },
  { name: "shipperAddress", kind: "text" },
  { name: "consigneeName", kind: "text" },
  { name: "consigneeAddress", kind: "text" },
  { name: "origin", kind: "text" },
  { name: "destination", kind: "text" },
  { name: "plannedPickup", kind: "datetime" },
  { name: "plannedDelivery", kind: "datetime" },
];

/** Fiyat satırından sonra üçlü satırda duran metin alanları. */
const GENERAL_FIELDS_LAST: ("vehicleType" | "notes")[] = ["vehicleType", "notes"];

const ALL_GENERAL_FIELDS: { name: GeneralField; kind: FieldKind }[] = [
  ...GENERAL_FIELDS,
  ...GENERAL_FIELDS_LAST.map((name) => ({ name, kind: "text" as FieldKind })),
];

const NOTES_ONLY_LOCK = "operations.lock.notesOnly";

// Altı sütunlu ızgara: çift alan 3, üçlü alan 2 sütun; dar ekranda hepsi tam satır.
const PAIR = { xs: "1 / -1", sm: "span 3" };
const TRIPLE = { xs: "1 / -1", sm: "span 2" };

/** Pencere alanlarıyla aynı görünüm: etiket kutunun üstünde, kalın; alanlar açık zeminli panelde. */
const GENERAL_GRID_SX = {
  display: "grid",
  gridTemplateColumns: "repeat(6, minmax(0, 1fr))",
  columnGap: 1.5,
  rowGap: 1.5,
  alignItems: "start",
  p: 1.5,
  border: 1,
  borderColor: "divider",
  borderRadius: 1,
  bgcolor: "grey.50",
  "& .MuiFormControl-root": { minWidth: 0 },
  "& .MuiFormControl-root > .MuiInputLabel-root": {
    position: "static",
    transform: "none",
    fontSize: TOKENS.label.size,
    fontWeight: TOKENS.label.weight,
    color: TOKENS.label.color,
    marginBottom: "3px",
    maxWidth: "100%",
    whiteSpace: "normal",
  },
  "& .MuiInputBase-root": { bgcolor: "background.paper" },
  "& .MuiInputBase-root.Mui-disabled": { bgcolor: "grey.100" },
  "& .MuiOutlinedInput-notchedOutline legend": { maxWidth: 0 },
} as const;

function initialValues(shipment: Shipment): Record<string, string> {
  return {
    accountId: shipment.accountId,
    shipperName: shipment.shipperName ?? "",
    shipperAddress: shipment.shipperAddress ?? "",
    consigneeName: shipment.consigneeName ?? "",
    consigneeAddress: shipment.consigneeAddress ?? "",
    origin: shipment.origin,
    destination: shipment.destination,
    plannedPickup: toLocalInput(shipment.plannedPickup),
    plannedDelivery: toLocalInput(shipment.plannedDelivery),
    vehicleType: shipment.vehicleType ?? "",
    distanceKm: shipment.distanceKm != null ? String(shipment.distanceKm) : "",
    notes: shipment.notes ?? "",
    net: String(shipment.net.amount),
    taxRateId: "",
    reason: "",
  };
}

const number = (value: string) => Number(value.replace(",", "."));

/**
 * Tutar metni: boşsa null; "1.234,56" (Türkçe binlik), "1234,56" ve "1234.56" okunur; geçersizse
 * NaN.
 */
export function parseAmount(value: string): number | null {
  const text = value.trim().replace(/\s/g, "");
  if (text === "") {
    return null;
  }
  const normalized = text.includes(",") ? text.replace(/\./g, "").replace(",", ".") : text;
  return /^\d+(\.\d+)?$/.test(normalized) ? Number(normalized) : Number.NaN;
}

/** Değişen alanlardan `UpdateShipmentRequest` (null alan değişmez, "" metni temizler). */
export function changesOf(initial: Record<string, string>, values: Record<string, string>) {
  const body: Record<string, unknown> = {};
  for (const { name, kind } of ALL_GENERAL_FIELDS) {
    if (values[name] === initial[name]) {
      continue;
    }
    if (kind === "datetime") {
      body[name] = toInstant(values[name]);
    } else if (kind === "number") {
      if (values[name] !== "") {
        body[name] = number(values[name]);
      }
    } else {
      body[name] = values[name].trim();
    }
  }
  const net = parseAmount(values.net);
  if (
    (values.net !== initial.net || values.taxRateId !== "") &&
    net !== null &&
    !Number.isNaN(net)
  ) {
    body.price = { net, taxRateId: values.taxRateId || null };
  }
  if (Object.keys(body).length > 0 && values.reason.trim()) {
    body.reason = values.reason.trim();
  }
  return body;
}

/** Sıradaki adımlar: izin verilmeyen adım pasif ve nedeni yazılı (DA-1 1.2). */
function NextSteps({ shipment }: { shipment: Shipment }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const canInvoice = useCan("SHIPMENT_INVOICE");
  const [cancelling, setCancelling] = useState<CancelMode | null>(null);
  const move = useMutation({
    mutationFn: (status: string) =>
      apiRequest("POST", `/shipment/shipments/${shipment.id}/status`, { status }),
    onSuccess: () => client.invalidateQueries({ queryKey: ["shipment"] }),
  });
  const steps = shipment.nextSteps ?? [];
  if (!canDispatch || steps.length === 0) {
    return null;
  }
  const label = (step: NextStep) =>
    step.action === "CANCEL_WITH_COSTS"
      ? t("operations.cancelDialog.step")
      : t(`operations.action.to.${step.target}`);
  const button = (step: NextStep) => {
    const common = {
      variant: step.primary ? ("contained" as const) : ("outlined" as const),
      color: step.target === "CANCELLED" ? ("error" as const) : ("primary" as const),
      size: "small" as const,
      disabled: !step.allowed || move.isPending,
    };
    if (step.action === "CANCEL_WITH_COSTS") {
      // P4-UI2a: kısmi bedelle iptal fatura yetkisi ister (sunucu SHIPMENT_INVOICE).
      return (
        <Button
          {...common}
          disabled={common.disabled || !canInvoice}
          title={canInvoice ? undefined : t("operations.cancelDialog.needsInvoice")}
          onClick={() => setCancelling("costs")}
        >
          {label(step)}
        </Button>
      );
    }
    if (step.action !== "STATUS") {
      // Fatura ve kapanış kendi formuyla sefer ayrıntı sayfasında yapılır.
      return (
        <Button {...common} component={RouterLink} to={`/operations/shipments/${shipment.id}`}>
          {label(step)}
        </Button>
      );
    }
    return (
      <Button
        {...common}
        onClick={() =>
          step.target === "CANCELLED" ? setCancelling("status") : move.mutate(step.target)
        }
      >
        {label(step)}
      </Button>
    );
  };
  return (
    <Box sx={{ mb: 2 }}>
      <Typography variant="subtitle2" component="h3" sx={{ mb: 1 }}>
        {t("operations.drawer.nextSteps")}
      </Typography>
      <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
        {steps.map((step) => (
          <Box key={`${step.action}-${step.target}`}>
            {button(step)}
            {!step.allowed && step.reason && (
              <Typography variant="caption" color="text.secondary" component="div">
                {step.reason}
              </Typography>
            )}
          </Box>
        ))}
      </Stack>
      {move.isError && <ErrorState error={move.error} />}
      {cancelling && (
        <CancelShipmentDialog
          shipment={shipment}
          mode={cancelling}
          onClose={() => setCancelling(null)}
        />
      )}
    </Box>
  );
}

/** Genel sekmesi: duruma göre düzenlenebilir alanlar; kilitli alan pasif ve nedeni yazılı. */
function GeneralTab({ shipment }: { shipment: Shipment }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const options = useShipmentOptions();
  const initial = useMemo(() => initialValues(shipment), [shipment]);
  const [values, setValues] = useState(initial);
  const [notice, setNotice] = useState<string | null>(null);
  const save = useMutation({
    mutationFn: (body: Record<string, unknown>) =>
      apiRequest<Shipment>("PATCH", `/shipment/shipments/${shipment.id}`, body),
    onSuccess: () => {
      setNotice(t("operations.drawer.saved"));
      // Vergi oranı tek seferlik seçimdir; kalırsa sonraki her kayıt fiyatı yeniden gönderir.
      setValues((current) => ({ ...current, reason: "", taxRateId: "" }));
      void client.invalidateQueries({ queryKey: ["shipment"] });
    },
  });
  const labels: Record<string, string> = { accountId: "customer", notes: "note" };
  const field = (name: string) => t(`operations.field.${labels[name] ?? name}`);
  const set = (name: string) => (event: { target: { value: string } }) => {
    setNotice(null);
    setValues((current) => ({ ...current, [name]: event.target.value }));
  };
  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (Number.isNaN(parseAmount(values.net))) {
      setNotice(t("common.invalidAmount"));
      return;
    }
    const body = changesOf(initial, values);
    if (Object.keys(body).length === 0) {
      setNotice(t("operations.drawer.noChanges"));
      return;
    }
    save.mutate(body);
  };
  const priceLock = lockReason(shipment.status, "price");
  // P4-UI2b: durak varken çıkış/varış duraklardan türetilir (sunucu 422 ROUTE_FROM_STOPS).
  const fieldLock = (name: ShipmentField) =>
    (name === "origin" || name === "destination") && (shipment.stops?.length ?? 0) > 0
      ? "operations.stops.routeLocked"
      : lockReason(shipment.status, name);
  // Seçenek listesinde olmayan (ör. pasif) mevcut müşteri de seçili görünsün.
  const customers = [...(options.data?.customers ?? [])];
  if (!customers.some((c) => c.id === shipment.accountId)) {
    customers.unshift({ id: shipment.accountId, label: shipment.accountName });
  }

  return (
    <Box component="form" noValidate onSubmit={submit}>
      <NextSteps shipment={shipment} />
      <Typography variant="body2" sx={{ mb: 2 }}>
        {formatMoney(shipment.net)} · {t("crm.field.total")}: {formatMoney(shipment.total)}
        {shipment.receivable && (
          <span data-testid="sefer-alacagi-ozet">
            {" · "}
            {t("operations.stops.waiting.receivableTotal", {
              receivable: formatMoney(shipment.receivable),
            })}
          </span>
        )}
      </Typography>
      {save.isError && <ErrorState error={save.error} />}
      <Box data-testid="shipment-general-grid" sx={GENERAL_GRID_SX}>
        {GENERAL_FIELDS.map(({ name, kind }) => {
          const lock = canDispatch ? fieldLock(name) : null;
          return (
            <TextField
              key={name}
              id={`shipment-${name}`}
              size="small"
              label={field(name)}
              select={kind === "select"}
              type={kind === "datetime" ? "datetime-local" : "text"}
              value={values[name]}
              onChange={set(name)}
              disabled={!canDispatch || lock !== null}
              // "Yalnız not değişir" her alanda tekrar ediyordu (2026-12-05); kilit pasif alanla görünür.
              helperText={lock && lock !== NOTES_ONLY_LOCK ? t(lock) : undefined}
              multiline={name === "notes"}
              sx={{ gridColumn: PAIR }}
              slotProps={{
                inputLabel: { shrink: true },
                htmlInput: kind === "number" ? { inputMode: "decimal" } : undefined,
              }}
            >
              {kind === "select" &&
                customers.map((option) => (
                  <MenuItem key={option.id} value={option.id}>
                    {option.label}
                  </MenuItem>
                ))}
            </TextField>
          );
        })}
        <TextField
          id="shipment-net"
          size="small"
          label={`${field("net")} (${shipment.net.currency})`}
          value={values.net}
          onChange={set("net")}
          disabled={!canDispatch || priceLock !== null}
          helperText={priceLock ? t(priceLock) : undefined}
          sx={{ gridColumn: PAIR }}
          slotProps={{ inputLabel: { shrink: true }, htmlInput: { inputMode: "decimal" } }}
        />
        <TextField
          id="shipment-taxRate"
          size="small"
          select
          label={field("taxRate")}
          value={values.taxRateId}
          onChange={set("taxRateId")}
          disabled={!canDispatch || priceLock !== null}
          sx={{ gridColumn: PAIR }}
          slotProps={{ inputLabel: { shrink: true } }}
        >
          <MenuItem value="">—</MenuItem>
          {(options.data?.taxRates ?? []).map((rate) => (
            <MenuItem key={rate.id} value={rate.id}>
              {rate.label}
            </MenuItem>
          ))}
        </TextField>
        {GENERAL_FIELDS_LAST.map((name) => {
          const lock = canDispatch ? fieldLock(name) : null;
          return (
            <TextField
              key={name}
              id={`shipment-${name}`}
              size="small"
              label={field(name)}
              value={values[name]}
              onChange={set(name)}
              disabled={!canDispatch || lock !== null}
              helperText={lock && lock !== NOTES_ONLY_LOCK ? t(lock) : undefined}
              multiline={name === "notes"}
              sx={{ gridColumn: TRIPLE }}
              slotProps={{ inputLabel: { shrink: true } }}
            />
          );
        })}
        {canDispatch && (
          <TextField
            id="shipment-reason"
            size="small"
            label={field("reason")}
            value={values.reason}
            onChange={set("reason")}
            sx={{ gridColumn: TRIPLE }}
            slotProps={{ inputLabel: { shrink: true } }}
          />
        )}
      </Box>
      {canDispatch && (
        <Stack direction="row" spacing={1} sx={{ alignItems: "center", mt: 2 }}>
          <Button type="submit" variant="contained" disabled={save.isPending}>
            {t("common.save")}
          </Button>
          <Typography role="status" variant="body2" color="text.secondary">
            {notice}
          </Typography>
        </Stack>
      )}
    </Box>
  );
}

/** Değişiklik günlüğü: eski → yeni, neden ve kullanıcı. */
function ChangeLogTab({ shipmentId }: { shipmentId: string }) {
  const { t } = useTranslation();
  const log = useQuery({
    queryKey: ["shipment", "change-log", shipmentId],
    queryFn: () => apiGet<ChangeLog[]>(`/shipment/shipments/${shipmentId}/change-log`),
  });
  const fieldLabel = (name: string) =>
    t(`operations.changeLog.field.${name}`, {
      defaultValue: t(`operations.field.${name}`, { defaultValue: name }),
    });
  if (!log.data) {
    return <QueryState isPending={log.isPending} error={log.error} />;
  }
  if (log.data.length === 0) {
    return <Typography color="text.secondary">{t("operations.changeLog.empty")}</Typography>;
  }
  return (
    <DataTable
      rows={log.data}
      rowKey={(row) => row.id}
      columns={[
        {
          id: "when",
          header: t("operations.field.when"),
          render: (r) => formatDateTime(r.createdAt),
        },
        {
          id: "entity",
          header: t("operations.field.entity"),
          render: (r) => t(`operations.changeLog.entity.${r.entity}`),
        },
        { id: "field", header: t("operations.field.field"), render: (r) => fieldLabel(r.field) },
        {
          id: "change",
          header: `${t("operations.field.oldValue")} → ${t("operations.field.newValue")}`,
          render: (r) => `${r.oldValue ?? "—"} → ${r.newValue ?? "—"}`,
        },
        { id: "reason", header: t("operations.field.reason"), render: (r) => r.reason ?? "" },
        { id: "createdBy", header: t("operations.field.createdBy"), render: (r) => r.createdBy },
      ]}
    />
  );
}

function DrawerBody({ shipment, tab }: { shipment: UseQueryResult<Shipment>; tab: DrawerTab }) {
  const { t } = useTranslation();
  // Harcırah ucu PAYROLL_VIEW ister; izinsiz kullanıcıda bölüm hiç çizilmez (403 kutusu yok).
  const canPerDiem = useCan("PAYROLL_VIEW");
  if (!shipment.data) {
    return <QueryState isPending={shipment.isPending} error={shipment.error} />;
  }
  const data = shipment.data;
  return (
    <>
      <Stack
        direction="row"
        spacing={1}
        useFlexGap
        sx={{ alignItems: "center", mb: 1, flexWrap: "wrap" }}
      >
        <Chip
          size="small"
          color={STATUS_COLORS[data.status]}
          label={t(`operations.status.${data.status}`)}
        />
        <Typography variant="body2">
          {data.accountName} · {data.origin} → {data.destination}
        </Typography>
        <Link component={RouterLink} to={`/operations/shipments/${data.id}`} variant="body2">
          {t("operations.drawer.openDetail")}
        </Link>
      </Stack>
      <Box role="tabpanel" id={`sefer-panel-${tab}`} aria-labelledby={`sefer-tab-${tab}`}>
        {tab === "genel" && <GeneralTab key={data.id} shipment={data} />}
        {tab === "duraklar" && <StopsSection shipment={data} />}
        {tab === "etaplar" && <LegsSection shipment={data} />}
        {tab === "yuk" && <CargoSection shipment={data} />}
        {tab === "teslim" && (
          <>
            <PodSection shipment={data} />
            {canPerDiem && <PerDiemSection shipment={data} />}
          </>
        )}
        {tab === "hareketler" && <MovementsTab shipment={data} />}
        {tab === "belgeler" && (
          <>
            <Alert severity="info" sx={{ mb: 2 }}>
              {t("operations.notice.filesOnly")}
            </Alert>
            <ShipmentFilesSection shipmentId={data.id} />
          </>
        )}
        {tab === "gunluk" && <ChangeLogTab shipmentId={data.id} />}
      </Box>
      <RecordTrail
        createdByName={data.createdByName}
        createdAt={data.createdAt}
        updatedByName={data.updatedByName}
        updatedAt={data.updatedAt}
      />
    </>
  );
}

/**
 * Çekmece başlığındaki eksik ikonu için seferin eksikleri: ayrıntı yanıtı eksik taşımaz, liste
 * ucu taşır; sefer numarasıyla aranır. Anahtar `["shipment", ...]` altında olduğundan her yazma
 * (belge yükleme, teslim kaydı, fatura…) sonrası yenilenir ve eksik giderilince ikon kaybolur.
 */
export function useShipmentMissing(number: string | undefined, id: string | null) {
  const found = useQuery({
    queryKey: ["shipment", "list", "missing", id, number],
    queryFn: () =>
      apiGet<Page<ShipmentListRow>>(
        `/shipment/shipments?page=0&size=5&search=${encodeURIComponent(number ?? "")}`,
      ),
    enabled: !!id && !!number,
  });
  return found.data?.content.find((row) => row.id === id)?.missing ?? [];
}

/**
 * Sefer çekmecesi (DA-1 1.15 + D-10): `?sefer=<id>&sekme=genel|duraklar|etaplar|yuk|teslim|belgeler|gunluk`.
 * Düzenleme, araç değişimi, etap km'si, taşeron bilgisi, yük kalemleri, ekler ve değişiklik günlüğü
 * ayrı sayfa açılmadan tek sağ çekmecede.
 */
export function ShipmentDrawer() {
  const { t } = useTranslation();
  const { shipmentId, tab, setTab, close } = useShipmentDrawer();
  const shipment = useQuery({
    queryKey: ["shipment", "detail", shipmentId],
    queryFn: () => apiGet<Shipment>(`/shipment/shipments/${shipmentId}`),
    enabled: !!shipmentId,
  });
  const missing = useShipmentMissing(shipment.data?.number, shipmentId);

  return (
    // Kalıcı (modal olmayan) çekmece: liste etkin kalır, başka satır seçilince çekmece o sefere geçer.
    <Drawer
      anchor="right"
      variant="persistent"
      open={!!shipmentId}
      slotProps={{
        paper: {
          sx: { width: { xs: "100%", md: 760 }, p: 2, boxShadow: 8, ...SIDE_DRAWER_PAPER_OFFSET },
          role: "region",
          "aria-labelledby": "sefer-cekmece-baslik",
          onKeyDown: (event: KeyboardEvent) => {
            if (event.key === "Escape") {
              close();
            }
          },
        },
      }}
    >
      {shipmentId && (
        <>
          <Stack direction="row" sx={{ alignItems: "center", justifyContent: "space-between" }}>
            <Stack direction="row" spacing={1} sx={{ alignItems: "center", minWidth: 0 }}>
              <Typography id="sefer-cekmece-baslik" variant="h6" component="h2">
                {t("operations.drawer.title", { number: shipment.data?.number ?? "" })}
              </Typography>
              <MissingStatusIcon missing={missing} />
            </Stack>
            <IconButton aria-label={t("operations.drawer.close")} onClick={close}>
              <CloseIcon />
            </IconButton>
          </Stack>
          <Tabs
            value={tab}
            onChange={(_, value: DrawerTab) => setTab(value)}
            variant="scrollable"
            allowScrollButtonsMobile
            sx={{ mb: 2, borderBottom: 1, borderColor: "divider" }}
          >
            {DRAWER_TABS.map((value) => (
              <Tab
                key={value}
                value={value}
                id={`sefer-tab-${value}`}
                aria-controls={`sefer-panel-${value}`}
                label={
                  value === "hareketler"
                    ? t("shipmentMovements.tab")
                    : t(`operations.drawer.tabs.${value}`)
                }
              />
            ))}
          </Tabs>
          <DrawerBody shipment={shipment} tab={tab} />
        </>
      )}
    </Drawer>
  );
}
