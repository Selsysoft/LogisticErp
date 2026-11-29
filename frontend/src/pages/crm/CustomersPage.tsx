import { Box, Button, Chip, Link, Stack, Typography } from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useEffect, useState } from "react";
import type { TFunction } from "i18next";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useParams, useSearchParams } from "react-router-dom";
import { apiGet, apiRequest } from "../../api/client";
import {
  completenessStatusDef,
  completenessStatusField,
  missingTypeDef,
  missingTypeField,
} from "../../components/completeness/completenessFacets";
import { MissingStatusIcon } from "../../components/completeness/MissingStatusIcon";
import { ErrorState } from "../../components/ErrorState";
import { ClientFacetAccessors } from "../../components/filters/clientFacets";
import { FacetFilterBar, FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { useHybridList } from "../../components/filters/hybridList";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import {
  DataTable,
  FormDialog,
  formatAmount,
  formatDate,
  QueryState,
  SectionHeader,
  useCan,
} from "../finance/common";
import { Page } from "../finance/types";
import { orNull } from "./common";
import { FilesSection } from "./FilesSection";
import { Activity, Contact, Customer } from "./types";

const TYPES = ["LEAD", "CUSTOMER", "CARRIER", "SUPPLIER"];
const ACTIVITY_TYPES = ["NOTE", "CALL", "MEETING", "TASK"];

function splitTags(value: string | undefined) {
  return (value ?? "")
    .split(",")
    .map((tag) => tag.trim())
    .filter(Boolean);
}

const SEARCH_KEY = "ara";

/** P9-B4: işaretli yüzde → "%5 iskonto" / "%10 zam" / "Yok". */
function adjustmentLabel(percent: number | null, t: TFunction) {
  if (percent == null || Number(percent) === 0) {
    return t("crm.priceAdjustment.none");
  }
  const value = formatAmount(Math.abs(Number(percent)));
  return Number(percent) < 0
    ? t("crm.priceAdjustment.discount", { value })
    : t("crm.priceAdjustment.surcharge", { value });
}

/**
 * CRM cari listesi süzgeci: tür, segment, etiket; arama her zaman sunucuda. ≤ 200 kayıtta süzgeç
 * istemcide (P4-UI1a); fazlasında süzgeç de `/crm/customers` ucuna gider.
 */
function useCustomerFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: { field: "type", urlKey: "tur", apiParam: "type", label: t("finance.field.type") },
    cards: [
      { field: "segment", urlKey: "segment", apiParam: "segment", label: t("crm.field.segment") },
      { field: "tag", urlKey: "etiket", apiParam: "tag", label: t("crm.field.tags") },
      completenessStatusDef(t),
      missingTypeDef(t),
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

export function CustomersPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("CRM_EDIT");
  const [adding, setAdding] = useState(false);
  const [params, setParams] = useSearchParams();
  // P4b-F1: `?yeni=1` (ana sayfa hızlı işlemi) ekleme diyaloğunu açar; parametre adresten silinir.
  const wantsNew = params.get("yeni") === "1" && canEdit;
  useEffect(() => {
    if (wantsNew) {
      setAdding(true);
      setParams(
        (previous) => {
          const next = new URLSearchParams(previous);
          next.delete("yeni");
          return next;
        },
        { replace: true },
      );
    }
  }, [wantsNew, setParams]);
  // Serbest arama her zaman sunucuda (ad, kod); diğer süzgeçler `useHybridList` kipinde.
  const search = params.get(SEARCH_KEY) ?? "";

  const config = useCustomerFilter();
  const accessors: ClientFacetAccessors<Customer> = {
    fields: {
      type: { value: (r) => r.type, label: (v) => t(`finance.accountType.${v}`), options: TYPES },
      segment: { value: (r) => r.segment },
      tag: { value: (r) => r.tags },
      completeness: completenessStatusField<Customer>((r) => r.missing, t),
      missingCode: missingTypeField<Customer>((r) => r.missing, t),
    },
  };
  const list = useHybridList({
    queryKey: ["crm", "customers", "all"],
    fetchPage: (query) => apiGet<Page<Customer>>(`/crm/customers?${query}`),
    sort: "name",
    baseParams: new URLSearchParams({ search }),
    config,
    accessors,
  });

  return (
    <>
      <SectionHeader title={t("crm.tabs.customers")}>
        <UrlSearchField
          id="musteri-ara"
          urlKey={SEARCH_KEY}
          label={t("crm.lists.customers.search")}
          helperText={t("crm.lists.customers.searchHint")}
        />
        {canEdit && (
          <Button variant="contained" onClick={() => setAdding(true)}>
            {t("crm.action.newCustomer")}
          </Button>
        )}
      </SectionHeader>
      <FacetFilterBar id="musteri-suzgec" config={config} client={list.state} />
      <QueryState isPending={list.isPending} error={list.error} />
      {list.ready && (
        <DataTable
          rows={list.rows}
          rowKey={(row) => row.id}
          columns={[
            { header: t("finance.field.code"), render: (r) => r.code },
            {
              header: t("finance.field.name"),
              render: (r) => (
                <Link component={RouterLink} to={`/crm/customers/${r.id}`}>
                  {r.name}
                </Link>
              ),
            },
            { header: t("finance.field.type"), render: (r) => t(`finance.accountType.${r.type}`) },
            { header: t("crm.field.segment"), render: (r) => r.segment },
            {
              id: "completeness",
              header: t("completeness.column"),
              render: (r) => <MissingStatusIcon missing={r.missing} />,
            },
            {
              header: t("crm.field.tags"),
              render: (r) => (
                <Box sx={{ display: "flex", flexWrap: "wrap", gap: 0.5 }}>
                  {r.tags.map((tag) => (
                    <Chip key={tag} size="small" label={tag} />
                  ))}
                </Box>
              ),
            },
          ]}
          pagination={list.pagination}
        />
      )}
      {adding && (
        <FormDialog
          title={t("crm.action.newCustomer")}
          fields={[
            { name: "code", label: t("finance.field.code"), required: true },
            { name: "name", label: t("finance.field.name"), required: true },
            {
              name: "type",
              label: t("finance.field.type"),
              type: "select",
              required: true,
              defaultValue: "LEAD",
              options: TYPES.map((value) => ({
                value,
                label: t(`finance.accountType.${value}`),
              })),
            },
            { name: "taxNumber", label: t("finance.field.taxNumber") },
            { name: "segment", label: t("crm.field.segment") },
            { name: "tags", label: t("crm.field.tags"), helperText: t("crm.field.tagsHint") },
          ]}
          onClose={() => setAdding(false)}
          onSubmit={(values) =>
            apiRequest("POST", "/crm/customers", {
              code: values.code,
              name: values.name,
              type: values.type,
              taxNumber: orNull(values.taxNumber),
              segment: orNull(values.segment),
              tags: splitTags(values.tags),
            })
          }
          onSaved={() => {
            setAdding(false);
            void client.invalidateQueries({ queryKey: ["crm", "customers"] });
          }}
        />
      )}
    </>
  );
}

export function CustomerDetailPage() {
  const { t } = useTranslation();
  const { id = "" } = useParams();
  const client = useQueryClient();
  const canEdit = useCan("CRM_EDIT");
  const financial = useCan("FINANCIAL_VIEW");
  const [dialog, setDialog] = useState<"contact" | "activity" | "price" | null>(null);
  const [editingContact, setEditingContact] = useState<Contact | null>(null);
  const refresh = () => client.invalidateQueries({ queryKey: ["crm"] });

  const customer = useQuery({
    queryKey: ["crm", "customers", "detail", id],
    queryFn: () => apiGet<Customer>(`/crm/customers/${id}`),
  });
  const contacts = useQuery({
    queryKey: ["crm", "contacts", id],
    queryFn: () => apiGet<Contact[]>(`/crm/customers/${id}/contacts`),
  });
  const activities = useQuery({
    queryKey: ["crm", "activities", id],
    queryFn: () =>
      apiGet<Page<Activity>>(`/crm/customers/${id}/activities?size=50&sort=createdAt,desc`),
  });
  const removeContact = useMutation({
    mutationFn: (contactId: string) => apiRequest("DELETE", `/crm/contacts/${contactId}`),
    onSuccess: refresh,
  });
  const complete = useMutation({
    mutationFn: (activityId: string) =>
      apiRequest("POST", `/crm/activities/${activityId}/complete`),
    onSuccess: refresh,
  });

  return (
    <Stack spacing={4}>
      <QueryState isPending={customer.isPending} error={customer.error} />
      {customer.data && (
        <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
          <Typography variant="h6" component="h2">
            {customer.data.code} · {customer.data.name} ·{" "}
            {t(`finance.accountType.${customer.data.type}`)}
          </Typography>
          <MissingStatusIcon missing={customer.data.missing} />
        </Stack>
      )}
      {customer.data && financial && (
        <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
          <Typography variant="body2" color="text.secondary">
            {t("crm.priceAdjustment.title")}:
          </Typography>
          <Typography variant="body2" data-testid="price-adjustment">
            {adjustmentLabel(customer.data.priceAdjustmentPercent ?? null, t)}
          </Typography>
          {canEdit && (
            <Button size="small" onClick={() => setDialog("price")}>
              {t("crm.priceAdjustment.edit")}
            </Button>
          )}
        </Stack>
      )}
      {dialog === "price" && customer.data && (
        <FormDialog
          title={t("crm.priceAdjustment.edit")}
          fields={[
            {
              name: "percent",
              label: t("crm.priceAdjustment.percent"),
              type: "signedAmount",
              helperText: t("crm.priceAdjustment.percentHint"),
              defaultValue:
                customer.data.priceAdjustmentPercent == null
                  ? ""
                  : String(customer.data.priceAdjustmentPercent),
            },
          ]}
          onClose={() => setDialog(null)}
          onSubmit={(values) =>
            apiRequest("PUT", `/crm/customers/${id}/price-adjustment`, {
              percent: values.percent ? Number(values.percent) : null,
            })
          }
          onSaved={() => {
            setDialog(null);
            void refresh();
          }}
        />
      )}
      <Box>
        <SectionHeader title={t("crm.sections.contacts")}>
          {canEdit && (
            <Button
              variant="outlined"
              onClick={() => {
                setEditingContact(null);
                setDialog("contact");
              }}
            >
              {t("crm.action.newContact")}
            </Button>
          )}
        </SectionHeader>
        {removeContact.isError && <ErrorState error={removeContact.error} />}
        {contacts.data && (
          <DataTable
            rows={contacts.data}
            rowKey={(row) => row.id}
            columns={[
              { header: t("crm.field.fullName"), render: (r) => r.fullName },
              { header: t("crm.field.title"), render: (r) => r.title },
              { header: t("crm.field.email"), render: (r) => r.email },
              { header: t("crm.field.phone"), render: (r) => r.phone },
              {
                header: t("crm.field.shipmentNotices"),
                render: (r) =>
                  [
                    r.notifyDepartures && t("crm.field.noticeDeparture"),
                    r.notifyDeliveries && t("crm.field.noticeDelivery"),
                  ]
                    .filter(Boolean)
                    .join(", "),
              },
              {
                header: t("common.actions"),
                align: "right",
                render: (r) =>
                  canEdit && (
                    <>
                      <Button
                        size="small"
                        onClick={() => {
                          setEditingContact(r);
                          setDialog("contact");
                        }}
                      >
                        {t("crm.action.editContact")}
                      </Button>
                      <Button size="small" color="error" onClick={() => removeContact.mutate(r.id)}>
                        {t("common.delete")}
                      </Button>
                    </>
                  ),
              },
            ]}
          />
        )}
      </Box>
      <Box>
        <SectionHeader title={t("crm.sections.activities")}>
          {canEdit && (
            <Button variant="outlined" onClick={() => setDialog("activity")}>
              {t("crm.action.newActivity")}
            </Button>
          )}
        </SectionHeader>
        {complete.isError && <ErrorState error={complete.error} />}
        {activities.data && (
          <DataTable
            rows={activities.data.content}
            rowKey={(row) => row.id}
            columns={[
              {
                header: t("crm.field.activityType"),
                render: (r) => t(`crm.activityType.${r.type}`),
              },
              { header: t("crm.field.subject"), render: (r) => r.subject },
              {
                header: t("finance.field.dueDate"),
                render: (r) => (r.dueDate ? formatDate(r.dueDate) : ""),
              },
              {
                header: t("common.actions"),
                align: "right",
                render: (r) =>
                  canEdit &&
                  !r.completedAt &&
                  r.type !== "STAGE_CHANGE" && (
                    <Button size="small" onClick={() => complete.mutate(r.id)}>
                      {t("crm.action.complete")}
                    </Button>
                  ),
              },
            ]}
          />
        )}
      </Box>
      {id && <FilesSection ownerType="ACCOUNT" ownerId={id} />}
      {dialog === "contact" && (
        <FormDialog
          title={editingContact ? t("crm.action.editContact") : t("crm.action.newContact")}
          fields={[
            {
              name: "fullName",
              label: t("crm.field.fullName"),
              required: true,
              defaultValue: editingContact?.fullName,
            },
            {
              name: "title",
              label: t("crm.field.title"),
              defaultValue: editingContact?.title ?? "",
            },
            {
              name: "email",
              label: t("crm.field.email"),
              defaultValue: editingContact?.email ?? "",
            },
            {
              name: "phone",
              label: t("crm.field.phone"),
              defaultValue: editingContact?.phone ?? "",
            },
            {
              name: "notifyDepartures",
              label: t("crm.field.notifyDepartures"),
              type: "checkbox",
              defaultValue: editingContact?.notifyDepartures ?? false,
            },
            {
              name: "notifyDeliveries",
              label: t("crm.field.notifyDeliveries"),
              type: "checkbox",
              defaultValue: editingContact?.notifyDeliveries ?? false,
            },
          ]}
          onClose={() => setDialog(null)}
          onSubmit={(values, flags) =>
            apiRequest(
              editingContact ? "PUT" : "POST",
              editingContact
                ? `/crm/contacts/${editingContact.id}`
                : `/crm/customers/${id}/contacts`,
              {
                fullName: values.fullName,
                title: orNull(values.title),
                email: orNull(values.email),
                phone: orNull(values.phone),
                notifyDepartures: flags.notifyDepartures,
                notifyDeliveries: flags.notifyDeliveries,
              },
            )
          }
          onSaved={() => {
            setDialog(null);
            void refresh();
          }}
        />
      )}
      {dialog === "activity" && (
        <FormDialog
          title={t("crm.action.newActivity")}
          fields={[
            {
              name: "type",
              label: t("crm.field.activityType"),
              type: "select",
              required: true,
              defaultValue: "CALL",
              options: ACTIVITY_TYPES.map((value) => ({
                value,
                label: t(`crm.activityType.${value}`),
              })),
            },
            { name: "subject", label: t("crm.field.subject"), required: true },
            { name: "dueDate", label: t("finance.field.dueDate"), type: "date" },
          ]}
          onClose={() => setDialog(null)}
          onSubmit={(values) =>
            apiRequest("POST", "/crm/activities", {
              accountId: id,
              type: values.type,
              subject: values.subject,
              dueDate: orNull(values.dueDate),
            })
          }
          onSaved={() => {
            setDialog(null);
            void refresh();
          }}
        />
      )}
    </Stack>
  );
}
