import { Box, Button, Chip, Stack, Tooltip } from "@mui/material";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useNavigate, useSearchParams } from "react-router-dom";
import { PageHeader } from "../../../components/PageHeader";
import {
  type ClientFacetAccessors,
  useClientFacets,
  useClientPaging,
} from "../../../components/filters/clientFacets";
import { FacetFilterBar, type FacetFilterConfig } from "../../../components/filters/FacetFilterBar";
import { UrlSearchField } from "../../../components/filters/UrlSearchField";
import {
  DataTable,
  formatDate,
  QueryState,
  useCan,
  useCompanyName,
  useMultiCompany,
} from "../../finance/common";
import { FleetBox } from "../vehicleForm";
import { TourDialog } from "./TourDialog";
import { FIXED_COST_RECONCILIATION_ROUTE, money, useTourList } from "./tourApi";
import { TOUR_STATUSES, type VehicleTour } from "./tourTypes";

const S = "tours";
const SEARCH_KEY = "ara";
const NO_DRIVER = "__yok__";

export const TOUR_STATUS_COLOR: Record<string, "info" | "default"> = {
  DRAFT: "info",
  CLOSED: "default",
};

/** "Çekici-dorse" plakası (dorse yoksa yalnız çekici). */
export function platesOf(tractor: string | null, trailer: string | null) {
  return [tractor, trailer].filter(Boolean).join("-") || "—";
}

function useTourFilter(multiCompany: boolean): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    cards: [
      { field: "vehicle", urlKey: "cekici", apiParam: "vehicleId", label: t(`${S}.facet.vehicle`) },
      { field: "driver", urlKey: "sofor", apiParam: "driverId", label: t(`${S}.facet.driver`) },
      { field: "status", urlKey: "durum", apiParam: "status", label: t(`${S}.facet.status`) },
      ...(multiCompany
        ? [
            {
              field: "company",
              urlKey: "sirket",
              apiParam: "companyId",
              label: t(`${S}.facet.company`),
            },
          ]
        : []),
    ],
    dateRange: {
      label: t(`${S}.facet.date`),
      fromKey: "bas",
      toKey: "bit",
      fromParam: "from",
      toParam: "to",
      fromLabel: t(`${S}.facet.from`),
      toLabel: t(`${S}.facet.to`),
    },
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

/**
 * Net kâr hücresi (K12b): kapalı turda kapanış anlık görüntüsü, açık turda anlık hesap; hangisi
 * olduğu ipucunda ve ekran okuyucu adında yazar. Eksi net metinle ("-") ve renkle ayrışır.
 */
function NetCell({ tour }: { tour: VehicleTour }) {
  const { t } = useTranslation();
  const hint = t(`${S}.netHint.${tour.status === "CLOSED" ? "closed" : "open"}`);
  const text = money(tour.net, tour.displayCurrency);
  return (
    <Tooltip title={hint}>
      <Box
        component="span"
        aria-label={`${text} · ${hint}`}
        sx={{ color: tour.net !== null && tour.net < 0 ? "error.main" : "text.primary" }}
      >
        {text}
      </Box>
    </Tooltip>
  );
}

/**
 * "Sefer Hesabı" tur listesi (P3 Paket 17 K12): aramalı dinamik süzgeç (çekici, şoför, durum,
 * şirket, gidiş tarihi), boş durumda "Yeni tur". Net sütunu (K12b) yalnız FINANCIAL_VIEW ile.
 */
export function ToursPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const canEdit = useCan("FLEET_EDIT");
  const canFinance = useCan("FINANCIAL_VIEW");
  const multiCompany = useMultiCompany();
  const companyName = useCompanyName();
  const [params] = useSearchParams();
  const [adding, setAdding] = useState(false);
  const list = useTourList(params.get(SEARCH_KEY) ?? "");
  const rows = list.data?.content;
  const config = useTourFilter(multiCompany);
  const accessors: ClientFacetAccessors<VehicleTour> = {
    fields: {
      vehicle: {
        value: (r) => r.tractorId,
        label: (v) => rows?.find((r) => r.tractorId === v)?.tractorPlate ?? "—",
      },
      driver: {
        value: (r) => r.driverId ?? NO_DRIVER,
        label: (v) =>
          v === NO_DRIVER
            ? t(`${S}.noDriver`)
            : (rows?.find((r) => r.driverId === v)?.driverName ?? "—"),
      },
      status: {
        value: (r) => r.status,
        label: (v) => t(`${S}.status.${v}`),
        options: TOUR_STATUSES,
      },
      company: { value: (r) => r.companyId, label: (v) => companyName(v) },
    },
    date: (r) => r.startDate,
  };
  const filter = useClientFacets(rows, list.data?.totalElements, config, accessors);
  const paging = useClientPaging(filter.rows, params.toString());
  const narrowed = [...params.keys()].length > 0;
  const addButton = canEdit ? (
    <Button variant="contained" onClick={() => setAdding(true)}>
      {t(`${S}.add`)}
    </Button>
  ) : undefined;

  return (
    <>
      <PageHeader
        title={t(`${S}.title`)}
        subtitle={t(`${S}.subtitle`)}
        module={t("nav.fleet")}
        actions={
          canFinance ? (
            <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
              <Button component={RouterLink} to="/fleet/tours/fixed-costs" variant="outlined">
                {t(`${S}.fixedCosts`)}
              </Button>
              <Button
                component={RouterLink}
                to={FIXED_COST_RECONCILIATION_ROUTE}
                variant="outlined"
              >
                {t(`${S}.reconciliation.link`)}
              </Button>
            </Stack>
          ) : undefined
        }
      />
      <Stack spacing={2}>
        <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
          <UrlSearchField id="tur-ara" urlKey={SEARCH_KEY} label={t(`${S}.search`)} />
          {addButton}
        </Stack>
        <FacetFilterBar id="tur-suzgec" config={config} client={filter.state} />
        <FleetBox tone="primary">
          <QueryState isPending={list.isPending} error={list.error} />
          {list.data && (
            <DataTable
              rows={paging.pageRows}
              rowKey={(row) => row.id}
              onRowClick={(row) => navigate(`/fleet/tours/${row.id}`)}
              pagination={paging.pagination}
              empty={
                narrowed
                  ? { title: t(`${S}.emptyFiltered`), description: t(`${S}.emptyFilteredHint`) }
                  : { title: t(`${S}.empty`), description: t(`${S}.emptyHint`), action: addButton }
              }
              columns={[
                { id: "tourNo", header: t(`${S}.col.tourNo`), render: (r) => r.tourNo },
                {
                  id: "plates",
                  header: t(`${S}.col.plates`),
                  render: (r) => platesOf(r.tractorPlate, r.trailerPlate),
                },
                { id: "driver", header: t(`${S}.col.driver`), render: (r) => r.driverName ?? "—" },
                {
                  id: "dates",
                  header: t(`${S}.col.dates`),
                  render: (r) => `${formatDate(r.startDate)} – ${formatDate(r.endDate)}`,
                },
                {
                  id: "shipments",
                  header: t(`${S}.col.shipments`),
                  align: "right",
                  render: (r) => r.shipmentCount,
                },
                ...(multiCompany
                  ? [
                      {
                        id: "company",
                        header: t(`${S}.col.company`),
                        render: (r: VehicleTour) => companyName(r.companyId),
                      },
                    ]
                  : []),
                ...(canFinance
                  ? [
                      {
                        id: "net",
                        header: t(`${S}.col.net`),
                        align: "right" as const,
                        render: (r: VehicleTour) => <NetCell tour={r} />,
                      },
                    ]
                  : []),
                {
                  id: "status",
                  header: t(`${S}.col.status`),
                  render: (r) => (
                    <Chip
                      size="small"
                      color={TOUR_STATUS_COLOR[r.status] ?? "default"}
                      label={t(`${S}.status.${r.status}`)}
                    />
                  ),
                },
              ]}
            />
          )}
        </FleetBox>
      </Stack>
      {adding && (
        <TourDialog
          onClose={() => setAdding(false)}
          onSaved={(saved) => {
            setAdding(false);
            navigate(`/fleet/tours/${saved.id}`);
          }}
        />
      )}
    </>
  );
}
