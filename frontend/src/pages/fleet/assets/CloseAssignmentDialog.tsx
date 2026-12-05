import {
  Alert,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Checkbox,
  FormControl,
  FormControlLabel,
  FormLabel,
  Radio,
  MenuItem,
  RadioGroup,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { ChangeEvent, FormEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiRequest, apiUpload } from "../../../api/client";
import { DateField } from "../../../components/DateField";
import { ErrorState } from "../../../components/ErrorState";
import { normalizeAmount, today, useCan, useCurrencies } from "../../finance/common";
import { blankToNull } from "../maintenance/formUtils";
import {
  ASSIGNMENT_OWNER,
  type AssetAssignment,
  CLOSE_OUTCOMES,
  type CloseOutcome,
} from "./assetApi";
import { FieldGrid } from "../../../components/FieldGrid";

const S = "assets.close";

/**
 * Zimmet kapanışı (P7-F5, 8.3): tür (iade/kayıp/hurda), tarih, açıklama ve görsel/doküman. Dosyalar
 * kapanıştan sonra `ASSET_ASSIGNMENT` sahibine yüklenir; yükleme hatası zimmetin kapandığını gizlemez.
 */
export function CloseAssignmentDialog({
  assignment,
  onClose,
}: {
  assignment: AssetAssignment;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const [outcome, setOutcome] = useState<CloseOutcome>("RETURNED");
  const [date, setDate] = useState(today());
  const [note, setNote] = useState("");
  const [files, setFiles] = useState<File[]>([]);
  const [uploadError, setUploadError] = useState<string | null>(null);
  const [touched, setTouched] = useState(false);
  const canSeeMoney = useCan("FINANCIAL_VIEW");
  const currencies = useCurrencies();
  const [amount, setAmount] = useState("");
  const [currency, setCurrency] = useState("TRY");
  const [chargeDriver, setChargeDriver] = useState(false);

  const writeOff = outcome !== "RETURNED";
  const withDeduction = canSeeMoney && writeOff && amount.trim() !== "";
  const amountNumber = Number(normalizeAmount(amount));
  const amountError = withDeduction && (!Number.isFinite(amountNumber) || amountNumber <= 0);
  const dateError = date === "" || date < assignment.assignedOn;
  const save = useMutation({
    mutationFn: async () => {
      await apiRequest("POST", `/fleet/asset-assignments/${assignment.id}/close`, {
        outcome,
        date,
        note: blankToNull(note.trim()),
        ...(withDeduction
          ? {
              deduction: { amount: normalizeAmount(amount), currency },
              chargeDriver: chargeDriver && assignment.driverId !== null,
            }
          : {}),
      });
      const failures: string[] = [];
      for (const file of files) {
        const form = new FormData();
        form.append("file", file);
        try {
          await apiUpload(`/files?ownerType=${ASSIGNMENT_OWNER}&ownerId=${assignment.id}`, form);
        } catch (error) {
          failures.push(error instanceof Error ? error.message : file.name);
        }
      }
      return failures;
    },
    onSuccess: (failures) => {
      void client.invalidateQueries({ queryKey: ["fleet"] });
      if (failures.length === 0) {
        onClose();
      } else {
        setUploadError(failures.join(", "));
      }
    },
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (dateError) {
      document.getElementById("zimmet-kapanis-tarih")?.focus();
      return;
    }
    if (amountError) {
      document.getElementById("zimmet-kesinti")?.focus();
      return;
    }
    save.mutate();
  };
  const onPick = (event: ChangeEvent<HTMLInputElement>) => {
    setFiles(Array.from(event.target.files ?? []));
  };
  const target = assignment.plate ?? assignment.driverName ?? "—";
  const closed = save.isSuccess;

  return (
    <Dialog open fullWidth maxWidth="sm" onClose={onClose} aria-labelledby="zimmet-kapat-baslik">
      <form noValidate onSubmit={submit}>
        <DialogTitle id="zimmet-kapat-baslik">{t(`${S}.title`)}</DialogTitle>
        <DialogContent>
          <FieldGrid>
            <Typography variant="body2" color="text.secondary">
              {t(`${S}.intro`, {
                name: assignment.assetName,
                quantity: assignment.quantity,
                target,
              })}
            </Typography>
            {save.isError && <ErrorState error={save.error} />}
            {uploadError && (
              <Alert severity="warning" role="alert">
                {t(`${S}.uploadFailed`, { message: uploadError })}
              </Alert>
            )}
            <FormControl disabled={closed}>
              <FormLabel id="zimmet-sonuc-etiket">{t(`${S}.outcome`)}</FormLabel>
              <RadioGroup
                aria-labelledby="zimmet-sonuc-etiket"
                value={outcome}
                onChange={(event) => setOutcome(event.target.value as CloseOutcome)}
              >
                {CLOSE_OUTCOMES.map((value) => (
                  <FormControlLabel
                    key={value}
                    value={value}
                    control={<Radio />}
                    label={t(`${S}.${value}`)}
                  />
                ))}
              </RadioGroup>
              {outcome !== "RETURNED" && (
                <Typography variant="caption" color="text.secondary">
                  {t(`${S}.writeOffHint`)}
                </Typography>
              )}
            </FormControl>
            <DateField
              id="zimmet-kapanis-tarih"
              label={t(`${S}.date`)}
              fullWidth
              value={date}
              onChange={setDate}
              min={assignment.assignedOn}
              disabled={closed}
              error={touched && dateError}
            />
            {canSeeMoney && writeOff && (
              <>
                <Stack direction="row" spacing={2}>
                  <TextField
                    id="zimmet-kesinti"
                    fullWidth
                    label={t(`${S}.deduction`)}
                    helperText={
                      touched && amountError ? t(`${S}.deductionInvalid`) : t(`${S}.deductionHint`)
                    }
                    value={amount}
                    onChange={(event) => setAmount(event.target.value)}
                    disabled={closed}
                    error={touched && amountError}
                    slotProps={{ htmlInput: { inputMode: "decimal" } }}
                  />
                  <TextField
                    id="zimmet-kesinti-para"
                    select
                    label={t(`${S}.currency`)}
                    value={currency}
                    onChange={(event) => setCurrency(event.target.value)}
                    disabled={closed}
                    sx={{ minWidth: 120 }}
                  >
                    {(currencies.data ?? [{ code: "TRY", name: "TRY" }]).map((item) => (
                      <MenuItem key={item.code} value={item.code}>
                        {item.code}
                      </MenuItem>
                    ))}
                  </TextField>
                </Stack>
                {assignment.driverId !== null && (
                  <FormControlLabel
                    control={
                      <Checkbox
                        checked={chargeDriver}
                        onChange={(event) => setChargeDriver(event.target.checked)}
                        disabled={closed || !withDeduction}
                      />
                    }
                    label={t(`${S}.chargeDriver`)}
                  />
                )}
              </>
            )}
            <TextField
              id="zimmet-kapanis-not"
              label={t(`${S}.note`)}
              value={note}
              onChange={(event) => setNote(event.target.value)}
              multiline
              disabled={closed}
              slotProps={{ htmlInput: { maxLength: 500 } }}
            />
            <TextField
              id="zimmet-kapanis-dosya"
              type="file"
              label={t(`${S}.files`)}
              helperText={t(`${S}.filesHint`)}
              disabled={closed}
              onChange={onPick}
              slotProps={{
                inputLabel: { shrink: true },
                htmlInput: { multiple: true, accept: "image/*,.pdf,.doc,.docx,.xls,.xlsx" },
              }}
            />
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {closed ? t(`${S}.done`) : t("common.cancel")}
          </Button>
          {!closed && (
            <Button type="submit" variant="contained" loading={save.isPending}>
              {t(`${S}.submit`)}
            </Button>
          )}
        </DialogActions>
      </form>
    </Dialog>
  );
}
