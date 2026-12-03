import {
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogContentText,
  DialogTitle,
  IconButton,
  Link,
  ListItemText,
  Menu,
  MenuItem,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableFooter,
  TableHead,
  TablePagination,
  TableRow,
  TableSortLabel,
  TextField,
  Tooltip,
  Typography,
} from "@mui/material";
import KeyboardArrowDownIcon from "@mui/icons-material/KeyboardArrowDown";
import KeyboardArrowRightIcon from "@mui/icons-material/KeyboardArrowRight";
import MoreVertIcon from "@mui/icons-material/MoreVert";
import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { MouseEvent, ReactNode, useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useNavigate, useSearchParams } from "react-router-dom";
import { apiGet, apiRequest } from "../../api/client";
import {
  completenessStatusDef,
  missingTypeDef,
} from "../../components/completeness/completenessFacets";
import { MissingStatusIcon } from "../../components/completeness/MissingStatusIcon";
import { ErrorState } from "../../components/ErrorState";
import {
  FacetFilterBar,
  FacetFilterConfig,
  filterApiParams,
} from "../../components/filters/FacetFilterBar";
import { Facet } from "../../components/filters/FacetFilterCard";
import { EmptyState } from "../../components/EmptyState";
import { ExportButtons } from "../../components/ExportButtons";
import { formatAmount, formatMoney, QueryState, useCan } from "../finance/common";
import {
  CancelMode,
  cancelModeOf,
  CancelShipmentDialog,
  hasCancelStep,
} from "./CancelShipmentDialog";
import { formatDateTime, STATUS_COLORS, STATUSES } from "./common";
import { DeliveryIssueChip } from "./DeliveryIssueChip";
import { OdometerDialog } from "./LegsSection";
import { useListEmpty } from "./listTools";
import { OfficeExpenseDialog } from "./OfficeExpenseDialog";
import { NewShipmentDialog } from "./NewShipmentDialog";
import { ShipmentDrawer } from "./ShipmentDrawer";
import { DrawerTab, useShipmentDrawer } from "./shipmentDrawerParams";
import {
  NextStep,
  Shipment,
  ShipmentStatus,
  ShipmentListResponse,
  ShipmentListRow,
  ShipmentListTotals,
} from "./types";
// P4b-F0: ortak 1 px gizli metin (yerel `width: 1` %100 sayılıyor, sayfa 1378 px taşıyordu).
import { visuallyHidden } from "../../components/a11y";
import { PageHeader } from "../../components/PageHeader";
import { SectionBox } from "../../components/SectionBox";
/** Süzgeç kutusu içinde çubuğun kendi alt boşluğu kutu dolgusuyla çakışmasın. */
const FILTER_BOX_SX = { "& > [data-testid='facet-filter-bar']": { mb: 0 } } as const;
/** Adres anahtarları (paylaşılabilir bağlantı); süzgeç anahtarları `FacetFilterConfig`'te. */
const PAGE_KEY = "sayfa";
const SIZE_KEY = "boyut";
const SORT_KEY = "sirala";
const SEARCH_KEY = "ara";
/** P4b-F1: tek sefer durumu (ana sayfa kutucukları: yoldaki, fatura bekleyen); uçta `status`. */
const STATUS_KEY = "asama";
/** P4b-F1: `?yeni=1` yeni sefer diyaloğunu açar (ana sayfa hızlı işlem, pano boş durumu). */
const NEW_KEY = "yeni";
const DEFAULT_SORT = "plannedPickup,desc";
const SIZES = [20, 50, 100, 200];
/** Müşteriye e-posta gönderen durumlar (yola çıkış, teslim); listeden onayla ilerler. */
const NOTIFYING_STEPS = new Set(["IN_TRANSIT", "DELIVERED"]);
/**
 * Fatura durumu süzgeci (`?fatura=`): sunucuya `invoiceState` olarak gider (liste, toplam, sayfalama,
 * süzgeç adetleri ve dışa aktarım aynı süzgeci uygular). Sütundaki etiket: teslim edilmiş =
 * faturalanmadı, INVOICED/CLOSED = faturalandı, diğerleri = teslim bekleniyor; iptal durumsuz.
 */
const INVOICE_KEY = "fatura";
type InvoiceState = "INVOICED" | "UNINVOICED" | "PENDING";
const INVOICE_URL: Record<InvoiceState, string> = {
  INVOICED: "faturali",
  UNINVOICED: "faturasiz",
  PENDING: "bekleyen",
};
const INVOICE_STATES = Object.keys(INVOICE_URL) as InvoiceState[];

function invoiceStateOf(status: ShipmentStatus): InvoiceState | null {
  if (status === "INVOICED" || status === "CLOSED") return "INVOICED";
  if (status === "DELIVERED") return "UNINVOICED";
  return status === "CANCELLED" ? null : "PENDING";
}

/** Sunucunun izin verdiği sıralama alanları (400 SORT_INVALID önlenir). */
const SORTABLE = new Set(["number", "plannedPickup", "status", "origin", "total"]);

function useShipmentFilterConfig(): FacetFilterConfig {
  const { t } = useTranslation();
  const label = (name: string) => t(`operations.list.${name}`);
  return {
    chips: {
      field: "statusGroup",
      urlKey: "durum",
      apiParam: "statusGroup",
      label: label("statusGroup"),
    },
    cards: [
      {
        field: "account",
        urlKey: "musteri",
        apiParam: "accountId",
        label: label("customer"),
        searchable: true,
      },
      {
        field: "plate",
        urlKey: "plaka",
        apiParam: "vehicleId",
        label: label("plate"),
        searchable: true,
      },
      {
        field: "driver",
        urlKey: "surucu",
        apiParam: "driverId",
        label: label("driver"),
        searchable: true,
      },
      {
        field: "branch",
        urlKey: "isyeri",
        apiParam: "branchId",
        label: label("branch"),
        searchable: true,
      },
      { field: "ownership", urlKey: "sahiplik", apiParam: "ownership", label: label("ownership") },
      // P6-F3: etap taşıma şekli süzgeci.
      {
        field: "transportMode",
        urlKey: "tasima",
        apiParam: "transportMode",
        label: t("legTransport.filter"),
      },
      // P4-UI2a: taşeron plakası (D-16). Kaynak ve açan kullanıcı süzgeçleri kullanıcı isteğiyle
      // kaldırıldı (2026-12-02; süzgeç tek satır).
      {
        field: "carrierPlate",
        urlKey: "tasplaka",
        apiParam: "carrierPlate",
        label: t("operations.listExtra.carrierPlate"),
        searchable: true,
      },
      // P16 (1.33): teslim durumu (eksik / hasarlı).
      {
        field: "deliveryIssue",
        urlKey: "teslim",
        apiParam: "deliveryIssue",
        label: t("operations.delivery.filter"),
      },
      // P5-F4: eksik durumu ve eksik türü (sunucu süzgeci).
      completenessStatusDef(t),
      missingTypeDef(t),
    ],
    dateRange: {
      label: label("dateRange"),
      fromKey: "baslangic",
      toKey: "bitis",
      fromParam: "from",
      toParam: "to",
      fromLabel: label("from"),
      toLabel: label("to"),
    },
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
    resetKeys: [PAGE_KEY],
  };
}

/**
 * Süzgeç değerleri; `status` (adresteki `asama`) eklenir. "Planlandı" grubu teklifleri de saydığı
 * için etiketi "Planlandı / teklif" olarak gösterilir (P4b-F1; sunucu etiketi değişmez).
 */
function useFetchFacets(status: ShipmentStatus | null, invoiceState: InvoiceState | null) {
  const { t } = useTranslation();
  return async (params: URLSearchParams) => {
    const query = new URLSearchParams(params);
    if (status) query.set("status", status);
    if (invoiceState) query.set("invoiceState", invoiceState);
    const result = await apiGet<Facet[]>(
      `/shipment/shipments/facets${query.size > 0 ? `?${query}` : ""}`,
    );
    return result.map((facet) =>
      facet.field === "transportMode"
        ? {
            ...facet,
            values: facet.values.map((value) => ({
              ...value,
              label: t(`legTransport.modes.${value.value}`, { defaultValue: value.label }),
            })),
          }
        : facet.field === "deliveryIssue"
          ? {
              ...facet,
              values: facet.values.map((value) => ({
                ...value,
                label: t(`operations.delivery.issue.${value.value}`, { defaultValue: value.label }),
              })),
            }
          : facet.field === "statusGroup"
            ? {
                ...facet,
                values: facet.values.map((value) =>
                  value.value === "PLANNED"
                    ? { ...value, label: t("operations.lists.shipments.plannedGroup") }
                    : value,
                ),
              }
            : facet,
    );
  };
}

function statusOf(value: string | null): ShipmentStatus | null {
  return STATUSES.find((status) => status === value) ?? null;
}

function parseSort(value: string | null): { field: string; direction: "asc" | "desc" } {
  const [field, direction] = (value ?? DEFAULT_SORT).split(",");
  if (!SORTABLE.has(field)) {
    return { field: "plannedPickup", direction: "desc" };
  }
  return { field, direction: direction === "asc" ? "asc" : "desc" };
}

const formatTonnage = (value: number | null) =>
  value === null || value === undefined
    ? "—"
    : new Intl.NumberFormat("tr-TR", { maximumFractionDigits: 2 }).format(value);

/**
 * Satırdaki tek adım düğmesi: birincil sonraki adım. İzin verilmiyorsa pasif; neden araç ipucunda
 * ve ekran okuyucu için düğmeye bağlı görünmez metinde.
 */
function StepButton({
  row,
  pending,
  onStep,
}: {
  row: ShipmentListRow;
  pending: boolean;
  onStep: (step: NextStep) => void;
}) {
  const { t } = useTranslation();
  const step = (row.nextSteps ?? []).find((candidate) => candidate.primary);
  if (!step) {
    return null;
  }
  const label = t(`operations.action.to.${step.target}`);
  if (step.allowed) {
    return (
      <Button
        size="small"
        variant="outlined"
        disabled={pending}
        aria-label={`${row.number} · ${label}`}
        onClick={() => onStep(step)}
      >
        {label}
      </Button>
    );
  }
  const reasonId = `adim-neden-${row.id}`;
  const reason = step.reason ?? step.reasonCode ?? "";
  return (
    <Tooltip title={reason}>
      <span>
        <Button size="small" variant="outlined" disabled aria-describedby={reasonId}>
          {label}
        </Button>
        <Box component="span" id={reasonId} sx={visuallyHidden}>
          {t("operations.list.notAllowed", { action: label, reason })}
        </Box>
      </span>
    </Tooltip>
  );
}

/** Alt toplam satırı (P4-B1b): süzgecin tamamına ait gelir/gider/marj; alan yoksa çizilmez. */
function TotalsRow({ totals, colSpan }: { totals: ShipmentListTotals; colSpan: number }) {
  const { t } = useTranslation();
  const label = t("operations.listExtra.totals");
  return (
    <TableFooter>
      <TableRow>
        <TableCell colSpan={colSpan}>
          <Box
            role="group"
            aria-label={label}
            sx={{ display: "flex", flexWrap: "wrap", gap: 2, alignItems: "baseline" }}
          >
            <Typography component="span" variant="body2" sx={{ fontWeight: 600 }}>
              {label}
            </Typography>
            <span>
              {t("operations.listExtra.totalsLine", {
                revenue: formatAmount(totals.revenueTl),
                cost: formatAmount(totals.costTl),
                margin: formatAmount(totals.marginTl),
              })}
            </span>
            {totals.unpricedShipments > 0 && (
              <Typography component="span" variant="caption" color="text.secondary">
                {t("operations.listExtra.unpriced", { count: totals.unpricedShipments })}
              </Typography>
            )}
          </Box>
        </TableCell>
      </TableRow>
    </TableFooter>
  );
}

function RowMenu({
  row,
  canDispatch,
  canInvoice,
  onDrawer,
  onCancel,
  onAddExpense,
}: {
  row: ShipmentListRow;
  canDispatch: boolean;
  canInvoice: boolean;
  onDrawer: (tab: DrawerTab) => void;
  onCancel: (mode: CancelMode) => void;
  /** 2026-12-03: sefer ve sürücüsü dolu "Sürücü masrafı (ofisten)" penceresi. */
  onAddExpense: () => void;
}) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [anchor, setAnchor] = useState<HTMLElement | null>(null);
  const close = () => setAnchor(null);
  const menuId = `islem-menu-${row.id}`;
  const steps = row.nextSteps ?? [];
  const cancelMode = cancelModeOf(steps, canDispatch, canInvoice);
  const plainCancel = steps.find((step) => step.action === "STATUS" && step.target === "CANCELLED");
  const cancelBlocked =
    plainCancel && !plainCancel.allowed
      ? (plainCancel.reason ?? plainCancel.reasonCode ?? undefined)
      : t("operations.cancelDialog.needsInvoice");
  const drawerItems: [DrawerTab, string][] = [
    ["genel", "operations.list.edit"],
    ["etaplar", "operations.list.legs"],
    ["yuk", "operations.list.cargo"],
    ["belgeler", "operations.list.documents"],
    ["gunluk", "operations.list.changeLog"],
    // P6-B3: sefer hareketleri sekmesi.
    ["hareketler", "shipmentMovements.tab"],
  ];
  return (
    <>
      <IconButton
        size="small"
        aria-label={t("operations.list.rowActions", { number: row.number })}
        aria-haspopup="menu"
        aria-controls={anchor ? menuId : undefined}
        aria-expanded={anchor ? "true" : undefined}
        onClick={(event) => setAnchor(event.currentTarget)}
      >
        <MoreVertIcon fontSize="small" aria-hidden />
      </IconButton>
      <Menu id={menuId} anchorEl={anchor} open={anchor !== null} onClose={close}>
        {drawerItems.map(([tab, key]) => (
          <MenuItem
            key={tab}
            onClick={() => {
              close();
              onDrawer(tab);
            }}
          >
            {t(key)}
          </MenuItem>
        ))}
        <MenuItem
          onClick={() => {
            close();
            navigate(`/operations/shipments/${row.id}`);
          }}
        >
          {t("operations.list.detailPage")}
        </MenuItem>
        {canDispatch && row.status !== "CLOSED" && row.status !== "CANCELLED" && (
          <MenuItem
            onClick={() => {
              close();
              onAddExpense();
            }}
          >
            {t("operations.list.addExpense")}
          </MenuItem>
        )}
        {(canDispatch || canInvoice) && hasCancelStep(steps) && (
          <MenuItem
            disabled={cancelMode === null}
            onClick={() => {
              close();
              if (cancelMode) {
                onCancel(cancelMode);
              }
            }}
          >
            <ListItemText
              primary={t("operations.action.cancel")}
              secondary={cancelMode ? undefined : cancelBlocked}
            />
          </MenuItem>
        )}
      </Menu>
    </>
  );
}

/** Açılan satır: etaplar (araç/dorse/sürücü ya da taşeron plaka/şoför, km) ve yük kalemleri. */
function ShipmentExpansion({ id }: { id: string }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  // DA-20b P5b: km (sayaç) listeden de girilir; sefer detayındaki etap penceresiyle aynı.
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const [odometerLeg, setOdometerLeg] = useState<Shipment["legs"][number] | null>(null);
  const detail = useQuery({
    queryKey: ["shipment", "detail", id],
    queryFn: () => apiGet<Shipment>(`/shipment/shipments/${id}`),
  });
  if (!detail.data) {
    return <QueryState isPending={detail.isPending} error={detail.error} />;
  }
  const field = (name: string) => t(`operations.field.${name}`);
  const { legs, cargo } = detail.data;
  const kmAllowed = canDispatch && detail.data.status !== "CANCELLED";
  return (
    <Box sx={{ display: "grid", gap: 2, py: 1 }}>
      {odometerLeg && (
        <OdometerDialog
          leg={odometerLeg}
          onClose={() => setOdometerLeg(null)}
          onSaved={() => {
            setOdometerLeg(null);
            void client.invalidateQueries({ queryKey: ["shipment"] });
          }}
        />
      )}
      <Box>
        <Typography component="h3" variant="subtitle2" sx={{ fontWeight: 600, mb: 0.5 }}>
          {t("operations.sections.legs")}
        </Typography>
        {legs.length === 0 ? (
          <Typography variant="body2">{t("operations.list.legsEmpty")}</Typography>
        ) : (
          <Table size="small" aria-label={`${detail.data.number} ${t("operations.sections.legs")}`}>
            <TableHead>
              <TableRow>
                <TableCell data-column-id="sequenceNo">#</TableCell>
                <TableCell data-column-id="route">{field("origin")}</TableCell>
                <TableCell data-column-id="vehicle">{t("operations.list.vehicle")}</TableCell>
                <TableCell data-column-id="driver">{field("driver")}</TableCell>
                <TableCell data-column-id="actualKm" align="right">
                  {field("km")}
                </TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {legs.map((leg) => {
                const carrier = leg.carrierAccountId !== null;
                const plates = carrier
                  ? [leg.carrierPlate, leg.carrierTrailerPlate]
                  : [leg.vehiclePlate, leg.trailerPlate];
                return (
                  <TableRow key={leg.id}>
                    <TableCell>{leg.sequenceNo}</TableCell>
                    <TableCell>{`${leg.origin} → ${leg.destination}`}</TableCell>
                    <TableCell>
                      {plates.filter(Boolean).join(" / ") || "—"}
                      {carrier && leg.carrierName && (
                        <Typography variant="caption" component="div" color="text.secondary">
                          {t("operations.list.carrierLeg", { name: leg.carrierName })}
                        </Typography>
                      )}
                    </TableCell>
                    <TableCell>
                      {(carrier ? leg.carrierDriverName : leg.driverName) ?? "—"}
                    </TableCell>
                    <TableCell align="right">
                      {leg.actualKm ?? "—"}
                      {kmAllowed && leg.vehicleId && (
                        <Button
                          size="small"
                          sx={{ ml: 1 }}
                          aria-label={`${leg.sequenceNo}. ${t("operations.action.odometer")}`}
                          onClick={() => setOdometerLeg(leg)}
                        >
                          {t("operations.action.odometer")}
                        </Button>
                      )}
                    </TableCell>
                  </TableRow>
                );
              })}
            </TableBody>
          </Table>
        )}
      </Box>
      <Box>
        <Typography component="h3" variant="subtitle2" sx={{ fontWeight: 600, mb: 0.5 }}>
          {t("operations.list.cargo")}
        </Typography>
        {cargo.length === 0 ? (
          <Typography variant="body2">{t("operations.list.cargoEmpty")}</Typography>
        ) : (
          <Table size="small" aria-label={`${detail.data.number} ${t("operations.list.cargo")}`}>
            <TableHead>
              <TableRow>
                <TableCell data-column-id="description">{field("cargoDescription")}</TableCell>
                <TableCell data-column-id="quantity" align="right">
                  {field("quantity")}
                </TableCell>
                <TableCell data-column-id="grossWeightKg" align="right">
                  {field("grossWeightKg")}
                </TableCell>
                <TableCell data-column-id="tareWeightKg" align="right">
                  {field("tareWeightKg")}
                </TableCell>
                <TableCell data-column-id="weightKg" align="right">
                  {field("netWeightKg")}
                </TableCell>
                <TableCell data-column-id="receiptNo">{field("receiptNo")}</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {cargo.map((item) => (
                <TableRow key={item.id}>
                  <TableCell>{item.description}</TableCell>
                  <TableCell align="right">{item.quantity ?? "—"}</TableCell>
                  <TableCell align="right">{item.grossWeightKg ?? "—"}</TableCell>
                  <TableCell align="right">{item.tareWeightKg ?? "—"}</TableCell>
                  <TableCell align="right">{item.weightKg ?? "—"}</TableCell>
                  <TableCell>{item.receiptNo ?? "—"}</TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        )}
      </Box>
    </Box>
  );
}

interface ColumnDef {
  id: string;
  header: string;
  /** Sunucu sıralama alanı; yoksa sıralanmaz. */
  sort?: string;
  align?: "left" | "right";
  /** P4b-F1: hücre metni kırılmaz (sefer no, tarih). */
  nowrap?: boolean;
  render: (row: ShipmentListRow) => ReactNode;
}

/**
 * Sefer listesi (DA-1 1.14): üstte durum grubu çipleri (sayaç + süzgeç), altında dinamik süzgeç
 * kartları; sunucu sayfalı/sıralı tablo, açılan satırda etap ve yük kalemleri; satırda yalnız sıradaki
 * adım + işlem menüsü. Tüm süzgeç, sayfa ve sıralama adreste; satır/menü "Düzenle" çekmece
 * parametresini (`?sefer=&sekme=`) yazar.
 */
export function ShipmentsPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const navigate = useNavigate();
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const canInvoice = useCan("SHIPMENT_INVOICE");
  const canFinancial = useCan("FINANCIAL_VIEW");
  const config = useShipmentFilterConfig();
  const drawer = useShipmentDrawer();
  const [search, setSearch] = useSearchParams();
  const [addingState, setAdding] = useState(false);
  const [confirming, setConfirming] = useState<{ row: ShipmentListRow; step: NextStep } | null>(
    null,
  );
  const [expanded, setExpanded] = useState<Set<string>>(new Set());
  const [expenseFor, setExpenseFor] = useState<ShipmentListRow | null>(null);
  const [cancelling, setCancelling] = useState<{ row: ShipmentListRow; mode: CancelMode } | null>(
    null,
  );

  const page = Math.max(0, Number(search.get(PAGE_KEY) ?? 0) || 0);
  const sizeParam = Number(search.get(SIZE_KEY) ?? 20);
  const size = SIZES.includes(sizeParam) ? sizeParam : 20;
  const sort = parseSort(search.get(SORT_KEY));
  const statusFilter = statusOf(search.get(STATUS_KEY));
  const invoiceFilter =
    INVOICE_STATES.find((state) => INVOICE_URL[state] === search.get(INVOICE_KEY)) ?? null;
  const filters = filterApiParams(search, config);
  if (statusFilter) filters.set("status", statusFilter);
  if (invoiceFilter) filters.set("invoiceState", invoiceFilter);
  const exportParams = new URLSearchParams(filters);
  const fetchFacets = useFetchFacets(statusFilter, invoiceFilter);
  const listEmpty = useListEmpty(config, [STATUS_KEY, INVOICE_KEY]);
  // `?yeni=1`: sevk yetkisinde diyalog açılır, parametre adresten silinir (yenilemede tekrar açılmaz).
  const wantsNew = search.get(NEW_KEY) === "1";
  const adding = addingState || (wantsNew && canDispatch);
  useEffect(() => {
    if (wantsNew && canDispatch) {
      setAdding(true);
      setSearch(
        (previous) => {
          const next = new URLSearchParams(previous);
          next.delete(NEW_KEY);
          return next;
        },
        { replace: true },
      );
    }
  }, [wantsNew, canDispatch, setSearch]);

  const setParams = (values: Record<string, string | null>, replace = false) =>
    setSearch(
      (previous) => {
        const next = new URLSearchParams(previous);
        for (const [key, value] of Object.entries(values)) {
          if (value === null || value === "") {
            next.delete(key);
          } else {
            next.set(key, value);
          }
        }
        return next;
      },
      { replace },
    );

  const shipments = useQuery({
    queryKey: [
      "shipment",
      "list",
      filters.toString(),
      page,
      size,
      `${sort.field},${sort.direction}`,
    ],
    queryFn: () => {
      const params = new URLSearchParams(filters);
      params.set("page", String(page));
      params.set("size", String(size));
      params.set("sort", `${sort.field},${sort.direction}`);
      return apiGet<ShipmentListResponse>(`/shipment/shipments?${params}`);
    },
    placeholderData: keepPreviousData,
  });

  const refresh = () => client.invalidateQueries({ queryKey: ["shipment"] });
  const move = useMutation({
    mutationFn: ({ id, status }: { id: string; status: string }) =>
      apiRequest("POST", `/shipment/shipments/${id}/status`, { status }),
    onSuccess: refresh,
  });
  const onStep = (row: ShipmentListRow, step: NextStep) => {
    if (step.action === "STATUS" && NOTIFYING_STEPS.has(step.target)) {
      // Müşteriye e-posta giden adım listeden onaysız ilerlemez (yanlış satır geri alınamaz).
      setConfirming({ row, step });
    } else if (step.action === "STATUS") {
      move.mutate({ id: row.id, status: step.target });
    } else {
      // Fatura ve kapanış kendi diyaloğuyla sefer ayrıntı sayfasında yapılır.
      navigate(`/operations/shipments/${row.id}`);
    }
  };
  const toggleExpanded = (id: string) =>
    setExpanded((previous) => {
      const next = new Set(previous);
      if (next.has(id)) {
        next.delete(id);
      } else {
        next.add(id);
      }
      return next;
    });
  const stop = (event: MouseEvent) => event.stopPropagation();

  const field = (name: string) => t(`operations.field.${name}`);
  const columns: ColumnDef[] = [
    {
      id: "number",
      header: field("number"),
      sort: "number",
      nowrap: true,
      render: (r) => (
        <Link component={RouterLink} to={`/operations/shipments/${r.id}`} onClick={stop}>
          {r.number}
        </Link>
      ),
    },
    { id: "customer", header: field("customer"), render: (r) => r.accountName },
    {
      id: "route",
      header: field("origin"),
      sort: "origin",
      render: (r) => `${r.origin} → ${r.destination}`,
    },
    {
      id: "plannedPickup",
      header: t("operations.lists.shipments.plannedPickup"),
      sort: "plannedPickup",
      nowrap: true,
      render: (r) => formatDateTime(r.plannedPickup),
    },
    {
      id: "vehicle",
      header: field("vehicle"),
      render: (r) =>
        [...(r.vehiclePlates ?? []), ...(r.trailerPlates ?? []), ...(r.carrierPlates ?? [])].join(
          " / ",
        ) || "—",
    },
    {
      id: "vehicleType",
      header: t("operations.listExtra.vehicleType"),
      render: (r) => r.vehicleType || "—",
    },
    {
      id: "driver",
      header: field("driver"),
      render: (r) => (r.driverNames ?? []).join(", ") || "—",
    },
    {
      id: "tonnage",
      header: t("operations.list.tonnage"),
      align: "right",
      render: (r) => formatTonnage(r.tonnage),
    },
    {
      id: "status",
      header: t("finance.field.status"),
      sort: "status",
      render: (r) => (
        <Chip
          size="small"
          color={STATUS_COLORS[r.status]}
          label={t(`operations.status.${r.status}`)}
        />
      ),
    },
    {
      id: "deliveryIssue",
      header: t("operations.delivery.column"),
      render: (r) => <DeliveryIssueChip issue={r.deliveryIssue} />,
    },
    {
      id: "invoiceStatus",
      header: t("bulkInvoice.invoiceStatus.column"),
      nowrap: true,
      render: (r) => {
        const state = invoiceStateOf(r.status);
        return state ? t(`bulkInvoice.invoiceStatus.${state}`) : "—";
      },
    },
    {
      id: "completeness",
      header: t("completeness.column"),
      render: (r) => <MissingStatusIcon missing={r.missing} />,
    },
    // Mali veri izni yoksa sunucu tutarı göndermez; sütun hiç çizilmez (P5-B1).
    ...(canFinancial
      ? [
          {
            id: "total",
            header: t("crm.field.total"),
            sort: "total",
            align: "right" as const,
            render: (r: ShipmentListRow) => formatMoney(r.total),
          },
        ]
      : []),
  ];
  const sortedColumn = columns.find((column) => column.sort === sort.field);
  const sortText = t(
    sort.direction === "asc" ? "operations.list.sortAsc" : "operations.list.sortDesc",
    {
      column: sortedColumn?.header ?? field("plannedPickup"),
    },
  );
  const onSort = (column: string) =>
    setParams({
      [SORT_KEY]: `${column},${sort.field === column && sort.direction === "asc" ? "desc" : "asc"}`,
      [PAGE_KEY]: null,
    });
  const titleId = "sefer-listesi-baslik";
  const empty = listEmpty({
    title: t("operations.lists.shipments.empty"),
    description: t("operations.lists.shipments.emptyHint"),
    action: canDispatch ? (
      <Button variant="contained" onClick={() => setAdding(true)}>
        {t("operations.action.newShipment")}
      </Button>
    ) : undefined,
  });
  const rows = shipments.data?.content ?? [];
  const colSpan = columns.length + 3;

  return (
    <>
      {/* P5-F2b (T3): sayfa başlığı + kırıntı → süzgeç kutusu → tablo kutusu (05 §5). */}
      <PageHeader
        title={t("operations.tabs.shipments")}
        module={t("nav.operations")}
        trail={[{ label: t("operations.tabs.shipments") }]}
        actions={
          canDispatch && (
            <Button variant="contained" onClick={() => setAdding(true)}>
              {t("operations.action.newShipment")}
            </Button>
          )
        }
      />
      <Stack spacing={2}>
        <SectionBox title={t("operations.lists.filterTitle")}>
          <Stack spacing={1.5} sx={FILTER_BOX_SX}>
            {statusFilter && (
              <Box>
                <Chip
                  color="primary"
                  label={t("operations.lists.shipments.status", {
                    status: t(`operations.status.${statusFilter}`),
                  })}
                />
                <Button
                  size="small"
                  sx={{ ml: 1 }}
                  aria-label={t("operations.lists.shipments.removeStatus", {
                    status: t(`operations.status.${statusFilter}`),
                  })}
                  onClick={() => setParams({ [STATUS_KEY]: null, [PAGE_KEY]: null })}
                >
                  {t("common.filters.clear")}
                </Button>
              </Box>
            )}
            <FacetFilterBar
              id="sefer-suzgec"
              config={config}
              toolbarStart={
                <>
                  <TextField
                    id="sefer-ara"
                    size="small"
                    label={t("operations.lists.search")}
                    placeholder={t("operations.lists.shipments.searchHint")}
                    title={t("operations.lists.shipments.searchHint")}
                    value={search.get(SEARCH_KEY) ?? ""}
                    onChange={(event) =>
                      setParams({ [SEARCH_KEY]: event.target.value, [PAGE_KEY]: null }, true)
                    }
                    slotProps={{ inputLabel: { shrink: true }, htmlInput: { spellCheck: false } }}
                    sx={{ width: { xs: "100%", sm: 260 } }}
                  />
                  <TextField
                    id="sefer-fatura-durumu"
                    select
                    size="small"
                    label={t("bulkInvoice.invoiceStatus.filter")}
                    value={invoiceFilter ?? ""}
                    onChange={(event) =>
                      setParams({
                        [INVOICE_KEY]: event.target.value
                          ? INVOICE_URL[event.target.value as InvoiceState]
                          : null,
                      })
                    }
                    slotProps={{ inputLabel: { shrink: true }, select: { displayEmpty: true } }}
                    sx={{ width: { xs: "100%", sm: 260 } }}
                  >
                    <MenuItem value="">{t("bulkInvoice.invoiceStatus.all")}</MenuItem>
                    {INVOICE_STATES.map((state) => (
                      <MenuItem key={state} value={state}>
                        {t(`bulkInvoice.invoiceStatus.${state}`)}
                      </MenuItem>
                    ))}
                  </TextField>
                </>
              }
              toolbarEnd={
                <ExportButtons
                  path="/shipment/shipments/export"
                  params={exportParams}
                  fileBase="sefer-listesi"
                />
              }
              queryKey={["shipment", "list", statusFilter, invoiceFilter]}
              fetchFacets={fetchFacets}
            />
          </Stack>
        </SectionBox>
        {move.isError && <ErrorState error={move.error} />}
        <QueryState isPending={shipments.isPending} error={shipments.error} />
        {shipments.data && (
          <SectionBox disablePadding>
            <Typography id={titleId} component="h2" sx={visuallyHidden}>
              {t("operations.tabs.shipments")}
            </Typography>
            <Box role="status" sx={visuallyHidden}>
              {t("operations.list.summary", {
                count: shipments.data.totalElements,
                sort: sortText,
              })}
            </Box>
            {/* position: relative: başlıktaki gizli metinler (visuallyHidden, position: absolute) konumlu
              atayı kaydırma kabında bulur; yoksa geniş tabloda <body>'ye göre konumlanıp sayfayı yatay
              taşırıyordu (/operations @ 1440 px, 145 px). */}
            <TableContainer
              role="region"
              aria-labelledby={titleId}
              tabIndex={0}
              sx={{ position: "relative" }}
            >
              <Table size="small" aria-labelledby={titleId}>
                <TableHead>
                  <TableRow sx={{ "& th": { whiteSpace: "nowrap" } }}>
                    <TableCell data-column-id="expand" padding="checkbox">
                      <Box component="span" sx={visuallyHidden}>
                        {t("operations.list.details")}
                      </Box>
                    </TableCell>
                    {columns.map((column) => (
                      <TableCell
                        key={column.id}
                        align={column.align}
                        data-column-id={column.id}
                        sortDirection={column.sort === sort.field ? sort.direction : false}
                      >
                        {column.sort ? (
                          <TableSortLabel
                            active={column.sort === sort.field}
                            direction={column.sort === sort.field ? sort.direction : "asc"}
                            onClick={() => onSort(column.sort!)}
                          >
                            {column.header}
                          </TableSortLabel>
                        ) : (
                          column.header
                        )}
                      </TableCell>
                    ))}
                    <TableCell data-column-id="nextStep">{t("operations.list.nextStep")}</TableCell>
                    <TableCell data-column-id="actions">
                      <Box component="span" sx={visuallyHidden}>
                        {t("common.actions")}
                      </Box>
                    </TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {rows.length === 0 && (
                    <TableRow>
                      <TableCell colSpan={colSpan}>
                        <EmptyState
                          dense
                          title={empty.title ?? ""}
                          description={empty.description}
                          action={empty.action}
                        />
                      </TableCell>
                    </TableRow>
                  )}
                  {rows.flatMap((row) => {
                    const open = expanded.has(row.id);
                    const main = (
                      <TableRow
                        key={row.id}
                        hover
                        selected={drawer.shipmentId === row.id}
                        onClick={() => drawer.open(row.id, "genel")}
                        sx={{ cursor: "pointer" }}
                      >
                        <TableCell padding="checkbox" onClick={stop}>
                          <IconButton
                            size="small"
                            aria-expanded={open}
                            aria-controls={`sefer-ayrinti-${row.id}`}
                            aria-label={t(
                              open ? "operations.list.collapse" : "operations.list.expand",
                              {
                                number: row.number,
                              },
                            )}
                            onClick={() => toggleExpanded(row.id)}
                          >
                            {open ? (
                              <KeyboardArrowDownIcon fontSize="small" aria-hidden />
                            ) : (
                              <KeyboardArrowRightIcon fontSize="small" aria-hidden />
                            )}
                          </IconButton>
                        </TableCell>
                        {columns.map((column) => (
                          <TableCell
                            key={column.id}
                            align={column.align}
                            sx={column.nowrap ? { whiteSpace: "nowrap" } : undefined}
                          >
                            {column.render(row)}
                          </TableCell>
                        ))}
                        <TableCell onClick={stop} sx={{ whiteSpace: "nowrap" }}>
                          {canDispatch && (
                            <StepButton
                              row={row}
                              pending={move.isPending}
                              onStep={(step) => onStep(row, step)}
                            />
                          )}
                        </TableCell>
                        <TableCell onClick={stop}>
                          <RowMenu
                            row={row}
                            canDispatch={canDispatch}
                            canInvoice={canInvoice}
                            onDrawer={(tab) => drawer.open(row.id, tab)}
                            onCancel={(mode) => setCancelling({ row, mode })}
                            onAddExpense={() => setExpenseFor(row)}
                          />
                        </TableCell>
                      </TableRow>
                    );
                    if (!open) {
                      return [main];
                    }
                    return [
                      main,
                      <TableRow key={`${row.id}-ayrinti`} id={`sefer-ayrinti-${row.id}`}>
                        <TableCell colSpan={colSpan}>
                          <ShipmentExpansion id={row.id} />
                        </TableCell>
                      </TableRow>,
                    ];
                  })}
                </TableBody>
                {shipments.data.totals && (
                  <TotalsRow totals={shipments.data.totals} colSpan={colSpan} />
                )}
              </Table>
            </TableContainer>
            <TablePagination
              component="div"
              count={shipments.data.totalElements}
              page={page}
              rowsPerPage={size}
              rowsPerPageOptions={SIZES}
              onPageChange={(_, next) => setParams({ [PAGE_KEY]: next > 0 ? String(next) : null })}
              onRowsPerPageChange={(event) =>
                setParams({ [SIZE_KEY]: event.target.value, [PAGE_KEY]: null })
              }
            />
          </SectionBox>
        )}
      </Stack>
      {adding && (
        <NewShipmentDialog
          onClose={() => setAdding(false)}
          onCreated={(id, tab) => {
            setAdding(false);
            drawer.open(id, tab);
          }}
        />
      )}
      {confirming && (
        <Dialog open onClose={() => setConfirming(null)} aria-labelledby="step-confirm-title">
          <DialogTitle id="step-confirm-title">
            {confirming.row.number} · {t(`operations.action.to.${confirming.step.target}`)}
          </DialogTitle>
          <DialogContent>
            <DialogContentText>
              {t("operations.list.confirmStep", {
                number: confirming.row.number,
                step: t(`operations.action.to.${confirming.step.target}`),
              })}
            </DialogContentText>
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setConfirming(null)}>{t("common.cancel")}</Button>
            <Button
              variant="contained"
              disabled={move.isPending}
              onClick={() => {
                move.mutate({ id: confirming.row.id, status: confirming.step.target });
                setConfirming(null);
              }}
            >
              {t(`operations.action.to.${confirming.step.target}`)}
            </Button>
          </DialogActions>
        </Dialog>
      )}
      <ShipmentDrawer />
      {expenseFor && (
        <OfficeExpenseDialog
          preset={{
            shipmentId: expenseFor.id,
            shipmentLabel: `${expenseFor.number} · ${expenseFor.origin} → ${expenseFor.destination}`,
            driverNames: expenseFor.driverNames ?? [],
          }}
          onClose={() => setExpenseFor(null)}
          onSaved={() => void client.invalidateQueries({ queryKey: ["shipment"] })}
        />
      )}
      {cancelling && (
        <CancelShipmentDialog
          shipment={cancelling.row}
          mode={cancelling.mode}
          onClose={() => setCancelling(null)}
        />
      )}
    </>
  );
}
