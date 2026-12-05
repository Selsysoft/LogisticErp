import {
  Autocomplete,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  MenuItem,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiRequest } from "../../../api/client";
import { DateField } from "../../../components/DateField";
import { ErrorState } from "../../../components/ErrorState";
import { normalizeAmount, useBranchOptions, useCan, useCurrencies } from "../../finance/common";
import { blankToNull, focusFirstError } from "../maintenance/formUtils";
import { type FleetAsset, useAssetCategories } from "./assetApi";
import { FieldGrid } from "../../../components/FieldGrid";

const S = "assets.form";

/**
 * Demirbaş kartı formu (P7-F5, 8.1): kategori (mevcutlardan öner, serbest yazılabilir), ad, kod, seri
 * no (doluysa adet 1 ve alan kilitli), adet, değer (yalnız FINANCIAL_VIEW'da), iş yeri, bitiş, not.
 * Zimmet görmüş kartın iş yeri sunucuda kilitlidir; hata kutuda gösterilir.
 */
export function AssetDialog({
  asset,
  onClose,
  onSaved,
}: {
  asset?: FleetAsset;
  onClose: () => void;
  onSaved: (saved: FleetAsset | undefined) => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const categories = useAssetCategories();
  const currencies = useCurrencies();
  const { optionsFor } = useBranchOptions();
  const canSeeMoney = useCan("FINANCIAL_VIEW");
  const [name, setName] = useState(asset?.name ?? "");
  const [category, setCategory] = useState(asset?.category ?? "");
  const [code, setCode] = useState(asset?.code ?? "");
  const [serialNo, setSerialNo] = useState(asset?.serialNo ?? "");
  const [quantity, setQuantity] = useState(String(asset?.quantity ?? 1));
  const [amount, setAmount] = useState(asset?.value?.amount ?? "");
  const [currency, setCurrency] = useState(asset?.value?.currency ?? "TRY");
  const [branchId, setBranchId] = useState(asset?.branchId ?? "");
  const [endDate, setEndDate] = useState(asset?.endDate ?? "");
  const [notes, setNotes] = useState(asset?.notes ?? "");
  const [touched, setTouched] = useState(false);

  const branchList = optionsFor(asset?.branchId);
  const chosenBranch = branchId || (branchList.length === 1 ? branchList[0].value : "");
  const serial = serialNo.trim() !== "";
  const quantityNumber = serial ? 1 : Number(quantity);
  const amountNumber = Number(normalizeAmount(amount));
  const errors = {
    name: name.trim() === "",
    category: category.trim() === "",
    branch: chosenBranch === "",
    quantity: !Number.isInteger(quantityNumber) || quantityNumber < 1,
    value:
      canSeeMoney && amount.trim() !== "" && (!Number.isFinite(amountNumber) || amountNumber < 0),
  };
  const invalid = Object.values(errors).some(Boolean);

  const save = useMutation({
    mutationFn: () => {
      const body = {
        branchId: chosenBranch,
        category: category.trim(),
        name: name.trim(),
        code: blankToNull(code.trim()),
        serialNo: blankToNull(serialNo.trim()),
        quantity: quantityNumber,
        // Mali alan izni yoksa değer hiç gönderilmez (sunucu mevcut değeri korur ya da boş bırakır).
        ...(canSeeMoney && amount.trim() !== ""
          ? { value: { amount: normalizeAmount(amount), currency } }
          : {}),
        endDate: endDate === "" ? null : endDate,
        notes: blankToNull(notes.trim()),
      };
      return asset
        ? apiRequest<FleetAsset>("PUT", `/fleet/assets/${asset.id}`, body)
        : apiRequest<FleetAsset>("POST", "/fleet/assets", body);
    },
    onSuccess: (saved) => {
      void client.invalidateQueries({ queryKey: ["fleet"] });
      onSaved(saved);
    },
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (invalid) {
      const order: [boolean, string][] = [
        [errors.name, "demirbas-ad"],
        [errors.category, "demirbas-kategori"],
        [errors.branch, "demirbas-isyeri"],
        [errors.quantity, "demirbas-adet"],
        [errors.value, "demirbas-deger"],
      ];
      focusFirstError(order.filter(([bad]) => bad).map(([, id]) => id));
      return;
    }
    save.mutate();
  };
  const required = t("assets.required");

  return (
    <Dialog open fullWidth maxWidth="sm" onClose={onClose} aria-labelledby="demirbas-baslik">
      <form noValidate onSubmit={submit}>
        <DialogTitle id="demirbas-baslik">
          {asset ? t(`${S}.editTitle`) : t(`${S}.addTitle`)}
        </DialogTitle>
        <DialogContent>
          <FieldGrid>
            {save.isError && <ErrorState error={save.error} />}
            <TextField
              id="demirbas-ad"
              required
              label={t(`${S}.name`)}
              value={name}
              onChange={(event) => setName(event.target.value)}
              error={touched && errors.name}
              helperText={touched && errors.name ? required : undefined}
              slotProps={{ htmlInput: { maxLength: 200 } }}
            />
            <Autocomplete
              id="demirbas-kategori"
              freeSolo
              options={categories.data ?? []}
              inputValue={category}
              onInputChange={(_, value) => setCategory(value)}
              renderInput={(params) => (
                <TextField
                  {...params}
                  required
                  label={t(`${S}.category`)}
                  error={touched && errors.category}
                  helperText={touched && errors.category ? required : undefined}
                />
              )}
            />
            <TextField
              id="demirbas-isyeri"
              select
              required
              label={t(`${S}.branch`)}
              value={chosenBranch}
              onChange={(event) => setBranchId(event.target.value)}
              error={touched && errors.branch}
              helperText={touched && errors.branch ? required : undefined}
            >
              {branchList.map((option) => (
                <MenuItem key={option.value} value={option.value}>
                  {option.label}
                </MenuItem>
              ))}
            </TextField>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                id="demirbas-kod"
                fullWidth
                label={t(`${S}.code`)}
                value={code}
                onChange={(event) => setCode(event.target.value)}
                slotProps={{ htmlInput: { maxLength: 50 } }}
              />
              <TextField
                id="demirbas-seri"
                fullWidth
                label={t(`${S}.serialNo`)}
                helperText={t(`${S}.serialHint`)}
                value={serialNo}
                onChange={(event) => setSerialNo(event.target.value)}
                slotProps={{ htmlInput: { maxLength: 100, spellCheck: false } }}
              />
            </Stack>
            {serial ? (
              <Typography variant="body2" color="text.secondary">
                {t(`${S}.serialHint`)}
              </Typography>
            ) : (
              <TextField
                id="demirbas-adet"
                required
                label={t(`${S}.quantity`)}
                value={quantity}
                onChange={(event) => setQuantity(event.target.value)}
                error={touched && errors.quantity}
                helperText={touched && errors.quantity ? t(`${S}.quantityInvalid`) : undefined}
                slotProps={{ htmlInput: { inputMode: "numeric", pattern: "[0-9]*" } }}
              />
            )}
            {canSeeMoney && (
              <Stack direction="row" spacing={2}>
                <TextField
                  id="demirbas-deger"
                  fullWidth
                  label={t(`${S}.value`)}
                  value={amount}
                  onChange={(event) => setAmount(event.target.value)}
                  error={touched && errors.value}
                  helperText={touched && errors.value ? t(`${S}.valueInvalid`) : undefined}
                  slotProps={{ htmlInput: { inputMode: "decimal" } }}
                />
                <TextField
                  id="demirbas-para"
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
              </Stack>
            )}
            <DateField
              id="demirbas-bitis"
              label={t(`${S}.endDate`)}
              fullWidth
              value={endDate}
              onChange={setEndDate}
            />
            <TextField
              id="demirbas-not"
              label={t(`${S}.notes`)}
              value={notes}
              onChange={(event) => setNotes(event.target.value)}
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
            {t(`${S}.save`)}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}
