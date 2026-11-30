import { Alert, Box, Button, Stack, TextField, Typography } from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../../api/client";
import { ErrorState } from "../../../components/ErrorState";
import { QueryState } from "../../finance/common";
import { ScoreThresholds } from "../types";

const S = "fleet.score.thresholds";
const KEY = ["fleet", "score", "thresholds"];
const PATH = "/fleet/performance-score/thresholds";

type Field = keyof ScoreThresholds;

/** Alan, izinli aralık (sunucudaki 422 aralığıyla aynı) ve ondalık izni. */
const FIELDS: { name: Field; min: number; max: number; decimal?: boolean }[] = [
  { name: "tripTarget", min: 1, max: 1000 },
  { name: "longHaulKm", min: 1, max: 20000 },
  { name: "documentPenalty", min: 0, max: 100 },
  { name: "incidentPenalty", min: 0, max: 100 },
  { name: "ageZeroYears", min: 1, max: 100 },
  { name: "fuelZeroPercent", min: 1, max: 500 },
  { name: "repairZeroTlPerKm", min: 0, max: 1000, decimal: true },
];

function parse(raw: string, decimal: boolean): number | null {
  const text = raw.trim().replace(",", ".");
  const pattern = decimal ? /^\d+(\.\d{1,2})?$/ : /^\d+$/;
  return pattern.test(text) ? Number(text) : null;
}

function valid(field: (typeof FIELDS)[number], raw: string): boolean {
  const value = parse(raw, field.decimal === true);
  if (value === null) return false;
  // Onarım eşiği sıfır olamaz (0 < TL/km ≤ 1000); diğerleri kapalı aralık.
  return field.decimal
    ? value > field.min && value <= field.max
    : value >= field.min && value <= field.max;
}

/**
 * Performans puanı eşikleri (firma ayarı, D-27): sefer hedefi, uzun yol km'si, belge/olay cezası,
 * sıfır yaş, yakıt ve onarım sıfır eşikleri. Kayıt puanları hemen yeniden hesaplar.
 */
export function ScoreThresholdsSection({ canEdit }: { canEdit: boolean }) {
  const { t } = useTranslation();
  const thresholds = useQuery({ queryKey: KEY, queryFn: () => apiGet<ScoreThresholds>(PATH) });
  return (
    <Box>
      <Typography variant="subtitle1" component="h3" sx={{ mb: 1 }}>
        {t(`${S}.title`)}
      </Typography>
      <QueryState isPending={thresholds.isPending} error={thresholds.error} />
      {thresholds.data && <ThresholdsForm current={thresholds.data} canEdit={canEdit} />}
    </Box>
  );
}

function ThresholdsForm({ current, canEdit }: { current: ScoreThresholds; canEdit: boolean }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const [values, setValues] = useState<Record<Field, string>>(
    () =>
      Object.fromEntries(FIELDS.map((f) => [f.name, String(current[f.name])])) as Record<
        Field,
        string
      >,
  );
  const [touched, setTouched] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const invalid = FIELDS.filter((f) => !valid(f, values[f.name]));

  const save = useMutation({
    mutationFn: () =>
      apiRequest<ScoreThresholds>(
        "PUT",
        PATH,
        // Gönderimden önce tüm alanlar doğrulandı; parse burada boş dönmez.
        Object.fromEntries(
          FIELDS.map((f) => [f.name, parse(values[f.name], f.decimal === true) ?? 0]),
        ),
      ),
    onSuccess: () => {
      setNotice(t(`${S}.saved`));
      void client.invalidateQueries({ queryKey: ["fleet"] });
    },
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    setNotice(null);
    if (invalid.length > 0) {
      document.getElementById(`score-threshold-${invalid[0].name}`)?.focus();
      return;
    }
    save.mutate();
  };

  return (
    <form onSubmit={submit} noValidate>
      <Stack spacing={2}>
        <Typography variant="body2" color="text.secondary">
          {t(`${S}.hint`)}
        </Typography>
        {save.isError && <ErrorState error={save.error} />}
        {notice && (
          <Alert severity="success" role="status">
            {notice}
          </Alert>
        )}
        <Stack direction="row" useFlexGap spacing={1.5} sx={{ flexWrap: "wrap" }}>
          {FIELDS.map((f) => {
            const error = touched && invalid.includes(f);
            return (
              <TextField
                key={f.name}
                id={`score-threshold-${f.name}`}
                label={t(`${S}.field.${f.name}`)}
                value={values[f.name]}
                disabled={!canEdit}
                error={error}
                helperText={
                  error ? t(`${S}.invalid`, { min: f.min, max: f.max }) : t(`${S}.help.${f.name}`)
                }
                onChange={(event) =>
                  setValues((prev) => ({ ...prev, [f.name]: event.target.value }))
                }
                slotProps={{ htmlInput: { inputMode: f.decimal ? "decimal" : "numeric" } }}
                sx={{ width: { xs: "100%", sm: 240 } }}
              />
            );
          })}
        </Stack>
        {canEdit && (
          <Box>
            <Button type="submit" variant="contained" loading={save.isPending}>
              {t(`${S}.save`)}
            </Button>
          </Box>
        )}
      </Stack>
    </form>
  );
}
