import DeleteOutlineIcon from "@mui/icons-material/DeleteOutline";
import {
  Alert,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControl,
  FormControlLabel,
  FormLabel,
  IconButton,
  MenuItem,
  Radio,
  RadioGroup,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../../api/client";
import { DateField } from "../../../components/DateField";
import { ErrorState } from "../../../components/ErrorState";
import { useDriverOptions } from "../../../components/costs/costsApi";
import { companyOfBranch, fundsOfCompany } from "../../finance/branchOptions";
import {
  formatAmount,
  normalizeAmount,
  today,
  useBranchOptions,
  useCurrencies,
} from "../../finance/common";
import type { FleetOptions } from "../types";
import { blankToNull, focusFirstError, parseNumber } from "./formUtils";
import { SERVICE_TYPES, useServiceSuggestion, useVehicleOptions } from "./maintenanceApi";
import { addOneYear, partLineTotal } from "./maintenanceRules";

const S = "maintenance.service";
const PAYERS = ["SUPPLIER", "FUND", "DRIVER"] as const;

interface PartRow {
  key: number;
  name: string;
  quantity: string;
  unitPrice: string;
  /** Kullanıcı garanti tarihine dokunduysa değeri; dokunmadıysa servis tarihi + 1 yıl gösterilir. */
  warranty: string | null;
}

let partKey = 0;
const newPart = (): PartRow => ({
  key: ++partKey,
  name: "",
  quantity: "1",
  unitPrice: "",
  warranty: null,
});

/**
 * Servis kaydı formu (P7-F4, 7.8): parça satırları (garanti bitişi servis tarihi + 1 yıl DOLU gelir,
 * değiştirilebilir), sonraki bakım km'si önerisi (araç + km girilince; elle değişince öneri bırakılır),
 * ödeme şekli (tedarikçi carisi, banka/kasa ya da sürücü). Kayıt bir araç masrafı üretir (sunucu).
 */
export function ServiceDialog({ onClose, onSaved }: { onClose: () => void; onSaved: () => void }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const vehicles = useVehicleOptions();
  const { branches, optionsFor } = useBranchOptions();
  const currencies = useCurrencies();
  const drivers = useDriverOptions();
  const options = useQuery({
    queryKey: ["fleet", "options"],
    queryFn: () => apiGet<FleetOptions>("/fleet/options"),
  });
  const [vehicleId, setVehicleId] = useState("");
  const [branchId, setBranchId] = useState("");
  const [type, setType] = useState<string>("PERIODIC_MAINTENANCE");
  const [date, setDate] = useState(today());
  const [odometer, setOdometer] = useState("");
  const [serviceName, setServiceName] = useState("");
  const [amount, setAmount] = useState("");
  const [currency, setCurrency] = useState("TRY");
  const [paidBy, setPaidBy] = useState<(typeof PAYERS)[number]>("SUPPLIER");
  const [supplierId, setSupplierId] = useState("");
  const [fundId, setFundId] = useState("");
  const [driverId, setDriverId] = useState("");
  const [documentNo, setDocumentNo] = useState("");
  const [description, setDescription] = useState("");
  const [nextDueKm, setNextDueKm] = useState<string | null>(null);
  const [nextDueDate, setNextDueDate] = useState("");
  const [parts, setParts] = useState<PartRow[]>([]);
  const [touched, setTouched] = useState(false);

  const odometerNumber = parseNumber(odometer);
  const suggestion = useServiceSuggestion(
    vehicleId,
    odometerNumber !== null && !Number.isNaN(odometerNumber) ? odometerNumber : null,
    date,
  );
  const suggestedKm = suggestion.data?.suggestedNextDueKm ?? null;
  const nextKmValue = nextDueKm ?? (suggestedKm !== null ? String(suggestedKm) : "");

  const branchList = optionsFor();
  const chosenBranch = branchId || (branchList.length === 1 ? branchList[0].value : "");
  const companyId = companyOfBranch(branches.data, chosenBranch);
  const funds = fundsOfCompany(options.data?.funds, companyId);

  const amountNumber = parseNumber(amount);
  const partErrors = parts.map((part) => ({
    name: part.name.trim() === "",
    quantity: !(Number(normalizeAmount(part.quantity)) > 0),
    price: part.unitPrice.trim() === "" || Number.isNaN(parseNumber(part.unitPrice)),
  }));
  const errors = {
    vehicle: vehicleId === "",
    branch: chosenBranch === "",
    date: date === "",
    odometer: odometerNumber === null || Number.isNaN(odometerNumber),
    amount: amountNumber === null || Number.isNaN(amountNumber),
    payee:
      (paidBy === "SUPPLIER" && supplierId === "") ||
      (paidBy === "FUND" && fundId === "") ||
      (paidBy === "DRIVER" && driverId === ""),
    nextKm: Number.isNaN(parseNumber(nextKmValue)),
  };
  const invalid =
    Object.values(errors).some(Boolean) || partErrors.some((p) => p.name || p.quantity || p.price);

  const save = useMutation({
    mutationFn: () =>
      apiRequest("POST", "/fleet/maintenance/services", {
        vehicleId,
        branchId: chosenBranch,
        type,
        date,
        odometerKm: normalizeAmount(odometer),
        serviceName: blankToNull(serviceName.trim()),
        money: { amount: normalizeAmount(amount), currency },
        paidBy,
        supplierAccountId: paidBy === "SUPPLIER" ? supplierId : null,
        fundAccountId: paidBy === "FUND" ? fundId : null,
        driverId: paidBy === "DRIVER" ? driverId : null,
        documentNo: blankToNull(documentNo.trim()),
        description: blankToNull(description.trim()),
        nextDueKm: nextKmValue.trim() === "" ? null : normalizeAmount(nextKmValue),
        nextDueDate: nextDueDate === "" ? null : nextDueDate,
        parts: parts.map((part) => ({
          name: part.name.trim(),
          quantity: normalizeAmount(part.quantity),
          unitPrice: normalizeAmount(part.unitPrice),
          warrantyUntil: (part.warranty ?? addOneYear(date)) || null,
        })),
      }),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ["fleet"] });
      onSaved();
    },
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (invalid) {
      const order: [boolean, string][] = [
        [errors.vehicle, "servis-arac"],
        [errors.branch, "servis-isyeri"],
        [errors.date, "servis-tarih"],
        [errors.odometer, "servis-km"],
        [errors.amount, "servis-tutar"],
        [errors.payee, "servis-odeme-hedef"],
        [errors.nextKm, "servis-sonraki-km"],
        ...partErrors.flatMap((p, i): [boolean, string][] => [
          [p.name, `servis-parca-ad-${i}`],
          [p.quantity, `servis-parca-adet-${i}`],
          [p.price, `servis-parca-fiyat-${i}`],
        ]),
      ];
      focusFirstError(order.filter(([bad]) => bad).map(([, id]) => id));
      return;
    }
    save.mutate();
  };
  const req = t(`${S}.required`);
  const updatePart = (key: number, patch: Partial<PartRow>) =>
    setParts((rows) => rows.map((row) => (row.key === key ? { ...row, ...patch } : row)));
  const partsTotal = parts.reduce((sum, p) => sum + partLineTotal(p.quantity, p.unitPrice), 0);
  const payeeValue = paidBy === "SUPPLIER" ? supplierId : paidBy === "FUND" ? fundId : driverId;

  return (
    <Dialog open fullWidth maxWidth="md" onClose={onClose} aria-labelledby="servis-baslik">
      <form noValidate onSubmit={submit}>
        <DialogTitle id="servis-baslik">{t(`${S}.add`)}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            {save.isError && <ErrorState error={save.error} />}
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                id="servis-arac"
                select
                required
                fullWidth
                label={t(`${S}.field.vehicle`)}
                value={vehicleId}
                onChange={(event) => {
                  const id = event.target.value;
                  setVehicleId(id);
                  const own = vehicles.data?.find((v) => v.id === id)?.branchId;
                  if (own && branchList.some((b) => b.value === own)) setBranchId(own);
                }}
                error={touched && errors.vehicle}
                helperText={touched && errors.vehicle ? req : undefined}
              >
                {(vehicles.data ?? []).map((v) => (
                  <MenuItem key={v.id} value={v.id}>
                    {v.plate}
                  </MenuItem>
                ))}
              </TextField>
              <TextField
                id="servis-isyeri"
                select
                required
                fullWidth
                label={t(`${S}.field.branch`)}
                value={chosenBranch}
                onChange={(event) => setBranchId(event.target.value)}
                error={touched && errors.branch}
                helperText={touched && errors.branch ? req : undefined}
              >
                {branchList.map((b) => (
                  <MenuItem key={b.value} value={b.value}>
                    {b.label}
                  </MenuItem>
                ))}
              </TextField>
            </Stack>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                id="servis-tur"
                select
                required
                fullWidth
                label={t(`${S}.field.type`)}
                value={type}
                onChange={(event) => setType(event.target.value)}
              >
                {SERVICE_TYPES.map((value) => (
                  <MenuItem key={value} value={value}>
                    {t(`${S}.type.${value}`)}
                  </MenuItem>
                ))}
              </TextField>
              <DateField
                id="servis-tarih"
                label={t(`${S}.field.date`)}
                required
                fullWidth
                value={date}
                onChange={setDate}
                error={touched && errors.date}
                helperText={touched && errors.date ? req : undefined}
              />
              <TextField
                id="servis-km"
                required
                fullWidth
                label={t(`${S}.field.odometerKm`)}
                value={odometer}
                onChange={(event) => setOdometer(event.target.value)}
                error={touched && errors.odometer}
                helperText={touched && errors.odometer ? t(`${S}.numberInvalid`) : undefined}
                slotProps={{ htmlInput: { inputMode: "decimal" } }}
              />
            </Stack>
            {suggestion.data?.previousKm != null && (
              <Typography variant="caption" color="text.secondary" role="status">
                {t(`${S}.previousHint`, {
                  km: formatAmount(suggestion.data.previousKm),
                  since: formatAmount(suggestion.data.kmSincePrevious ?? 0),
                })}
              </Typography>
            )}
            <TextField
              id="servis-ad"
              label={t(`${S}.field.serviceName`)}
              value={serviceName}
              onChange={(event) => setServiceName(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 150 } }}
            />
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                id="servis-tutar"
                required
                fullWidth
                label={t(`${S}.field.amount`)}
                value={amount}
                onChange={(event) => setAmount(event.target.value)}
                error={touched && errors.amount}
                helperText={touched && errors.amount ? t(`${S}.numberInvalid`) : undefined}
                slotProps={{ htmlInput: { inputMode: "decimal" } }}
              />
              <TextField
                id="servis-para"
                select
                fullWidth
                label={t(`${S}.field.currency`)}
                value={currency}
                onChange={(event) => setCurrency(event.target.value)}
              >
                {(currencies.data ?? [{ code: "TRY", name: "TRY" }]).map((c) => (
                  <MenuItem key={c.code} value={c.code}>
                    {c.code}
                  </MenuItem>
                ))}
              </TextField>
            </Stack>
            <FormControl>
              <FormLabel id="servis-odeme-etiket">{t(`${S}.field.paidBy`)}</FormLabel>
              <RadioGroup
                row
                aria-labelledby="servis-odeme-etiket"
                value={paidBy}
                onChange={(event) => setPaidBy(event.target.value as (typeof PAYERS)[number])}
              >
                {PAYERS.map((value) => (
                  <FormControlLabel
                    key={value}
                    value={value}
                    control={<Radio />}
                    label={t(`${S}.paidBy.${value}`)}
                  />
                ))}
              </RadioGroup>
            </FormControl>
            <TextField
              id="servis-odeme-hedef"
              select
              required
              label={t(`${S}.payee.${paidBy}`)}
              value={payeeValue}
              onChange={(event) => {
                const next = event.target.value;
                if (paidBy === "SUPPLIER") setSupplierId(next);
                else if (paidBy === "FUND") setFundId(next);
                else setDriverId(next);
              }}
              error={touched && errors.payee}
              helperText={touched && errors.payee ? req : undefined}
            >
              {paidBy === "SUPPLIER" &&
                (options.data?.suppliers ?? []).map((s) => (
                  <MenuItem key={s.id} value={s.id}>
                    {s.label}
                  </MenuItem>
                ))}
              {paidBy === "FUND" &&
                funds.map((f) => (
                  <MenuItem key={f.id} value={f.id}>
                    {`${f.label} (${f.currency})`}
                  </MenuItem>
                ))}
              {paidBy === "DRIVER" &&
                (drivers.data ?? []).map((d) => (
                  <MenuItem key={d.id} value={d.id}>
                    {`${d.fullName} (${d.code})`}
                  </MenuItem>
                ))}
            </TextField>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                id="servis-sonraki-km"
                fullWidth
                label={t(`${S}.field.nextDueKm`)}
                value={nextKmValue}
                onChange={(event) => setNextDueKm(event.target.value)}
                error={touched && errors.nextKm}
                helperText={
                  touched && errors.nextKm
                    ? t(`${S}.numberInvalid`)
                    : nextDueKm === null && suggestedKm !== null
                      ? t(`${S}.nextDueSuggested`)
                      : t(`${S}.nextDueHint`)
                }
                slotProps={{ htmlInput: { inputMode: "decimal" } }}
              />
              <DateField
                id="servis-sonraki-tarih"
                label={t(`${S}.field.nextDueDate`)}
                fullWidth
                value={nextDueDate}
                onChange={setNextDueDate}
              />
            </Stack>
            <TextField
              id="servis-belge-no"
              label={t(`${S}.field.documentNo`)}
              value={documentNo}
              onChange={(event) => setDocumentNo(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 50 } }}
            />
            <TextField
              id="servis-aciklama"
              label={t(`${S}.field.description`)}
              value={description}
              multiline
              minRows={2}
              onChange={(event) => setDescription(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 500 } }}
            />
            <Typography variant="subtitle2" component="h3">
              {t(`${S}.parts.title`)}
            </Typography>
            {parts.map((part, index) => (
              <Stack
                key={part.key}
                direction={{ xs: "column", sm: "row" }}
                spacing={1}
                role="group"
                aria-label={t(`${S}.parts.row`, { n: index + 1 })}
                sx={{ alignItems: { sm: "flex-start" } }}
              >
                <TextField
                  id={`servis-parca-ad-${index}`}
                  required
                  size="small"
                  label={t(`${S}.parts.name`)}
                  value={part.name}
                  onChange={(event) => updatePart(part.key, { name: event.target.value })}
                  error={touched && partErrors[index].name}
                  helperText={touched && partErrors[index].name ? req : undefined}
                  slotProps={{ htmlInput: { maxLength: 150 } }}
                  sx={{ flex: 2 }}
                />
                <TextField
                  id={`servis-parca-adet-${index}`}
                  required
                  size="small"
                  label={t(`${S}.parts.quantity`)}
                  value={part.quantity}
                  onChange={(event) => updatePart(part.key, { quantity: event.target.value })}
                  error={touched && partErrors[index].quantity}
                  helperText={
                    touched && partErrors[index].quantity ? t(`${S}.positive`) : undefined
                  }
                  slotProps={{ htmlInput: { inputMode: "decimal" } }}
                  sx={{ flex: 1 }}
                />
                <TextField
                  id={`servis-parca-fiyat-${index}`}
                  required
                  size="small"
                  label={t(`${S}.parts.unitPrice`)}
                  value={part.unitPrice}
                  onChange={(event) => updatePart(part.key, { unitPrice: event.target.value })}
                  error={touched && partErrors[index].price}
                  helperText={
                    touched && partErrors[index].price ? t(`${S}.numberInvalid`) : undefined
                  }
                  slotProps={{ htmlInput: { inputMode: "decimal" } }}
                  sx={{ flex: 1 }}
                />
                <DateField
                  id={`servis-parca-garanti-${index}`}
                  label={t(`${S}.parts.warranty`)}
                  size="small"
                  value={part.warranty ?? addOneYear(date)}
                  onChange={(iso) => updatePart(part.key, { warranty: iso })}
                  sx={{ flex: 1 }}
                />
                <IconButton
                  aria-label={t(`${S}.parts.remove`, { n: index + 1 })}
                  onClick={() => setParts((rows) => rows.filter((row) => row.key !== part.key))}
                >
                  <DeleteOutlineIcon />
                </IconButton>
              </Stack>
            ))}
            <Stack direction="row" spacing={2} sx={{ alignItems: "center" }}>
              <Button type="button" onClick={() => setParts((rows) => [...rows, newPart()])}>
                {t(`${S}.parts.add`)}
              </Button>
              {parts.length > 0 && (
                <Typography variant="body2" color="text.secondary">
                  {t(`${S}.parts.total`, { total: formatAmount(partsTotal) })}
                </Typography>
              )}
            </Stack>
            {touched && invalid && (
              <Alert severity="error" role="alert">
                {t(`${S}.fixErrors`)}
              </Alert>
            )}
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("common.cancel")}
          </Button>
          <Button type="submit" variant="contained" loading={save.isPending}>
            {t("common.save")}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}
