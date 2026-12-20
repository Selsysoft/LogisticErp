import { Alert, Button, Chip, Divider, Paper, Stack, Typography } from "@mui/material";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiBlobUrl, apiGet, apiRequest } from "../../api/client";
import { TOKENS } from "../../theme";
import { formatMoney, FormDialog, normalizeAmount, today, useCan } from "../finance/common";
import { formatDateTime } from "../operations/common";
import type { AssetRequestResponse } from "../selfservice/types";

type Action = "quote" | "approve" | "reject";

export const ASSET_REQUESTS_KEY = ["asset-requests", "open"] as const;

/**
 * Şoför Masası zimmet talepleri kuyruğu (sofor.md SFR-F07-003): bekleyen ve kesinti bildirilmiş
 * talepler. Filo Müdürü (FLEET_EDIT) kesinti bildirir, onaylar ya da reddeder; onay mevcut zimmet
 * kapanışını çalıştırır. Kesinti tutarı FINANCIAL_VIEW yoksa gizlidir.
 */
export function AssetRequestQueue() {
  const { t } = useTranslation();
  const canView = useCan("FLEET_VIEW");
  const canEdit = useCan("FLEET_EDIT");
  const client = useQueryClient();
  const [acting, setActing] = useState<{ request: AssetRequestResponse; action: Action } | null>(
    null,
  );
  const requests = useQuery({
    queryKey: ASSET_REQUESTS_KEY,
    queryFn: () => apiGet<AssetRequestResponse[]>("/fleet/asset-requests?open=true"),
    enabled: canView,
    refetchInterval: 60_000,
  });
  if (!canView || !requests.data || requests.data.length === 0) return null;

  const openFile = async (fileId: string) => {
    window.open(await apiBlobUrl(`/files/${fileId}/content`), "_blank", "noopener");
  };

  return (
    <Paper
      variant="outlined"
      sx={{
        p: 2,
        borderRadius: 2,
        borderTop: `${TOKENS.box.topLineWidth}px solid ${TOKENS.box.topLine.warning}`,
        boxShadow: TOKENS.box.shadow,
        bgcolor: "#ffffff",
      }}
    >
      <Typography variant="h6" component="h2" sx={{ mb: 1.25 }}>
        {t("chat.desk.assetRequests", { count: requests.data.length })}
      </Typography>
      <Stack divider={<Divider flexItem />} spacing={1}>
        {requests.data.map((request) => (
          <Stack
            key={request.id}
            direction={{ xs: "column", sm: "row" }}
            spacing={1}
            sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}
            data-testid="asset-request"
          >
            <Stack spacing={0.25} sx={{ minWidth: 0 }}>
              <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                <Typography sx={{ fontWeight: 600 }}>
                  {request.driverName} · {request.assetName}
                </Typography>
                <Chip size="small" label={t(`driverSelf.assets.kind.${request.kind}`)} />
                <Chip
                  size="small"
                  color={request.status === "QUOTED" ? "warning" : "default"}
                  label={t(`driverSelf.assets.requestStatus.${request.status}`)}
                />
                <Typography variant="body2" color="text.secondary">
                  {formatDateTime(request.createdAt)}
                </Typography>
              </Stack>
              {request.note && <Typography variant="body2">{request.note}</Typography>}
              {request.status === "QUOTED" && (
                <Typography variant="body2">
                  {request.deduction
                    ? t("chat.desk.quoted", { amount: formatMoney(request.deduction) })
                    : t("driverSelf.assets.noDeduction")}
                  {request.chargeDriver ? ` · ${t("chat.desk.charged")}` : ""}
                </Typography>
              )}
            </Stack>
            <Stack direction="row" spacing={0.75} sx={{ flexWrap: "wrap", flexShrink: 0 }}>
              {request.fileId && (
                <Button
                  size="small"
                  variant="outlined"
                  onClick={() => openFile(request.fileId as string)}
                >
                  {t("chat.desk.file")}
                </Button>
              )}
              {canEdit && (
                <>
                  {request.kind !== "RETURN" && (
                    <Button
                      size="small"
                      variant="outlined"
                      onClick={() => setActing({ request, action: "quote" })}
                    >
                      {t("chat.desk.quote")}
                    </Button>
                  )}
                  <Button
                    size="small"
                    variant="contained"
                    onClick={() => setActing({ request, action: "approve" })}
                  >
                    {t("chat.desk.approve")}
                  </Button>
                  <Button
                    size="small"
                    color="error"
                    onClick={() => setActing({ request, action: "reject" })}
                  >
                    {t("chat.desk.reject")}
                  </Button>
                </>
              )}
            </Stack>
          </Stack>
        ))}
      </Stack>
      {acting && (
        <FormDialog
          title={t(`chat.desk.${acting.action}Title`)}
          submitLabel={t(`chat.desk.${acting.action}`)}
          notice={() =>
            acting.action === "approve" && acting.request.kind !== "RETURN" ? (
              <Alert severity="info">{t("chat.desk.approveHint")}</Alert>
            ) : null
          }
          fields={fieldsFor(acting, t)}
          onClose={() => setActing(null)}
          onSaved={() => {
            setActing(null);
            void client.invalidateQueries({ queryKey: ASSET_REQUESTS_KEY });
          }}
          onSubmit={(values, flags) =>
            apiRequest(
              "POST",
              `/fleet/asset-requests/${acting.request.id}/${acting.action}`,
              bodyFor(acting.action, values, flags),
            )
          }
        />
      )}
    </Paper>
  );
}

function fieldsFor(
  acting: { request: AssetRequestResponse; action: Action },
  t: (key: string) => string,
) {
  if (acting.action === "quote") {
    return [
      { name: "amount", label: t("chat.desk.deduction"), type: "amount" as const },
      {
        name: "currency",
        label: t("chat.desk.currency"),
        type: "select" as const,
        defaultValue: "TRY",
        options: ["TRY", "EUR", "USD"].map((value) => ({ value, label: value })),
      },
      { name: "chargeDriver", label: t("chat.desk.chargeDriver"), type: "checkbox" as const },
      { name: "note", label: t("chat.desk.note") },
    ];
  }
  if (acting.action === "approve") {
    const outcomes =
      acting.request.kind === "RETURN" ? ["RETURNED"] : ["LOST", "SCRAPPED", "RETURNED"];
    return [
      {
        name: "outcome",
        label: t("chat.desk.outcome"),
        type: "select" as const,
        required: true,
        defaultValue: outcomes[0],
        options: outcomes.map((value) => ({
          value,
          label: t(`driverSelf.assets.status.${value}`),
        })),
      },
      {
        name: "date",
        label: t("chat.desk.date"),
        type: "date" as const,
        required: true,
        defaultValue: today(),
      },
      { name: "note", label: t("chat.desk.note") },
    ];
  }
  return [{ name: "note", label: t("chat.desk.note"), required: true }];
}

export function bodyFor(
  action: Action,
  values: Record<string, string>,
  flags: Record<string, boolean>,
) {
  if (action === "quote") {
    const amount = normalizeAmount(values.amount ?? "");
    return {
      deduction: amount ? { amount, currency: values.currency || "TRY" } : null,
      chargeDriver: Boolean(flags.chargeDriver),
      note: values.note || null,
    };
  }
  if (action === "approve") {
    return { outcome: values.outcome, date: values.date, note: values.note || null };
  }
  return { note: values.note };
}
