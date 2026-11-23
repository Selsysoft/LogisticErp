import {
  Button,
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
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ChangeEvent, FormEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest, apiUpload } from "../../../api/client";
import { DateField } from "../../../components/DateField";
import { ErrorState } from "../../../components/ErrorState";
import { useDriverOptions } from "../../../components/costs/costsApi";
import { companyOfBranch, fundsOfCompany } from "../../finance/branchOptions";
import { normalizeAmount, today, useBranchOptions, useCurrencies } from "../../finance/common";
import type { FleetOptions } from "../types";
import { blankToNull, focusFirstError, parseNumber } from "../maintenance/formUtils";
import { useVehicleOptions } from "../maintenance/maintenanceApi";
import {
  INCIDENT_OWNER,
  INCIDENT_PAYERS,
  INCIDENT_TYPES,
  useDriverSuggestion,
} from "./incidentApi";

const S = "incidents.form";

/**
 * Ceza / hasar formu (P7-F4, 7.20): araç zorunlu; araç ya da tarih değişince o günkü araç–sürücü
 * eşlemesinden sürücü önerisi gelir (elle seçilince öneri bırakılır). İndirimli ödeme son günü,
 * ödeyen (tedarikçi carisi / banka-kasa / sürücü) ve isteğe bağlı belge (kayıttan sonra yüklenir).
 */
export function IncidentDialog({ onClose, onSaved }: { onClose: () => void; onSaved: () => void }) {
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
  const [type, setType] = useState<string>("TRAFFIC_FINE");
  const [date, setDate] = useState(today());
  const [vehicleId, setVehicleId] = useState("");
  const [branchId, setBranchId] = useState("");
  const [driverPick, setDriverPick] = useState<string | null>(null);
  const [location, setLocation] = useState("");
  const [amount, setAmount] = useState("");
  const [currency, setCurrency] = useState("TRY");
  const [discountDeadline, setDiscountDeadline] = useState("");
  const [paidBy, setPaidBy] = useState<(typeof INCIDENT_PAYERS)[number]>("SUPPLIER");
  const [supplierId, setSupplierId] = useState("");
  const [fundId, setFundId] = useState("");
  const [documentNo, setDocumentNo] = useState("");
  const [description, setDescription] = useState("");
  const [file, setFile] = useState<File | null>(null);
  const [touched, setTouched] = useState(false);

  const suggestion = useDriverSuggestion(vehicleId, date);
  const suggestedId = suggestion.data?.driverId ?? "";
  const driverId = driverPick ?? suggestedId;
  const driverList = drivers.data ?? [];
  const suggestionKnown = suggestion.data !== undefined && vehicleId !== "";

  const branchList = optionsFor();
  const chosenBranch = branchId || (branchList.length === 1 ? branchList[0].value : "");
  const funds = fundsOfCompany(options.data?.funds, companyOfBranch(branches.data, chosenBranch));
  const amountNumber = parseNumber(amount);
  const errors = {
    vehicle: vehicleId === "",
    branch: chosenBranch === "",
    date: date === "",
    amount: amountNumber === null || Number.isNaN(amountNumber) || amountNumber === 0,
    payee:
      (paidBy === "SUPPLIER" && supplierId === "") ||
      (paidBy === "FUND" && fundId === "") ||
      (paidBy === "DRIVER" && driverId === ""),
  };
  const invalid = Object.values(errors).some(Boolean);

  const save = useMutation({
    mutationFn: async () => {
      const created = await apiRequest<{ id: string }>("POST", "/fleet/incidents", {
        type,
        date,
        location: blankToNull(location.trim()),
        vehicleId,
        driverId: driverId === "" ? null : driverId,
        money: { amount: normalizeAmount(amount), currency },
        discountDeadline: discountDeadline === "" ? null : discountDeadline,
        branchId: chosenBranch,
        paidBy,
        supplierAccountId: paidBy === "SUPPLIER" ? supplierId : null,
        fundAccountId: paidBy === "FUND" ? fundId : null,
        documentNo: blankToNull(documentNo.trim()),
        description: blankToNull(description.trim()),
      });
      if (file && created?.id) {
        const form = new FormData();
        form.append("file", file);
        await apiUpload(`/files?ownerType=${INCIDENT_OWNER}&ownerId=${created.id}`, form);
      }
    },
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
        [errors.vehicle, "olay-arac"],
        [errors.branch, "olay-isyeri"],
        [errors.date, "olay-tarih"],
        [errors.amount, "olay-tutar"],
        [errors.payee, "olay-odeme-hedef"],
      ];
      focusFirstError(order.filter(([bad]) => bad).map(([, id]) => id));
      return;
    }
    save.mutate();
  };
  const req = t(`${S}.required`);
  const payeeValue = paidBy === "SUPPLIER" ? supplierId : paidBy === "FUND" ? fundId : driverId;
  const driverHelper =
    driverPick === null && suggestedId !== ""
      ? t(`${S}.driverSuggested`, { name: suggestion.data?.driverName ?? "—" })
      : suggestionKnown && suggestedId === "" && driverPick === null
        ? t(`${S}.driverNoAssignment`)
        : t(`${S}.driverHint`);

  return (
    <Dialog open fullWidth maxWidth="sm" onClose={onClose} aria-labelledby="olay-baslik">
      <form noValidate onSubmit={submit}>
        <DialogTitle id="olay-baslik">{t(`${S}.title`)}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            {save.isError && <ErrorState error={save.error} />}
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                id="olay-tur"
                select
                required
                fullWidth
                label={t(`${S}.field.type`)}
                value={type}
                onChange={(event) => setType(event.target.value)}
              >
                {INCIDENT_TYPES.map((value) => (
                  <MenuItem key={value} value={value}>
                    {t(`incidents.type.${value}`)}
                  </MenuItem>
                ))}
              </TextField>
              <DateField
                id="olay-tarih"
                label={t(`${S}.field.date`)}
                required
                fullWidth
                value={date}
                onChange={(iso) => {
                  setDate(iso);
                  setDriverPick(null);
                }}
                error={touched && errors.date}
                helperText={touched && errors.date ? req : undefined}
              />
            </Stack>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                id="olay-arac"
                select
                required
                fullWidth
                label={t(`${S}.field.vehicle`)}
                value={vehicleId}
                onChange={(event) => {
                  const id = event.target.value;
                  setVehicleId(id);
                  setDriverPick(null);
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
                id="olay-isyeri"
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
            <TextField
              id="olay-surucu"
              select
              label={t(`${S}.field.driver`)}
              value={driverId}
              onChange={(event) => setDriverPick(event.target.value)}
              helperText={driverHelper}
              slotProps={{ formHelperText: { role: "status" } }}
            >
              <MenuItem value="">—</MenuItem>
              {driverList.map((d) => (
                <MenuItem key={d.id} value={d.id}>
                  {`${d.fullName} (${d.code})`}
                </MenuItem>
              ))}
            </TextField>
            <TextField
              id="olay-yer"
              label={t(`${S}.field.location`)}
              value={location}
              onChange={(event) => setLocation(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 200 } }}
            />
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                id="olay-tutar"
                required
                fullWidth
                label={t(`${S}.field.amount`)}
                value={amount}
                onChange={(event) => setAmount(event.target.value)}
                error={touched && errors.amount}
                helperText={touched && errors.amount ? t(`${S}.amountInvalid`) : undefined}
                slotProps={{ htmlInput: { inputMode: "decimal" } }}
              />
              <TextField
                id="olay-para"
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
            <DateField
              id="olay-indirim"
              label={t(`${S}.field.discountDeadline`)}
              fullWidth
              value={discountDeadline}
              onChange={setDiscountDeadline}
              helperText={t(`${S}.discountHint`)}
            />
            <FormControl>
              <FormLabel id="olay-odeme-etiket">{t(`${S}.field.paidBy`)}</FormLabel>
              <RadioGroup
                row
                aria-labelledby="olay-odeme-etiket"
                value={paidBy}
                onChange={(event) =>
                  setPaidBy(event.target.value as (typeof INCIDENT_PAYERS)[number])
                }
              >
                {INCIDENT_PAYERS.map((value) => (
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
              id="olay-odeme-hedef"
              select
              required
              label={t(`${S}.payee.${paidBy}`)}
              value={payeeValue}
              onChange={(event) => {
                const next = event.target.value;
                if (paidBy === "SUPPLIER") setSupplierId(next);
                else if (paidBy === "FUND") setFundId(next);
                else setDriverPick(next);
              }}
              error={touched && errors.payee}
              helperText={touched && errors.payee ? req : t(`${S}.paidByHint.${paidBy}`)}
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
                driverList.map((d) => (
                  <MenuItem key={d.id} value={d.id}>
                    {`${d.fullName} (${d.code})`}
                  </MenuItem>
                ))}
            </TextField>
            <TextField
              id="olay-belge-no"
              label={t(`${S}.field.documentNo`)}
              value={documentNo}
              onChange={(event) => setDocumentNo(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 50, spellCheck: false } }}
            />
            <TextField
              id="olay-aciklama"
              label={t(`${S}.field.description`)}
              value={description}
              multiline
              minRows={2}
              onChange={(event) => setDescription(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 500 } }}
            />
            <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
              <Button component="label" size="small" variant="outlined">
                {file ? t(`${S}.fileChange`) : t(`${S}.fileAdd`)}
                <input
                  hidden
                  type="file"
                  accept=".pdf,.png,.jpg,.jpeg"
                  aria-label={t(`${S}.fileInput`)}
                  onChange={(event: ChangeEvent<HTMLInputElement>) =>
                    setFile(event.target.files?.[0] ?? null)
                  }
                />
              </Button>
              <Typography variant="body2" color="text.secondary">
                {file ? file.name : t(`${S}.fileHint`)}
              </Typography>
            </Stack>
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
