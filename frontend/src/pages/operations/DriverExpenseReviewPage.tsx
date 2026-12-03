import {
  Alert,
  Button,
  Checkbox,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControlLabel,
  FormHelperText,
  Link,
  Stack,
  Typography,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useEffect, useId, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useSearchParams } from "react-router-dom";
import { ApiError, apiDownload, apiGet, apiRequest } from "../../api/client";
import { useActiveCompanyId } from "../../auth/companyStore";
import { CostSharesDialog } from "../../components/costs/CostSharesDialog";
import { useDriverOptions } from "../../components/costs/costsApi";
import type { ShareSourceType } from "../../components/costs/types";
import { ErrorState } from "../../components/ErrorState";
import { ClientFacetAccessors } from "../../components/filters/clientFacets";
import { FacetFilterBar, FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { useHybridList } from "../../components/filters/hybridList";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import { ExpenseStatus, ReviewExpense } from "../driver/types";
import {
  DataTable,
  FieldDef,
  FormDialog,
  formatDate,
  formatMoney,
  QueryState,
  SectionHeader,
  SubmitCancelled,
  today,
  useBranches,
  useCan,
  useConfirm,
  useCurrencies,
} from "../finance/common";
import { Page } from "../finance/types";
import { OFFICE_CHANNELS } from "../fleet/types";
import { useListEmpty } from "./listTools";
import type { ShipmentListResponse } from "./types";

const STATUSES: ExpenseStatus[] = ["PENDING", "APPROVED", "REJECTED"];
/** Ofisten girilebilen sürücü masrafı türleri (`CostKind`; taşeron hariç). */
const OFFICE_KINDS = ["FUEL", "ADBLUE", "TOLL", "PER_DIEM", "BORDER_FEE", "OTHER"] as const;
const SEARCH_KEY = "ara";
const STATUS_KEY = "durum";
const E = "costs.driverExpense";

/** P4b-B3 `ReviewExpenseResponse`: sefer isteğe bağlı; araç, iş yeri, kanal, fiş no eklendi. */
type ReviewRow = Omit<ReviewExpense, "shipmentId" | "kind"> & {
  shipmentId: string | null;
  kind: string;
  driverId?: string | null;
  vehicleId?: string | null;
  vehiclePlate?: string | null;
  branchId?: string | null;
  channel?: string | null;
  receiptNo?: string | null;
  tripCostId?: string | null;
};

function useReviewFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: {
      field: "status",
      urlKey: STATUS_KEY,
      apiParam: "status",
      label: t("finance.field.status"),
    },
    cards: [
      {
        field: "driver",
        urlKey: "surucu",
        apiParam: "driverId",
        label: t("driver.review.driver"),
        searchable: true,
      },
      { field: "kind", urlKey: "tur", apiParam: "kind", label: t("driver.expense.kind") },
      {
        field: "shipment",
        urlKey: "sefer",
        apiParam: "shipmentId",
        label: t("operations.field.number"),
        searchable: true,
      },
      { field: "branch", urlKey: "isyeri", apiParam: "branchId", label: t("finance.field.branch") },
    ],
    dateRange: {
      label: t("driver.expense.date"),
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

/** Satırdaki kimlik → ad eşlemesi (sürücü ve sefer kartlarının etiketi satırdan okunur). */
function labelsOf(
  rows: readonly ReviewRow[] | undefined,
  id: (row: ReviewRow) => string | null | undefined,
  name: (row: ReviewRow) => string | null | undefined,
) {
  const map = new Map<string, string>();
  for (const row of rows ?? []) {
    const key = id(row);
    if (key) map.set(key, name(row) ?? key);
  }
  return (value: string) => map.get(value) ?? value;
}

/** Onaylanmış masrafın pay kaynağı: sefere bağlıysa sefer gideri, değilse masrafın kendisi. */
function shareSourceOf(row: ReviewRow): { sourceType: ShareSourceType; sourceId: string } {
  return row.tripCostId
    ? { sourceType: "TRIP_COST", sourceId: row.tripCostId }
    : { sourceType: "DRIVER_EXPENSE", sourceId: row.id };
}

/**
 * Sürücü masrafları (P4b-F4): aramalı dinamik süzgeç (durum, sürücü, tür, sefer, iş yeri, tarih;
 * adres anahtarları `durum`, `surucu`, `tur`, `sefer`, `isyeri`, `baslangic`, `bitis`, `ara`). Açılışta
 * durum süzgeci yoksa "Onay bekliyor" seçilir. Onay penceresi sürücü carisine hemen yazıldığını
 * söyler; kapalı/iptal seferde "sefersiz onayla" sorulur; onaydan sonra pay penceresi açılabilir.
 * Telefonla bildirilen masraf "Ofisten ekle" ile kaydedilir (kanal TELEFON/OFİS).
 */
export function DriverExpenseReviewPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canReview = useCan("SHIPMENT_DISPATCH");
  const companyId = useActiveCompanyId();
  const branches = useBranches();
  const [search, setSearch] = useSearchParams();
  const [rejecting, setRejecting] = useState<ReviewRow | null>(null);
  const [approving, setApproving] = useState<ReviewRow | null>(null);
  const [sharing, setSharing] = useState<ReviewRow | null>(null);
  const [adding, setAdding] = useState(false);

  // Açılış varsayılanı: onay bekleyenler (süzgeç adreste görünür, "Temizle" ile kalkar).
  const initialized = useRef(false);
  useEffect(() => {
    if (initialized.current) return;
    initialized.current = true;
    if (!search.has(STATUS_KEY)) {
      setSearch(
        (previous) => {
          const next = new URLSearchParams(previous);
          next.set(STATUS_KEY, "PENDING");
          return next;
        },
        { replace: true },
      );
    }
  }, [search, setSearch]);

  const config = useReviewFilter();
  const listEmpty = useListEmpty(config);
  const accessors = (rows: readonly ReviewRow[] | undefined): ClientFacetAccessors<ReviewRow> => ({
    fields: {
      status: {
        value: (r) => r.status,
        label: (v) => t(`driver.expenseStatus.${v}`),
        options: STATUSES,
      },
      driver: {
        value: (r) => r.driverId,
        label: labelsOf(
          rows,
          (r) => r.driverId,
          (r) => r.driverName,
        ),
      },
      kind: {
        value: (r) => r.kind,
        label: (v) => t(`operations.costKind.${v}`, { defaultValue: v }),
      },
      shipment: {
        value: (r) => r.shipmentId,
        label: labelsOf(
          rows,
          (r) => r.shipmentId,
          (r) => r.shipmentNumber,
        ),
      },
      branch: {
        value: (r) => r.branchId,
        label: (v) => branches.data?.find((b) => b.id === v)?.name ?? "—",
      },
    },
    date: (r) => r.date,
    text: {
      urlKey: SEARCH_KEY,
      of: (r) =>
        [r.driverName, r.description, r.receiptNo, r.shipmentNumber, r.vehiclePlate]
          .filter(Boolean)
          .join(" "),
    },
  });
  // Tüm durumlar yüklenir; durum süzgeci istemcide (≤ 200) ya da uçta (`status` çoklu) uygulanır.
  const baseParams = new URLSearchParams(STATUSES.map((status) => ["status", status]));
  const list = useHybridList({
    queryKey: ["shipment", "driver-expenses", companyId],
    fetchPage: (query) => apiGet<Page<ReviewRow>>(`/shipment/driver-expenses?${query}`),
    sort: "createdAt,desc",
    baseParams,
    config,
    accessors,
  });
  const refresh = () => {
    setRejecting(null);
    void client.invalidateQueries({ queryKey: ["shipment"] });
    void client.invalidateQueries({ queryKey: ["fleet"] });
  };
  const receipt = useMutation({
    mutationFn: (row: ReviewRow) =>
      apiDownload(`/files/${row.receiptFileId}/content`, "masraf-fisi.jpg"),
  });
  const nameOf = (row: ReviewRow) =>
    `${row.driverName ?? ""} ${formatDate(row.date)} ${formatMoney(row.money)}`.trim();

  return (
    <>
      <SectionHeader title={t("operations.tabs.driverExpenses")}>
        <UrlSearchField
          id="surucu-masraf-ara"
          urlKey={SEARCH_KEY}
          label={t(`${E}.search`)}
          helperText={t(`${E}.searchHint`)}
        />
        {canReview && (
          <Button variant="contained" onClick={() => setAdding(true)}>
            {t(`${E}.addOffice`)}
          </Button>
        )}
      </SectionHeader>
      <FacetFilterBar id="surucu-masraf-suzgec" config={config} client={list.state} />
      {receipt.isError && <ErrorState error={receipt.error} />}
      <QueryState isPending={list.isPending} error={list.error} />
      {list.ready && (
        <DataTable
          rows={list.rows}
          rowKey={(row) => row.id}
          pagination={list.pagination}
          empty={listEmpty({
            title: t(`${E}.emptyTitle`),
            description: t(`${E}.emptyHelp`),
            action: canReview ? (
              <Button variant="contained" onClick={() => setAdding(true)}>
                {t(`${E}.addOffice`)}
              </Button>
            ) : undefined,
          })}
          columns={[
            {
              id: "driver",
              header: t("driver.review.driver"),
              render: (row) => row.driverName ?? "—",
            },
            {
              id: "shipment",
              header: t("operations.field.number"),
              render: (row) =>
                row.shipmentId ? (
                  <Link component={RouterLink} to={`/operations/shipments/${row.shipmentId}`}>
                    {row.shipmentNumber}
                  </Link>
                ) : (
                  "—"
                ),
            },
            {
              id: "vehicle",
              header: t(`${E}.column.vehicle`),
              render: (row) => row.vehiclePlate ?? "—",
            },
            {
              id: "kind",
              header: t("driver.expense.kind"),
              render: (row) => t(`operations.costKind.${row.kind}`, { defaultValue: row.kind }),
            },
            { id: "date", header: t("driver.expense.date"), render: (row) => formatDate(row.date) },
            {
              id: "amount",
              header: t("driver.expense.amount"),
              align: "right",
              render: (row) => formatMoney(row.money),
            },
            {
              id: "receiptNo",
              header: t(`${E}.column.receiptNo`),
              render: (row) => row.receiptNo ?? "—",
            },
            {
              id: "channel",
              header: t(`${E}.column.channel`),
              render: (row) =>
                row.channel
                  ? t(`fleet.driverOps.channel.${row.channel}`, { defaultValue: row.channel })
                  : "—",
            },
            {
              id: "status",
              header: t(`${E}.column.status`),
              render: (row) => (
                <Chip
                  size="small"
                  color={
                    row.status === "APPROVED"
                      ? "success"
                      : row.status === "REJECTED"
                        ? "error"
                        : "warning"
                  }
                  label={t(`driver.expenseStatus.${row.status}`)}
                />
              ),
            },
            {
              id: "description",
              header: t("driver.expense.description"),
              render: (row) => row.reviewNote ?? row.description ?? "—",
            },
            {
              id: "actions",
              header: t("common.actions"),
              align: "right",
              render: (row) => (
                <Stack
                  direction="row"
                  spacing={0.5}
                  useFlexGap
                  sx={{ justifyContent: "flex-end", flexWrap: "wrap" }}
                >
                  {row.receiptFileId && (
                    <Button size="small" onClick={() => receipt.mutate(row)}>
                      {t("driver.review.receipt")}
                    </Button>
                  )}
                  {canReview && row.status === "PENDING" && (
                    <>
                      <Button size="small" onClick={() => setApproving(row)}>
                        {t("driver.review.approve")}
                      </Button>
                      <Button size="small" color="error" onClick={() => setRejecting(row)}>
                        {t("driver.review.reject")}
                      </Button>
                    </>
                  )}
                  {canReview && row.status === "APPROVED" && (
                    <Button
                      size="small"
                      aria-label={t("costs.share.actionFor", { name: nameOf(row) })}
                      onClick={() => setSharing(row)}
                    >
                      {t("costs.share.action")}
                    </Button>
                  )}
                </Stack>
              ),
            },
          ]}
        />
      )}
      {rejecting && (
        <FormDialog
          title={t("driver.review.reject")}
          fields={[{ name: "note", label: t("driver.review.rejectNote"), required: true }]}
          onClose={() => setRejecting(null)}
          onSaved={refresh}
          onSubmit={(values) =>
            apiRequest("POST", `/shipment/driver-expenses/${rejecting.id}/reject`, values)
          }
        />
      )}
      {approving && (
        <ApproveExpenseDialog
          row={approving}
          onClose={() => setApproving(null)}
          onApproved={(approved, split) => {
            setApproving(null);
            refresh();
            if (split) setSharing(approved);
          }}
        />
      )}
      {sharing && (
        <CostSharesDialog
          {...shareSourceOf(sharing)}
          name={nameOf(sharing)}
          onClose={() => setSharing(null)}
        />
      )}
      {adding && <OfficeExpenseDialog onClose={() => setAdding(false)} onSaved={refresh} />}
    </>
  );
}

/**
 * Onay penceresi (P4b-B3): onay sürücü carisine hemen ALACAK yazar. Sefer kapalı/iptal ise sunucu
 * 409 SHIPMENT_NOT_EDITABLE döner; o zaman "sefersiz onayla" seçeneği görünür.
 */
function ApproveExpenseDialog({
  row,
  onClose,
  onApproved,
}: {
  row: ReviewRow;
  onClose: () => void;
  onApproved: (approved: ReviewRow, split: boolean) => void;
}) {
  const { t } = useTranslation();
  const titleId = useId();
  const [withoutTrip, setWithoutTrip] = useState(false);
  const [split, setSplit] = useState(false);
  const approve = useMutation({
    mutationFn: () =>
      apiRequest<ReviewRow>(
        "POST",
        `/shipment/driver-expenses/${row.id}/approve`,
        withoutTrip ? { withoutTrip: true } : undefined,
      ),
    onSuccess: (approved) => onApproved({ ...row, ...approved }, split),
  });
  const notEditable =
    approve.error instanceof ApiError && approve.error.body.code === "SHIPMENT_NOT_EDITABLE";
  const submit = (event: FormEvent) => {
    event.preventDefault();
    approve.mutate();
  };
  return (
    <Dialog open fullWidth maxWidth="sm" onClose={onClose} aria-labelledby={titleId}>
      <form noValidate onSubmit={submit}>
        <DialogTitle id={titleId}>{t(`${E}.approveTitle`)}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            {approve.isError && !(notEditable && withoutTrip) && (
              <ErrorState error={approve.error} />
            )}
            <Typography variant="body2">
              {t(`${E}.approveBody`, {
                driver: row.driverName ?? "—",
                amount: formatMoney(row.money),
              })}
            </Typography>
            {row.shipmentId && !withoutTrip && (
              <Alert severity="info">
                {t(`${E}.approveTrip`, { number: row.shipmentNumber ?? "" })}
              </Alert>
            )}
            {(notEditable || withoutTrip) && (
              <FormControlLabel
                control={
                  <Checkbox
                    checked={withoutTrip}
                    onChange={(event) => setWithoutTrip(event.target.checked)}
                  />
                }
                label={t(`${E}.withoutTrip`)}
              />
            )}
            {(notEditable || withoutTrip) && (
              <FormHelperText>{t(`${E}.withoutTripHelp`)}</FormHelperText>
            )}
            <FormControlLabel
              control={
                <Checkbox checked={split} onChange={(event) => setSplit(event.target.checked)} />
              }
              label={t("costs.share.splitAfter")}
            />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("common.cancel")}
          </Button>
          <Button
            type="submit"
            variant="contained"
            disabled={approve.isPending || (notEditable && !withoutTrip)}
          >
            {t("driver.review.approve")}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}

/**
 * Ofisten sürücü masrafı (P4b-B3, karar 9): sürücü zorunlu; sefer ve araç isteğe bağlı; kanal
 * TELEFON/OFİS. Onaya düşer. Aynı fiş (409 DUPLICATE_RECEIPT) onayla ikinci kez kaydedilir.
 */
function OfficeExpenseDialog({ onClose, onSaved }: { onClose: () => void; onSaved: () => void }) {
  const { t } = useTranslation();
  const currencies = useCurrencies();
  const drivers = useDriverOptions();
  const canShipment = useCan("SHIPMENT_VIEW");
  const confirm = useConfirm({
    title: t("costs.expense.duplicateTitle"),
    confirm: t("costs.expense.duplicateConfirm"),
    cancel: t("common.cancel"),
  });
  const shipments = useQuery({
    queryKey: ["shipment", "shipments", "expense-options"],
    queryFn: () =>
      apiGet<ShipmentListResponse>(
        "/shipment/shipments?statusGroup=NOT_DELIVERED&statusGroup=DELIVERED&size=200&sort=plannedPickup,desc",
      ),
    select: (page) =>
      page.content.filter((row) => row.status !== "CLOSED" && row.status !== "CANCELLED"),
    enabled: canShipment,
  });
  if (!currencies.data) return null;
  const driverList = drivers.data ?? [];
  const fields: FieldDef[] = [
    {
      name: "driverId",
      searchable: true,
      label: t("driver.review.driver"),
      type: "select",
      required: true,
      options: driverList.map((driver) => ({
        value: driver.id,
        label: `${driver.fullName} (${driver.code})`,
      })),
    },
    {
      name: "kind",
      label: t("operations.field.costKind"),
      type: "select",
      required: true,
      defaultValue: "FUEL",
      options: OFFICE_KINDS.map((value) => ({
        value,
        label: t(`operations.costKind.${value}`),
      })),
    },
    { name: "amount", label: t("finance.field.amount"), type: "amount", required: true },
    {
      name: "currency",
      label: t("finance.field.currency"),
      type: "select",
      required: true,
      defaultValue: "TRY",
      options: currencies.data.map((item) => ({ value: item.code, label: item.code })),
    },
    {
      name: "date",
      label: t("finance.field.date"),
      type: "date",
      required: true,
      defaultValue: today(),
    },
    { name: "receiptNo", label: t("costs.expense.receiptNo") },
  ];
  if (canShipment) {
    fields.push({
      name: "shipmentId",
      label: t("costs.expense.shipment"),
      type: "select",
      helperText: t(`${E}.shipmentHint`),
      // Sürücü seçiliyse yalnız o sürücünün etabı olan seferler.
      optionsFrom: (values) => {
        const driver = driverList.find((item) => item.id === values.driverId);
        return (shipments.data ?? [])
          .filter((row) => !driver || row.driverNames?.includes(driver.fullName))
          .map((row) => ({
            value: row.id,
            label: `${row.number} · ${row.origin} → ${row.destination}`,
          }));
      },
    });
  }
  fields.push(
    { name: "description", label: t("finance.field.description") },
    {
      name: "channel",
      label: t(`${E}.channel`),
      type: "select",
      required: true,
      defaultValue: "PHONE",
      options: OFFICE_CHANNELS.map((value) => ({
        value,
        label: t(`fleet.driverOps.channel.${value}`),
      })),
    },
  );
  const post = (values: Record<string, string>, allowDuplicate: boolean) => {
    const driver = driverList.find((item) => item.id === values.driverId);
    return apiRequest("POST", "/shipment/driver-expenses", {
      driverId: values.driverId,
      shipmentId: values.shipmentId || null,
      vehicleId: driver?.currentVehicleId ?? null,
      kind: values.kind,
      money: { amount: values.amount, currency: values.currency },
      date: values.date,
      receiptNo: values.receiptNo || null,
      description: values.description || null,
      channel: values.channel,
      allowDuplicate: allowDuplicate || undefined,
    });
  };
  return (
    <>
      <FormDialog
        title={t(`${E}.title`)}
        fields={fields}
        onClose={onClose}
        onSubmit={async (values) => {
          try {
            return await post(values, false);
          } catch (error) {
            if (!(error instanceof ApiError) || error.body.code !== "DUPLICATE_RECEIPT")
              throw error;
            if (!(await confirm.ask(t("costs.expense.duplicateBody")))) {
              throw new SubmitCancelled();
            }
            return post(values, true);
          }
        }}
        onSaved={() => {
          onClose();
          onSaved();
        }}
      />
      {confirm.dialog}
    </>
  );
}
