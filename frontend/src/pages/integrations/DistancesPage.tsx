import { Alert, Button } from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { useClientFacets, useClientPaging } from "../../components/filters/clientFacets";
import { FacetFilterBar, type FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import {
  DataTable,
  FormDialog,
  formatAmount,
  QueryState,
  SectionHeader,
  useCan,
  useConfirm,
} from "../finance/common";
import { useListEmpty } from "./common";
import { RouteDistance } from "./types";

const SEARCH_KEY = "ara";

export function useDistanceFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    cards: [
      {
        field: "origin",
        urlKey: "cikis",
        apiParam: "origin",
        label: t("operations.field.origin"),
        searchable: true,
      },
      {
        field: "destination",
        urlKey: "varis",
        apiParam: "destination",
        label: t("operations.field.destination"),
        searchable: true,
      },
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

/** Mesafe tablosu (P4b-F6): istemci süzgeci (çıkış, varış, arama); silme onay ister. */
export function DistancesPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("SHIPMENT_DISPATCH");
  const [adding, setAdding] = useState(false);
  const key = ["integration", "distances"];
  const distances = useQuery({
    queryKey: key,
    queryFn: () => apiGet<RouteDistance[]>("/integration/distances"),
  });
  const remove = useMutation({
    mutationFn: (id: string) => apiRequest("DELETE", `/integration/distances/${id}`),
    onSuccess: () => client.invalidateQueries({ queryKey: key }),
  });
  const confirm = useConfirm({
    title: t("integrations.confirm.title"),
    confirm: t("integrations.confirm.delete"),
    cancel: t("integrations.confirm.cancel"),
  });
  const askRemove = async (row: RouteDistance) => {
    if (
      await confirm.ask(
        t("integrations.confirm.deleteDistance", {
          origin: row.origin,
          destination: row.destination,
        }),
      )
    ) {
      remove.mutate(row.id);
    }
  };
  const config = useDistanceFilter();
  const filter = useClientFacets(distances.data, distances.data?.length, config, {
    fields: {
      origin: { value: (r) => r.origin },
      destination: { value: (r) => r.destination },
    },
    text: { urlKey: SEARCH_KEY, of: (r) => `${r.origin} ${r.destination}` },
  });
  const paging = useClientPaging(filter.rows, filter.filterKey);
  const empty = useListEmpty(config);
  const addButton = canEdit && (
    <Button variant="contained" onClick={() => setAdding(true)}>
      {t("integrations.action.addDistance")}
    </Button>
  );

  return (
    <>
      <SectionHeader title={t("integrations.tabs.distances")}>
        <UrlSearchField
          id="mesafe-ara"
          urlKey={SEARCH_KEY}
          label={t("integrations.filter.searchDistances")}
        />
        {addButton}
      </SectionHeader>
      <Alert severity="info" sx={{ mb: 2 }}>
        {t("integrations.notice.distances")}
      </Alert>
      {confirm.dialog}
      {remove.isError && <ErrorState error={remove.error} />}
      <FacetFilterBar id="mesafe-suzgec" config={config} client={filter.state} />
      <QueryState isPending={distances.isPending} error={distances.error} />
      {distances.data && (
        <DataTable
          rows={paging.pageRows}
          rowKey={(row) => row.id}
          pagination={paging.pagination}
          empty={empty({
            title: t("integrations.empty.distances"),
            description: t("integrations.empty.distancesHint"),
            action: addButton,
          })}
          columns={[
            { header: t("operations.field.origin"), render: (r) => r.origin },
            { header: t("operations.field.destination"), render: (r) => r.destination },
            {
              header: t("operations.field.distanceKm"),
              align: "right",
              render: (r) => formatAmount(r.distanceKm),
            },
            { header: t("integrations.field.minutes"), align: "right", render: (r) => r.minutes },
            {
              header: t("common.actions"),
              align: "right",
              render: (r) =>
                canEdit && (
                  <Button size="small" color="error" onClick={() => void askRemove(r)}>
                    {t("common.delete")}
                  </Button>
                ),
            },
          ]}
        />
      )}
      {adding && (
        <FormDialog
          title={t("integrations.action.addDistance")}
          fields={[
            { name: "origin", label: t("operations.field.origin"), required: true },
            { name: "destination", label: t("operations.field.destination"), required: true },
            {
              name: "distanceKm",
              label: t("operations.field.distanceKm"),
              type: "amount",
              required: true,
            },
            { name: "minutes", label: t("integrations.field.minutes"), required: true },
          ]}
          onClose={() => setAdding(false)}
          onSubmit={(values) =>
            apiRequest("POST", "/integration/distances", {
              ...values,
              minutes: Number(values.minutes),
            })
          }
          onSaved={() => {
            setAdding(false);
            void client.invalidateQueries({ queryKey: key });
          }}
        />
      )}
    </>
  );
}
