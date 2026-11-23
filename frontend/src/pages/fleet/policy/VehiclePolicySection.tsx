import {
  Box,
  Button,
  Chip,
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
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiRequest } from "../../../api/client";
import { ErrorState } from "../../../components/ErrorState";
import {
  DataTable,
  formatAmount,
  formatDate,
  formatMoney,
  QueryState,
  today,
  useCan,
  useConfirm,
} from "../../finance/common";
import { PolicyDialog } from "./PolicyDialog";
import { usePolicyAllocation, useVehiclePolicies, type VehiclePolicy } from "./policyApi";

const S = "assets.policy";
const MONTHS = Array.from({ length: 12 }, (_, index) => index + 1);

const monthName = (month: number) =>
  new Intl.DateTimeFormat("tr-TR", { month: "long" }).format(new Date(2000, month - 1, 1));

const num = (value: number | null | undefined) =>
  value === null || value === undefined ? "—" : formatAmount(value);

/** Poliçe masrafının yıl boyunca aya dağılımı (12 ay + yıl toplamı + sonraki yıllara kalan). */
function AllocationPreview({ vehicleId }: { vehicleId: string }) {
  const { t } = useTranslation();
  const thisYear = new Date().getFullYear();
  const [year, setYear] = useState(thisYear);
  const allocation = usePolicyAllocation(vehicleId, year);
  const years = [thisYear - 1, thisYear, thisYear + 1];
  const amountOf = (month: number) =>
    allocation.data?.months.find((row) => row.month === month)?.amount ?? null;
  return (
    <Box>
      <Stack
        direction="row"
        spacing={2}
        useFlexGap
        sx={{ alignItems: "center", flexWrap: "wrap", mb: 1 }}
      >
        <Typography id="police-dagitim-baslik" variant="subtitle2" component="h3">
          {t(`${S}.allocation.title`)}
        </Typography>
        <TextField
          id="police-dagitim-yil"
          select
          size="small"
          label={t(`${S}.allocation.year`)}
          value={year}
          onChange={(event) => setYear(Number(event.target.value))}
          sx={{ minWidth: 110 }}
        >
          {years.map((value) => (
            <MenuItem key={value} value={value}>
              {value}
            </MenuItem>
          ))}
        </TextField>
      </Stack>
      <QueryState isPending={allocation.isPending} error={allocation.error} />
      {allocation.data && allocation.data.policies.length === 0 && (
        <Typography variant="body2" color="text.secondary">
          {t(`${S}.allocation.none`)}
        </Typography>
      )}
      {allocation.data && allocation.data.policies.length > 0 && (
        <TableContainer role="region" aria-labelledby="police-dagitim-baslik" tabIndex={0}>
          <Table size="small" aria-labelledby="police-dagitim-baslik">
            <TableHead>
              <TableRow>
                <TableCell>{t(`${S}.allocation.month`)}</TableCell>
                <TableCell align="right">{t(`${S}.allocation.amount`)}</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {MONTHS.map((month) => (
                <TableRow key={month}>
                  <TableCell>{monthName(month)}</TableCell>
                  <TableCell align="right">{num(amountOf(month))}</TableCell>
                </TableRow>
              ))}
              <TableRow>
                <TableCell>
                  <strong>{t(`${S}.allocation.total`)}</strong>
                </TableCell>
                <TableCell align="right">
                  <strong>{num(allocation.data.total)}</strong>
                </TableCell>
              </TableRow>
              <TableRow>
                <TableCell>{t(`${S}.allocation.remaining`)}</TableCell>
                <TableCell align="right">{num(allocation.data.remainingTotal)}</TableCell>
              </TableRow>
            </TableBody>
          </Table>
        </TableContainer>
      )}
    </Box>
  );
}

/**
 * Araç çekmecesi "Poliçeler" bölümü (P7-F5, 7.13): poliçe/MTV kayıtları, ekleme, fesih ve iptal
 * (masraf ters kayıtla kapanır) ve aylık dağıtım önizlemesi. Tutarlar FINANCIAL_VIEW yoksa "—".
 */
export function VehiclePolicySection({
  vehicleId,
  branchId,
}: {
  vehicleId: string;
  branchId: string | null;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const policies = useVehiclePolicies(vehicleId);
  const [adding, setAdding] = useState(false);
  const terminateConfirm = useConfirm({
    title: t(`${S}.terminateTitle`),
    confirm: t(`${S}.terminate`),
    cancel: t("common.cancel"),
  });
  const reverseConfirm = useConfirm({
    title: t(`${S}.reverseTitle`),
    confirm: t(`${S}.reverse`),
    cancel: t("common.cancel"),
  });
  const act = useMutation({
    mutationFn: ({ id, action }: { id: string; action: "terminate" | "reverse" }) =>
      apiRequest("POST", `/fleet/policies/${id}/${action}`, { date: today() }),
    onSuccess: () => client.invalidateQueries({ queryKey: ["fleet"] }),
  });
  const addButton = canEdit ? (
    <Button variant="outlined" onClick={() => setAdding(true)}>
      {t(`${S}.add`)}
    </Button>
  ) : undefined;
  const label = (row: VehiclePolicy) => row.policyNo ?? t(`${S}.type.${row.type}`);
  const askTerminate = async (row: VehiclePolicy) => {
    if (await terminateConfirm.ask(t(`${S}.terminateBody`))) {
      act.mutate({ id: row.id, action: "terminate" });
    }
  };
  const askReverse = async (row: VehiclePolicy) => {
    if (await reverseConfirm.ask(t(`${S}.reverseBody`))) {
      act.mutate({ id: row.id, action: "reverse" });
    }
  };

  return (
    <Stack spacing={2} component="section" aria-labelledby="police-baslik-bolum">
      <Stack direction="row" sx={{ alignItems: "center", justifyContent: "space-between" }}>
        <Typography id="police-baslik-bolum" variant="subtitle1" component="h3">
          {t(`${S}.title`)}
        </Typography>
        {addButton}
      </Stack>
      {act.isError && <ErrorState error={act.error} />}
      <QueryState isPending={policies.isPending} error={policies.error} />
      {policies.data && (
        <DataTable
          rows={policies.data}
          rowKey={(row) => row.id}
          empty={{ title: t(`${S}.empty`), description: t(`${S}.emptyHint`), action: addButton }}
          columns={[
            {
              id: "type",
              header: t(`${S}.col.type`),
              render: (r) => t(`${S}.type.${r.type}`),
            },
            { id: "policyNo", header: t(`${S}.col.policyNo`), render: (r) => r.policyNo ?? "—" },
            { id: "insurer", header: t(`${S}.col.insurer`), render: (r) => r.insurerName ?? "—" },
            {
              id: "period",
              header: t(`${S}.col.period`),
              render: (r) => (
                <Stack>
                  <span>
                    {formatDate(r.startDate)} – {formatDate(r.endDate)}
                  </span>
                  {r.terminatedOn && (
                    <Typography variant="caption" color="text.secondary">
                      {t(`${S}.terminated`, { date: formatDate(r.terminatedOn) })}
                    </Typography>
                  )}
                  {r.reversedOn && (
                    <Typography variant="caption" color="text.secondary">
                      {t(`${S}.reversed`, { date: formatDate(r.reversedOn) })}
                    </Typography>
                  )}
                </Stack>
              ),
            },
            {
              id: "amount",
              header: t(`${S}.col.amount`),
              align: "right",
              render: (r) => (r.money ? formatMoney(r.money) : "—"),
            },
            {
              id: "status",
              header: t(`${S}.col.status`),
              render: (r) => (
                <Chip
                  size="small"
                  color={r.status === "ACTIVE" ? "success" : "default"}
                  label={t(`${S}.status.${r.status}`)}
                />
              ),
            },
            {
              id: "actions",
              header: "",
              render: (r) =>
                canEdit && r.status === "ACTIVE" ? (
                  <Stack direction="row" spacing={0.5}>
                    {!r.terminatedOn && (
                      <Button
                        size="small"
                        aria-label={t(`${S}.terminateFor`, { no: label(r) })}
                        onClick={() => void askTerminate(r)}
                      >
                        {t(`${S}.terminate`)}
                      </Button>
                    )}
                    <Button
                      size="small"
                      color="error"
                      aria-label={t(`${S}.reverseFor`, { no: label(r) })}
                      onClick={() => void askReverse(r)}
                    >
                      {t(`${S}.reverse`)}
                    </Button>
                  </Stack>
                ) : null,
            },
          ]}
        />
      )}
      <AllocationPreview vehicleId={vehicleId} />
      {adding && (
        <PolicyDialog vehicleId={vehicleId} branchId={branchId} onClose={() => setAdding(false)} />
      )}
      {terminateConfirm.dialog}
      {reverseConfirm.dialog}
    </Stack>
  );
}
