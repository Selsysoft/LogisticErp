import { Chip, Link, TextField, ToggleButton, ToggleButtonGroup } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useSearchParams } from "react-router-dom";
import { apiGet } from "../../api/client";
import { DateField } from "../../components/DateField";
import {
  ClientFacetAccessors,
  useClientFacets,
  useClientPaging,
} from "../../components/filters/clientFacets";
import { FacetFilterBar, FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { DataTable, QueryState, SectionHeader, shiftDays, today } from "../finance/common";
import { AvailabilityRow } from "./types";
import { useVehicleList } from "./vehicleApi";
import { OperationStatusChip } from "./vehicleOperation";

const COLORS = { AVAILABLE: "success", WARNING: "warning", BLOCKED: "error" } as const;
const AVAILABILITIES = ["AVAILABLE", "WARNING", "BLOCKED"] as const;

/** Uygunluk süzgeci (P4b-F2): durum çipleri (uygun / uyarı / kullanılamaz), istemci modu. */
function useAvailabilityFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: {
      field: "availability",
      urlKey: "durum",
      apiParam: "availability",
      label: t("finance.field.status"),
    },
    cards: [],
  };
}

/** Kaynağın kartı: araç ve sürücü listesinde çekmece adresiyle açılır. */
function subjectPath(row: AvailabilityRow) {
  return row.subjectType === "VEHICLE"
    ? `/fleet/vehicles?arac=${row.subjectId}`
    : `/fleet/drivers?surucu=${row.subjectId}`;
}

export function AvailabilityPage() {
  const { t } = useTranslation();
  const [params] = useSearchParams();
  const [type, setType] = useState<"VEHICLE" | "DRIVER">("VEHICLE");
  const [from, setFrom] = useState(today());
  const [to, setTo] = useState(shiftDays(today(), 3));
  const [minTon, setMinTon] = useState("");

  const rows = useQuery({
    queryKey: ["fleet", "availability", type, from, to, minTon],
    queryFn: () =>
      apiGet<AvailabilityRow[]>(
        `/fleet/availability?type=${type}&from=${from}&to=${to}${minTon && type === "VEHICLE" ? `&minTon=${minTon}` : ""}`,
      ),
    enabled: !!from && !!to,
  });
  // Araç görünümünde operasyon durumu araç listesinden (tek istek) eşlenir; sürücüde sütun yok.
  const vehicleList = useVehicleList("");
  const operationOf = (id: string) => vehicleList.data?.content.find((v) => v.id === id)?.operation;
  const config = useAvailabilityFilter();
  const accessors: ClientFacetAccessors<AvailabilityRow> = {
    fields: {
      availability: {
        value: (r) => r.availability,
        label: (v) => t(`fleet.availability.${v}`),
        options: AVAILABILITIES,
      },
    },
  };
  const filter = useClientFacets(rows.data, rows.data?.length, config, accessors);
  const paging = useClientPaging(filter.rows, `${params.toString()}|${type}|${from}|${to}`);

  /** Kodları okunur metne çevirir: EXPIRED:SRC → "Süresi dolmuş: SRC". */
  const describe = (issue: string) => {
    const [code, value] = issue.split(":");
    if (code === "EXPIRED" || code === "MISSING") {
      return `${t(`fleet.issue.${code}`)}: ${t(`fleet.docType.${value}`, { defaultValue: value })}`;
    }
    if (code === "STATUS") {
      return t(`fleet.${type === "VEHICLE" ? "vehicleStatus" : "driverStatus"}.${value}`);
    }
    return t(`fleet.issue.${code}`);
  };

  return (
    <>
      <SectionHeader title={t("fleet.tabs.availability")}>
        <ToggleButtonGroup
          exclusive
          size="small"
          value={type}
          onChange={(_, value: "VEHICLE" | "DRIVER" | null) => value && setType(value)}
        >
          <ToggleButton value="VEHICLE">{t("fleet.tabs.vehicles")}</ToggleButton>
          <ToggleButton value="DRIVER">{t("fleet.tabs.drivers")}</ToggleButton>
        </ToggleButtonGroup>
        <DateField size="small" label={t("finance.field.from")} value={from} onChange={setFrom} />
        <DateField size="small" label={t("finance.field.to")} value={to} onChange={setTo} />
        {type === "VEHICLE" && (
          <TextField
            size="small"
            label={t("fleet.field.minTon")}
            value={minTon}
            onChange={(event) => setMinTon(event.target.value.replace(",", "."))}
            sx={{ width: 130 }}
          />
        )}
      </SectionHeader>
      <FacetFilterBar id="uygunluk-suzgec" config={config} client={filter.state} />
      <QueryState isPending={rows.isPending} error={rows.error} />
      {rows.data && (
        <DataTable
          rows={paging.pageRows}
          rowKey={(row) => row.subjectId}
          empty={{ title: t("fleet.overview.noAvailability") }}
          columns={[
            {
              id: "name",
              header: t("finance.field.name"),
              render: (r) => (
                <Link component={RouterLink} to={subjectPath(r)}>
                  {r.name}
                </Link>
              ),
            },
            {
              id: "availability",
              header: t("finance.field.status"),
              render: (r) => (
                <Chip
                  size="small"
                  color={COLORS[r.availability]}
                  label={t(`fleet.availability.${r.availability}`)}
                />
              ),
            },
            ...(type === "VEHICLE"
              ? [
                  {
                    id: "operation",
                    header: t("vehicleStatus.column"),
                    render: (r: AvailabilityRow) => (
                      <OperationStatusChip operation={operationOf(r.subjectId)} />
                    ),
                  },
                ]
              : []),
            {
              id: "issues",
              header: t("fleet.field.issues"),
              render: (r) => r.issues.map((issue) => <div key={issue}>{describe(issue)}</div>),
            },
          ]}
          pagination={paging.pagination}
        />
      )}
    </>
  );
}
