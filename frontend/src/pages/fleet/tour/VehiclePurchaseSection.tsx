import { Button, MenuItem, Stack, TextField, Typography } from "@mui/material";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiRequest } from "../../../api/client";
import { DateField } from "../../../components/DateField";
import { ErrorState } from "../../../components/ErrorState";
import { normalizeAmount, QueryState, useCan, useCurrencies } from "../../finance/common";
import {
  FIXED_COSTS_KEY,
  FIXED_COSTS_PATH,
  money,
  numberOrNull,
  useVehiclePurchase,
} from "./tourApi";
import type { VehiclePurchase } from "./tourTypes";

const S = "tours.purchase";

function PurchaseForm({ vehicleId, data }: { vehicleId: string; data: VehiclePurchase }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const currencies = useCurrencies();
  const [price, setPrice] = useState(
    data.price != null ? String(data.price).replace(".", ",") : "",
  );
  const [currency, setCurrency] = useState(data.currency ?? "USD");
  const [date, setDate] = useState(data.purchaseDate ?? "");
  const [touched, setTouched] = useState(false);
  const value = numberOrNull(price);
  const priceError = price.trim() !== "" && (value === null || value <= 0);
  const save = useMutation({
    mutationFn: () =>
      apiRequest<VehiclePurchase>("PUT", `${FIXED_COSTS_PATH}/vehicles/${vehicleId}/purchase`, {
        price: price.trim() === "" ? null : { amount: normalizeAmount(price), currency },
        purchaseDate: date === "" ? null : date,
      }),
    onSuccess: () => void client.invalidateQueries({ queryKey: FIXED_COSTS_KEY }),
  });
  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (!priceError) save.mutate();
  };
  const codes = (currencies.data ?? [{ code: "USD", name: "USD" }]).map((c) => c.code);
  return (
    <Stack component="form" noValidate onSubmit={submit} spacing={2}>
      {save.isError && <ErrorState error={save.error} />}
      <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
        <TextField
          id="arac-alis-bedel"
          size="small"
          fullWidth
          label={t(`${S}.price`)}
          value={price}
          disabled={!canEdit}
          onChange={(event) => setPrice(event.target.value)}
          error={touched && priceError}
          helperText={touched && priceError ? t("tours.entitlement.amountInvalid") : undefined}
          slotProps={{ htmlInput: { inputMode: "decimal" } }}
        />
        <TextField
          id="arac-alis-para"
          size="small"
          select
          fullWidth
          label={t(`${S}.currency`)}
          value={currency}
          disabled={!canEdit}
          onChange={(event) => setCurrency(event.target.value)}
        >
          {codes.map((code) => (
            <MenuItem key={code} value={code}>
              {code}
            </MenuItem>
          ))}
        </TextField>
        <DateField
          id="arac-alis-tarih"
          size="small"
          fullWidth
          label={t(`${S}.date`)}
          value={date}
          disabled={!canEdit}
          onChange={setDate}
        />
      </Stack>
      <Stack direction="row" spacing={2} useFlexGap sx={{ alignItems: "center", flexWrap: "wrap" }}>
        {data.monthlyDepreciation != null && (
          <Typography variant="body2">
            {t(`${S}.monthly`, { amount: money(data.monthlyDepreciation, data.currency) })}
          </Typography>
        )}
        {save.isSuccess && (
          <Typography variant="body2" role="status" color="success.main">
            {t(`${S}.saved`)}
          </Typography>
        )}
        {canEdit && (
          <Button
            type="submit"
            size="small"
            variant="contained"
            loading={save.isPending}
            sx={{ ml: "auto" }}
          >
            {t("common.save")}
          </Button>
        )}
      </Stack>
    </Stack>
  );
}

/** Araç kartında alış bedeli ve tarihi (K12; amortisman payı alış ÷ 60). Yalnız FINANCIAL_VIEW. */
export function VehiclePurchaseSection({ vehicleId }: { vehicleId: string }) {
  const { t } = useTranslation();
  const canFinance = useCan("FINANCIAL_VIEW");
  const purchase = useVehiclePurchase(vehicleId, canFinance);
  if (!canFinance) return null;
  return (
    <Stack spacing={1} component="section" aria-labelledby="arac-alis-baslik">
      <Typography id="arac-alis-baslik" variant="subtitle2" component="h3">
        {t(`${S}.title`)}
      </Typography>
      <Typography variant="body2" color="text.secondary">
        {t(`${S}.hint`)}
      </Typography>
      <QueryState isPending={purchase.isPending} error={purchase.error} />
      {purchase.data && (
        <PurchaseForm key={purchase.dataUpdatedAt} vehicleId={vehicleId} data={purchase.data} />
      )}
    </Stack>
  );
}
