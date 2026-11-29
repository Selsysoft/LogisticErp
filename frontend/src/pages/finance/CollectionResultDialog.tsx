import {
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Typography,
} from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useId } from "react";
import { useTranslation } from "react-i18next";
import { apiGet } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { DataTable, formatDate, formatMoney } from "./common";
import { settlementDetailPath, unallocatedAmount } from "./settlementApi";
import type { SettlementAllocation, SettlementDetail } from "./types";

/**
 * Tahsilat kaydı sonucu (P9-F4, 11.5): tutarın hangi faturaya ne kadar dağıtıldığı. Dağıtım sunucuda
 * en eski vadeden yapılır; faturaya gitmeyen kalan tutar ayrıca gösterilir.
 */
export function CollectionResultDialog({
  settlementId,
  onClose,
}: {
  settlementId: string;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const titleId = useId();
  const detail = useQuery({
    queryKey: ["finance", "settlements", "detail", settlementId],
    queryFn: () => apiGet<SettlementDetail>(settlementDetailPath(settlementId)),
  });
  const allocations = (detail.data?.allocations ?? []).filter((row) => row.active);
  const money = detail.data?.item.money;
  const rest = detail.data ? unallocatedAmount(detail.data) : 0;
  return (
    <Dialog open fullWidth maxWidth="sm" onClose={onClose} aria-labelledby={titleId}>
      <DialogTitle id={titleId}>{t("finance.collectionResult.title")}</DialogTitle>
      <DialogContent>
        {detail.isError && <ErrorState error={detail.error} />}
        {detail.isPending && <Typography>{t("common.loading")}</Typography>}
        {detail.data && (
          <>
            <Typography gutterBottom>
              {t("finance.collectionResult.total", { amount: formatMoney(money) })}
            </Typography>
            {allocations.length === 0 ? (
              <Typography color="text.secondary">{t("finance.collectionResult.none")}</Typography>
            ) : (
              <DataTable<SettlementAllocation>
                rows={allocations}
                rowKey={(row) => row.id}
                columns={[
                  {
                    id: "number",
                    header: t("finance.collectionResult.invoice"),
                    render: (row) => row.targetNumber ?? "—",
                  },
                  {
                    id: "due",
                    header: t("finance.collectionResult.due"),
                    render: (row) => (row.dueDate ? formatDate(row.dueDate) : "—"),
                  },
                  {
                    id: "amount",
                    header: t("finance.collectionResult.amount"),
                    align: "right",
                    render: (row) => formatMoney(row.money),
                  },
                ]}
              />
            )}
            {rest > 0 && (
              <Typography sx={{ mt: 1 }} color="text.secondary">
                {t("finance.collectionResult.rest", {
                  amount: formatMoney({ amount: String(rest), currency: money?.currency ?? "" }),
                })}
              </Typography>
            )}
          </>
        )}
      </DialogContent>
      <DialogActions>
        <Button variant="contained" onClick={onClose}>
          {t("finance.collectionResult.close")}
        </Button>
      </DialogActions>
    </Dialog>
  );
}
