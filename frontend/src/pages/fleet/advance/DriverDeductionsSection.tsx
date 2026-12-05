import {
  Alert,
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControlLabel,
  MenuItem,
  Radio,
  RadioGroup,
  FormControl,
  FormLabel,
  Stack,
  TextField,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useId, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../../api/client";
import { DateField } from "../../../components/DateField";
import { ErrorState } from "../../../components/ErrorState";
import { newIdempotencyKey } from "../../finance/accountApi";
import {
  Column,
  DataTable,
  formatAmount,
  formatDate,
  QueryState,
  SectionHeader,
  today,
  useBranches,
  useCan,
  useFunds,
} from "../../finance/common";
import { Driver } from "../types";
import { FieldGrid } from "../../../components/FieldGrid";

/** `DriverDeductionResponse`; mali izni olmayana tutar boştur. */
export interface DriverDeduction {
  id: string;
  driverId: string;
  kind: "GARNISHMENT" | "OTHER";
  amount: string | number | null;
  currency: string;
  date: string;
  description: string;
  fileNo: string | null;
  fundAccountId: string | null;
  settlementId: string | null;
  status: "POSTED" | "REVERSED";
  reversedOn: string | null;
  reverseReason: string | null;
  createdBy: string | null;
  createdAt: string | null;
}

const K = "payroll.deductions";
const KINDS = ["GARNISHMENT", "OTHER"] as const;
const parseAmount = (text: string) => {
  const value = Number(text.replace(/\./g, "").replace(",", "."));
  return Number.isFinite(value) && value > 0 ? value : null;
};

function DeductionDialog({ driver, onClose }: { driver: Driver; onClose: () => void }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const titleId = useId();
  const ids = { amount: useId(), desc: useId(), file: useId(), fund: useId(), cur: useId() };
  const canPay = useCan("FINANCE_PAYMENT_CREATE");
  const branches = useBranches();
  const funds = useFunds();
  const companyId = branches.data?.find((branch) => branch.id === driver.branchId)?.companyId;
  const fundList = (funds.data ?? []).filter(
    (fund) => fund.active && (!companyId || fund.companyId === companyId),
  );
  const [key] = useState(newIdempotencyKey);
  const [kind, setKind] = useState<(typeof KINDS)[number]>("GARNISHMENT");
  const [amountText, setAmountText] = useState("");
  const [currency, setCurrency] = useState("TRY");
  const [date, setDate] = useState(today());
  const [description, setDescription] = useState("");
  const [fileNo, setFileNo] = useState("");
  const [fundId, setFundId] = useState("");
  const [touched, setTouched] = useState(false);
  const amountRef = useRef<HTMLInputElement>(null);
  const fund = fundList.find((item) => item.id === fundId) ?? null;
  const amount = parseAmount(amountText);
  const amountError = touched && amount === null;
  const descError = touched && description.trim() === "";

  const save = useMutation({
    mutationFn: () =>
      apiRequest<DriverDeduction>(
        "POST",
        `/fleet/drivers/${driver.id}/deductions`,
        {
          kind,
          money: { amount: String(amount), currency: fund ? fund.currency : currency },
          date,
          description: description.trim(),
          fileNo: fileNo.trim() || null,
          fundAccountId: fundId || null,
        },
        { "Idempotency-Key": key },
      ),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ["fleet"] });
      onClose();
    },
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (amount === null) {
      amountRef.current?.focus();
      return;
    }
    if (description.trim() === "" || !date) return;
    save.mutate();
  };

  return (
    <Dialog open fullWidth maxWidth="sm" onClose={onClose} aria-labelledby={titleId}>
      <Box component="form" onSubmit={submit} noValidate>
        <DialogTitle id={titleId}>{t(`${K}.dialogTitle`, { name: driver.fullName })}</DialogTitle>
        <DialogContent>
          <FieldGrid>
            <Alert severity="info">{t(`${K}.intro`)}</Alert>
            {save.isError && <ErrorState error={save.error} />}
            <FormControl>
              <FormLabel>{t(`${K}.kind`)}</FormLabel>
              <RadioGroup
                row
                value={kind}
                onChange={(event) => setKind(event.target.value as (typeof KINDS)[number])}
              >
                {KINDS.map((value) => (
                  <FormControlLabel
                    key={value}
                    value={value}
                    control={<Radio />}
                    label={t(`${K}.kindValue.${value}`)}
                  />
                ))}
              </RadioGroup>
            </FormControl>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                id={ids.amount}
                label={t(`${K}.amount`)}
                value={amountText}
                required
                inputRef={amountRef}
                error={amountError}
                helperText={amountError ? t(`${K}.invalidAmount`) : undefined}
                onChange={(event) => setAmountText(event.target.value)}
                slotProps={{ htmlInput: { inputMode: "decimal" } }}
              />
              <TextField
                id={ids.cur}
                label={t(`${K}.currency`)}
                value={fund ? fund.currency : currency}
                disabled={fund !== null}
                onChange={(event) => setCurrency(event.target.value.toUpperCase().slice(0, 3))}
                slotProps={{ htmlInput: { spellCheck: false, maxLength: 3 } }}
              />
              <DateField
                id="kesinti-tarih"
                label={t(`${K}.date`)}
                value={date}
                onChange={setDate}
                required
              />
            </Stack>
            <TextField
              id={ids.desc}
              label={t(`${K}.description`)}
              value={description}
              required
              error={descError}
              helperText={descError ? t(`${K}.required`) : undefined}
              onChange={(event) => setDescription(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 400 } }}
            />
            <TextField
              id={ids.file}
              label={t(`${K}.fileNo`)}
              value={fileNo}
              onChange={(event) => setFileNo(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 100, spellCheck: false } }}
            />
            {canPay && (
              <TextField
                select
                id={ids.fund}
                label={t(`${K}.fund`)}
                value={fundId}
                onChange={(event) => setFundId(event.target.value)}
              >
                <MenuItem value="">{t(`${K}.fundNone`)}</MenuItem>
                {fundList.map((item) => (
                  <MenuItem key={item.id} value={item.id}>
                    {item.name} · {item.currency}
                  </MenuItem>
                ))}
              </TextField>
            )}
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t(`${K}.cancel`)}
          </Button>
          <Button type="submit" variant="contained" loading={save.isPending}>
            {t(`${K}.save`)}
          </Button>
        </DialogActions>
      </Box>
    </Dialog>
  );
}

function ReverseDialog({ row, onClose }: { row: DriverDeduction; onClose: () => void }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const titleId = useId();
  const reasonId = useId();
  const [date, setDate] = useState(today());
  const [reason, setReason] = useState("");
  const reverse = useMutation({
    mutationFn: () =>
      apiRequest<DriverDeduction>("POST", `/fleet/driver-deductions/${row.id}/reverse`, {
        date,
        reason: reason.trim() || null,
      }),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ["fleet"] });
      onClose();
    },
  });
  return (
    <Dialog open fullWidth maxWidth="xs" onClose={onClose} aria-labelledby={titleId}>
      <Box
        component="form"
        noValidate
        onSubmit={(event: FormEvent) => {
          event.preventDefault();
          reverse.mutate();
        }}
      >
        <DialogTitle id={titleId}>{t(`${K}.reverseTitle`)}</DialogTitle>
        <DialogContent>
          <FieldGrid>
            <Alert severity="warning">{t(`${K}.reverseIntro`)}</Alert>
            {reverse.isError && <ErrorState error={reverse.error} />}
            <DateField
              id="kesinti-iptal-tarih"
              label={t(`${K}.reverseDate`)}
              value={date}
              onChange={setDate}
              required
            />
            <TextField
              id={reasonId}
              label={t(`${K}.reason`)}
              value={reason}
              onChange={(event) => setReason(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 500 } }}
            />
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t(`${K}.cancel`)}
          </Button>
          <Button type="submit" color="error" variant="contained" loading={reverse.isPending}>
            {t(`${K}.reverse`)}
          </Button>
        </DialogActions>
      </Box>
    </Dialog>
  );
}

/**
 * Sürücü kartı "Avanslar" sekmesindeki kesintiler (K9; 14 §5.4): haciz/icra ödemesi ya da başka
 * kesinti sürücü carisine borç yazılır; isteğe bağlı aynı işlemde banka/kasadan ödenir. İptal ters
 * kayıttır. Yazma FINANCE_PAYMENT_CREATE ya da PAYROLL_MANAGE ile.
 */
export function DriverDeductionsSection({ driver }: { driver: Driver }) {
  const { t } = useTranslation();
  const canPay = useCan("FINANCE_PAYMENT_CREATE");
  const canPayroll = useCan("PAYROLL_MANAGE");
  const canWrite = canPay || canPayroll;
  const [adding, setAdding] = useState(false);
  const [reversing, setReversing] = useState<DriverDeduction | null>(null);
  const list = useQuery({
    queryKey: ["fleet", "driver-deductions", driver.id],
    queryFn: () => apiGet<DriverDeduction[]>(`/fleet/drivers/${driver.id}/deductions`),
  });
  const addButton =
    canWrite && driver.status !== "LEFT" ? (
      <Button variant="outlined" onClick={() => setAdding(true)}>
        {t(`${K}.add`)}
      </Button>
    ) : undefined;
  const columns: Column<DriverDeduction>[] = [
    { id: "date", header: t(`${K}.date`), render: (r) => formatDate(r.date) },
    { id: "kind", header: t(`${K}.kind`), render: (r) => t(`${K}.kindValue.${r.kind}`) },
    {
      id: "description",
      header: t(`${K}.description`),
      render: (r) => [r.description, r.fileNo].filter(Boolean).join(" · "),
    },
    {
      id: "amount",
      header: t(`${K}.amount`),
      align: "right",
      render: (r) => (r.amount == null ? "—" : `${formatAmount(r.amount)} ${r.currency}`),
    },
    {
      id: "paid",
      header: t(`${K}.fund`),
      render: (r) => t(r.settlementId ? `${K}.paid` : `${K}.notPaid`),
    },
    {
      id: "status",
      header: t("finance.field.status"),
      render: (r) => t(`${K}.status.${r.status}`),
    },
    {
      id: "actions",
      header: "",
      render: (r) =>
        canWrite && r.status === "POSTED" ? (
          <Button
            size="small"
            color="error"
            aria-label={t(`${K}.reverseLabel`, { date: formatDate(r.date) })}
            onClick={() => setReversing(r)}
          >
            {t(`${K}.reverse`)}
          </Button>
        ) : null,
    },
  ];
  return (
    <Stack spacing={1} sx={{ mt: 2 }}>
      <SectionHeader title={t(`${K}.title`)}>{addButton}</SectionHeader>
      <QueryState isPending={list.isPending} error={list.error} />
      {list.data && (
        <Box role="region" aria-label={t(`${K}.tableLabel`)}>
          <DataTable
            rows={list.data}
            rowKey={(r) => r.id}
            columns={columns}
            empty={{
              title: t(`${K}.empty`),
              description: t(`${K}.emptyHint`),
              action: addButton,
            }}
          />
        </Box>
      )}
      {adding && <DeductionDialog driver={driver} onClose={() => setAdding(false)} />}
      {reversing && <ReverseDialog row={reversing} onClose={() => setReversing(null)} />}
    </Stack>
  );
}
