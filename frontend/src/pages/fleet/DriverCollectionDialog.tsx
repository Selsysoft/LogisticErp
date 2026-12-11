import {
  Alert,
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Divider,
  MenuItem,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useId, useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
import { DateField } from "../../components/DateField";
import { ErrorState } from "../../components/ErrorState";
import {
  formatDate,
  formatMoney,
  normalizeAmount,
  QueryState,
  today,
  useAccounts,
  useCan,
  useCurrencies,
} from "../finance/common";
import type { Money } from "../finance/types";

interface DriverCollectionRow {
  id: string;
  driverId: string;
  driverName: string | null;
  customerId: string;
  customerName: string | null;
  shipmentId: string | null;
  shipmentNumber: string | null;
  date: string;
  money: Money;
  tlAmount: number | null;
  note: string | null;
  status: "POSTED" | "REVERSED";
  reversedOn: string | null;
}

const T = "tours.collection";

/**
 * Şoförün alıcıdan elden tahsil ettiği nakdin tek adımda kaydı ve listesi: müşteri carisine
 * ALACAK, şoför carisine BORÇ işler; banka/kasa hareketi üretmez.
 */
export function DriverCollectionDialog({
  driverId,
  driverName,
  defaultCustomerId = null,
  defaultShipmentId = null,
  defaultCurrency = "USD",
  onClose,
  onSaved,
}: {
  driverId: string;
  driverName: string;
  defaultCustomerId?: string | null;
  defaultShipmentId?: string | null;
  defaultCurrency?: string;
  onClose: () => void;
  onSaved?: () => void;
}) {
  const { t } = useTranslation();
  const titleId = useId();
  const client = useQueryClient();
  const [idempotencyKey, setIdempotencyKey] = useState(() => crypto.randomUUID());
  const canFleetEdit = useCan("FLEET_EDIT");
  const canPay = useCan("FINANCE_PAYMENT_CREATE");
  const canReverse = canFleetEdit || canPay;
  const accounts = useAccounts();
  const currencies = useCurrencies();

  const customers = useMemo(
    () => (accounts.data ?? []).filter((a) => a.type === "CUSTOMER"),
    [accounts.data],
  );
  const currencyCodes = useMemo(() => {
    const list = (currencies.data ?? []).map((c) => c.code);
    return list.length > 0 ? list : ["TRY", "USD", "EUR"];
  }, [currencies.data]);

  const [customerId, setCustomerId] = useState(defaultCustomerId ?? "");
  const [date, setDate] = useState(today());
  const [amount, setAmount] = useState("");
  const [currency, setCurrency] = useState(defaultCurrency || "USD");
  const [exchangeRate, setExchangeRate] = useState("");
  const [note, setNote] = useState("");

  const listPath = defaultShipmentId
    ? `/fleet/shipments/${defaultShipmentId}/driver-collections`
    : `/fleet/drivers/${driverId}/cash-collections`;
  const rows = useQuery({
    queryKey: ["fleet", "driver-collections", driverId, defaultShipmentId],
    queryFn: () => apiGet<DriverCollectionRow[]>(listPath),
  });

  const invalidateAll = () => {
    void client.invalidateQueries({ queryKey: ["fleet"] });
    void client.invalidateQueries({ queryKey: ["finance"] });
    void client.invalidateQueries({ queryKey: ["shipment"] });
    void client.invalidateQueries({ queryKey: ["tours"] });
    onSaved?.();
  };

  const create = useMutation({
    mutationFn: () =>
      apiRequest<DriverCollectionRow>(
        "POST",
        `/fleet/drivers/${driverId}/cash-collections`,
        {
          customerId: effectiveCustomerId,
          shipmentId: defaultShipmentId || null,
          date,
          money: { amount: normalizeAmount(amount), currency },
          exchangeRate: currency !== "TRY" && exchangeRate ? normalizeAmount(exchangeRate) : null,
          note: note.trim() || null,
        },
        { "Idempotency-Key": idempotencyKey },
      ),
    onSuccess: () => {
      setAmount("");
      setExchangeRate("");
      setNote("");
      setIdempotencyKey(crypto.randomUUID());
      invalidateAll();
    },
  });

  const reverse = useMutation({
    mutationFn: (id: string) =>
      apiRequest<DriverCollectionRow>("POST", `/fleet/driver-collections/${id}/reverse`, {
        date: today(),
      }),
    onSuccess: invalidateAll,
  });

  const effectiveCustomerId = customerId || customers[0]?.id || "";
  const validAmount = Number(normalizeAmount(amount)) > 0;
  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (!effectiveCustomerId || !date || !validAmount || create.isPending) return;
    if (!customerId && effectiveCustomerId) setCustomerId(effectiveCustomerId);
    create.mutate();
  };

  return (
    <Dialog open fullWidth maxWidth="sm" onClose={onClose} aria-labelledby={titleId}>
      <DialogTitle id={titleId}>{t(`${T}.title`, { name: driverName })}</DialogTitle>
      <form noValidate onSubmit={submit}>
        <DialogContent>
          <Stack spacing={2}>
            <Alert severity="info">{t(`${T}.info`)}</Alert>
            {(create.isError || reverse.isError) && (
              <ErrorState error={create.error ?? reverse.error} />
            )}
            <TextField
              select
              required
              label={t(`${T}.customer`)}
              value={effectiveCustomerId}
              disabled={Boolean(defaultCustomerId) || accounts.isPending}
              onChange={(event) => setCustomerId(event.target.value)}
            >
              {customers.map((account) => (
                <MenuItem key={account.id} value={account.id}>
                  {account.name}
                </MenuItem>
              ))}
            </TextField>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
              <DateField label={t(`${T}.date`)} required value={date} onChange={setDate} />
              <TextField
                required
                label={t(`${T}.amount`)}
                value={amount}
                onChange={(event) => setAmount(event.target.value)}
                inputProps={{ inputMode: "decimal" }}
                fullWidth
              />
              <TextField
                select
                required
                label={t(`${T}.currency`)}
                value={currency}
                onChange={(event) => setCurrency(event.target.value)}
                sx={{ minWidth: 110 }}
              >
                {currencyCodes.map((code) => (
                  <MenuItem key={code} value={code}>
                    {code}
                  </MenuItem>
                ))}
              </TextField>
            </Stack>
            {currency !== "TRY" && (
              <TextField
                label={t(`${T}.exchangeRate`)}
                value={exchangeRate}
                onChange={(event) => setExchangeRate(event.target.value)}
                inputProps={{ inputMode: "decimal" }}
              />
            )}
            <TextField
              label={t(`${T}.note`)}
              value={note}
              onChange={(event) => setNote(event.target.value)}
            />

            <Divider />
            <Typography variant="subtitle2">{t(`${T}.listTitle`)}</Typography>
            <QueryState isPending={rows.isPending} error={rows.error} />
            {rows.data && rows.data.length === 0 && (
              <Typography variant="body2" color="text.secondary">
                {t(`${T}.empty`)}
              </Typography>
            )}
            {rows.data && rows.data.length > 0 && (
              <Stack spacing={1}>
                {rows.data.map((row) => (
                  <Box
                    key={row.id}
                    sx={{
                      display: "flex",
                      alignItems: "center",
                      justifyContent: "space-between",
                      gap: 1,
                      p: 1,
                      border: 1,
                      borderColor: "divider",
                      borderRadius: 1,
                    }}
                  >
                    <Box>
                      <Typography variant="body2" fontWeight={600}>
                        {row.customerName ?? "—"} · {formatMoney(row.money)}
                      </Typography>
                      <Typography variant="caption" color="text.secondary">
                        {[formatDate(row.date), row.shipmentNumber, row.note]
                          .filter(Boolean)
                          .join(" · ")}
                      </Typography>
                    </Box>
                    {row.status === "REVERSED" ? (
                      <Chip size="small" label={t(`${T}.reversed`)} />
                    ) : (
                      canReverse && (
                        <Button
                          size="small"
                          color="error"
                          disabled={reverse.isPending}
                          onClick={() => reverse.mutate(row.id)}
                        >
                          {t(`${T}.reverse`)}
                        </Button>
                      )
                    )}
                  </Box>
                ))}
              </Stack>
            )}
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("common.cancel")}
          </Button>
          <Button
            type="submit"
            variant="contained"
            disabled={!effectiveCustomerId || !date || !validAmount || create.isPending}
          >
            {t(`${T}.submit`)}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}
