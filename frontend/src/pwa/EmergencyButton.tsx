import ReportIcon from "@mui/icons-material/Report";
import {
  Alert,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { ApiError, apiRequest } from "../api/client";
import { useDriverQueue } from "../pages/driver/driverQueue";
import { isRetryable } from "../pages/driver/offlineQueue";
import { type Fix, freshPosition, isApproximate } from "./emergency";

/**
 * "Acil Konum Gönder" (sofor.md §16): şoför dokununca taze konum alınır, gerekirse not yazılır ve tek
 * kayıt gönderilir. Sürekli konum paylaşımı değildir. Aynı pencerede tekrar gönderme aynı istemci
 * anahtarıyla gider; sunucu ikinci kayıt açmaz. Bağlantı yoksa kayıt aynı anahtarla cihaz kuyruğuna
 * girer ve bağlantı gelince "gecikmeli gönderildi" etiketiyle gider (SFR-F10-001).
 */
export function EmergencyButton({ shipmentId }: { shipmentId?: string | null }) {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);
  const [clientId, setClientId] = useState(() => crypto.randomUUID());
  const [note, setNote] = useState("");
  const [fix, setFix] = useState<Fix | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [sent, setSent] = useState(false);
  const [queued, setQueued] = useState(false);
  const owner = useDriverQueue((state) => state.owner);
  const enqueue = useDriverQueue((state) => state.enqueue);

  const start = () => {
    setClientId(crypto.randomUUID());
    setNote("");
    setFix(null);
    setError(null);
    setSent(false);
    setQueued(false);
    setOpen(true);
    void locate();
  };

  const locate = async () => {
    setBusy(true);
    setError(null);
    try {
      setFix(await freshPosition());
    } catch (cause) {
      const reason = (cause as Error).message;
      setError(t(`driver.emergency.error.${reason === "denied" ? "denied" : "unavailable"}`));
    } finally {
      setBusy(false);
    }
  };

  const send = async () => {
    if (!fix) return;
    setBusy(true);
    setError(null);
    const fields = {
      latitude: fix.latitude.toFixed(6),
      longitude: fix.longitude.toFixed(6),
      accuracy: fix.accuracy === null ? "" : fix.accuracy.toFixed(1),
      capturedAt: fix.capturedAt,
      shipmentId: shipmentId ?? "",
      note: note.trim(),
    };
    try {
      await apiRequest("POST", "/driver/emergency", {
        ...fields,
        accuracy: fields.accuracy || null,
        shipmentId: fields.shipmentId || null,
        note: fields.note || null,
        clientId,
      });
      setSent(true);
    } catch (cause) {
      const stored =
        owner && isRetryable(cause)
          ? await enqueue({
              kind: "EMERGENCY",
              tripId: shipmentId ?? "",
              label: t("driver.emergency.queueLabel"),
              fields,
              clientId,
            }).then(
              () => true,
              () => false,
            )
          : false;
      if (stored) {
        setQueued(true);
        setSent(true);
      } else {
        setError(cause instanceof ApiError ? cause.message : t("driver.emergency.error.network"));
      }
    } finally {
      setBusy(false);
    }
  };

  const rough = fix ? isApproximate(fix, Date.now()) : false;

  return (
    <>
      <Button
        variant="contained"
        color="error"
        startIcon={<ReportIcon />}
        onClick={start}
        sx={{ minHeight: 48 }}
      >
        {t("driver.emergency.button")}
      </Button>
      {open && (
        <Dialog open fullWidth maxWidth="xs" onClose={() => !busy && setOpen(false)}>
          <DialogTitle>{t("driver.emergency.title")}</DialogTitle>
          <DialogContent>
            <Stack spacing={2} sx={{ pt: 1 }}>
              {sent ? (
                <Alert severity={queued ? "warning" : "success"}>
                  {t(queued ? "driver.emergency.queued" : "driver.emergency.sent")}
                </Alert>
              ) : (
                <>
                  <Typography variant="body2">{t("driver.emergency.explain")}</Typography>
                  {busy && !fix && <Typography>{t("driver.emergency.locating")}</Typography>}
                  {fix && (
                    <Alert severity={rough ? "warning" : "info"}>
                      {rough
                        ? t("driver.emergency.approximate", {
                            accuracy: fix.accuracy === null ? "?" : Math.round(fix.accuracy),
                          })
                        : t("driver.emergency.ready", {
                            accuracy: fix.accuracy === null ? "?" : Math.round(fix.accuracy),
                          })}
                    </Alert>
                  )}
                  {error && <Alert severity="error">{error}</Alert>}
                  <TextField
                    label={t("driver.emergency.note")}
                    multiline
                    minRows={2}
                    value={note}
                    onChange={(event) => setNote(event.target.value)}
                    slotProps={{ htmlInput: { maxLength: 500 } }}
                  />
                </>
              )}
            </Stack>
          </DialogContent>
          <DialogActions>
            {!sent && !fix && !busy && (
              <Button onClick={() => void locate()}>{t("driver.emergency.retry")}</Button>
            )}
            <Button disabled={busy} onClick={() => setOpen(false)}>
              {sent ? t("driver.emergency.close") : t("common.cancel")}
            </Button>
            {!sent && (
              <Button
                variant="contained"
                color="error"
                disabled={busy || !fix}
                onClick={() => void send()}
              >
                {t("driver.emergency.send")}
              </Button>
            )}
          </DialogActions>
        </Dialog>
      )}
    </>
  );
}
