import ExpandMoreIcon from "@mui/icons-material/ExpandMore";
import {
  Accordion,
  AccordionDetails,
  AccordionSummary,
  Alert,
  Badge,
  Box,
  Button,
  Chip,
  List,
  ListItemButton,
  ListItemText,
  Paper,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useSearchParams } from "react-router-dom";
import { apiGet, apiRequest } from "../../api/client";
import { PageHeader } from "../../components/PageHeader";
import { TOKENS } from "../../theme";
import { FormDialog, useCan } from "../finance/common";
import { formatDateTime } from "../operations/common";
import { AssetRequestQueue } from "./AssetRequestQueue";
import { ChatThread } from "./ChatThread";
import { DocumentSubmissionQueue } from "./DocumentSubmissionQueue";
import { ReconciliationQueue, RequestReconciliationDialog } from "./ReconciliationQueue";

interface Conversation {
  driverId: string;
  driverName: string;
  driverCode: string;
  lastAt: string;
  lastBody: string | null;
  lastFromDriver: boolean;
  unread: number;
  emergency: boolean;
}

interface RecentTrip {
  id: string;
  number: string;
  status: string;
  plannedPickup: string | null;
}

/**
 * Şoför Masası (sofor.md SFR-070): solda aramalı konuşma listesi (okunmamış, acil vurgulu), sağda
 * seçili şoförün genel akışı ve son iki seferinin sohbet akordeonu; duyuru gönderme; zimmet talepleri
 * (SFR-F07-003), evrak onay (SFR-F08-005) ve ayrılış mutabakatı (SFR-F11) kuyrukları.
 */
export function DriverDeskPage() {
  const { t } = useTranslation();
  const [searchParams] = useSearchParams();
  const [search, setSearch] = useState("");
  const [selected, setSelected] = useState<string | null>(() => searchParams.get("surucu"));
  const [announcing, setAnnouncing] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const [reconciling, setReconciling] = useState(false);
  const canEdit = useCan("FLEET_EDIT");
  const canViewFleet = useCan("FLEET_VIEW");
  const conversations = useQuery({
    queryKey: ["chat-desk", search],
    queryFn: () =>
      apiGet<Conversation[]>(
        `/fleet/driver-messages/conversations${search.trim() ? `?q=${encodeURIComponent(search.trim())}` : ""}`,
      ),
    refetchInterval: 30_000,
  });
  const trips = useQuery({
    queryKey: ["chat-desk-trips", selected],
    queryFn: () => apiGet<RecentTrip[]>(`/fleet/drivers/${selected}/recent-trips`),
    enabled: !!selected,
  });
  const current = conversations.data?.find((c) => c.driverId === selected);

  return (
    <Stack spacing={2}>
      <PageHeader
        title={t("chat.desk.title")}
        actions={
          <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
            <Button variant="outlined" component={RouterLink} to="/operations/driver-expenses">
              {t("operations.tabs.driverExpenses")}
            </Button>
            <Button variant="outlined" component={RouterLink} to="/operations/driver-requests">
              {t("fleet.requests.tab")}
            </Button>
            <Button variant="contained" onClick={() => setAnnouncing(true)}>
              {t("chat.desk.announce")}
            </Button>
          </Stack>
        }
      />
      {notice && (
        <Alert severity="success" onClose={() => setNotice(null)}>
          {notice}
        </Alert>
      )}
      <Box
        sx={{
          display: "grid",
          gap: 2,
          gridTemplateColumns: { xs: "minmax(0, 1fr)", md: "320px minmax(0, 1fr)" },
          alignItems: "start",
        }}
      >
        <Paper
          variant="outlined"
          sx={{
            p: 1.5,
            minWidth: 0,
            overflow: "hidden",
            borderRadius: 2,
            borderTop: `${TOKENS.box.topLineWidth}px solid ${TOKENS.box.topLine.default}`,
            boxShadow: TOKENS.box.shadow,
            bgcolor: "#ffffff",
          }}
        >
          <TextField
            size="small"
            fullWidth
            placeholder={t("chat.desk.search")}
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            slotProps={{ htmlInput: { "aria-label": t("chat.desk.search") } }}
          />
          {conversations.isSuccess && conversations.data.length === 0 && (
            <Typography color="text.secondary" sx={{ mt: 2 }}>
              {t("chat.desk.empty")}
            </Typography>
          )}
          <List dense>
            {(conversations.data ?? []).map((c) => (
              <ListItemButton
                key={c.driverId}
                selected={c.driverId === selected}
                onClick={() => setSelected(c.driverId)}
                sx={c.emergency ? { borderLeft: 4, borderColor: "error.main" } : undefined}
              >
                <ListItemText
                  primary={
                    <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                      <span>{c.driverName}</span>
                      {c.emergency && (
                        <Chip size="small" color="error" label={t("chat.emergency")} />
                      )}
                      <Badge badgeContent={c.unread} color="primary" sx={{ ml: "auto" }} />
                    </Stack>
                  }
                  secondary={`${formatDateTime(c.lastAt)} · ${c.lastBody ?? t("chat.fileOnly")}`}
                  slotProps={{ secondary: { noWrap: true } }}
                />
              </ListItemButton>
            ))}
          </List>
        </Paper>
        <Paper
          variant="outlined"
          sx={{
            minHeight: 320,
            minWidth: 0,
            borderRadius: 2,
            borderTop: `${TOKENS.box.topLineWidth}px solid ${TOKENS.box.topLine.primary}`,
            boxShadow: TOKENS.box.shadow,
            bgcolor: "#ffffff",
            overflow: "hidden",
          }}
        >
          {!selected ? (
            <Box sx={{ p: 4, textAlign: "center" }}>
              <Typography color="text.secondary">{t("chat.desk.pick")}</Typography>
            </Box>
          ) : (
            <Stack spacing={0}>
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
                <Box>
                  <Typography variant="h6" component="h2" sx={{ fontWeight: 700, lineHeight: 1.2 }}>
                    {current?.driverName ?? ""}
                  </Typography>
                  {current?.driverCode && (
                    <Typography variant="caption" color="text.secondary">
                      {current.driverCode}
                    </Typography>
                  )}
                </Box>
                <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
                  {canViewFleet && (
                    <Button
                      size="small"
                      variant="outlined"
                      component={RouterLink}
                      to={`/fleet/drivers/${selected}`}
                    >
                      {t("fleet.tabs.drivers")}
                    </Button>
                  )}
                  {canEdit && (
                    <Button size="small" variant="outlined" onClick={() => setReconciling(true)}>
                      {t("chat.desk.reconciliationRequest")}
                    </Button>
                  )}
                </Stack>
              </Stack>
              <Stack spacing={2} sx={{ p: 2 }}>
                <ChatThread scope={{ side: "office", driverId: selected }} />
                {(trips.data ?? []).map((trip) => (
                  <Accordion
                    key={trip.id}
                    disableGutters
                    slotProps={{ transition: { unmountOnExit: true } }}
                    sx={{
                      borderRadius: 2,
                      border: `1px solid ${TOKENS.divider}`,
                      boxShadow: TOKENS.box.shadow,
                      overflow: "hidden",
                      "&::before": { display: "none" },
                    }}
                  >
                    <AccordionSummary
                      expandIcon={<ExpandMoreIcon />}
                      sx={{ bgcolor: TOKENS.dialog.band }}
                    >
                      <Typography sx={{ fontWeight: 600 }}>
                        {t("chat.tripChat", { number: trip.number })}
                        {trip.plannedPickup ? ` · ${formatDateTime(trip.plannedPickup)}` : ""}
                      </Typography>
                    </AccordionSummary>
                    <AccordionDetails sx={{ p: 1.5, bgcolor: "#ffffff" }}>
                      <ChatThread
                        scope={{ side: "office", driverId: selected, shipmentId: trip.id }}
                      />
                    </AccordionDetails>
                  </Accordion>
                ))}
              </Stack>
            </Stack>
          )}
        </Paper>
      </Box>
      <AssetRequestQueue />
      <DocumentSubmissionQueue />
      <ReconciliationQueue />
      {reconciling && selected && (
        <RequestReconciliationDialog
          driverId={selected}
          onClose={() => setReconciling(false)}
          onSent={() => {
            setReconciling(false);
            setNotice(t("chat.desk.reconciliationSent"));
          }}
        />
      )}
      {announcing && (
        <FormDialog
          title={t("chat.desk.announceTitle")}
          submitLabel={t("chat.desk.announceSubmit")}
          fields={[
            {
              name: "body",
              label: t("chat.desk.announceBody"),
              helperText: t("chat.desk.announceHelp"),
              required: true,
            },
          ]}
          onClose={() => setAnnouncing(false)}
          onSaved={() => setAnnouncing(false)}
          onSubmit={async (values) => {
            const result = await apiRequest<{ recipients: number }>(
              "POST",
              "/fleet/driver-messages/announcements",
              { body: values.body },
            );
            setNotice(t("chat.desk.announced", { count: result.recipients }));
            return result;
          }}
        />
      )}
    </Stack>
  );
}
