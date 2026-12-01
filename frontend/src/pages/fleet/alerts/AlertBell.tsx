import CloseIcon from "@mui/icons-material/Close";
import NotificationsIcon from "@mui/icons-material/Notifications";
import {
  Badge,
  Box,
  Button,
  Drawer,
  FormControlLabel,
  IconButton,
  Stack,
  Switch,
  Typography,
} from "@mui/material";
import { KeyboardEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { SIDE_DRAWER_PAPER_OFFSET } from "../../../components/sideDrawer";
import { QueryState } from "../../finance/common";
import { useAlertList, useAlertSummary } from "./alertApi";
import { AlertGroupList } from "./AlertGroupList";
import { ALERT_URGENT } from "./alertTypes";

const DRAWER_TITLE_ID = "yaklasanlar-cekmece-baslik";

/** Çekmece: varsayılan gecikmiş + kritik + eksik; anahtarla yaklaşanlar da. */
function AlertDrawer({ open, onClose }: { open: boolean; onClose: () => void }) {
  const { t } = useTranslation();
  const [all, setAll] = useState(false);
  const params = new URLSearchParams();
  if (!all) ALERT_URGENT.forEach((severity) => params.append("severity", severity));
  const list = useAlertList(params, open);
  return (
    <Drawer
      anchor="right"
      variant="persistent"
      open={open}
      slotProps={{
        paper: {
          sx: { width: { xs: "100%", sm: 420 }, p: 2, boxShadow: 8, ...SIDE_DRAWER_PAPER_OFFSET },
          role: "region",
          "aria-labelledby": DRAWER_TITLE_ID,
          onKeyDown: (event: KeyboardEvent) => {
            if (event.key === "Escape") onClose();
          },
        },
      }}
    >
      <Stack direction="row" sx={{ alignItems: "center", justifyContent: "space-between" }}>
        <Typography id={DRAWER_TITLE_ID} variant="h6" component="h2">
          {t("alerts.title")}
        </Typography>
        <IconButton aria-label={t("alerts.drawer.close")} onClick={onClose}>
          <CloseIcon />
        </IconButton>
      </Stack>
      <FormControlLabel
        control={<Switch checked={all} onChange={(_, value) => setAll(value)} />}
        label={t("alerts.drawer.showUpcoming")}
      />
      <Box sx={{ flexGrow: 1, overflowY: "auto", minHeight: 0 }}>
        <QueryState isPending={list.isPending} error={list.error} />
        {list.data &&
          (list.data.groups.length === 0 ? (
            <Typography color="text.secondary" sx={{ py: 2 }}>
              {t("alerts.drawer.empty")}
            </Typography>
          ) : (
            <AlertGroupList groups={list.data.groups} idPrefix="yaklasanlar-cekmece" />
          ))}
      </Box>
      <Button
        component={RouterLink}
        to="/fleet/alerts"
        variant="outlined"
        onClick={onClose}
        sx={{ mt: 1 }}
      >
        {t("alerts.page.openList")}
      </Button>
    </Drawer>
  );
}

/**
 * Üst çubuk zili: gecikmiş + kritik sayısı rozeti (0'da rozet yok), 5 dk yoklama, pencere odağında
 * yenileme. Sayı `aria-live=polite` bölgesinde okunur. Tıklayınca "Yaklaşanlar" çekmecesi açılır.
 */
export function AlertBell() {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);
  const summary = useAlertSummary();
  const count = summary.data?.badgeCount ?? 0;
  return (
    <>
      <IconButton
        color="inherit"
        aria-label={count > 0 ? t("alerts.bell.label", { count }) : t("alerts.bell.none")}
        aria-expanded={open}
        onClick={() => setOpen(!open)}
      >
        <Badge badgeContent={count} color="error" max={99}>
          <NotificationsIcon />
        </Badge>
      </IconButton>
      <Box component="span" role="status" aria-live="polite" sx={visuallyHidden}>
        {count > 0 ? t("alerts.bell.label", { count }) : ""}
      </Box>
      {open && <AlertDrawer open onClose={() => setOpen(false)} />}
    </>
  );
}

const visuallyHidden = {
  position: "absolute",
  width: 1,
  height: 1,
  overflow: "hidden",
  clip: "rect(0 0 0 0)",
  whiteSpace: "nowrap",
} as const;
