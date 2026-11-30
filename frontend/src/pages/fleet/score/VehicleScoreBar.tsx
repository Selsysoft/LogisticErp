import { Button, Stack, Typography } from "@mui/material";
import { useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiRequest } from "../../../api/client";
import { FormDialog, formatAmount, formatDate, today } from "../../finance/common";
import { Vehicle } from "../types";
import { ScoreBreakdownDialog, useScore } from "./ScoreBreakdownDialog";

const S = "fleet.score";

/** Kendi aracı mı (taşeron/piyasa aracı puanlanmaz). */
export function isOwnVehicle(vehicle: Vehicle) {
  return vehicle.ownership !== "SUBCONTRACTED" && !vehicle.carrierAccountId;
}

/**
 * Araç kartında performans puanı (tıklanınca döküm) ve elle fiziki durum değerlendirmesi (1–5 +
 * tarih, P10-B6). Yalnız firmanın kendi araçlarında görünür.
 */
export function VehicleScoreBar({ vehicle, canEdit }: { vehicle: Vehicle; canEdit: boolean }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const [breakdown, setBreakdown] = useState(false);
  const [editing, setEditing] = useState(false);
  const score = useScore("VEHICLE", vehicle.id);
  const value = score.data?.score;
  return (
    <Stack
      direction="row"
      spacing={1}
      useFlexGap
      sx={{ alignItems: "center", flexWrap: "wrap", mb: 1 }}
    >
      <Button
        size="small"
        variant="text"
        aria-label={t(`${S}.open`, { name: vehicle.plate })}
        onClick={() => setBreakdown(true)}
      >
        {`${t(`${S}.title`)}: ${value == null ? "—" : formatAmount(value)}`}
      </Button>
      <Typography variant="body2" color="text.secondary">
        {`${t(`${S}.condition.label`)}: `}
        {vehicle.conditionRating && vehicle.conditionRatedOn
          ? t(`${S}.condition.value`, {
              rating: vehicle.conditionRating,
              date: formatDate(vehicle.conditionRatedOn),
            })
          : t(`${S}.condition.none`)}
      </Typography>
      {canEdit && (
        <Button size="small" variant="outlined" onClick={() => setEditing(true)}>
          {t(`${S}.condition.edit`)}
        </Button>
      )}
      {breakdown && (
        <ScoreBreakdownDialog
          subject="VEHICLE"
          id={vehicle.id}
          name={vehicle.plate}
          onClose={() => setBreakdown(false)}
        />
      )}
      {editing && (
        <FormDialog
          title={t(`${S}.condition.edit`)}
          fields={[
            {
              name: "rating",
              label: t(`${S}.condition.rating`),
              type: "select",
              defaultValue: vehicle.conditionRating ? String(vehicle.conditionRating) : "",
              options: [
                { value: "", label: t(`${S}.condition.clear`) },
                ...[1, 2, 3, 4, 5].map((n) => ({ value: String(n), label: String(n) })),
              ],
            },
            {
              name: "ratedOn",
              label: t(`${S}.condition.ratedOn`),
              type: "date",
              defaultValue: vehicle.conditionRatedOn ?? today(),
            },
          ]}
          onClose={() => setEditing(false)}
          onSubmit={(values) =>
            apiRequest("PUT", `/fleet/vehicles/${vehicle.id}/condition`, {
              rating: values.rating ? Number(values.rating) : null,
              ratedOn: values.rating ? values.ratedOn : null,
            })
          }
          onSaved={() => {
            setEditing(false);
            void client.invalidateQueries({ queryKey: ["fleet"] });
          }}
        />
      )}
    </Stack>
  );
}
