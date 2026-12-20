import ExpandMoreIcon from "@mui/icons-material/ExpandMore";
import {
  Accordion,
  AccordionDetails,
  AccordionSummary,
  Button,
  Paper,
  Stack,
  Typography,
} from "@mui/material";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useSearchParams } from "react-router-dom";
import { TOKENS } from "../../theme";
import { useMessages } from "../chat/chatApi";
import { ChatThread } from "../chat/ChatThread";
import { useTrips } from "./DriverApp";

/**
 * Şoförün sohbeti (sofor.md §15): üstte genel akış (bütün mesajlar, tek kayıt), altında sefer
 * başlıkları akordeonu. `?trip=` ile açılırsa yalnız o seferin sohbeti gösterilir.
 */
export function DriverMessagesPage() {
  const { t } = useTranslation();
  const [params] = useSearchParams();
  const tripId = params.get("trip");
  const trips = useTrips();
  const all = useMessages({ side: "driver" });

  if (tripId) {
    const trip = trips.data?.trips.find((item) => item.id === tripId);
    return (
      <Stack spacing={2}>
        <Paper
          variant="outlined"
          sx={{
            p: 1.5,
            borderRadius: 2,
            borderTop: `${TOKENS.box.topLineWidth}px solid ${TOKENS.box.topLine.primary}`,
            boxShadow: TOKENS.box.shadow,
            bgcolor: "#ffffff",
          }}
        >
          <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
            <Button
              variant="outlined"
              component={RouterLink}
              to="/driver/messages"
              sx={{ alignSelf: "flex-start" }}
            >
              {t("chat.allMessages")}
            </Button>
            <Typography variant="h6" component="h2" sx={{ fontWeight: 700 }}>
              {t("chat.tripChat", { number: trip?.number ?? "" })}
            </Typography>
          </Stack>
        </Paper>
        <ChatThread scope={{ side: "driver", shipmentId: tripId }} />
      </Stack>
    );
  }

  // Sefer başlıkları: aktif seferler + mesajı olan geçmiş seferler.
  const headers = new Map<string, string>();
  for (const trip of trips.data?.trips ?? []) headers.set(trip.id, trip.number);
  for (const message of all.data ?? []) {
    if (message.shipmentId && message.shipmentNumber) {
      headers.set(message.shipmentId, message.shipmentNumber);
    }
  }

  return (
    <Stack spacing={2}>
      <Paper
        variant="outlined"
        sx={{
          px: 2,
          py: 1.25,
          borderRadius: 2,
          borderTop: `${TOKENS.box.topLineWidth}px solid ${TOKENS.box.topLine.primary}`,
          boxShadow: TOKENS.box.shadow,
          bgcolor: "#ffffff",
        }}
      >
        <Typography variant="h6" component="h2" sx={{ fontWeight: 700 }}>
          {t("chat.title")}
        </Typography>
      </Paper>
      <ChatThread scope={{ side: "driver" }} />
      {headers.size > 0 && (
        <Stack spacing={1}>
          <Typography variant="subtitle1" component="h3" sx={{ fontWeight: 700, px: 0.5 }}>
            {t("chat.tripChats")}
          </Typography>
          {[...headers.entries()].map(([id, number]) => (
            <Accordion
              key={id}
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
                sx={{ bgcolor: TOKENS.dialog.band, fontWeight: 600 }}
              >
                <Typography sx={{ fontWeight: 600 }}>{number}</Typography>
              </AccordionSummary>
              <AccordionDetails sx={{ p: 1.5, bgcolor: "#ffffff" }}>
                <ChatThread scope={{ side: "driver", shipmentId: id }} />
              </AccordionDetails>
            </Accordion>
          ))}
        </Stack>
      )}
    </Stack>
  );
}
