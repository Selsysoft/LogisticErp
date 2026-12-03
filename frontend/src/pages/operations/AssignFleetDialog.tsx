import {
  Box,
  Button,
  Checkbox,
  Dialog,
  FormControlLabel,
  IconButton,
  TextField,
  Typography,
} from "@mui/material";
import CloseIcon from "@mui/icons-material/Close";
import { useMutation, useQuery } from "@tanstack/react-query";
import { FormEvent, ReactNode, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { ApiError, apiGet, apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { SearchOption, SearchSelectField } from "../../components/SearchSelectField";
import { orNull } from "../crm/common";
import { useCan } from "../finance/common";
import { AvailabilityRow } from "../fleet/types";
import {
  AssignmentSuggestion,
  AssignmentSuggestionPanel,
  AssignmentSuggestionRequest,
} from "./AssignmentSuggestionPanel";
import { formatDateTime, toInstant } from "./common";
import { Candidates, Leg, Shipment } from "./types";

export type IssueText = (issue: string, subject: "VEHICLE" | "DRIVER") => string;

/** Kaynağın durumunu seçim listesinde okunur metne çevirir. */
export function useIssueText(): IssueText {
  const { t } = useTranslation();
  return (issue: string, subject: "VEHICLE" | "DRIVER") => {
    const [code, value] = issue.split(":");
    if (["EXPIRED", "MISSING", "INTL_EXPIRED", "INTL_MISSING"].includes(code)) {
      return `${t(`fleet.issue.${code}`)}: ${t(`fleet.docType.${value}`, { defaultValue: value })}`;
    }
    if (code === "STATUS") {
      return t(`fleet.${subject === "VEHICLE" ? "vehicleStatus" : "driverStatus"}.${value}`);
    }
    return t(`fleet.issue.${code}`);
  };
}

/** Sunucu "Ad · KOD:DEĞER" döner (uyarı ve 422 DOCUMENTS_INVALID ayrıntısı); kodu okunur metne çevirir. */
export function warningText(issueText: IssueText, warning: string) {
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

/** Görsel dil (2026-12-02, MUI dışı): düz yüzey, ince kenar, üst etiket, dalgasız düğme. */
const C = {
  border: "#e2e8f0",
  band: "#f8fafc",
  muted: "#64748b",
  text: "#0f172a",
  radius: "8px",
} as const;

const SECTION_TITLE = {
  fontSize: 12,
  fontWeight: 700,
  letterSpacing: ".04em",
  textTransform: "uppercase",
  color: C.muted,
  mb: 1.5,
} as const;

const FLAT_BUTTON = {
  textTransform: "none",
  borderRadius: "6px",
  boxShadow: "none",
  px: 2,
} as const;

/** Üst etiketli alan: etiket kutunun üstünde, kutu ince kenarlı (yüzen etiket yok). */
const FLAT_INPUT = {
  "& .MuiOutlinedInput-root": { borderRadius: "6px", bgcolor: "#fff" },
  "& .MuiOutlinedInput-notchedOutline": { borderColor: "#cbd5e1" },
} as const;

function FieldLabel({
  htmlFor,
  required,
  children,
}: {
  htmlFor: string;
  required?: boolean;
  children: ReactNode;
}) {
  return (
    <Box
      component="label"
      htmlFor={htmlFor}
      sx={{ display: "block", fontSize: 13, fontWeight: 600, color: C.text, mb: 0.5 }}
    >
      {children}
      {required && (
        <Box component="span" aria-hidden sx={{ color: "error.main", ml: 0.25 }}>
          *
        </Box>
      )}
    </Box>
  );
}

const AVAILABILITY_ORDER = { AVAILABLE: 0, WARNING: 1, BLOCKED: 2 } as const;

/** Önce uygunlar, sonra uyarılılar, en son kullanılamazlar; grup içinde sunucu sırası korunur. */
function byAvailability(rows: AvailabilityRow[]) {
  return [...rows].sort(
    (a, b) => AVAILABILITY_ORDER[a.availability] - AVAILABILITY_ORDER[b.availability],
  );
}

/** Etap ve yükünden öneri isteği (güzergâh, tarih, toplam ağırlık, ADR). */
export function legSuggestionRequest(
  leg: Leg,
  shipment: Shipment,
): AssignmentSuggestionRequest | null {
  const from = leg.plannedStart?.slice(0, 10);
  const to = leg.plannedEnd?.slice(0, 10);
  if (!from || !to || from > to) return null;
  const weights = shipment.cargo.map((c) => c.weightKg).filter((w): w is number => w != null);
  return {
    from,
    to,
    origin: leg.origin || null,
    destination: leg.destination || null,
    weightKg: weights.length > 0 ? String(weights.reduce((sum, w) => sum + w, 0)) : null,
    dangerousGoods: shipment.cargo.some((c) => !!c.adrClass),
    countries: shipmentCountries(shipment),
  };
}

/** Seferin ülkeleri (DA-19); yurt dışı belge kuralı TR dışı olanlara uygulanır. */
export function shipmentCountries(shipment: Shipment): string[] {
  return [shipment.originCountry, shipment.destinationCountry].filter(
    (c): c is string => !!c && c !== "TR",
  );
}

/**
 * Aramalı kaynak seçimi: plaka/ad aranır, uygunluğa göre gruplu, eksikler renkli alt satırda.
 * Kullanılamayanlar (seferde, izinde, engelleyen belge) varsayılan gizlenir; anahtarla görünür.
 */
function ResourcePicker({
  id,
  label,
  required,
  rows,
  value,
  onChange,
  error,
}: {
  id: string;
  label: string;
  required?: boolean;
  rows: AvailabilityRow[];
  value: string;
  onChange: (value: string) => void;
  error?: string;
}) {
  const { t } = useTranslation();
  const issueText = useIssueText();
  const options: SearchOption[] = byAvailability(rows).map((row) => ({
    value: row.subjectId,
    label: row.name,
    hint:
      row.issues.length > 0
        ? row.issues.map((issue) => issueText(issue, row.subjectType)).join(", ")
        : undefined,
    group: t(`fleet.availability.${row.availability}`),
    tone:
      row.availability === "BLOCKED"
        ? "error"
        : row.availability === "WARNING" || row.issues.length > 0
          ? "warning"
          : undefined,
    unavailable: row.availability === "BLOCKED",
  }));
  return (
    <SearchSelectField
      id={id}
      label={label}
      required={required}
      options={options}
      value={value}
      onChange={onChange}
      error={!!error}
      helperText={error}
      placeholder={t("operations.assignDialog.searchHint")}
    />
  );
}

function PlainField({
  id,
  label,
  required,
  type = "text",
  value,
  onChange,
  helperText,
  error,
}: {
  id: string;
  label: string;
  required?: boolean;
  type?: string;
  value: string;
  onChange: (value: string) => void;
  helperText?: string;
  error?: string;
}) {
  return (
    <Box>
      <FieldLabel htmlFor={id} required={required}>
        {label}
      </FieldLabel>
      <TextField
        id={id}
        size="small"
        fullWidth
        type={type}
        value={value}
        onChange={(event) => onChange(event.target.value)}
        error={!!error}
        helperText={error ?? helperText}
        sx={FLAT_INPUT}
      />
    </Box>
  );
}

/**
 * Etaba öz filo atama / araç değişimi penceresi (2026-12-02 yeniden tasarım): üstte etap özeti bandı,
 * solda önerilen takımlar (tıklayınca seçimi doldurur), sağda aramalı araç/dorse/sürücü, altta seçim
 * özeti. Kabuk hemen açılır; adaylar gelene kadar "Kaydet" çizilmez.
 */
export function AssignFleetDialog({
  leg,
  shipment,
  swap,
  onClose,
  onAssigned,
}: {
  leg: Leg;
  shipment: Shipment;
  /** Yüklenen/yoldaki seferde araç değişimi (`POST /legs/{id}/swap`, neden zorunlu). */
  swap: boolean;
  onClose: () => void;
  onAssigned: (warnings: string[]) => void;
}) {
  const { t } = useTranslation();
  const issueText = useIssueText();
  const uid = useId();
  const titleId = `${uid}-baslik`;
  const canSeeFleet = useCan("FLEET_VIEW");
  const candidates = useQuery({
    queryKey: ["shipment", "candidates", leg.id],
    queryFn: () => apiGet<Candidates>(`/shipment/legs/${leg.id}/candidates`),
  });
  const [vehicleId, setVehicleId] = useState(leg.vehicleId ?? "");
  const [trailerId, setTrailerId] = useState(leg.trailerId ?? "");
  const [driverId, setDriverId] = useState(leg.driverId ?? "");
  const [useDefaults, setUseDefaults] = useState(true);
  const [location, setLocation] = useState("");
  const [plannedEnd, setPlannedEnd] = useState("");
  const [reason, setReason] = useState("");
  const [submitted, setSubmitted] = useState(false);

  const save = useMutation({
    mutationFn: async () => {
      const body = {
        vehicleId,
        trailerId: orNull(trailerId),
        driverId: orNull(driverId),
        useFleetDefaults: useDefaults,
        ...(swap
          ? {
              location: orNull(location.trim()),
              reason: reason.trim(),
              plannedEnd: plannedEnd ? toInstant(plannedEnd) : null,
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
      return result.warnings ?? [];
    },
    onSuccess: (warnings) => onAssigned(warnings),
  });

  const required = t("common.required");
  const errors = {
    vehicle: submitted && !vehicleId ? required : undefined,
    reason: submitted && swap && !reason.trim() ? required : undefined,
  };
  const submit = (event: FormEvent) => {
    event.preventDefault();
    setSubmitted(true);
    if (!vehicleId || (swap && !reason.trim())) return;
    save.mutate();
  };

  const data = candidates.data;
  const nameOf = (rows: AvailabilityRow[] | undefined, id: string) =>
    rows?.find((row) => row.subjectId === id)?.name;
  const team = [
    nameOf(data?.vehicles, vehicleId),
    nameOf(data?.trailers, trailerId),
    nameOf(data?.drivers, driverId),
  ].filter(Boolean);
  const totalKg = shipment.cargo.reduce((sum, c) => sum + (c.weightKg ?? 0), 0);
  const adr = shipment.cargo.some((c) => !!c.adrClass);
  const request = legSuggestionRequest(leg, shipment);
  const applySuggestion = (item: AssignmentSuggestion) => {
    if (!item.vehicle) return;
    setVehicleId(item.vehicle.id);
    setTrailerId(item.trailer?.id ?? "");
    setDriverId(item.driver?.id ?? "");
  };

  return (
    <Dialog
      open
      fullWidth
      maxWidth={canSeeFleet ? "lg" : "sm"}
      onClose={onClose}
      aria-labelledby={titleId}
      slotProps={{
        paper: {
          sx: {
            borderRadius: C.radius,
            boxShadow: "0 10px 30px rgba(15,23,42,.18)",
            overflow: "hidden",
          },
        },
        backdrop: { sx: { bgcolor: "rgba(15,23,42,.45)" } },
      }}
    >
      <Box component="form" noValidate onSubmit={submit}>
        {/* Başlık bandı: başlık + etap özeti */}
        <Box
          sx={{
            display: "flex",
            alignItems: "flex-start",
            gap: 2,
            px: 3,
            py: 2,
            bgcolor: C.band,
            borderBottom: `1px solid ${C.border}`,
          }}
        >
          <Box sx={{ flex: 1, minWidth: 0 }}>
            <Typography
              id={titleId}
              component="h2"
              sx={{ fontSize: 18, fontWeight: 700, color: C.text }}
            >
              {t(swap ? "operations.action.swap" : "operations.action.assignFleet")}
            </Typography>
            <Box
              sx={{
                display: "flex",
                flexWrap: "wrap",
                gap: 1,
                mt: 0.5,
                fontSize: 13,
                color: C.muted,
                alignItems: "center",
              }}
            >
              <span>{t("operations.assignDialog.leg", { no: leg.sequenceNo })}</span>
              <span aria-hidden>·</span>
              <Box component="span" sx={{ color: C.text, fontWeight: 600 }}>
                {leg.origin} → {leg.destination}
              </Box>
              {leg.plannedStart && (
                <>
                  <span aria-hidden>·</span>
                  <span>
                    {formatDateTime(leg.plannedStart)}
                    {leg.plannedEnd ? ` – ${formatDateTime(leg.plannedEnd)}` : ""}
                  </span>
                </>
              )}
              {totalKg > 0 && (
                <>
                  <span aria-hidden>·</span>
                  <span>
                    {t("operations.assignDialog.weight", {
                      kg: totalKg.toLocaleString("tr-TR"),
                    })}
                  </span>
                </>
              )}
              {adr && (
                <Box
                  component="span"
                  sx={{
                    px: 0.75,
                    borderRadius: "4px",
                    bgcolor: "#fef3c7",
                    color: "#92400e",
                    fontWeight: 700,
                    fontSize: 11,
                  }}
                >
                  {t("operations.assignDialog.adr")}
                </Box>
              )}
            </Box>
          </Box>
          <IconButton
            size="small"
            disableRipple
            aria-label={t("common.cancel")}
            onClick={onClose}
            sx={{ color: C.muted }}
          >
            <CloseIcon fontSize="small" />
          </IconButton>
        </Box>

        <Box sx={{ px: 3, py: 2.5 }}>
          {save.isError && (
            <Box sx={{ mb: 2 }}>
              <ErrorState error={save.error} />
            </Box>
          )}
          {candidates.error ? (
            <Box>
              <ErrorState error={candidates.error} />
              <Button
                size="small"
                disableRipple
                sx={{ ...FLAT_BUTTON, mt: 1 }}
                onClick={() => void candidates.refetch()}
              >
                {t("operations.assignDialog.retry")}
              </Button>
            </Box>
          ) : !data ? (
            <Typography role="status" sx={{ color: C.muted, fontSize: 14, py: 4 }}>
              {t("operations.assignDialog.loading")}
            </Typography>
          ) : (
            <Box
              sx={{
                display: "grid",
                gap: 3,
                gridTemplateColumns: canSeeFleet ? { xs: "1fr", md: "7fr 5fr" } : "1fr",
              }}
            >
              {canSeeFleet && (
                <Box sx={{ order: { xs: 2, md: 1 }, minWidth: 0 }}>
                  <AssignmentSuggestionPanel
                    embedded
                    request={request}
                    hint={t("operations.assignDialog.noDates")}
                    chosenVehicleId={vehicleId || null}
                    onAssign={applySuggestion}
                  />
                </Box>
              )}
              <Box
                component="section"
                aria-label={t("operations.assignDialog.selection")}
                sx={{
                  order: { xs: 1, md: 2 },
                  minWidth: 0,
                  ...(canSeeFleet
                    ? {
                        border: `1px solid ${C.border}`,
                        borderRadius: C.radius,
                        p: 2,
                        alignSelf: "start",
                      }
                    : {}),
                }}
              >
                {canSeeFleet && (
                  <Typography component="h3" sx={SECTION_TITLE}>
                    {t("operations.assignDialog.selection")}
                  </Typography>
                )}
                <Box sx={{ display: "flex", flexDirection: "column", gap: 2 }}>
                  <ResourcePicker
                    id={`${uid}-arac`}
                    label={t("operations.field.vehicle")}
                    required
                    rows={data.vehicles}
                    value={vehicleId}
                    onChange={setVehicleId}
                    error={errors.vehicle}
                  />
                  <ResourcePicker
                    id={`${uid}-dorse`}
                    label={t("operations.field.trailer")}
                    rows={data.trailers}
                    value={trailerId}
                    onChange={setTrailerId}
                  />
                  <ResourcePicker
                    id={`${uid}-surucu`}
                    label={t("operations.field.driver")}
                    rows={data.drivers}
                    value={driverId}
                    onChange={setDriverId}
                  />
                  <FormControlLabel
                    sx={{ "& .MuiFormControlLabel-label": { fontSize: 13, color: C.muted } }}
                    label={t("operations.field.useFleetDefaults")}
                    control={
                      <Checkbox
                        size="small"
                        disableRipple
                        checked={useDefaults}
                        onChange={(event) => setUseDefaults(event.target.checked)}
                      />
                    }
                  />
                  {swap && (
                    <>
                      <PlainField
                        id={`${uid}-yer`}
                        label={t("operations.field.swapLocation")}
                        value={location}
                        onChange={setLocation}
                      />
                      <PlainField
                        id={`${uid}-varis`}
                        label={t("operations.field.swapPlannedEnd")}
                        type="datetime-local"
                        value={plannedEnd}
                        onChange={setPlannedEnd}
                        helperText={t("operations.notice.swapPlannedEnd")}
                      />
                      <PlainField
                        id={`${uid}-neden`}
                        label={t("operations.field.reason")}
                        required
                        value={reason}
                        onChange={setReason}
                        helperText={t("operations.notice.swapExplain")}
                        error={errors.reason}
                      />
                    </>
                  )}
                </Box>
              </Box>
            </Box>
          )}
        </Box>

        {/* Alt bant: seçim özeti + işlemler */}
        <Box
          sx={{
            display: "flex",
            alignItems: "center",
            gap: 1.5,
            px: 3,
            py: 1.5,
            bgcolor: C.band,
            borderTop: `1px solid ${C.border}`,
          }}
        >
          <Typography
            aria-live="polite"
            sx={{ flex: 1, minWidth: 0, fontSize: 13, color: team.length ? C.text : C.muted }}
          >
            {team.length
              ? t("operations.assignDialog.summary", { team: team.join(" · ") })
              : t("operations.assignDialog.summaryEmpty")}
          </Typography>
          <Button disableRipple onClick={onClose} sx={{ ...FLAT_BUTTON, color: C.muted }}>
            {t("common.cancel")}
          </Button>
          {data && (
            <Button
              type="submit"
              variant="contained"
              disableRipple
              disableElevation
              disabled={save.isPending}
              sx={FLAT_BUTTON}
            >
              {t("common.save")}
            </Button>
          )}
        </Box>
      </Box>
    </Dialog>
  );
}
