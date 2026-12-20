import { Box, Card, CardContent, Chip, Stack, Typography } from "@mui/material";
import type { ChipProps } from "@mui/material";
import type { ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { ErrorState } from "../../components/ErrorState";
import { TOKENS } from "../../theme";
import { formatAmount } from "../finance/common";
import type { AdvanceStatus, DriverBalanceLine, LeaveStatus, SelfTripStatus } from "./types";

type Tone = ChipProps["color"];

const TRIP_TONE: Record<SelfTripStatus, Tone> = {
  QUOTED: "default",
  PLANNED: "primary",
  LOADED: "info",
  IN_TRANSIT: "warning",
  DELIVERED: "success",
  INVOICED: "success",
  CLOSED: "default",
  CANCELLED: "error",
};

const ADVANCE_TONE: Record<AdvanceStatus, Tone> = {
  SUBMITTED: "info",
  SENT_TO_FINANCE: "warning",
  APPROVED: "primary",
  PAID: "success",
  REJECTED: "error",
  CANCELLED: "default",
};

const LEAVE_TONE: Record<LeaveStatus, Tone> = {
  SUBMITTED: "info",
  APPROVED: "success",
  REJECTED: "error",
  CANCELLED: "default",
};

export function TripStatusChip({ status }: { status: SelfTripStatus }) {
  const { t } = useTranslation();
  return (
    <Chip size="small" color={TRIP_TONE[status]} label={t(`driverSelf.tripStatus.${status}`)} />
  );
}

export function AdvanceStatusChip({ status }: { status: AdvanceStatus }) {
  const { t } = useTranslation();
  return (
    <Chip
      size="small"
      color={ADVANCE_TONE[status]}
      label={t(`driverSelf.advanceStatus.${status}`)}
    />
  );
}

export function LeaveStatusChip({ status }: { status: LeaveStatus }) {
  const { t } = useTranslation();
  return (
    <Chip size="small" color={LEAVE_TONE[status]} label={t(`driverSelf.leaveStatus.${status}`)} />
  );
}

/** Başlıklı çerçeveli kutu: Hesabım sayfalarının tek kart düzeni. */
export function Section({
  title,
  action,
  children,
}: {
  title: string;
  action?: ReactNode;
  children: ReactNode;
}) {
  return (
    <Card
      variant="outlined"
      component="section"
      aria-label={title}
      sx={{
        borderRadius: 2,
        borderColor: TOKENS.divider,
        borderTop: `${TOKENS.box.topLineWidth}px solid ${TOKENS.box.topLine.primary}`,
        boxShadow: TOKENS.box.shadow,
        bgcolor: "#ffffff",
        overflow: "hidden",
      }}
    >
      <Stack
        direction="row"
        sx={{
          px: 2,
          py: 1.25,
          alignItems: "center",
          justifyContent: "space-between",
          flexWrap: "wrap",
          gap: 1,
          bgcolor: TOKENS.dialog.band,
          borderBottom: `1px solid ${TOKENS.divider}`,
        }}
      >
        <Typography variant="h6" component="h2" sx={{ fontWeight: 700, fontSize: 15 }}>
          {title}
        </Typography>
        {action}
      </Stack>
      <CardContent>{children}</CardContent>
    </Card>
  );
}

export function formatSelfAmount(amount: number | string, currency: string) {
  return `${formatAmount(amount)} ${currency}`;
}

/** Sorgu hatası (bağsız kullanıcı hatası kabukta karşılanır). */
export function SelfError({ error }: { error: unknown }) {
  return error ? <ErrorState error={error} /> : null;
}

/**
 * Cari bakiyesi satırı: tutar ve döviz ise finans carisiyle aynı "TL karşılığı" (SFR-024; işlem
 * günü kurlarıyla).
 */
export function BalanceAmount({ line }: { line: DriverBalanceLine }) {
  const { t } = useTranslation();
  return (
    <Box>
      <Typography variant="h5" component="p">
        {formatSelfAmount(line.amount, line.currency)}
      </Typography>
      {line.currency !== "TRY" && line.tlAmount != null && (
        <Typography variant="body2" color="text.secondary" title={t("driverSelf.tl.note")}>
          {t("driverSelf.tl.equivalent")}: {formatSelfAmount(line.tlAmount, "TRY")}
        </Typography>
      )}
    </Box>
  );
}
