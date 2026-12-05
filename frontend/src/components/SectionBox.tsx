import { Box, Paper, Stack, Typography } from "@mui/material";
import { type ReactNode, useId } from "react";
import { TOKENS } from "../theme";

/** Kutu üst çizgisi tonu (05 §5): varsayılan gri, birincil/başarı/uyarı/tehlike/bilgi. */
export type SectionTone = "default" | "primary" | "success" | "warning" | "danger" | "info";

const TOP_LINE: Record<SectionTone, string> = {
  default: TOKENS.box.topLine.default,
  primary: TOKENS.box.topLine.primary,
  success: TOKENS.box.topLine.success,
  warning: TOKENS.box.topLine.warning,
  danger: TOKENS.box.topLine.error,
  info: TOKENS.box.topLine.info,
};

/**
 * Bölüm/kutu (P5-F2a, T3): beyaz `Paper` + 3 px üst çizgi, başlık 16 px kalın (`h2`). Başlık
 * bölümün erişilebilir adıdır; `titleId` verilirse aynı kimlik tablonun `aria-labelledby`'ı olur.
 * Tam dolgulu renkli kutu yok; ton yalnız üst çizgidedir.
 */
export function SectionBox({
  title,
  titleId,
  tone = "default",
  actions,
  children,
  disablePadding = false,
}: {
  title?: ReactNode;
  titleId?: string;
  tone?: SectionTone;
  /** Başlık satırının sağındaki düğmeler. */
  actions?: ReactNode;
  children?: ReactNode;
  /** İçerik kenar boşluksuz (ör. tablo kutunun kenarına yaslanır). */
  disablePadding?: boolean;
}) {
  const autoId = useId();
  const headingId = titleId ?? `section-${autoId}`;
  return (
    <Paper
      component="section"
      elevation={1}
      aria-labelledby={title ? headingId : undefined}
      sx={{
        borderTop: `${TOKENS.box.topLineWidth}px solid ${TOP_LINE[tone]}`,
        overflow: "hidden",
      }}
    >
      {(title || actions) && (
        <Stack
          direction="row"
          alignItems="center"
          justifyContent="space-between"
          flexWrap="wrap"
          gap={1}
          sx={{
            px: 2,
            py: 1,
            minHeight: 44,
            borderBottom: 1,
            borderColor: "divider",
            backgroundColor: TOKENS.dialog.band,
          }}
        >
          {title && (
            <Typography id={headingId} component="h2" sx={{ fontSize: 15, fontWeight: 700, m: 0 }}>
              {title}
            </Typography>
          )}
          {actions && (
            <Stack direction="row" gap={1} flexWrap="wrap" alignItems="center" sx={{ ml: "auto" }}>
              {actions}
            </Stack>
          )}
        </Stack>
      )}
      <Box sx={disablePadding ? undefined : { p: 1.5 }}>{children}</Box>
    </Paper>
  );
}
