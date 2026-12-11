import ExpandMoreIcon from "@mui/icons-material/ExpandMore";
import {
  Accordion,
  AccordionDetails,
  AccordionSummary,
  Alert,
  Autocomplete,
  Button,
  Checkbox,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControlLabel,
  MenuItem,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FormEvent, ReactNode, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { useNavigate } from "react-router-dom";
import { ApiError, apiGet, apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { SearchSelectField } from "../../components/SearchSelectField";
import { useAvailability, useAvailabilityOptions } from "../fleet/availabilityOptions";
import { useDriverOptions, useTrailerOptions } from "../fleet/vehicleApi";
import { orNull } from "../crm/common";
import { companyOfBranch, fundsOfCompany } from "../finance/branchOptions";
import { DialogQueryFallback, useBranchOptions, useCan, useCurrencies } from "../finance/common";
import { Page } from "../finance/types";
import { RiskLimitNotice } from "../finance/RiskLimitNotice";
import { hasRiskNotice, useRiskSummary, type RiskLimitSummary } from "../finance/riskLimitApi";
import { Vehicle } from "../fleet/types";
import { localDateTime, toInstant, useShipmentOptions } from "./common";
import {
  AssignmentSuggestion,
  AssignmentSuggestionPanel,
  AssignmentSuggestionRequest,
} from "./AssignmentSuggestionPanel";
import {
  buildStopRequests,
  StopRow,
  StopRowsEditor,
  waitingIncomplete,
  WaitingFields,
} from "./NewShipmentStops";
import { DrawerTab } from "./shipmentDrawerParams";
import { Shipment } from "./types";

/**
 * P5-F2b (T3): formun alan grubu — başlıklı (`h3`) ve adlı `group`; gruplar arasında ayırıcı çizgi.
 * Diyalog içinde kutu (`Paper`) yerine hafif bölüm; ortak bileşen açılmadı (05 §5).
 */
function FieldGroup({
  title,
  first = false,
  children,
}: {
  title: string;
  /** İlk grubun üstünde ayırıcı çizgi yok. */
  first?: boolean;
  children: ReactNode;
}) {
  const id = useId();
  return (
    <Stack
      role="group"
      aria-labelledby={id}
      spacing={2}
      sx={first ? undefined : { borderTop: 1, borderColor: "divider", pt: 2 }}
    >
      <Typography id={id} component="h3" variant="subtitle1" sx={{ m: 0 }}>
        {title}
      </Typography>
      {children}
    </Stack>
  );
}

const REQUIRED = [
  "accountId",
  "branchId",
  "origin",
  "destination",
  "plannedPickup",
  "plannedDelivery",
];
const AMOUNTS = [
  "weightKg",
  "quantity",
  "distanceKm",
  "manualNet",
  "waitingHours",
  "waitingRate",
  "tollAmount",
];
const INTEGERS = ["extraStops", "pallets"];
const AMOUNT = /^\d+([.,]\d+)?$/;

/** Gelişmiş (katlanan) alanlar; sırası formdaki sıradır. */
const ADVANCED = [
  "shipperName",
  "shipperAddress",
  "consigneeName",
  "consigneeAddress",
  "quantity",
  "packaging",
  "adrClass",
  "unNumber",
  "vehicleType",
  "distanceKm",
  "tariffId",
  "extraStops",
  "pallets",
  "tollAmount",
  "notes",
];
/** Sıfırdan büyük olması gereken tutarlar (boş bırakılabilir). */
const POSITIVE = ["weightKg", "manualNet", "quantity"];

/**
 * Türkçe tutar okuma: "1.234,56", "1234,56", "1234.56"; virgülsüz "24.000" / "1.250.000" binlik
 * sayılır. Boşsa null, geçersizse NaN.
 */
export function parseAmount(value: string): number | null {
  const text = value.trim().replace(/\s/g, "");
  if (text === "") return null;
  const normalized = text.includes(",")
    ? text.replace(/\./g, "").replace(",", ".")
    : /^\d{1,3}(\.\d{3})+$/.test(text)
      ? text.replace(/\./g, "")
      : text;
  return /^\d+(\.\d+)?$/.test(normalized) ? Number(normalized) : Number.NaN;
}

/** Tutar metni sunucu biçimine ("12500.5"); boşsa "", geçersizse girilen metin. */
export function amountText(value: string | undefined) {
  const parsed = parseAmount(value ?? "");
  if (parsed === null) return "";
  return Number.isNaN(parsed) ? (value ?? "").trim() : String(parsed);
}
const SELECTS = ["quoteLineId", "currency", "tariffId", "taxRateId"];

interface VehicleOption {
  id: string;
  plate: string;
}

interface CurrentAssignment {
  driverId: string | null;
  driverName: string | null;
  trailerId: string | null;
  trailerPlate: string | null;
}

/** Öneri panelinden seçilen takım: dorse ve sürücü atamada açıkça gönderilir. */
interface PickedTeam {
  trailer: { id: string; plate: string } | null;
  driver: { id: string; fullName: string } | null;
}

/** Plaka araması sunucuda (D-14: 200 kayıt sınırı yok); dorseler çekici seçiminde listelenmez. */
function useVehicleSearch(query: string, enabled: boolean) {
  return useQuery({
    queryKey: ["fleet", "vehicles", "new-shipment", query],
    queryFn: () =>
      apiGet<Page<Vehicle>>(
        `/fleet/vehicles?page=0&size=20&sort=plate&status=ACTIVE&search=${encodeURIComponent(query)}`,
      ),
    select: (page): VehicleOption[] =>
      page.content.filter((v) => v.kind !== "TRAILER").map((v) => ({ id: v.id, plate: v.plate })),
    enabled,
  });
}

/**
 * Öneri isteği gövdesi: çıkış, varış, geçerli tarih aralığı ve yük ağırlığı doluysa; aksi hâlde null
 * (istek atılmaz). Tarih, alınış/teslim zamanının gün kısmıdır.
 */
export function suggestionBody(
  values: Record<string, string>,
  adr: boolean,
): AssignmentSuggestionRequest | null {
  const origin = values.origin?.trim();
  const destination = values.destination?.trim();
  const from = values.plannedPickup?.slice(0, 10);
  const to = values.plannedDelivery?.slice(0, 10);
  const weight = amountText(values.weightKg);
  if (!origin || !destination || !from || !to || from > to || !AMOUNT.test(weight)) {
    return null;
  }
  return { from, to, origin, destination, weightKg: weight, dangerousGoods: adr };
}

export type FieldError = "required" | "amount" | "incomplete" | "positive" | "dateOrder";

export function validate(values: Record<string, string>) {
  const errors: Record<string, FieldError> = {};
  for (const name of REQUIRED) {
    if (!values[name]?.trim()) {
      errors[name] = "required";
    }
  }
  for (const name of [...AMOUNTS, ...INTEGERS]) {
    const value = values[name]?.trim();
    if (!value) continue;
    if (INTEGERS.includes(name)) {
      if (!/^\d+$/.test(value)) errors[name] = "amount";
      continue;
    }
    const parsed = parseAmount(value);
    if (parsed === null || Number.isNaN(parsed)) {
      errors[name] = "amount";
    } else if (POSITIVE.includes(name) && parsed <= 0) {
      errors[name] = "positive";
    }
  }
  if (
    !errors.plannedPickup &&
    !errors.plannedDelivery &&
    values.plannedPickup &&
    values.plannedDelivery &&
    values.plannedDelivery <= values.plannedPickup
  ) {
    errors.plannedDelivery = "dateOrder";
  }
  return errors;
}

/**
 * Sade yeni sefer formu (DA-1 1.15): zorunlu az alan önde, gelişmiş alanlar katlanır. Araç seçilirse
 * sefer açıldıktan sonra ilk etaba atanır; sürücü ve dorse aracın geçerli eşlemesinden gelir (DA-2 2.1).
 */
/** DA-20b P5: turdan sefer — çekici, dorse, şoför, iş yeri ve tarih turdan gelir; sefer tura bağlanır. */
export interface ShipmentTourPreset {
  id: string;
  branchId: string;
  tractorId: string;
  tractorPlate: string | null;
  trailerId: string | null;
  trailerPlate: string | null;
  driverId: string | null;
  driverName: string | null;
  startDate: string;
}

export function NewShipmentDialog({
  onClose,
  onCreated,
  tour,
}: {
  onClose: () => void;
  tour?: ShipmentTourPreset;
  /**
   * Varsayılan: sefer listesinde çekmece açılır (`?sefer=<id>`). Atama yapılamadıysa önerilen sekme
   * "etaplar".
   */
  onCreated?: (id: string, tab: DrawerTab) => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const navigate = useNavigate();
  const options = useShipmentOptions();
  const { branches, optionsFor } = useBranchOptions();
  const currencies = useCurrencies();
  const canSeeFleet = useCan("FLEET_VIEW");
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const canSeeMoney = useCan("FINANCIAL_VIEW");
  const [values, setValues] = useState<Record<string, string>>((): Record<string, string> =>
    tour
      ? {
          branchId: tour.branchId,
          plannedPickup: `${tour.startDate}T08:00`,
          plannedDelivery: `${tour.startDate}T18:00`,
          currency: "TRY",
        }
      : { plannedPickup: localDateTime(1), plannedDelivery: localDateTime(2), currency: "TRY" },
  );
  const [adr, setAdr] = useState(false);
  const [advanced, setAdvanced] = useState(false);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [vehicle, setVehicle] = useState<VehicleOption | null>(
    tour ? { id: tour.tractorId, plate: tour.tractorPlate ?? "" } : null,
  );
  const [plateQuery, setPlateQuery] = useState("");
  const [team, setTeam] = useState<PickedTeam | null>(
    tour
      ? {
          trailer: tour.trailerId ? { id: tour.trailerId, plate: tour.trailerPlate ?? "" } : null,
          driver: tour.driverId ? { id: tour.driverId, fullName: tour.driverName ?? "" } : null,
        }
      : null,
  );
  const [stopRows, setStopRows] = useState<StopRow[]>([]);
  const [waitingRate, setWaitingRate] = useState("");
  const [stopProblem, setStopProblem] = useState<{ error: string; index: number } | null>(null);
  // K7: kayıt sonrası risk uyarısı varsa kullanıcı görüp "Tamam" der, sonra çekmece açılır.
  const [riskAfter, setRiskAfter] = useState<{
    id: string;
    tab: DrawerTab;
    warning: RiskLimitSummary;
  } | null>(null);
  const vehicles = useVehicleSearch(plateQuery, canSeeFleet);
  const riskCompanyId = companyOfBranch(branches.data, values.branchId ?? "");
  const risk = useRiskSummary(
    values.accountId,
    riskCompanyId,
    orNull(amountText(values.manualNet)),
    values.currency,
  );
  const defaults = useQuery({
    queryKey: ["fleet", "current-assignment", vehicle?.id, values.plannedPickup?.slice(0, 10)],
    queryFn: () =>
      apiGet<CurrentAssignment>(
        `/fleet/vehicles/${vehicle?.id}/current-assignment?date=${values.plannedPickup.slice(0, 10)}`,
      ),
    enabled: !!vehicle && !!values.plannedPickup,
  });
  // Dorse/sürücü değişimi (2026-12-03): sefer tarihlerinde uygun olmayanlar varsayılan gizli.
  const fromDay = values.plannedPickup?.slice(0, 10);
  const toDay = values.plannedDelivery?.slice(0, 10);
  const trailers = useTrailerOptions(canSeeFleet && !!vehicle);
  const drivers = useDriverOptions(canSeeFleet && !!vehicle);
  const vehicleAvailability = useAvailability("VEHICLE", fromDay, toDay, canSeeFleet && !!vehicle);
  const driverAvailability = useAvailability("DRIVER", fromDay, toDay, canSeeFleet && !!vehicle);
  const trailerOptions = useAvailabilityOptions(
    (trailers.data ?? []).map((v) => ({ value: v.id, label: v.plate })),
    vehicleAvailability.data,
  );
  const driverOptions = useAvailabilityOptions(
    (drivers.data ?? []).map((d) => ({ value: d.id, label: d.fullName })),
    driverAvailability.data,
  );
  const field = (name: string) =>
    name === "branchId"
      ? t("finance.field.branch")
      : name === "currency"
        ? t("finance.field.currency")
        : t(
            `operations.field.${name === "accountId" ? "customer" : name === "quoteLineId" ? "quoteLine" : name === "tariffId" ? "tariff" : name === "taxRateId" ? "taxRate" : name === "notes" ? "note" : name}`,
          );

  const openCreated = (id: string, tab: DrawerTab) => {
    if (onCreated) {
      onCreated(id, tab);
    } else {
      navigate(`/operations/shipments?sefer=${id}&sekme=${tab}`);
    }
  };

  const create = useMutation({
    // P9-B5: başka iş yerindeki mükerrer sefer uyarısı onaylanınca istek confirmDuplicate ile yinelenir.
    mutationFn: async (confirmDuplicate: boolean) => {
      const amount = (name: string) => orNull(amountText(values[name]));
      const text = (name: string) => orNull(values[name]?.trim());
      const built = buildStopRequests(stopRows, canSeeMoney, values.currency ?? "TRY");
      const stops = "requests" in built ? built.requests : [];
      const rate = canSeeMoney ? orNull(amountText(waitingRate)) : null;
      const created = await apiRequest<Shipment>("POST", "/shipment/shipments", {
        accountId: values.accountId,
        branchId: values.branchId,
        shipperName: text("shipperName"),
        shipperAddress: text("shipperAddress"),
        consigneeName: text("consigneeName"),
        consigneeAddress: text("consigneeAddress"),
        origin: values.origin.trim(),
        destination: values.destination.trim(),
        plannedPickup: toInstant(values.plannedPickup),
        plannedDelivery: toInstant(values.plannedDelivery),
        vehicleType: text("vehicleType"),
        distanceKm: amount("distanceKm"),
        // Saat ücreti girildiyse bekleme ayrı alacak kalemidir; fiyata (tarife saat ücreti) ayrıca
        // gönderilmez, yoksa aynı bekleme iki kez alacağa girer.
        waitingHours: rate !== null ? null : amount("waitingHours"),
        extraStops: text("extraStops"),
        pallets: text("pallets"),
        tollAmount: amount("tollAmount"),
        adr,
        quoteLineId: text("quoteLineId"),
        tariffId: text("tariffId"),
        taxRateId: text("taxRateId"),
        // Teklif seçiliyse fiyat tekliften gelir; elle tutar gönderilmez (öncelik sunucuda da aynı).
        manualNet: values.quoteLineId ? null : amount("manualNet"),
        currency: values.currency,
        notes: text("notes"),
        stops,
        cargo: values.cargoDescription?.trim()
          ? [
              {
                description: values.cargoDescription.trim(),
                weightKg: amount("weightKg"),
                quantity: amount("quantity"),
                packaging: text("packaging"),
                adrClass: text("adrClass"),
                unNumber: text("unNumber"),
              },
            ]
          : [],
        confirmDuplicate,
      });
      const leg = created.legs[0];
      let assignFailed = false;
      let waitingFailed = false;
      if (rate !== null && amount("waitingHours") !== null) {
        // Saat ücreti sefer açıldıktan sonra yazılır; olmazsa sefer yine açıktır (Duraklar sekmesi).
        try {
          await apiRequest("PUT", `/shipment/shipments/${created.id}/waiting`, {
            hours: Number(amount("waitingHours")),
            hourlyRate: Number(rate),
          });
        } catch {
          waitingFailed = true;
        }
      }
      if (vehicle && leg) {
        // Atama başarısızsa sefer yine açıktır; kullanıcı çekmecenin Etaplar sekmesinde düzeltir.
        try {
          await apiRequest("POST", `/shipment/legs/${leg.id}/assign`, {
            vehicleId: vehicle.id,
            driverId: team?.driver?.id,
            trailerId: team?.trailer?.id,
            useFleetDefaults: true,
          });
        } catch {
          assignFailed = true;
        }
      }
      if (tour) {
        // Sefer tura bağlanır (Sefer Hesabı girdileri, sabit pay ve hak ediş dağıtımı). Bağlantı
        // düşse bile sefer oluştuğu için ikinci kez açılmaz.
        try {
          await apiRequest("POST", `/fleet/tours/${tour.id}/shipments`, {
            shipmentIds: [created.id],
          });
        } catch {
          // Kullanıcı tur detayında adayla ekleyebilir; yinelenen sefer açılmaz.
        }
      }
      const riskWarning =
        (created as { riskWarning?: RiskLimitSummary | null }).riskWarning ?? null;
      return { id: created.id, assignFailed, waitingFailed, riskWarning };
    },
    onSuccess: ({ id, assignFailed, waitingFailed, riskWarning }) => {
      void client.invalidateQueries({ queryKey: ["shipment"] });
      const tab: DrawerTab = assignFailed ? "etaplar" : waitingFailed ? "duraklar" : "genel";
      if (riskWarning && hasRiskNotice(riskWarning)) {
        setRiskAfter({ id, tab, warning: riskWarning });
        return;
      }
      openCreated(id, tab);
    },
  });

  const setupError = options.error ?? branches.error ?? currencies.error;
  if (!options.data || !branches.data || !currencies.data) {
    return (
      <DialogQueryFallback
        title={t("operations.action.newShipment")}
        isPending={!setupError && (options.isPending || branches.isPending || currencies.isPending)}
        error={setupError}
        onClose={onClose}
      />
    );
  }
  const set = (name: string) => (event: { target: { value: string } }) => {
    setValues((current) => ({ ...current, [name]: event.target.value }));
    if (errors[name]) {
      setErrors((current) => ({ ...current, [name]: "" }));
    }
  };
  const toOptions = (items: { id: string; label: string }[]) =>
    items.map((item) => ({ value: item.id, label: item.label }));
  const selectOptions = (name: string) => {
    switch (name) {
      case "accountId":
        return toOptions(options.data.customers);
      case "branchId":
        return optionsFor();
      case "quoteLineId":
        // Teklif satırı seçili iş yerinin şirketinin olmalı (başka şirketin teklifi 422 COMPANY_MISMATCH).
        return toOptions(
          fundsOfCompany(
            options.data.acceptedQuoteLines,
            companyOfBranch(branches.data, values.branchId ?? ""),
          ),
        );
      case "currency":
        return currencies.data.map((c) => ({ value: c.code, label: c.code }));
      case "tariffId":
        return toOptions(options.data.tariffs);
      case "taxRateId":
        return toOptions(options.data.taxRates);
      default:
        return [];
    }
  };
  const input = (name: string, kind: "text" | "select" | "datetime" = "text", helper?: string) => {
    const error = errors[name];
    const required = REQUIRED.includes(name) || name === "currency";
    return (
      <TextField
        key={name}
        id={`new-shipment-${name}`}
        size="small"
        label={field(name)}
        required={required}
        select={kind === "select"}
        type={kind === "datetime" ? "datetime-local" : "text"}
        value={values[name] ?? ""}
        onChange={set(name)}
        error={!!error}
        helperText={
          error === "required"
            ? t("common.required")
            : error === "amount"
              ? t("operations.newShipment.amountInvalid")
              : error === "positive"
                ? t("operations.newShipment.amountPositive")
                : error === "dateOrder"
                  ? t("operations.newShipment.dateOrder")
                  : helper
        }
        disabled={name === "manualNet" && !!values.quoteLineId}
        slotProps={{
          inputLabel: kind === "datetime" ? { shrink: true } : undefined,
          htmlInput:
            AMOUNTS.includes(name) || INTEGERS.includes(name)
              ? { inputMode: "decimal" }
              : undefined,
        }}
      >
        {kind === "select" &&
          [...(required ? [] : [{ value: "", label: "—" }]), ...selectOptions(name)].map(
            (option) => (
              <MenuItem key={option.value} value={option.value}>
                {option.label}
              </MenuItem>
            ),
          )}
      </TextField>
    );
  };
  const submit = (event: FormEvent) => {
    event.preventDefault();
    const found = validate({ ...values, waitingRate });
    const builtStops = buildStopRequests(stopRows, canSeeMoney, values.currency ?? "TRY");
    setStopProblem("error" in builtStops ? builtStops : null);
    if (canSeeMoney && waitingIncomplete(values.waitingHours ?? "", waitingRate)) {
      found.waitingHours = "incomplete";
    }
    setErrors(found);
    const first = Object.keys(found)[0];
    if (first) {
      if (ADVANCED.includes(first)) {
        setAdvanced(true);
      }
      // Kapalı bölümdeki alan da görünür olsun ve açıldıktan sonra odaklansın (ör. fiyat, teslim tarihi).
      window.setTimeout(() => {
        const el = document.getElementById(`new-shipment-${first}`);
        el?.scrollIntoView?.({ block: "center", behavior: "smooth" });
        el?.focus();
      }, 0);
      return;
    }
    if ("error" in builtStops) {
      document.getElementById(`new-shipment-stop-${builtStops.index + 1}-name`)?.focus();
      return;
    }
    create.mutate(false);
  };
  const duplicate =
    create.error instanceof ApiError && create.error.body.code === "DUPLICATE_TRIP_OTHER_BRANCH"
      ? (create.error.body.details ?? []).map((detail) => detail.replace(/^branch=/, "")).join(", ")
      : null;
  const showSuggestions = canSeeFleet && canDispatch;
  const suggestionRequest = suggestionBody(values, adr);
  const assignSuggestion = (item: AssignmentSuggestion) => {
    if (!item.vehicle) return;
    setVehicle({ id: item.vehicle.id, plate: item.vehicle.plate });
    setTeam({ trailer: item.trailer, driver: item.driver });
  };
  // Seçili takım: öneriden/elle seçilen, yoksa aracın geçerli eşlemesi. Dorse ve sürücü değiştirilebilir.
  const effectiveTrailer =
    team?.trailer ??
    (!team && defaults.data?.trailerId
      ? { id: defaults.data.trailerId, plate: defaults.data.trailerPlate ?? "" }
      : null);
  const effectiveDriver =
    team?.driver ??
    (!team && defaults.data?.driverId
      ? { id: defaults.data.driverId, fullName: defaults.data.driverName ?? "" }
      : null);
  // Seçili kayıt listede yoksa (liste yüklenmedi ya da kapsam dışı) yine görünsün.
  const withSelected = (
    list: typeof trailerOptions,
    selected: { id: string; label: string } | null,
  ) =>
    selected && !list.some((o) => o.value === selected.id)
      ? [{ value: selected.id, label: selected.label }, ...list]
      : list;
  const trailerChoices = withSelected(
    trailerOptions,
    effectiveTrailer && { id: effectiveTrailer.id, label: effectiveTrailer.plate },
  );
  const driverChoices = withSelected(
    driverOptions,
    effectiveDriver && { id: effectiveDriver.id, label: effectiveDriver.fullName },
  );
  const pickTrailer = (id: string) => {
    const plate = trailerChoices.find((o) => o.value === id)?.label ?? "";
    setTeam({ trailer: id ? { id, plate } : null, driver: effectiveDriver });
  };
  const pickDriver = (id: string) => {
    const fullName = driverChoices.find((o) => o.value === id)?.label ?? "";
    setTeam({ trailer: effectiveTrailer, driver: id ? { id, fullName } : null });
  };
  const priceSource = values.quoteLineId
    ? t("operations.newShipment.priceFromQuote")
    : values.manualNet?.trim()
      ? t("operations.newShipment.priceManual")
      : t("operations.newShipment.priceFromTariff");

  return (
    <Dialog
      open
      fullWidth
      maxWidth={showSuggestions ? "md" : "sm"}
      onClose={create.isPending ? undefined : onClose}
      aria-labelledby="new-shipment-title"
    >
      <form noValidate onSubmit={submit}>
        <DialogTitle id="new-shipment-title">{t("operations.action.newShipment")}</DialogTitle>
        <DialogContent>
          <Stack direction={{ xs: "column", md: "row" }} spacing={2} sx={{ pt: 1 }}>
            <Stack spacing={2} sx={{ flex: 1, minWidth: 0 }}>
              {riskAfter && (
                <Stack spacing={1}>
                  <Alert severity="success" role="status">
                    {t("finance.riskLimit.saved")}
                  </Alert>
                  <RiskLimitNotice summary={riskAfter.warning} />
                </Stack>
              )}
              {create.isError && duplicate === null && <ErrorState error={create.error} />}
              {duplicate !== null && (
                <Alert
                  severity="warning"
                  role="alert"
                  action={
                    <Button
                      type="button"
                      color="inherit"
                      size="small"
                      disabled={create.isPending}
                      onClick={() => create.mutate(true)}
                    >
                      {t("operations.newShipment.duplicateConfirm")}
                    </Button>
                  }
                >
                  {t("operations.newShipment.duplicateWarning", { branches: duplicate })}
                </Alert>
              )}
              <FieldGroup first title={t("operations.newShipment.groups.party")}>
                {input("accountId", "select")}
                {input("branchId", "select")}
                {!riskAfter && <RiskLimitNotice summary={risk.data} />}
              </FieldGroup>
              <FieldGroup title={t("operations.newShipment.groups.route")}>
                <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                  {input("origin")}
                  {input("destination")}
                </Stack>
                <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                  {input("plannedPickup", "datetime")}
                  {input("plannedDelivery", "datetime")}
                </Stack>
              </FieldGroup>
              <FieldGroup title={t("operations.newShipment.stopsGroup")}>
                <StopRowsEditor
                  rows={stopRows}
                  onChange={setStopRows}
                  canSeeMoney={canSeeMoney}
                  currency={values.currency ?? "TRY"}
                  errorIndex={stopProblem?.index ?? null}
                  error={stopProblem?.error ?? null}
                />
                <WaitingFields
                  hours={values.waitingHours ?? ""}
                  rate={waitingRate}
                  onHours={(v) => set("waitingHours")({ target: { value: v } })}
                  onRate={setWaitingRate}
                  canSeeMoney={canSeeMoney}
                  currency={values.currency ?? "TRY"}
                  hoursError={errors.waitingHours === "amount"}
                  rateError={errors.waitingRate === "amount"}
                  incomplete={errors.waitingHours === "incomplete"}
                />
              </FieldGroup>
              <FieldGroup title={t("operations.newShipment.groups.cargo")}>
                <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                  {input("cargoDescription")}
                  {input("weightKg")}
                </Stack>
                {canSeeFleet && (
                  <Autocomplete
                    size="small"
                    options={vehicles.data ?? []}
                    value={vehicle}
                    onChange={(_, next) => {
                      setVehicle(next);
                      setTeam(null);
                    }}
                    onInputChange={(_, next) =>
                      setPlateQuery(next.toUpperCase().replace(/\s+/g, ""))
                    }
                    filterOptions={(list) => list}
                    isOptionEqualToValue={(option, selected) => option.id === selected.id}
                    getOptionLabel={(option) => option.plate}
                    renderInput={(params) => (
                      <TextField
                        {...params}
                        label={t("operations.field.vehicle")}
                        helperText={vehicle ? undefined : t("operations.newShipment.vehicleHelp")}
                      />
                    )}
                  />
                )}
                {canSeeFleet && vehicle && (
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                    <SearchSelectField
                      id="new-shipment-trailer"
                      label={t("operations.field.trailer")}
                      options={trailerChoices}
                      value={effectiveTrailer?.id ?? ""}
                      onChange={pickTrailer}
                      helperText={
                        !team && defaults.data?.trailerId
                          ? t("operations.newShipment.fromPairing")
                          : undefined
                      }
                      fullWidth
                    />
                    <SearchSelectField
                      id="new-shipment-driver"
                      label={t("operations.field.driver")}
                      options={driverChoices}
                      value={effectiveDriver?.id ?? ""}
                      onChange={pickDriver}
                      helperText={
                        !team && defaults.data?.driverId
                          ? t("operations.newShipment.fromPairing")
                          : !effectiveDriver
                            ? t("operations.newShipment.noDefaults")
                            : undefined
                      }
                      fullWidth
                    />
                  </Stack>
                )}
              </FieldGroup>
              {canSeeMoney && (
                <FieldGroup title={t("operations.newShipment.groups.price")}>
                  {input("quoteLineId", "select", t("operations.field.priceHelp"))}
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                    {input(
                      "manualNet",
                      "text",
                      values.quoteLineId
                        ? t("operations.newShipment.manualDisabled")
                        : t("operations.newShipment.manualHelp"),
                    )}
                    {input("currency", "select")}
                    {input("taxRateId", "select")}
                  </Stack>
                  <Typography variant="body2" color="text.secondary" role="status">
                    {t("operations.newShipment.priceSource", { source: priceSource })}
                  </Typography>
                </FieldGroup>
              )}
              <Accordion
                disableGutters
                variant="outlined"
                expanded={advanced}
                onChange={(_, open) => setAdvanced(open)}
              >
                <AccordionSummary
                  id="new-shipment-advanced-header"
                  expandIcon={<ExpandMoreIcon />}
                  aria-controls="new-shipment-advanced"
                >
                  <Typography>{t("operations.action.showAdvanced")}</Typography>
                </AccordionSummary>
                <AccordionDetails
                  id="new-shipment-advanced"
                  aria-labelledby="new-shipment-advanced-header"
                >
                  <Stack spacing={2}>
                    {ADVANCED.filter(
                      (name) => canSeeMoney || !["tariffId", "tollAmount"].includes(name),
                    ).map((name) =>
                      input(
                        name,
                        SELECTS.includes(name) ? "select" : "text",
                        name === "distanceKm" ? t("operations.field.kmHelp") : undefined,
                      ),
                    )}
                    <FormControlLabel
                      label={t("operations.field.adr")}
                      control={
                        <Checkbox
                          checked={adr}
                          onChange={(event) => setAdr(event.target.checked)}
                        />
                      }
                    />
                  </Stack>
                </AccordionDetails>
              </Accordion>
              {vehicle && (
                <Alert severity="info">
                  {t("operations.newShipment.assignNotice", { plate: vehicle.plate })}
                </Alert>
              )}
            </Stack>
            {showSuggestions && (
              <AssignmentSuggestionPanel
                request={suggestionRequest}
                chosenVehicleId={vehicle?.id ?? null}
                onAssign={assignSuggestion}
              />
            )}
          </Stack>
        </DialogContent>
        <DialogActions>
          {riskAfter ? (
            <Button
              type="button"
              variant="contained"
              onClick={() => openCreated(riskAfter.id, riskAfter.tab)}
            >
              {t("finance.riskLimit.continue")}
            </Button>
          ) : (
            <>
              <Button type="button" disabled={create.isPending} onClick={onClose}>
                {t("common.cancel")}
              </Button>
              <Button type="submit" variant="contained" disabled={create.isPending}>
                {t("common.save")}
              </Button>
            </>
          )}
        </DialogActions>
      </form>
    </Dialog>
  );
}
