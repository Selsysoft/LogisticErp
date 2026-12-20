import {
  Alert,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  List,
  ListItem,
  ListItemText,
  Stack,
  Typography,
} from "@mui/material";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { ApiError, apiRequest } from "../../api/client";
import { useCan } from "../finance/common";

/** Şema `DriverBulkAccountCreated`. */
export interface DriverBulkAccountCreated {
  driverId: string;
  driverName: string;
  username: string;
}

/** Şema `DriverBulkAccountSkipped`. */
export interface DriverBulkAccountSkipped {
  driverId: string;
  driverName: string;
  code: string;
  message: string;
}

/** Şema `DriverBulkAccountResult`. */
export interface DriverBulkAccountResult {
  created: DriverBulkAccountCreated[];
  skipped: DriverBulkAccountSkipped[];
}

/**
 * Toplu şoför hesabı (sofor.md SFR-F12-003, SFR-072): hesabı olmayan şoförlere kullanıcı adı
 * `sofor` + cep telefonu; başlangıç şifresi kullanıcı adıyla aynı, ilk girişte değiştirilir.
 * Sonuç listesi yazdırılıp şoförlere dağıtılır.
 */
export function BulkDriverAccounts() {
  const { t } = useTranslation();
  const canManage = useCan("DRIVER_ACCOUNT_MANAGE");
  const client = useQueryClient();
  const [open, setOpen] = useState(false);
  const run = useMutation({
    mutationFn: () => apiRequest<DriverBulkAccountResult>("POST", "/fleet/driver-accounts/bulk"),
    onSuccess: () => client.invalidateQueries({ queryKey: ["fleet", "drivers"] }),
  });
  if (!canManage) return null;

  const close = () => {
    setOpen(false);
    run.reset();
  };
  const result = run.data;

  return (
    <>
      <Button variant="outlined" onClick={() => setOpen(true)}>
        {t("driver.bulkAccounts.button")}
      </Button>
      {open && (
        <Dialog open fullWidth maxWidth="sm" onClose={() => !run.isPending && close()}>
          <DialogTitle>{t("driver.bulkAccounts.title")}</DialogTitle>
          <DialogContent>
            {!result ? (
              <Stack spacing={1.5} sx={{ pt: 1 }}>
                <Typography>{t("driver.bulkAccounts.explain")}</Typography>
                <Alert severity="warning">{t("driver.bulkAccounts.warning")}</Alert>
                {run.error && (
                  <Alert severity="error">
                    {run.error instanceof ApiError ? run.error.message : String(run.error)}
                  </Alert>
                )}
              </Stack>
            ) : (
              <Stack spacing={1.5} sx={{ pt: 1 }}>
                <Alert severity={result.created.length > 0 ? "success" : "info"}>
                  {t("driver.bulkAccounts.created", { count: result.created.length })}
                </Alert>
                {result.created.length > 0 && (
                  <List dense aria-label={t("driver.bulkAccounts.createdList")}>
                    {result.created.map((row) => (
                      <ListItem key={row.driverId} disableGutters>
                        <ListItemText
                          primary={row.driverName}
                          secondary={t("driver.bulkAccounts.credentials", {
                            username: row.username,
                          })}
                        />
                      </ListItem>
                    ))}
                  </List>
                )}
                {result.skipped.length > 0 && (
                  <>
                    <Typography sx={{ fontWeight: 600 }}>
                      {t("driver.bulkAccounts.skipped", { count: result.skipped.length })}
                    </Typography>
                    <List dense aria-label={t("driver.bulkAccounts.skippedList")}>
                      {result.skipped.map((row) => (
                        <ListItem key={row.driverId} disableGutters>
                          <ListItemText primary={row.driverName} secondary={row.message} />
                        </ListItem>
                      ))}
                    </List>
                  </>
                )}
              </Stack>
            )}
          </DialogContent>
          <DialogActions>
            {result ? (
              <>
                <Button onClick={() => window.print()}>{t("driver.bulkAccounts.print")}</Button>
                <Button variant="contained" onClick={close}>
                  {t("driver.emergency.close")}
                </Button>
              </>
            ) : (
              <>
                <Button disabled={run.isPending} onClick={close}>
                  {t("common.cancel")}
                </Button>
                <Button variant="contained" disabled={run.isPending} onClick={() => run.mutate()}>
                  {t("driver.bulkAccounts.submit")}
                </Button>
              </>
            )}
          </DialogActions>
        </Dialog>
      )}
    </>
  );
}
