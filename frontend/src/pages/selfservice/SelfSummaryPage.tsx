import { Box, Button, Chip, Link, Stack, Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { formatDate, today } from "../finance/common";
import { formatDateTime } from "../operations/common";
import { DRIVER_APP_PATH, SELF_PATHS } from "./access";
import { StaleNotice } from "../driver/QueueNotices";
import { useAccountSummary, useSelfProfile, useSelfTrips } from "./api";
import { BalanceAmount, Section, SelfError, TripStatusChip } from "./parts";
import { ReconciliationSection } from "./SelfReconciliation";
import type { DriverSelfDocument, DriverTripListItem, SelfTripStatus } from "./types";

const SOON_DAYS = 30;
/** Sefer uygulamasının (PWA) açtığı aktif sefer durumları; teklif orada yoktur. */
const APP_STATUSES: SelfTripStatus[] = ["PLANNED", "LOADED", "IN_TRANSIT"];

function addDays(iso: string, days: number) {
  const date = new Date(`${iso}T00:00:00Z`);
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
}

/** Belgenin süresi doldu mu / yaklaşıyor mu (bugün ve 30 gün, tarayıcı günü). */
export function documentState(expiresOn: string | null, day = today()): "expired" | "soon" | "ok" {
  if (!expiresOn) return "ok";
  if (expiresOn < day) return "expired";
  return expiresOn <= addDays(day, SOON_DAYS) ? "soon" : "ok";
}

function Row({ label, value }: { label: string; value: string | null | undefined }) {
  return (
    <Box
      sx={{
        display: "grid",
        gridTemplateColumns: "minmax(0, 2fr) minmax(0, 3fr)",
        gap: 1,
        py: 0.5,
      }}
    >
      <Typography component="dt" color="text.secondary">
        {label}
      </Typography>
      <Typography component="dd" sx={{ m: 0, overflowWrap: "anywhere" }}>
        {value || "—"}
      </Typography>
    </Box>
  );
}

function DocumentLine({ document }: { document: DriverSelfDocument }) {
  const { t } = useTranslation();
  const state = documentState(document.expiresOn);
  const name =
    document.name || t(`fleet.docType.${document.code}`, { defaultValue: document.code });
  return (
    <Stack
      component="li"
      direction="row"
      sx={{ py: 0.75, alignItems: "center", justifyContent: "space-between", gap: 1 }}
    >
      <Box sx={{ minWidth: 0 }}>
        <Typography>{name}</Typography>
        <Typography variant="body2" color="text.secondary">
          {document.expiresOn
            ? t("driverSelf.summary.expiresOn", { date: formatDate(document.expiresOn) })
            : t("driverSelf.summary.noExpiry")}
        </Typography>
      </Box>
      {state === "expired" && (
        <Chip size="small" color="error" label={t("driverSelf.summary.expired")} />
      )}
      {state === "soon" && (
        <Chip size="small" color="warning" label={t("driverSelf.summary.expiringSoon")} />
      )}
    </Stack>
  );
}

function NextTrip({ trip }: { trip: DriverTripListItem }) {
  const { t } = useTranslation();
  return (
    <Stack spacing={1}>
      <Stack direction="row" sx={{ alignItems: "center", gap: 1, flexWrap: "wrap" }}>
        <Link component={RouterLink} to={`${SELF_PATHS.trips}/${trip.id}`} variant="subtitle1">
          {trip.number}
        </Link>
        <TripStatusChip status={trip.status} />
        {!trip.confirmed && (
          <Chip size="small" variant="outlined" label={t("driverSelf.trips.notConfirmed")} />
        )}
      </Stack>
      <Typography>
        {trip.origin} → {trip.destination}
      </Typography>
      {trip.plannedPickup && (
        <Typography variant="body2" color="text.secondary">
          {t("driverSelf.trips.pickup")}: {formatDateTime(trip.plannedPickup)}
        </Typography>
      )}
      {APP_STATUSES.includes(trip.status) && (
        <Box>
          <Button
            variant="outlined"
            component={RouterLink}
            to={`${DRIVER_APP_PATH}/trips/${trip.id}`}
          >
            {t("driverSelf.summary.openInApp")}
          </Button>
        </Box>
      )}
    </Stack>
  );
}

/** Hesabım › Özet: kişisel bilgi, belgeler, açık avans ve sıradaki sefer. */
export function SelfSummaryPage() {
  const { t } = useTranslation();
  const profile = useSelfProfile();
  const summary = useAccountSummary(!profile.error);
  const account = summary.data?.value;
  const next = useSelfTrips("UPCOMING", 0, 1);
  const driver = profile.data;
  const open = account?.balances.filter((line) => line.amount > 0) ?? [];
  const nextTrip = next.data?.content[0];

  return (
    <Stack spacing={2}>
      <SelfError error={profile.error} />
      <ReconciliationSection enabled={!profile.error} />
      <Section
        title={t("driverSelf.summary.advance")}
        action={
          <Button variant="contained" component={RouterLink} to={`${SELF_PATHS.advances}?yeni=1`}>
            {t("driverSelf.summary.requestAdvance")}
          </Button>
        }
      >
        <SelfError error={summary.error} />
        {summary.data?.stale && <StaleNotice savedAt={summary.data.savedAt} />}
        {account &&
          (open.length ? (
            open.map((line) => <BalanceAmount key={line.currency} line={line} />)
          ) : (
            <Typography color="text.secondary">{t("driverSelf.summary.advanceNone")}</Typography>
          ))}
        {!!account?.openRequests && (
          <Typography variant="body2" sx={{ mt: 1 }}>
            {t("driverSelf.summary.openRequests", { count: account.openRequests })}
          </Typography>
        )}
      </Section>
      <Section title={t("driverSelf.summary.nextTrip")}>
        <SelfError error={next.error} />
        {next.data &&
          (nextTrip ? (
            <NextTrip trip={nextTrip} />
          ) : (
            <Typography color="text.secondary">{t("driverSelf.summary.noNextTrip")}</Typography>
          ))}
      </Section>
      {driver && (
        <Section title={t("driverSelf.summary.personal")}>
          <Box component="dl" sx={{ m: 0 }}>
            <Row label={t("driverSelf.summary.code")} value={driver.code} />
            <Row label={t("driverSelf.summary.phone")} value={driver.phone} />
            <Row label={t("driverSelf.summary.license")} value={driver.licenseClass} />
            <Row label={t("driverSelf.summary.company")} value={driver.companyName} />
            <Row label={t("driverSelf.summary.branch")} value={driver.branchName} />
            <Row
              label={t("driverSelf.summary.status")}
              value={t(`driverSelf.driverStatus.${driver.status}`)}
            />
            <Row label={t("driverSelf.summary.vehicle")} value={driver.currentVehiclePlate} />
            <Row label={t("driverSelf.summary.nationalId")} value={driver.nationalIdMasked} />
            <Row
              label={t("driverSelf.summary.address")}
              value={
                driver.hasAddress
                  ? t("driverSelf.summary.addressOnFile")
                  : t("driverSelf.summary.addressMissing")
              }
            />
          </Box>
        </Section>
      )}
      {driver && (
        <Section title={t("driverSelf.summary.documents")}>
          {driver.documents.length ? (
            <Box component="ul" sx={{ listStyle: "none", m: 0, p: 0 }}>
              {driver.documents.map((document) => (
                <DocumentLine
                  key={`${document.code}-${document.name ?? ""}-${document.expiresOn ?? ""}`}
                  document={document}
                />
              ))}
            </Box>
          ) : (
            <Typography color="text.secondary">{t("driverSelf.summary.noDocuments")}</Typography>
          )}
        </Section>
      )}
      <Section title={t("driverSelf.summary.salary")}>
        <Typography color="text.secondary">{t("driverSelf.summary.salaryLater")}</Typography>
      </Section>
    </Stack>
  );
}
