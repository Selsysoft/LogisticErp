import { Alert, Button, Chip, Link, Stack, Typography } from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useSearchParams } from "react-router-dom";
import { apiGet, apiRequest } from "../../api/client";
import { useAuthStore } from "../../auth/authStore";
import { ErrorState } from "../../components/ErrorState";
import { useClientFacets, useClientPaging } from "../../components/filters/clientFacets";
import { FacetFilterBar, type FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import { orNull } from "../crm/common";
import {
  DataTable,
  FormDialog,
  QueryState,
  SectionHeader,
  useCan,
  useConfirm,
  useMultiCompany,
} from "../finance/common";
import { kindsFor, matchesSearch, useListEmpty } from "./common";
import { EDocument, EDocumentCandidate, EDocumentSettings } from "./types";

const STATUS_COLORS = {
  SENT: "info",
  ACCEPTED: "success",
  REJECTED: "error",
  CANCELLED: "default",
} as const;
const DOCUMENT_STATUSES = ["SENT", "ACCEPTED", "REJECTED", "CANCELLED"];
const SEARCH_KEY = "ara";
const CANDIDATE_SEARCH = "bekleyen-ara";

export function useDocumentFilter(multiCompany: boolean): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: {
      field: "status",
      urlKey: "durum",
      apiParam: "status",
      label: t("integrations.filter.status"),
    },
    cards: [
      { field: "kind", urlKey: "tur", apiParam: "kind", label: t("integrations.field.kind") },
      {
        field: "provider",
        urlKey: "saglayici",
        apiParam: "provider",
        label: t("integrations.field.provider"),
      },
      ...(multiCompany
        ? [
            {
              field: "company",
              urlKey: "sirket",
              apiParam: "companyId",
              label: t("integrations.field.company"),
            },
          ]
        : []),
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

/**
 * e-Belge (P4b-F6): bekleyen belgeler aramayla, gönderilen belgeler dinamik süzgeçle (durum, tür,
 * sağlayıcı, çoklu şirkette şirket); belge iptali onay ister.
 */
export function EDocumentsPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const [search] = useSearchParams();
  // K-5 (12.1a §9.1): firma bilgisi diyaloğu bugünkü gibi SHIPMENT_INVOICE ile açılır; cephe ucu
  // varsayılan şirketi CompanyService üzerinden günceller.
  const canSend = useCan("SHIPMENT_INVOICE");
  const canOpenZto = useCan("FINANCE_VIEW");
  const multiCompany = useMultiCompany();
  const companies = useAuthStore((state) => state.me?.companies);
  const companyName = (id: string | undefined) =>
    companies?.find((company) => company.id === id)?.shortName ?? "—";
  const [editing, setEditing] = useState(false);
  const [sending, setSending] = useState<EDocumentCandidate | null>(null);
  const settings = useQuery({
    queryKey: ["integration", "settings"],
    queryFn: () => apiGet<EDocumentSettings>("/integration/e-document-settings"),
  });
  const documents = useQuery({
    queryKey: ["integration", "edocuments"],
    queryFn: () => apiGet<EDocument[]>("/integration/e-documents"),
  });
  const candidates = useQuery({
    queryKey: ["integration", "candidates"],
    queryFn: () => apiGet<EDocumentCandidate[]>("/integration/e-documents/candidates"),
  });
  const refresh = () => {
    setEditing(false);
    setSending(null);
    void client.invalidateQueries({ queryKey: ["integration"] });
  };
  const act = useMutation({
    mutationFn: ({ id, action }: { id: string; action: "refresh" | "cancel" }) =>
      apiRequest("POST", `/integration/e-documents/${id}/${action}`),
    onSuccess: refresh,
  });
  const confirm = useConfirm({
    title: t("integrations.confirm.title"),
    confirm: t("integrations.confirm.cancelDocument"),
    cancel: t("integrations.confirm.cancel"),
  });
  const askCancel = async (row: EDocument) => {
    if (
      await confirm.ask(
        t("integrations.confirm.cancelDocumentText", {
          number: row.sourceNo,
          kind: t(`integrations.kind.${row.kind}`),
        }),
      )
    ) {
      act.mutate({ id: row.id, action: "cancel" });
    }
  };
  const candidateRows = (candidates.data ?? []).filter((r) =>
    matchesSearch(r.label, search.get(CANDIDATE_SEARCH)),
  );
  const candidatesEmpty = useListEmpty(null, [CANDIDATE_SEARCH]);
  const config = useDocumentFilter(multiCompany);
  const filter = useClientFacets(documents.data, documents.data?.length, config, {
    fields: {
      status: {
        value: (r) => r.status,
        label: (v) => t(`integrations.status.${v}`),
        options: DOCUMENT_STATUSES,
      },
      kind: { value: (r) => r.kind, label: (v) => t(`integrations.kind.${v}`) },
      provider: { value: (r) => r.provider },
      company: { value: (r) => r.companyId, label: (v) => companyName(v) },
    },
    text: { urlKey: SEARCH_KEY, of: (r) => `${r.sourceNo} ${r.ettn}` },
  });
  const paging = useClientPaging(filter.rows, filter.filterKey);
  const documentsEmpty = useListEmpty(config);

  return (
    <Stack spacing={3}>
      {confirm.dialog}
      {settings.data?.testProvider && (
        <Alert severity="warning">{t("integrations.notice.testProvider")}</Alert>
      )}
      {settings.data?.provider === "NONE" && (
        <Alert severity="info">{t("integrations.notice.noProvider")}</Alert>
      )}
      <div>
        {multiCompany && (
          <Alert
            severity="info"
            sx={{ mb: 2 }}
            action={
              canOpenZto ? (
                <Link component={RouterLink} to="/zto-finans/tanimlar/sirketler">
                  {t("integrations.goToCompanies")}
                </Link>
              ) : undefined
            }
          >
            {t("integrations.notice.defaultCompanyOnly")}
          </Alert>
        )}
        <SectionHeader title={t("integrations.sections.company")}>
          {canSend && (
            <Button variant="outlined" onClick={() => setEditing(true)}>
              {t("common.edit")}
            </Button>
          )}
        </SectionHeader>
        <Typography variant="body2">
          {settings.data?.taxNumber
            ? `${t("integrations.field.taxNumber")}: ${settings.data.taxNumber}${settings.data.taxOffice ? ` · ${settings.data.taxOffice}` : ""}`
            : t("integrations.notice.noTaxNumber")}
        </Typography>
      </div>
      <div>
        <SectionHeader title={t("integrations.sections.waiting")}>
          <UrlSearchField
            id="bekleyen-ara"
            urlKey={CANDIDATE_SEARCH}
            label={t("integrations.filter.searchCandidates")}
          />
        </SectionHeader>
        <QueryState isPending={candidates.isPending} error={candidates.error} />
        {candidates.data && (
          <DataTable
            rows={candidateRows}
            rowKey={(row) => row.id}
            empty={candidatesEmpty({
              title: t("integrations.empty.candidates"),
              description: t("integrations.empty.candidatesHint"),
            })}
            columns={[
              { header: t("finance.field.number"), render: (r) => r.label },
              {
                header: t("integrations.field.source"),
                render: (r) => t(`integrations.source.${r.sourceType}`),
              },
              {
                header: t("common.actions"),
                align: "right",
                render: (r) =>
                  canSend && (
                    <Button size="small" onClick={() => setSending(r)}>
                      {t("integrations.action.send")}
                    </Button>
                  ),
              },
            ]}
          />
        )}
      </div>
      <div>
        <SectionHeader title={t("integrations.sections.sent")}>
          <UrlSearchField
            id="belge-ara"
            urlKey={SEARCH_KEY}
            label={t("integrations.filter.searchDocuments")}
          />
        </SectionHeader>
        {act.isError && <ErrorState error={act.error} />}
        <FacetFilterBar id="belge-suzgec" config={config} client={filter.state} />
        <QueryState isPending={documents.isPending} error={documents.error} />
        {documents.data && (
          <DataTable
            rows={paging.pageRows}
            rowKey={(row) => row.id}
            pagination={paging.pagination}
            empty={documentsEmpty({
              title: t("integrations.empty.documents"),
              description: t("integrations.empty.documentsHint"),
            })}
            columns={[
              ...(multiCompany
                ? [
                    {
                      header: t("integrations.field.company"),
                      render: (r: EDocument) => companyName(r.companyId),
                    },
                  ]
                : []),
              { header: t("finance.field.number"), render: (r) => r.sourceNo },
              {
                header: t("integrations.field.kind"),
                render: (r) => t(`integrations.kind.${r.kind}`),
              },
              { header: "ETTN", render: (r) => r.ettn },
              { header: t("integrations.field.provider"), render: (r) => r.provider },
              {
                header: t("finance.field.status"),
                render: (r) => (
                  <Chip
                    size="small"
                    color={STATUS_COLORS[r.status]}
                    label={t(`integrations.status.${r.status}`)}
                  />
                ),
              },
              { header: t("integrations.field.message"), render: (r) => r.message },
              {
                header: t("common.actions"),
                align: "right",
                render: (r) =>
                  canSend && (
                    <>
                      {r.status === "SENT" && (
                        <Button
                          size="small"
                          onClick={() => act.mutate({ id: r.id, action: "refresh" })}
                        >
                          {t("integrations.action.refresh")}
                        </Button>
                      )}
                      {(r.status === "SENT" || r.status === "ACCEPTED") && (
                        <Button size="small" color="error" onClick={() => void askCancel(r)}>
                          {t("integrations.action.cancel")}
                        </Button>
                      )}
                    </>
                  ),
              },
            ]}
          />
        )}
      </div>
      {editing && (
        <FormDialog
          title={t("integrations.sections.company")}
          fields={[
            {
              name: "taxNumber",
              label: t("integrations.field.taxNumber"),
              required: true,
              defaultValue: settings.data?.taxNumber ?? "",
            },
            {
              name: "taxOffice",
              label: t("integrations.field.taxOffice"),
              defaultValue: settings.data?.taxOffice ?? "",
            },
            {
              name: "address",
              label: t("warehouse.field.address"),
              defaultValue: settings.data?.address ?? "",
            },
          ]}
          onClose={() => setEditing(false)}
          onSubmit={(values) =>
            apiRequest("PUT", "/integration/e-document-settings", {
              taxNumber: values.taxNumber,
              taxOffice: orNull(values.taxOffice),
              address: orNull(values.address),
            })
          }
          onSaved={refresh}
        />
      )}
      {sending && (
        <FormDialog
          title={`${t("integrations.action.send")} · ${sending.label}`}
          fields={[
            {
              name: "kind",
              label: t("integrations.field.kind"),
              type: "select",
              required: true,
              defaultValue: kindsFor(sending.sourceType)[0],
              helperText: t("integrations.notice.chooseKind"),
              options: kindsFor(sending.sourceType).map((value) => ({
                value,
                label: t(`integrations.kind.${value}`),
              })),
            },
          ]}
          onClose={() => setSending(null)}
          onSubmit={(values) =>
            apiRequest("POST", "/integration/e-documents", {
              kind: values.kind,
              sourceType: sending.sourceType,
              sourceId: sending.id,
            })
          }
          onSaved={refresh}
        />
      )}
    </Stack>
  );
}
