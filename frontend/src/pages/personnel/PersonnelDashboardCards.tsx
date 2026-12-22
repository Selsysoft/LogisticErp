import { Box, Typography } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import type { ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { apiGet } from "../../api/client";
import { SectionBox } from "../../components/SectionBox";
import { LABEL_SX, TOKENS, VALUE_SX } from "../../theme";
import { formatAmount } from "../finance/common";
import { PersonnelDashboardMoney, PersonnelDashboard } from "./types.employment";

function moneyText(list: PersonnelDashboardMoney[], none: string) {
  if (!list.length) return none;
  return list.map(({ amount, currency }) => (
    <Box key={currency} component="span" sx={{ display: "inline-block", maxWidth: "100%" }}>
      {formatAmount(amount)}&nbsp;{currency}
    </Box>
  ));
}

function Stat({ label, value }: { label: string; value: ReactNode }) {
  const isCount = typeof value === "number";
  return (
    <Box component="li" sx={{ listStyle: "none", minWidth: 0 }}>
      <Typography component="span" sx={{ ...LABEL_SX, display: "block" }}>
        {label}
      </Typography>
      <Typography
        component="span"
        sx={{
          ...VALUE_SX,
          display: "flex",
          flexWrap: "wrap",
          columnGap: 1.5,
          mt: 0.25,
          fontSize: isCount ? TOKENS.font.pageTitle : TOKENS.font.size,
          fontWeight: isCount ? 700 : 600,
          lineHeight: 1.35,
          overflowWrap: "anywhere",
        }}
      >
        {value}
      </Typography>
    </Box>
  );
}

/**
 * Personel panosu (P11-F5, 9.24): aktif, izinde, seferde ve müsait sayıları; PAYROLL_VIEW varsa açık
 * avans, açık borç ve son ödeme. Mali alanlar sunucudan null gelirse hiç çizilmez; pano
 * yüklenemezse liste yine açılır (pano yardımcı bilgidir).
 */
export function PersonnelDashboardCards() {
  const { t } = useTranslation();
  const dash = useQuery({
    queryKey: ["personnel", "dashboard"],
    queryFn: () => apiGet<PersonnelDashboard>("/personnel/dashboard"),
  });
  const d = dash.data;
  if (!d) return null;
  const none = t("personnelCard.dashboard.none");
  const last = d.lastPayment;
  return (
    <Box sx={{ mb: 1.5 }}>
      <SectionBox title={t("personnelCard.dashboard.title")} tone="primary">
        <Box
          component="ul"
          sx={{
            m: 0,
            p: 0,
            display: "grid",
            gap: 1.5,
            gridTemplateColumns: {
              xs: "repeat(2, minmax(0, 1fr))",
              sm: "repeat(4, minmax(0, 1fr))",
            },
          }}
        >
          <Stat label={t("personnelCard.dashboard.active")} value={d.active} />
          <Stat label={t("personnelCard.dashboard.onLeave")} value={d.onLeave} />
          <Stat label={t("personnelCard.dashboard.onTrip")} value={d.onTrip} />
          <Stat label={t("personnelCard.dashboard.available")} value={d.available} />
        </Box>
        {(d.openAdvance !== null || d.openDebt !== null) && (
          <Box
            component="ul"
            sx={{
              m: 0,
              mt: 1.5,
              p: 0,
              pt: 1.5,
              borderTop: 1,
              borderColor: "divider",
              display: "grid",
              gap: 1.5,
              gridTemplateColumns: { xs: "1fr", sm: "repeat(3, minmax(0, 1fr))" },
            }}
          >
            {d.openAdvance !== null && (
              <Stat
                label={t("personnelCard.dashboard.openAdvance")}
                value={moneyText(d.openAdvance, none)}
              />
            )}
            {d.openDebt !== null && (
              <Stat
                label={t("personnelCard.dashboard.openDebt")}
                value={moneyText(d.openDebt, none)}
              />
            )}
            {d.openAdvance !== null && (
              <Stat
                label={t("personnelCard.dashboard.lastPayment")}
                value={
                  last
                    ? t("personnelCard.dashboard.lastPaymentValue", {
                        name: last.personnelName,
                        amount: formatAmount(last.amount),
                        currency: last.currency,
                        date: new Intl.DateTimeFormat("tr-TR").format(new Date(last.paymentDate)),
                      })
                    : none
                }
              />
            )}
          </Box>
        )}
      </SectionBox>
    </Box>
  );
}
