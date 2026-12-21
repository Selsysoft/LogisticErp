import {
  Alert,
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Typography,
  useMediaQuery,
  useTheme,
} from "@mui/material";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { ApiError } from "../../api/client";
import { formatDate } from "../finance/common";
import { formatDateTime } from "../operations/common";
import { newClientId, useAnswerReconciliation, useMyReconciliation } from "./api";
import { BalanceAmount, formatSelfAmount, Section, SelfError } from "./parts";
import { SelfListFilterBar, SelfListPagination, useSelfListFilter } from "./SelfListControls";

/**
 * Şoför ekranında "İtirazım var" düğmesi (A-3, 2026-12-20): itiraz akışı sunucuda ve ofiste tamdır,
 * ama müşteri kullanmayacağı için şoföre gösterilmez. Talep gelirse yalnız bu değer açılır.
 */
export const DISPUTE_ENABLED = false;

/**
 * Hesabım › Özet: ayrılış mutabakatı (sofor.md §13, SFR-F11-001). Ofis isteyince şoför carisinin
 * defterden üretilen ekstresini görür ve "Mutabıkım" der. Bakiye saklanmaz; yanıt anı kaydedilir.
 */
export function ReconciliationSection({ enabled }: { enabled: boolean }) {
  const { t } = useTranslation();
  const theme = useTheme();
  const compact = useMediaQuery(theme.breakpoints.down("sm"));
  const reconciliation = useMyReconciliation(enabled);
  const answer = useAnswerReconciliation();
  const [clientId, setClientId] = useState(newClientId);
  const [disputing, setDisputing] = useState(false);
  const data = reconciliation.data;
  const list = useSelfListFilter(data?.lines, {
    dateOf: (line) => line.date,
    searchOf: (line) =>
      `${line.description ?? ""} ${line.currency} ${line.amount} ${formatDate(line.date)}`,
  });
  if (reconciliation.error) return <SelfError error={reconciliation.error} />;
  if (!data?.state) return null;

  const decide = (decision: "AGREED" | "DISPUTED", note?: string) =>
    answer.mutate(
      { clientId, decision, note },
      {
        onSuccess: () => {
          setClientId(newClientId());
          setDisputing(false);
        },
      },
    );

  return (
    <Section title={t("driverSelf.reconciliation.title")}>
      <Stack spacing={1.5}>
        {data.state === "REQUESTED" ? (
          <Alert severity="info">
            {t("driverSelf.reconciliation.requested", {
              date: data.requestedAt ? formatDateTime(data.requestedAt) : "",
            })}
          </Alert>
        ) : (
          <Alert severity={data.state === "AGREED" ? "success" : "warning"}>
            {t(`driverSelf.reconciliation.answered.${data.state}`, {
              date: data.answeredAt ? formatDateTime(data.answeredAt) : "",
            })}
          </Alert>
        )}
        {data.balances.length === 0 ? (
          <Typography color="text.secondary">{t("driverSelf.reconciliation.noBalance")}</Typography>
        ) : (
          data.balances.map((line) => <BalanceAmount key={line.currency} line={line} />)
        )}
        <Typography variant="body2" color="text.secondary">
          {t("driverSelf.reconciliation.sign")}
        </Typography>
        {data.truncated && (
          <Typography variant="body2" color="text.secondary">
            {t("driverSelf.reconciliation.truncated")}
          </Typography>
        )}
        {data.lines.length > 0 && (
          <>
            <SelfListFilterBar
              from={list.from}
              onFromChange={list.setFrom}
              to={list.to}
              onToChange={list.setTo}
              query={list.query}
              onQueryChange={list.setQuery}
              pageSize={list.pageSize}
              onPageSizeChange={list.setPageSize}
              hasFilter={list.hasFilter}
              onClear={list.clear}
            />
            {list.pageItems.length > 0 &&
              (compact ? (
                <Stack spacing={1} aria-label={t("driverSelf.reconciliation.statement")}>
                  {list.pageItems.map((line, index) => (
                    <Box
                      key={`m-${line.date}-${index}`}
                      sx={{
                        p: 1.25,
                        borderRadius: 1.5,
                        border: "1px solid",
                        borderColor: "divider",
                        bgcolor: "#f8fafc",
                      }}
                    >
                      <Stack
                        direction="row"
                        sx={{ justifyContent: "space-between", alignItems: "baseline", gap: 1 }}
                      >
                        <Typography variant="caption" color="text.secondary">
                          {formatDate(line.date)}
                        </Typography>
                        <Typography
                          sx={{
                            fontWeight: 700,
                            fontVariantNumeric: "tabular-nums",
                            whiteSpace: "nowrap",
                          }}
                        >
                          {line.direction === "CREDIT" ? "−" : ""}
                          {formatSelfAmount(line.amount, line.currency)}
                        </Typography>
                      </Stack>
                      <Typography variant="body2" sx={{ mt: 0.25, overflowWrap: "anywhere" }}>
                        {line.description}
                      </Typography>
                      <Typography
                        variant="caption"
                        color="text.secondary"
                        sx={{
                          display: "block",
                          textAlign: "right",
                          mt: 0.25,
                          fontVariantNumeric: "tabular-nums",
                        }}
                      >
                        {t("driverSelf.reconciliation.balance")}:{" "}
                        {formatSelfAmount(line.balance, line.currency)}
                      </Typography>
                    </Box>
                  ))}
                </Stack>
              ) : (
                <Box sx={{ overflowX: "auto" }}>
                  <Table size="small" aria-label={t("driverSelf.reconciliation.statement")}>
                    <TableHead>
                      <TableRow>
                        <TableCell sx={{ whiteSpace: "nowrap" }}>
                          {t("driverSelf.reconciliation.date")}
                        </TableCell>
                        <TableCell sx={{ minWidth: 160 }}>
                          {t("driverSelf.reconciliation.description")}
                        </TableCell>
                        <TableCell align="right" sx={{ whiteSpace: "nowrap" }}>
                          {t("driverSelf.reconciliation.amount")}
                        </TableCell>
                        <TableCell align="right" sx={{ whiteSpace: "nowrap" }}>
                          {t("driverSelf.reconciliation.balance")}
                        </TableCell>
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      {list.pageItems.map((line, index) => (
                        <TableRow key={`${line.date}-${index}`}>
                          <TableCell sx={{ whiteSpace: "nowrap" }}>
                            {formatDate(line.date)}
                          </TableCell>
                          <TableCell sx={{ minWidth: 160 }}>{line.description}</TableCell>
                          <TableCell
                            align="right"
                            sx={{ whiteSpace: "nowrap", fontVariantNumeric: "tabular-nums" }}
                          >
                            {line.direction === "CREDIT" ? "−" : ""}
                            {formatSelfAmount(line.amount, line.currency)}
                          </TableCell>
                          <TableCell
                            align="right"
                            sx={{ whiteSpace: "nowrap", fontVariantNumeric: "tabular-nums" }}
                          >
                            {formatSelfAmount(line.balance, line.currency)}
                          </TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                </Box>
              ))}
            <SelfListPagination
              total={list.total}
              start={list.start}
              end={list.end}
              page={list.page}
              totalPages={list.totalPages}
              onPageChange={list.setPage}
              hasFilter={list.hasFilter}
            />
          </>
        )}
        {answer.error && (
          <Alert severity="error">
            {answer.error instanceof ApiError ? answer.error.message : String(answer.error)}
          </Alert>
        )}
        {data.state === "REQUESTED" && (
          <Stack direction="row" spacing={1}>
            <Button
              variant="contained"
              disabled={answer.isPending}
              onClick={() => decide("AGREED")}
            >
              {t("driverSelf.reconciliation.agree")}
            </Button>
            {DISPUTE_ENABLED && (
              <Button
                color="warning"
                disabled={answer.isPending}
                onClick={() => setDisputing(true)}
              >
                {t("driverSelf.reconciliation.dispute")}
              </Button>
            )}
          </Stack>
        )}
      </Stack>
      {disputing && (
        <DisputeDialog
          busy={answer.isPending}
          onClose={() => setDisputing(false)}
          onSubmit={(note) => decide("DISPUTED", note)}
        />
      )}
    </Section>
  );
}

function DisputeDialog({
  busy,
  onClose,
  onSubmit,
}: {
  busy: boolean;
  onClose: () => void;
  onSubmit: (note: string) => void;
}) {
  const { t } = useTranslation();
  const [note, setNote] = useState("");
  return (
    <Dialog open fullWidth maxWidth="xs" onClose={onClose}>
      <DialogTitle>{t("driverSelf.reconciliation.disputeTitle")}</DialogTitle>
      <DialogContent>
        <TextField
          sx={{ mt: 1 }}
          fullWidth
          multiline
          minRows={3}
          label={t("driverSelf.reconciliation.disputeReason")}
          value={note}
          onChange={(event) => setNote(event.target.value)}
          slotProps={{ htmlInput: { maxLength: 1000 } }}
        />
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>{t("common.cancel")}</Button>
        <Button
          variant="contained"
          color="warning"
          disabled={busy || !note.trim()}
          onClick={() => onSubmit(note.trim())}
        >
          {t("driverSelf.reconciliation.disputeSubmit")}
        </Button>
      </DialogActions>
    </Dialog>
  );
}
