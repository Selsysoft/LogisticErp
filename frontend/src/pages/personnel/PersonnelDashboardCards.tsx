import { Box, Typography } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { apiGet } from "../../api/client";
import { SectionBox } from "../../components/SectionBox";
import { formatAmount } from "../finance/common";
import { PersonnelDashboardMoney, PersonnelDashboard } from "./types.employment";
import { LABEL_SX } from "../../theme";

function moneyText(list: PersonnelDashboardMoney[], none: string) {
  return list.length === 0
    ? none
    : list.map((item) => `${formatAmount(item.amount)} ${item.currency}`).join(" · ");
}

function Stat({ label, value }: { label: string; value: string }) {
  return (
    <Box component="li" sx={{ listStyle: "none", minWidth: 0 }}>
      <Typography component="span" sx={{ ...LABEL_SX, display: "block" }}>
        {label}
      </Typography>
      <Typography
        component="span"
        sx={{ display: "block", fontSize: 24, fontWeight: 700, fontVariantNumeric: "tabular-nums" }}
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
    <Box sx={{ mb: 2 }}>
      <SectionBox title={t("personnelCard.dashboard.title")} tone="primary">
        <Box
          component="ul"
          sx={{
            m: 0,
            p: 0,
            display: "grid",
            gap: 2,
            gridTemplateColumns: {
              xs: "repeat(2, minmax(0, 1fr))",
              md: "repeat(4, minmax(0, 1fr))",
            },
          }}
        >
          <Stat label={t("personnelCard.dashboard.active")} value={String(d.active)} />
          <Stat label={t("personnelCard.dashboard.onLeave")} value={String(d.onLeave)} />
          <Stat label={t("personnelCard.dashboard.onTrip")} value={String(d.onTrip)} />
          <Stat label={t("personnelCard.dashboard.available")} value={String(d.available)} />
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
      </SectionBox>
    </Box>
  );
}
