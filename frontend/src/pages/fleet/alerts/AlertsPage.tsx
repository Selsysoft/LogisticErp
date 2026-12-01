import { Box, Stack, Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import {
  FacetFilterBar,
  filterApiParams,
  type FacetFilterConfig,
} from "../../../components/filters/FacetFilterBar";
import { UrlSearchField } from "../../../components/filters/UrlSearchField";
import { EmptyState } from "../../../components/EmptyState";
import { QueryState, SectionHeader } from "../../finance/common";
import { FleetBox } from "../vehicleForm";
import { fetchAlertFacets, useAlertList } from "./alertApi";
import { AlertGroupList } from "./AlertGroupList";

const SEARCH_KEY = "ara";

/** Süzgeç alanı → çeviri öneki (sunucu `label` yerine yerel ad). */
const FACET_I18N: Record<string, string> = {
  severity: "alerts.severity",
  category: "alerts.category",
  subjectType: "alerts.subjectType",
};

function useAlertFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    cards: [
      {
        field: "severity",
        urlKey: "seviye",
        apiParam: "severity",
        label: t("alerts.page.severity"),
      },
      {
        field: "category",
        urlKey: "kategori",
        apiParam: "category",
        label: t("alerts.page.category"),
      },
      {
        field: "subjectType",
        urlKey: "tur",
        apiParam: "subjectType",
        label: t("alerts.page.subject"),
      },
      { field: "branch", urlKey: "isyeri", apiParam: "branchId", label: t("finance.field.branch") },
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "q" }],
  };
}

/** Yaklaşanlar sayfası: sunucu süzgeçli, varlık bazlı gruplu uyarı listesi. */
export function AlertsPage() {
  const { t } = useTranslation();
  const [search] = useSearchParams();
  const config = useAlertFilter();
  const params = filterApiParams(search, config);
  const list = useAlertList(params);
  const narrowed = params.toString() !== "";
  const facets = async (facetParams: URLSearchParams) => {
    const result = await fetchAlertFacets(facetParams);
    return result.map((facet) => ({
      ...facet,
      values: facet.values.map((value) => {
        const prefix = FACET_I18N[facet.field];
        return prefix
          ? { ...value, label: t(`${prefix}.${value.value}`, { defaultValue: value.label }) }
          : value;
      }),
    }));
  };
  return (
    <Stack spacing={2}>
      <SectionHeader title={t("alerts.page.title")}>
        <UrlSearchField id="uyari-ara" urlKey={SEARCH_KEY} label={t("alerts.page.search")} />
      </SectionHeader>
      <FacetFilterBar
        id="uyari-suzgec"
        config={config}
        queryKey={["alerts"]}
        fetchFacets={facets}
      />
      <FleetBox tone="primary">
        <QueryState isPending={list.isPending} error={list.error} />
        {list.data &&
          (list.data.groups.length === 0 ? (
            <EmptyState
              title={t("alerts.page.empty")}
              description={narrowed ? t("alerts.page.emptyHelp") : undefined}
            />
          ) : (
            <Box>
              <Typography variant="caption" color="text.secondary" component="p" sx={{ mb: 1 }}>
                {t("alerts.page.total", { count: list.data.itemCount })}
              </Typography>
              <AlertGroupList groups={list.data.groups} idPrefix="uyari-sayfa" />
            </Box>
          ))}
      </FleetBox>
    </Stack>
  );
}
