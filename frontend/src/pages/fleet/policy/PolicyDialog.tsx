import {
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControlLabel,
  Radio,
  RadioGroup,
  MenuItem,
  Stack,
  TextField,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../../api/client";
import { DateField } from "../../../components/DateField";
import { ErrorState } from "../../../components/ErrorState";
import { fundsOfCompany, companyOfBranch } from "../../finance/branchOptions";
import { normalizeAmount, today, useBranches, useCurrencies } from "../../finance/common";
import { blankToNull, focusFirstError } from "../maintenance/formUtils";
import type { FleetOptions } from "../types";
import { INSURANCE_TYPES, POLICY_TYPES, type PolicyType } from "./policyApi";
import { FieldGrid } from "../../../components/FieldGrid";

const S = "assets.policy.form";
type Payer = "SUPPLIER" | "FUND";

/**
 * Poliçe / MTV ekleme (P7-F5, 7.13): tür, no, sigorta şirketi (cari ya da ad), dönem, ödeme
 * (cariye yaz ya da banka/kasa). Kayıt bir araç masrafı ve (trafik/kasko) araç belgesi üretir; finans
 * yazımı sunucuda tek yoldan yapılır.
 */
export function PolicyDialog({
  vehicleId,
  branchId,
  onClose,
}: {
  vehicleId: string;
  branchId: string | null;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const currencies = useCurrencies();
  const branches = useBranches();
  const options = useQuery({
    queryKey: ["fleet", "options"],
    queryFn: () => apiGet<FleetOptions>("/fleet/options"),
  });
  const [type, setType] = useState<PolicyType>("TRAFFIC_INSURANCE");
  const [policyNo, setPolicyNo] = useState("");
  const [insurerName, setInsurerName] = useState("");
  const [supplierId, setSupplierId] = useState("");
  const [startDate, setStartDate] = useState(today());
  const [endDate, setEndDate] = useState("");
  const [paymentDate, setPaymentDate] = useState(today());
  const [amount, setAmount] = useState("");
  const [currency, setCurrency] = useState("TRY");
  const [exchangeRate, setExchangeRate] = useState("");
  const [payer, setPayer] = useState<Payer>("SUPPLIER");
  const [fundId, setFundId] = useState("");
  const [description, setDescription] = useState("");
  const [touched, setTouched] = useState(false);

  const funds = fundsOfCompany(options.data?.funds, companyOfBranch(branches.data, branchId));
  const amountNumber = Number(normalizeAmount(amount));
  // Sunucu kuralı: masraf ya cariye ya da kasaya yazılır; kasada sigorta şirketi yalnız ad olarak tutulur.
  const supplier = payer === "SUPPLIER" ? supplierId : "";
  const errors = {
    insurer: INSURANCE_TYPES.includes(type) && supplier === "" && insurerName.trim() === "",
    start: startDate === "",
    end: endDate === "" || (startDate !== "" && endDate < startDate),
    payment: paymentDate === "",
    amount: amount.trim() === "" || !Number.isFinite(amountNumber) || amountNumber <= 0,
    payee: payer === "FUND" && fundId === "",
    supplier: payer === "SUPPLIER" && supplierId === "",
    branch: branchId === null,
  };
  const invalid = Object.values(errors).some(Boolean);

  const save = useMutation({
    mutationFn: () =>
      apiRequest("POST", `/fleet/vehicles/${vehicleId}/policies`, {
        branchId,
        type,
        policyNo: blankToNull(policyNo.trim()),
        insurerName: blankToNull(insurerName.trim()),
        supplierAccountId: supplier === "" ? null : supplier,
        fundAccountId: payer === "FUND" ? fundId : null,
        startDate,
        endDate,
        paymentDate,
        money: { amount: normalizeAmount(amount), currency },
        exchangeRate:
          currency !== "TRY" && exchangeRate !== "" ? Number(normalizeAmount(exchangeRate)) : null,
        description: blankToNull(description.trim()),
      }),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ["fleet"] });
      onClose();
    },
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (invalid) {
      const order: [boolean, string][] = [
        [errors.insurer, "police-sigorta"],
        [errors.start, "police-baslangic"],
        [errors.end, "police-bitis"],
        [errors.payment, "police-odeme-tarih"],
        [errors.amount, "police-tutar"],
        [errors.supplier, "police-cari"],
        [errors.payee, "police-kasa"],
      ];
      focusFirstError(order.filter(([bad]) => bad).map(([, id]) => id));
      return;
    }
    save.mutate();
  };
  const required = t("assets.required");

  return (
    <Dialog open fullWidth maxWidth="sm" onClose={onClose} aria-labelledby="police-baslik">
      <form noValidate onSubmit={submit}>
        <DialogTitle id="police-baslik">{t(`${S}.title`)}</DialogTitle>
        <DialogContent>
          <FieldGrid>
            {save.isError && <ErrorState error={save.error} />}
            <TextField
              id="police-tur"
              select
              label={t(`${S}.type`)}
              value={type}
              onChange={(event) => setType(event.target.value as PolicyType)}
            >
              {POLICY_TYPES.map((value) => (
                <MenuItem key={value} value={value}>
                  {t(`assets.policy.type.${value}`)}
                </MenuItem>
              ))}
            </TextField>
            <TextField
              id="police-no"
              label={t(`${S}.policyNo`)}
              value={policyNo}
              onChange={(event) => setPolicyNo(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 50, spellCheck: false } }}
            />
            <TextField
              id="police-sigorta"
              label={t(`${S}.insurerName`)}
              value={insurerName}
              onChange={(event) => setInsurerName(event.target.value)}
              error={touched && errors.insurer}
              helperText={touched && errors.insurer ? t(`${S}.insurerRequired`) : undefined}
              slotProps={{ htmlInput: { maxLength: 150 } }}
            />
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <DateField
                id="police-baslangic"
                label={t(`${S}.start`)}
                required
                fullWidth
                value={startDate}
                onChange={setStartDate}
                error={touched && errors.start}
              />
              <DateField
                id="police-bitis"
                label={t(`${S}.end`)}
                required
                fullWidth
                value={endDate}
                onChange={setEndDate}
                error={touched && errors.end}
                helperText={touched && errors.end ? t(`${S}.datesInvalid`) : undefined}
              />
            </Stack>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                id="police-tutar"
                required
                fullWidth
                label={t(`${S}.amount`)}
                value={amount}
                onChange={(event) => setAmount(event.target.value)}
                error={touched && errors.amount}
                helperText={touched && errors.amount ? t(`${S}.amountInvalid`) : undefined}
                slotProps={{ htmlInput: { inputMode: "decimal" } }}
              />
              <TextField
                id="police-para"
                select
                label={t(`${S}.currency`)}
                value={currency}
                onChange={(event) => setCurrency(event.target.value)}
                sx={{ minWidth: 120 }}
              >
                {(currencies.data ?? [{ code: "TRY", name: "TRY" }]).map((item) => (
                  <MenuItem key={item.code} value={item.code}>
                    {item.code}
                  </MenuItem>
                ))}
              </TextField>
              {currency !== "TRY" && (
                <TextField
                  id="police-kur"
                  label={t(`${S}.exchangeRate`)}
                  value={exchangeRate}
                  onChange={(event) => setExchangeRate(event.target.value)}
                  slotProps={{ htmlInput: { inputMode: "decimal" } }}
                />
              )}
            </Stack>
            <DateField
              id="police-odeme-tarih"
              label={t(`${S}.paymentDate`)}
              required
              fullWidth
              value={paymentDate}
              onChange={setPaymentDate}
              error={touched && errors.payment}
            />
            <RadioGroup
              row
              aria-label={t(`${S}.payer`)}
              value={payer}
              onChange={(event) => setPayer(event.target.value as Payer)}
            >
              <FormControlLabel
                value="SUPPLIER"
                control={<Radio />}
                label={t(`${S}.payerSupplier`)}
              />
              <FormControlLabel value="FUND" control={<Radio />} label={t(`${S}.payerFund`)} />
            </RadioGroup>
            {payer === "SUPPLIER" && (
              <TextField
                id="police-cari"
                select
                required
                label={t(`${S}.supplier`)}
                value={supplierId}
                onChange={(event) => setSupplierId(event.target.value)}
                error={touched && errors.supplier}
                helperText={touched && errors.supplier ? required : undefined}
              >
                <MenuItem value="">—</MenuItem>
                {(options.data?.suppliers ?? []).map((supplier) => (
                  <MenuItem key={supplier.id} value={supplier.id}>
                    {supplier.label}
                  </MenuItem>
                ))}
              </TextField>
            )}
            {payer === "FUND" && (
              <TextField
                id="police-kasa"
                select
                required
                label={t(`${S}.fund`)}
                value={fundId}
                onChange={(event) => setFundId(event.target.value)}
                error={touched && errors.payee}
                helperText={touched && errors.payee ? t(`${S}.payeeRequired`) : undefined}
              >
                {funds.map((fund) => (
                  <MenuItem key={fund.id} value={fund.id}>
                    {fund.label}
                  </MenuItem>
                ))}
              </TextField>
            )}
            <TextField
              id="police-aciklama"
              label={t(`${S}.description`)}
              value={description}
              onChange={(event) => setDescription(event.target.value)}
              multiline
              slotProps={{ htmlInput: { maxLength: 500 } }}
            />
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("common.cancel")}
          </Button>
          <Button type="submit" variant="contained" loading={save.isPending}>
            {t(`${S}.submit`)}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}
