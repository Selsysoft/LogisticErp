import { Button, Link } from "@mui/material";
import { keepPreviousData, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { useParams, useSearchParams } from "react-router-dom";
import { apiGet, apiRequest } from "../../api/client";
import {
  CLIENT_LIMIT,
  ClientFacetAccessors,
  useClientFacets,
  useClientPaging,
} from "../../components/filters/clientFacets";
import { FacetFilterBar, FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import {
  DataTable,
  FormDialog,
  QueryState,
  SectionHeader,
  useBranches,
  useCan,
} from "../finance/common";
import { Page } from "../finance/types";
import { Driver } from "./types";
import { driverPayload, driverSearchTerm } from "./driverForm";
import { MissingDocumentsBadge } from "./DriverSections";
import {
  DriverCard,
  DriverDrawer,
  DRIVER_STATUSES,
  useDriverDrawer,
  useDriverFields,
} from "./DriverDrawer";
import { DRIVER_TABS, useUrlTab, withoutDrawerKeys } from "./fleetDrawerParams";
import { DOCS_COMPLETE, DOCS_MISSING } from "./vehicleApi";
import { FleetBox } from "./vehicleForm";

const P = "fleet.personnel";
const SEARCH_KEY = "ara";

/** Sürücü listesi süzgeci (P4-UI1b, istemci modu): durum çipleri; iş yeri, belge, ehliyet, ad. */
function useDriverFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: {
      field: "status",
      urlKey: "durum",
      apiParam: "status",
      label: t("finance.field.status"),
    },
    cards: [
      { field: "branch", urlKey: "isyeri", apiParam: "branchId", label: t("finance.field.branch") },
      {
        field: "documents",
        urlKey: "belge",
        apiParam: "documents",
        label: t("fleet.card.documents"),
      },
      {
        field: "license",
        urlKey: "ehliyet",
        apiParam: "licenseClass",
        label: t("fleet.field.licenseClass"),
      },
      {
        field: "driver",
        urlKey: "ad",
        apiParam: "driverId",
        label: t("crm.field.fullName"),
        searchable: true,
      },
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

export function DriversPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const [params] = useSearchParams();
  const [adding, setAdding] = useState(false);
  const fields = useDriverFields();
  const drawer = useDriverDrawer();
  const branches = useBranches();

  // Serbest arama sunucuda (11 hane = T.C. no, şifreli alan); süzgeç ve adetler istemcide.
  const search = driverSearchTerm(params.get(SEARCH_KEY) ?? "");
  const drivers = useQuery({
    queryKey: ["fleet", "drivers", "all", search],
    queryFn: () =>
      apiGet<Page<Driver>>(
        `/fleet/drivers?page=0&size=${CLIENT_LIMIT}&sort=fullName&search=${encodeURIComponent(search)}`,
      ),
    placeholderData: keepPreviousData,
  });
  const config = useDriverFilter();
  const nameOf = (id: string) => drivers.data?.content.find((d) => d.id === id)?.fullName ?? id;
  const accessors: ClientFacetAccessors<Driver> = {
    fields: {
      status: {
        value: (r) => r.status,
        label: (v) => t(`fleet.driverStatus.${v}`),
        options: DRIVER_STATUSES,
      },
      branch: {
        value: (r) => r.branchId,
        label: (v) => branches.data?.find((b) => b.id === v)?.name ?? "—",
      },
      documents: {
        value: (r) => ((r.missingDocumentTypes ?? []).length > 0 ? DOCS_MISSING : DOCS_COMPLETE),
        label: (v) => t(`fleet.card.docsFacet.${v}`),
        options: [DOCS_MISSING, DOCS_COMPLETE],
      },
      license: { value: (r) => r.licenseClass },
      driver: { value: (r) => r.id, label: nameOf },
    },
  };
  const filter = useClientFacets(
    drivers.data?.content,
    drivers.data?.totalElements,
    config,
    accessors,
  );
  const paging = useClientPaging(filter.rows, withoutDrawerKeys(params));

  return (
    <>
      <SectionHeader title={t("fleet.tabs.drivers")}>
        <UrlSearchField
          id="surucu-ara"
          urlKey={SEARCH_KEY}
          label={t("finance.field.search")}
          helperText={t(`${P}.field.searchHelp`)}
        />
        {canEdit && (
          <Button variant="contained" onClick={() => setAdding(true)}>
            {t("fleet.action.newDriver")}
          </Button>
        )}
      </SectionHeader>
      <FacetFilterBar id="surucu-suzgec" config={config} client={filter.state} />
      <QueryState isPending={drivers.isPending} error={drivers.error} />
      {drivers.data && (
        <DataTable
          rows={paging.pageRows}
          rowKey={(row) => row.id}
          columns={[
            { id: "code", header: t("finance.field.code"), render: (r) => r.code },
            {
              id: "fullName",
              header: t("crm.field.fullName"),
              render: (r) => (
                <Link
                  component="button"
                  type="button"
                  aria-current={drawer.id === r.id ? "true" : undefined}
                  sx={{ fontWeight: drawer.id === r.id ? 700 : undefined }}
                  onClick={() => drawer.open(r.id, drawer.id ? drawer.tab : "genel")}
                >
                  {r.fullName}
                </Link>
              ),
            },
            { id: "phone", header: t("crm.field.phone"), render: (r) => r.phone },
            // 2.10: listede yalnız maskeli değer.
            {
              id: "nationalId",
              header: t(`${P}.field.nationalId`),
              render: (r) => r.nationalIdMasked ?? "—",
            },
            {
              id: "licenseClass",
              header: t("fleet.field.licenseClass"),
              render: (r) => r.licenseClass,
            },
            {
              id: "branch",
              header: t("finance.field.branch"),
              render: (r) => branches.data?.find((b) => b.id === r.branchId)?.name ?? "",
            },
            {
              id: "status",
              header: t("finance.field.status"),
              render: (r) => t(`fleet.driverStatus.${r.status}`),
            },
            {
              id: "documents",
              header: t(`${P}.field.documents`),
              render: (r) => <MissingDocumentsBadge codes={r.missingDocumentTypes ?? []} />,
            },
          ]}
          pagination={paging.pagination}
        />
      )}
      <DriverDrawer />
      {adding && (
        <FormDialog
          title={t("fleet.action.newDriver")}
          fields={fields}
          onClose={() => setAdding(false)}
          onSubmit={(values, flags) =>
            apiRequest("POST", "/fleet/drivers", {
              code: values.code,
              ...driverPayload(values, flags),
            })
          }
          onSaved={() => {
            setAdding(false);
            void client.invalidateQueries({ queryKey: ["fleet"] });
          }}
        />
      )}
    </>
  );
}

/** Sürücü kartı sayfası (doğrudan bağlantı): çekmeceyle aynı `DriverCard`; sekme adreste. */
export function DriverDetailPage() {
  const { id = "" } = useParams();
  const { tab, setTab } = useUrlTab(DRIVER_TABS);
  return (
    <FleetBox tone="primary">
      <DriverCard
        driverId={id}
        tab={tab}
        onTab={setTab}
        idPrefix="surucu-sayfa"
        titleId="surucu-sayfa-baslik"
      />
    </FleetBox>
  );
}
