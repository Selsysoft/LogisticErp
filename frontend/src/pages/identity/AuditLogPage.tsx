import { Link, Stack, Typography } from "@mui/material";
import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useSearchParams } from "react-router-dom";
import { apiGet } from "../../api/client";
import {
  FacetFilterBar,
  filterApiParams,
  type FacetFilterConfig,
} from "../../components/filters/FacetFilterBar";
import type { Facet } from "../../components/filters/FacetFilterCard";
import { listQuery } from "../../components/filters/hybridList";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import { type Column, DataTable, QueryState } from "../finance/common";
import { useListEmpty } from "../finance/listEmpty";
import { auditTargetRoute, describeTarget, maskIds, shortId } from "./auditFormat";
import { AuditEntry, Page } from "./types";

const dateFormat = new Intl.DateTimeFormat("tr-TR", { dateStyle: "short", timeStyle: "medium" });
const SEARCH_KEY = "ara";
const SORT = "createdAt,desc";

function useAuditFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    cards: [
      {
        field: "eventType",
        urlKey: "olay",
        apiParam: "eventType",
        label: t("audit.filter.eventType"),
        searchable: true,
      },
      {
        field: "actor",
        urlKey: "kullanici",
        apiParam: "actor",
        label: t("audit.filter.actor"),
        searchable: true,
      },
    ],
    dateRange: {
      label: t("audit.filter.date"),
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

/**
 * Denetim günlüğü (P4b-F5): sunucu süzgeci ve sayfalaması (`GET /identity/audit-logs` + `/facets`,
 * P4b-B1). Olay ve hedef türü Türkçe, kimlikler kısa gösterilir; süzgeç adreste.
 */
export function AuditLogPage() {
  const { t, i18n } = useTranslation();
  const config = useAuditFilter();
  const [search] = useSearchParams();
  const apiParams = filterApiParams(search, config);
  const filterKey = apiParams.toString();
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(50);
  const [pagedKey, setPagedKey] = useState(filterKey);
  if (pagedKey !== filterKey) {
    // Süzgeç değişince ilk sayfa (çizim sırasında durum düzeltme deseni).
    setPagedKey(filterKey);
    setPage(0);
  }

  const eventLabel = (code: string) =>
    i18n.exists(`audit.events.${code}`) ? t(`audit.events.${code}`) : t("audit.otherEvent");
  const typeLabel = (type: string) =>
    i18n.exists(`audit.targetType.${type}`) ? t(`audit.targetType.${type}`) : t("audit.record");

  const logs = useQuery({
    queryKey: ["audit", "list", filterKey, page, size],
    queryFn: () =>
      apiGet<Page<AuditEntry>>(`/identity/audit-logs?${listQuery(apiParams, page, size, SORT)}`),
    placeholderData: keepPreviousData,
  });
  const fetchFacets = async (params: URLSearchParams) => {
    const facets = await apiGet<Facet[]>(`/identity/audit-logs/facets?${params.toString()}`);
    // Sunucu etiketi değerin kendisidir; olay türü burada Türkçeleşir.
    return facets.map((facet) =>
      facet.field === "eventType"
        ? { ...facet, values: facet.values.map((v) => ({ ...v, label: eventLabel(v.value) })) }
        : facet,
    );
  };
  const empty = useListEmpty(config, {
    title: t("audit.empty"),
    description: t("audit.emptyHint"),
  });

  const columns: Column<AuditEntry>[] = [
    {
      id: "time",
      header: t("audit.time"),
      render: (entry) => (
        <Typography component="span" variant="body2" sx={{ whiteSpace: "nowrap" }}>
          {dateFormat.format(new Date(entry.createdAt))}
        </Typography>
      ),
    },
    { id: "event", header: t("audit.event"), render: (entry) => eventLabel(entry.eventType) },
    {
      id: "actor",
      header: t("audit.actor"),
      render: (entry) => entry.actorEmail ?? t("audit.system"),
    },
    {
      id: "target",
      header: t("audit.target"),
      render: (entry) => {
        const target = describeTarget(entry.target, entry.eventType);
        if (target.text !== null) return maskIds(target.text);
        if (!target.type && !target.id) return "";
        const label = [
          target.type ? typeLabel(target.type) : t("audit.record"),
          ...(target.id ? [shortId(target.id)] : []),
        ].join(" ");
        const route = auditTargetRoute(target.type, target.id);
        return route ? (
          <Link component={RouterLink} to={route}>
            {label}
          </Link>
        ) : (
          label
        );
      },
    },
    { id: "details", header: t("audit.details"), render: (entry) => maskIds(entry.details) },
    { id: "ip", header: t("audit.ip"), render: (entry) => entry.ipAddress },
  ];

  return (
    <>
      <Stack
        direction="row"
        useFlexGap
        sx={{
          justifyContent: "space-between",
          alignItems: "center",
          flexWrap: "wrap",
          gap: 1,
          mb: 2,
        }}
      >
        <Typography variant="h5" component="h1">
          {t("audit.title")}
        </Typography>
        <UrlSearchField id="denetim-ara" urlKey={SEARCH_KEY} label={t("audit.search")} />
      </Stack>
      <FacetFilterBar
        id="denetim-suzgec"
        config={config}
        queryKey={["audit"]}
        fetchFacets={fetchFacets}
      />
      <QueryState isPending={logs.isPending} error={logs.error} />
      {logs.data && (
        <DataTable
          rows={logs.data.content}
          rowKey={(entry) => entry.id}
          columns={columns}
          empty={empty}
          pagination={{
            count: logs.data.totalElements,
            page,
            size,
            onPage: setPage,
            onSize: (next) => {
              setSize(next);
              setPage(0);
            },
          }}
        />
      )}
    </>
  );
}
