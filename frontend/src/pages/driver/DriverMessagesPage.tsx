import ExpandMoreIcon from "@mui/icons-material/ExpandMore";
import {
  Accordion,
  AccordionDetails,
  AccordionSummary,
  Button,
  Stack,
  Typography,
} from "@mui/material";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useSearchParams } from "react-router-dom";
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
        <Button component={RouterLink} to="/driver/messages" sx={{ alignSelf: "flex-start" }}>
          {t("chat.allMessages")}
        </Button>
        <Typography variant="h6" component="h2">
          {t("chat.tripChat", { number: trip?.number ?? "" })}
        </Typography>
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
      <Typography variant="h6" component="h2">
        {t("chat.title")}
      </Typography>
      <ChatThread scope={{ side: "driver" }} />
      {headers.size > 0 && (
        <Stack spacing={1}>
          <Typography variant="subtitle1" component="h3">
            {t("chat.tripChats")}
          </Typography>
          {[...headers.entries()].map(([id, number]) => (
            <Accordion key={id} disableGutters slotProps={{ transition: { unmountOnExit: true } }}>
              <AccordionSummary expandIcon={<ExpandMoreIcon />}>
                <Typography>{number}</Typography>
              </AccordionSummary>
              <AccordionDetails>
                <ChatThread scope={{ side: "driver", shipmentId: id }} />
              </AccordionDetails>
            </Accordion>
          ))}
        </Stack>
      )}
    </Stack>
  );
}
