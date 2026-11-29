import {
  Alert,
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Link,
  Stack,
} from "@mui/material";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { ApiError, apiGet, apiRequest } from "../../api/client";
import { branchOptions } from "../finance/branchOptions";
import {
  DataTable,
  FieldDef,
  FormDialog,
  QueryState,
  SectionHeader,
  SubmitCancelled,
  useBranchOptions,
  useCan,
} from "../finance/common";
import { localDateTime, toInstant, formatDateTime } from "../operations/common";
import { orNull } from "./common";
import { Quote, QuoteConversion, QuoteDelivery } from "./types";

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const MAX_RECIPIENTS = 10;

/** Virgül, noktalı virgül ya da boşlukla ayrılmış adresler; geçersizse null. */
export function parseRecipients(value: string): string[] | null {
  const list = value
    .split(/[\s,;]+/)
    .map((item) => item.trim())
    .filter(Boolean);
  if (list.length === 0 || list.length > MAX_RECIPIENTS || !list.every((x) => EMAIL.test(x))) {
    return null;
  }
  return list;
}

/** DA-1 1.4: teklifi PDF ekli e-postayla gönderir (taslak bu eylemle gönderilmiş sayılır). */
export function QuoteEmailAction({ quote }: { quote: Quote }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("CRM_EDIT");
  const [open, setOpen] = useState(false);
  const [result, setResult] = useState<QuoteDelivery[] | null>(null);
  const sent = useRef<QuoteDelivery[]>([]);
  if (!canEdit || !["DRAFT", "SENT", "ACCEPTED"].includes(quote.status)) {
    return null;
  }
  const failed = result?.filter((row) => row.status === "FAILED").length ?? 0;
  return (
    <>
      <Button variant="outlined" onClick={() => setOpen(true)}>
        {t("crm.quoteEmail.action")}
      </Button>
      {result && (
        <Alert
          severity={failed > 0 ? "warning" : "success"}
          role="status"
          onClose={() => setResult(null)}
          sx={{ width: "100%" }}
        >
          {t("crm.quoteEmail.result", { sent: result.length - failed, failed })}
        </Alert>
      )}
      {open && (
        <FormDialog
          title={t("crm.quoteEmail.action")}
          submitLabel={t("crm.quoteEmail.action")}
          fields={[
            {
              name: "recipients",
              label: t("crm.quoteEmail.recipients"),
              required: true,
              helperText: t("crm.quoteEmail.recipientsHelp"),
            },
            {
              name: "subject",
              label: t("crm.quoteEmail.subject"),
              helperText: t("crm.quoteEmail.subjectHelp", { number: quote.number }),
            },
            {
              name: "message",
              label: t("crm.quoteEmail.message"),
              helperText: t("crm.quoteEmail.messageHelp"),
            },
          ]}
          notice={() =>
            quote.status === "DRAFT" ? (
              <Alert severity="info">{t("crm.quoteEmail.draftNotice")}</Alert>
            ) : null
          }
          onClose={() => setOpen(false)}
          onSubmit={async (values) => {
            const recipients = parseRecipients(values.recipients);
            if (!recipients || values.message.length > 2000) {
              throw new Error(t("crm.quoteEmail.recipientsInvalid"));
            }
            sent.current = await apiRequest<QuoteDelivery[]>(
              "POST",
              `/crm/quotes/${quote.id}/email`,
              {
                recipients,
                subject: orNull(values.subject),
                message: orNull(values.message),
              },
            );
          }}
          onSaved={() => {
            setOpen(false);
            setResult(sent.current);
            void client.invalidateQueries({ queryKey: ["crm"] });
          }}
        />
      )}
    </>
  );
}

/** Gönderim geçmişi (yeniden eskiye). */
export function QuoteDeliveriesSection({ quoteId }: { quoteId: string }) {
  const { t } = useTranslation();
  const deliveries = useQuery({
    queryKey: ["crm", "quotes", "deliveries", quoteId],
    queryFn: () => apiGet<QuoteDelivery[]>(`/crm/quotes/${quoteId}/deliveries`),
  });
  if (deliveries.data?.length === 0) {
    return null;
  }
  return (
    <Box>
      <SectionHeader title={t("crm.quoteEmail.deliveries")} />
      <QueryState isPending={deliveries.isPending} error={deliveries.error} />
      {deliveries.data && (
        <DataTable
          rows={deliveries.data}
          rowKey={(row) => row.id}
          columns={[
            { id: "recipient", header: t("crm.quoteEmail.recipients"), render: (r) => r.recipient },
            { id: "subject", header: t("crm.quoteEmail.subject"), render: (r) => r.subject },
            { id: "file", header: t("crm.field.file"), render: (r) => r.fileName },
            {
              id: "status",
              header: t("finance.field.status"),
              render: (r) => t(`crm.quoteEmail.status.${r.status}`),
            },
            { id: "sentBy", header: t("crm.quoteEmail.sentBy"), render: (r) => r.sentBy },
            {
              id: "sentAt",
              header: t("crm.quoteEmail.sentAt"),
              render: (r) => formatDateTime(r.sentAt),
            },
          ]}
        />
      )}
    </Box>
  );
}

/** DA-1 1.5: kabul edilmiş tekliften tek eylemle sefer (her satır bir sefer, durum QUOTED). */
export function QuoteConvertAction({ quote }: { quote: Quote }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const { branches, multiCompany } = useBranchOptions();
  const [open, setOpen] = useState(false);
  const [created, setCreated] = useState<QuoteConversion | null>(null);
  const response = useRef<QuoteConversion | null>(null);
  // P9-B5: başka iş yerinde aynı sefer tanımı varsa 409 gelir; onaylanınca confirmDuplicate ile yinelenir.
  const [duplicate, setDuplicate] = useState<{ payload: object; branches: string } | null>(null);
  const [retrying, setRetrying] = useState(false);
  if (!canDispatch || quote.status !== "ACCEPTED") {
    return null;
  }
  const lineField = (id: string) => `line_${id}`;
  const fields: FieldDef[] = [
    {
      name: "branchId",
      label: t("finance.field.branch"),
      type: "select",
      required: true,
      // İş yerinin şirketi teklifin şirketi olmalı (aksi 422 COMPANY_MISMATCH).
      options: branchOptions(branches.data ?? [], {
        companyId: quote.companyId,
        multiCompany,
      }),
    },
    {
      name: "plannedPickup",
      label: t("operations.field.plannedPickup"),
      type: "datetime",
      required: true,
      defaultValue: localDateTime(1),
    },
    {
      name: "plannedDelivery",
      label: t("operations.field.plannedDelivery"),
      type: "datetime",
      required: true,
      defaultValue: localDateTime(2),
    },
    ...quote.lines.map((line): FieldDef => ({
      name: lineField(line.id),
      label: `${line.origin} → ${line.destination}${line.vehicleType ? ` · ${line.vehicleType}` : ""}`,
      type: "checkbox",
      defaultValue: true,
    })),
  ];
  return (
    <>
      <Button variant="contained" onClick={() => setOpen(true)}>
        {t("crm.quoteConvert.action")}
      </Button>
      {created && (
        <Alert
          severity="success"
          role="status"
          onClose={() => setCreated(null)}
          sx={{ width: "100%" }}
        >
          {t("crm.quoteConvert.done", { count: created.shipments.length })}{" "}
          <Stack
            component="span"
            direction="row"
            spacing={1}
            useFlexGap
            sx={{ display: "inline-flex", flexWrap: "wrap" }}
          >
            {created.shipments.map((shipment) => (
              <Link
                key={shipment.id}
                component={RouterLink}
                to={`/operations/shipments?sefer=${shipment.id}&sekme=genel`}
              >
                {shipment.number}
              </Link>
            ))}
          </Stack>
        </Alert>
      )}
      {open && (
        <FormDialog
          title={t("crm.quoteConvert.action")}
          submitLabel={t("crm.quoteConvert.action")}
          fields={fields}
          notice={() => <Alert severity="info">{t("crm.quoteConvert.linesHelp")}</Alert>}
          onClose={() => setOpen(false)}
          onSubmit={async (values, flags) => {
            const lineIds = quote.lines
              .filter((line) => flags[lineField(line.id)])
              .map((l) => l.id);
            if (lineIds.length === 0) {
              throw new Error(t("crm.quoteConvert.linesRequired"));
            }
            const payload = {
              branchId: values.branchId,
              plannedPickup: toInstant(values.plannedPickup),
              plannedDelivery: toInstant(values.plannedDelivery),
              // Tüm satırlar seçiliyse liste gönderilmez (sunucu tüm satırları alır).
              lineIds: lineIds.length === quote.lines.length ? null : lineIds,
            };
            try {
              response.current = await apiRequest<QuoteConversion>(
                "POST",
                `/crm/quotes/${quote.id}/shipments`,
                { ...payload, confirmDuplicate: false },
              );
            } catch (error) {
              if (error instanceof ApiError && error.body.code === "DUPLICATE_TRIP_OTHER_BRANCH") {
                const branches = (error.body.details ?? [])
                  .map((detail) => detail.replace(/^branch=/, ""))
                  .join(", ");
                setDuplicate({ payload, branches });
                throw new SubmitCancelled();
              }
              throw error;
            }
          }}
          onSaved={() => {
            setOpen(false);
            setCreated(response.current);
            void client.invalidateQueries({ queryKey: ["shipment"] });
          }}
        />
      )}
      {duplicate && (
        <Dialog open fullWidth maxWidth="xs" aria-labelledby="quote-duplicate-title">
          <DialogTitle id="quote-duplicate-title">
            {t("crm.quoteConvert.duplicateTitle")}
          </DialogTitle>
          <DialogContent>
            <Alert severity="warning" role="alert">
              {t("operations.newShipment.duplicateWarning", { branches: duplicate.branches })}
            </Alert>
          </DialogContent>
          <DialogActions>
            <Button type="button" disabled={retrying} onClick={() => setDuplicate(null)}>
              {t("common.cancel")}
            </Button>
            <Button
              type="button"
              variant="contained"
              loading={retrying}
              onClick={async () => {
                setRetrying(true);
                try {
                  response.current = await apiRequest<QuoteConversion>(
                    "POST",
                    `/crm/quotes/${quote.id}/shipments`,
                    { ...duplicate.payload, confirmDuplicate: true },
                  );
                  setDuplicate(null);
                  setOpen(false);
                  setCreated(response.current);
                  void client.invalidateQueries({ queryKey: ["shipment"] });
                } catch {
                  setDuplicate(null);
                } finally {
                  setRetrying(false);
                }
              }}
            >
              {t("operations.newShipment.duplicateConfirm")}
            </Button>
          </DialogActions>
        </Dialog>
      )}
    </>
  );
}
