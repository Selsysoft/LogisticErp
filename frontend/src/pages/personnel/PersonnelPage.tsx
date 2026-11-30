import { Alert, Box, Button, Link, Paper, Snackbar, Stack, Typography } from "@mui/material";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { apiGet, apiRequest } from "../../api/client";
import {
  completenessStatusDef,
  completenessStatusField,
} from "../../components/completeness/completenessFacets";
import { MissingStatusIcon } from "../../components/completeness/MissingStatusIcon";
import { ErrorState } from "../../components/ErrorState";
import { ClientFacetAccessors } from "../../components/filters/clientFacets";
import { FacetFilterBar, FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { useHybridList } from "../../components/filters/hybridList";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import { ConfirmDialog, DataTable, QueryState, useCan } from "../finance/common";
import { Page } from "../finance/types";
import { PersonnelDashboardCards } from "./PersonnelDashboardCards";
import { NEW_CARD, PersonnelDrawer } from "./PersonnelDrawer";
import { FromDriversResult, PERSONNEL_STATUSES, PersonnelRow } from "./types";

const SEARCH_KEY = "ara";
const COMPLETENESS_PARAM = "completeness";

/** Personel listesi süzgeci: durum çipi; şirket, iş yeri, görev, sürücü mü ve eksik durumu kartları. */
function usePersonnelFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: {
      field: "status",
      urlKey: "durum",
      apiParam: "status",
      label: t("personnelCard.filter.status"),
    },
    cards: [
      {
        field: "company",
        urlKey: "sirket",
        apiParam: "companyId",
        label: t("personnelCard.filter.company"),
      },
      {
        field: "branch",
        urlKey: "isyeri",
        apiParam: "branchId",
        label: t("personnelCard.filter.branch"),
      },
      {
        field: "position",
        urlKey: "gorev",
        apiParam: "position",
        label: t("personnelCard.filter.position"),
        searchable: true,
      },
      {
        field: "driver",
        urlKey: "surucu",
        apiParam: "driver",
        label: t("personnelCard.filter.driver"),
      },
      completenessStatusDef(t, { apiParam: COMPLETENESS_PARAM }),
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

/** Sunucu süzgecinin bilmediği "eksik durumu" yalnız istemcide uygulanır. */
function withoutClientOnly(params: URLSearchParams) {
  const next = new URLSearchParams(params);
  next.delete(COMPLETENESS_PARAM);
  return next;
}

/** Personel listesi ve kartı (P5-F5): dinamik süzgeç, maskeli kişisel veri, sürücülerden üretim. */
export function PersonnelPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("PERSONNEL_EDIT");
  const [params] = useSearchParams();
  const [target, setTarget] = useState<string | null>(null);
  const [confirming, setConfirming] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const search = params.get(SEARCH_KEY) ?? "";
  const config = usePersonnelFilter();

  const accessors = (
    rows: readonly PersonnelRow[] | undefined,
  ): ClientFacetAccessors<PersonnelRow> => {
    const labelOf = (pick: (row: PersonnelRow) => [string, string]) => (value: string) => {
      const found = rows?.find((row) => pick(row)[0] === value);
      return found ? pick(found)[1] : value;
    };
    return {
      fields: {
        status: {
          value: (r) => r.status,
          label: (v) => t(`personnelCard.status.${v}`),
          options: PERSONNEL_STATUSES,
        },
        company: { value: (r) => r.companyId, label: labelOf((r) => [r.companyId, r.companyName]) },
        branch: { value: (r) => r.branchId, label: labelOf((r) => [r.branchId, r.branchName]) },
        position: { value: (r) => r.position },
        driver: {
          value: (r) => (r.driver ? "true" : "false"),
          label: (v) => t(v === "true" ? "personnelCard.filter.yes" : "personnelCard.filter.no"),
          options: ["true", "false"],
        },
        completeness: completenessStatusField((r: PersonnelRow) => r.missing, t),
      },
    };
  };

  const list = useHybridList<PersonnelRow>({
    queryKey: ["personnel", "all"],
    fetchPage: (query) => apiGet<Page<PersonnelRow>>(`/personnel?${query}`),
    sort: "fullName",
    baseParams: new URLSearchParams({ search }),
    config,
    accessors,
    toApiParams: withoutClientOnly,
  });

  const generate = useMutation({
    mutationFn: () => apiRequest<FromDriversResult>("POST", "/personnel/from-drivers"),
    onSuccess: (result) => {
      setNotice(
        t("personnelCard.fromDrivers.result", {
          created: result.created,
          existing: result.existing,
          skipped: result.skippedDriverCodes.length,
        }),
      );
      void client.invalidateQueries({ queryKey: ["personnel"] });
    },
  });

  const narrowed = search !== "" || params.size > 0;
  const addButton = canEdit ? (
    <Button variant="contained" onClick={() => setTarget(NEW_CARD)}>
      {t("personnelCard.emptyAction")}
    </Button>
  ) : undefined;

  return (
    <>
      <Typography variant="h5" component="h1">
        {t("personnelCard.title")}
      </Typography>
      <Typography color="text.secondary" sx={{ mb: 2 }}>
        {t("personnelCard.subtitle")}
      </Typography>
      <PersonnelDashboardCards />
      <Stack
        direction="row"
        spacing={1}
        useFlexGap
        sx={{ mb: 2, flexWrap: "wrap", alignItems: "flex-start" }}
      >
        <UrlSearchField
          id="personel-ara"
          urlKey={SEARCH_KEY}
          label={t("personnelCard.search")}
          helperText={t("personnelCard.searchHint")}
        />
        <Box sx={{ flexGrow: 1 }} />
        {canEdit && (
          <>
            <Button variant="outlined" onClick={() => setConfirming(true)}>
              {t("personnelCard.fromDrivers.button")}
            </Button>
            {addButton}
          </>
        )}
      </Stack>
      <FacetFilterBar id="personel-suzgec" config={config} client={list.state} />
      {generate.isError && <ErrorState error={generate.error} />}
      <QueryState isPending={list.isPending} error={list.error} />
      {list.ready && (
        <Paper sx={{ mt: 2 }}>
          <DataTable
            rows={list.rows}
            rowKey={(row) => row.id}
            onRowClick={(row) => setTarget(row.id)}
            selectedKey={target}
            empty={
              narrowed
                ? {
                    title: t("personnelCard.emptyFiltered"),
                    description: t("personnelCard.emptyFilteredHint"),
                  }
                : {
                    title: t("personnelCard.empty"),
                    description: t("personnelCard.emptyHint"),
                    action: addButton,
                  }
            }
            columns={[
              {
                id: "fullName",
                header: t("personnelCard.col.fullName"),
                render: (r) => (
                  <Link
                    component="button"
                    type="button"
                    sx={{ textAlign: "left" }}
                    aria-label={t("personnelCard.card.openCard", { name: r.fullName })}
                    onClick={() => setTarget(r.id)}
                  >
                    {r.fullName}
                  </Link>
                ),
              },
              {
                id: "position",
                header: t("personnelCard.col.position"),
                render: (r) => r.position ?? "—",
              },
              {
                id: "company",
                header: t("personnelCard.col.company"),
                render: (r) => r.companyName,
              },
              { id: "branch", header: t("personnelCard.col.branch"), render: (r) => r.branchName },
              {
                id: "status",
                header: t("personnelCard.col.status"),
                render: (r) => t(`personnelCard.status.${r.status}`),
              },
              {
                id: "driver",
                header: t("personnelCard.col.driver"),
                render: (r) => t(r.driver ? "personnelCard.driverYes" : "personnelCard.driverNo"),
              },
              {
                id: "missing",
                header: t("personnelCard.col.missing"),
                render: (r) => <MissingStatusIcon missing={r.missing} />,
              },
            ]}
            pagination={list.pagination}
          />
        </Paper>
      )}
      <PersonnelDrawer
        target={target}
        onClose={() => setTarget(null)}
        onSaved={(row) => {
          setNotice(t("personnelCard.card.saved"));
          setTarget(row.id);
        }}
      />
      <ConfirmDialog
        open={confirming}
        title={t("personnelCard.fromDrivers.title")}
        confirmLabel={t("personnelCard.fromDrivers.confirm")}
        cancelLabel={t("personnelCard.fromDrivers.cancel")}
        onCancel={() => setConfirming(false)}
        onConfirm={() => {
          setConfirming(false);
          generate.mutate();
        }}
      >
        {t("personnelCard.fromDrivers.body")}
      </ConfirmDialog>
      <Snackbar open={notice !== null} autoHideDuration={6000} onClose={() => setNotice(null)}>
        <Alert severity="success" role="status" onClose={() => setNotice(null)}>
          {notice}
        </Alert>
      </Snackbar>
    </>
  );
}
