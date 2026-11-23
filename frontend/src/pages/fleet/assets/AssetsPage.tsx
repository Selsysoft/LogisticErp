import { Button, Chip, Stack, Typography } from "@mui/material";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import {
  type ClientFacetAccessors,
  useClientFacets,
  useClientPaging,
} from "../../../components/filters/clientFacets";
import { FacetFilterBar, type FacetFilterConfig } from "../../../components/filters/FacetFilterBar";
import { UrlSearchField } from "../../../components/filters/UrlSearchField";
import { PageHeader } from "../../../components/PageHeader";
import { DataTable, formatMoney, QueryState, useBranches, useCan } from "../../finance/common";
import { FleetBox } from "../vehicleForm";
import { type FleetAsset, isSerial, useAssetList } from "./assetApi";
import { AssetDialog } from "./AssetDialog";
import { ASSET_PARAM, AssetDrawer, useAssetDrawer } from "./AssetDrawer";
import { AssignAssetDialog } from "./AssignAssetDialog";

const S = "assets.list";
const SEARCH_KEY = "ara";

function useAssetFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    cards: [
      {
        field: "category",
        urlKey: "kategori",
        apiParam: "category",
        label: t(`${S}.facet.category`),
      },
      { field: "branch", urlKey: "isyeri", apiParam: "branchId", label: t(`${S}.facet.branch`) },
      { field: "status", urlKey: "durum", apiParam: "status", label: t(`${S}.facet.status`) },
      { field: "stock", urlKey: "stok", apiParam: "assigned", label: t(`${S}.facet.stock`) },
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
    resetKeys: [ASSET_PARAM],
  };
}

/**
 * Demirbaş listesi (P7-F5, 8.1): aramalı dinamik süzgeç (kategori, iş yeri, durum, stok), stok
 * sütunu (eldeki / toplam), satıra tıklayınca sağ çekmece (zimmetler, düzenle, pasife al) ve
 * "Zimmet ver". Değer sütunu FINANCIAL_VIEW yoksa "—".
 */
export function AssetsPage() {
  const { t } = useTranslation();
  const [params] = useSearchParams();
  const canEdit = useCan("FLEET_EDIT");
  const branches = useBranches();
  const drawer = useAssetDrawer();
  const [adding, setAdding] = useState(false);
  const [assigning, setAssigning] = useState<FleetAsset | null>(null);
  const assets = useAssetList(params.get(SEARCH_KEY) ?? "");
  const config = useAssetFilter();
  const branchName = (id: string) => branches.data?.find((b) => b.id === id)?.name ?? id;

  const accessors: ClientFacetAccessors<FleetAsset> = {
    fields: {
      category: { value: (r) => r.category },
      branch: { value: (r) => r.branchId, label: branchName },
      status: {
        value: (r) => r.status,
        label: (v) => t(`assets.status.${v}`),
        options: ["ACTIVE", "PASSIVE"],
      },
      stock: {
        value: (r) => (r.availableQuantity > 0 ? "AVAILABLE" : "ALL_ASSIGNED"),
        label: (v) => t(`${S}.stockValue.${v}`),
        options: ["AVAILABLE", "ALL_ASSIGNED"],
      },
    },
  };
  const filter = useClientFacets(
    assets.data?.content,
    assets.data?.totalElements,
    config,
    accessors,
  );
  const paging = useClientPaging(filter.rows, params.toString());
  const narrowed =
    !!params.get(SEARCH_KEY) || filter.rows.length !== (assets.data?.content.length ?? 0);
  const addButton = canEdit ? (
    <Button variant="contained" onClick={() => setAdding(true)}>
      {t(`${S}.add`)}
    </Button>
  ) : undefined;

  return (
    <>
      <PageHeader title={t(`${S}.title`)} subtitle={t(`${S}.subtitle`)} module={t("nav.fleet")} />
      <Stack spacing={2}>
        <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
          <UrlSearchField id="demirbas-ara" urlKey={SEARCH_KEY} label={t(`${S}.search`)} />
          {addButton}
        </Stack>
        <FacetFilterBar id="demirbas-suzgec" config={config} client={filter.state} />
        <FleetBox tone="primary">
          <QueryState isPending={assets.isPending} error={assets.error} />
          {assets.data && (
            <DataTable
              rows={paging.pageRows}
              rowKey={(row) => row.id}
              pagination={paging.pagination}
              selectedKey={drawer.id}
              onRowClick={(row) => drawer.open(row.id)}
              empty={
                narrowed
                  ? { title: t(`${S}.emptyFiltered`), description: t(`${S}.emptyFilteredHint`) }
                  : { title: t(`${S}.empty`), description: t(`${S}.emptyHint`), action: addButton }
              }
              columns={[
                {
                  id: "name",
                  header: t(`${S}.col.name`),
                  render: (r) => (
                    <Stack>
                      <span>{r.name}</span>
                      {isSerial(r) && (
                        <Typography variant="caption" color="text.secondary" noWrap>
                          {t(`${S}.serial`, { serialNo: r.serialNo })}
                        </Typography>
                      )}
                    </Stack>
                  ),
                },
                { id: "category", header: t(`${S}.col.category`), render: (r) => r.category },
                {
                  id: "stock",
                  header: t(`${S}.col.stock`),
                  align: "right",
                  render: (r) => `${r.availableQuantity} / ${r.quantity}`,
                },
                {
                  id: "value",
                  header: t(`${S}.col.value`),
                  align: "right",
                  render: (r) => (r.value ? formatMoney(r.value) : "—"),
                },
                {
                  id: "status",
                  header: t(`${S}.col.status`),
                  render: (r) => (
                    <Chip
                      size="small"
                      color={r.status === "ACTIVE" ? "success" : "default"}
                      label={t(`assets.status.${r.status}`)}
                    />
                  ),
                },
                {
                  id: "actions",
                  header: "",
                  render: (r) =>
                    canEdit && r.status === "ACTIVE" ? (
                      <Button
                        size="small"
                        disabled={r.availableQuantity === 0}
                        aria-label={t(`${S}.assignFor`, { name: r.name })}
                        onClick={() => setAssigning(r)}
                      >
                        {t(`${S}.assign`)}
                      </Button>
                    ) : null,
                },
              ]}
            />
          )}
        </FleetBox>
      </Stack>
      <AssetDrawer />
      {adding && (
        <AssetDialog
          onClose={() => setAdding(false)}
          onSaved={(saved) => {
            setAdding(false);
            if (saved?.id) drawer.open(saved.id);
          }}
        />
      )}
      {assigning && <AssignAssetDialog asset={assigning} onClose={() => setAssigning(null)} />}
    </>
  );
}
