import { TextField } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet } from "../../api/client";
import { formatDateTime } from "../operations/common";
import { DataTable, QueryState } from "../finance/common";
import { EntityChangeLog } from "./types";

/** Günlük sekmesinin kaynak türü: sunucu uç öneki ve alan çevirisinin ad alanı. */
export type ChangeLogSubject = "vehicle" | "driver" | "tariff";

const PATHS: Record<ChangeLogSubject, (id: string) => string> = {
  vehicle: (id) => `/fleet/vehicles/${id}/change-log`,
  driver: (id) => `/fleet/drivers/${id}/change-log`,
  tariff: (id) => `/crm/tariffs/${id}/change-log`,
};

/**
 * "Günlük" sekmesi (P9-F2): kartın alan düzeyi değişiklik günlüğü: alan, eski, yeni, kim, ne zaman.
 * Kişisel alan (T.C. no, telefon, adres) ve mali izni olmayan okuyucuya ücret alanı için sunucu
 * değer göndermez; satırda "değişti" görünür.
 */
export function EntityChangeLogTab({ subject, id }: { subject: ChangeLogSubject; id: string }) {
  const { t } = useTranslation();
  const [search, setSearch] = useState("");
  const log = useQuery({
    queryKey: ["change-log", subject, id],
    queryFn: () => apiGet<EntityChangeLog[]>(PATHS[subject](id)),
  });
  const fieldLabel = (name: string) =>
    t(`fleet.entityLog.field.${subject}.${name}`, {
      defaultValue: t(`fleet.entityLog.field.common.${name}`, { defaultValue: name }),
    });
  const needle = search.trim().toLocaleLowerCase("tr");
  const rows = (log.data ?? []).filter(
    (row) =>
      needle === "" ||
      `${fieldLabel(row.field)} ${row.createdBy ?? ""}`.toLocaleLowerCase("tr").includes(needle),
  );
  if (!log.data) {
    return <QueryState isPending={log.isPending} error={log.error} />;
  }
  return (
    <>
      {log.data.length > 0 && (
        <TextField
          id={`gunluk-ara-${subject}`}
          size="small"
          label={t("fleet.entityLog.search")}
          helperText={t("fleet.entityLog.searchHint")}
          value={search}
          onChange={(event) => setSearch(event.target.value)}
          sx={{ mb: 2, minWidth: { sm: 280 } }}
        />
      )}
      <DataTable
        rows={rows}
        rowKey={(row) => row.id}
        empty={{
          title: log.data.length === 0 ? t("fleet.entityLog.empty") : t("fleet.entityLog.noMatch"),
        }}
        columns={[
          {
            id: "field",
            header: t("fleet.entityLog.column.field"),
            render: (row) => fieldLabel(row.field),
          },
          {
            id: "oldValue",
            header: t("fleet.entityLog.column.oldValue"),
            render: (row) => (row.valueHidden ? "" : (row.oldValue ?? "—")),
          },
          {
            id: "newValue",
            header: t("fleet.entityLog.column.newValue"),
            render: (row) =>
              row.valueHidden ? t("fleet.entityLog.changed") : (row.newValue ?? "—"),
          },
          {
            id: "createdBy",
            header: t("fleet.entityLog.column.createdBy"),
            render: (row) => row.createdBy ?? "",
          },
          {
            id: "createdAt",
            header: t("fleet.entityLog.column.createdAt"),
            render: (row) => formatDateTime(row.createdAt),
          },
        ]}
      />
    </>
  );
}
