import { Box, ToggleButton, Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";

/** Adresteki sıralama anahtarı: `?sira=sorun` → sunucu `sort=issue`. */
export const ISSUE_SORT_KEY = "sira";
export const ISSUE_SORT_VALUE = "sorun";

/** Liste sorgusuna eklenecek sunucu sıralaması (etkin değilse `fallback`). */
export function useIssueSort(fallback: string) {
  const [params] = useSearchParams();
  const active = params.get(ISSUE_SORT_KEY) === ISSUE_SORT_VALUE;
  return { active, sort: active ? "issue" : fallback };
}

/** "Sorunluları öne getir" düğmesi; durum URL'de saklanır, sıralamayı sunucu yapar. */
export function SortIssueToggle() {
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const active = params.get(ISSUE_SORT_KEY) === ISSUE_SORT_VALUE;
  const toggle = () =>
    setParams(
      (previous) => {
        const next = new URLSearchParams(previous);
        if (active) next.delete(ISSUE_SORT_KEY);
        else next.set(ISSUE_SORT_KEY, ISSUE_SORT_VALUE);
        next.delete("sayfa");
        return next;
      },
      { replace: true },
    );
  return (
    <Box sx={{ display: "flex", alignItems: "center", gap: 1, flexWrap: "wrap" }}>
      <ToggleButton
        value="issue"
        size="small"
        selected={active}
        aria-pressed={active}
        onChange={toggle}
      >
        {t("alerts.sort.issue")}
      </ToggleButton>
      {active && (
        <Typography variant="caption" color="text.secondary" role="note">
          {t("alerts.sort.info")}
        </Typography>
      )}
    </Box>
  );
}
