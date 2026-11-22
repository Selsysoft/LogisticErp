import { Button, Dialog, DialogActions, DialogContent, DialogTitle, Stack } from "@mui/material";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import type { TFunction } from "i18next";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { apiGet, apiRequest } from "../../api/client";
import { useActiveCompanyId } from "../../auth/companyStore";
import type { ClientFacetAccessors } from "../../components/filters/clientFacets";
import { FacetFilterBar, type FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { useHybridList } from "../../components/filters/hybridList";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import { fundsOfCompany } from "./branchOptions";
import { withCompany } from "./companyQuery";
import {
  DataTable,
  FormDialog,
  formatDate,
  formatMoney,
  QueryState,
  SectionHeader,
  today,
  useAccounts,
  useCan,
  useFunds,
} from "./common";
import { nextStatuses } from "./instrumentsPageLogic";
import { useListEmpty } from "./listEmpty";
import { InstrumentListItem, InstrumentMovement, Page } from "./types";

const STATUSES = [
  "PORTFOLIO",
  "AT_BANK",
  "COLLECTED",
  "ENDORSED",
  "COLLECTED_TO_CASH",
  "BOUNCED",
  "ISSUED",
  "PAID",
  "PROTESTED",
  "COLLATERAL",
  "RETURNED",
  "CANCELLED",
];
const SEARCH_KEY = "ara";

/** Çek/senetle yeni ödeme ya da tahsilat penceresinin adresi (`parseNewSettlement`). */
export function newInstrumentSettlementPath(type: "PAYMENT" | "COLLECTION") {
  return `/finance/settlements?new=${type}&method=CHECK`;
}

/**
 * Çek/Senet süzgeci (P4b-F5): durum çipi; yön, tür, cari, iş yeri kartları; vade aralığı; numara/
 * cari/banka araması. ≤ 200 kayıtta istemcide, fazlasında `GET /finance/instruments` süzgeçleriyle.
 */
export function instrumentFilterConfig(t: TFunction): FacetFilterConfig {
  return {
    chips: {
      field: "status",
      urlKey: "durum",
      apiParam: "status",
      label: t("finance.field.status"),
    },
    cards: [
      {
        field: "direction",
        urlKey: "yon",
        apiParam: "direction",
        label: t("finance.field.direction"),
      },
      { field: "kind", urlKey: "tur", apiParam: "kind", label: t("finance.field.kind") },
      {
        field: "account",
        urlKey: "cari",
        apiParam: "accountId",
        label: t("finance.field.account"),
      },
      {
        field: "branch",
        urlKey: "isyeri",
        apiParam: "branchIds",
        label: t("finance.field.branch"),
      },
    ],
    dateRange: {
      label: t("finance.field.dueDate"),
      fromKey: "vadeBaslangic",
      toKey: "vadeBitis",
      fromParam: "dueFrom",
      toParam: "dueTo",
      fromLabel: t("common.filters.from"),
      toLabel: t("common.filters.to"),
    },
    extra: [{ urlKey: SEARCH_KEY, apiParam: "q" }],
  };
}

/** Uç `kind`, `direction`, `accountId`'yi tekil alır; birden çok seçim sunucuya gitmez. */
export function instrumentApiParams(params: URLSearchParams) {
  const next = new URLSearchParams(params);
  for (const key of ["kind", "direction", "accountId"]) {
    if (next.getAll(key).length > 1) next.delete(key);
  }
  return next;
}

export function InstrumentsPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canPost = useCan("FINANCE_PAYMENT_CREATE");
  const accounts = useAccounts();
  const funds = useFunds();
  const companyId = useActiveCompanyId();
  const [moving, setMoving] = useState<InstrumentListItem | null>(null);
  const [viewing, setViewing] = useState<InstrumentListItem | null>(null);

  const config = instrumentFilterConfig(t);
  const accessors = (
    rows: readonly InstrumentListItem[] | undefined,
  ): ClientFacetAccessors<InstrumentListItem> => {
    const accountNameOf = (id: string) =>
      rows?.find((item) => item.accountId === id)?.accountName ??
      accounts.data?.find((a) => a.id === id)?.name ??
      id;
    const branchNameOf = (id: string) =>
      rows?.find((item) => item.branchId === id)?.branchName ?? id;
    return {
      fields: {
        status: {
          value: (r) => r.status,
          label: (v) => t(`finance.instrumentStatus.${v}`),
          options: STATUSES,
        },
        direction: {
          value: (r) => r.direction,
          label: (v) => t(`finance.instrumentDirection.${v}`),
        },
        kind: { value: (r) => r.kind, label: (v) => t(`finance.instrumentKind.${v}`) },
        account: { value: (r) => r.accountId, label: accountNameOf },
        branch: { value: (r) => r.branchId, label: branchNameOf },
      },
      date: (r) => r.dueDate,
      text: {
        urlKey: SEARCH_KEY,
        of: (r) => [r.number, r.accountName, r.bankName, r.drawerName].filter(Boolean).join(" "),
      },
    };
  };
  const list = useHybridList({
    queryKey: ["finance", "instruments", companyId],
    fetchPage: (query) =>
      apiGet<Page<InstrumentListItem>>(withCompany(`/finance/instruments?${query}`, companyId)),
    sort: "dueDate",
    config,
    accessors,
    toApiParams: instrumentApiParams,
  });
  // Çek/senet ödeme/tahsilat kaydında doğar; ekleme yolu bu iki düğmedir (P4b-F5).
  const createButtons = canPost ? (
    <Stack direction="row" useFlexGap sx={{ flexWrap: "wrap", gap: 1 }}>
      <Button
        variant="contained"
        component={RouterLink}
        to={newInstrumentSettlementPath("PAYMENT")}
      >
        {t("finance.listing.instrumentPayment")}
      </Button>
      <Button
        variant="outlined"
        component={RouterLink}
        to={newInstrumentSettlementPath("COLLECTION")}
      >
        {t("finance.listing.instrumentCollection")}
      </Button>
    </Stack>
  ) : undefined;
  const empty = useListEmpty(config, {
    title: t("finance.listing.instrumentsEmpty"),
    description: t("finance.listing.instrumentsEmptyHint"),
    action: createButtons,
  });
  const history = useQuery({
    queryKey: ["finance", "instrument-movements", viewing?.id],
    queryFn: () => apiGet<InstrumentMovement[]>(`/finance/instruments/${viewing?.id}/movements`),
    enabled: !!viewing,
  });
  const accountName = (row: InstrumentListItem) =>
    row.accountName ?? accounts.data?.find((a) => a.id === row.accountId)?.name ?? "—";

  return (
    <>
      <SectionHeader title={t("finance.tabs.instruments")}>
        <UrlSearchField
          id="cek-ara"
          urlKey={SEARCH_KEY}
          label={t("finance.listing.searchInstruments")}
        />
        {createButtons}
      </SectionHeader>
      <FacetFilterBar id="cek-suzgec" config={config} client={list.state} />
      <QueryState isPending={list.isPending} error={list.error} />
      {list.ready && (
        <DataTable
          rows={list.rows}
          rowKey={(row) => row.id}
          columns={[
            { header: t("finance.field.number"), render: (r) => r.number },
            {
              header: t("finance.field.kind"),
              render: (r) => t(`finance.instrumentKind.${r.kind}`),
            },
            {
              header: t("finance.field.direction"),
              render: (r) => t(`finance.instrumentDirection.${r.direction}`),
            },
            { header: t("finance.field.account"), render: (r) => accountName(r) },
            { header: t("finance.field.dueDate"), render: (r) => formatDate(r.dueDate) },
            {
              header: t("finance.field.status"),
              render: (r) => t(`finance.instrumentStatus.${r.status}`),
            },
            {
              header: t("finance.field.amount"),
              align: "right",
              render: (r) => formatMoney(r.money),
            },
            {
              header: t("common.actions"),
              align: "right",
              render: (r) => (
                <>
                  {canPost && nextStatuses(r).length > 0 && (
                    <Button size="small" onClick={() => setMoving(r)}>
                      {t("finance.action.move")}
                    </Button>
                  )}
                  <Button size="small" onClick={() => setViewing(r)}>
                    {t("finance.action.history")}
                  </Button>
                </>
              ),
            },
          ]}
          pagination={list.pagination}
          empty={empty}
        />
      )}
      {moving && (
        <FormDialog
          title={`${t("finance.action.move")} · ${moving.number}`}
          fields={[
            {
              name: "toStatus",
              label: t("finance.field.target"),
              type: "select",
              required: true,
              options: nextStatuses(moving).map((value) => ({
                value,
                label: t(`finance.instrumentStatus.${value}`),
              })),
            },
            {
              name: "fundAccountId",
              label: t("finance.field.fund"),
              type: "select",
              // Çek yalnız kendi şirketinin fonuna tahsil edilir (12.1a §4.13).
              options: fundsOfCompany(funds.data, moving.companyId)
                .filter((fund) => fund.currency === moving.money.currency)
                .map((fund) => ({
                  value: fund.id,
                  label: `${fund.name} · ${t(`finance.fundKind.${fund.kind}`)}`,
                })),
            },
            {
              name: "date",
              label: t("finance.field.date"),
              type: "date",
              required: true,
              defaultValue: today(),
            },
            { name: "note", label: t("finance.field.note") },
            {
              name: "exchangeRate",
              label: t("finance.field.rate"),
              type: "amount",
              helperText: t("finance.field.rateHint"),
            },
          ]}
          onClose={() => setMoving(null)}
          onSubmit={(values) =>
            apiRequest("POST", `/finance/instruments/${moving.id}/transition`, {
              toStatus: values.toStatus,
              fundAccountId: values.fundAccountId || null,
              date: values.date,
              note: values.note || null,
              exchangeRate: values.exchangeRate || null,
            })
          }
          onSaved={() => {
            setMoving(null);
            void client.invalidateQueries({ queryKey: ["finance"] });
          }}
        />
      )}
      <Dialog open={!!viewing} fullWidth maxWidth="sm" onClose={() => setViewing(null)}>
        <DialogTitle>
          {t("finance.action.history")} · {viewing?.number}
        </DialogTitle>
        <DialogContent>
          <QueryState isPending={history.isPending} error={history.error} />
          {history.data && (
            <DataTable
              rows={history.data}
              rowKey={(row) => row.id}
              columns={[
                { header: t("finance.field.date"), render: (r) => formatDate(r.movementDate) },
                {
                  header: t("finance.field.status"),
                  render: (r) => t(`finance.instrumentStatus.${r.toStatus}`),
                },
                { header: t("finance.field.note"), render: (r) => r.note },
                { header: t("audit.actor"), render: (r) => r.createdBy },
              ]}
            />
          )}
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setViewing(null)}>{t("finance.action.close")}</Button>
        </DialogActions>
      </Dialog>
    </>
  );
}
