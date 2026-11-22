import { Alert, Button, Chip, Link, Stack, Typography } from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useParams } from "react-router-dom";
import { apiGet, apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { useClientFacets, useClientPaging } from "../../components/filters/clientFacets";
import { FacetFilterBar, type FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import { orNull } from "../crm/common";
import {
  DataTable,
  useConfirm,
  FormDialog,
  formatAmount,
  formatDate,
  formatMoney,
  QueryState,
  SectionHeader,
  today,
  useCan,
  useCurrencies,
} from "../finance/common";
import {
  isDestructiveStatus,
  nextDeclarationStatuses,
  useCustomsOptions,
  useListEmpty,
} from "./common";
import { Declaration, DeclarationStatus } from "./types";

const TYPES = ["EXPORT", "IMPORT", "TRANSIT"];
const STATUSES = ["DRAFT", "SUBMITTED", "CLEARED", "REJECTED", "CANCELLED"];
const STATUS_COLORS = {
  DRAFT: "default",
  SUBMITTED: "info",
  CLEARED: "success",
  REJECTED: "error",
  CANCELLED: "default",
} as const;
const SEARCH_KEY = "ara";

export function useDeclarationFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: {
      field: "status",
      urlKey: "durum",
      apiParam: "status",
      label: t("customs.filter.status"),
    },
    cards: [
      { field: "type", urlKey: "tur", apiParam: "type", label: t("customs.field.type") },
      {
        field: "office",
        urlKey: "idare",
        apiParam: "office",
        label: t("customs.field.office"),
        searchable: true,
      },
    ],
    dateRange: {
      label: t("customs.filter.date"),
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

/** Gümrük beyanları (P4b-F6): uç tam dizi döner; süzgeç, adet ve sayfalama istemcide. */
export function DeclarationsPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("CUSTOMS_EDIT");
  const options = useCustomsOptions();
  const currencies = useCurrencies();
  const [adding, setAdding] = useState(false);
  const declarations = useQuery({
    queryKey: ["customs", "declarations"],
    queryFn: () => apiGet<Declaration[]>("/customs/declarations"),
  });
  const config = useDeclarationFilter();
  const filter = useClientFacets(declarations.data, declarations.data?.length, config, {
    fields: {
      status: {
        value: (r) => r.status,
        label: (v) => t(`customs.status.${v}`),
        options: STATUSES,
      },
      type: { value: (r) => r.type, label: (v) => t(`customs.type.${v}`) },
      office: { value: (r) => r.customsOffice },
    },
    date: (r) => r.declaredOn,
    text: {
      urlKey: SEARCH_KEY,
      of: (r) => `${r.number} ${r.shipmentNumber} ${r.registrationNo ?? ""}`,
    },
  });
  const paging = useClientPaging(filter.rows, filter.filterKey);
  const empty = useListEmpty(config);
  const addButton = canEdit && (
    <Button variant="contained" onClick={() => setAdding(true)}>
      {t("customs.action.newDeclaration")}
    </Button>
  );

  return (
    <>
      <SectionHeader title={t("customs.tabs.declarations")}>
        <UrlSearchField
          id="beyan-ara"
          urlKey={SEARCH_KEY}
          label={t("customs.filter.searchDeclarations")}
        />
        {addButton}
      </SectionHeader>
      <Alert severity="info" sx={{ mb: 2 }}>
        {t("customs.notice.manual")}
      </Alert>
      <FacetFilterBar id="beyan-suzgec" config={config} client={filter.state} />
      <QueryState isPending={declarations.isPending} error={declarations.error} />
      {declarations.data && (
        <DataTable
          rows={paging.pageRows}
          rowKey={(row) => row.id}
          pagination={paging.pagination}
          empty={empty({
            title: t("customs.empty.declarations"),
            description: t("customs.empty.declarationsHint"),
            action: addButton,
          })}
          columns={[
            {
              header: t("finance.field.number"),
              render: (r) => (
                <Link component={RouterLink} to={`/customs/declarations/${r.id}`}>
                  {r.number}
                </Link>
              ),
            },
            { header: t("customs.field.shipment"), render: (r) => r.shipmentNumber },
            { header: t("customs.field.type"), render: (r) => t(`customs.type.${r.type}`) },
            { header: t("customs.field.office"), render: (r) => r.customsOffice },
            { header: t("customs.field.registrationNo"), render: (r) => r.registrationNo },
            { header: t("finance.field.date"), render: (r) => formatDate(r.declaredOn) },
            {
              header: t("customs.field.totalValue"),
              align: "right",
              render: (r) => formatMoney(r.totalValue),
            },
            {
              header: t("finance.field.status"),
              render: (r) => (
                <Chip
                  size="small"
                  color={STATUS_COLORS[r.status]}
                  label={t(`customs.status.${r.status}`)}
                />
              ),
            },
          ]}
        />
      )}
      {adding && options.data && currencies.data && (
        <FormDialog
          title={t("customs.action.newDeclaration")}
          fields={[
            {
              name: "shipmentId",
              label: t("customs.field.shipment"),
              type: "select",
              required: true,
              options: options.data.shipments.map((s) => ({ value: s.id, label: s.label })),
            },
            {
              name: "type",
              label: t("customs.field.type"),
              type: "select",
              required: true,
              defaultValue: "EXPORT",
              options: TYPES.map((value) => ({ value, label: t(`customs.type.${value}`) })),
            },
            { name: "customsOffice", label: t("customs.field.office"), required: true },
            {
              name: "declaredOn",
              label: t("finance.field.date"),
              type: "date",
              required: true,
              defaultValue: today(),
            },
            {
              name: "currency",
              label: t("finance.field.currency"),
              type: "select",
              required: true,
              defaultValue: "EUR",
              options: currencies.data.map((c) => ({ value: c.code, label: c.code })),
            },
          ]}
          onClose={() => setAdding(false)}
          onSubmit={(values) => apiRequest("POST", "/customs/declarations", values)}
          onSaved={() => {
            setAdding(false);
            void client.invalidateQueries({ queryKey: ["customs"] });
          }}
        />
      )}
    </>
  );
}

export function DeclarationDetailPage() {
  const { t } = useTranslation();
  const { id = "" } = useParams();
  const client = useQueryClient();
  const canEdit = useCan("CUSTOMS_EDIT");
  const [addingLine, setAddingLine] = useState(false);
  const [target, setTarget] = useState<DeclarationStatus | null>(null);
  const declaration = useQuery({
    queryKey: ["customs", "declarations", id],
    queryFn: () => apiGet<Declaration>(`/customs/declarations/${id}`),
  });
  const refresh = () => client.invalidateQueries({ queryKey: ["customs"] });
  const removeLine = useMutation({
    mutationFn: (lineId: string) => apiRequest("DELETE", `/customs/declaration-lines/${lineId}`),
    onSuccess: refresh,
  });
  const move = useMutation({
    mutationFn: (status: DeclarationStatus) =>
      apiRequest("POST", `/customs/declarations/${id}/status`, { status }),
    onSuccess: refresh,
  });
  const confirmDelete = useConfirm({
    title: t("customs.confirm.title"),
    confirm: t("customs.confirm.delete"),
    cancel: t("customs.confirm.cancel"),
  });
  const confirmMove = useConfirm({
    title: t("customs.confirm.title"),
    confirm: t("customs.confirm.proceed"),
    cancel: t("customs.confirm.cancel"),
  });
  const askRemoveLine = async (lineId: string, hsCode: string) => {
    if (await confirmDelete.ask(t("customs.confirm.deleteLine", { hsCode }))) {
      removeLine.mutate(lineId);
    }
  };
  const askMove = async (status: DeclarationStatus) => {
    if (
      !isDestructiveStatus(status) ||
      (await confirmMove.ask(t("customs.confirm.move", { status: t(`customs.status.${status}`) })))
    ) {
      move.mutate(status);
    }
  };

  if (!declaration.data) {
    return <QueryState isPending={declaration.isPending} error={declaration.error} />;
  }
  const data = declaration.data;
  const draft = data.status === "DRAFT";

  return (
    <Stack spacing={2}>
      <SectionHeader title={`${data.number} · ${data.shipmentNumber}`}>
        <Chip color={STATUS_COLORS[data.status]} label={t(`customs.status.${data.status}`)} />
        {canEdit &&
          nextDeclarationStatuses(data.status).map((status) => (
            <Button
              key={status}
              variant={status === "SUBMITTED" || status === "CLEARED" ? "contained" : "outlined"}
              color={status === "REJECTED" || status === "CANCELLED" ? "error" : "primary"}
              disabled={move.isPending}
              onClick={() => (status === "SUBMITTED" ? setTarget(status) : void askMove(status))}
            >
              {t(`customs.action.to.${status}`)}
            </Button>
          ))}
      </SectionHeader>
      {confirmDelete.dialog}
      {confirmMove.dialog}
      {move.isError && <ErrorState error={move.error} />}
      {removeLine.isError && <ErrorState error={removeLine.error} />}
      <Typography variant="body2">
        {t(`customs.type.${data.type}`)} · {data.customsOffice} · {formatDate(data.declaredOn)}
        {data.registrationNo
          ? ` · ${t("customs.field.registrationNo")}: ${data.registrationNo}`
          : ""}
      </Typography>
      <SectionHeader title={t("customs.sections.lines")}>
        {canEdit && draft && (
          <Button variant="outlined" onClick={() => setAddingLine(true)}>
            {t("customs.action.addLine")}
          </Button>
        )}
      </SectionHeader>
      <DataTable
        rows={data.lines}
        rowKey={(row) => row.id}
        empty={{
          title: t("customs.empty.lines"),
          description: draft ? t("customs.empty.linesHint") : undefined,
        }}
        columns={[
          { header: t("customs.field.hsCode"), render: (r) => r.hsCode },
          { header: t("finance.field.description"), render: (r) => r.description },
          {
            header: t("operations.field.quantity"),
            align: "right",
            render: (r) => (r.quantity ? formatAmount(r.quantity) : ""),
          },
          {
            header: t("operations.field.weightKg"),
            align: "right",
            render: (r) => (r.weightKg ? formatAmount(r.weightKg) : ""),
          },
          {
            header: t("customs.field.value"),
            align: "right",
            render: (r) => `${formatAmount(r.value)} ${data.totalValue.currency}`,
          },
          {
            header: t("common.actions"),
            align: "right",
            render: (r) =>
              canEdit &&
              draft && (
                <Button
                  size="small"
                  color="error"
                  onClick={() => void askRemoveLine(r.id, r.hsCode)}
                >
                  {t("common.delete")}
                </Button>
              ),
          },
        ]}
      />
      <Typography variant="subtitle2" sx={{ textAlign: "right" }}>
        {t("customs.field.totalValue")}: {formatMoney(data.totalValue)}
      </Typography>
      {addingLine && (
        <FormDialog
          title={t("customs.action.addLine")}
          fields={[
            { name: "hsCode", label: t("customs.field.hsCode"), required: true },
            { name: "description", label: t("finance.field.description"), required: true },
            { name: "quantity", label: t("operations.field.quantity"), type: "amount" },
            { name: "weightKg", label: t("operations.field.weightKg"), type: "amount" },
            { name: "value", label: t("customs.field.value"), type: "amount", required: true },
          ]}
          onClose={() => setAddingLine(false)}
          onSubmit={(values) =>
            apiRequest("POST", `/customs/declarations/${id}/lines`, {
              hsCode: values.hsCode,
              description: values.description,
              quantity: orNull(values.quantity),
              weightKg: orNull(values.weightKg),
              value: values.value,
            })
          }
          onSaved={() => {
            setAddingLine(false);
            void refresh();
          }}
        />
      )}
      {target && (
        <FormDialog
          title={t(`customs.action.to.${target}`)}
          fields={[
            { name: "registrationNo", label: t("customs.field.registrationNo"), required: true },
          ]}
          onClose={() => setTarget(null)}
          onSubmit={(values) =>
            apiRequest("POST", `/customs/declarations/${id}/status`, {
              status: target,
              registrationNo: values.registrationNo,
            })
          }
          onSaved={() => {
            setTarget(null);
            void refresh();
          }}
        />
      )}
    </Stack>
  );
}
