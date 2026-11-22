import {
  Alert,
  Box,
  Button,
  Checkbox,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  ToggleButton,
  ToggleButtonGroup,
  Typography,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type { TFunction } from "i18next";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest, ApiError } from "../../api/client";
import { useActiveCompanyId } from "../../auth/companyStore";
import { ErrorState } from "../../components/ErrorState";
import type { ClientFacetAccessors } from "../../components/filters/clientFacets";
import { FacetFilterBar, type FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { useHybridList } from "../../components/filters/hybridList";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import { formatDateTime } from "../operations/common";
import {
  DataTable,
  FormDialog,
  formatAmount,
  formatDate,
  formatMoney,
  QueryState,
  SectionHeader,
  shiftDays,
  today,
  useAccounts,
  useBranchOptions,
  useCan,
  useCurrencies,
  useFunds,
} from "./common";
import { useListEmpty } from "./listEmpty";
import { fundsOfCompany } from "./branchOptions";
import { withCompany } from "./companyQuery";
import { HeatmapCell, Page, Plan, PlanEvent } from "./types";

const STATUSES = ["DRAFT", "PENDING", "APPROVED", "REJECTED", "PAID", "CANCELLED"];

const SEARCH_KEY = "ara";

/**
 * Ödeme planı süzgeci (P4b-F5): durum çipi; cari ve iş yeri kartları; vade aralığı; açıklama/cari
 * araması. Uç yalnız `statuses` (çoklu) ve tekil `accountId` alır; ≤ 200 kayıtta tümü istemcide.
 */
export function planFilterConfig(t: TFunction): FacetFilterConfig {
  return {
    chips: {
      field: "status",
      urlKey: "durum",
      apiParam: "statuses",
      label: t("finance.field.status"),
    },
    cards: [
      {
        field: "account",
        urlKey: "cari",
        apiParam: "accountId",
        label: t("finance.field.account"),
      },
      { field: "branch", urlKey: "isyeri", apiParam: "branchId", label: t("finance.field.branch") },
    ],
    dateRange: {
      label: t("finance.listing.planDue"),
      fromKey: "vadeBaslangic",
      toKey: "vadeBitis",
      fromParam: "dueFrom",
      toParam: "dueTo",
      fromLabel: t("common.filters.from"),
      toLabel: t("common.filters.to"),
    },
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

/** Uçta karşılığı olan süzgeçler: `statuses` ve tek seçili `accountId`. */
export function planApiParams(params: URLSearchParams) {
  const next = new URLSearchParams();
  params.getAll("statuses").forEach((value) => next.append("statuses", value));
  const accountIds = params.getAll("accountId");
  if (accountIds.length === 1) next.set("accountId", accountIds[0]);
  return next;
}

const LEVEL_COLORS: Record<string, string> = {
  LOW: "success.light",
  MEDIUM: "info.light",
  HIGH: "warning.light",
  VERY_HIGH: "error.light",
  NONE: "action.hover",
};

export function PlansPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canPost = useCan("FINANCE_PAYMENT_CREATE");
  const canApprove = useCan("FINANCE_APPROVE");
  const accounts = useAccounts();
  const { branches, optionsFor, companyId } = useBranchOptions();
  const funds = useFunds();
  const currencies = useCurrencies();
  const [adding, setAdding] = useState(false);
  const [postponing, setPostponing] = useState<Plan | null>(null);
  const [paying, setPaying] = useState<Plan | null>(null);
  const [rejecting, setRejecting] = useState<Plan | null>(null);
  const [viewing, setViewing] = useState<Plan | null>(null);
  const [selected, setSelected] = useState<string[]>([]);

  const accountName = (id: string) => accounts.data?.find((a) => a.id === id)?.name ?? "—";
  const branchName = (id: string) => branches.data?.find((b) => b.id === id)?.name ?? "—";
  const config = planFilterConfig(t);
  const accessors: ClientFacetAccessors<Plan> = {
    fields: {
      status: {
        value: (r) => r.status,
        label: (v) => t(`finance.planStatus.${v}`),
        options: STATUSES,
      },
      account: { value: (r) => r.accountId, label: accountName },
      branch: { value: (r) => r.branchId, label: branchName },
    },
    date: (r) => r.dueDate,
    text: {
      urlKey: SEARCH_KEY,
      of: (r) => `${r.description ?? ""} ${accountName(r.accountId)}`,
    },
  };
  const list = useHybridList({
    queryKey: ["finance", "plans", companyId],
    fetchPage: (query) =>
      apiGet<Page<Plan>>(withCompany(`/finance/payment-plans?${query}`, companyId)),
    sort: "dueDate",
    config,
    accessors,
    toApiParams: planApiParams,
  });
  const refresh = () => client.invalidateQueries({ queryKey: ["finance"] });
  const action = useMutation({
    mutationFn: ({ id, name }: { id: string; name: string }) =>
      apiRequest(
        "POST",
        `/finance/payment-plans/${id}/${name}`,
        name === "submit" ? undefined : {},
      ),
    onSuccess: refresh,
  });
  /** Planlar tek tek onaylanır; biri onaylanamazsa (ör. kendi planı) diğerleri etkilenmez. */
  const bulkApprove = useMutation({
    mutationFn: async (plans: Plan[]) => {
      const failed: string[] = [];
      for (const plan of plans) {
        try {
          await apiRequest("POST", `/finance/payment-plans/${plan.id}/approve`, {});
        } catch (error) {
          const reason = error instanceof ApiError ? error.message : String(error);
          failed.push(`${plan.description ?? formatMoney(plan.money)}: ${reason}`);
        }
      }
      return { approved: plans.length - failed.length, failed };
    },
    onSuccess: () => {
      setSelected([]);
      void refresh();
    },
  });
  const pendingRows = list.rows.filter((plan) => plan.status === "PENDING");
  const chosen = pendingRows.filter((plan) => selected.includes(plan.id));
  const toggle = (id: string) =>
    setSelected((current) =>
      current.includes(id) ? current.filter((value) => value !== id) : [...current, id],
    );
  const empty = useListEmpty(config, {
    title: t("finance.listing.plansEmpty"),
    description: t("finance.listing.plansEmptyHint"),
    action: canPost ? (
      <Button variant="contained" onClick={() => setAdding(true)}>
        {t("finance.action.newPlan")}
      </Button>
    ) : undefined,
  });

  const actionButton = (plan: Plan, name: string, label: string, color?: "error") => (
    <Button
      key={name}
      size="small"
      color={color}
      disabled={action.isPending}
      onClick={() => action.mutate({ id: plan.id, name })}
    >
      {t(label)}
    </Button>
  );

  return (
    <>
      <Heatmap />
      <SectionHeader title={t("finance.plans.list")}>
        <UrlSearchField
          id="plan-ara"
          urlKey={SEARCH_KEY}
          label={t("finance.listing.searchPlans")}
        />
        {canApprove && chosen.length > 0 && (
          <Button
            variant="contained"
            color="success"
            disabled={bulkApprove.isPending}
            onClick={() => bulkApprove.mutate(chosen)}
          >
            {t("finance.plans.approveSelected", { count: chosen.length })}
          </Button>
        )}
        {canPost && (
          <Button variant="contained" onClick={() => setAdding(true)}>
            {t("finance.action.newPlan")}
          </Button>
        )}
      </SectionHeader>
      {bulkApprove.data && (
        <Alert
          severity={bulkApprove.data.failed.length > 0 ? "warning" : "success"}
          onClose={() => bulkApprove.reset()}
          sx={{ mb: 2 }}
        >
          {t("finance.plans.approvedCount", { count: bulkApprove.data.approved })}
          {bulkApprove.data.failed.map((line) => (
            <div key={line}>{line}</div>
          ))}
        </Alert>
      )}
      {action.isError && <ErrorState error={action.error} />}
      <FacetFilterBar id="plan-suzgec" config={config} client={list.state} />
      <QueryState isPending={list.isPending} error={list.error} />
      {list.ready && (
        <DataTable
          rows={list.rows}
          rowKey={(row) => row.id}
          columns={[
            ...(canApprove && pendingRows.length > 0
              ? [
                  {
                    header: t("finance.plans.select"),
                    render: (r: Plan) =>
                      r.status === "PENDING" && (
                        <Checkbox
                          size="small"
                          checked={selected.includes(r.id)}
                          onChange={() => toggle(r.id)}
                          slotProps={{
                            input: {
                              "aria-label": `${t("finance.plans.select")}: ${r.description ?? formatMoney(r.money)}`,
                            },
                          }}
                        />
                      ),
                  },
                ]
              : []),
            { header: t("finance.field.dueDate"), render: (r) => formatDate(r.dueDate) },
            { header: t("finance.field.account"), render: (r) => accountName(r.accountId) },
            { header: t("finance.field.description"), render: (r) => r.description },
            {
              header: t("finance.field.status"),
              render: (r) => (
                <>
                  {t(`finance.planStatus.${r.status}`)}
                  {r.status === "REJECTED" && r.rejectNote && (
                    <Typography variant="caption" color="error" sx={{ display: "block" }}>
                      {t("finance.plans.lastReject", { note: r.rejectNote })}
                    </Typography>
                  )}
                </>
              ),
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
                <Box sx={{ whiteSpace: "nowrap" }}>
                  {canPost &&
                    (r.status === "DRAFT" || r.status === "REJECTED") &&
                    actionButton(r, "submit", "finance.action.submit")}
                  {canApprove &&
                    r.status === "PENDING" &&
                    actionButton(r, "approve", "finance.action.approve")}
                  {canApprove && r.status === "PENDING" && (
                    <Button size="small" color="error" onClick={() => setRejecting(r)}>
                      {t("finance.action.reject")}
                    </Button>
                  )}
                  {canPost && r.status === "APPROVED" && (
                    <Button size="small" variant="contained" onClick={() => setPaying(r)}>
                      {t("finance.action.pay")}
                    </Button>
                  )}
                  {canPost && ["DRAFT", "PENDING", "APPROVED"].includes(r.status) && (
                    <Button size="small" onClick={() => setPostponing(r)}>
                      {t("finance.action.postpone")}
                    </Button>
                  )}
                  {canPost &&
                    !["PAID", "CANCELLED"].includes(r.status) &&
                    actionButton(r, "cancel", "finance.action.cancel", "error")}
                  <Button size="small" onClick={() => setViewing(r)}>
                    {t("finance.action.history")}
                  </Button>
                </Box>
              ),
            },
          ]}
          pagination={list.pagination}
          empty={empty}
        />
      )}
      {adding && (
        <FormDialog
          title={t("finance.action.newPlan")}
          fields={[
            {
              name: "accountId",
              label: t("finance.field.account"),
              type: "select",
              required: true,
              options: (accounts.data ?? []).map((a) => ({
                value: a.id,
                label: `${a.code} · ${a.name}`,
              })),
            },
            {
              name: "branchId",
              label: t("finance.field.branch"),
              type: "select",
              required: true,
              options: optionsFor(),
            },
            { name: "amount", label: t("finance.field.amount"), type: "amount", required: true },
            {
              name: "currency",
              label: t("finance.field.currency"),
              type: "select",
              required: true,
              defaultValue: "TRY",
              options: (currencies.data ?? []).map((c) => ({ value: c.code, label: c.code })),
            },
            {
              name: "dueDate",
              label: t("finance.field.dueDate"),
              type: "date",
              required: true,
              defaultValue: today(),
            },
            { name: "description", label: t("finance.field.description") },
          ]}
          onClose={() => setAdding(false)}
          onSubmit={(values) =>
            apiRequest("POST", "/finance/payment-plans", {
              accountId: values.accountId,
              branchId: values.branchId,
              money: { amount: values.amount, currency: values.currency },
              dueDate: values.dueDate,
              description: values.description || null,
            })
          }
          onSaved={() => {
            setAdding(false);
            void refresh();
          }}
        />
      )}
      {postponing && (
        <FormDialog
          title={t("finance.action.postpone")}
          fields={[
            {
              name: "dueDate",
              label: t("finance.field.dueDate"),
              type: "date",
              required: true,
              defaultValue: shiftDays(postponing.dueDate, 7),
            },
            { name: "note", label: t("finance.field.note") },
          ]}
          onClose={() => setPostponing(null)}
          onSubmit={(values) =>
            apiRequest("POST", `/finance/payment-plans/${postponing.id}/postpone`, {
              dueDate: values.dueDate,
              note: values.note || null,
            })
          }
          onSaved={() => {
            setPostponing(null);
            void refresh();
          }}
        />
      )}
      {rejecting && (
        <FormDialog
          title={`${t("finance.action.reject")} · ${formatMoney(rejecting.money)}`}
          fields={[
            {
              name: "note",
              label: t("finance.plans.rejectReason"),
              required: true,
              helperText: t("finance.plans.rejectHint"),
            },
          ]}
          submitLabel={t("finance.action.reject")}
          onClose={() => setRejecting(null)}
          onSubmit={(values) =>
            apiRequest("POST", `/finance/payment-plans/${rejecting.id}/reject`, {
              note: values.note,
            })
          }
          onSaved={() => {
            setRejecting(null);
            void refresh();
          }}
        />
      )}
      {viewing && <PlanHistory plan={viewing} onClose={() => setViewing(null)} />}
      {paying && (
        <FormDialog
          title={`${t("finance.action.pay")} · ${formatMoney(paying.money)}`}
          fields={[
            {
              name: "fundAccountId",
              label: t("finance.field.fund"),
              type: "select",
              required: true,
              // Plan yalnız kendi şirketinin fonundan ödenir (12.1a §4.13).
              options: fundsOfCompany(funds.data, paying.companyId)
                .filter((fund) => fund.currency === paying.money.currency)
                .map((fund) => ({
                  value: fund.id,
                  label: `${fund.name} · ${formatAmount(fund.balance)} ${fund.currency}`,
                })),
            },
            {
              name: "date",
              label: t("finance.field.date"),
              type: "date",
              required: true,
              defaultValue: today(),
            },
            {
              name: "exchangeRate",
              label: t("finance.field.rate"),
              type: "amount",
              helperText: t("finance.field.rateHint"),
            },
          ]}
          submitLabel={t("finance.action.pay")}
          onClose={() => setPaying(null)}
          onSubmit={(values) => {
            const fund = funds.data?.find((item) => item.id === values.fundAccountId);
            return apiRequest("POST", `/finance/payment-plans/${paying.id}/pay`, {
              method: fund?.kind,
              fundAccountId: values.fundAccountId,
              date: values.date,
              exchangeRate: values.exchangeRate || null,
            });
          }}
          onSaved={() => {
            setPaying(null);
            void refresh();
          }}
        />
      )}
    </>
  );
}

function PlanHistory({ plan, onClose }: { plan: Plan; onClose: () => void }) {
  const { t } = useTranslation();
  const events = useQuery({
    queryKey: ["finance", "plans", "events", plan.id],
    queryFn: () => apiGet<PlanEvent[]>(`/finance/payment-plans/${plan.id}/events`),
  });

  return (
    <Dialog open fullWidth maxWidth="sm" onClose={onClose}>
      <DialogTitle>
        {t("finance.plans.history")} · {plan.description ?? formatMoney(plan.money)}
      </DialogTitle>
      <DialogContent>
        <QueryState isPending={events.isPending} error={events.error} />
        {events.data && (
          <DataTable
            rows={events.data}
            rowKey={(row) => row.id}
            columns={[
              { header: t("finance.field.date"), render: (r) => formatDateTime(r.createdAt) },
              {
                header: t("finance.field.status"),
                render: (r) => t(`finance.planEvent.${r.eventType}`, r.eventType),
              },
              { header: t("finance.field.user"), render: (r) => r.createdBy },
              { header: t("finance.field.note"), render: (r) => r.note ?? "" },
            ]}
          />
        )}
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>{t("finance.action.close")}</Button>
      </DialogActions>
    </Dialog>
  );
}

function Heatmap() {
  const { t } = useTranslation();
  const [period, setPeriod] = useState<"DAY" | "MONTH">("DAY");
  const from = today();
  const to = shiftDays(from, period === "DAY" ? 30 : 365);
  const companyId = useActiveCompanyId();

  const cells = useQuery({
    queryKey: ["finance", "heatmap", period, from, to, companyId],
    queryFn: () =>
      apiGet<HeatmapCell[]>(
        withCompany(
          `/finance/payment-plans/heatmap?from=${from}&to=${to}&period=${period}`,
          companyId,
        ),
      ),
  });

  return (
    <Box sx={{ mb: 4 }}>
      <SectionHeader title={t("finance.plans.heatmap")}>
        <ToggleButtonGroup
          exclusive
          size="small"
          value={period}
          onChange={(_, value: "DAY" | "MONTH" | null) => value && setPeriod(value)}
        >
          <ToggleButton value="DAY">{t("finance.period.DAY")}</ToggleButton>
          <ToggleButton value="MONTH">{t("finance.period.MONTH")}</ToggleButton>
        </ToggleButtonGroup>
      </SectionHeader>
      <QueryState isPending={cells.isPending} error={cells.error} />
      {cells.data?.length === 0 && <Typography>{t("finance.empty")}</Typography>}
      <Box
        sx={{
          display: "grid",
          gap: 1,
          gridTemplateColumns: "repeat(auto-fill, minmax(150px, 1fr))",
        }}
      >
        {cells.data?.map((cell) => {
          const level = cell.level ?? "NONE";
          return (
            <Box
              key={`${cell.period}-${cell.currency}`}
              sx={{ p: 1, borderRadius: 1, bgcolor: LEVEL_COLORS[level], color: "text.primary" }}
            >
              <Typography variant="caption" sx={{ display: "block" }}>
                {period === "DAY" ? formatDate(cell.period) : cell.period}
              </Typography>
              <Typography variant="body2" sx={{ fontWeight: 600 }}>
                {formatAmount(cell.total)} {cell.currency}
              </Typography>
              <Typography variant="caption">
                {t(`finance.density.${level}`)} · {cell.count}
              </Typography>
            </Box>
          );
        })}
      </Box>
    </Box>
  );
}
