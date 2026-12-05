import {
  Alert,
  Box,
  Button,
  Checkbox,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Divider,
  FormControl,
  FormControlLabel,
  FormLabel,
  Radio,
  RadioGroup,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQuery } from "@tanstack/react-query";
import { ChangeEvent, FormEvent, useId, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { ApiError, apiGet, apiRequest, apiUpload } from "../../../api/client";
import { visuallyHidden } from "../../../components/a11y";
import { DateField, formatDisplayDate } from "../../../components/DateField";
import { ErrorState } from "../../../components/ErrorState";
import { newIdempotencyKey } from "../../finance/accountApi";
import { formatAmount, today, useBranches, useFunds } from "../../finance/common";
import { Page } from "../../finance/types";
import { StandingDeduction, standingText } from "../StandingDeductionPanel";
import {
  cashAvailable,
  DEFAULT_CURRENCY,
  parseAmount,
  parseRate,
  payableParts,
  payout,
  PayrollRow,
  periodLabel,
  SalaryPart,
  SalaryPayment,
} from "./payrollModel";
import { FieldGrid } from "../../../components/FieldGrid";

/** Mahsup edilebilir sürücü avansı (AdvanceRequestResponse alt kümesi). */
interface PaidAdvance {
  id: string;
  requestNo: string;
  amount: number;
  currency: string;
  paidAt: string | null;
}

/** `AdvanceOffsetHint` (K9): planlı avansta yalnız vadesi gelen taksit önerilir. */
interface AdvanceOffsetHint {
  advanceId: string;
  requestNo: string;
  currency: string;
  open: string | number | null;
  planned: boolean;
  suggested: string | number | null;
  nextPeriod: string | null;
}

/** `PayrollOffsetHintsResponse`. */
interface OffsetHints {
  period: string;
  advances: AdvanceOffsetHint[];
  standingDeductions: StandingDeduction[];
}

/** Dekont dosyasının sahip türü (sunucuda SALARY_PAYMENT dosya politikası gerekir). */
const SALARY_PAYMENT_FILE_OWNER = "SALARY_PAYMENT";
const BONUS_DUPLICATE = "SALARY_BONUS_DUPLICATE";
const ADVANCE_PAGE = 50;

type FieldError = "fund" | "date" | "rate" | "amount" | "offsetExceeds" | "advanceExceeds";

/**
 * Maaş parçası ödemesi (`POST /personnel/payroll/payments`): parça seçimi (Ana/Ek), Ek ödemede avans
 * ve borç mahsubu (Ana ödemeye bağlanamaz), isteğe bağlı prim, banka/kasa, tarih, çapraz kur, dekont.
 * Tek işlem anahtarı diyalog boyunca sabittir; "ikinci prim" uyarısı onaylanınca aynı anahtarla
 * `confirmWarnings: true` gönderilir. Avans mahsubu yeni defter satırı değildir (sunucu eşleştirir).
 */
export function PayDialog({
  row,
  onClose,
  onPaid,
}: {
  row: PayrollRow;
  onClose: () => void;
  onPaid: (message: string) => void;
}) {
  const { t } = useTranslation();
  const ids = {
    title: useId(),
    fund: useId(),
    rate: useId(),
    debt: useId(),
    bonus: useId(),
    bonusNote: useId(),
    note: useId(),
    file: useId(),
  };
  const parts = payableParts(row);
  const currency = row.currency ?? DEFAULT_CURRENCY;
  const [key] = useState(newIdempotencyKey);
  const [part, setPart] = useState<SalaryPart>(parts[0] ?? "OFFICIAL");
  const [fundId, setFundId] = useState("");
  const [date, setDate] = useState(today());
  const [rateText, setRateText] = useState("");
  const [debtText, setDebtText] = useState("");
  const [advanceTexts, setAdvanceTexts] = useState<Record<string, string>>({});
  const [bonusOn, setBonusOn] = useState(false);
  const [bonusText, setBonusText] = useState("");
  const [bonusNote, setBonusNote] = useState("");
  const [note, setNote] = useState("");
  const [file, setFile] = useState<File | null>(null);
  const [errors, setErrors] = useState<Set<FieldError>>(new Set());
  const [confirmBonus, setConfirmBonus] = useState(false);
  const sending = useRef(false);

  const cash = part === "CASH";
  const branches = useBranches();
  const companyId = branches.data?.find((branch) => branch.id === row.branchId)?.companyId;
  const funds = useFunds();
  const fundList = (funds.data ?? []).filter(
    (fund) => fund.active && (!companyId || fund.companyId === companyId),
  );
  const fund = fundList.find((item) => item.id === fundId) ?? null;
  const cross = fund !== null && fund.currency !== currency;

  const wantsAdvances = cash && row.driver && row.openAdvance > 0;
  const card = useQuery({
    queryKey: ["personnel", "detail", row.personnelId],
    queryFn: () => apiGet<{ id: string; driverId: string | null }>(`/personnel/${row.personnelId}`),
    enabled: wantsAdvances,
  });
  const driverId = card.data?.driverId ?? null;
  const advances = useQuery({
    queryKey: ["fleet", "advance-requests", "paid", driverId],
    queryFn: () =>
      apiGet<Page<PaidAdvance>>(
        `/fleet/advance-requests?${new URLSearchParams({
          driverId: driverId ?? "",
          status: "PAID",
          size: String(ADVANCE_PAGE),
        })}`,
      ),
    enabled: wantsAdvances && driverId !== null,
  });
  const advanceList = (advances.data?.content ?? []).filter((item) => item.currency === currency);
  // K9: mahsup önerisi (taksitli avansın vadesi gelen taksiti) ve sürekli kesinti bilgisi.
  const hints = useQuery({
    queryKey: ["personnel", "payroll", "offset-hints", row.personnelId, row.period],
    queryFn: () =>
      apiGet<OffsetHints>(
        `/personnel/payroll/offset-hints?${new URLSearchParams({
          personnelId: row.personnelId,
          period: row.period,
        })}`,
      ),
  });
  const planned = (hints.data?.advances ?? []).filter(
    (hint) =>
      hint.planned &&
      hint.currency === currency &&
      hint.suggested != null &&
      Number(hint.suggested) > 0 &&
      advanceList.some((item) => item.id === hint.advanceId),
  );
  const standing = hints.data?.standingDeductions ?? [];

  // Girilen tutarlar (boş = 0; geçersiz = null).
  const amountOf = (text: string) => (text.trim() === "" ? 0 : parseAmount(text));
  const debt = cash && row.openDebt > 0 ? amountOf(debtText) : 0;
  const advanceAmounts = cash
    ? advanceList.map((item) => ({ item, amount: amountOf(advanceTexts[item.id] ?? "") }))
    : [];
  const bonus = bonusOn ? amountOf(bonusText) : 0;
  const advanceTotal = advanceAmounts.reduce((sum, entry) => sum + (entry.amount ?? 0), 0);
  const offsets = advanceTotal + (debt ?? 0);
  const total = payout(row, part, offsets, bonus ?? 0);
  const rate = cross ? parseRate(rateText) : null;

  const pay = useMutation({
    mutationFn: async (confirmWarnings: boolean) => {
      const body: Record<string, unknown> = {
        personnelId: row.personnelId,
        period: row.period,
        part,
        fundAccountId: fundId || null,
        date,
        note: note.trim() || null,
        confirmWarnings,
      };
      if (cross) body.exchangeRate = rate;
      if (cash) {
        body.advances = advanceAmounts
          .filter((entry) => (entry.amount ?? 0) > 0)
          .map((entry) => ({ advanceId: entry.item.id, amount: entry.amount }));
        if ((debt ?? 0) > 0) body.debtOffset = debt;
      }
      if (bonusOn && (bonus ?? 0) > 0) {
        body.bonus = { amount: bonus, note: bonusNote.trim() || null };
      }
      const saved = await apiRequest<SalaryPayment>("POST", "/personnel/payroll/payments", body, {
        "Idempotency-Key": key,
      });
      if (!file) return t("payroll.pay.saved");
      try {
        const form = new FormData();
        form.append("file", file);
        await apiUpload(
          `/files?ownerType=${SALARY_PAYMENT_FILE_OWNER}&ownerId=${encodeURIComponent(saved.id)}`,
          form,
        );
        return t("payroll.pay.saved");
      } catch {
        return t("payroll.pay.evidenceFailed");
      }
    },
    onSuccess: (message) => onPaid(message),
    onError: (error) => {
      if (error instanceof ApiError && error.body.code === BONUS_DUPLICATE) setConfirmBonus(true);
    },
    onSettled: () => {
      sending.current = false;
    },
  });

  const validate = (): Set<FieldError> => {
    const found = new Set<FieldError>();
    if (
      (bonusOn && (bonus === null || bonus <= 0)) ||
      debt === null ||
      advanceAmounts.some((entry) => entry.amount === null)
    ) {
      found.add("amount");
    }
    if (total > 0 && !fund) found.add("fund");
    if (!date) found.add("date");
    if (cross && rate === null) found.add("rate");
    if (cash && offsets > cashAvailable(row)) found.add("offsetExceeds");
    if (
      advanceTotal > row.openAdvance ||
      advanceAmounts.some((entry) => (entry.amount ?? 0) > entry.item.amount) ||
      (debt ?? 0) > row.openDebt
    ) {
      found.add("advanceExceeds");
    }
    return found;
  };

  const send = (confirmWarnings: boolean) => {
    if (sending.current) return;
    sending.current = true;
    setConfirmBonus(false);
    pay.mutate(confirmWarnings);
  };
  const submit = (event: FormEvent) => {
    event.preventDefault();
    const found = validate();
    setErrors(found);
    if (found.size > 0) {
      const first = found.has("fund") ? ids.fund : found.has("rate") ? ids.rate : null;
      if (first) document.getElementById(first)?.focus();
      return;
    }
    send(false);
  };
  const clear = (field: FieldError) =>
    setErrors((current) => {
      if (!current.has(field)) return current;
      const next = new Set(current);
      next.delete(field);
      return next;
    });
  const money = (value: number, unit = currency) => `${formatAmount(value)} ${unit}`;

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm" aria-labelledby={ids.title}>
      <form onSubmit={submit} noValidate>
        <DialogTitle id={ids.title}>{t("payroll.pay.title", { name: row.fullName })}</DialogTitle>
        <DialogContent dividers>
          <FieldGrid>
            <Typography variant="body2" color="text.secondary">
              {periodLabel(row.period)}
            </Typography>
            <FormControl>
              <FormLabel id={`${ids.title}-part`}>{t("payroll.pay.part")}</FormLabel>
              <RadioGroup
                row
                aria-labelledby={`${ids.title}-part`}
                value={part}
                onChange={(event) => {
                  setPart(event.target.value as SalaryPart);
                  setErrors(new Set());
                }}
              >
                {(["OFFICIAL", "CASH"] as const).map((value) => (
                  <FormControlLabel
                    key={value}
                    value={value}
                    control={<Radio />}
                    disabled={!parts.includes(value)}
                    label={`${t(`payroll.columns.${value === "OFFICIAL" ? "official" : "cash"}`)}`}
                  />
                ))}
              </RadioGroup>
            </FormControl>

            <Box
              sx={{ display: "grid", gridTemplateColumns: "1fr auto", columnGap: 2, rowGap: 0.5 }}
            >
              <Typography>{t("payroll.pay.accrued")}</Typography>
              <Typography align="right">
                {money(Number((cash ? row.cash : row.official) ?? 0))}
              </Typography>
              {cash && row.deduction > 0 && (
                <>
                  <Typography>{t("payroll.pay.deduction", { count: row.leaveDays })}</Typography>
                  <Typography align="right">−{money(row.deduction)}</Typography>
                </>
              )}
              {cash && row.carry > 0 && (
                <>
                  <Typography color="warning.main">{t("payroll.pay.carry")}</Typography>
                  <Typography align="right" color="warning.main">
                    {money(row.carry)}
                  </Typography>
                </>
              )}
            </Box>

            {standing.length > 0 && (
              <Alert severity="warning">
                <Typography variant="body2" fontWeight={600}>
                  {t("payroll.hints.standingTitle")}
                </Typography>
                {standing.map((item) => (
                  <Typography key={item.id} variant="body2">
                    {standingText(item, t)}
                  </Typography>
                ))}
              </Alert>
            )}
            {!cash && (row.openAdvance > 0 || row.openDebt > 0) && (
              <Alert severity="info">{t("payroll.pay.offsetOnlyCash")}</Alert>
            )}
            {cash && wantsAdvances && (
              <Stack spacing={1}>
                <Typography fontWeight={600}>
                  {t("payroll.pay.advances")} ·{" "}
                  {t("payroll.pay.advanceHint", { amount: money(row.openAdvance) })}
                </Typography>
                {(card.error || advances.error) && (
                  <Alert severity="info">{t("payroll.pay.advanceUnavailable")}</Alert>
                )}
                {planned.length > 0 && (
                  <Alert
                    severity="info"
                    action={
                      <Button
                        type="button"
                        size="small"
                        onClick={() => {
                          setAdvanceTexts((current) => {
                            const next = { ...current };
                            planned.forEach((hint) => {
                              next[hint.advanceId] = Number(hint.suggested).toFixed(2);
                            });
                            return next;
                          });
                          clear("amount");
                        }}
                      >
                        {t("payroll.hints.apply")}
                      </Button>
                    }
                  >
                    {planned
                      .map((hint) =>
                        t("payroll.hints.planned", {
                          amount: money(Number(hint.suggested), hint.currency),
                          no: hint.requestNo,
                        }),
                      )
                      .join(" · ")}
                  </Alert>
                )}
                {advanceList.map((item) => (
                  <TextField
                    key={item.id}
                    size="small"
                    label={t("payroll.pay.advanceAmount", { no: item.requestNo })}
                    value={advanceTexts[item.id] ?? ""}
                    onChange={(event) => {
                      setAdvanceTexts((current) => ({ ...current, [item.id]: event.target.value }));
                      clear("amount");
                    }}
                    helperText={t("payroll.pay.advanceRow", {
                      date: item.paidAt ? formatDisplayDate(item.paidAt.slice(0, 10)) : "—",
                      amount: money(item.amount, item.currency),
                    })}
                    inputProps={{ inputMode: "decimal" }}
                  />
                ))}
              </Stack>
            )}
            {cash && row.openDebt > 0 && (
              <TextField
                id={ids.debt}
                size="small"
                label={t("payroll.pay.debtOffset")}
                value={debtText}
                onChange={(event) => {
                  setDebtText(event.target.value);
                  clear("amount");
                }}
                helperText={t("payroll.pay.debtHint", { amount: money(row.openDebt) })}
                inputProps={{ inputMode: "decimal" }}
              />
            )}

            <FormControlLabel
              control={
                <Checkbox
                  checked={bonusOn}
                  onChange={(event) => setBonusOn(event.target.checked)}
                />
              }
              label={t("payroll.pay.bonus")}
            />
            {bonusOn && (
              <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                <TextField
                  id={ids.bonus}
                  size="small"
                  label={t("payroll.pay.bonusAmount")}
                  value={bonusText}
                  onChange={(event) => {
                    setBonusText(event.target.value);
                    clear("amount");
                  }}
                  inputProps={{ inputMode: "decimal" }}
                />
                <TextField
                  id={ids.bonusNote}
                  size="small"
                  label={t("payroll.pay.bonusNote")}
                  value={bonusNote}
                  onChange={(event) => setBonusNote(event.target.value)}
                  inputProps={{ maxLength: 200 }}
                  sx={{ flex: 1 }}
                />
              </Stack>
            )}

            <Divider />
            <TextField
              id={ids.fund}
              select
              size="small"
              label={t("payroll.pay.fund")}
              value={fundId}
              onChange={(event) => {
                setFundId(event.target.value);
                clear("fund");
              }}
              SelectProps={{ native: true }}
              error={errors.has("fund")}
              helperText={errors.has("fund") ? t("payroll.pay.errors.fund") : undefined}
              required={total > 0}
            >
              <option value="" />
              {fundList.map((item) => (
                <option key={item.id} value={item.id}>
                  {`${item.name} (${item.currency})`}
                </option>
              ))}
            </TextField>
            <DateField
              label={t("payroll.pay.date")}
              value={date}
              onChange={setDate}
              required
              size="small"
              error={errors.has("date")}
              helperText={errors.has("date") ? t("payroll.pay.errors.date") : undefined}
            />
            {cross && fund && (
              <TextField
                id={ids.rate}
                size="small"
                label={t("payroll.pay.rate", { fund: fund.currency, currency })}
                value={rateText}
                onChange={(event) => {
                  setRateText(event.target.value);
                  clear("rate");
                }}
                error={errors.has("rate")}
                helperText={
                  errors.has("rate") ? t("payroll.pay.errors.rate") : t("payroll.pay.rateHint")
                }
                inputProps={{ inputMode: "decimal" }}
              />
            )}

            <Box
              role="status"
              sx={{ display: "flex", gap: 2, flexWrap: "wrap", alignItems: "baseline" }}
            >
              <Typography fontWeight={600}>{t("payroll.pay.payout")}:</Typography>
              <Typography fontWeight={600} data-testid="pay-payout">
                {money(total)}
              </Typography>
              {cross && fund && rate !== null && (
                <Typography color="text.secondary" data-testid="pay-payout-fund">
                  {money(Math.round((total / rate) * 100) / 100, fund.currency)}
                </Typography>
              )}
            </Box>

            <TextField
              id={ids.note}
              size="small"
              label={t("payroll.pay.note")}
              value={note}
              onChange={(event) => setNote(event.target.value)}
              inputProps={{ maxLength: 500 }}
              multiline
              minRows={2}
            />
            <Box>
              <Button component="label" htmlFor={ids.file} variant="outlined" size="small">
                {t("payroll.pay.evidence")}
              </Button>
              <Box
                component="input"
                id={ids.file}
                type="file"
                accept="application/pdf,image/*"
                sx={visuallyHidden}
                onChange={(event: ChangeEvent<HTMLInputElement>) =>
                  setFile(event.target.files?.[0] ?? null)
                }
              />
              <Typography variant="caption" color="text.secondary" display="block">
                {file ? file.name : t("payroll.pay.evidenceHint")}
              </Typography>
            </Box>

            {errors.has("amount") && (
              <Alert severity="error">{t("payroll.pay.errors.amount")}</Alert>
            )}
            {errors.has("offsetExceeds") && (
              <Alert severity="error">
                {t("payroll.pay.errors.offsetExceeds", { amount: money(cashAvailable(row)) })}
              </Alert>
            )}
            {errors.has("advanceExceeds") && (
              <Alert severity="error">{t("payroll.pay.errors.advanceExceeds")}</Alert>
            )}
            {confirmBonus && (
              <Alert
                severity="warning"
                action={
                  <Button type="button" color="inherit" size="small" onClick={() => send(true)}>
                    {t("payroll.pay.confirmBonus")}
                  </Button>
                }
              >
                {t("payroll.pay.bonusDuplicate")}
              </Alert>
            )}
            {pay.error && !confirmBonus && <ErrorState error={pay.error} />}
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("payroll.cancel")}
          </Button>
          <Button type="submit" variant="contained" disabled={pay.isPending}>
            {t("payroll.pay.submit")}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}
