import { Alert, Button, Dialog, DialogActions, DialogContent, DialogTitle } from "@mui/material";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import {
  DataTable,
  FieldDef,
  FormDialog,
  formatAmount,
  formatDate,
  QueryState,
} from "../finance/common";
import { adminGet, adminRequest } from "./adminApi";
import { TenantOverview, TenantPayment } from "./types";

const DEFAULT_CURRENCY = "TRY";

/**
 * P12-B2: kiracı kartında elle "son ödeme" kaydı ve listesi. Ödeme sağlayıcısı ve SaaS faturası
 * yoktur; kayıt yalnız bilgi amaçlıdır ve denetim günlüğüne yazılır.
 */
export function TenantPaymentsDialog({
  tenant,
  onClose,
}: {
  tenant: TenantOverview;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const [adding, setAdding] = useState(false);
  const key = ["saas", "tenants", tenant.id, "payments"];
  const payments = useQuery({
    queryKey: key,
    queryFn: () => adminGet<TenantPayment[]>(`/tenants/${tenant.id}/payments`),
  });

  const fields: FieldDef[] = [
    { name: "paidOn", label: t("saas.payments.paidOn"), type: "date", required: true },
    { name: "amount", label: t("saas.payments.amount"), type: "amount", required: true },
    {
      name: "currency",
      label: t("saas.payments.currency"),
      required: true,
      defaultValue: DEFAULT_CURRENCY,
    },
    { name: "note", label: t("saas.payments.note") },
  ];

  const addButton = (
    <Button variant="contained" onClick={() => setAdding(true)}>
      {t("saas.payments.add")}
    </Button>
  );

  return (
    <Dialog open fullWidth maxWidth="md" onClose={onClose}>
      <DialogTitle>{t("saas.payments.title", { name: tenant.name })}</DialogTitle>
      <DialogContent>
        <Alert severity="info" sx={{ mb: 2 }}>
          {t("saas.payments.info")}
        </Alert>
        <QueryState isPending={payments.isPending} error={payments.error} />
        {payments.data && (
          <DataTable
            rows={payments.data}
            rowKey={(row) => row.id}
            empty={{ title: t("saas.payments.empty"), action: addButton }}
            columns={[
              { header: t("saas.payments.paidOn"), render: (row) => formatDate(row.paidOn) },
              {
                header: t("saas.payments.amount"),
                align: "right",
                render: (row) => `${formatAmount(row.amount)} ${row.currency}`,
              },
              { header: t("saas.payments.note"), render: (row) => row.note ?? "—" },
              { header: t("saas.payments.recordedBy"), render: (row) => row.recordedBy },
            ]}
          />
        )}
      </DialogContent>
      <DialogActions>
        {payments.data && payments.data.length > 0 && addButton}
        <Button onClick={onClose}>{t("saas.payments.close")}</Button>
      </DialogActions>
      {adding && (
        <FormDialog
          title={t("saas.payments.addTitle")}
          fields={fields}
          onClose={() => setAdding(false)}
          onSaved={() => {
            setAdding(false);
            void client.invalidateQueries({ queryKey: key });
            void client.invalidateQueries({ queryKey: ["saas", "audit"] });
          }}
          onSubmit={(values) =>
            adminRequest("POST", `/tenants/${tenant.id}/payments`, {
              paidOn: values.paidOn,
              amount: values.amount,
              currency: String(values.currency).trim().toUpperCase(),
              note: values.note === "" ? null : values.note,
            })
          }
        />
      )}
    </Dialog>
  );
}
