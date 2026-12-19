import { Alert, Button, Stack, Typography } from "@mui/material";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { ApiError, apiGet, apiRequest } from "../../api/client";
import { ConfirmDialog, FormDialog, useCan } from "../finance/common";

/**
 * Sürücü kaydını giriş yapacağı hesaba bağlar; sürücü uygulaması bu bağla çalışır. Şoför hesabı izni
 * olan (Filo Müdürü, patron) karttan yalnız sürücü rollü hesap açar ve kapatır (sofor.md SFR-005).
 */
export function DriverUserSection({ driverId }: { driverId: string }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const canManageAccount = useCan("DRIVER_ACCOUNT_MANAGE");
  const [editing, setEditing] = useState(false);
  const [opening, setOpening] = useState(false);
  const [closing, setClosing] = useState(false);
  const [closeError, setCloseError] = useState<string | null>(null);
  const key = ["fleet", "driver-user", driverId];
  const link = useQuery({
    queryKey: key,
    queryFn: () => apiGet<{ email: string | null }>(`/fleet/drivers/${driverId}/user`),
  });
  const linked = !!link.data?.email;
  const refresh = () => void client.invalidateQueries({ queryKey: key });

  const close = async () => {
    setCloseError(null);
    try {
      await apiRequest("DELETE", `/fleet/drivers/${driverId}/account`);
      setClosing(false);
      refresh();
    } catch (error) {
      setCloseError(error instanceof ApiError ? error.message : String(error));
    }
  };

  return (
    <Stack spacing={1}>
      <Stack direction="row" spacing={2} sx={{ alignItems: "center", flexWrap: "wrap" }}>
        <Typography>
          {t("driver.link.label")}: {link.data?.email ?? t("driver.link.none")}
        </Typography>
        {canManageAccount && link.isSuccess && !linked && (
          <Button size="small" variant="outlined" onClick={() => setOpening(true)}>
            {t("driver.account.open")}
          </Button>
        )}
        {canManageAccount && linked && (
          <Button size="small" color="error" onClick={() => setClosing(true)}>
            {t("driver.account.close")}
          </Button>
        )}
        {canEdit && (
          <Button size="small" onClick={() => setEditing(true)}>
            {t("common.edit")}
          </Button>
        )}
      </Stack>
      {editing && (
        <FormDialog
          title={t("driver.link.label")}
          fields={[
            {
              name: "email",
              label: t("driver.link.email"),
              helperText: t("driver.link.help"),
              defaultValue: link.data?.email ?? "",
            },
          ]}
          onClose={() => setEditing(false)}
          onSaved={() => {
            setEditing(false);
            refresh();
          }}
          onSubmit={(values) =>
            apiRequest("PUT", `/fleet/drivers/${driverId}/user`, { email: values.email || null })
          }
        />
      )}
      {opening && (
        <FormDialog
          title={t("driver.account.openTitle")}
          submitLabel={t("driver.account.openSubmit")}
          fields={[
            {
              name: "email",
              label: t("driver.link.email"),
              helperText: t("driver.account.openHelp"),
              required: true,
            },
          ]}
          onClose={() => setOpening(false)}
          onSaved={() => {
            setOpening(false);
            refresh();
          }}
          onSubmit={(values) =>
            apiRequest("POST", `/fleet/drivers/${driverId}/account`, { email: values.email })
          }
        />
      )}
      <ConfirmDialog
        open={closing}
        title={t("driver.account.closeTitle")}
        confirmLabel={t("driver.account.close")}
        cancelLabel={t("common.cancel")}
        onConfirm={() => void close()}
        onCancel={() => {
          setClosing(false);
          setCloseError(null);
        }}
      >
        <Typography>{t("driver.account.closeBody", { email: link.data?.email ?? "" })}</Typography>
        {closeError && (
          <Alert severity="error" sx={{ mt: 2 }}>
            {closeError}
          </Alert>
        )}
      </ConfirmDialog>
    </Stack>
  );
}
