import {
  Autocomplete,
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Stack,
  Tab,
  Tabs,
  TextField,
} from "@mui/material";
import { ReactNode, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useSearchParams } from "react-router-dom";
import { apiGet } from "../../api/client";
import { useDriverOptions } from "../../components/costs/costsApi";
import { EmptyState } from "../../components/EmptyState";
import { ClientFacetAccessors } from "../../components/filters/clientFacets";
import { FacetFilterBar, FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { useHybridList } from "../../components/filters/hybridList";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import { QueryState, SectionHeader } from "../finance/common";
import { Page } from "../finance/types";
import { useActiveCompanyId } from "../../auth/companyStore";
import { requestKeys, RequestAccess, useRequestAccess } from "../fleet/advance/requestApi";
import { AdvanceRequestDialog, LeaveRequestDialog } from "../fleet/advance/RequestDialogs";
import { AdvanceRequestTable, LeaveRequestTable } from "../fleet/advance/RequestTables";
import type { Driver } from "../fleet/types";
import {
  ADVANCE_STATUSES,
  AdvanceRequest,
  LEAVE_STATUSES,
  LEAVE_TYPES,
  LeaveRequest,
} from "../fleet/advance/types";
import { useListEmpty } from "./listTools";

const R = "fleet.requests";
const D = "fleet.driverOps";

/** Alt liste anahtarı: `?liste=avans|izin` (izinli ilk liste varsayılan). */
export const LIST_PARAM = "liste";
const LISTS = ["avans", "izin"] as const;
type RequestList = (typeof LISTS)[number];
const SEARCH_KEY = "ara";

/** Talep için sürücü seçimi (sürücü listesi FLEET_VIEW, ≤200 kayıt). */
function DriverPickDialog({
  onPick,
  onClose,
}: {
  onPick: (driver: Driver) => void;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const titleId = useId();
  const drivers = useDriverOptions();
  const [driver, setDriver] = useState<Driver | null>(null);
  return (
    <Dialog open fullWidth maxWidth="xs" onClose={onClose} aria-labelledby={titleId}>
      <DialogTitle id={titleId}>{t(`${R}.pickDriverTitle`)}</DialogTitle>
      <DialogContent>
        <QueryState isPending={drivers.isPending} error={drivers.error} />
        <Autocomplete
          id="talep-surucu"
          options={drivers.data ?? []}
          value={driver}
          onChange={(_, next) => setDriver(next)}
          getOptionLabel={(option) => `${option.fullName} (${option.code})`}
          isOptionEqualToValue={(option, value) => option.id === value.id}
          renderInput={(params) => (
            <TextField {...params} label={t(`${R}.field.driver`)} margin="dense" />
          )}
        />
      </DialogContent>
      <DialogActions>
        <Button type="button" onClick={onClose}>
          {t("common.cancel")}
        </Button>
        <Button
          type="button"
          variant="contained"
          disabled={!driver}
          onClick={() => driver && onPick(driver)}
        >
          {t(`${R}.pickDriverContinue`)}
        </Button>
      </DialogActions>
    </Dialog>
  );
}

/**
 * Listeden talep kaydı (FLEET_EDIT): sürücü seçilir, ardından sürücü listesindeki ⋮ menüsüyle aynı
 * diyalog açılır. Başlık düğmesi ve boş durum eylemi aynı akışı başlatır.
 */
function useNewRequest(kind: "advance" | "leave", access: RequestAccess) {
  const { t } = useTranslation();
  const [picking, setPicking] = useState(false);
  const [driver, setDriver] = useState<Driver | null>(null);
  const start = () => setPicking(true);
  const button = (variant: "contained" | "outlined"): ReactNode =>
    access.fleetEdit ? (
      <Button variant={variant} onClick={start}>
        {t(`${R}.newRequest`)}
      </Button>
    ) : undefined;
  const dialogs = (
    <>
      {picking && (
        <DriverPickDialog
          onClose={() => setPicking(false)}
          onPick={(picked) => {
            setPicking(false);
            setDriver(picked);
          }}
        />
      )}
      {driver &&
        (kind === "advance" ? (
          <AdvanceRequestDialog driver={driver} onClose={() => setDriver(null)} />
        ) : (
          <LeaveRequestDialog driver={driver} onClose={() => setDriver(null)} />
        ))}
    </>
  );
  return { button, dialogs };
}

function useRequestFilter(list: RequestList): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: {
      field: "status",
      urlKey: "durum",
      apiParam: "status",
      label: t("finance.field.status"),
      exclusive: true,
    },
    cards: [
      {
        field: "driver",
        urlKey: "surucu",
        apiParam: "driverId",
        label: t(`${R}.field.driver`),
        searchable: true,
      },
      { field: "branch", urlKey: "isyeri", apiParam: "branchId", label: t("finance.field.branch") },
      ...(list === "izin"
        ? [
            {
              field: "type",
              urlKey: "tur",
              apiParam: "leaveType",
              label: t(`${D}.field.leaveType`),
            },
          ]
        : []),
    ],
    dateRange: {
      label: t(list === "avans" ? `${R}.dateRangeAdvance` : `${R}.dateRangeLeave`),
      fromKey: "baslangic",
      toKey: "bitis",
      fromParam: "from",
      toParam: "to",
      fromLabel: t("common.filters.from"),
      toLabel: t("common.filters.to"),
    },
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

/** Satırdaki kimlik → ad eşlemesi (sürücü ve iş yeri kartlarının etiketi satırdan okunur). */
function labelsOf<T>(
  rows: readonly T[] | undefined,
  id: (row: T) => string,
  name: (row: T) => string | null,
) {
  const map = new Map<string, string>();
  for (const row of rows ?? []) map.set(id(row), name(row) ?? id(row));
  return (value: string) => map.get(value) ?? value;
}

function AdvanceRequestsList({ access }: { access: RequestAccess }) {
  const { t } = useTranslation();
  const companyId = useActiveCompanyId();
  const config = useRequestFilter("avans");
  const listEmpty = useListEmpty(config);
  const accessors = (
    rows: readonly AdvanceRequest[] | undefined,
  ): ClientFacetAccessors<AdvanceRequest> => ({
    fields: {
      status: {
        value: (r) => r.status,
        label: (v) => t(`${R}.advanceStatus.${v}`),
        options: ADVANCE_STATUSES,
      },
      driver: {
        value: (r) => r.driverId,
        label: labelsOf(
          rows,
          (r) => r.driverId,
          (r) => r.driverName,
        ),
      },
      branch: {
        value: (r) => r.branchId,
        label: labelsOf(
          rows,
          (r) => r.branchId,
          (r) => r.branchName,
        ),
      },
    },
    date: (r) => r.requestedAt,
    text: {
      urlKey: SEARCH_KEY,
      of: (r) =>
        [r.requestNo, r.driverCode, r.driverName, r.shipmentNumber, r.reason]
          .filter(Boolean)
          .join(" "),
    },
  });
  const list = useHybridList({
    queryKey: [...requestKeys.advances, "list", companyId],
    fetchPage: (query) => apiGet<Page<AdvanceRequest>>(`/fleet/advance-requests?${query}`),
    sort: "requestedAt,desc",
    config,
    accessors,
  });
  const create = useNewRequest("advance", access);
  return (
    <>
      <SectionHeader title={t(`${R}.advanceListTitle`)}>
        <UrlSearchField
          id="avans-talep-ara"
          urlKey={SEARCH_KEY}
          label={t(`${R}.search`)}
          placeholder={t(`${R}.searchAdvanceHint`)}
          title={t(`${R}.searchAdvanceHint`)}
        />
        {create.button("contained")}
      </SectionHeader>
      {create.dialogs}
      <FacetFilterBar id="avans-talep-suzgec" config={config} client={list.state} />
      <QueryState isPending={list.isPending} error={list.error} />
      {list.ready && (
        <AdvanceRequestTable
          rows={list.rows}
          access={access}
          showDriver
          pagination={list.pagination}
          empty={listEmpty({
            title: t(`${R}.noAdvanceList`),
            description: t(`${R}.noAdvanceListHelp`),
            action: create.button("outlined"),
          })}
        />
      )}
    </>
  );
}

function LeaveRequestsList({ access }: { access: RequestAccess }) {
  const { t } = useTranslation();
  const companyId = useActiveCompanyId();
  const config = useRequestFilter("izin");
  const listEmpty = useListEmpty(config);
  const accessors = (
    rows: readonly LeaveRequest[] | undefined,
  ): ClientFacetAccessors<LeaveRequest> => ({
    fields: {
      status: {
        value: (r) => r.status,
        label: (v) => t(`${R}.leaveStatus.${v}`),
        options: LEAVE_STATUSES,
      },
      driver: {
        value: (r) => r.driverId,
        label: labelsOf(
          rows,
          (r) => r.driverId,
          (r) => r.driverName,
        ),
      },
      branch: {
        value: (r) => r.branchId,
        label: labelsOf(
          rows,
          (r) => r.branchId,
          (r) => r.branchName,
        ),
      },
      type: {
        value: (r) => r.leaveType,
        label: (v) => t(`${D}.leaveType.${v}`),
        options: LEAVE_TYPES,
      },
    },
    // İstemci kipinde izin başlangıcı aralıkta mı; sunucu kipinde izin aralığıyla kesişim.
    date: (r) => r.startDate,
    text: {
      urlKey: SEARCH_KEY,
      of: (r) => [r.driverCode, r.driverName, r.reason].filter(Boolean).join(" "),
    },
  });
  const list = useHybridList({
    queryKey: [...requestKeys.leaves, "list", companyId],
    fetchPage: (query) => apiGet<Page<LeaveRequest>>(`/fleet/leave-requests?${query}`),
    sort: "startDate,desc",
    config,
    accessors,
  });
  const create = useNewRequest("leave", access);
  return (
    <>
      <SectionHeader title={t(`${R}.leaveListTitle`)}>
        <UrlSearchField
          id="izin-talep-ara"
          urlKey={SEARCH_KEY}
          label={t(`${R}.search`)}
          placeholder={t(`${R}.searchLeaveHint`)}
          title={t(`${R}.searchLeaveHint`)}
        />
        {create.button("contained")}
      </SectionHeader>
      {create.dialogs}
      <FacetFilterBar id="izin-talep-suzgec" config={config} client={list.state} />
      <QueryState isPending={list.isPending} error={list.error} />
      {list.ready && (
        <LeaveRequestTable
          rows={list.rows}
          access={access}
          showDriver
          pagination={list.pagination}
          empty={listEmpty({
            title: t(`${R}.noLeaveList`),
            description: t(`${R}.noLeaveListHelp`),
            action: create.button("outlined"),
          })}
        />
      )}
    </>
  );
}

/**
 * Operasyon > Sürücü talepleri (P4b-F3a, karar 4/9): avans ve izin talepleri iki alt listede
 * (`?liste=avans|izin`), aramalı dinamik süzgeçle (durum, sürücü, iş yeri, tarih; izinde tür).
 * Yönetici iletir ya da reddeder, finans onaylar ve öder; ödemeyi yapanın adı açıklamaya sunucuda
 * yazılır. Talep kaydı listenin "Talep kaydet" düğmesinden (sürücü seçilir), sürücü listesinin ⋮
 * menüsünden ya da sürücü çekmecesinden yapılır.
 */
export function DriverRequestsPage() {
  const { t } = useTranslation();
  const access = useRequestAccess();
  const [search, setSearch] = useSearchParams();
  const allowed = LISTS.filter((key) =>
    key === "avans" ? access.readAdvances : access.readLeaves,
  );
  const requested = search.get(LIST_PARAM);
  const current = allowed.find((key) => key === requested) ?? allowed[0];
  if (!current) {
    return <EmptyState title={t(`${R}.noAccess`)} description={t(`${R}.noAccessHelp`)} />;
  }
  return (
    <Box>
      <Stack
        direction="row"
        useFlexGap
        sx={{
          mb: 2,
          borderBottom: 1,
          borderColor: "divider",
          alignItems: "center",
          justifyContent: "space-between",
          flexWrap: "wrap",
          gap: 1,
        }}
      >
        <Tabs
          value={current}
          onChange={(_, next: RequestList) =>
            // Alt liste değişince süzgeçler sıfırlanır (iki listenin anahtarları farklı anlam taşır).
            setSearch(new URLSearchParams({ [LIST_PARAM]: next }))
          }
          variant="scrollable"
          allowScrollButtonsMobile
          aria-label={t(`${R}.tab`)}
        >
          {allowed.map((key) => (
            <Tab
              key={key}
              value={key}
              id={`surucu-talep-tab-${key}`}
              aria-controls={`surucu-talep-panel-${key}`}
              label={t(`${R}.list.${key}`)}
            />
          ))}
        </Tabs>
        <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap", pb: 0.75 }}>
          <Button
            size="small"
            variant="outlined"
            component={RouterLink}
            to="/operations/driver-expenses"
          >
            {t("operations.tabs.driverExpenses")}
          </Button>
          <Button size="small" variant="outlined" component={RouterLink} to="/driver-desk">
            {t("nav.driverDesk")}
          </Button>
        </Stack>
      </Stack>
      <Box
        role="tabpanel"
        id={`surucu-talep-panel-${current}`}
        aria-labelledby={`surucu-talep-tab-${current}`}
      >
        {current === "avans" ? (
          <AdvanceRequestsList key="avans" access={access} />
        ) : (
          <LeaveRequestsList key="izin" access={access} />
        )}
      </Box>
    </Box>
  );
}
