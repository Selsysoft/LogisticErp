import ArrowBackIcon from "@mui/icons-material/ArrowBack";
import {
  Box,
  Button,
  Card,
  CardActionArea,
  CardContent,
  Chip,
  Link,
  Pagination,
  Stack,
  ToggleButton,
  ToggleButtonGroup,
  Typography,
} from "@mui/material";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useParams, useSearchParams } from "react-router-dom";
import { EmptyState } from "../../components/EmptyState";
import { formatAmount } from "../finance/common";
import { formatDateTime } from "../operations/common";
import { SELF_PATHS } from "./access";
import { useSelfTrip, useSelfTrips } from "./api";
import { Section, SelfError, TripStatusChip } from "./parts";
import type { DriverTripListItem, DriverTripStop, TripScope } from "./types";

const PAST = "gecmis";

/** Adres: `?donem=gecmis` geçmiş seferler, `?sayfa=N` (1'den) sayfa. */
function useTripParams() {
  const [params, setParams] = useSearchParams();
  const scope: TripScope = params.get("donem") === PAST ? "PAST" : "UPCOMING";
  const page = Math.max(1, Number(params.get("sayfa")) || 1);
  const update = (next: { scope?: TripScope; page?: number }) => {
    const target = new URLSearchParams(params);
    const nextScope = next.scope ?? scope;
    if (nextScope === "PAST") target.set("donem", PAST);
    else target.delete("donem");
    const nextPage = next.scope && next.scope !== scope ? 1 : (next.page ?? page);
    if (nextPage > 1) target.set("sayfa", String(nextPage));
    else target.delete("sayfa");
    setParams(target, { replace: true });
  };
  return { scope, page, update };
}

/** Teslim adresi (liste yanıtındaki `destinationStop`); girilmemişse açıkça belirtilir. */
function TripAddress({ trip }: { trip: DriverTripListItem }) {
  const { t } = useTranslation();
  const stop = trip.destinationStop;
  const place = stop ? [stop.district, stop.city].filter(Boolean).join(" / ") : "";
  const line = stop ? [stop.name, stop.address, place].filter(Boolean).join(", ") : "";
  return (
    <Typography variant="body2" sx={{ overflowWrap: "anywhere" }}>
      {t("driverSelf.trips.deliveryAddress")}: {line || t("driverSelf.trips.noDeliveryAddress")}
    </Typography>
  );
}

function TripCard({ trip }: { trip: DriverTripListItem }) {
  const { t } = useTranslation();
  const map = trip.destinationStop ? mapUrl(trip.destinationStop) : null;
  return (
    <Card variant="outlined" component="li">
      <CardActionArea
        component={RouterLink}
        to={`${SELF_PATHS.trips}/${trip.id}`}
        aria-label={t("driverSelf.trips.open", { number: trip.number })}
      >
        <CardContent>
          <Stack direction="row" sx={{ alignItems: "center", gap: 1, flexWrap: "wrap", mb: 0.5 }}>
            <Typography variant="subtitle1" component="span" sx={{ fontWeight: 600 }}>
              {trip.number}
            </Typography>
            <TripStatusChip status={trip.status} />
            {!trip.confirmed && (
              <Chip size="small" variant="outlined" label={t("driverSelf.trips.notConfirmed")} />
            )}
          </Stack>
          <Typography>
            {trip.origin} → {trip.destination}
          </Typography>
          <Typography variant="body2" color="text.secondary">
            {[
              trip.plannedPickup &&
                `${t("driverSelf.trips.pickup")}: ${formatDateTime(trip.plannedPickup)}`,
              trip.plannedDelivery &&
                `${t("driverSelf.trips.delivery")}: ${formatDateTime(trip.plannedDelivery)}`,
              trip.vehiclePlate && `${t("driverSelf.trips.vehicle")}: ${trip.vehiclePlate}`,
            ]
              .filter(Boolean)
              .join(" · ")}
          </Typography>
          <TripAddress trip={trip} />
        </CardContent>
      </CardActionArea>
      {map && (
        <Box sx={{ px: 2, pb: 1 }}>
          <Link href={map} target="_blank" rel="noopener noreferrer">
            {t("driverSelf.trip.map")}
          </Link>
        </Box>
      )}
    </Card>
  );
}

/** Hesabım › Seferlerim: gelecek/geçmiş, sayfalı; ayrıntıda duraklar. */
export function SelfTripsPage() {
  const { t } = useTranslation();
  const { scope, page, update } = useTripParams();
  const trips = useSelfTrips(scope, page - 1);
  const data = trips.data;

  return (
    <Stack spacing={2}>
      <ToggleButtonGroup
        exclusive
        value={scope}
        onChange={(_, value: TripScope | null) => value && update({ scope: value })}
        aria-label={t("driverSelf.trips.scopeLabel")}
        fullWidth
      >
        <ToggleButton value="UPCOMING">{t("driverSelf.trips.upcoming")}</ToggleButton>
        <ToggleButton value="PAST">{t("driverSelf.trips.past")}</ToggleButton>
      </ToggleButtonGroup>
      <SelfError error={trips.error} />
      {data && data.content.length === 0 && (
        <EmptyState
          dense
          title={
            scope === "PAST" ? t("driverSelf.trips.emptyPast") : t("driverSelf.trips.emptyUpcoming")
          }
          description={scope === "UPCOMING" ? t("driverSelf.trips.emptyUpcomingHint") : undefined}
        />
      )}
      {data && data.content.length > 0 && (
        <Stack component="ul" spacing={1.5} sx={{ listStyle: "none", m: 0, p: 0 }}>
          {scope === "PAST"
            ? byMonth(data.content).map(([month, items]) => (
                <li key={month}>
                  <Typography
                    variant="subtitle2"
                    color="text.secondary"
                    sx={{ textTransform: "capitalize", mt: 1, mb: 1 }}
                  >
                    {month}
                  </Typography>
                  <Stack component="ul" spacing={1.5} sx={{ listStyle: "none", m: 0, p: 0 }}>
                    {items.map((trip) => (
                      <TripCard key={trip.id} trip={trip} />
                    ))}
                  </Stack>
                </li>
              ))
            : data.content.map((trip) => <TripCard key={trip.id} trip={trip} />)}
        </Stack>
      )}
      {data && data.totalPages > 1 && (
        <Box sx={{ display: "flex", justifyContent: "center" }}>
          <Pagination
            count={data.totalPages}
            page={page}
            onChange={(_, value) => update({ page: value })}
          />
        </Box>
      )}
    </Stack>
  );
}

/** Geçmiş seferler ay başlıklarıyla (sofor.md SFR-014); sıra sunucudaki gibi kalır. */
export function byMonth(trips: DriverTripListItem[]): [string, DriverTripListItem[]][] {
  const groups = new Map<string, DriverTripListItem[]>();
  for (const trip of trips) {
    const at = trip.plannedPickup ? new Date(trip.plannedPickup) : null;
    const key = at
      ? at.toLocaleDateString("tr-TR", {
          month: "long",
          year: "numeric",
          timeZone: "Europe/Istanbul",
        })
      : "—";
    groups.set(key, [...(groups.get(key) ?? []), trip]);
  }
  return [...groups.entries()];
}

/** Koordinatlı durakta harita bağlantısı (OpenStreetMap; telefonda tarayıcıda açılır). */
export function mapUrl(stop: Pick<DriverTripStop, "latitude" | "longitude">): string | null {
  if (stop.latitude == null || stop.longitude == null) return null;
  return `https://www.openstreetmap.org/?mlat=${stop.latitude}&mlon=${stop.longitude}`;
}

function StopItem({ stop }: { stop: DriverTripStop }) {
  const { t } = useTranslation();
  const map = mapUrl(stop);
  const place = [stop.district, stop.city].filter(Boolean).join(" / ");
  return (
    <Box component="li" sx={{ py: 1, borderTop: 1, borderColor: "divider" }}>
      <Stack direction="row" sx={{ alignItems: "center", gap: 1, flexWrap: "wrap" }}>
        <Typography sx={{ fontWeight: 600 }}>
          {stop.sequenceNo}. {t(`driverSelf.trip.stopKind.${stop.kind}`)}
          {stop.name ? ` · ${stop.name}` : ""}
        </Typography>
        <Chip
          size="small"
          variant="outlined"
          label={t(`driverSelf.trip.stopStatus.${stop.status}`)}
        />
      </Stack>
      {stop.address || place ? (
        <Typography sx={{ overflowWrap: "anywhere" }}>
          {[stop.address, place].filter(Boolean).join(", ")}
        </Typography>
      ) : (
        <Typography color="text.secondary">{t("driverSelf.trip.noAddress")}</Typography>
      )}
      {stop.plannedAt && (
        <Typography variant="body2" color="text.secondary">
          {t("driverSelf.trip.planned", { date: formatDateTime(stop.plannedAt) })}
        </Typography>
      )}
      {(stop.contactName || stop.contactPhone) && (
        <Typography variant="body2">
          {t("driverSelf.trip.contact")}: {stop.contactName}
          {stop.contactPhone && (
            <>
              {" "}
              <Link href={`tel:${stop.contactPhone.replace(/\s+/g, "")}`}>{stop.contactPhone}</Link>
            </>
          )}
        </Typography>
      )}
      {map && (
        <Button
          size="small"
          href={map}
          target="_blank"
          rel="noopener noreferrer"
          sx={{ mt: 0.5, px: 0 }}
        >
          {t("driverSelf.trip.map")}
        </Button>
      )}
    </Box>
  );
}

/** Hesabım › Seferlerim › ayrıntı: fiyat ve cari yok; başkasının seferi 404. */
export function SelfTripDetailPage() {
  const { t } = useTranslation();
  const { id = "" } = useParams();
  const trip = useSelfTrip(id);
  const data = trip.data;

  return (
    <Stack spacing={2}>
      <Box>
        <Button component={RouterLink} to={SELF_PATHS.trips} startIcon={<ArrowBackIcon />}>
          {t("driverSelf.trip.back")}
        </Button>
      </Box>
      <SelfError error={trip.error} />
      {data && (
        <>
          <Section title={data.number} action={<TripStatusChip status={data.status} />}>
            {!data.confirmed && (
              <Chip
                size="small"
                variant="outlined"
                label={t("driverSelf.trips.notConfirmed")}
                sx={{ mb: 1 }}
              />
            )}
            <Typography variant="subtitle1">
              {data.origin} → {data.destination}
            </Typography>
            {data.plannedPickup && (
              <Typography variant="body2" color="text.secondary">
                {t("driverSelf.trips.pickup")}: {formatDateTime(data.plannedPickup)}
              </Typography>
            )}
            {data.plannedDelivery && (
              <Typography variant="body2" color="text.secondary">
                {t("driverSelf.trips.delivery")}: {formatDateTime(data.plannedDelivery)}
              </Typography>
            )}
            {data.shipperName && (
              <Typography variant="body2">
                {t("driverSelf.trip.shipper")}: {data.shipperName}
              </Typography>
            )}
            {data.consigneeName && (
              <Typography variant="body2">
                {t("driverSelf.trip.consignee")}: {data.consigneeName}
              </Typography>
            )}
          </Section>
          <Section title={t("driverSelf.trip.stops")}>
            {data.stops.length ? (
              <Box component="ol" sx={{ listStyle: "none", m: 0, p: 0 }}>
                {data.stops.map((stop) => (
                  <StopItem key={stop.sequenceNo} stop={stop} />
                ))}
              </Box>
            ) : (
              <Typography color="text.secondary">{t("driverSelf.trip.noStops")}</Typography>
            )}
          </Section>
          {data.legs.length > 0 && (
            <Section title={t("driverSelf.trip.legs")}>
              <Box component="ol" sx={{ m: 0, pl: 3 }}>
                {data.legs.map((leg) => (
                  <li key={leg.sequenceNo}>
                    <Typography>
                      {leg.origin} → {leg.destination}
                      {leg.plate ? ` · ${leg.plate}` : ""}
                    </Typography>
                  </li>
                ))}
              </Box>
            </Section>
          )}
          {!!data.myFees?.length && (
            <Section title={t("driverSelf.trip.myFees")}>
              {data.myFees.map((fee, index) => (
                <Typography key={index}>
                  {formatAmount(fee.amount)} {fee.currency}
                </Typography>
              ))}
            </Section>
          )}
          {!!data.myExpenses?.length && (
            <Section title={t("driverSelf.trip.myExpenses")}>
              <Box component="ul" sx={{ m: 0, pl: 3 }}>
                {data.myExpenses.map((expense, index) => (
                  <li key={index}>
                    <Typography>
                      {t(`driver.expenseKind.${expense.kind}`, { defaultValue: expense.kind })} ·{" "}
                      {formatAmount(expense.amount)} {expense.currency} ·{" "}
                      {t(`driverSelf.trip.expenseStatus.${expense.status}`)}
                    </Typography>
                  </li>
                ))}
              </Box>
            </Section>
          )}
          {data.cargo.length > 0 && (
            <Section title={t("driverSelf.trip.cargo")}>
              <Box component="ul" sx={{ m: 0, pl: 3 }}>
                {data.cargo.map((item, index) => (
                  <li key={`${item.description}-${index}`}>
                    <Typography>
                      {item.description}
                      {item.weightKg != null
                        ? ` · ${t("driverSelf.trip.weight", { weight: formatAmount(item.weightKg) })}`
                        : ""}
                    </Typography>
                  </li>
                ))}
              </Box>
            </Section>
          )}
        </>
      )}
    </Stack>
  );
}
