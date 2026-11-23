import CloseIcon from "@mui/icons-material/Close";
import { Box, Drawer, IconButton, Link, Stack, Tab, Tabs, Typography } from "@mui/material";
import { KeyboardEvent, ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import {
  MissingStatusIcon,
  type MissingItem,
} from "../../components/completeness/MissingStatusIcon";
import { RecordTrail } from "../../components/RecordTrail";
import { SIDE_DRAWER_PAPER_OFFSET } from "../../components/sideDrawer";
import { QueryState } from "../finance/common";
import { VehicleRebillWarning } from "../operations/RebillWarning";
import { useFleetDrawer, VEHICLE_PARAM, VEHICLE_TABS, VehicleTab } from "./fleetDrawerParams";
import { useVehicle } from "./vehicleApi";
import { VehicleStatusChip } from "./vehicleForm";
import { VehicleOperationBar } from "./vehicleOperation";
import {
  AssignmentsTab,
  DeviceTab,
  FuelTab,
  OdometerTab,
  VehicleDocumentsTab,
  VehicleGeneralTab,
} from "./VehicleSections";

/** Araç çekmecesi adres kancası: `?arac=<id>&sekme=genel|esleme|km|belgeler|cihaz|yakit`. */
export function useVehicleDrawer() {
  return useFleetDrawer(VEHICLE_PARAM, VEHICLE_TABS);
}

/**
 * Araç kartı (P4-UI1b, tek ekran): genel bilgi düzenleme, eşleme ata/değiştir + geçmiş, km girişi +
 * geçmiş, belgeler (tür + dosya + bitiş + kalan gün), takip cihazı ve yakıt sekmeleri. Çekmece ve
 * `VehicleDetailPage` aynı bileşeni kullanır; `idPrefix` sekme kimliklerini ayırır.
 */
export function VehicleCard({
  vehicleId,
  tab,
  onTab,
  idPrefix,
  titleId,
  actions,
  missing,
}: {
  missing?: MissingItem[];
  vehicleId: string;
  tab: VehicleTab;
  onTab: (tab: VehicleTab) => void;
  idPrefix: string;
  titleId: string;
  actions?: ReactNode;
}) {
  const { t } = useTranslation();
  const vehicle = useVehicle(vehicleId);
  const data = vehicle.data;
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
              ? `${data.plate} · ${t(`fleet.vehicleKind.${data.kind}`)}`
              : t("fleet.card.vehicleTitle")}
          </Typography>
          {data && <VehicleStatusChip status={data.status} />}
          <MissingStatusIcon missing={missing ?? data?.missing} />
        </Stack>
        {actions}
      </Stack>
      <QueryState isPending={vehicle.isPending} error={vehicle.error} />
      {data && (
        <>
          <VehicleOperationBar vehicle={data} />
          <VehicleRebillWarning vehicleId={data.id} />
          <Tabs
            value={tab}
            onChange={(_, next: VehicleTab) => onTab(next)}
            variant="scrollable"
            allowScrollButtonsMobile
            aria-label={t("fleet.vehicleCard.tabsLabel")}
            sx={{ mb: 2, borderBottom: 1, borderColor: "divider" }}
          >
            {VEHICLE_TABS.map((key) => (
              <Tab
                key={key}
                value={key}
                id={`${idPrefix}-tab-${key}`}
                aria-controls={`${idPrefix}-panel-${key}`}
                label={t(`fleet.card.vehicleTab.${key}`)}
              />
            ))}
          </Tabs>
          <Box
            role="tabpanel"
            id={`${idPrefix}-panel-${tab}`}
            aria-labelledby={`${idPrefix}-tab-${tab}`}
          >
            {tab === "genel" && <VehicleGeneralTab vehicle={data} />}
            {tab === "esleme" && <AssignmentsTab vehicle={data} />}
            {tab === "km" && <OdometerTab vehicleId={data.id} />}
            {tab === "belgeler" && <VehicleDocumentsTab vehicleId={data.id} />}
            {tab === "cihaz" && <DeviceTab vehicle={data} />}
            {tab === "yakit" && <FuelTab vehicleId={data.id} />}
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

/** Araç listesinin sağ çekmecesi (kalıcı, modal değil): liste etkin kalır, başka satıra geçilebilir. */
export function VehicleDrawer({ missing }: { missing?: MissingItem[] } = {}) {
  const { t } = useTranslation();
  const { id, tab, setTab, close } = useVehicleDrawer();
  return (
    <Drawer
      anchor="right"
      variant="persistent"
      open={!!id}
      slotProps={{
        paper: {
          sx: { width: { xs: "100%", md: 760 }, p: 2, boxShadow: 8, ...SIDE_DRAWER_PAPER_OFFSET },
          role: "region",
          "aria-labelledby": "arac-cekmece-baslik",
          onKeyDown: (event: KeyboardEvent) => {
            if (event.key === "Escape") {
              close();
            }
          },
        },
      }}
    >
      {id && (
        <VehicleCard
          key={id}
          vehicleId={id}
          tab={tab}
          onTab={setTab}
          idPrefix="arac"
          titleId="arac-cekmece-baslik"
          missing={missing}
          actions={
            <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
              <Link component={RouterLink} to={`/fleet/vehicles/${id}?sekme=${tab}`}>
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
