import CloseIcon from "@mui/icons-material/Close";
import {
  Box,
  Button,
  Drawer,
  IconButton,
  Link,
  Stack,
  Tab,
  Tabs,
  Typography,
  useMediaQuery,
  useTheme,
} from "@mui/material";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { KeyboardEvent, ReactNode, useState } from "react";
import { useTranslation } from "react-i18next";
import { useAvailability, useAvailabilityOptions } from "./availabilityOptions";
import { Link as RouterLink } from "react-router-dom";
import { MissingStatusIcon } from "../../components/completeness/MissingStatusIcon";
import { RecordTrail } from "../../components/RecordTrail";
import { SIDE_DRAWER_PAPER_OFFSET } from "../../components/sideDrawer";
import { apiGet, apiRequest } from "../../api/client";
import { orNull } from "../crm/common";
import { FilesSection } from "../crm/FilesSection";
import {
  DialogQueryFallback,
  FieldDef,
  FormDialog,
  QueryState,
  SectionHeader,
  today,
  useBranchOptions,
  useCan,
} from "../finance/common";
import { Page } from "../finance/types";
import { BlocksSection, DocumentsSection } from "./ResourceSections";
import { Driver, DriverAssignment, Vehicle } from "./types";
import { DriverStatementTab, DriverSummary, useDriverTabAccess } from "./DriverActivitySections";
import { DriverAdvancesTab, DriverLeavesTab } from "./advance/DriverRequestTabs";
import { DriverCollectionDialog } from "./DriverCollectionDialog";
import { AdvancePayDialog } from "./driverDialogs";
import { DriverUserSection } from "./DriverUserSection";
import { driverPayload } from "./driverForm";
import {
  MissingDocumentsBadge,
  PersonalSection,
  PersonnelDocumentsSection,
  VehicleHistorySection,
} from "./DriverSections";
import { AssignAssetDialog } from "./assets/AssignAssetDialog";
import { DriverLedgerTab } from "./ledger/DriverLedgerTab";
import { EntityChangeLogTab } from "./EntityChangeLogTab";
import { DriverSummaryCards } from "./DriverSummaryCards";
import { DRIVER_PARAM, DRIVER_TABS, DriverTab, useFleetDrawer } from "./fleetDrawerParams";

const P = "fleet.personnel";

export const DRIVER_STATUSES = ["ACTIVE", "ON_LEAVE", "LEFT"];

export function useDriverFields(driver?: Driver): FieldDef[] {
  const { t } = useTranslation();
  const { optionsFor } = useBranchOptions();
  const fields: FieldDef[] = [
    {
      name: "fullName",
      label: t("crm.field.fullName"),
      required: true,
      defaultValue: driver?.fullName ?? "",
    },
    { name: "phone", label: t("crm.field.phone"), defaultValue: driver?.phone ?? "" },
    {
      name: "licenseClass",
      label: t("fleet.field.licenseClass"),
      defaultValue: driver?.licenseClass ?? "",
    },
    {
      name: "status",
      label: t("finance.field.status"),
      type: "select",
      required: true,
      defaultValue: driver?.status ?? "ACTIVE",
      options: DRIVER_STATUSES.map((value) => ({ value, label: t(`fleet.driverStatus.${value}`) })),
    },
    {
      // 2.4: iş yeri zorunlu (sunucu @NotNull; şubesiz sürücü kapsam dışı kalırdı).
      name: "branchId",
      label: t("finance.field.branch"),
      type: "select",
      required: true,
      helperText: t(`${P}.field.branchHelp`),
      defaultValue: driver?.branchId ?? "",
      options: optionsFor(driver?.branchId),
    },
    {
      name: "hireDate",
      label: t(`${P}.field.hireDate`),
      type: "date",
      defaultValue: driver?.hireDate ?? "",
    },
    {
      name: "nationality",
      label: t(`${P}.field.nationality`),
      helperText: t(`${P}.field.nationalityHelp`),
      defaultValue: driver ? (driver.nationality ?? "") : "TR",
    },
    {
      // 2.10: düz değer forma gelmez; düzenlemede boş = kayıtlı değer korunur.
      name: "nationalId",
      label: t(`${P}.field.nationalId`),
      helperText: driver?.nationalIdMasked
        ? `${driver.nationalIdMasked} · ${t(`${P}.field.nationalIdKeepHelp`)}`
        : t(`${P}.field.nationalIdHelp`),
    },
    ...(driver?.nationalIdMasked
      ? [
          {
            name: "clearNationalId",
            label: t(`${P}.field.clearNationalId`),
            type: "checkbox" as const,
          },
        ]
      : []),
    {
      name: "address",
      label: t(`${P}.field.address`),
      helperText: driver?.hasAddress ? t(`${P}.field.addressKeepHelp`) : undefined,
    },
    ...(driver?.hasAddress
      ? [{ name: "clearAddress", label: t(`${P}.field.clearAddress`), type: "checkbox" as const }]
      : []),
  ];
  return driver
    ? fields
    : [{ name: "code", label: t("finance.field.code"), required: true }, ...fields];
}

/**
 * Sürücü çekmecesi adres kancası:
 * `?surucu=<id>&sekme=genel|belgeler|esleme|dokum|avanslar|izinler|ekstre`.
 */
export function useDriverDrawer() {
  return useFleetDrawer(DRIVER_PARAM, DRIVER_TABS);
}

/**
 * Sürücüden araç eşlemesi: mevcut araç eşleme ucunu (`POST /fleet/vehicles/{id}/drivers`) kullanır;
 * aracın önceki sürücüsü ve sürücünün önceki aracı sunucuda kapanır.
 */
function DriverAssignmentsTab({ driverId }: { driverId: string }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const [assigning, setAssigning] = useState(false);
  const history = useQuery({
    queryKey: ["fleet", "driver-vehicles", driverId],
    queryFn: () => apiGet<DriverAssignment[]>(`/fleet/drivers/${driverId}/vehicles`),
  });
  const vehicles = useQuery({
    queryKey: ["fleet", "vehicles", "driver-options"],
    queryFn: () => apiGet<Page<Vehicle>>("/fleet/vehicles?size=200&sort=plate"),
    // Sürücü yalnız çekici/kamyon/kamyonete atanır; dorse sürücüsüzdür.
    select: (page) => page.content.filter((v) => v.kind !== "TRAILER"),
    enabled: assigning,
  });
  // 2026-12-02: bugün seferde ya da belgesi engelleyen araçlar varsayılan gizlenir.
  const vehicleAvailability = useAvailability("VEHICLE", undefined, undefined, assigning);
  const vehiclePickOptions = useAvailabilityOptions(
    (vehicles.data ?? []).map((v) => ({ value: v.id, label: v.plate })),
    vehicleAvailability.data,
  );
  const current = history.data?.find((a) => a.validTo === null);
  return (
    <Stack spacing={2}>
      {canEdit && (
        <SectionHeader
          title={
            current
              ? t("fleet.card.currentVehicle", { plate: current.vehiclePlate ?? "—" })
              : t("fleet.card.noVehicle")
          }
        >
          <Button variant="outlined" onClick={() => setAssigning(true)}>
            {current ? t("fleet.card.changeVehicle") : t("fleet.card.assignVehicle")}
          </Button>
        </SectionHeader>
      )}
      <QueryState isPending={false} error={history.error ?? vehicleAvailability.error} />
      <VehicleHistorySection driverId={driverId} />
      {assigning && !vehicles.data && (
        <DialogQueryFallback
          title={current ? t("fleet.card.changeVehicle") : t("fleet.card.assignVehicle")}
          isPending={!vehicles.error && vehicles.isPending}
          error={vehicles.error}
          onClose={() => setAssigning(false)}
        />
      )}
      {assigning && vehicles.data && (
        <FormDialog
          title={current ? t("fleet.card.changeVehicle") : t("fleet.card.assignVehicle")}
          fields={[
            {
              name: "vehicleId",
              searchable: true,
              label: t("fleet.card.vehicle"),
              type: "select",
              required: true,
              options: vehiclePickOptions,
            },
            {
              name: "validFrom",
              label: t("fleet.vehicleField.validFrom"),
              type: "date",
              required: true,
              defaultValue: today(),
              helperText: t("fleet.vehicleCard.assignHint"),
            },
            { name: "note", label: t("fleet.vehicleField.note"), defaultValue: "" },
          ]}
          onClose={() => setAssigning(false)}
          onSubmit={(values) =>
            apiRequest("POST", `/fleet/vehicles/${values.vehicleId}/drivers`, {
              driverId,
              validFrom: values.validFrom,
              note: orNull(values.note),
            })
          }
          onSaved={() => {
            setAssigning(false);
            void client.invalidateQueries({ queryKey: ["fleet"] });
          }}
        />
      )}
    </Stack>
  );
}

function DriverGeneralTab({ driver }: { driver: Driver }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  // P4b-B2a: avans ödemesi ödeme izniyle (FINANCE_PAYMENT_CREATE).
  const canPay = useCan("FINANCE_PAYMENT_CREATE");
  const canCollect = canEdit || canPay;
  const [editing, setEditing] = useState(false);
  const [advancing, setAdvancing] = useState(false);
  const [collecting, setCollecting] = useState(false);
  const [assigningAsset, setAssigningAsset] = useState(false);
  const fields = useDriverFields(driver);
  return (
    <Stack spacing={3}>
      {(canEdit || canPay) && (
        <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
          {canEdit && (
            <Button variant="outlined" onClick={() => setEditing(true)}>
              {t("common.edit")}
            </Button>
          )}
          {canPay && driver.status !== "LEFT" && (
            <Button variant="outlined" onClick={() => setAdvancing(true)}>
              {t("fleet.action.giveAdvance")}
            </Button>
          )}
          {canCollect && driver.status !== "LEFT" && (
            <Button variant="outlined" onClick={() => setCollecting(true)}>
              {t("fleet.action.collectFromCustomer")}
            </Button>
          )}
          {canEdit && driver.status !== "LEFT" && (
            <Button variant="outlined" onClick={() => setAssigningAsset(true)}>
              {t("assets.assign.title")}
            </Button>
          )}
        </Stack>
      )}
      <DriverSummary driver={driver} />
      <PersonalSection driver={driver} />
      <DriverUserSection driverId={driver.id} />
      {assigningAsset && (
        <AssignAssetDialog
          target={{ kind: "DRIVER", id: driver.id, label: driver.fullName }}
          onClose={() => setAssigningAsset(false)}
        />
      )}
      {advancing && <AdvancePayDialog driver={driver} onClose={() => setAdvancing(false)} />}
      {collecting && (
        <DriverCollectionDialog
          driverId={driver.id}
          driverName={driver.fullName}
          onClose={() => setCollecting(false)}
        />
      )}
      {editing && (
        <FormDialog
          title={t("common.edit")}
          fields={fields}
          onClose={() => setEditing(false)}
          onSubmit={(values, flags) =>
            apiRequest("PUT", `/fleet/drivers/${driver.id}`, driverPayload(values, flags))
          }
          onSaved={() => {
            setEditing(false);
            void client.invalidateQueries({ queryKey: ["fleet"] });
          }}
        />
      )}
    </Stack>
  );
}

function DriverDocumentsTab({ driverId }: { driverId: string }) {
  return (
    <Stack spacing={3}>
      <PersonnelDocumentsSection driverId={driverId} />
      <DocumentsSection subject="DRIVER" id={driverId} />
      <BlocksSection subject="DRIVER" id={driverId} />
      <FilesSection ownerType="DRIVER" ownerId={driverId} editPermission="FLEET_EDIT" />
    </Stack>
  );
}

/**
 * Sürücü kartı (P4-UI1b, P4b-F2): Genel (özet, kişisel bilgi, kullanıcı, düzenleme, avans), Belgeler
 * (personel belgeleri, uyum belgeleri + dosya, takvim, dosyalar), Eşleme (araç ata/değiştir + geçmiş),
 * Döküm (sefer, masraf, avans, harcırah, prim), Avanslar ve İzinler (P4b-F3a), Ekstre (izne göre). Çekmece ve
 * `DriverDetailPage` aynı bileşeni kullanır.
 */
export function DriverCard({
  driverId,
  tab,
  onTab,
  idPrefix,
  titleId,
  actions,
}: {
  driverId: string;
  tab: DriverTab;
  onTab: (tab: DriverTab) => void;
  idPrefix: string;
  titleId: string;
  actions?: ReactNode;
}) {
  const { t } = useTranslation();
  const driver = useQuery({
    queryKey: ["fleet", "drivers", "detail", driverId],
    queryFn: () => apiGet<Driver>(`/fleet/drivers/${driverId}`),
  });
  const data = driver.data;
  const access = useDriverTabAccess();
  const tabs = DRIVER_TABS.filter((key) => access[key] !== false);
  // Özet kartından döküm sekmesine geçerken taşınan tür süzgeci.
  const [ledgerType, setLedgerType] = useState("");
  // İzni olmayan sekme adreste olsa da ilk sekme çizilir.
  const shown: DriverTab = tabs.includes(tab) ? tab : tabs[0];
  return (
    <Box>
      <Stack
        direction="row"
        spacing={1}
        useFlexGap
        sx={{ alignItems: "center", justifyContent: "space-between", flexWrap: "wrap", mb: 1 }}
      >
        <Stack direction="row" spacing={1} sx={{ alignItems: "center", minWidth: 0 }}>
          <Typography id={titleId} variant="h6" component="h2">
            {data
              ? `${data.code} · ${data.fullName} · ${t(`fleet.driverStatus.${data.status}`)}`
              : t("fleet.card.driverTitle")}
          </Typography>
          {data && <MissingDocumentsBadge codes={data.missingDocumentTypes ?? []} />}
          <MissingStatusIcon missing={data?.missing} />
        </Stack>
        {actions}
      </Stack>
      <QueryState isPending={driver.isPending} error={driver.error} />
      {data && (
        <>
          {access.dokum && (
            <DriverSummaryCards
              driverId={data.id}
              onSelectType={(type) => {
                setLedgerType(type);
                onTab("dokum");
              }}
            />
          )}
          <Tabs
            value={shown}
            onChange={(_, next: DriverTab) => onTab(next)}
            variant="scrollable"
            allowScrollButtonsMobile
            aria-label={t("fleet.card.driverTabsLabel")}
            sx={{ mb: 2, borderBottom: 1, borderColor: "divider" }}
          >
            {tabs.map((key) => (
              <Tab
                key={key}
                value={key}
                id={`${idPrefix}-tab-${key}`}
                aria-controls={`${idPrefix}-panel-${key}`}
                label={t(`fleet.card.driverTab.${key}`)}
              />
            ))}
          </Tabs>
          <Box
            role="tabpanel"
            id={`${idPrefix}-panel-${shown}`}
            aria-labelledby={`${idPrefix}-tab-${shown}`}
          >
            {shown === "genel" && <DriverGeneralTab driver={data} />}
            {shown === "belgeler" && <DriverDocumentsTab driverId={data.id} />}
            {shown === "esleme" && <DriverAssignmentsTab driverId={data.id} />}
            {shown === "dokum" && (
              <DriverLedgerTab key={ledgerType} driverId={data.id} initialType={ledgerType} />
            )}
            {shown === "avanslar" && <DriverAdvancesTab driver={data} />}
            {shown === "izinler" && <DriverLeavesTab driver={data} />}
            {shown === "ekstre" && <DriverStatementTab driver={data} />}
            {shown === "gunluk" && <EntityChangeLogTab subject="driver" id={data.id} />}
          </Box>
          <RecordTrail
            createdByName={data.createdByName}
            createdAt={data.createdAt}
            updatedByName={data.updatedByName}
            updatedAt={data.updatedAt}
          />
        </>
      )}
    </Box>
  );
}

/** Sürücü listesinin sağ çekmecesi (geniş ekranda kalıcı, mobilde geçici). */
export function DriverDrawer() {
  const { t } = useTranslation();
  const { id, tab, setTab, close } = useDriverDrawer();
  const mobile = useMediaQuery(useTheme().breakpoints.down("md"));
  return (
    <Drawer
      anchor="right"
      variant={mobile ? "temporary" : "persistent"}
      open={!!id}
      onClose={mobile ? close : undefined}
      slotProps={{
        paper: {
          sx: { width: { xs: "100%", md: 760 }, p: 2, boxShadow: 8, ...SIDE_DRAWER_PAPER_OFFSET },
          role: "region",
          "aria-labelledby": "surucu-cekmece-baslik",
          onKeyDown: (event: KeyboardEvent) => {
            if (event.key === "Escape") {
              close();
            }
          },
        },
      }}
    >
      {id && (
        <DriverCard
          key={id}
          driverId={id}
          tab={tab}
          onTab={setTab}
          idPrefix="surucu"
          titleId="surucu-cekmece-baslik"
          actions={
            <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
              <Link component={RouterLink} to={`/fleet/drivers/${id}?sekme=${tab}`}>
                {t("fleet.card.openPage")}
              </Link>
              <IconButton aria-label={t("fleet.card.close")} onClick={close}>
                <CloseIcon />
              </IconButton>
            </Stack>
          }
        />
      )}
    </Drawer>
  );
}
