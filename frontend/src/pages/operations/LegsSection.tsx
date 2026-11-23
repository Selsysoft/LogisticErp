import { Alert, Box, Button, Stack, Typography } from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { ApiError, apiGet, apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { orNull } from "../crm/common";
import {
  DataTable,
  FieldDef,
  FormDialog,
  formatAmount,
  SectionHeader,
  useCan,
  useCurrencies,
} from "../finance/common";
import { AvailabilityRow } from "../fleet/types";
import { canEditLegs, formatDateTime, toInstant, useShipmentOptions } from "./common";
import { LegTransportDialog } from "./LegTransportDialog";
import { editLevel } from "./shipmentEdit";
import { Candidates, Leg, Shipment } from "./types";

type IssueText = (issue: string, subject: "VEHICLE" | "DRIVER") => string;

/** Kaynağın durumunu seçim listesinde okunur metne çevirir. */
function useIssueText(): IssueText {
  const { t } = useTranslation();
  return (issue: string, subject: "VEHICLE" | "DRIVER") => {
    const [code, value] = issue.split(":");
    if (code === "EXPIRED" || code === "MISSING") {
      return `${t(`fleet.issue.${code}`)}: ${t(`fleet.docType.${value}`, { defaultValue: value })}`;
    }
    if (code === "STATUS") {
      return t(`fleet.${subject === "VEHICLE" ? "vehicleStatus" : "driverStatus"}.${value}`);
    }
    return t(`fleet.issue.${code}`);
  };
}

/** Sunucu "Ad · KOD:DEĞER" döner (uyarı ve 422 DOCUMENTS_INVALID ayrıntısı); kodu okunur metne çevirir. */
function warningText(issueText: IssueText, warning: string) {
  const [name, issue] = warning.split(" · ");
  return issue ? `${name}: ${issueText(issue, "VEHICLE")}` : warning;
}

/**
 * Belge politikası BLOCK iken atama/değişim 422 DOCUMENTS_INVALID döner (P3-F1); pencerede eksik
 * listesi okunur metinle gösterilsin diye hata yerel iletiyle yeniden fırlatılır.
 */
async function withDocumentList<T>(
  call: () => Promise<T>,
  issueText: IssueText,
  message: string,
): Promise<T> {
  try {
    return await call();
  } catch (error) {
    if (error instanceof ApiError && error.body.code === "DOCUMENTS_INVALID") {
      throw new ApiError(error.status, {
        ...error.body,
        message,
        details: (error.body.details ?? []).map((detail) => warningText(issueText, detail)),
      });
    }
    throw error;
  }
}

function useCandidateOptions(leg: Leg) {
  const issueText = useIssueText();
  const candidates = useQuery({
    queryKey: ["shipment", "candidates", leg.id],
    queryFn: () => apiGet<Candidates>(`/shipment/legs/${leg.id}/candidates`),
  });
  const toOption = (row: AvailabilityRow) => ({
    value: row.subjectId,
    label:
      row.issues.length === 0
        ? row.name
        : `${row.name} — ${row.issues.map((issue) => issueText(issue, row.subjectType)).join(", ")}`,
  });
  return { candidates, toOption };
}

/** Araç, dorse, sürücü ve "varsayılanları eşlemeden al" alanları (atama ve değişim ortak). */
function resourceFields(
  t: (key: string) => string,
  leg: Leg,
  data: Candidates,
  toOption: (row: AvailabilityRow) => { value: string; label: string },
): FieldDef[] {
  return [
    {
      name: "vehicleId",
      label: t("operations.field.vehicle"),
      type: "select",
      required: true,
      defaultValue: leg.vehicleId ?? "",
      options: data.vehicles.map(toOption),
    },
    {
      name: "trailerId",
      label: t("operations.field.trailer"),
      type: "select",
      defaultValue: leg.trailerId ?? "",
      options: data.trailers.map(toOption),
    },
    {
      name: "driverId",
      label: t("operations.field.driver"),
      type: "select",
      defaultValue: leg.driverId ?? "",
      options: data.drivers.map(toOption),
    },
    {
      name: "useFleetDefaults",
      label: t("operations.field.useFleetDefaults"),
      type: "checkbox",
      defaultValue: true,
    },
  ];
}

function AssignFleetDialog({
  leg,
  swap,
  onClose,
  onAssigned,
}: {
  leg: Leg;
  /** Yüklenen/yoldaki seferde araç değişimi (`POST /legs/{id}/swap`, neden zorunlu). */
  swap: boolean;
  onClose: () => void;
  onAssigned: (warnings: string[]) => void;
}) {
  const { t } = useTranslation();
  const issueText = useIssueText();
  const warnings = useRef<string[]>([]);
  const { candidates, toOption } = useCandidateOptions(leg);
  if (candidates.error) {
    return <ErrorState error={candidates.error} />;
  }
  if (!candidates.data) {
    return null;
  }
  const fields = resourceFields(t, leg, candidates.data, toOption);
  if (swap) {
    fields.push(
      { name: "location", label: t("operations.field.swapLocation") },
      {
        name: "plannedEnd",
        label: t("operations.field.swapPlannedEnd"),
        type: "datetime",
        helperText: t("operations.notice.swapPlannedEnd"),
      },
      {
        name: "reason",
        label: t("operations.field.reason"),
        required: true,
        helperText: t("operations.notice.swapExplain"),
      },
    );
  }
  return (
    <FormDialog
      title={t(swap ? "operations.action.swap" : "operations.action.assignFleet")}
      fields={fields}
      onClose={onClose}
      onSubmit={async (values, flags) => {
        const body = {
          vehicleId: values.vehicleId,
          trailerId: orNull(values.trailerId),
          driverId: orNull(values.driverId),
          useFleetDefaults: flags.useFleetDefaults,
          ...(swap
            ? {
                location: orNull(values.location),
                reason: values.reason,
                plannedEnd: values.plannedEnd ? toInstant(values.plannedEnd) : null,
              }
            : {}),
        };
        const result = await withDocumentList(
          () =>
            apiRequest<{ warnings: string[] }>(
              "POST",
              `/shipment/legs/${leg.id}/${swap ? "swap" : "assign"}`,
              body,
            ),
          issueText,
          t("operations.notice.documentsInvalid"),
        );
        warnings.current = result.warnings ?? [];
      }}
      onSaved={() => onAssigned(warnings.current)}
    />
  );
}

function AssignCarrierDialog({
  leg,
  onClose,
  onAssigned,
}: {
  leg: Leg;
  onClose: () => void;
  onAssigned: () => void;
}) {
  const { t } = useTranslation();
  const options = useShipmentOptions();
  const currencies = useCurrencies();
  if (!options.data || !currencies.data) {
    return null;
  }
  const field = (name: string) => t(`operations.field.${name}`);
  return (
    <FormDialog
      title={t("operations.action.assignCarrier")}
      fields={[
        {
          name: "carrierAccountId",
          label: field("carrier"),
          type: "select",
          required: true,
          defaultValue: leg.carrierAccountId ?? "",
          options: options.data.carriers.map((c) => ({ value: c.id, label: c.label })),
        },
        { name: "amount", label: field("carrierCost"), type: "amount", required: true },
        {
          name: "currency",
          label: t("finance.field.currency"),
          type: "select",
          required: true,
          defaultValue: "TRY",
          options: currencies.data.map((c) => ({ value: c.code, label: c.code })),
        },
        {
          name: "carrierPlate",
          label: field("carrierPlate"),
          defaultValue: leg.carrierPlate ?? "",
        },
        {
          name: "carrierTrailerPlate",
          label: field("carrierTrailerPlate"),
          defaultValue: leg.carrierTrailerPlate ?? "",
        },
        {
          name: "carrierDriverName",
          label: field("carrierDriverName"),
          defaultValue: leg.carrierDriverName ?? "",
        },
        {
          name: "carrierDriverPhone",
          label: field("carrierDriverPhone"),
          defaultValue: leg.carrierDriverPhone ?? "",
        },
      ]}
      onClose={onClose}
      onSubmit={(values) =>
        apiRequest("POST", `/shipment/legs/${leg.id}/assign`, {
          carrierAccountId: values.carrierAccountId,
          carrierCost: { amount: values.amount, currency: values.currency },
          carrierPlate: orNull(values.carrierPlate.toUpperCase().replace(/\s+/g, "")),
          carrierTrailerPlate: orNull(values.carrierTrailerPlate.toUpperCase().replace(/\s+/g, "")),
          carrierDriverName: orNull(values.carrierDriverName),
          carrierDriverPhone: orNull(values.carrierDriverPhone),
        })
      }
      onSaved={onAssigned}
    />
  );
}

/** D-10: etap başı/sonu sayaç girişi (`PUT /fleet/legs/{id}/odometer`). */
function OdometerDialog({
  leg,
  onClose,
  onSaved,
}: {
  leg: Leg;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  return (
    <FormDialog
      title={`${t("operations.action.odometer")} · ${leg.vehiclePlate ?? ""}`}
      fields={[
        {
          name: "startOdometer",
          label: t("operations.field.startOdometer"),
          type: "amount",
          defaultValue: leg.startOdometer != null ? String(leg.startOdometer) : "",
        },
        {
          name: "endOdometer",
          label: t("operations.field.endOdometer"),
          type: "amount",
          defaultValue: leg.endOdometer != null ? String(leg.endOdometer) : "",
        },
      ]}
      onClose={onClose}
      onSubmit={(values) =>
        apiRequest("PUT", `/fleet/legs/${leg.id}/odometer`, {
          startOdometer: orNull(values.startOdometer),
          endOdometer: orNull(values.endOdometer),
        })
      }
      onSaved={onSaved}
    />
  );
}

/** Atama hücresi: öz filo (plaka / dorse · sürücü) ya da taşeron (firma, plaka, şoför, telefon). */
function AssignmentCell({ leg }: { leg: Leg }) {
  const { t } = useTranslation();
  if (leg.carrierName) {
    const plates = [leg.carrierPlate, leg.carrierTrailerPlate].filter(Boolean).join(" / ");
    const driver = [leg.carrierDriverName, leg.carrierDriverPhone].filter(Boolean).join(" · ");
    return (
      <>
        <div>{`${t("operations.field.carrier")}: ${leg.carrierName}`}</div>
        {(plates || driver) && (
          <Typography variant="body2" color="text.secondary">
            {[plates, driver].filter(Boolean).join(" · ")}
          </Typography>
        )}
      </>
    );
  }
  if (leg.vehiclePlate) {
    return (
      <>{`${leg.vehiclePlate}${leg.trailerPlate ? ` / ${leg.trailerPlate}` : ""} · ${leg.driverName ?? "—"}`}</>
    );
  }
  return <>{t("operations.field.unassigned")}</>;
}

function kmText(leg: Leg) {
  if (leg.startOdometer == null && leg.endOdometer == null) {
    return "—";
  }
  const range = `${leg.startOdometer != null ? formatAmount(leg.startOdometer) : "?"} → ${
    leg.endOdometer != null ? formatAmount(leg.endOdometer) : "?"
  }`;
  return leg.actualKm != null ? `${range} (${formatAmount(leg.actualKm)} km)` : range;
}

type DialogState = { kind: "fleet" | "swap" | "carrier" | "odometer" | "transport"; leg: Leg };

export function LegsSection({ shipment }: { shipment: Shipment }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const editable = canDispatch && canEditLegs(shipment.status);
  // DA-1 1.2: yüklenen/yoldaki seferde öz filo etabının aracı değiştirilebilir (etap geçmişiyle).
  const swappable = canDispatch && editLevel(shipment.status) === "RESTRICTED";
  const kmAllowed = canDispatch && shipment.status !== "CANCELLED";
  // P6-F3: taşıma bilgisi iptal, faturalı ve kapalı seferde değişmez (sunucu 409).
  const transportEditable =
    canDispatch && !["CANCELLED", "INVOICED", "CLOSED"].includes(shipment.status);
  const [dialog, setDialog] = useState<DialogState | null>(null);
  const [adding, setAdding] = useState(false);
  const [warnings, setWarnings] = useState<string[]>([]);
  const issueText = useIssueText();

  const refresh = () => client.invalidateQueries({ queryKey: ["shipment"] });
  const remove = useMutation({
    mutationFn: (id: string) => apiRequest("DELETE", `/shipment/legs/${id}`),
    onSuccess: refresh,
  });
  const close = () => {
    setDialog(null);
    void refresh();
  };
  const label = (leg: Leg, action: string) => `${t(action)} · ${leg.sequenceNo}`;

  return (
    <Box>
      <SectionHeader title={t("operations.sections.legs")}>
        {editable && (
          <Button variant="outlined" onClick={() => setAdding(true)}>
            {t("operations.action.addLeg")}
          </Button>
        )}
      </SectionHeader>
      {remove.isError && <ErrorState error={remove.error} />}
      {warnings.length > 0 && (
        <Alert severity="warning" sx={{ mb: 2 }} onClose={() => setWarnings([])}>
          {t("operations.notice.warnings")}
          {warnings.map((warning) => (
            <div key={warning}>{warningText(issueText, warning)}</div>
          ))}
        </Alert>
      )}
      <DataTable
        rows={shipment.legs}
        rowKey={(leg) => leg.id}
        columns={[
          { id: "sequence", header: "#", render: (leg) => leg.sequenceNo },
          {
            id: "route",
            header: t("operations.field.origin"),
            render: (leg) => `${leg.origin} → ${leg.destination}`,
          },
          {
            id: "transport",
            header: t("legTransport.modeColumn"),
            render: (leg) => t(`legTransport.modes.${leg.transportMode ?? "ROAD"}`),
          },
          {
            id: "start",
            header: t("operations.field.start"),
            render: (leg) => formatDateTime(leg.plannedStart),
          },
          {
            id: "end",
            header: t("operations.field.end"),
            render: (leg) => formatDateTime(leg.plannedEnd),
          },
          {
            id: "assignment",
            header: t("operations.field.assignment"),
            render: (leg) => <AssignmentCell leg={leg} />,
          },
          { id: "km", header: t("operations.field.km"), render: kmText },
          {
            id: "actions",
            header: t("common.actions"),
            align: "right",
            render: (leg) => (
              <Stack
                direction="row"
                spacing={1}
                useFlexGap
                sx={{ justifyContent: "flex-end", flexWrap: "wrap" }}
              >
                {editable && (
                  <Button
                    size="small"
                    aria-label={label(leg, "operations.action.assignFleet")}
                    onClick={() => setDialog({ kind: "fleet", leg })}
                  >
                    {t("operations.action.assignFleet")}
                  </Button>
                )}
                {editable && (
                  <Button
                    size="small"
                    aria-label={label(leg, "operations.action.assignCarrier")}
                    onClick={() => setDialog({ kind: "carrier", leg })}
                  >
                    {t("operations.action.assignCarrier")}
                  </Button>
                )}
                {swappable && leg.vehicleId && (
                  <Button
                    size="small"
                    aria-label={label(leg, "operations.action.swap")}
                    onClick={() => setDialog({ kind: "swap", leg })}
                  >
                    {t("operations.action.swap")}
                  </Button>
                )}
                {transportEditable && (
                  <Button
                    size="small"
                    aria-label={label(leg, "legTransport.action")}
                    onClick={() => setDialog({ kind: "transport", leg })}
                  >
                    {t("legTransport.action")}
                  </Button>
                )}
                {kmAllowed && leg.vehicleId && (
                  <Button
                    size="small"
                    aria-label={label(leg, "operations.action.odometer")}
                    onClick={() => setDialog({ kind: "odometer", leg })}
                  >
                    {t("operations.action.odometer")}
                  </Button>
                )}
                {editable && shipment.legs.length > 1 && (
                  <Button
                    size="small"
                    color="error"
                    aria-label={label(leg, "operations.action.removeLeg")}
                    onClick={() => remove.mutate(leg.id)}
                  >
                    {t("operations.action.removeLeg")}
                  </Button>
                )}
              </Stack>
            ),
          },
        ]}
      />
      {(dialog?.kind === "fleet" || dialog?.kind === "swap") && (
        <AssignFleetDialog
          leg={dialog.leg}
          swap={dialog.kind === "swap"}
          onClose={() => setDialog(null)}
          onAssigned={(result) => {
            setWarnings(result);
            close();
          }}
        />
      )}
      {dialog?.kind === "carrier" && (
        <AssignCarrierDialog leg={dialog.leg} onClose={() => setDialog(null)} onAssigned={close} />
      )}
      {dialog?.kind === "transport" && (
        <LegTransportDialog
          leg={dialog.leg}
          shipmentInternational={shipment.international}
          originCountry={shipment.originCountry}
          destinationCountry={shipment.destinationCountry}
          onClose={() => setDialog(null)}
          onSaved={close}
        />
      )}
      {dialog?.kind === "odometer" && (
        <OdometerDialog leg={dialog.leg} onClose={() => setDialog(null)} onSaved={close} />
      )}
      {adding && (
        <FormDialog
          title={t("operations.action.addLeg")}
          fields={[
            { name: "origin", label: t("operations.field.origin"), required: true },
            { name: "destination", label: t("operations.field.destination"), required: true },
            {
              name: "plannedStart",
              label: t("operations.field.start"),
              type: "datetime",
              required: true,
            },
            {
              name: "plannedEnd",
              label: t("operations.field.end"),
              type: "datetime",
              required: true,
            },
          ]}
          onClose={() => setAdding(false)}
          onSubmit={(values) =>
            apiRequest("POST", `/shipment/shipments/${shipment.id}/legs`, {
              origin: values.origin,
              destination: values.destination,
              plannedStart: toInstant(values.plannedStart),
              plannedEnd: toInstant(values.plannedEnd),
            })
          }
          onSaved={() => {
            setAdding(false);
            void refresh();
          }}
        />
      )}
    </Box>
  );
}
