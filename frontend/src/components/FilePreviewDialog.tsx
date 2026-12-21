import CloseIcon from "@mui/icons-material/Close";
import DownloadIcon from "@mui/icons-material/Download";
import OpenInNewIcon from "@mui/icons-material/OpenInNew";
import {
  Alert,
  Box,
  Button,
  CircularProgress,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  IconButton,
  Stack,
  Typography,
} from "@mui/material";
import { useEffect, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiFileBlob } from "../api/client";
import { TOKENS } from "../theme";
import { ErrorState } from "./ErrorState";

export interface PreviewFileTarget {
  path: string;
  title?: string;
  fallbackName?: string;
}

/**
 * Oturumla korunan görsel/PDF dosyalarını uygulama içi pencereden önizler; açılan nesne adresini
 * kapatılınca temizler (Safari boş/beyaz yeni sekme ve popup engelini önler).
 */
export function FilePreviewDialog({
  file,
  onClose,
}: {
  file: PreviewFileTarget | null;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const titleId = useId();
  const [state, setState] = useState<{
    loading: boolean;
    error: unknown;
    url: string | null;
    fileName: string | null;
    contentType: string;
  }>({ loading: false, error: null, url: null, fileName: null, contentType: "" });

  useEffect(() => {
    if (!file) return;
    let cancelled = false;
    let objectUrl: string | null = null;
    setState({ loading: true, error: null, url: null, fileName: null, contentType: "" });
    apiFileBlob(file.path)
      .then(({ blob, fileName, contentType }) => {
        if (cancelled) return;
        objectUrl = URL.createObjectURL(blob);
        setState({ loading: false, error: null, url: objectUrl, fileName, contentType });
      })
      .catch((error: unknown) => {
        if (cancelled) return;
        setState({ loading: false, error, url: null, fileName: null, contentType: "" });
      });
    return () => {
      cancelled = true;
      if (objectUrl) URL.revokeObjectURL(objectUrl);
    };
  }, [file]);

  if (!file) return null;

  const displayName = state.fileName || file.fallbackName || file.title || t("common.actions");
  const isImage = state.contentType.startsWith("image/");
  const isPdf = state.contentType === "application/pdf";

  const download = () => {
    if (!state.url) return;
    const link = document.createElement("a");
    link.href = state.url;
    link.download = displayName;
    link.click();
  };

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="md" aria-labelledby={titleId}>
      <DialogTitle
        id={titleId}
        sx={{
          display: "flex",
          alignItems: "center",
          justifyContent: "space-between",
          gap: 1.5,
          pr: 1.5,
        }}
      >
        <Box component="span" sx={{ minWidth: 0, overflowWrap: "anywhere" }}>
          {file.title ?? displayName}
        </Box>
        <IconButton
          size="small"
          aria-label={t("common.close")}
          title={t("common.close")}
          onClick={onClose}
          sx={{
            flexShrink: 0,
            width: { xs: 40, sm: 34 },
            height: { xs: 40, sm: 34 },
            minWidth: { xs: 40, sm: 34 },
            minHeight: { xs: 40, sm: 34 },
            borderRadius: 1,
            border: `1px solid ${TOKENS.depth.outlinedBorder}`,
            bgcolor: "#ffffff",
            color: TOKENS.text.primary,
            boxShadow: TOKENS.depth.outlined,
            "&:hover": {
              bgcolor: "#eef2f7",
              borderColor: TOKENS.text.secondary,
              color: TOKENS.text.primary,
            },
            "&:active": {
              bgcolor: "#e2e8f0",
              boxShadow: TOKENS.depth.outlinedPressed,
            },
          }}
        >
          <CloseIcon fontSize="small" />
        </IconButton>
      </DialogTitle>
      <DialogContent dividers>
        {state.loading && (
          <Stack sx={{ py: 6, alignItems: "center" }} spacing={1.5}>
            <CircularProgress size={32} />
            <Typography variant="body2" color="text.secondary">
              {t("common.loading")}
            </Typography>
          </Stack>
        )}
        {state.error !== null && <ErrorState error={state.error} />}
        {!state.loading && !state.error && state.url && (
          <Box sx={{ display: "flex", flexDirection: "column", gap: 1 }}>
            {state.fileName && (
              <Typography variant="caption" color="text.secondary">
                {state.fileName}
              </Typography>
            )}
            {isImage ? (
              <Box
                sx={{
                  display: "flex",
                  justifyContent: "center",
                  alignItems: "center",
                  p: 2,
                  borderRadius: 1.5,
                  border: 1,
                  borderColor: "divider",
                  bgcolor: "#f8fafc",
                  minHeight: 220,
                }}
              >
                <Box
                  component="img"
                  src={state.url}
                  alt={displayName}
                  sx={{
                    maxWidth: "100%",
                    maxHeight: "65vh",
                    objectFit: "contain",
                    borderRadius: 1,
                  }}
                />
              </Box>
            ) : isPdf ? (
              <Box
                component="iframe"
                title={displayName}
                src={state.url}
                sx={{
                  width: "100%",
                  height: "65vh",
                  border: 1,
                  borderColor: "divider",
                  borderRadius: 1,
                }}
              />
            ) : (
              <Alert severity="info">{displayName}</Alert>
            )}
          </Box>
        )}
      </DialogContent>
      <DialogActions>
        {state.url && (
          <>
            <Button
              startIcon={<OpenInNewIcon />}
              onClick={() => window.open(state.url!, "_blank", "noopener")}
            >
              {t("common.openInNewTab")}
            </Button>
            <Button startIcon={<DownloadIcon />} onClick={download}>
              {t("common.download")}
            </Button>
          </>
        )}
        <Button variant="contained" onClick={onClose}>
          {t("common.a11y.close")}
        </Button>
      </DialogActions>
    </Dialog>
  );
}
