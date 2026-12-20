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
import { apiGet, apiRequest } from "../../api/client";
import { PageHeader } from "../../components/PageHeader";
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
  const [search, setSearch] = useState("");
  const [selected, setSelected] = useState<string | null>(null);
  const [announcing, setAnnouncing] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const [reconciling, setReconciling] = useState(false);
  const canEdit = useCan("FLEET_EDIT");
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
          <Button variant="outlined" onClick={() => setAnnouncing(true)}>
            {t("chat.desk.announce")}
          </Button>
        }
      />
      {notice && (
        <Alert severity="success" onClose={() => setNotice(null)}>
          {notice}
        </Alert>
      )}
      <AssetRequestQueue />
      <DocumentSubmissionQueue />
      <ReconciliationQueue />
      <Box
        sx={{
          display: "grid",
          gap: 2,
          gridTemplateColumns: { xs: "minmax(0, 1fr)", md: "320px minmax(0, 1fr)" },
          alignItems: "start",
        }}
      >
        <Paper variant="outlined" sx={{ p: 1.5, minWidth: 0, overflow: "hidden" }}>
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
        <Paper variant="outlined" sx={{ p: 2, minHeight: 320, minWidth: 0 }}>
          {!selected ? (
            <Typography color="text.secondary">{t("chat.desk.pick")}</Typography>
          ) : (
            <Stack spacing={2}>
              <Stack direction="row" sx={{ alignItems: "center", justifyContent: "space-between" }}>
                <Typography variant="h6" component="h2">
                  {current?.driverName ?? ""}
                </Typography>
                {canEdit && (
                  <Button size="small" onClick={() => setReconciling(true)}>
                    {t("chat.desk.reconciliationRequest")}
                  </Button>
                )}
              </Stack>
              <ChatThread scope={{ side: "office", driverId: selected }} />
              {(trips.data ?? []).map((trip) => (
                <Accordion
                  key={trip.id}
                  disableGutters
                  slotProps={{ transition: { unmountOnExit: true } }}
                >
                  <AccordionSummary expandIcon={<ExpandMoreIcon />}>
                    <Typography>
                      {t("chat.tripChat", { number: trip.number })}
                      {trip.plannedPickup ? ` · ${formatDateTime(trip.plannedPickup)}` : ""}
                    </Typography>
                  </AccordionSummary>
                  <AccordionDetails>
                    <ChatThread
                      scope={{ side: "office", driverId: selected, shipmentId: trip.id }}
                    />
                  </AccordionDetails>
                </Accordion>
              ))}
            </Stack>
          )}
        </Paper>
      </Box>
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
