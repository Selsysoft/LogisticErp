import { useQuery } from "@tanstack/react-query";
import { TFunction } from "i18next";
import { apiGet } from "../../api/client";
import { FieldDef, formatAmount } from "../finance/common";
import { RebillOwner, RebillSummary } from "./types";

export const REBILL_OWNERS: RebillOwner[] = ["OURS", "CUSTOMER"];

/**
 * Masrafın sahibi alanları (P4-UI2b, 1.40): "Bize ait / Müşteriye yansıtılacak" ve yansıtılacak
 * müşteri. Müşteri seçimi yalnız "Müşteriye yansıtılacak"ta listelenir (aksi hâlde seçim temizlenir).
 * `optional` seçenekte boş değer "sunucu varsayılanı" anlamına gelir (araç masrafına bağlı gider).
 */
export function rebillFields(
  t: TFunction,
  customers: { id: string; label: string }[],
  options: { optional?: boolean; accountHint?: string } = {},
): FieldDef[] {
  return [
    {
      name: "rebill",
      label: t("operations.rebill.owner"),
      type: "select",
      required: !options.optional,
      defaultValue: options.optional ? "" : "OURS",
      helperText: options.optional ? t("operations.rebill.ownerDefault") : undefined,
      options: REBILL_OWNERS.map((owner) => ({
        value: owner,
        label: t(`operations.rebill.ownerValue.${owner}`),
      })),
    },
    {
      name: "rebillAccountId",
      label: t("operations.rebill.account"),
      type: "select",
      helperText: options.accountHint ?? t("operations.rebill.accountHint"),
      optionsFrom: (values) =>
        values.rebill === "CUSTOMER"
          ? customers.map((customer) => ({ value: customer.id, label: customer.label }))
          : [],
    },
  ];
}

/** Form değerlerinden gövde alanları: boş sahip gönderilmez; müşteri yalnız CUSTOMER'da. */
export function rebillBody(values: Record<string, string>): {
  rebill?: RebillOwner;
  rebillAccountId?: string | null;
} {
  const owner = values.rebill as RebillOwner | "";
  if (!owner) {
    return {};
  }
  return {
    rebill: owner,
    rebillAccountId: owner === "CUSTOMER" && values.rebillAccountId ? values.rebillAccountId : null,
  };
}

/** `IssueInvoiceRequest` gövdesi: ek kalem yoksa `rebillCostIds` gönderilmez. */
export function issueInvoiceBody(
  values: { invoiceDate: string; dueDate: string; exchangeRate?: string; rebillTaxRateId?: string },
  rebillCostIds: string[],
) {
  const rate = (values.exchangeRate ?? "").trim();
  return {
    invoiceDate: values.invoiceDate,
    dueDate: values.dueDate,
    exchangeRate: rate === "" ? null : rate,
    ...(rebillCostIds.length > 0
      ? { rebillCostIds, rebillTaxRateId: values.rebillTaxRateId || null }
      : {}),
  };
}

/** "3 gider · 1.250,00 TL" kısa özeti (döviz kırılımı ayrı). */
export function rebillSummaryText(t: TFunction, summary: RebillSummary) {
  const foreign = summary.totals
    .filter((total) => total.currency !== "TRY")
    .map((total) => `${formatAmount(total.amount)} ${total.currency}`);
  return t("operations.rebill.summary", {
    count: summary.count,
    total: formatAmount(summary.totalTl),
    foreign: foreign.length > 0 ? ` (${foreign.join(", ")})` : "",
  });
}

/** `GET /shipment/rebill-costs/summary`; seferin ya da aracın faturalanmamış yansıtılacak giderleri. */
export function useRebillSummary(
  params: { shipmentId?: string; vehicleId?: string },
  enabled = true,
) {
  const query = new URLSearchParams();
  if (params.shipmentId) query.set("shipmentId", params.shipmentId);
  if (params.vehicleId) query.set("vehicleId", params.vehicleId);
  return useQuery({
    queryKey: ["shipment", "rebill", "summary", query.toString()],
    queryFn: () => apiGet<RebillSummary>(`/shipment/rebill-costs/summary?${query}`),
    enabled,
  });
}
