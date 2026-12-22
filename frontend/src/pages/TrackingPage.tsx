import "leaflet/dist/leaflet.css";
import LocationOnIcon from "@mui/icons-material/LocationOn";
import OpenInNewIcon from "@mui/icons-material/OpenInNew";
import {
  Alert,
  Box,
  Chip,
  CircularProgress,
  Link,
  Stack,
  Step,
  StepLabel,
  Stepper,
  Typography,
} from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useEffect } from "react";
import { useTranslation } from "react-i18next";
import { CircleMarker, MapContainer, TileLayer, useMap } from "react-leaflet";
import { useParams } from "react-router-dom";
import { CenteredCard } from "../components/CenteredCard";
import { TOKENS } from "../theme";
import { SIGNAL_COLOR, TILE_ATTRIBUTION, TILE_URL, signalAge } from "./fleet/map/mapConfig";
import { formatDateTime, STATUS_COLORS } from "./operations/common";
import { ShipmentStatus } from "./operations/types";

interface VehicleLocation {
  latitude: number;
  longitude: number;
  recordedAt: string;
  speedKmh: number | null;
  address: string | null;
}

interface PublicTracking {
  company: string | null;
  number: string;
  status: ShipmentStatus;
  origin: string;
  destination: string;
  plannedPickup: string;
  plannedDelivery: string;
  steps: { status: ShipmentStatus; at: string }[];
  deliveredAt: string | null;
  recipientInitials: string | null;
  vehicleLocation: VehicleLocation | null;
}

/** Müşterinin gördüğü yol: faturalama ve kapanış onu ilgilendirmez, teslimde tamamlanır. */
const PATH: ShipmentStatus[] = ["PLANNED", "LOADED", "IN_TRANSIT", "DELIVERED"];
const DONE: ShipmentStatus[] = ["DELIVERED", "INVOICED", "CLOSED"];

class TrackingNotFound extends Error {}

/** Oturum gerektirmez; uygulamanın kimlik bilgisi kullanan istemcisi bilerek kullanılmaz. */
async function fetchTracking(tenant: string, token: string) {
  const response = await fetch(
    `/api/v1/public/tracking/${encodeURIComponent(tenant)}/${encodeURIComponent(token)}`,
    { credentials: "omit" },
  );
  if (response.status === 404) {
    throw new TrackingNotFound();
  }
  if (!response.ok) {
    throw new Error(String(response.status));
  }
  return (await response.json()) as PublicTracking;
}

export function TrackingPage() {
  const { t } = useTranslation();
  const { tenant = "", token = "" } = useParams();
  const tracking = useQuery({
    queryKey: ["public-tracking", tenant, token],
    queryFn: () => fetchTracking(tenant, token),
    retry: (count, error) => !(error instanceof TrackingNotFound) && count < 2,
    refetchInterval: (query) => {
      const status = query.state.data?.status;
      return status && status !== "CANCELLED" && !DONE.includes(status) ? 60_000 : false;
    },
  });
  const data = tracking.data;

  return (
    <CenteredCard title={t("tracking.title")} intro={data?.company ?? undefined}>
      {tracking.isPending && (
        <Stack sx={{ alignItems: "center", py: 3 }}>
          <CircularProgress aria-label={t("tracking.loading")} />
        </Stack>
      )}
      {tracking.error && (
        <Alert severity={tracking.error instanceof TrackingNotFound ? "warning" : "error"}>
          {tracking.error instanceof TrackingNotFound
            ? t("tracking.notFound")
            : t("tracking.unavailable")}
        </Alert>
      )}
      {data && <TrackingDetails data={data} />}
    </CenteredCard>
  );
}

function Recenter({ lat, lng }: { lat: number; lng: number }) {
  const map = useMap();
  useEffect(() => {
    map.setView([lat, lng], Math.max(map.getZoom(), 12));
  }, [lat, lng, map]);
  return null;
}

function VehicleLocationBox({ location }: { location: VehicleLocation | null }) {
  const { t } = useTranslation();

  if (!location) {
    return (
      <Box
        sx={{
          p: 1.5,
          borderRadius: 1.5,
          border: `1px solid ${TOKENS.divider}`,
          bgcolor: TOKENS.dialog.band,
        }}
      >
        <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
          <LocationOnIcon fontSize="small" color="action" aria-hidden />
          <Typography variant="body2" color="text.secondary">
            {t("tracking.location.empty")}
          </Typography>
        </Stack>
      </Box>
    );
  }

  const lat = Number(location.latitude);
  const lng = Number(location.longitude);
  const coordText = `${lat.toFixed(6)}, ${lng.toFixed(6)}`;
  const age = signalAge(location.recordedAt);
  const mapUrl = `https://www.openstreetmap.org/?mlat=${encodeURIComponent(lat.toFixed(6))}&mlon=${encodeURIComponent(lng.toFixed(6))}#map=13/${encodeURIComponent(lat.toFixed(6))}/${encodeURIComponent(lng.toFixed(6))}`;

  return (
    <Box
      sx={{
        p: 1.5,
        borderRadius: 1.5,
        border: `1px solid ${TOKENS.divider}`,
        bgcolor: TOKENS.dialog.band,
      }}
    >
      <Stack spacing={1.25}>
        <Stack
          direction="row"
          spacing={1}
          sx={{ alignItems: "center", justifyContent: "space-between", flexWrap: "wrap" }}
        >
          <Stack direction="row" spacing={0.75} sx={{ alignItems: "center" }}>
            <LocationOnIcon fontSize="small" color="primary" aria-hidden />
            <Typography variant="subtitle2">{t("tracking.location.title")}</Typography>
          </Stack>
          <Link
            href={mapUrl}
            target="_blank"
            rel="noopener noreferrer"
            underline="hover"
            sx={{ display: "inline-flex", alignItems: "center", gap: 0.5, fontSize: 12.5 }}
          >
            {t("tracking.location.openMap")}
            <OpenInNewIcon sx={{ fontSize: 14 }} aria-hidden />
          </Link>
        </Stack>

        <Stack spacing={0.25}>
          <Typography
            variant="body2"
            sx={{ fontWeight: 600, fontVariantNumeric: "tabular-nums" }}
            data-testid="tracking-coordinates"
          >
            {t("tracking.location.coordinates")}: {coordText}
          </Typography>
          {location.address && (
            <Typography variant="body2" color="text.secondary">
              {location.address}
            </Typography>
          )}
          <Typography variant="caption" color="text.secondary">
            {t("tracking.location.lastUpdated")}: {formatDateTime(location.recordedAt)}
            {location.speedKmh != null &&
              ` · ${t("tracking.location.speed", { value: Math.round(Number(location.speedKmh)) })}`}
          </Typography>
        </Stack>

        <Box
          sx={{
            height: 170,
            borderRadius: 1,
            overflow: "hidden",
            border: `1px solid ${TOKENS.divider}`,
          }}
        >
          <MapContainer
            center={[lat, lng]}
            zoom={12}
            style={{ height: "100%", width: "100%" }}
            scrollWheelZoom={false}
          >
            <TileLayer url={TILE_URL} attribution={TILE_ATTRIBUTION} />
            <Recenter lat={lat} lng={lng} />
            <CircleMarker
              center={[lat, lng]}
              radius={9}
              pathOptions={{
                color: "#ffffff",
                weight: 2,
                fillColor: SIGNAL_COLOR[age],
                fillOpacity: 0.95,
              }}
            />
          </MapContainer>
        </Box>
      </Stack>
    </Box>
  );
}

function TrackingDetails({ data }: { data: PublicTracking }) {
  const { t } = useTranslation();
  const reachedAt = (status: ShipmentStatus) =>
    [...data.steps].reverse().find((step) => step.status === status)?.at;
  const delivered = DONE.includes(data.status);
  const active = delivered ? PATH.length : PATH.indexOf(data.status) + 1;

  return (
    <Stack spacing={2.5}>
      <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
        <Typography variant="h6" component="h2">
          {data.number}
        </Typography>
        <Chip
          size="small"
          color={STATUS_COLORS[data.status]}
          label={
            delivered ? t("operations.status.DELIVERED") : t(`operations.status.${data.status}`)
          }
        />
      </Stack>
      <Typography>
        {data.origin} → {data.destination}
      </Typography>
      {data.status === "CANCELLED" ? (
        <Alert severity="warning">{t("tracking.cancelled")}</Alert>
      ) : (
        <>
          <VehicleLocationBox location={data.vehicleLocation} />
          <Stepper activeStep={active} orientation="vertical">
            {PATH.map((status) => {
              const at = reachedAt(status);
              return (
                <Step key={status} completed={PATH.indexOf(status) < active}>
                  <StepLabel optional={at ? formatDateTime(at) : undefined}>
                    {t(`operations.status.${status}`)}
                  </StepLabel>
                </Step>
              );
            })}
          </Stepper>
        </>
      )}
      <Stack spacing={0.5}>
        <Typography variant="body2" color="text.secondary">
          {t("tracking.plannedPickup")}: {formatDateTime(data.plannedPickup)}
        </Typography>
        <Typography variant="body2" color="text.secondary">
          {t("tracking.plannedDelivery")}: {formatDateTime(data.plannedDelivery)}
        </Typography>
      </Stack>
      {data.deliveredAt && (
        <Alert severity="success">
          {t("tracking.delivered", { at: formatDateTime(data.deliveredAt) })}
          {data.recipientInitials &&
            ` ${t("tracking.recipient", { name: data.recipientInitials })}`}
        </Alert>
      )}
    </Stack>
  );
}
