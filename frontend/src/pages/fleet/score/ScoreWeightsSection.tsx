import { Alert, Box, Button, Stack, TextField, Typography } from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../../api/client";
import { ErrorState } from "../../../components/ErrorState";
import { QueryState } from "../../finance/common";
import { ScoreRecalculation, ScoreSubject, ScoreWeight } from "../types";

const S = "fleet.score";
const KEY = ["fleet", "score", "weights"];

/**
 * Performans puanı bileşen ağırlıkları (firma ayarı, P10-B6). Kayıt puanları hemen yeniden hesaplar;
 * "Yeniden hesapla" gece işini beklemeden yeniler. Düzenleme yalnız FLEET_EDIT ile.
 */
export function ScoreWeightsSection({ canEdit }: { canEdit: boolean }) {
  const { t } = useTranslation();
  const weights = useQuery({
    queryKey: KEY,
    queryFn: () => apiGet<ScoreWeight[]>("/fleet/performance-score/weights"),
  });
  return (
    <Box>
      <Typography variant="subtitle1" component="h3" sx={{ mb: 1 }}>
        {t(`${S}.weights.title`)}
      </Typography>
      <QueryState isPending={weights.isPending} error={weights.error} />
      {weights.data && <WeightsForm rows={weights.data} canEdit={canEdit} />}
    </Box>
  );
}

function WeightsForm({ rows, canEdit }: { rows: ScoreWeight[]; canEdit: boolean }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const [values, setValues] = useState<Record<string, string>>(() =>
    Object.fromEntries(rows.map((row) => [row.component, String(row.weight)])),
  );
  const [notice, setNotice] = useState<string | null>(null);
  const invalid = rows.filter((row) => !/^(100|[1-9]?\d)$/.test(values[row.component] ?? ""));
  const [touched, setTouched] = useState(false);

  const refresh = () => {
    void client.invalidateQueries({ queryKey: ["fleet"] });
  };
  const save = useMutation({
    mutationFn: () =>
      apiRequest<ScoreWeight[]>("PUT", "/fleet/performance-score/weights", {
        weights: rows.map((row) => ({
          component: row.component,
          weight: Number(values[row.component]),
        })),
      }),
    onSuccess: () => {
      setNotice(t(`${S}.weights.saved`));
      refresh();
    },
  });
  const recalculate = useMutation({
    mutationFn: () =>
      apiRequest<ScoreRecalculation>("POST", "/fleet/performance-score/recalculate"),
    onSuccess: (result) => {
      setNotice(
        t(`${S}.weights.recalculated`, { drivers: result.drivers, vehicles: result.vehicles }),
      );
      refresh();
    },
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    setNotice(null);
    if (invalid.length > 0) {
      document.getElementById(`score-weight-${invalid[0].component}`)?.focus();
      return;
    }
    save.mutate();
  };

  const group = (subject: ScoreSubject, label: string) => (
    <Box component="fieldset" sx={{ border: 0, p: 0, m: 0 }}>
      <Typography component="legend" variant="subtitle2" sx={{ mb: 1 }}>
        {label}
      </Typography>
      <Stack direction="row" useFlexGap spacing={1.5} sx={{ flexWrap: "wrap" }}>
        {rows
          .filter((row) => row.subjectType === subject)
          .map((row) => {
            const error = touched && invalid.includes(row);
            return (
              <TextField
                key={row.component}
                id={`score-weight-${row.component}`}
                label={t(`${S}.component.${row.component}`)}
                value={values[row.component] ?? ""}
                disabled={!canEdit}
                error={error}
                helperText={error ? t(`${S}.weights.invalid`) : undefined}
                onChange={(event) =>
                  setValues((current) => ({ ...current, [row.component]: event.target.value }))
                }
                slotProps={{ htmlInput: { inputMode: "numeric", pattern: "[0-9]*" } }}
                sx={{ width: { xs: "100%", sm: 200 } }}
              />
            );
          })}
      </Stack>
    </Box>
  );

  return (
    <form onSubmit={submit} noValidate>
      <Stack spacing={2}>
        <Typography variant="body2" color="text.secondary">
          {t(`${S}.weights.hint`)}
        </Typography>
        {save.isError && <ErrorState error={save.error} />}
        {recalculate.isError && <ErrorState error={recalculate.error} />}
        {notice && (
          <Alert severity="success" role="status">
            {notice}
          </Alert>
        )}
        {group("DRIVER", t(`${S}.weights.driver`))}
        {group("VEHICLE", t(`${S}.weights.vehicle`))}
        {canEdit && (
          <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
            <Button type="submit" variant="contained" loading={save.isPending}>
              {t(`${S}.weights.save`)}
            </Button>
            <Button
              type="button"
              variant="outlined"
              loading={recalculate.isPending}
              onClick={() => {
                setNotice(null);
                recalculate.mutate();
              }}
            >
              {t(`${S}.weights.recalculate`)}
            </Button>
          </Stack>
        )}
      </Stack>
    </form>
  );
}
