import { Alert, Button, Chip, Divider, Paper, Stack, Typography } from "@mui/material";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
import { TOKENS } from "../../theme";
import { FormDialog, useCan } from "../finance/common";
import { formatDateTime } from "../operations/common";
import type { DriverReconciliation } from "../selfservice/types";

export const RECONCILIATIONS_KEY = ["reconciliations", "open"] as const;

/** Ofisin mutabakat isteği (FLEET_EDIT). İtirazdan sonra düzeltme ters kayıtla yapılır, sonra yeniden istenir. */
export function RequestReconciliationDialog({
  driverId,
  onClose,
  onSent,
}: {
  driverId: string;
  onClose: () => void;
  onSent: () => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  return (
    <FormDialog
      title={t("chat.desk.reconciliationTitle")}
      submitLabel={t("chat.desk.reconciliationSubmit")}
      fields={[
        {
          name: "note",
          label: t("chat.desk.reconciliationNote"),
          helperText: t("chat.desk.reconciliationHelp"),
        },
      ]}
      onClose={onClose}
      onSaved={() => {
        void client.invalidateQueries({ queryKey: RECONCILIATIONS_KEY });
        onSent();
      }}
      onSubmit={(values) =>
        apiRequest<DriverReconciliation>("POST", `/fleet/drivers/${driverId}/reconciliation`, {
          note: values.note?.trim() || null,
        })
      }
    />
  );
}

/**
 * Şoför Masası ayrılış mutabakatı kuyruğu (sofor.md SFR-F11): yanıt bekleyen ve itiraz edilen
 * mutabakatlar. İtirazda gerekçe görünür; düzeltmeden sonra yeniden istenir.
 */
export function ReconciliationQueue() {
  const { t } = useTranslation();
  const canView = useCan("FLEET_VIEW");
  const canEdit = useCan("FLEET_EDIT");
  const [again, setAgain] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const open = useQuery({
    queryKey: RECONCILIATIONS_KEY,
    queryFn: () => apiGet<DriverReconciliation[]>("/fleet/reconciliations"),
    enabled: canView,
    refetchInterval: 60_000,
  });
  if (!canView || !open.data || open.data.length === 0) return null;

  return (
    <Paper
      variant="outlined"
      sx={{
        p: 2,
        borderRadius: 2,
        borderTop: `${TOKENS.box.topLineWidth}px solid ${TOKENS.box.topLine.info}`,
        boxShadow: TOKENS.box.shadow,
        bgcolor: "#ffffff",
      }}
    >
      <Typography variant="h6" component="h2" sx={{ mb: 1.25 }}>
        {t("chat.desk.reconciliations", { count: open.data.length })}
      </Typography>
      {notice && (
        <Alert severity="success" onClose={() => setNotice(null)} sx={{ mb: 1 }}>
          {notice}
        </Alert>
      )}
      <Stack divider={<Divider flexItem />} spacing={1}>
        {open.data.map((row) => (
          <Stack
            key={row.driverId}
            direction={{ xs: "column", sm: "row" }}
            spacing={1}
            sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}
            data-testid="reconciliation"
          >
            <Stack spacing={0.25} sx={{ minWidth: 0 }}>
              <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                <Typography sx={{ fontWeight: 600 }}>{row.driverName}</Typography>
                <Chip
                  size="small"
                  color={row.state === "DISPUTED" ? "warning" : "default"}
                  label={t(`chat.desk.reconciliationState.${row.state}`)}
                />
                {row.at && <Chip size="small" label={formatDateTime(row.at)} />}
              </Stack>
              {row.state === "DISPUTED" && row.note && (
                <Typography variant="body2">{row.note}</Typography>
              )}
            </Stack>
            {row.state === "DISPUTED" && canEdit && (
              <Button
                size="small"
                variant="outlined"
                sx={{ alignSelf: { xs: "flex-start", sm: "center" }, flexShrink: 0 }}
                onClick={() => setAgain(row.driverId)}
              >
                {t("chat.desk.reconciliationRequestAgain")}
              </Button>
            )}
          </Stack>
        ))}
      </Stack>
      {again && (
        <RequestReconciliationDialog
          driverId={again}
          onClose={() => setAgain(null)}
          onSent={() => {
            setAgain(null);
            setNotice(t("chat.desk.reconciliationSent"));
          }}
        />
      )}
    </Paper>
  );
}
