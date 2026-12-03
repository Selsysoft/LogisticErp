import { Box, Button, Chip, Paper, Stack, Typography } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { ReactNode, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { useDebouncedValue } from "../finance/fundApi";
import { OperationStatusChip, operationLines } from "../fleet/vehicleOperation";
import { VehicleOperation } from "../fleet/types";
import { ScoreButton } from "../fleet/score/ScoreBreakdownDialog";

/** `POST /fleet/assignment-suggestions` gövdesi (`AssignmentSuggestionRequest`). */
export interface AssignmentSuggestionRequest {
  from: string;
  to: string;
  origin: string | null;
  destination: string | null;
  weightKg: string | null;
  dangerousGoods: boolean;
  /** DA-19: seferin TR dışı ülkeleri; boşsa yurt içi. */
  countries?: string[];
}

interface SuggestionReason {
  subject: string;
  code: string;
  message: string;
}

/** Önerilen takım (`AssignmentSuggestionResponse`). */
export interface AssignmentSuggestion {
  vehicle: { id: string; plate: string } | null;
  trailer: { id: string; plate: string } | null;
  driver: { id: string; fullName: string } | null;
  eligible: boolean;
  readyTeam: boolean;
  reasons: SuggestionReason[] | null;
  note: string | null;
  operation: VehicleOperation | null;
  /** P10-B6: sürücü ve araç performans puanı; hesaplanmamışsa boş. */
  score?: number | null;
  vehicleScore?: number | null;
}

/** Önce uygun takımlar, sonra uygun olmayanlar; sunucu sırası kendi içinde korunur. */
export function orderSuggestions(list: AssignmentSuggestion[]) {
  return [...list.filter((s) => s.eligible), ...list.filter((s) => !s.eligible)];
}

/** İlk üç öneri varsayılan görünümdür. */
export const SUGGESTION_PREVIEW = 3;
const DEBOUNCE_MS = 500;

/**
 * Yeni sefer formunun yanındaki takım öneri paneli (P6-F4, 4.2): istek gövdesi (güzergâh + tarih + yük)
 * 500 ms sabit kalınca gider; ilk üç öneri, "tümünü göster", uygun olmayanlar nedenleriyle altta,
 * tek tıkla atama formu doldurur. Gövde null ise (alanlar eksik) istek atılmaz, ipucu gösterilir.
 */
export function AssignmentSuggestionPanel({
  request,
  chosenVehicleId,
  onAssign,
  embedded = false,
  hint,
}: {
  /** Atama penceresinde: çerçevesiz, tam genişlik, başlık küçük bölüm başlığı (2026-12-02). */
  embedded?: boolean;
  /** İstek yokken gösterilecek ipucu (varsayılan: yeni sefer formu ipucu). */
  hint?: string;
  request: AssignmentSuggestionRequest | null;
  chosenVehicleId: string | null;
  onAssign: (suggestion: AssignmentSuggestion) => void;
}) {
  const { t } = useTranslation();
  const [showAll, setShowAll] = useState(false);
  const body = useDebouncedValue(request, DEBOUNCE_MS);
  const suggestions = useQuery({
    queryKey: ["fleet", "assignment-suggestions", body],
    queryFn: () =>
      apiRequest<AssignmentSuggestion[]>("POST", "/fleet/assignment-suggestions", body),
    enabled: !!body,
  });
  const list = Array.isArray(suggestions.data) ? orderSuggestions(suggestions.data) : [];
  const visible = showAll ? list : list.slice(0, SUGGESTION_PREVIEW);
  const titleId = "oneri-panel-baslik";
  return (
    <Paper
      component="section"
      aria-labelledby={titleId}
      variant="outlined"
      sx={
        embedded
          ? { p: 0, border: 0, bgcolor: "transparent", width: "100%" }
          : { p: 2, width: { xs: "100%", md: 300 }, flexShrink: 0, alignSelf: "flex-start" }
      }
    >
      <Typography
        id={titleId}
        component="h3"
        variant="subtitle1"
        sx={
          embedded
            ? {
                mb: 1.5,
                fontSize: 12,
                fontWeight: 700,
                letterSpacing: ".04em",
                textTransform: "uppercase",
                color: "#64748b",
              }
            : { mb: 1 }
        }
      >
        {t("vehicleStatus.suggest.title")}
      </Typography>
      {!request && (
        <Typography variant="body2" color="text.secondary">
          {hint ?? t("vehicleStatus.suggest.hint")}
        </Typography>
      )}
      {request && suggestions.isError && <ErrorState error={suggestions.error} />}
      {request && suggestions.isFetching && !suggestions.data && (
        <Typography variant="body2" color="text.secondary" role="status">
          {t("vehicleStatus.suggest.loading")}
        </Typography>
      )}
      {request && suggestions.isSuccess && list.length === 0 && (
        <Typography variant="body2" color="text.secondary">
          {t("vehicleStatus.suggest.empty")}
        </Typography>
      )}
      {request && list.length > 0 && (
        <Stack component="ul" spacing={1} sx={{ listStyle: "none", m: 0, p: 0 }}>
          {visible.map((item, index) => (
            <SuggestionCard
              key={`${item.vehicle?.id ?? "x"}-${item.driver?.id ?? index}`}
              item={item}
              chosen={!!item.vehicle && item.vehicle.id === chosenVehicleId}
              onAssign={onAssign}
            />
          ))}
        </Stack>
      )}
      {request && list.length > SUGGESTION_PREVIEW && (
        <Button
          type="button"
          size="small"
          sx={{ mt: 1 }}
          aria-expanded={showAll}
          onClick={() => setShowAll((current) => !current)}
        >
          {showAll
            ? t("vehicleStatus.suggest.showLess")
            : t("vehicleStatus.suggest.showAll", { count: list.length })}
        </Button>
      )}
    </Paper>
  );
}

/** "Ad (puan)" biçimi: puan bağlantısı parantez içinde durur. */
function ScoreInline({ children }: { children: ReactNode }) {
  return (
    <Box component="span" sx={{ display: "inline-flex", alignItems: "baseline" }}>
      (<span>{children}</span>)
    </Box>
  );
}

function SuggestionCard({
  item,
  chosen,
  onAssign,
}: {
  item: AssignmentSuggestion;
  chosen: boolean;
  onAssign: (suggestion: AssignmentSuggestion) => void;
}) {
  const { t } = useTranslation();
  const lines = operationLines(item.operation, t);
  const plate = item.vehicle?.plate ?? "—";
  const reasons = item.reasons ?? [];
  return (
    <Box
      component="li"
      sx={{
        border: "1px solid #e2e8f0",
        borderLeft: chosen ? "3px solid" : "1px solid #e2e8f0",
        borderLeftColor: chosen ? "primary.main" : "#e2e8f0",
        borderRadius: "8px",
        p: 1.5,
        bgcolor: item.eligible ? (chosen ? "#f0f7ff" : "#fff") : "#f8fafc",
        opacity: item.eligible ? 1 : 0.85,
      }}
    >
      <Stack direction="row" spacing={1} useFlexGap sx={{ alignItems: "center", flexWrap: "wrap" }}>
        <Typography component="span" sx={{ fontWeight: 600 }}>
          {plate}
        </Typography>
        {item.vehicle && (
          <ScoreInline>
            <ScoreButton
              subject="VEHICLE"
              id={item.vehicle.id}
              name={plate}
              score={item.vehicleScore}
            />
          </ScoreInline>
        )}
        {item.readyTeam && (
          <Chip
            size="small"
            color="success"
            variant="outlined"
            label={t("vehicleStatus.suggest.readyTeam")}
          />
        )}
        {!item.eligible && (
          <Chip size="small" color="error" label={t("vehicleStatus.suggest.notEligible")} />
        )}
        <OperationStatusChip operation={item.operation} />
      </Stack>
      <Typography variant="body2" color="text.secondary">
        {[item.trailer && `${t("vehicleStatus.suggest.trailer")}: ${item.trailer.plate}`]
          .filter(Boolean)
          .join(" · ")}
        {item.driver && (
          <>
            {item.trailer ? " · " : ""}
            {`${t("vehicleStatus.suggest.driver")}: ${item.driver.fullName} `}
            <ScoreInline>
              <ScoreButton
                subject="DRIVER"
                id={item.driver.id}
                name={item.driver.fullName}
                score={item.score}
              />
            </ScoreInline>
          </>
        )}
      </Typography>
      {lines.length > 0 && (
        <Typography variant="caption" color="text.secondary" component="div">
          {lines.join(" · ")}
        </Typography>
      )}
      {item.note && (
        <Typography variant="caption" component="div">
          {item.note}
        </Typography>
      )}
      {reasons.length > 0 && (
        <Box
          component="ul"
          aria-label={t(
            item.eligible ? "vehicleStatus.suggest.warnings" : "vehicleStatus.suggest.reasons",
          )}
          sx={{ m: 0, mt: 0.5, pl: 2 }}
        >
          {reasons.map((reason) => (
            <Typography
              key={`${reason.subject}-${reason.code}-${reason.message}`}
              component="li"
              variant="caption"
              color={item.eligible ? "text.secondary" : "error.dark"}
            >
              {t(`vehicleStatus.suggest.subject.${reason.subject}`, {
                defaultValue: reason.subject,
              })}
              : {reason.message}
            </Typography>
          ))}
        </Box>
      )}
      {item.eligible && item.vehicle && (
        <Button
          type="button"
          size="small"
          variant={chosen ? "outlined" : "contained"}
          disabled={chosen}
          disableRipple
          disableElevation
          sx={{ mt: 1, textTransform: "none", borderRadius: "6px", boxShadow: "none" }}
          aria-label={t("vehicleStatus.suggest.assignLabel", { plate })}
          onClick={() => onAssign(item)}
        >
          {chosen ? t("vehicleStatus.suggest.chosen") : t("vehicleStatus.suggest.assign")}
        </Button>
      )}
    </Box>
  );
}
