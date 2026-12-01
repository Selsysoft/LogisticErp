import { Alert, Box, Button, Stack, Typography } from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
import { useDailyRate } from "../finance/dailyRateApi";
import {
  DataTable,
  formatAmount,
  FormDialog,
  QueryState,
  today,
  useCan,
  useConfirm,
  useFunds,
} from "../finance/common";
import {
  PER_DIEM_CURRENCIES,
  PerDiemSuggestion,
  ShipmentPerDiem,
  shipmentPerDiemKey,
} from "../personnel/perdiem/perDiemApi";
import { Shipment } from "./types";

/** Tutar metnini sayıya çevirir (ondalık virgül ya da nokta); geçersizse null. */
function toNumber(text: string | boolean | undefined): number | null {
  if (typeof text !== "string" || text.trim() === "") return null;
  const value = Number(text.trim().replace(",", "."));
  return Number.isFinite(value) ? value : null;
}

/** Günün kuruyla TL karşılığı; kur henüz yoksa "kur yok". `rate` verilirse o kur kullanılır. */
function TlEquivalent({
  amount,
  currency,
  date,
  rate,
}: {
  amount: number | null;
  currency: string | null;
  date: string;
  rate?: number | null;
}) {
  const { t } = useTranslation();
  const daily = useDailyRate(date, currency ?? "");
  if (amount === null || currency === null) return <>—</>;
  if (currency === "TRY") return <>{formatAmount(amount)} TRY</>;
  const used = rate ?? daily.data?.effectiveRate ?? null;
  return used === null ? (
    <>{t("perDiem.section.noRate")}</>
  ) : (
    <>{formatAmount(amount * used)} TRY</>
  );
}

function ApproveDialog({
  shipmentId,
  row,
  onClose,
  onSaved,
}: {
  shipmentId: string;
  row: PerDiemSuggestion;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  return (
    <FormDialog
      title={t("perDiem.section.approveFor", { name: row.driverName })}
      submitLabel={t("perDiem.section.approveSubmit")}
      fields={[
        {
          name: "amount",
          label: t("perDiem.field.amount"),
          type: "amount",
          required: true,
          defaultValue: row.suggestedAmount === null ? "" : String(row.suggestedAmount),
        },
        {
          name: "currency",
          label: t("perDiem.field.currency"),
          type: "select",
          required: true,
          options: PER_DIEM_CURRENCIES.map((value) => ({ value, label: value })),
          defaultValue: row.currency ?? "TRY",
        },
        {
          name: "date",
          label: t("perDiem.field.date"),
          type: "date",
          required: true,
          defaultValue: today(),
        },
        {
          name: "exchangeRate",
          label: t("perDiem.section.rate"),
          type: "amount",
          helperText: t("perDiem.section.rateHint"),
        },
        { name: "note", label: t("perDiem.field.note") },
      ]}
      notice={(current) => (
        <Typography variant="body2">
          {t("perDiem.section.tlLine")}
          <TlEquivalent
            amount={toNumber(current.amount)}
            currency={String(current.currency || "TRY")}
            date={String(current.date || today())}
            rate={toNumber(current.exchangeRate)}
          />
        </Typography>
      )}
      onClose={onClose}
      onSubmit={(form) =>
        apiRequest("POST", `/shipment/shipments/${shipmentId}/per-diem/approve`, {
          driverId: row.driverId,
          amount: Number(form.amount),
          currency: form.currency,
          date: form.date,
          exchangeRate:
            form.currency === "TRY" || !form.exchangeRate ? null : Number(form.exchangeRate),
          note: form.note || null,
        })
      }
      onSaved={onSaved}
    />
  );
}

/**
 * Onaylı hak edişin ödemesi (`POST /personnel/per-diems/{id}/pay`): kasa/banka, tarih, hesabın parası
 * farklıysa çapraz kur (1 birim hak ediş parası = kaç birim hesap parası). Para ve cari hareketi
 * sunucuda SettlementService ile yazılır.
 */
function PayDialog({
  row,
  onClose,
  onSaved,
}: {
  row: PerDiemSuggestion;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const funds = useFunds();
  const currency = row.currency ?? "TRY";
  if (!funds.data) {
    return null;
  }
  const list = funds.data;
  return (
    <FormDialog
      title={t("perDiem.section.payFor", { name: row.driverName })}
      submitLabel={t("perDiem.section.paySubmit")}
      fields={[
        {
          name: "fundAccountId",
          label: t("perDiem.section.fund"),
          type: "select",
          required: true,
          options: list.map((fund) => ({
            value: fund.id,
            label: `${fund.name} (${fund.currency})`,
          })),
        },
        {
          name: "date",
          label: t("perDiem.section.payDate"),
          type: "date",
          required: true,
          defaultValue: today(),
        },
        {
          name: "crossRate",
          label: t("perDiem.section.crossRate"),
          type: "amount",
          helperText: t("perDiem.section.crossRateHint", { currency }),
        },
        { name: "note", label: t("perDiem.field.note") },
      ]}
      notice={() => (
        <Typography variant="body2">
          {t("perDiem.section.payAmount", {
            amount: formatAmount(row.approvedAmount ?? 0),
            currency,
          })}
        </Typography>
      )}
      onClose={onClose}
      onSubmit={(form) => {
        const fund = list.find((f) => f.id === form.fundAccountId);
        const cross = fund !== undefined && fund.currency !== currency && form.crossRate !== "";
        return apiRequest("POST", `/personnel/per-diems/${row.perDiemId}/pay`, {
          fundAccountId: form.fundAccountId,
          date: form.date,
          crossRate: cross ? Number(form.crossRate) : null,
          note: form.note || null,
        });
      }}
      onSaved={onSaved}
    />
  );
}

/**
 * Sefer harcırahı (P8-F3, 9.2): sürücü başına gün x tarife önerisi, döviz tutar ve günün kuruyla TL
 * karşılığı. "Düzelt ve onayla" (PAYROLL_MANAGE) önerilen tutarı değiştirebilir; onay kaydı
 * `POST /shipment/shipments/{id}/per-diem/approve` ile yazılır, defter hareketi sunucuda oluşur.
 */
export function PerDiemSection({ shipment }: { shipment: Shipment }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canManage = useCan("PAYROLL_MANAGE");
  const [approving, setApproving] = useState<PerDiemSuggestion | null>(null);
  const [paying, setPaying] = useState<PerDiemSuggestion | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const confirm = useConfirm({
    title: t("perDiem.section.unpayTitle"),
    confirm: t("perDiem.section.unpay"),
    cancel: t("perDiem.section.cancel"),
  });
  const refresh = () => {
    void client.invalidateQueries({ queryKey: shipmentPerDiemKey(shipment.id) });
    void client.invalidateQueries({ queryKey: ["personnel", "per-diems"] });
    void client.invalidateQueries({ queryKey: ["shipment"] });
  };
  const unpay = useMutation({
    mutationFn: (row: PerDiemSuggestion) =>
      apiRequest("POST", `/personnel/per-diems/${row.perDiemId}/unpay`, { date: today() }),
    onSuccess: () => {
      setNotice(t("perDiem.section.unpaidNotice"));
      refresh();
    },
  });
  const query = useQuery({
    queryKey: shipmentPerDiemKey(shipment.id),
    queryFn: () => apiGet<ShipmentPerDiem>(`/shipment/shipments/${shipment.id}/per-diem`),
  });
  const data = query.data;
  const today_ = today();

  return (
    <Box component="section" aria-labelledby="harcirah-baslik" sx={{ mt: 3 }}>
      <Typography variant="h6" component="h2" id="harcirah-baslik" sx={{ mb: 1 }}>
        {t("perDiem.section.title")}
        {data?.scope
          ? ` — ${t("perDiem.section.scope", { scope: t(`perDiem.scope.${data.scope}`) })}`
          : ""}
      </Typography>
      <QueryState isPending={query.isPending} error={query.error} />
      {data && !data.delivered && (
        <Alert severity="info" sx={{ mb: 1 }}>
          {t("perDiem.section.notDelivered")}
        </Alert>
      )}
      {notice && (
        <Alert severity="success" role="status" sx={{ mb: 1 }}>
          {notice}
        </Alert>
      )}
      <QueryState isPending={false} error={unpay.error} />
      {data && (
        <DataTable
          rows={data.drivers}
          rowKey={(row) => row.driverId}
          empty={{
            title: t("perDiem.section.empty"),
            description: t("perDiem.section.emptyHint"),
          }}
          columns={[
            { id: "driver", header: t("perDiem.section.driverCol"), render: (r) => r.driverName },
            {
              id: "days",
              header: t("perDiem.section.days"),
              align: "right",
              render: (r) => r.days,
            },
            {
              id: "tariff",
              header: t("perDiem.section.tariff"),
              align: "right",
              render: (r) =>
                r.tariffAmount === null
                  ? t("perDiem.section.noTariff")
                  : `${formatAmount(r.tariffAmount)} ${r.currency ?? ""}`,
            },
            {
              id: "suggested",
              header: t("perDiem.section.suggested"),
              align: "right",
              render: (r) =>
                r.suggestedAmount === null
                  ? "—"
                  : `${formatAmount(r.suggestedAmount)} ${r.currency ?? ""}`,
            },
            {
              id: "tl",
              header: t("perDiem.section.tl"),
              align: "right",
              render: (r) => (
                <TlEquivalent
                  amount={r.approvedAmount ?? r.suggestedAmount}
                  currency={r.currency}
                  date={today_}
                />
              ),
            },
            {
              id: "status",
              header: t("perDiem.section.status"),
              render: (r) =>
                r.status ? t(`perDiem.section.status_${r.status}`) : t("perDiem.section.pending"),
            },
            {
              id: "actions",
              header: t("perDiem.columns.actions"),
              render: (r) => {
                if (!canManage) return null;
                if (data.delivered && r.perDiemId === null) {
                  return (
                    <Button
                      size="small"
                      aria-label={`${t("perDiem.section.approve")} — ${r.driverName}`}
                      onClick={() => {
                        setNotice(null);
                        setApproving(r);
                      }}
                    >
                      {t("perDiem.section.approve")}
                    </Button>
                  );
                }
                if (r.status === "APPROVED") {
                  return (
                    <Button
                      size="small"
                      aria-label={`${t("perDiem.section.pay")} — ${r.driverName}`}
                      onClick={() => {
                        setNotice(null);
                        setPaying(r);
                      }}
                    >
                      {t("perDiem.section.pay")}
                    </Button>
                  );
                }
                if (r.status === "PAID") {
                  return (
                    <Stack direction="row">
                      <Button
                        size="small"
                        disabled={unpay.isPending}
                        aria-label={`${t("perDiem.section.unpay")} — ${r.driverName}`}
                        onClick={async () => {
                          setNotice(null);
                          if (await confirm.ask(t("perDiem.section.unpayText"))) {
                            unpay.mutate(r);
                          }
                        }}
                      >
                        {t("perDiem.section.unpay")}
                      </Button>
                    </Stack>
                  );
                }
                return null;
              },
            },
          ]}
        />
      )}
      {approving && (
        <ApproveDialog
          shipmentId={shipment.id}
          row={approving}
          onClose={() => setApproving(null)}
          onSaved={() => {
            setApproving(null);
            setNotice(t("perDiem.section.approvedNotice"));
            refresh();
          }}
        />
      )}
      {paying && (
        <PayDialog
          row={paying}
          onClose={() => setPaying(null)}
          onSaved={() => {
            setPaying(null);
            setNotice(t("perDiem.section.paidNotice"));
            refresh();
          }}
        />
      )}
      {confirm.dialog}
    </Box>
  );
}
