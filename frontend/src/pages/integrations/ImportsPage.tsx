import {
  Alert,
  Box,
  Button,
  Chip,
  Link,
  MenuItem,
  Stack,
  TextField,
  Tooltip,
  Typography,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ChangeEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useNavigate, useParams } from "react-router-dom";
import { apiGet, apiRequest, apiUpload } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { useClientFacets, useClientPaging } from "../../components/filters/clientFacets";
import { FacetFilterBar, type FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import {
  DataTable,
  FormDialog,
  formatMoney,
  QueryState,
  SectionHeader,
  useBranchOptions,
  useCan,
  useConfirm,
} from "../finance/common";
import { formatDateTime } from "../operations/common";
import { useIntegrationOptions, useListEmpty } from "./common";
import { ImportBatch, ImportDetail, ImportRow } from "./types";

const STATUS_COLORS = {
  MATCHED: "info",
  UNMATCHED: "warning",
  ERROR: "error",
  POSTED: "success",
  IGNORED: "default",
} as const;
const ROW_STATUSES = ["MATCHED", "UNMATCHED", "ERROR", "POSTED", "IGNORED"];
const SEARCH_KEY = "ara";

export function useImportFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: {
      field: "kind",
      urlKey: "tur",
      apiParam: "kind",
      label: t("integrations.field.importKind"),
    },
    cards: [
      {
        field: "payee",
        urlKey: "cari",
        apiParam: "payee",
        label: t("integrations.field.payee"),
        searchable: true,
      },
    ],
    dateRange: {
      label: t("integrations.filter.date"),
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

export function useImportRowFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: {
      field: "status",
      urlKey: "durum",
      apiParam: "status",
      label: t("integrations.filter.status"),
    },
    cards: [
      {
        field: "plate",
        urlKey: "plaka",
        apiParam: "plate",
        label: t("fleet.field.plate"),
        searchable: true,
      },
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

/** HGS/OGS ve yakıt dosyaları (P4b-F6): yükleme alanı + süzgeçli dosya listesi. */
export function ImportsPage() {
  const { t } = useTranslation();
  const canEdit = useCan("FLEET_EDIT");
  const navigate = useNavigate();
  const options = useIntegrationOptions();
  const { optionsFor } = useBranchOptions();
  const [kind, setKind] = useState("TOLL");
  const [accountId, setAccountId] = useState("");
  const [branchId, setBranchId] = useState("");
  const batches = useQuery({
    queryKey: ["integration", "imports"],
    queryFn: () => apiGet<ImportBatch[]>("/integration/imports"),
  });
  const upload = useMutation({
    mutationFn: (file: File) => {
      const form = new FormData();
      form.append("file", file);
      const query = new URLSearchParams({ kind, accountId, branchId });
      return apiUpload<ImportDetail>(`/integration/imports?${query}`, form);
    },
    onSuccess: (detail) => navigate(`/integrations/imports/${detail.batch.id}`),
  });
  const onPick = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = "";
    if (file) {
      upload.mutate(file);
    }
  };
  const uploadBlocked = !accountId || !branchId;
  const config = useImportFilter();
  const filter = useClientFacets(batches.data, batches.data?.length, config, {
    fields: {
      kind: {
        value: (r) => r.kind,
        label: (v) => t(`integrations.importKind.${v}`),
        options: ["TOLL", "FUEL"],
      },
      payee: { value: (r) => r.accountName },
    },
    date: (r) => r.createdAt,
    text: { urlKey: SEARCH_KEY, of: (r) => r.fileName },
  });
  const paging = useClientPaging(filter.rows, filter.filterKey);
  const empty = useListEmpty(config);

  return (
    <Stack spacing={3}>
      {canEdit && (
        <Box>
          <SectionHeader title={t("integrations.sections.newImport")} />
          <Alert severity="info" sx={{ mb: 2 }}>
            {t(`integrations.notice.format${kind}`)}
          </Alert>
          {upload.isError && <ErrorState error={upload.error} />}
          <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
            <TextField
              select
              size="small"
              label={t("integrations.field.importKind")}
              value={kind}
              onChange={(event) => setKind(event.target.value)}
              sx={{ minWidth: 160 }}
            >
              <MenuItem value="TOLL">{t("integrations.importKind.TOLL")}</MenuItem>
              <MenuItem value="FUEL">{t("integrations.importKind.FUEL")}</MenuItem>
            </TextField>
            <TextField
              select
              size="small"
              label={t("integrations.field.payee")}
              value={accountId}
              onChange={(event) => setAccountId(event.target.value)}
              sx={{ minWidth: 200 }}
            >
              {(options.data?.accounts ?? []).map((account) => (
                <MenuItem key={account.id} value={account.id}>
                  {account.label}
                </MenuItem>
              ))}
            </TextField>
            <TextField
              select
              size="small"
              label={t("finance.field.branch")}
              value={branchId}
              onChange={(event) => setBranchId(event.target.value)}
              sx={{ minWidth: 160 }}
            >
              {optionsFor().map((option) => (
                <MenuItem key={option.value} value={option.value}>
                  {option.label}
                </MenuItem>
              ))}
            </TextField>
            <Tooltip title={uploadBlocked ? t("integrations.notice.pickPayeeAndBranch") : ""}>
              {/* Pasif düğme olay almaz; ipucu sarmalayıcı span üzerinden gösterilir. */}
              <span>
                <Button
                  variant="contained"
                  component="label"
                  disabled={uploadBlocked || upload.isPending}
                >
                  {t("integrations.action.uploadFile")}
                  <input hidden type="file" accept=".csv,.txt" onChange={onPick} />
                </Button>
              </span>
            </Tooltip>
          </Stack>
          {uploadBlocked && (
            <Typography variant="body2" color="text.secondary" sx={{ mt: 1 }}>
              {t("integrations.notice.pickPayeeAndBranch")}
            </Typography>
          )}
        </Box>
      )}
      <Box>
        <SectionHeader title={t("integrations.sections.imports")}>
          <UrlSearchField
            id="dosya-ara"
            urlKey={SEARCH_KEY}
            label={t("integrations.filter.searchImports")}
          />
        </SectionHeader>
        <FacetFilterBar id="dosya-suzgec" config={config} client={filter.state} />
        <QueryState isPending={batches.isPending} error={batches.error} />
        {batches.data && (
          <DataTable
            rows={paging.pageRows}
            rowKey={(row) => row.id}
            pagination={paging.pagination}
            empty={empty({
              title: t("integrations.empty.imports"),
              description: t("integrations.empty.importsHint"),
            })}
            columns={[
              {
                header: t("integrations.field.file"),
                render: (r) => (
                  <Link component={RouterLink} to={`/integrations/imports/${r.id}`}>
                    {r.fileName}
                  </Link>
                ),
              },
              {
                header: t("integrations.field.importKind"),
                render: (r) => t(`integrations.importKind.${r.kind}`),
              },
              { header: t("integrations.field.payee"), render: (r) => r.accountName },
              {
                header: t("integrations.field.duplicates"),
                align: "right",
                render: (r) => r.duplicates,
              },
              { header: t("finance.field.date"), render: (r) => formatDateTime(r.createdAt) },
            ]}
          />
        )}
      </Box>
    </Stack>
  );
}

export function ImportDetailPage() {
  const { t } = useTranslation();
  const { id = "" } = useParams();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const options = useIntegrationOptions();
  const [assigning, setAssigning] = useState<ImportRow | null>(null);
  const key = ["integration", "imports", id];
  const detail = useQuery({
    queryKey: key,
    queryFn: () => apiGet<ImportDetail>(`/integration/imports/${id}`),
  });
  const refresh = () => client.invalidateQueries({ queryKey: key });
  const post = useMutation({
    mutationFn: () => apiRequest("POST", `/integration/imports/${id}/post`),
    onSuccess: refresh,
  });
  const ignore = useMutation({
    mutationFn: (rowId: string) => apiRequest("POST", `/integration/import-rows/${rowId}/ignore`),
    onSuccess: refresh,
  });
  const confirm = useConfirm({
    title: t("integrations.confirm.title"),
    confirm: t("integrations.confirm.ignore"),
    cancel: t("integrations.confirm.cancel"),
  });
  const askIgnore = async (row: ImportRow) => {
    if (
      await confirm.ask(
        t("integrations.confirm.ignoreRow", { lineNo: row.lineNo, plate: row.plate ?? "—" }),
      )
    ) {
      ignore.mutate(row.id);
    }
  };
  const config = useImportRowFilter();
  const filter = useClientFacets(detail.data?.rows, detail.data?.rows.length, config, {
    fields: {
      status: {
        value: (r) => r.status,
        label: (v) => t(`integrations.rowStatus.${v}`),
        options: ROW_STATUSES,
      },
      plate: { value: (r) => r.plate },
    },
    text: {
      urlKey: SEARCH_KEY,
      of: (r) => `${r.plate ?? ""} ${r.place ?? ""} ${r.shipmentNumber ?? ""}`,
    },
  });
  const paging = useClientPaging(filter.rows, filter.filterKey, 50);
  const empty = useListEmpty(config);

  if (!detail.data) {
    return <QueryState isPending={detail.isPending} error={detail.error} />;
  }
  const { batch, rows } = detail.data;
  const ready = rows.filter((row) => row.status === "MATCHED").length;

  return (
    <Stack spacing={2}>
      <SectionHeader title={`${batch.fileName} · ${t(`integrations.importKind.${batch.kind}`)}`}>
        {canEdit && (
          <Button
            variant="contained"
            disabled={ready === 0 || post.isPending}
            onClick={() => post.mutate()}
          >
            {t("integrations.action.post", { count: ready })}
          </Button>
        )}
      </SectionHeader>
      <Typography variant="body2">
        {t("integrations.field.payee")}: {batch.accountName}
        {batch.duplicates > 0
          ? ` · ${t("integrations.notice.duplicates", { count: batch.duplicates })}`
          : ""}
      </Typography>
      {post.isError && <ErrorState error={post.error} />}
      {ignore.isError && <ErrorState error={ignore.error} />}
      {confirm.dialog}
      <Stack direction="row" sx={{ justifyContent: "flex-end" }}>
        <UrlSearchField
          id="satir-ara"
          urlKey={SEARCH_KEY}
          label={t("integrations.filter.searchRows")}
        />
      </Stack>
      <FacetFilterBar id="satir-suzgec" config={config} client={filter.state} />
      <DataTable
        rows={paging.pageRows}
        rowKey={(row) => row.id}
        pagination={paging.pagination}
        empty={empty({ title: t("integrations.empty.importRows") })}
        columns={[
          { header: "#", render: (r) => r.lineNo },
          { header: t("fleet.field.plate"), render: (r) => r.plate },
          {
            header: t("finance.field.date"),
            render: (r) => (r.occurredAt ? formatDateTime(r.occurredAt) : ""),
          },
          { header: t("integrations.field.place"), render: (r) => r.place },
          {
            header: t("finance.field.amount"),
            align: "right",
            render: (r) => (r.money ? formatMoney(r.money) : ""),
          },
          { header: t("customs.field.shipment"), render: (r) => r.shipmentNumber },
          {
            header: t("finance.field.status"),
            render: (r) => (
              <Chip
                size="small"
                color={STATUS_COLORS[r.status]}
                label={t(`integrations.rowStatus.${r.status}`)}
              />
            ),
          },
          { header: t("integrations.field.message"), render: (r) => r.message },
          {
            header: t("common.actions"),
            align: "right",
            render: (r) =>
              canEdit &&
              (r.status === "UNMATCHED" || r.status === "MATCHED") && (
                <>
                  <Button size="small" onClick={() => setAssigning(r)}>
                    {t("integrations.action.assign")}
                  </Button>
                  <Button size="small" color="error" onClick={() => void askIgnore(r)}>
                    {t("integrations.action.ignore")}
                  </Button>
                </>
              ),
          },
        ]}
      />
      {assigning && options.data && (
        <FormDialog
          title={`${t("integrations.action.assign")} · ${assigning.plate ?? ""}`}
          fields={[
            {
              name: "shipmentId",
              label: t("customs.field.shipment"),
              type: "select",
              required: true,
              options: options.data.shipments.map((s) => ({ value: s.id, label: s.label })),
            },
          ]}
          onClose={() => setAssigning(null)}
          onSubmit={(values) =>
            apiRequest("PUT", `/integration/import-rows/${assigning.id}`, values)
          }
          onSaved={() => {
            setAssigning(null);
            void refresh();
          }}
        />
      )}
    </Stack>
  );
}
