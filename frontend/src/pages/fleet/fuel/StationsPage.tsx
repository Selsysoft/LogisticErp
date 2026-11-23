import { Button, Chip, Stack } from "@mui/material";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { PageHeader } from "../../../components/PageHeader";
import {
  type ClientFacetAccessors,
  useClientFacets,
  useClientPaging,
} from "../../../components/filters/clientFacets";
import { FacetFilterBar, type FacetFilterConfig } from "../../../components/filters/FacetFilterBar";
import { UrlSearchField } from "../../../components/filters/UrlSearchField";
import { DataTable, formatAmount, QueryState, useCan } from "../../finance/common";
import { FleetBox } from "../vehicleForm";
import { FuelStation, useStationList } from "./fuelApi";
import { NEW_STATION, STATION_PARAM, StationDrawer } from "./StationDrawer";

const S = "fuel.stations";
const SEARCH_KEY = "ara";
const NO_ACCOUNT = "__yok__";

function useStationFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    cards: [
      { field: "brand", urlKey: "marka", apiParam: "brand", label: t(`${S}.facet.brand`) },
      { field: "city", urlKey: "il", apiParam: "city", label: t(`${S}.facet.city`) },
      { field: "account", urlKey: "cari", apiParam: "accountId", label: t(`${S}.facet.account`) },
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

/**
 * İstasyon listesi (P7-F1, 7.23): aramalı dinamik süzgeç (marka, il, cari) + kart çekmecesi.
 * Serbest arama sunucuda (ad, marka, il, ilçe); liste tek istekte (en çok 200), süzgeç istemcide.
 */
export function StationsPage() {
  const { t } = useTranslation();
  const canEdit = useCan("FLEET_EDIT");
  const [params, setParams] = useSearchParams();
  const stations = useStationList(params.get(SEARCH_KEY) ?? "");
  const config = useStationFilter();
  const drawerId = params.get(STATION_PARAM);

  const accessors: ClientFacetAccessors<FuelStation> = {
    fields: {
      brand: { value: (r) => r.brand },
      city: { value: (r) => r.city },
      account: {
        value: (r) => r.accountId ?? NO_ACCOUNT,
        label: (v) =>
          v === NO_ACCOUNT ? t(`${S}.noAccount`) : accountName(stations.data?.content, v),
      },
    },
  };
  const filter = useClientFacets(
    stations.data?.content,
    stations.data?.totalElements,
    config,
    accessors,
  );
  const pagingKey = new URLSearchParams(params);
  pagingKey.delete(STATION_PARAM);
  const paging = useClientPaging(filter.rows, pagingKey.toString());

  const writeDrawer = (id: string | null) =>
    setParams((previous) => {
      const next = new URLSearchParams(previous);
      if (id) next.set(STATION_PARAM, id);
      else next.delete(STATION_PARAM);
      return next;
    });
  const narrowed =
    !!params.get(SEARCH_KEY) || filter.rows.length !== (stations.data?.content.length ?? 0);
  const addButton = canEdit ? (
    <Button variant="contained" onClick={() => writeDrawer(NEW_STATION)}>
      {t(`${S}.add`)}
    </Button>
  ) : undefined;

  return (
    <>
      <PageHeader title={t(`${S}.title`)} subtitle={t(`${S}.subtitle`)} module={t("nav.fleet")} />
      <Stack spacing={2}>
        <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
          <UrlSearchField id="istasyon-ara" urlKey={SEARCH_KEY} label={t(`${S}.search`)} />
          {addButton}
        </Stack>
        <FacetFilterBar id="istasyon-suzgec" config={config} client={filter.state} />
        <FleetBox tone="primary">
          <QueryState isPending={stations.isPending} error={stations.error} />
          {stations.data && (
            <DataTable
              rows={paging.pageRows}
              rowKey={(row) => row.id}
              onRowClick={(row) => writeDrawer(row.id)}
              selectedKey={drawerId}
              pagination={paging.pagination}
              empty={
                narrowed
                  ? { title: t(`${S}.emptyFiltered`), description: t(`${S}.emptyFilteredHint`) }
                  : { title: t(`${S}.empty`), description: t(`${S}.emptyHint`), action: addButton }
              }
              columns={[
                { id: "name", header: t(`${S}.col.name`), render: (r) => r.name },
                { id: "brand", header: t(`${S}.col.brand`), render: (r) => r.brand ?? "" },
                {
                  id: "city",
                  header: t(`${S}.col.city`),
                  render: (r) => [r.city, r.district].filter(Boolean).join(" / "),
                },
                {
                  id: "account",
                  header: t(`${S}.col.account`),
                  render: (r) => r.accountName ?? "—",
                },
                {
                  id: "discount",
                  header: t(`${S}.col.discount`),
                  align: "right",
                  render: (r) => (r.discountRate != null ? formatAmount(r.discountRate) : ""),
                },
                {
                  id: "status",
                  header: t(`${S}.col.status`),
                  render: (r) => (
                    <Chip
                      size="small"
                      color={r.active ? "success" : "default"}
                      label={r.active ? t(`${S}.activeLabel`) : t(`${S}.inactive`)}
                    />
                  ),
                },
              ]}
            />
          )}
        </FleetBox>
      </Stack>
      <StationDrawer
        id={drawerId}
        stations={stations.data?.content ?? []}
        onClose={() => writeDrawer(null)}
        onSelect={(id) => writeDrawer(id)}
      />
    </>
  );
}

function accountName(rows: FuelStation[] | undefined, accountId: string): string {
  return rows?.find((r) => r.accountId === accountId)?.accountName ?? "—";
}
