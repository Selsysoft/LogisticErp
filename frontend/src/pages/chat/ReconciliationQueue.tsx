import { Alert, Button, Chip, Paper, Stack, Typography } from "@mui/material";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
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
    <Paper variant="outlined" sx={{ p: 2 }}>
      <Typography variant="h6" component="h2" sx={{ mb: 1 }}>
        {t("chat.desk.reconciliations", { count: open.data.length })}
      </Typography>
      {notice && (
        <Alert severity="success" onClose={() => setNotice(null)} sx={{ mb: 1 }}>
          {notice}
        </Alert>
      )}
      <Stack spacing={1.5}>
        {open.data.map((row) => (
          <Stack key={row.driverId} spacing={0.5} data-testid="reconciliation">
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
            {row.state === "DISPUTED" && canEdit && (
              <Button
                size="small"
                sx={{ alignSelf: "flex-start" }}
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
