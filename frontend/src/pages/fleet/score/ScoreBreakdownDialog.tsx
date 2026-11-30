import {
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Link,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Typography,
} from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet } from "../../../api/client";
import { formatAmount, formatDate, QueryState } from "../../finance/common";
import { PerformanceScore, ScoreSubject } from "../types";

const S = "fleet.score";

const PATH: Record<ScoreSubject, string> = { DRIVER: "drivers", VEHICLE: "vehicles" };

export function useScore(subject: ScoreSubject, id: string, enabled = true) {
  return useQuery({
    queryKey: ["fleet", "score", subject, id],
    queryFn: () => apiGet<PerformanceScore>(`/fleet/${PATH[subject]}/${id}/score`),
    enabled,
  });
}

/** Puan bağlantısı: tıklanınca bileşen dökümü açılır; puan yoksa "—" yine dökümü açar. */
export function ScoreButton({
  subject,
  id,
  name,
  score,
}: {
  subject: ScoreSubject;
  id: string;
  name: string;
  score: number | null | undefined;
}) {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);
  return (
    <>
      <Link
        component="button"
        type="button"
        aria-label={t(`${S}.open`, { name })}
        onClick={() => setOpen(true)}
        sx={{ fontVariantNumeric: "tabular-nums" }}
      >
        {score == null ? "—" : formatAmount(score)}
      </Link>
      {open && (
        <ScoreBreakdownDialog
          subject={subject}
          id={id}
          name={name}
          onClose={() => setOpen(false)}
        />
      )}
    </>
  );
}

/** Bileşen dökümü: ham değer, alt puan, ayardaki ve etkin ağırlık; verisi olmayan "veri yok". */
export function ScoreBreakdownDialog({
  subject,
  id,
  name,
  onClose,
}: {
  subject: ScoreSubject;
  id: string;
  name: string;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const titleId = useId();
  const score = useScore(subject, id);
  const data = score.data;
  return (
    <Dialog open onClose={onClose} aria-labelledby={titleId} fullWidth maxWidth="md">
      <DialogTitle id={titleId}>{t(`${S}.dialogTitle`, { name })}</DialogTitle>
      <DialogContent>
        <QueryState isPending={score.isPending} error={score.error} />
        {data && (
          <Stack spacing={1.5}>
            <Typography variant="body2" color="text.secondary">
              {t(`${S}.period`, {
                from: formatDate(data.periodFrom),
                to: formatDate(data.periodTo),
              })}
            </Typography>
            <Typography component="p" sx={{ fontWeight: 600 }}>
              {data.score == null
                ? t(`${S}.noScore`)
                : `${t(`${S}.total`)}: ${formatAmount(data.score)}`}
            </Typography>
            <TableContainer role="region" aria-labelledby={titleId} tabIndex={0}>
              <Table size="small" aria-labelledby={titleId}>
                <TableHead>
                  <TableRow>
                    <TableCell>{t(`${S}.field.component`)}</TableCell>
                    <TableCell>{t(`${S}.field.raw`)}</TableCell>
                    <TableCell align="right">{t(`${S}.field.subScore`)}</TableCell>
                    <TableCell align="right">{t(`${S}.field.weight`)}</TableCell>
                    <TableCell align="right">{t(`${S}.field.effectiveWeight`)}</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {data.components.map((row) => (
                    <TableRow key={row.component}>
                      <TableCell>{t(`${S}.component.${row.component}`)}</TableCell>
                      <TableCell>{row.noData ? t(`${S}.noData`) : row.rawValue}</TableCell>
                      <TableCell align="right">
                        {row.subScore == null ? "—" : formatAmount(row.subScore)}
                      </TableCell>
                      <TableCell align="right">{row.weight}</TableCell>
                      <TableCell align="right">%{formatAmount(row.effectiveWeight)}</TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TableContainer>
            <Typography variant="body2" color="text.secondary">
              {t(`${S}.neutralNote`)}
            </Typography>
          </Stack>
        )}
      </DialogContent>
      <DialogActions>
        <Button type="button" onClick={onClose}>
          {t(`${S}.close`)}
        </Button>
      </DialogActions>
    </Dialog>
  );
}
