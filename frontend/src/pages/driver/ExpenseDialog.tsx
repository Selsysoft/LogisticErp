import {
  Alert,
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
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { today } from "../finance/common";
import { shrinkImage, useDriverQueue } from "./driverQueue";
import { ExpenseKind, MyExpense } from "./types";

const TOUCH = { minHeight: 56 };
export const EXPENSE_KINDS: ExpenseKind[] = ["FUEL", "TOLL", "PER_DIEM", "OTHER"];
export const CURRENCIES = ["TRY", "USD", "EUR", "RUB", "AZN", "GEL"];
export const AMOUNT = /^\d+([.,]\d{1,2})?$/;

const MAX_EXPENSE_IMAGES = 6;

/**
 * Masraf formu: en çok 6 fiş dosyası, JPEG/PNG/PDF (SFR-021, A-2). `resubmit` verilirse reddedilen masrafın
 * alanlarıyla dolar ve yeni kayıt olarak yeniden gönderilir (SFR-022).
 */
export function ExpenseDialog({
  tripId,
  resubmit,
  onClose,
}: {
  tripId: string;
  resubmit?: MyExpense;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const enqueue = useDriverQueue((state) => state.enqueue);
  const [kind, setKind] = useState<ExpenseKind>(resubmit?.kind ?? "FUEL");
  const [amount, setAmount] = useState(resubmit ? String(resubmit.money.amount) : "");
  const [currency, setCurrency] = useState(resubmit?.money.currency ?? "TRY");
  const [date, setDate] = useState(resubmit?.date ?? today());
  const [description, setDescription] = useState(resubmit?.description ?? "");
  const [images, setImages] = useState<File[]>([]);
  const [error, setError] = useState<string | null>(null);

  const addImages = (picked: FileList | null) => {
    const next = [...images, ...Array.from(picked ?? [])];
    if (next.length > MAX_EXPENSE_IMAGES) {
      setError(t("driver.expense.tooMany"));
    }
    setImages(next.slice(0, MAX_EXPENSE_IMAGES));
  };
  const [saving, setSaving] = useState(false);

  const save = async () => {
    if (!AMOUNT.test(amount.trim())) {
      setError(t("driver.expense.amountInvalid"));
      return;
    }
    setSaving(true);
    setError(null);
    try {
      const files: Record<string, Blob> = {};
      for (const [index, image] of images.entries()) {
        // PDF olduğu gibi gider (A-2); görsel küçültülür.
        files[index === 0 ? "receipt" : `receipt#${index + 1}`] =
          image.type === "application/pdf" ? image : await shrinkImage(image);
      }
      await enqueue({
        kind: "EXPENSE",
        tripId,
        label: resubmit ? t("driver.expense.resubmitTitle") : t("driver.action.addExpense"),
        fields: {
          kind,
          amount: amount.trim().replace(",", "."),
          currency,
          date,
          description: description.trim(),
          resubmitOf: resubmit?.id ?? "",
        },
        files,
      });
      onClose();
    } catch (cause) {
      setError((cause as Error).message);
      setSaving(false);
    }
  };

  return (
    <Dialog open fullScreen onClose={saving ? undefined : onClose}>
      <DialogTitle>
        {resubmit ? t("driver.expense.resubmitTitle") : t("driver.action.addExpense")}
      </DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ pt: 1 }}>
          {error && <Alert severity="error">{error}</Alert>}
          {resubmit && <Alert severity="info">{t("driver.expense.resubmitNote")}</Alert>}
          {resubmit?.reviewNote && <Alert severity="warning">{resubmit.reviewNote}</Alert>}
          <TextField
            select
            label={t("driver.expense.kind")}
            value={kind}
            onChange={(event) => setKind(event.target.value as ExpenseKind)}
          >
            {EXPENSE_KINDS.map((value) => (
              <MenuItem key={value} value={value}>
                {t(`driver.expenseKind.${value}`)}
              </MenuItem>
            ))}
          </TextField>
          <Stack direction="row" spacing={1}>
            <TextField
              required
              fullWidth
              label={t("driver.expense.amount")}
              value={amount}
              onChange={(event) => setAmount(event.target.value)}
              slotProps={{ htmlInput: { inputMode: "decimal" } }}
            />
            <TextField
              select
              label={t("driver.expense.currency")}
              value={currency}
              onChange={(event) => setCurrency(event.target.value)}
              sx={{ minWidth: 100 }}
            >
              {CURRENCIES.map((value) => (
                <MenuItem key={value} value={value}>
                  {value}
                </MenuItem>
              ))}
            </TextField>
          </Stack>
          <TextField
            type="date"
            label={t("driver.expense.date")}
            value={date}
            onChange={(event) => setDate(event.target.value)}
            slotProps={{ inputLabel: { shrink: true } }}
          />
          <Stack spacing={1}>
            <Typography variant="body2">
              {t("driver.expense.images", { count: images.length })}
            </Typography>
            {images.map((image, index) => (
              <Stack
                key={`${image.name}-${index}`}
                direction="row"
                sx={{ alignItems: "center", justifyContent: "space-between" }}
              >
                <Typography variant="body2" noWrap>
                  {t("driver.expense.image", { n: index + 1 })} · {image.name}
                </Typography>
                <Button
                  size="small"
                  onClick={() => setImages(images.filter((_, other) => other !== index))}
                >
                  {t("driver.expense.removeImage")}
                </Button>
              </Stack>
            ))}
            {images.length < MAX_EXPENSE_IMAGES && (
              <Button component="label" variant="outlined" sx={TOUCH}>
                {t("driver.expense.addImage")}
                <input
                  hidden
                  type="file"
                  accept="image/jpeg,image/png,application/pdf"
                  multiple
                  data-testid="expense-images"
                  onChange={(event) => {
                    addImages(event.target.files);
                    event.target.value = "";
                  }}
                />
              </Button>
            )}
          </Stack>
          <TextField
            label={t("driver.expense.description")}
            value={description}
            onChange={(event) => setDescription(event.target.value)}
          />
          <Alert severity="info">{t("driver.expense.note")}</Alert>
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button disabled={saving} onClick={onClose} sx={TOUCH}>
          {t("common.cancel")}
        </Button>
        <Button variant="contained" disabled={saving} onClick={() => void save()} sx={TOUCH}>
          {t("common.save")}
        </Button>
      </DialogActions>
    </Dialog>
  );
}
