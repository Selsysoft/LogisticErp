import {
  Box,
  Button,
  Card,
  CardActionArea,
  CardContent,
  Chip,
  Link,
  Stack,
  Typography,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useSearchParams } from "react-router-dom";
import { apiGet, apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import {
  DataTable,
  FormDialog,
  formatAmount,
  formatDate,
  QueryState,
  SectionHeader,
  useCan,
} from "../finance/common";
import { DocumentMatrix } from "./DocumentMatrix";
import { RequiredDocumentsSection } from "./RequiredDocumentsSection";
import { SCORE_SETTINGS_ANCHOR } from "./score/ScoreSettingsSection";
import { FIXED_COST_ALLOCATIONS } from "./tour/tourTypes";
import { FleetSettings, Reminder } from "./types";
import { DOCS_MISSING, useDocumentIssues, useDriverOptions } from "./vehicleApi";

/**
 * Performans puanı ayarları Tanımlar ekranına taşındı (D-27); filo özetinde yalnız bağlantı kalır.
 * Tanımlar (finans) ekranını göremeyen kullanıcıya yalnız bilgi yazılır.
 */
export function ScoreSettingsLink() {
  const { t } = useTranslation();
  const canOpen = useCan("FINANCE_VIEW");
  return (
    <Box>
      <SectionHeader title={t("fleet.score.settings.title")}>
        {canOpen && (
          <Link
            component={RouterLink}
            to={`/finance/definitions#${SCORE_SETTINGS_ANCHOR}`}
            sx={{ alignSelf: "center" }}
          >
            {t("fleet.score.settings.link")}
          </Link>
        )}
      </SectionHeader>
      <Typography variant="body2" color="text.secondary">
        {canOpen ? t("fleet.score.settings.linkHint") : t("fleet.score.settings.managedElsewhere")}
      </Typography>
    </Box>
  );
}

/** Hatırlatma listesi araması (adreste `ara`). */
const REMINDER_SEARCH_KEY = "ara";

/**
 * Eksik belgeli araç/sürücü kartları (P4b-F2): bugünkü zorunlu belge sorunları; kart süzgeçli listeye
 * gider (araç: `?belge=eksik`, sürücü: `?durum=DOCS_MISSING`).
 */
function MissingDocumentCards() {
  const { t } = useTranslation();
  const vehicleIssues = useDocumentIssues("VEHICLE");
  const driverIssues = useDocumentIssues("DRIVER");
  const drivers = useDriverOptions(true);
  if (!vehicleIssues.data || !driverIssues.data || !drivers.data) return null;
  const vehicles = [...vehicleIssues.data.values()].filter((issues) => issues.length > 0).length;
  const driverCount = drivers.data.filter(
    (driver) =>
      driver.status !== "LEFT" &&
      ((driver.missingDocumentTypes ?? []).length > 0 ||
        (driverIssues.data.get(driver.id) ?? []).length > 0),
  ).length;
  const cards = [
    {
      key: "vehicles",
      label: t("fleet.overview.missingVehicles"),
      count: vehicles,
      to: `/fleet/vehicles?belge=${DOCS_MISSING}`,
    },
    {
      key: "drivers",
      label: t("fleet.overview.missingDrivers"),
      count: driverCount,
      to: "/fleet/drivers?durum=DOCS_MISSING",
    },
  ];
  return (
    <Box
      sx={{
        display: "grid",
        gap: 2,
        gridTemplateColumns: { xs: "1fr", sm: "repeat(2, minmax(0, 280px))" },
      }}
    >
      {cards.map((card) => (
        <Card key={card.key} variant="outlined">
          <CardActionArea
            component={RouterLink}
            to={card.to}
            aria-label={`${card.label}: ${card.count} · ${t("fleet.overview.showList")}`}
          >
            <CardContent>
              <Typography variant="h4" component="p" color={card.count > 0 ? "error" : "success"}>
                {card.count}
              </Typography>
              <Typography variant="body2" color="text.secondary">
                {card.label}
              </Typography>
              {card.count === 0 && (
                <Typography variant="caption" color="text.secondary">
                  {t("fleet.overview.allComplete")}
                </Typography>
              )}
            </CardContent>
          </CardActionArea>
        </Card>
      ))}
    </Box>
  );
}

export function FleetDashboardPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const canReport = useCan("REPORT_VIEW");
  const [editing, setEditing] = useState(false);
  const [params] = useSearchParams();
  const needle = (params.get(REMINDER_SEARCH_KEY) ?? "").trim().toLocaleLowerCase("tr");

  const reminders = useQuery({
    queryKey: ["fleet", "reminders"],
    queryFn: () => apiGet<Reminder[]>("/fleet/reminders"),
  });
  const settings = useQuery({
    queryKey: ["fleet", "settings"],
    queryFn: () => apiGet<FleetSettings>("/fleet/settings"),
  });
  const refresh = () => client.invalidateQueries({ queryKey: ["fleet"] });
  const save = useMutation({
    mutationFn: (values: FleetSettings) => apiRequest("PUT", "/fleet/settings", values),
    onSuccess: refresh,
  });

  const reminderLabel = (row: Reminder) =>
    row.docType ? t(`fleet.docType.${row.docType}`) : t(`fleet.reminderType.${row.type}`);
  const reminderRows = (reminders.data ?? []).filter(
    (row) =>
      !needle ||
      row.subjectName.toLocaleLowerCase("tr").includes(needle) ||
      reminderLabel(row).toLocaleLowerCase("tr").includes(needle),
  );
  const subjectPath = (row: Reminder) =>
    row.subjectType === "VEHICLE"
      ? `/fleet/vehicles/${row.subjectId}`
      : `/fleet/drivers/${row.subjectId}`;

  return (
    <Stack spacing={4}>
      <MissingDocumentCards />
      <Box>
        <SectionHeader title={t("fleet.sections.reminders")}>
          {(reminders.data?.length ?? 0) > 0 && (
            <UrlSearchField
              id="filo-hatirlatma-ara"
              urlKey={REMINDER_SEARCH_KEY}
              label={t("fleet.overview.searchReminders")}
            />
          )}
        </SectionHeader>
        <QueryState isPending={reminders.isPending} error={reminders.error} />
        {reminders.data && (
          <DataTable
            rows={reminderRows}
            rowKey={(row) => `${row.type}-${row.subjectId}-${row.docType ?? ""}`}
            empty={{
              title: needle
                ? t("fleet.overview.noRemindersFiltered")
                : t("fleet.overview.noReminders"),
            }}
            columns={[
              {
                header: t("fleet.field.subject"),
                render: (r) => (
                  <Link component={RouterLink} to={subjectPath(r)}>
                    {r.subjectName}
                  </Link>
                ),
              },
              {
                header: t("fleet.field.reminderType"),
                render: reminderLabel,
              },
              {
                header: t("finance.field.dueDate"),
                render: (r) =>
                  r.dueDate
                    ? formatDate(r.dueDate)
                    : `${formatAmount(r.currentKm ?? 0)} / ${formatAmount(r.dueKm ?? 0)} km`,
              },
              {
                header: t("finance.field.status"),
                render: (r) => (
                  <Chip
                    size="small"
                    color={r.overdue ? "error" : "warning"}
                    label={r.overdue ? t("fleet.status.overdue") : t("fleet.status.upcoming")}
                  />
                ),
              },
            ]}
          />
        )}
      </Box>
      <Box>
        <SectionHeader title={t("fleet.sections.settings")}>
          {canEdit && settings.data && (
            <Button variant="outlined" onClick={() => setEditing(true)}>
              {t("common.edit")}
            </Button>
          )}
        </SectionHeader>
        {save.isError && <ErrorState error={save.error} />}
        <QueryState isPending={settings.isPending} error={settings.error} />
        {settings.data && (
          <Stack spacing={0.5}>
            <div>{t("fleet.settings.reminderInfo", { days: settings.data.reminderDays })}</div>
            <div>
              {settings.data.reminderEmail
                ? t("fleet.settings.emailOn")
                : t("fleet.settings.emailOff")}
            </div>
            <div>
              {settings.data.fuelAllocationToTrips
                ? t("fleet.settings.fuelAllocationOn")
                : t("fleet.settings.fuelAllocationOff")}
            </div>
            <div>
              {settings.data.fixedCostAllocation === "DAILY_PRORATA"
                ? t("fleet.settings.fixedCostDailyInfo", { days: settings.data.restGapDays })
                : t("fleet.settings.fixedCostMonthlyInfo")}
            </div>
          </Stack>
        )}
      </Box>
      {settings.data && (
        <RequiredDocumentsSection
          settings={settings.data}
          canEdit={canEdit}
          onSaved={() => void refresh()}
        />
      )}
      {canReport && <DocumentMatrix />}
      <ScoreSettingsLink />
      {editing && settings.data && (
        <FormDialog
          title={t("fleet.sections.settings")}
          fields={[
            {
              name: "reminderDays",
              label: t("fleet.settings.reminderDays"),
              required: true,
              defaultValue: String(settings.data.reminderDays),
            },
            {
              name: "reminderEmail",
              label: t("fleet.settings.emailLabel"),
              type: "checkbox",
              defaultValue: settings.data.reminderEmail,
            },
            {
              name: "fuelAllocationToTrips",
              label: t("fleet.settings.fuelAllocationLabel"),
              type: "checkbox",
              defaultValue: settings.data.fuelAllocationToTrips ?? false,
            },
            {
              name: "fixedCostAllocation",
              label: t("fleet.settings.fixedCostAllocation"),
              type: "select",
              required: true,
              defaultValue: settings.data.fixedCostAllocation ?? "TOUR_MONTHLY",
              helperText: t("fleet.settings.fixedCostAllocationHint"),
              options: FIXED_COST_ALLOCATIONS.map((value) => ({
                value,
                label: t(`fleet.settings.fixedCostAllocationOption.${value}`),
              })),
            },
            {
              name: "restGapDays",
              label: t("fleet.settings.restGapDays"),
              type: "integer",
              required: true,
              defaultValue: String(settings.data.restGapDays ?? 5),
              helperText: t("fleet.settings.restGapDaysHint"),
              visibleWhen: (values) => values.fixedCostAllocation === "DAILY_PRORATA",
            },
          ]}
          onClose={() => setEditing(false)}
          onSubmit={(values, flags) => {
            const daily = values.fixedCostAllocation === "DAILY_PRORATA";
            const restGap = Number(values.restGapDays);
            if (daily && (!/^\d+$/.test(values.restGapDays) || restGap > 60)) {
              return Promise.reject(new Error(t("fleet.settings.restGapDaysInvalid")));
            }
            return apiRequest("PUT", "/fleet/settings", {
              reminderDays: values.reminderDays,
              reminderEmail: flags.reminderEmail,
              fuelAllocationToTrips: flags.fuelAllocationToTrips,
              fixedCostAllocation: values.fixedCostAllocation,
              // Günlük oran dışında eşik değiştirilmez (boş = mevcut değer korunur).
              restGapDays: daily ? restGap : null,
            });
          }}
          onSaved={() => {
            setEditing(false);
            void refresh();
          }}
        />
      )}
    </Stack>
  );
}
