import { Button, Chip, Stack } from "@mui/material";
import { useState } from "react";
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
import { type Tyre, useTyreList } from "./maintenanceApi";
import { TyreCreateDialog, TyreMountDialog } from "./TyreDialogs";

const S = "maintenance.tyres";
const SEARCH_KEY = "ara";

function useTyreFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    cards: [
      { field: "state", urlKey: "durum", apiParam: "mounted", label: t(`${S}.facet.state`) },
      { field: "brand", urlKey: "marka", apiParam: "brand", label: t(`${S}.facet.brand`) },
      { field: "size", urlKey: "ebat", apiParam: "size", label: t(`${S}.facet.size`) },
      { field: "plate", urlKey: "plaka", apiParam: "vehicleId", label: t(`${S}.facet.plate`) },
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

type Action = { tyre: Tyre; mode: "mount" | "unmount" } | null;

/**
 * Lastik listesi (P7-F4, 7.9): aramalı dinamik süzgeç (durum, marka, ebat, plaka), yeni lastik ve
 * takma/sökme diyaloğu (km, pozisyon). Takılı lastiğin araçta kat ettiği km sunucuda hesaplanır.
 */
export function TyresPage() {
  const { t } = useTranslation();
  const canEdit = useCan("FLEET_EDIT");
  const [params] = useSearchParams();
  const [adding, setAdding] = useState(false);
  const [action, setAction] = useState<Action>(null);
  const tyres = useTyreList(params.get(SEARCH_KEY) ?? "");
  const config = useTyreFilter();
  const accessors: ClientFacetAccessors<Tyre> = {
    fields: {
      state: {
        value: (r) => (r.mounted ? "MOUNTED" : "STOCK"),
        label: (v) => t(`${S}.state.${v}`),
        options: ["MOUNTED", "STOCK"],
      },
      brand: { value: (r) => r.brand },
      size: { value: (r) => r.size },
      plate: { value: (r) => r.currentPlate },
    },
  };
  const filter = useClientFacets(tyres.data?.content, tyres.data?.totalElements, config, accessors);
  const paging = useClientPaging(filter.rows, params.toString());
  const narrowed =
    !!params.get(SEARCH_KEY) || filter.rows.length !== (tyres.data?.content.length ?? 0);
  const addButton = canEdit ? (
    <Button variant="contained" onClick={() => setAdding(true)}>
      {t(`${S}.add`)}
    </Button>
  ) : undefined;
  const label = (r: Tyre) => `${r.brand} ${r.size}${r.serialNo ? ` ${r.serialNo}` : ""}`;

  return (
    <>
      <PageHeader title={t(`${S}.title`)} subtitle={t(`${S}.subtitle`)} module={t("nav.fleet")} />
      <Stack spacing={2}>
        <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
          <UrlSearchField id="lastik-ara" urlKey={SEARCH_KEY} label={t(`${S}.search`)} />
          {addButton}
        </Stack>
        <FacetFilterBar id="lastik-suzgec" config={config} client={filter.state} />
        <FleetBox tone="primary">
          <QueryState isPending={tyres.isPending} error={tyres.error} />
          {tyres.data && (
            <DataTable
              rows={paging.pageRows}
              rowKey={(row) => row.id}
              pagination={paging.pagination}
              empty={
                narrowed
                  ? { title: t(`${S}.emptyFiltered`), description: t(`${S}.emptyFilteredHint`) }
                  : { title: t(`${S}.empty`), description: t(`${S}.emptyHint`), action: addButton }
              }
              columns={[
                { id: "brand", header: t(`${S}.col.brand`), render: (r) => r.brand },
                { id: "size", header: t(`${S}.col.size`), render: (r) => r.size },
                { id: "serial", header: t(`${S}.col.serial`), render: (r) => r.serialNo ?? "—" },
                {
                  id: "quantity",
                  header: t(`${S}.col.quantity`),
                  align: "right",
                  render: (r) => r.quantity,
                },
                {
                  id: "state",
                  header: t(`${S}.col.state`),
                  render: (r) => (
                    <Chip
                      size="small"
                      color={r.mounted ? "primary" : "default"}
                      label={t(`${S}.state.${r.mounted ? "MOUNTED" : "STOCK"}`)}
                    />
                  ),
                },
                {
                  id: "vehicle",
                  header: t(`${S}.col.vehicle`),
                  render: (r) =>
                    r.mounted
                      ? [r.currentPlate, r.currentPosition].filter(Boolean).join(" · ")
                      : "—",
                },
                {
                  id: "totalKm",
                  header: t(`${S}.col.totalKm`),
                  align: "right",
                  render: (r) => formatAmount(r.totalKm),
                },
                {
                  id: "actions",
                  header: "",
                  render: (r) =>
                    canEdit ? (
                      <Button
                        size="small"
                        aria-label={t(`${S}.${r.mounted ? "unmountFor" : "mountFor"}`, {
                          name: label(r),
                        })}
                        onClick={() =>
                          setAction({ tyre: r, mode: r.mounted ? "unmount" : "mount" })
                        }
                      >
                        {t(`${S}.${r.mounted ? "unmount" : "mount"}`)}
                      </Button>
                    ) : null,
                },
              ]}
            />
          )}
        </FleetBox>
      </Stack>
      {adding && (
        <TyreCreateDialog onClose={() => setAdding(false)} onSaved={() => setAdding(false)} />
      )}
      {action && (
        <TyreMountDialog
          tyre={action.tyre}
          mode={action.mode}
          onClose={() => setAction(null)}
          onSaved={() => setAction(null)}
        />
      )}
    </>
  );
}
