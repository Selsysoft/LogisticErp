import DeleteOutlineIcon from "@mui/icons-material/DeleteOutline";
import EditOutlinedIcon from "@mui/icons-material/EditOutlined";
import RemoveCircleOutlineIcon from "@mui/icons-material/RemoveCircleOutline";
import {
  Alert,
  Box,
  Button,
  Chip,
  IconButton,
  Link,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableFooter,
  TableHead,
  TableRow,
  Typography,
} from "@mui/material";
import { type ReactNode, useId } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { SectionBox } from "../../../components/SectionBox";
import { TOKENS } from "../../../theme";
import { formatDate } from "../../finance/common";
import {
  FIXED_COST_RECONCILIATION_ROUTE,
  liters,
  money,
  plainNumber,
  signedLiters,
  signedMoney,
} from "./tourApi";
import type {
  TourSheet,
  TourSheetFixedShare,
  TourSheetFuelLine,
  TourSheetOutput,
  TourSheetPayableLine,
  VehicleTourEntitlement,
} from "./tourTypes";

const S = "tours";
const NUM_SX = { fontVariantNumeric: "tabular-nums", whiteSpace: "nowrap" } as const;
const FUEL_ORDER: Record<string, number> = { FUEL: 0, ADBLUE: 1, SHIP: 2 };

interface Col<T> {
  id: string;
  header: string;
  align?: "right";
  render: (row: T) => ReactNode;
}

/** Bölüm tablosu: yatayda kendi içinde kayar (390 px'te sayfa taşmaz), toplam satırı kalın. */
function SheetTable<T>({
  labelId,
  rows,
  columns,
  rowKey,
  total,
  empty,
}: {
  labelId: string;
  rows: T[];
  columns: Col<T>[];
  rowKey: (row: T, index: number) => string;
  total?: ReactNode[];
  empty?: string;
}) {
  if (rows.length === 0 && empty) {
    return (
      <Typography color="text.secondary" sx={{ px: 2, py: 1.5 }}>
        {empty}
      </Typography>
    );
  }
  return (
    <TableContainer>
      <Table size="small" aria-labelledby={labelId}>
        <TableHead>
          <TableRow>
            {columns.map((c) => (
              <TableCell key={c.id} align={c.align} data-column-id={c.id}>
                {c.header}
              </TableCell>
            ))}
          </TableRow>
        </TableHead>
        <TableBody>
          {rows.map((row, index) => (
            <TableRow key={rowKey(row, index)}>
              {columns.map((c) => (
                <TableCell key={c.id} align={c.align} sx={c.align ? NUM_SX : undefined}>
                  {c.render(row)}
                </TableCell>
              ))}
            </TableRow>
          ))}
        </TableBody>
        {total && (
          <TableFooter>
            <TableRow>
              {columns.map((c, index) => (
                <TableCell
                  key={c.id}
                  align={c.align}
                  sx={{ ...NUM_SX, fontWeight: 700, color: "text.primary" }}
                >
                  {total[index] ?? ""}
                </TableCell>
              ))}
            </TableRow>
          </TableFooter>
        )}
      </Table>
    </TableContainer>
  );
}

/** Etiket / değer satırları (mazot hesabı, yakıt kontrolü). */
function Facts({ rows }: { rows: { label: string; value: ReactNode; strong?: boolean }[] }) {
  return (
    <Box
      component="dl"
      sx={{
        m: 0,
        display: "grid",
        gridTemplateColumns: "minmax(0, 1fr) auto",
        columnGap: 2,
        rowGap: 0.75,
      }}
    >
      {rows.map((row) => (
        <Box key={row.label} sx={{ display: "contents" }}>
          <Typography component="dt" color="text.secondary">
            {row.label}
          </Typography>
          <Typography
            component="dd"
            sx={{ m: 0, textAlign: "right", fontWeight: row.strong ? 700 : 400, ...NUM_SX }}
          >
            {row.value}
          </Typography>
        </Box>
      ))}
    </Box>
  );
}

function Original({ amount, currency }: { amount: number | null; currency: string | null }) {
  return <>{money(amount, currency)}</>;
}

export function InputsSection({
  sheet,
  canEdit,
  locked,
  onAdd,
  onRemove,
}: {
  sheet: TourSheet;
  canEdit: boolean;
  locked: boolean;
  onAdd: () => void;
  onRemove: (shipmentId: string) => void;
}) {
  const { t } = useTranslation();
  const id = useId();
  const cur = sheet.displayCurrency;
  return (
    <SectionBox
      title={t(`${S}.inputs.title`)}
      titleId={id}
      tone="primary"
      disablePadding
      actions={
        canEdit ? (
          <Button size="small" variant="outlined" disabled={locked} onClick={onAdd}>
            {t(`${S}.inputs.add`)}
          </Button>
        ) : undefined
      }
    >
      <SheetTable
        labelId={id}
        rows={sheet.inputs}
        rowKey={(r) => r.shipmentId}
        empty={t(`${S}.inputs.empty`)}
        columns={[
          {
            id: "route",
            header: t(`${S}.inputs.route`),
            render: (r) => (
              <Stack>
                <span>{r.route ?? "—"}</span>
                <Typography variant="caption" color="text.secondary">
                  {r.number}
                  {r.date ? ` · ${formatDate(r.date)}` : ""}
                </Typography>
              </Stack>
            ),
          },
          {
            id: "customer",
            header: t(`${S}.inputs.customer`),
            render: (r) => r.customerName ?? "—",
          },
          {
            id: "state",
            header: "",
            render: (r) => (
              <Chip
                size="small"
                variant="outlined"
                label={r.invoiced ? t(`${S}.inputs.invoiced`) : t(`${S}.inputs.estimated`)}
              />
            ),
          },
          {
            id: "amount",
            header: t(`${S}.inputs.amount`),
            align: "right",
            render: (r) => (
              <Stack>
                <span>{money(r.amount, cur)}</span>
                {r.originalCurrency && r.originalCurrency !== cur && (
                  <Typography variant="caption" color="text.secondary">
                    <Original amount={r.originalAmount} currency={r.originalCurrency} />
                  </Typography>
                )}
              </Stack>
            ),
          },
          ...(canEdit
            ? [
                {
                  id: "remove",
                  header: "",
                  render: (r: TourSheet["inputs"][number]) => (
                    <IconButton
                      size="small"
                      disabled={locked}
                      aria-label={t(`${S}.inputs.remove`, { number: r.number })}
                      onClick={() => onRemove(r.shipmentId)}
                    >
                      <RemoveCircleOutlineIcon fontSize="small" aria-hidden />
                    </IconButton>
                  ),
                },
              ]
            : []),
        ]}
        total={[t(`${S}.inputs.total`), "", "", money(sheet.inputsTotal, cur)]}
      />
    </SectionBox>
  );
}

export function OutputsSection({
  sheet,
  entitlements,
  canEditFinance,
  locked,
  onAdd,
  onEdit,
  onDelete,
}: {
  sheet: TourSheet;
  entitlements: VehicleTourEntitlement[];
  canEditFinance: boolean;
  locked: boolean;
  onAdd: () => void;
  onEdit: (entitlement: VehicleTourEntitlement) => void;
  onDelete: (entitlement: VehicleTourEntitlement) => void;
}) {
  const { t } = useTranslation();
  const id = useId();
  const detailId = useId();
  const cur = sheet.displayCurrency;
  const expenses = sheet.outputs.filter((o) => o.source === "DRIVER_EXPENSE");
  const others = sheet.outputs.filter((o) => o.source !== "DRIVER_EXPENSE");
  const expenseSum = expenses.some((o) => o.amount !== null)
    ? expenses.reduce((sum, o) => sum + (o.amount ?? 0), 0)
    : null;
  type Row = { key: string; label: ReactNode; amount: number | null; output?: TourSheetOutput };
  const entitlementOf = (o?: TourSheetOutput) =>
    o?.source === "ENTITLEMENT" ? entitlements.find((e) => e.id === o.sourceId) : undefined;
  /** Hak ediş satırının adı sunucudaki `label` (T1 → "Sınır geçiş ücreti (T1)"), yoksa yerel ad. */
  const kindLabel = (entitlement: VehicleTourEntitlement) =>
    entitlement.label ?? t(`${S}.entitlementKind.${entitlement.kind}`);
  const rows: Row[] = [
    { key: "expenses", label: t(`${S}.outputs.expenses`), amount: expenseSum },
    ...others.map((o, index) => {
      const entitlement = entitlementOf(o);
      return {
        key: `${o.source}-${o.sourceId ?? index}`,
        label: entitlement
          ? kindLabel(entitlement)
          : o.source === "ENTITLEMENT" && o.kind
            ? (o.description ?? t(`${S}.entitlementKind.${o.kind}`, { defaultValue: o.kind }))
            : (o.description ?? t(`${S}.outputs.perDiem`)),
        amount: o.amount,
        output: o,
      };
    }),
  ];
  const share = (o: TourSheetOutput) => (
    <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: "wrap" }}>
      {o.customerShare ? (
        <Chip
          size="small"
          variant="outlined"
          label={`${t(`${S}.outputs.customerShare`)}: ${money(o.customerShare, cur)}`}
        />
      ) : null}
      {o.driverShare ? (
        <Chip
          size="small"
          variant="outlined"
          label={`${t(`${S}.outputs.driverShare`)}: ${money(o.driverShare, cur)}`}
        />
      ) : null}
    </Stack>
  );

  return (
    <SectionBox
      title={t(`${S}.outputs.title`)}
      titleId={id}
      tone="warning"
      disablePadding
      actions={
        canEditFinance ? (
          <Button size="small" variant="outlined" disabled={locked} onClick={onAdd}>
            {t(`${S}.outputs.addEntitlement`)}
          </Button>
        ) : undefined
      }
    >
      <SheetTable
        labelId={id}
        rows={rows}
        rowKey={(r) => r.key}
        columns={[
          {
            id: "label",
            header: t(`${S}.outputs.description`),
            render: (r) => (
              <Stack
                direction="row"
                spacing={1}
                useFlexGap
                sx={{ alignItems: "center", flexWrap: "wrap" }}
              >
                <span>{r.label}</span>
                {r.output?.paidByCompany && (
                  <Chip
                    size="small"
                    color="info"
                    variant="outlined"
                    label={t(`${S}.outputs.paidByCompany`)}
                  />
                )}
              </Stack>
            ),
          },
          {
            id: "amount",
            header: t(`${S}.outputs.amount`),
            align: "right",
            render: (r) => money(r.amount, cur),
          },
          ...(canEditFinance
            ? [
                {
                  id: "actions",
                  header: "",
                  render: (r: Row) => {
                    const entitlement = entitlementOf(r.output);
                    if (!entitlement) return null;
                    const kind = kindLabel(entitlement);
                    return (
                      <Stack direction="row" spacing={0.5}>
                        <IconButton
                          size="small"
                          disabled={locked}
                          aria-label={t(`${S}.outputs.editEntitlement`, { kind })}
                          onClick={() => onEdit(entitlement)}
                        >
                          <EditOutlinedIcon fontSize="small" aria-hidden />
                        </IconButton>
                        <IconButton
                          size="small"
                          disabled={locked}
                          aria-label={t(`${S}.outputs.deleteEntitlement`, { kind })}
                          onClick={() => onDelete(entitlement)}
                        >
                          <DeleteOutlineIcon fontSize="small" aria-hidden />
                        </IconButton>
                      </Stack>
                    );
                  },
                },
              ]
            : []),
        ]}
        total={[t(`${S}.outputs.total`), money(sheet.outputsTotal, cur)]}
      />
      {sheet.outputsRecovered ? (
        <Typography variant="body2" color="text.secondary" sx={{ px: 2, py: 1 }}>
          {`${t(`${S}.outputs.recovered`)}: ${money(sheet.outputsRecovered, cur)}`}
        </Typography>
      ) : null}
      <Typography
        id={detailId}
        component="h3"
        variant="subtitle2"
        sx={{ px: 2, pt: 2, pb: 1, borderTop: 1, borderColor: "divider" }}
      >
        {t(`${S}.outputs.expenseDetail`)}
      </Typography>
      <SheetTable
        labelId={detailId}
        rows={expenses}
        rowKey={(r, index) => r.sourceId ?? String(index)}
        empty={t(`${S}.outputs.noExpenses`)}
        columns={[
          {
            id: "date",
            header: t(`${S}.outputs.date`),
            render: (r) => (r.date ? formatDate(r.date) : "—"),
          },
          {
            id: "description",
            header: t(`${S}.outputs.description`),
            render: (r) => (
              <Stack spacing={0.5}>
                <span>{r.description ?? r.kind ?? "—"}</span>
                {share(r)}
              </Stack>
            ),
          },
          {
            id: "original",
            header: t(`${S}.outputs.original`),
            align: "right",
            render: (r) => <Original amount={r.originalAmount} currency={r.originalCurrency} />,
          },
          {
            id: "amount",
            header: t(`${S}.outputs.amount`),
            align: "right",
            render: (r) => money(r.amount, cur),
          },
        ]}
      />
    </SectionBox>
  );
}

export function TankSection({ sheet }: { sheet: TourSheet }) {
  const { t } = useTranslation();
  const { tank } = sheet;
  const cur = sheet.displayCurrency;
  const diff =
    tank.startLiters !== null && tank.endLiters !== null ? tank.endLiters - tank.startLiters : null;
  const adj = tank.adjustment;
  const effect = adj === null ? null : adj > 0 ? "plus" : adj < 0 ? "minus" : ("zero" as const);
  return (
    <SectionBox title={t(`${S}.tank.title`)} tone="info">
      <Facts
        rows={[
          { label: t(`${S}.tank.start`), value: liters(tank.startLiters) },
          { label: t(`${S}.tank.end`), value: liters(tank.endLiters) },
          { label: t(`${S}.tank.diff`), value: signedLiters(diff), strong: true },
          {
            label: t(`${S}.tank.price`),
            value: tank.price === null ? "—" : `${money(tank.price, cur)} / L`,
          },
          {
            label: t(`${S}.tank.source`),
            value: t(`${S}.tank.priceSource.${tank.priceSource ?? "NONE"}`),
          },
          {
            label: t(`${S}.tank.adjustment`),
            strong: true,
            value: (
              <Stack component="span" sx={{ alignItems: "flex-end" }}>
                <Box
                  component="span"
                  sx={{
                    color:
                      effect === "plus"
                        ? "success.main"
                        : effect === "minus"
                          ? "error.main"
                          : "text.primary",
                  }}
                >
                  {signedMoney(adj, cur)}
                </Box>
                {effect && (
                  <Typography component="span" variant="caption" color="text.secondary">
                    {t(`${S}.tank.${effect}`)}
                  </Typography>
                )}
              </Stack>
            ),
          },
        ]}
      />
    </SectionBox>
  );
}

/**
 * Sabit paylar (K12b): dağıtım yöntemi (tur başına aylık pay / günlük oran) ve günlük oranda tur
 * günü (dinlenme dahil) ile tanım başına gün; kapalı turda kapanış anlık görüntüsü notu.
 */
export function FixedSection({ sheet, canManage }: { sheet: TourSheet; canManage: boolean }) {
  const { t } = useTranslation();
  const id = useId();
  const cur = sheet.displayCurrency;
  const daily = sheet.fixedAllocation === "DAILY_PRORATA";
  const withDays = daily || sheet.fixedShares.some((r) => r.days !== null && r.days !== undefined);
  const method = sheet.fixedAllocation
    ? t(`${S}.fixed.method.${sheet.fixedAllocation}`, { defaultValue: sheet.fixedAllocation })
    : null;
  return (
    <SectionBox
      title={t(`${S}.fixed.title`)}
      titleId={id}
      disablePadding
      actions={
        canManage ? (
          <Stack direction="row" spacing={2} useFlexGap sx={{ flexWrap: "wrap" }}>
            <Link component={RouterLink} to="/fleet/tours/fixed-costs" variant="body2">
              {t(`${S}.fixed.manage`)}
            </Link>
            <Link component={RouterLink} to={FIXED_COST_RECONCILIATION_ROUTE} variant="body2">
              {t(`${S}.reconciliation.link`)}
            </Link>
          </Stack>
        ) : undefined
      }
    >
      <Stack spacing={0.5} sx={{ px: 2, py: 1 }} data-testid="tur-sabit-yontem">
        {method && (
          <Typography variant="body2">
            {`${t(`${S}.fixed.methodLabel`)}: ${method}`}
            {daily && sheet.allocationDays !== null
              ? ` · ${t(`${S}.fixed.allocationDays`, { count: sheet.allocationDays })}`
              : ""}
          </Typography>
        )}
        {sheet.fixedFromSnapshot && (
          <Typography variant="body2" color="text.secondary">
            {t(`${S}.fixed.snapshot`)}
          </Typography>
        )}
      </Stack>
      <SheetTable
        labelId={id}
        rows={sheet.fixedShares}
        rowKey={(r, index) => r.definitionId ?? `${r.kind}-${index}`}
        empty={t(`${S}.fixed.empty`)}
        columns={[
          {
            id: "label",
            header: t(`${S}.fixed.label`),
            render: (r) =>
              r.definitionId === null
                ? t(`${S}.fixed.depreciation`)
                : (r.label ?? t(`${S}.fixedCost.kindLabel.${r.kind}`, { defaultValue: r.kind })),
          },
          {
            id: "period",
            header: t(`${S}.fixed.period`),
            render: (r) =>
              r.period
                ? t(`${S}.fixedCost.periodLabel.${r.period}`, { defaultValue: r.period })
                : "—",
          },
          {
            id: "original",
            header: t(`${S}.fixed.original`),
            align: "right",
            render: (r) => <Original amount={r.originalAmount} currency={r.originalCurrency} />,
          },
          ...(withDays
            ? [
                {
                  id: "days",
                  header: t(`${S}.fixed.days`),
                  align: "right" as const,
                  render: (r: TourSheetFixedShare) =>
                    r.days === null || r.days === undefined ? "—" : r.days,
                },
              ]
            : []),
          {
            id: "amount",
            header: t(`${S}.fixed.amount`),
            align: "right",
            render: (r) => money(r.amount, cur),
          },
        ]}
        total={[
          t(`${S}.fixed.total`),
          "",
          "",
          ...(withDays ? [""] : []),
          money(sheet.fixedTotal, cur),
        ]}
      />
    </SectionBox>
  );
}

export function FuelCardSection({ sheet }: { sheet: TourSheet }) {
  const { t } = useTranslation();
  const id = useId();
  const cur = sheet.displayCurrency;
  const rows = [...sheet.fuelCard].sort(
    (a, b) => (FUEL_ORDER[a.kind] ?? 9) - (FUEL_ORDER[b.kind] ?? 9),
  );
  return (
    <SectionBox title={t(`${S}.fuelCard.title`)} titleId={id} disablePadding>
      <SheetTable<TourSheetFuelLine>
        labelId={id}
        rows={rows}
        rowKey={(r, index) => r.sourceId ?? String(index)}
        empty={t(`${S}.fuelCard.empty`)}
        columns={[
          {
            id: "station",
            header: t(`${S}.fuelCard.station`),
            render: (r) => (
              <Stack spacing={0.5}>
                <span>{r.station ?? "—"}</span>
                <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: "wrap" }}>
                  {r.date && (
                    <Typography variant="caption" color="text.secondary">
                      {formatDate(r.date)}
                    </Typography>
                  )}
                  {r.abroad && (
                    <Chip size="small" variant="outlined" label={t(`${S}.fuelCard.abroad`)} />
                  )}
                  {r.paidByDriver && (
                    <Chip size="small" variant="outlined" label={t(`${S}.fuelCard.paidByDriver`)} />
                  )}
                </Stack>
              </Stack>
            ),
          },
          {
            id: "kind",
            header: t(`${S}.fuelCard.kind`),
            render: (r) => t(`${S}.fuelCard.kindLabel.${r.kind}`, { defaultValue: r.kind }),
          },
          {
            id: "liters",
            header: t(`${S}.fuelCard.liters`),
            align: "right",
            render: (r) => liters(r.liters),
          },
          {
            id: "amount",
            header: t(`${S}.fuelCard.amount`),
            align: "right",
            render: (r) => (
              <Stack>
                <span>{money(r.amount, cur)}</span>
                {r.originalCurrency && r.originalCurrency !== cur && (
                  <Typography variant="caption" color="text.secondary">
                    <Original amount={r.originalAmount} currency={r.originalCurrency} />
                  </Typography>
                )}
              </Stack>
            ),
          },
        ]}
        total={[
          t(`${S}.fuelCard.total`),
          "",
          liters(sheet.fuelCardLiters),
          money(sheet.fuelCardTotal, cur),
        ]}
      />
    </SectionBox>
  );
}

export function FuelCheckSection({
  sheet,
  canEditFinance,
  locked,
  onCharge,
  onReverse,
}: {
  sheet: TourSheet;
  canEditFinance: boolean;
  locked: boolean;
  onCharge: () => void;
  onReverse: () => void;
}) {
  const { t } = useTranslation();
  const c = sheet.fuelCheck;
  const cur = sheet.displayCurrency;
  const charged = c.chargedDeductionId !== null;
  const suggested = (c.shortageLiters ?? 0) > 0;
  const shortage = suggested || (c.manual && (c.manualLiters ?? 0) > 0);
  const suggestionLabel = (key: string) =>
    `${t(`${S}.fuelCheck.${key}`)} (${t(`${S}.fuelCheck.suggestion`)})`;
  let action: ReactNode = undefined;
  if (canEditFinance && charged) {
    action = (
      <Button size="small" color="error" variant="outlined" disabled={locked} onClick={onReverse}>
        {t(`${S}.fuelCheck.reverse`)}
      </Button>
    );
  } else if (canEditFinance) {
    // Açık takip verisinden ve depo ölçümünden elle de girilebilir: öneri yokken de kesilebilir.
    action = (
      <Button
        size="small"
        color="error"
        variant={shortage ? "contained" : "outlined"}
        disabled={locked}
        onClick={onCharge}
      >
        {t(`${S}.fuelCheck.charge`)}
      </Button>
    );
  }
  return (
    <SectionBox
      title={t(`${S}.fuelCheck.title`)}
      tone={shortage ? "danger" : "success"}
      actions={action}
    >
      <Stack spacing={1.5}>
        <Facts
          rows={[
            { label: t(`${S}.fuelCheck.purchased`), value: liters(c.purchased) },
            { label: t(`${S}.fuelCheck.consumed`), value: liters(c.consumed), strong: true },
            { label: suggestionLabel("telemetry"), value: liters(c.telemetryLiters) },
            { label: t(`${S}.fuelCheck.reefer`), value: liters(c.reeferLiters) },
            { label: t(`${S}.fuelCheck.heater`), value: liters(c.heaterLiters) },
            { label: t(`${S}.fuelCheck.expected`), value: liters(c.expected), strong: true },
            {
              label: `${t(`${S}.fuelCheck.tolerance`)} (${t(`${S}.fuelCheck.info`)})`,
              value: liters(c.toleranceLiters),
            },
            { label: suggestionLabel("shortageLiters"), value: liters(c.shortageLiters) },
            {
              label: suggestionLabel("shortagePrice"),
              value: c.shortagePrice === null ? "—" : `${money(c.shortagePrice, cur)} / L`,
            },
            { label: suggestionLabel("shortageAmount"), value: money(c.suggestedAmount, cur) },
            { label: t(`${S}.fuelCheck.per100`), value: plainNumber(c.litersPer100Km) },
          ]}
        />
        <Typography variant="body2" color="text.secondary">
          {t(`${S}.fuelCheck.toleranceInfo`)}
        </Typography>
        {c.manual && (
          <Box data-testid="tur-elle-acik">
            <Typography component="h3" variant="subtitle2" sx={{ mb: 0.5 }}>
              {t(`${S}.fuelCheck.manualTitle`)}
            </Typography>
            <Facts
              rows={[
                { label: t(`${S}.fuelCheck.manualLiters`), value: liters(c.manualLiters) },
                {
                  label: t(`${S}.fuelCheck.manualPrice`),
                  value:
                    c.manualPrice === null
                      ? "—"
                      : `${money(c.manualPrice, c.manualPriceCurrency ?? cur)} / L${
                          c.manualPriceCurrency &&
                          c.manualPriceCurrency !== cur &&
                          c.manualPriceDisplay !== null
                            ? ` (${money(c.manualPriceDisplay, cur)} / L)`
                            : ""
                        }`,
                },
              ]}
            />
          </Box>
        )}
        <Facts
          rows={[
            {
              label: t(`${S}.fuelCheck.effectiveAmount`),
              value: money(c.shortageAmount, cur),
              strong: true,
            },
          ]}
        />
        {charged && (
          <Chip
            color="warning"
            label={t(`${S}.fuelCheck.charged`, { amount: money(c.chargedAmount, cur) })}
            sx={{ alignSelf: "flex-start" }}
          />
        )}
        {!shortage && !charged && (
          <Typography variant="body2" color="text.secondary">
            {t(`${S}.fuelCheck.noShortage`)}
          </Typography>
        )}
      </Stack>
    </SectionBox>
  );
}

export function PayableSection({ sheet }: { sheet: TourSheet }) {
  const { t } = useTranslation();
  const plusId = useId();
  const minusId = useId();
  const cur = sheet.displayCurrency;
  const plus = sheet.payable.filter((p) => p.direction !== "DEDUCTION");
  const minus = sheet.payable.filter((p) => p.direction === "DEDUCTION");
  const columns = (negative: boolean): Col<TourSheetPayableLine>[] => [
    {
      id: "description",
      header: t(`${S}.outputs.description`),
      render: (r) => (
        <Stack spacing={0.25}>
          <Stack
            direction="row"
            spacing={0.5}
            useFlexGap
            sx={{ alignItems: "center", flexWrap: "wrap" }}
          >
            <span>
              {r.description ?? t(`${S}.payable.kind.${r.kind}`, { defaultValue: r.kind })}
            </span>
            {r.proposed && <Chip size="small" color="warning" label={t(`${S}.payable.proposed`)} />}
          </Stack>
          <Typography variant="caption" color="text.secondary">
            {t(`${S}.payable.kind.${r.kind}`, { defaultValue: r.kind })}
            {r.date ? ` · ${formatDate(r.date)}` : ""}
          </Typography>
        </Stack>
      ),
    },
    {
      id: "amount",
      header: t(`${S}.outputs.amount`),
      align: "right",
      render: (r) => signedMoney(r.amount === null ? null : negative ? -r.amount : r.amount, cur),
    },
  ];
  return (
    <SectionBox title={t(`${S}.payable.title`)} tone="success">
      <Stack spacing={2}>
        <Typography id={plusId} component="h3" variant="subtitle2">
          {t(`${S}.payable.entitlements`)}
        </Typography>
        <SheetTable
          labelId={plusId}
          rows={plus}
          rowKey={(r, index) => `${r.kind}-${r.sourceId ?? index}`}
          empty={t(`${S}.payable.empty`)}
          columns={columns(false)}
        />
        <Typography id={minusId} component="h3" variant="subtitle2">
          {t(`${S}.payable.deductions`)}
        </Typography>
        <SheetTable
          labelId={minusId}
          rows={minus}
          rowKey={(r, index) => `${r.kind}-${r.sourceId ?? index}`}
          empty={t(`${S}.payable.empty`)}
          columns={columns(true)}
        />
        <Stack
          data-testid="tur-odenecek"
          direction="row"
          sx={{
            justifyContent: "space-between",
            alignItems: "baseline",
            borderTop: 2,
            borderColor: "success.main",
            pt: 1,
          }}
        >
          <Typography sx={{ fontWeight: 700 }}>{t(`${S}.payable.total`)}</Typography>
          <Typography sx={{ fontWeight: 700, fontSize: TOKENS.font.boxTitle, ...NUM_SX }}>
            {money(sheet.payableTotal, cur)}
          </Typography>
        </Stack>
      </Stack>
    </SectionBox>
  );
}

export function WarningsSection({ sheet }: { sheet: TourSheet }) {
  const { t } = useTranslation();
  if (sheet.warnings.length === 0) return null;
  return (
    <SectionBox title={t(`${S}.warnings.title`)} tone="warning">
      <Stack spacing={1}>
        {sheet.warnings.map((w) => (
          <Alert key={`${w.code}-${w.message}`} severity="warning">
            {w.message}
          </Alert>
        ))}
      </Stack>
    </SectionBox>
  );
}
