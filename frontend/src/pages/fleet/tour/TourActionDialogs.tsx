import {
  Button,
  Checkbox,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControl,
  FormControlLabel,
  FormHelperText,
  FormLabel,
  MenuItem,
  Radio,
  RadioGroup,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { FormEvent, ReactNode, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiRequest } from "../../../api/client";
import { DateField } from "../../../components/DateField";
import { ErrorState } from "../../../components/ErrorState";
import {
  formatAmount,
  formatDate,
  normalizeAmount,
  QueryState,
  today,
  useCurrencies,
} from "../../finance/common";
import { blankToNull } from "../maintenance/formUtils";
import { numberOrNull, TOURS_KEY, TOURS_PATH, useTourCandidates } from "./tourApi";
import {
  ENTITLEMENT_KINDS,
  type EntitlementKind,
  type TourSheetFuelCheck,
  type VehicleTourEntitlement,
} from "./tourTypes";
import { FieldGrid } from "../../../components/FieldGrid";

const MAX_SHIPMENTS = 20;

/** Ortak diyalog kabuğu: `<form onSubmit>`, birincil düğme `type="submit"`. */
function FormShell({
  id,
  title,
  submitLabel,
  pending,
  error,
  onClose,
  onSubmit,
  children,
  danger,
}: {
  id: string;
  title: string;
  submitLabel: string;
  pending: boolean;
  error: unknown;
  onClose: () => void;
  onSubmit: () => void;
  children: ReactNode;
  danger?: boolean;
}) {
  const { t } = useTranslation();
  const submit = (event: FormEvent) => {
    event.preventDefault();
    onSubmit();
  };
  return (
    <Dialog open fullWidth maxWidth="sm" onClose={onClose} aria-labelledby={`${id}-baslik`}>
      <form noValidate onSubmit={submit}>
        <DialogTitle id={`${id}-baslik`}>{title}</DialogTitle>
        <DialogContent>
          <FieldGrid>
            {error ? <ErrorState error={error} /> : null}
            {children}
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("common.cancel")}
          </Button>
          <Button
            type="submit"
            variant="contained"
            color={danger ? "error" : "primary"}
            loading={pending}
          >
            {submitLabel}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}

function useTourMutation<T>(fn: (body: T) => Promise<unknown>, onDone: () => void) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: fn,
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: TOURS_KEY });
      onDone();
    },
  });
}

/** Aday seferler (aracın tur tarihlerine yakın, başka tura bağlı olmayan) çoklu seçimle eklenir. */
export function CandidatesDialog({ tourId, onClose }: { tourId: string; onClose: () => void }) {
  const { t } = useTranslation();
  const S = "tours.inputs";
  const candidates = useTourCandidates(tourId, true);
  const [selected, setSelected] = useState<string[]>([]);
  const add = useTourMutation(
    (ids: string[]) =>
      apiRequest("POST", `${TOURS_PATH}/${tourId}/shipments`, { shipmentIds: ids }),
    onClose,
  );
  const toggle = (id: string) =>
    setSelected((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));
  const rows = candidates.data ?? [];
  const tooMany = selected.length > MAX_SHIPMENTS;
  return (
    <FormShell
      id="tur-aday"
      title={t(`${S}.candidatesTitle`)}
      submitLabel={t(`${S}.candidatesAdd`)}
      pending={add.isPending}
      error={add.error}
      onClose={onClose}
      onSubmit={() => {
        if (selected.length > 0 && !tooMany) add.mutate(selected);
      }}
    >
      <Typography variant="body2" color="text.secondary">
        {t(`${S}.candidatesHint`)}
      </Typography>
      <QueryState isPending={candidates.isPending} error={candidates.error} />
      {candidates.data && rows.length === 0 && <Typography>{t(`${S}.candidatesEmpty`)}</Typography>}
      {rows.length > 0 && (
        <TableContainer sx={{ overflowX: "auto" }}>
          <Table size="small" aria-labelledby="tur-aday-baslik">
            <TableHead>
              <TableRow>
                <TableCell padding="checkbox" />
                <TableCell>{t(`${S}.number`)}</TableCell>
                <TableCell>{t(`${S}.customer`)}</TableCell>
                <TableCell>{t(`${S}.route`)}</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {rows.map((row) => (
                <TableRow key={row.shipmentId} hover>
                  <TableCell padding="checkbox">
                    <Checkbox
                      checked={selected.includes(row.shipmentId)}
                      onChange={() => toggle(row.shipmentId)}
                      slotProps={{
                        input: { "aria-label": t(`${S}.selectRow`, { number: row.number }) },
                      }}
                    />
                  </TableCell>
                  <TableCell>
                    {row.number}
                    {row.pickupDate ? ` · ${formatDate(row.pickupDate)}` : ""}
                  </TableCell>
                  <TableCell>{row.customerName ?? "—"}</TableCell>
                  <TableCell>
                    {[row.origin, row.destination].filter(Boolean).join(" → ") || "—"}
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </TableContainer>
      )}
      {tooMany && (
        <Typography color="error" role="alert">
          {t(`${S}.max`)}
        </Typography>
      )}
    </FormShell>
  );
}

/** Ek hak ediş satırı (SEFER ÜCRETİ, YEMEK, KARNE, T1, DİĞER); T1 seçilince "şirket öder" önerilir. */
export function EntitlementDialog({
  tourId,
  currency: defaultCurrency,
  entitlement,
  onClose,
}: {
  tourId: string;
  currency: string;
  entitlement?: VehicleTourEntitlement;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const S = "tours.entitlement";
  const currencies = useCurrencies();
  const [kind, setKind] = useState<EntitlementKind>(entitlement?.kind ?? "TRIP_FEE");
  const [amount, setAmount] = useState(
    entitlement?.amount != null ? String(entitlement.amount).replace(".", ",") : "",
  );
  const [currency, setCurrency] = useState(entitlement?.currency ?? defaultCurrency);
  const [date, setDate] = useState(entitlement?.date ?? today());
  const [paidByCompany, setPaidByCompany] = useState(entitlement?.paidByCompany ?? false);
  const [note, setNote] = useState(entitlement?.note ?? "");
  const [touched, setTouched] = useState(false);
  const value = numberOrNull(amount);
  const amountError = value === null || value <= 0;
  const path = entitlement
    ? `${TOURS_PATH}/${tourId}/entitlements/${entitlement.id}`
    : `${TOURS_PATH}/${tourId}/entitlements`;
  const save = useTourMutation(
    (body: unknown) => apiRequest(entitlement ? "PUT" : "POST", path, body),
    onClose,
  );
  const codes = (currencies.data ?? [{ code: defaultCurrency, name: defaultCurrency }]).map(
    (c) => c.code,
  );
  return (
    <FormShell
      id="tur-hakedis"
      title={entitlement ? t(`${S}.editTitle`) : t(`${S}.createTitle`)}
      submitLabel={t("common.save")}
      pending={save.isPending}
      error={save.error}
      onClose={onClose}
      onSubmit={() => {
        setTouched(true);
        if (amountError) {
          document.getElementById("tur-hakedis-tutar")?.focus();
          return;
        }
        save.mutate({
          kind,
          money: { amount: normalizeAmount(amount), currency },
          date: date === "" ? null : date,
          paidByCompany,
          note: blankToNull(note.trim()),
        });
      }}
    >
      <FormControl>
        <FormLabel id="tur-hakedis-tur">{t(`${S}.kind`)}</FormLabel>
        <RadioGroup
          row
          aria-labelledby="tur-hakedis-tur"
          value={kind}
          onChange={(event) => {
            const next = event.target.value as EntitlementKind;
            setKind(next);
            setPaidByCompany(next === "T1");
          }}
        >
          {ENTITLEMENT_KINDS.map((k) => (
            <FormControlLabel
              key={k}
              value={k}
              control={<Radio />}
              label={t(`tours.entitlementKind.${k}`)}
            />
          ))}
        </RadioGroup>
      </FormControl>
      <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
        <TextField
          id="tur-hakedis-tutar"
          required
          fullWidth
          label={t(`${S}.amount`)}
          value={amount}
          onChange={(event) => setAmount(event.target.value)}
          error={touched && amountError}
          helperText={touched && amountError ? t(`${S}.amountInvalid`) : undefined}
          slotProps={{ htmlInput: { inputMode: "decimal" } }}
        />
        <TextField
          id="tur-hakedis-para"
          select
          fullWidth
          label={t(`${S}.currency`)}
          value={currency}
          onChange={(event) => setCurrency(event.target.value)}
        >
          {codes.map((code) => (
            <MenuItem key={code} value={code}>
              {code}
            </MenuItem>
          ))}
        </TextField>
        <DateField
          id="tur-hakedis-tarih"
          label={t(`${S}.date`)}
          fullWidth
          value={date}
          onChange={setDate}
        />
      </Stack>
      <FormControl>
        <FormControlLabel
          control={
            <Checkbox
              checked={paidByCompany}
              onChange={(event) => setPaidByCompany(event.target.checked)}
            />
          }
          label={t(`${S}.paidByCompany`)}
        />
        <FormHelperText>{t(`${S}.paidByCompanyHelp`)}</FormHelperText>
      </FormControl>
      <TextField
        id="tur-hakedis-not"
        label={t(`${S}.note`)}
        value={note}
        onChange={(event) => setNote(event.target.value)}
        slotProps={{ htmlInput: { maxLength: 500 } }}
      />
    </FormShell>
  );
}

const decimalText = (value: number | null | undefined) =>
  value === null || value === undefined ? "" : String(value).replace(".", ",");

/**
 * Yakıt açığını şoföre kesme (K12b; 14 §6): açık litresi, birim fiyat ve para birimi elle yazılır;
 * öntanımlar turda saklı elle değerler, yoksa sistemin önerisi (hesaplanan açık, görüntü para
 * biriminde fiyat). Tutar = litre × fiyat seçilen para biriminde görüntülenir; sunucu görüntü para
 * birimine tur bitiş kuruyla çevirir. Gövde {liters, unitPrice, currency, date}.
 */
export function FuelChargeDialog({
  tourId,
  check,
  currency: displayCurrency,
  onClose,
}: {
  tourId: string;
  check: TourSheetFuelCheck;
  currency: string;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const S = "tours.fuelCheck";
  const currencies = useCurrencies();
  const [litersText, setLitersText] = useState(
    decimalText(check.manualLiters ?? check.shortageLiters),
  );
  const [priceText, setPriceText] = useState(decimalText(check.manualPrice ?? check.shortagePrice));
  const [currency, setCurrency] = useState(check.manualPriceCurrency ?? displayCurrency);
  const [date, setDate] = useState(today());
  const [touched, setTouched] = useState(false);
  const litersValue = numberOrNull(litersText);
  const priceValue = numberOrNull(priceText);
  const litersError = litersValue === null || litersValue <= 0;
  const priceError = priceValue === null || priceValue <= 0;
  const dateError = date === "";
  const amount =
    litersError || priceError ? null : Math.round(litersValue! * priceValue! * 100) / 100;
  const codes = (currencies.data ?? [{ code: displayCurrency, name: displayCurrency }]).map(
    (c) => c.code,
  );
  if (!codes.includes(currency)) codes.unshift(currency);
  const charge = useTourMutation(
    (body: unknown) => apiRequest("POST", `${TOURS_PATH}/${tourId}/fuel-shortage/charge`, body),
    onClose,
  );
  const suggestion =
    check.shortageLiters !== null && check.shortagePrice !== null
      ? t(`${S}.chargeSuggestion`, {
          liters: decimalText(check.shortageLiters),
          price: decimalText(check.shortagePrice),
          currency: displayCurrency,
        })
      : t(`${S}.chargeNoSuggestion`);
  return (
    <FormShell
      id="tur-acik-kes"
      title={t(`${S}.chargeTitle`)}
      submitLabel={t(`${S}.charge`)}
      pending={charge.isPending}
      error={charge.error}
      onClose={onClose}
      danger
      onSubmit={() => {
        setTouched(true);
        if (litersError) {
          document.getElementById("tur-acik-litre")?.focus();
          return;
        }
        if (priceError) {
          document.getElementById("tur-acik-fiyat")?.focus();
          return;
        }
        if (dateError) return;
        charge.mutate({ liters: litersValue, unitPrice: priceValue, currency, date });
      }}
    >
      <Typography variant="body2">{t(`${S}.chargeHint`)}</Typography>
      <Typography variant="body2" color="text.secondary">
        {suggestion}
      </Typography>
      <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
        <TextField
          id="tur-acik-litre"
          required
          fullWidth
          label={t(`${S}.chargeLiters`)}
          value={litersText}
          onChange={(event) => setLitersText(event.target.value)}
          error={touched && litersError}
          helperText={touched && litersError ? t("tours.entitlement.amountInvalid") : undefined}
          slotProps={{ htmlInput: { inputMode: "decimal" } }}
        />
        <TextField
          id="tur-acik-fiyat"
          required
          fullWidth
          label={t(`${S}.chargePrice`)}
          value={priceText}
          onChange={(event) => setPriceText(event.target.value)}
          error={touched && priceError}
          helperText={touched && priceError ? t("tours.entitlement.amountInvalid") : undefined}
          slotProps={{ htmlInput: { inputMode: "decimal" } }}
        />
        <TextField
          id="tur-acik-para"
          select
          fullWidth
          label={t(`${S}.chargeCurrency`)}
          value={currency}
          onChange={(event) => setCurrency(event.target.value)}
        >
          {codes.map((code) => (
            <MenuItem key={code} value={code}>
              {code}
            </MenuItem>
          ))}
        </TextField>
      </Stack>
      <Typography data-testid="tur-acik-hesap" sx={{ fontWeight: 700 }} role="status">
        {amount === null
          ? t(`${S}.chargeAmountPending`)
          : t(`${S}.chargeAmountValue`, { amount: formatAmount(amount), currency })}
      </Typography>
      {currency !== displayCurrency && (
        <Typography variant="body2" color="text.secondary">
          {t(`${S}.chargeConverted`, { currency: displayCurrency })}
        </Typography>
      )}
      <DateField
        id="tur-acik-tarih"
        label={t(`${S}.chargeDate`)}
        required
        value={date}
        onChange={setDate}
        error={touched && dateError}
        helperText={touched && dateError ? t("tours.form.required") : undefined}
      />
    </FormShell>
  );
}

/** Kesinti iptali: silinmez, ters kayıt; gerekçe zorunlu. */
export function FuelReverseDialog({ tourId, onClose }: { tourId: string; onClose: () => void }) {
  const { t } = useTranslation();
  const S = "tours.fuelCheck";
  const [date, setDate] = useState(today());
  const [reason, setReason] = useState("");
  const [touched, setTouched] = useState(false);
  const reasonError = reason.trim() === "";
  const dateError = date === "";
  const reverse = useTourMutation(
    (body: unknown) => apiRequest("POST", `${TOURS_PATH}/${tourId}/fuel-shortage/reverse`, body),
    onClose,
  );
  return (
    <FormShell
      id="tur-acik-iptal"
      title={t(`${S}.reverseTitle`)}
      submitLabel={t(`${S}.reverse`)}
      pending={reverse.isPending}
      error={reverse.error}
      onClose={onClose}
      danger
      onSubmit={() => {
        setTouched(true);
        if (reasonError) {
          document.getElementById("tur-acik-gerekce")?.focus();
          return;
        }
        if (dateError) return;
        reverse.mutate({ date, reason: reason.trim() });
      }}
    >
      <Typography variant="body2">{t(`${S}.reverseHint`)}</Typography>
      <DateField
        id="tur-acik-iptal-tarih"
        label={t(`${S}.reverseDate`)}
        required
        value={date}
        onChange={setDate}
        error={touched && dateError}
        helperText={touched && dateError ? t("tours.form.required") : undefined}
      />
      <TextField
        id="tur-acik-gerekce"
        required
        multiline
        minRows={2}
        label={t(`${S}.reason`)}
        value={reason}
        onChange={(event) => setReason(event.target.value)}
        error={touched && reasonError}
        helperText={touched && reasonError ? t(`${S}.reasonRequired`) : undefined}
        slotProps={{ htmlInput: { maxLength: 500 } }}
      />
    </FormShell>
  );
}
