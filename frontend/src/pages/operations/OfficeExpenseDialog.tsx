import { Alert, Button, FormControlLabel, Stack, Switch } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { ApiError, apiGet, apiRequest } from "../../api/client";
import { useDriverOptions, useShareOptions } from "../../components/costs/costsApi";
import { ShareEditor } from "../../components/costs/ShareEditor";
import { evaluateShares, newDraft, shareLinesOf } from "../../components/costs/shareMath";
import type { ShareDraft } from "../../components/costs/types";
import {
  DialogQueryFallback,
  FieldDef,
  FormDialog,
  normalizeAmount,
  SubmitCancelled,
  today,
  useCan,
  useConfirm,
  useCurrencies,
} from "../finance/common";
import { OFFICE_CHANNELS } from "../fleet/types";
import { ShipmentFuelDialog } from "./ShipmentFuelDialog";
import type { ShipmentListResponse } from "./types";

/** Ofisten girilebilen sürücü masrafı türleri (`CostKind`; taşeron hariç). */
const OFFICE_KINDS = ["FUEL", "ADBLUE", "TOLL", "PER_DIEM", "BORDER_FEE", "OTHER"] as const;
const E = "costs.driverExpense";

/** Operasyon satırından açılışta dolu gelen sefer ve sürücü (2026-12-03). */
export interface OfficeExpensePreset {
  shipmentId: string;
  /** Seçim listesinde sefer yoksa (ör. eski sefer) gösterilecek etiket. */
  shipmentLabel: string;
  /** Seferin etaplarındaki sürücü adları; ilki varsayılan sürücüdür. */
  driverNames: string[];
}

/**
 * Ofisten sürücü masrafı (P4b-B3, karar 9): sürücü zorunlu; sefer ve araç isteğe bağlı; kanal
 * TELEFON/OFİS. Aynı fiş (409 DUPLICATE_RECEIPT) onayla ikinci kez kaydedilir.
 *
 * 2026-12-03: operasyon listesinin satır menüsünden sefer ve sürücü dolu açılır; "Onaylayarak
 * kaydet" masrafı aynı işlemde onaylar (sürücü carisine ve sefer giderine yazılır). "Masrafı
 * paylaştır" anahtarı pay düzenleyicisini açar; paylar (müşteri → yansıtma, sürücü → sürücü
 * carisine borç, taşeron, bize ait) onayla birlikte tek işlemde kaydedilir ve sefer kârlılığına
 * girer. Paylaştırma onay ister; ikinci onay düzeyi açık şirkette sunucu 409 döner.
 */
export function OfficeExpenseDialog({
  onClose,
  onSaved,
  preset,
}: {
  onClose: () => void;
  onSaved: () => void;
  preset?: OfficeExpensePreset;
}) {
  const { t } = useTranslation();
  const currencies = useCurrencies();
  const drivers = useDriverOptions();
  const canShipment = useCan("SHIPMENT_VIEW");
  const canFleet = useCan("FLEET_VIEW");
  const [sharing, setSharing] = useState(false);
  const [rows, setRows] = useState<ShareDraft[]>(() => [newDraft("CUSTOMER")]);
  const [current, setCurrent] = useState<Record<string, string | boolean>>({});
  // DA-22: yakıt tek kaynaktan (araç yakıt kaydı) girilir; bu pencere onu açar.
  const [fuel, setFuel] = useState<{ driverId?: string; shipmentId: string | null } | null>(null);
  const confirm = useConfirm({
    title: t("costs.expense.duplicateTitle"),
    confirm: t("costs.expense.duplicateConfirm"),
    cancel: t("common.cancel"),
  });
  const shipments = useQuery({
    queryKey: ["shipment", "shipments", "expense-options"],
    queryFn: () =>
      apiGet<ShipmentListResponse>(
        "/shipment/shipments?statusGroup=NOT_DELIVERED&statusGroup=DELIVERED&size=200&sort=plannedPickup,desc",
      ),
    select: (page) => page.content.filter((row) => row.status !== "CANCELLED"),
    enabled: canShipment,
  });
  const shipmentId =
    typeof current.shipmentId === "string" && current.shipmentId ? current.shipmentId : null;
  const shareOptions = useShareOptions(shipmentId);
  // Varsayılan sürücü adla bulunur: yükleme/hata durumunda kapanabilir diyalog gösterilir.
  const waitingPreset = Boolean(preset && canFleet && drivers.isPending);
  const setupError = currencies.error ?? drivers.error ?? shipments.error;
  if (!currencies.data || waitingPreset || setupError) {
    return (
      <DialogQueryFallback
        title={t(`${E}.title`)}
        isPending={!setupError && (currencies.isPending || waitingPreset)}
        error={setupError}
        onClose={onClose}
      />
    );
  }
  const driverList = drivers.data ?? [];
  const presetDriver = preset
    ? driverList.find((driver) => driver.fullName === preset.driverNames[0])
    : undefined;
  const fields: FieldDef[] = [
    {
      name: "driverId",
      searchable: true,
      label: t("driver.review.driver"),
      type: "select",
      required: true,
      defaultValue: presetDriver?.id ?? "",
      options: driverList.map((driver) => ({
        value: driver.id,
        label: `${driver.fullName} (${driver.code})`,
      })),
    },
    {
      name: "kind",
      label: t("operations.field.costKind"),
      type: "select",
      required: true,
      // DA-22: yakıt araç yakıt kaydına yönlenir; varsayılan tür doğrudan kaydedilebilen.
      defaultValue: "TOLL",
      options: OFFICE_KINDS.map((value) => ({
        value,
        label: t(`operations.costKind.${value}`),
      })),
    },
    { name: "amount", label: t("finance.field.amount"), type: "amount", required: true },
    {
      name: "currency",
      label: t("finance.field.currency"),
      type: "select",
      required: true,
      defaultValue: "TRY",
      options: currencies.data.map((item) => ({ value: item.code, label: item.code })),
    },
    {
      name: "date",
      label: t("finance.field.date"),
      type: "date",
      required: true,
      defaultValue: today(),
    },
    { name: "receiptNo", label: t("costs.expense.receiptNo") },
  ];
  if (canShipment) {
    fields.push({
      name: "shipmentId",
      label: t("costs.expense.shipment"),
      type: "select",
      helperText: t(`${E}.shipmentHint`),
      defaultValue: preset?.shipmentId ?? "",
      // Sürücü seçiliyse yalnız o sürücünün etabı olan seferler; açılıştaki sefer hep listede.
      optionsFrom: (values) => {
        const driver = driverList.find((item) => item.id === values.driverId);
        const options = (shipments.data ?? [])
          .filter(
            (row) =>
              row.id === preset?.shipmentId ||
              !driver ||
              row.driverNames?.includes(driver.fullName),
          )
          .map((row) => ({
            value: row.id,
            label: `${row.number} · ${row.origin} → ${row.destination}`,
          }));
        if (preset && !options.some((option) => option.value === preset.shipmentId)) {
          options.unshift({ value: preset.shipmentId, label: preset.shipmentLabel });
        }
        return options;
      },
    });
  }
  fields.push(
    { name: "description", label: t("finance.field.description") },
    {
      name: "channel",
      label: t(`${E}.channel`),
      type: "select",
      required: true,
      defaultValue: "PHONE",
      options: OFFICE_CHANNELS.map((value) => ({
        value,
        label: t(`fleet.driverOps.channel.${value}`),
      })),
    },
    {
      name: "approve",
      label: t(`${E}.approveNow`),
      type: "checkbox",
      defaultValue: Boolean(preset),
    },
  );
  const amountText = normalizeAmount(String(current.amount ?? ""));
  const total = /^\d+(\.\d+)?$/.test(amountText) ? Number(amountText) : 0;
  const currency = typeof current.currency === "string" ? current.currency : "TRY";
  const evaluation = evaluateShares(total, rows, { hasShipment: shipmentId !== null });
  const isFuel = current.kind === "FUEL";
  const currentDriver = typeof current.driverId === "string" ? current.driverId : "";
  const post = (values: Record<string, string>, approve: boolean, allowDuplicate: boolean) => {
    const driver = driverList.find((item) => item.id === values.driverId);
    return apiRequest("POST", "/shipment/driver-expenses", {
      driverId: values.driverId,
      shipmentId: values.shipmentId || null,
      vehicleId: driver?.currentVehicleId ?? null,
      kind: values.kind,
      money: { amount: values.amount, currency: values.currency },
      date: values.date,
      receiptNo: values.receiptNo || null,
      description: values.description || null,
      channel: values.channel,
      allowDuplicate: allowDuplicate || undefined,
      approve: approve || sharing || undefined,
      shares: sharing ? shareLinesOf(rows) : undefined,
    });
  };
  const below = (
    <Stack spacing={2}>
      {isFuel && (
        <Alert
          severity="info"
          data-testid="yakit-yonlendirme"
          action={
            <Button
              color="inherit"
              size="small"
              onClick={() =>
                setFuel({ driverId: currentDriver || undefined, shipmentId: shipmentId })
              }
            >
              {t("operations.fuelRedirectOpen")}
            </Button>
          }
        >
          {t("operations.fuelRedirect")}
        </Alert>
      )}
      <FormControlLabel
        control={
          <Switch checked={sharing} onChange={(event) => setSharing(event.target.checked)} />
        }
        label={t(`${E}.shareSwitch`)}
      />
      {sharing && (
        <>
          <Alert severity="info">{t(`${E}.shareHelp`)}</Alert>
          {total <= 0 ? (
            <Alert severity="warning">{t(`${E}.shareNeedsAmount`)}</Alert>
          ) : !shareOptions.ready ? (
            <Alert severity="info">{t("common.loading")}</Alert>
          ) : (
            <ShareEditor
              idPrefix="hizli-pay"
              total={total}
              currency={currency}
              rows={rows}
              onChange={setRows}
              options={shareOptions.options}
              hasShipment={shipmentId !== null}
              evaluation={evaluation}
            />
          )}
        </>
      )}
    </Stack>
  );
  return (
    <>
      <FormDialog
        title={t(`${E}.title`)}
        fields={fields}
        maxWidth={sharing ? "md" : "sm"}
        onClose={onClose}
        onValuesChange={(values) => setCurrent({ ...values })}
        below={below}
        submitDisabled={isFuel || (sharing && (!evaluation.valid || total <= 0))}
        onSubmit={async (values, flags) => {
          const approve = Boolean(flags.approve);
          try {
            return await post(values, approve, false);
          } catch (error) {
            if (!(error instanceof ApiError) || error.body.code !== "DUPLICATE_RECEIPT")
              throw error;
            if (!(await confirm.ask(t("costs.expense.duplicateBody")))) {
              throw new SubmitCancelled();
            }
            return post(values, approve, true);
          }
        }}
        onSaved={() => {
          onClose();
          onSaved();
        }}
      />
      {confirm.dialog}
      {fuel && (
        <ShipmentFuelDialog
          shipmentId={fuel.shipmentId}
          driverId={fuel.driverId}
          vehicleId={driverList.find((item) => item.id === fuel.driverId)?.currentVehicleId}
          onClose={() => setFuel(null)}
          onSaved={() => {
            onClose();
            onSaved();
          }}
        />
      )}
    </>
  );
}
