import { Alert, Box, Button, Stack, Typography } from "@mui/material";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { orNull } from "../crm/common";
import {
  DataTable,
  FieldDef,
  FormDialog,
  formatAmount,
  SectionHeader,
  useCan,
} from "../finance/common";
import { cargoLockReason, editLevel, RESTRICTED_CARGO_FIELDS } from "./shipmentEdit";
import { Cargo, Shipment } from "./types";

const NUMBER_FIELDS = ["quantity", "grossWeightKg", "tareWeightKg", "weightKg", "volumeM3"];
const ORDER = [
  "description",
  "quantity",
  "packaging",
  "grossWeightKg",
  "tareWeightKg",
  "weightKg",
  "receiptNo",
  "weighbridgeNo",
  "volumeM3",
  "adrClass",
  "unNumber",
];

function text(value: string | number | null | undefined) {
  return value == null ? "" : String(value);
}

/**
 * Kalemin `CargoRequest` gövdesi: formda olmayan (kilitli) alanlar mevcut değerle gider, boş metin/
 * sayı null olur. Brüt ve dara doluysa net gönderilmez; sunucu brüt − dara hesaplar (eski net kantar
 * düzeltmesini 422 ile engellemesin).
 */
export function cargoBody(item: Cargo | null, values: Record<string, string>) {
  const merged: Record<string, string> = {};
  for (const name of ORDER) {
    merged[name] = values[name] ?? text(item?.[name as keyof Cargo]);
  }
  const body: Record<string, string | null> = {};
  for (const name of ORDER) {
    body[name] = name === "description" ? merged[name] : orNull(merged[name]);
  }
  if (body.grossWeightKg !== null && body.tareWeightKg !== null) {
    body.weightKg = null;
  }
  return body;
}

/** Toplam satırı: kalemlerin net ağırlığı (kg) ve tonaj (DA-1 1.3; sunucu hesaplar). */
export function cargoTotals(shipment: Shipment) {
  const kg =
    shipment.totalWeightKg ??
    shipment.cargo.reduce(
      (sum, item) => sum + (item.weightKg != null ? Number(item.weightKg) : 0),
      0,
    );
  const ton = shipment.tonnage ?? kg / 1000;
  return { kg, ton };
}

function CargoDialog({
  shipment,
  item,
  onClose,
  onSaved,
}: {
  shipment: Shipment;
  item: Cargo | null;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const field = (name: string) =>
    t(
      `operations.field.${name === "weightKg" ? "netWeightKg" : name === "description" ? "cargoDescription" : name}`,
    );
  // Yüklenen/yoldaki seferde yalnız tartım alanları açılır; kilitli alanlar mevcut değerle gider.
  const restricted = item !== null && editLevel(shipment.status) === "RESTRICTED";
  const visible = restricted
    ? ORDER.filter((name) => RESTRICTED_CARGO_FIELDS.includes(name))
    : ORDER;
  const fields: FieldDef[] = visible.map((name) => ({
    name,
    label: field(name),
    type: NUMBER_FIELDS.includes(name) ? "amount" : "text",
    required: name === "description",
    defaultValue: text(item?.[name as keyof Cargo]),
    helperText: name === "weightKg" ? t("operations.field.netWeightHelp") : undefined,
  }));
  const reason = restricted ? cargoLockReason(shipment.status, "description") : null;
  return (
    <FormDialog
      title={t(item ? "operations.action.editCargo" : "operations.action.addCargo")}
      fields={fields}
      notice={() => (reason ? <Alert severity="info">{t(reason)}</Alert> : null)}
      onClose={onClose}
      onSubmit={(values) => {
        const body = cargoBody(item, values);
        return item
          ? apiRequest("PUT", `/shipment/cargo/${item.id}`, body)
          : apiRequest("POST", `/shipment/shipments/${shipment.id}/cargo`, body);
      }}
      onSaved={onSaved}
    />
  );
}

/** DA-1 1.3/1.16: çoklu yük kalemi, fiş/kantar no ve tonaj toplamı. */
export function CargoSection({ shipment }: { shipment: Shipment }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const level = editLevel(shipment.status);
  const canAdd = canDispatch && level === "FULL";
  const canEdit = canDispatch && level !== "NOTES_ONLY";
  const [dialog, setDialog] = useState<{ item: Cargo | null } | null>(null);
  const refresh = () => client.invalidateQueries({ queryKey: ["shipment"] });
  const remove = useMutation({
    mutationFn: (id: string) => apiRequest("DELETE", `/shipment/cargo/${id}`),
    onSuccess: refresh,
  });
  const totals = cargoTotals(shipment);
  const lock = level === "FULL" ? null : cargoLockReason(shipment.status, "description");
  const number = (value: number | null) => (value != null ? formatAmount(value) : "");

  return (
    <Box>
      <SectionHeader title={t("operations.sections.cargo")}>
        {canAdd && (
          <Button variant="outlined" onClick={() => setDialog({ item: null })}>
            {t("operations.action.addCargo")}
          </Button>
        )}
      </SectionHeader>
      {remove.isError && <ErrorState error={remove.error} />}
      {canDispatch && lock && (
        <Alert severity="info" sx={{ mb: 2 }}>
          {t(lock)}
        </Alert>
      )}
      <DataTable
        rows={shipment.cargo}
        rowKey={(row) => row.id}
        columns={[
          {
            id: "description",
            header: t("operations.field.cargoDescription"),
            render: (r) => r.description,
          },
          { id: "quantity", header: t("operations.field.quantity"), render: (r) => r.quantity },
          { id: "packaging", header: t("operations.field.packaging"), render: (r) => r.packaging },
          {
            id: "gross",
            header: t("operations.field.grossWeightKg"),
            align: "right",
            render: (r) => number(r.grossWeightKg),
          },
          {
            id: "tare",
            header: t("operations.field.tareWeightKg"),
            align: "right",
            render: (r) => number(r.tareWeightKg),
          },
          {
            id: "net",
            header: t("operations.field.netWeightKg"),
            align: "right",
            render: (r) => number(r.weightKg),
          },
          { id: "receiptNo", header: t("operations.field.receiptNo"), render: (r) => r.receiptNo },
          {
            id: "weighbridgeNo",
            header: t("operations.field.weighbridgeNo"),
            render: (r) => r.weighbridgeNo,
          },
          {
            id: "adr",
            header: t("operations.field.adrClass"),
            render: (r) => [r.adrClass, r.unNumber].filter(Boolean).join(" · "),
          },
          {
            id: "actions",
            header: t("common.actions"),
            align: "right",
            render: (r) => (
              <Stack direction="row" spacing={1} sx={{ justifyContent: "flex-end" }}>
                {canEdit && (
                  <Button
                    size="small"
                    aria-label={`${r.description} ${t("operations.action.editCargo")}`}
                    onClick={() => setDialog({ item: r })}
                  >
                    {t("common.edit")}
                  </Button>
                )}
                {canAdd && (
                  <Button
                    size="small"
                    color="error"
                    aria-label={`${r.description} ${t("operations.action.removeCargo")}`}
                    onClick={() => remove.mutate(r.id)}
                  >
                    {t("common.delete")}
                  </Button>
                )}
              </Stack>
            ),
          },
        ]}
      />
      <Typography variant="body2" sx={{ mt: 1, fontWeight: 600 }} data-testid="cargo-total">
        {t("operations.field.totalWeight", {
          kg: formatAmount(totals.kg),
          ton: formatAmount(totals.ton),
        })}
      </Typography>
      {dialog && (
        <CargoDialog
          shipment={shipment}
          item={dialog.item}
          onClose={() => setDialog(null)}
          onSaved={() => {
            setDialog(null);
            void refresh();
          }}
        />
      )}
    </Box>
  );
}
