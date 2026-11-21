import {
  Alert,
  Box,
  Button,
  Checkbox,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControlLabel,
  MenuItem,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { formatAmount, formatMoney, QueryState, today } from "../finance/common";
import { useShipmentOptions } from "./common";
import { CancelWithCostsRequest, NextStep, ShipmentStatus, TripCost } from "./types";

/** İptal diyaloğunun ihtiyaç duyduğu sefer alanları (liste satırı ya da sefer detayı). */
export type CancelTarget = {
  id: string;
  number: string;
  status: ShipmentStatus;
  nextSteps: NextStep[];
  /** İptal bedeli bu para biriminde kesilir (seferin para birimi). */
  net: { currency: string };
};

export type CancelMode = "costs" | "status";

const REASON_MAX = 500;
const TRY = "TRY";

/**
 * Hangi iptal akışı açılır: kısmi bedelle iptal (`CANCEL_WITH_COSTS`, fatura izni) durum ucundaki
 * yalın iptalin üst kümesidir; izin ve sıradaki adıma göre seçilir. İkisi de yoksa null.
 */
export function cancelModeOf(
  steps: NextStep[],
  canDispatch: boolean,
  canInvoice: boolean,
): CancelMode | null {
  const withCosts = steps.find((step) => step.action === "CANCEL_WITH_COSTS");
  if (canInvoice && withCosts?.allowed) {
    return "costs";
  }
  const plain = steps.find((step) => step.action === "STATUS" && step.target === "CANCELLED");
  if (canDispatch && plain?.allowed) {
    return "status";
  }
  return null;
}

/** Sefer iptal edilebilir durumda mı (iptal adımı var mı); menüde pasif satır için. */
export function hasCancelStep(steps: NextStep[]) {
  return steps.some((step) => step.target === "CANCELLED");
}

/** Cariye bağlı açık gider: kullanıcı onaylar ya da reddeder (sunucu `isOpenAccountCost`). */
export function isResolvable(cost: TripCost) {
  return cost.accountId !== null && cost.status === "OPEN" && cost.postedAt === null;
}

/** Değişmeyen ama zarara sayılan gider (işlenmiş, araç giderine bağlı ya da carisiz açık). */
export function isLocked(cost: TripCost) {
  return cost.status !== "REVERSED" && !isResolvable(cost);
}

/** "1.234,56" ve "1234.56" girişlerini sayıya çevirir; boş null, geçersiz NaN. */
export function parseNet(value: string): number | null {
  const text = value.trim().replace(/\s/g, "");
  if (text === "") {
    return null;
  }
  const normalized = text.includes(",") ? text.replace(/\./g, "").replace(",", ".") : text;
  return /^\d+(\.\d{1,4})?$/.test(normalized) ? Number(normalized) : Number.NaN;
}

export type CostDecision = {
  approved: boolean;
  /** Gerçekleşen net tutar (kullanıcı metni); kayıtlı tutardan farklıysa sunucuya gider. */
  amount: string;
};

export type FeeInput = {
  enabled: boolean;
  net: string;
  taxRateId: string;
  date: string;
  dueDate: string;
};

/** Düzeltilmiş net tutarın TL karşılığı: kayıtlı kurla orantılı (sunucu aynı kurla çevirir). */
export function costTl(cost: TripCost, amount: number | null) {
  const original = Number(cost.money.amount);
  if (amount === null || original === 0) {
    return cost.tlAmount;
  }
  return (cost.tlAmount * amount) / original;
}

function decisionAmount(decision: CostDecision | undefined) {
  const parsed = parseNet(decision?.amount ?? "");
  return parsed === null || Number.isNaN(parsed) ? null : parsed;
}

/**
 * Ekrandaki zarar özeti (TL): değişmeyen giderler + onaylanan giderler (düzeltilmiş) − TL iptal
 * bedeli. Döviz iptal bedeli kesim günü kuruyla düşüleceğinden burada katılmaz (`feeExcluded`).
 */
export function cancellationLoss(
  costs: TripCost[],
  decisions: Record<string, CostDecision>,
  fee: FeeInput,
  currency: string,
) {
  let total = 0;
  for (const cost of costs) {
    if (isLocked(cost)) {
      total += cost.tlAmount;
    } else if (isResolvable(cost) && decisions[cost.id]?.approved !== false) {
      total += costTl(cost, decisionAmount(decisions[cost.id]));
    }
  }
  const feeNet = fee.enabled ? parseNet(fee.net) : null;
  const usableFee = feeNet !== null && !Number.isNaN(feeNet) ? feeNet : 0;
  const feeExcluded = usableFee > 0 && currency !== TRY;
  if (!feeExcluded) {
    total -= usableFee;
  }
  return { loss: Math.round(total * 100) / 100, feeExcluded };
}

/** Sunucu gövdesi: değişmeyen tutar gönderilmez; reddedilen gider `discardedCostIds`'e. */
export function buildCancelBody(input: {
  reason: string;
  date: string;
  dueDate: string;
  costs: TripCost[];
  decisions: Record<string, CostDecision>;
  fee: FeeInput;
}): CancelWithCostsRequest {
  const approvedCosts: CancelWithCostsRequest["approvedCosts"] = [];
  const discardedCostIds: string[] = [];
  for (const cost of input.costs.filter(isResolvable)) {
    const decision = input.decisions[cost.id];
    if (decision?.approved === false) {
      discardedCostIds.push(cost.id);
      continue;
    }
    const amount = decisionAmount(decision);
    approvedCosts.push(
      amount === null || amount === Number(cost.money.amount)
        ? { costId: cost.id }
        : { costId: cost.id, amount },
    );
  }
  const body: CancelWithCostsRequest = {
    reason: input.reason.trim(),
    date: input.date,
    dueDate: input.dueDate,
    approvedCosts,
    discardedCostIds,
  };
  const feeNet = input.fee.enabled ? parseNet(input.fee.net) : null;
  if (feeNet !== null && !Number.isNaN(feeNet)) {
    body.fee = {
      net: feeNet,
      taxRateId: input.fee.taxRateId,
      date: input.fee.date,
      dueDate: input.fee.dueDate,
    };
  }
  return body;
}

type Errors = Partial<Record<string, string>>;

/**
 * Sefer iptali (P4-UI2a, D-15, karar 41). "costs" akışında cariye bağlı açık giderler onaylanır
 * (tutar düzeltilebilir) ya da reddedilir; işlenmiş giderler salt okunur; isteğe bağlı müşteri
 * iptal bedeli faturası; zarar özeti. "status" akışı yalnız nedenle durum ucunu çağırır.
 */
export function CancelShipmentDialog({
  shipment,
  mode,
  onClose,
  onDone,
}: {
  shipment: CancelTarget;
  mode: CancelMode;
  onClose: () => void;
  onDone?: () => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const titleId = useId();
  const withCosts = mode === "costs";
  const currency = shipment.net.currency;
  const [reason, setReason] = useState("");
  const [date, setDate] = useState(today());
  const [dueDate, setDueDate] = useState(today());
  const [decisions, setDecisions] = useState<Record<string, CostDecision>>({});
  const [fee, setFee] = useState<FeeInput>({
    enabled: false,
    net: "",
    taxRateId: "",
    date: today(),
    dueDate: today(),
  });
  const [errors, setErrors] = useState<Errors>({});

  const costs = useQuery({
    queryKey: ["shipment", "costs", shipment.id],
    queryFn: () => apiGet<TripCost[]>(`/shipment/shipments/${shipment.id}/costs`),
    enabled: withCosts,
  });
  const options = useShipmentOptions();
  const taxRates = withCosts ? (options.data?.taxRates ?? []) : [];

  const all = costs.data ?? [];
  const resolvable = all.filter(isResolvable);
  const locked = all.filter(isLocked);
  const decisionOf = (cost: TripCost): CostDecision =>
    decisions[cost.id] ?? { approved: true, amount: cost.money.amount };
  const setDecision = (cost: TripCost, patch: Partial<CostDecision>) =>
    setDecisions((current) => ({ ...current, [cost.id]: { ...decisionOf(cost), ...patch } }));

  const save = useMutation({
    mutationFn: () =>
      withCosts
        ? apiRequest(
            "POST",
            `/shipment/shipments/${shipment.id}/cancel-with-costs`,
            buildCancelBody({ reason, date, dueDate, costs: all, decisions, fee }),
          )
        : apiRequest("POST", `/shipment/shipments/${shipment.id}/status`, {
            status: "CANCELLED",
            message: reason.trim(),
          }),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ["shipment"] });
      onDone?.();
      onClose();
    },
  });

  const validate = (): Errors => {
    const found: Errors = {};
    const required = t("common.required");
    if (reason.trim() === "") {
      found.reason = required;
    } else if (reason.trim().length > REASON_MAX) {
      found.reason = t("operations.cancelDialog.reasonTooLong", { max: REASON_MAX });
    }
    if (!withCosts) {
      return found;
    }
    if (!date) found.date = required;
    if (!dueDate) found.dueDate = required;
    if (date && dueDate && dueDate < date) found.dueDate = t("operations.cancelDialog.dueBefore");
    for (const cost of resolvable) {
      const decision = decisionOf(cost);
      const amount = parseNet(decision.amount);
      if (decision.approved && (amount === null || Number.isNaN(amount) || amount <= 0)) {
        found[`cost-${cost.id}`] = t("operations.cancelDialog.amountInvalid");
      }
    }
    if (fee.enabled) {
      const net = parseNet(fee.net);
      if (net === null || Number.isNaN(net) || net <= 0) {
        found.feeNet = t("operations.cancelDialog.amountInvalid");
      }
      if (!fee.taxRateId) found.feeTax = required;
      if (!fee.date) found.feeDate = required;
      if (!fee.dueDate) found.feeDue = required;
      if (fee.date && fee.dueDate && fee.dueDate < fee.date) {
        found.feeDue = t("operations.cancelDialog.dueBefore");
      }
    }
    return found;
  };

  const submit = (event: FormEvent) => {
    event.preventDefault();
    const found = validate();
    setErrors(found);
    if (Object.keys(found).length === 0) {
      save.mutate();
    }
  };

  const costName = (cost: TripCost) =>
    [t(`operations.costKind.${cost.kind}`), cost.accountName].filter(Boolean).join(" · ");
  const summary = withCosts && costs.data ? cancellationLoss(all, decisions, fee, currency) : null;
  const dateProps = { slotProps: { inputLabel: { shrink: true } } };

  return (
    <Dialog
      open
      fullWidth
      maxWidth={withCosts ? "md" : "sm"}
      onClose={onClose}
      aria-labelledby={titleId}
    >
      <form noValidate onSubmit={submit}>
        <DialogTitle id={titleId}>
          {`${shipment.number} · ${t("operations.action.cancel")}`}
        </DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            {save.isError && <ErrorState error={save.error} />}
            <TextField
              id="iptal-neden"
              required
              multiline
              minRows={2}
              label={t("operations.cancelDialog.reason")}
              value={reason}
              onChange={(event) => setReason(event.target.value)}
              error={Boolean(errors.reason)}
              helperText={errors.reason ?? t("operations.notice.cancelReason")}
              slotProps={{ htmlInput: { maxLength: REASON_MAX } }}
            />
            {withCosts && (
              <>
                <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                  <TextField
                    type="date"
                    required
                    label={t("operations.cancelDialog.date")}
                    value={date}
                    onChange={(event) => setDate(event.target.value)}
                    error={Boolean(errors.date)}
                    helperText={errors.date ?? t("operations.cancelDialog.dateHelp")}
                    {...dateProps}
                  />
                  <TextField
                    type="date"
                    required
                    label={t("operations.cancelDialog.dueDate")}
                    value={dueDate}
                    onChange={(event) => setDueDate(event.target.value)}
                    error={Boolean(errors.dueDate)}
                    helperText={errors.dueDate}
                    {...dateProps}
                  />
                </Stack>
                <QueryState isPending={costs.isPending} error={costs.error} />
                {costs.data && (
                  <Box>
                    <Typography component="h3" variant="subtitle2" sx={{ fontWeight: 600 }}>
                      {t("operations.cancelDialog.openCosts")}
                    </Typography>
                    {resolvable.length === 0 ? (
                      <Typography variant="body2">
                        {t("operations.cancelDialog.noOpenCosts")}
                      </Typography>
                    ) : (
                      <TableContainer>
                        <Table size="small" aria-label={t("operations.cancelDialog.openCosts")}>
                          <TableHead>
                            <TableRow>
                              <TableCell data-column-id="approve" padding="checkbox">
                                {t("operations.cancelDialog.approve")}
                              </TableCell>
                              <TableCell data-column-id="cost">
                                {t("operations.cancelDialog.cost")}
                              </TableCell>
                              <TableCell data-column-id="recorded" align="right">
                                {t("operations.cancelDialog.recorded")}
                              </TableCell>
                              <TableCell data-column-id="actual" align="right">
                                {t("operations.cancelDialog.actual")}
                              </TableCell>
                            </TableRow>
                          </TableHead>
                          <TableBody>
                            {resolvable.map((cost) => {
                              const decision = decisionOf(cost);
                              const name = costName(cost);
                              const error = errors[`cost-${cost.id}`];
                              return (
                                <TableRow key={cost.id}>
                                  <TableCell padding="checkbox">
                                    <Checkbox
                                      checked={decision.approved}
                                      onChange={(event) =>
                                        setDecision(cost, { approved: event.target.checked })
                                      }
                                      slotProps={{
                                        input: {
                                          "aria-label": t("operations.cancelDialog.approveCost", {
                                            name,
                                          }),
                                        },
                                      }}
                                    />
                                  </TableCell>
                                  <TableCell>
                                    {name}
                                    {cost.description && (
                                      <Typography
                                        variant="caption"
                                        component="div"
                                        color="text.secondary"
                                      >
                                        {cost.description}
                                      </Typography>
                                    )}
                                    {!decision.approved && (
                                      <Typography variant="caption" component="div" color="error">
                                        {t("operations.cancelDialog.discarded")}
                                      </Typography>
                                    )}
                                  </TableCell>
                                  <TableCell align="right">{formatMoney(cost.money)}</TableCell>
                                  <TableCell align="right">
                                    <TextField
                                      size="small"
                                      disabled={!decision.approved}
                                      value={decision.amount}
                                      onChange={(event) =>
                                        setDecision(cost, { amount: event.target.value })
                                      }
                                      error={Boolean(error)}
                                      helperText={error}
                                      slotProps={{
                                        htmlInput: {
                                          inputMode: "decimal",
                                          "aria-label": t("operations.cancelDialog.actualCost", {
                                            name,
                                          }),
                                        },
                                      }}
                                      sx={{ maxWidth: 160 }}
                                    />
                                  </TableCell>
                                </TableRow>
                              );
                            })}
                          </TableBody>
                        </Table>
                      </TableContainer>
                    )}
                  </Box>
                )}
                {locked.length > 0 && (
                  <Box>
                    <Typography component="h3" variant="subtitle2" sx={{ fontWeight: 600 }}>
                      {t("operations.cancelDialog.lockedCosts")}
                    </Typography>
                    <TableContainer>
                      <Table size="small" aria-label={t("operations.cancelDialog.lockedCosts")}>
                        <TableHead>
                          <TableRow>
                            <TableCell data-column-id="cost">
                              {t("operations.cancelDialog.cost")}
                            </TableCell>
                            <TableCell data-column-id="state">
                              {t("finance.field.status")}
                            </TableCell>
                            <TableCell data-column-id="recorded" align="right">
                              {t("operations.cancelDialog.recorded")}
                            </TableCell>
                          </TableRow>
                        </TableHead>
                        <TableBody>
                          {locked.map((cost) => (
                            <TableRow key={cost.id}>
                              <TableCell>{costName(cost)}</TableCell>
                              <TableCell>
                                <Chip
                                  size="small"
                                  variant="outlined"
                                  label={t(
                                    cost.vehicleExpenseId
                                      ? "operations.cancelDialog.vehicleExpense"
                                      : cost.status === "POSTED"
                                        ? "operations.cancelDialog.posted"
                                        : "operations.cancelDialog.noAccount",
                                  )}
                                />
                              </TableCell>
                              <TableCell align="right">{formatMoney(cost.money)}</TableCell>
                            </TableRow>
                          ))}
                        </TableBody>
                      </Table>
                    </TableContainer>
                  </Box>
                )}
                <FormControlLabel
                  control={
                    <Checkbox
                      checked={fee.enabled}
                      onChange={(event) => setFee({ ...fee, enabled: event.target.checked })}
                    />
                  }
                  label={t("operations.cancelDialog.fee")}
                />
                {fee.enabled && (
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2} useFlexGap>
                    <TextField
                      required
                      label={t("operations.cancelDialog.feeNet", { currency })}
                      value={fee.net}
                      onChange={(event) => setFee({ ...fee, net: event.target.value })}
                      error={Boolean(errors.feeNet)}
                      helperText={errors.feeNet}
                      slotProps={{ htmlInput: { inputMode: "decimal" } }}
                    />
                    <TextField
                      select
                      required
                      label={t("operations.cancelDialog.feeTax")}
                      value={fee.taxRateId}
                      onChange={(event) => setFee({ ...fee, taxRateId: event.target.value })}
                      error={Boolean(errors.feeTax)}
                      helperText={errors.feeTax}
                      sx={{ minWidth: 160 }}
                    >
                      {taxRates.map((rate) => (
                        <MenuItem key={rate.id} value={rate.id}>
                          {rate.label}
                        </MenuItem>
                      ))}
                    </TextField>
                    <TextField
                      type="date"
                      required
                      label={t("operations.cancelDialog.feeDate")}
                      value={fee.date}
                      onChange={(event) => setFee({ ...fee, date: event.target.value })}
                      error={Boolean(errors.feeDate)}
                      helperText={errors.feeDate}
                      {...dateProps}
                    />
                    <TextField
                      type="date"
                      required
                      label={t("operations.cancelDialog.feeDue")}
                      value={fee.dueDate}
                      onChange={(event) => setFee({ ...fee, dueDate: event.target.value })}
                      error={Boolean(errors.feeDue)}
                      helperText={errors.feeDue}
                      {...dateProps}
                    />
                  </Stack>
                )}
                {summary && (
                  <Alert severity={summary.loss > 0 ? "warning" : "info"} role="status">
                    {summary.loss >= 0
                      ? t("operations.cancelDialog.loss", { amount: formatAmount(summary.loss) })
                      : t("operations.cancelDialog.gain", {
                          amount: formatAmount(-summary.loss),
                        })}
                    {summary.feeExcluded && (
                      <div>{t("operations.cancelDialog.feeExcluded", { currency })}</div>
                    )}
                  </Alert>
                )}
              </>
            )}
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("common.cancel")}
          </Button>
          <Button
            type="submit"
            color="error"
            variant="contained"
            disabled={save.isPending || (withCosts && !costs.data)}
          >
            {t("operations.action.cancel")}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}
