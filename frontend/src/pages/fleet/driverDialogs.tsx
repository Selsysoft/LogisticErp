import { useQueryClient } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { apiRequest } from "../../api/client";
import { FieldDef, FormDialog, today, useCurrencies } from "../finance/common";
import { Driver, OFFICE_CHANNELS } from "./types";

/**
 * Sürücü satırı ⋮ menüsünün diyalogları (P4b-F2, karar 8). P4b-F3a: avans öde, avans talebi,
 * maaş/prim/harcırah ödemesi ve izin kaydı `advance/RequestDialogs`'taki tam diyaloglara bağlandı
 * (yükleme göstergesi, kilitli iş yeri, başarı bildirimi, isteğe bağlı sefer); burada yalnız ofisten
 * masraf girişi kalır (F4 geliştirir).
 */
export {
  AdvancePayDialog,
  AdvanceRequestDialog,
  DriverPaymentDialog,
  LeaveRequestDialog,
} from "./advance/RequestDialogs";

const D = "fleet.driverOps";

/** Ofisten girilen sürücü masrafı türleri (`CostKind`; taşeron hariç). */
const DRIVER_EXPENSE_KINDS = ["FUEL", "ADBLUE", "TOLL", "PER_DIEM", "BORDER_FEE", "OTHER"] as const;

type DialogProps = { driver: Driver; onClose: () => void };

function useChannelField(): FieldDef {
  const { t } = useTranslation();
  return {
    name: "channel",
    label: t(`${D}.field.channel`),
    type: "select",
    required: true,
    defaultValue: "PHONE",
    options: OFFICE_CHANNELS.map((value) => ({ value, label: t(`${D}.channel.${value}`) })),
  };
}

function useCurrencyField(): FieldDef | null {
  const { t } = useTranslation();
  const currencies = useCurrencies();
  if (!currencies.data) return null;
  return {
    name: "currency",
    label: t("finance.field.currency"),
    type: "select",
    required: true,
    defaultValue: "TRY",
    options: currencies.data.map((item) => ({ value: item.code, label: item.code })),
  };
}

const refreshKeys = (client: ReturnType<typeof useQueryClient>) => {
  void client.invalidateQueries({ queryKey: ["fleet"] });
  void client.invalidateQueries({ queryKey: ["finance"] });
};

/**
 * Masraf gir (SHIPMENT_DISPATCH): sürücünün kendi cebinden ödediği masraf ofisten kaydedilir
 * (`POST /shipment/driver-expenses`), onaya düşer. Araç sürücünün güncel aracıdır; sefer ve pay
 * dağıtımı F4'ün masraf formundadır.
 */
export function DriverExpenseDialog({ driver, onClose }: DialogProps) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const channel = useChannelField();
  const currency = useCurrencyField();
  if (!currency) return null;
  return (
    <FormDialog
      title={t(`${D}.expenseTitle`, { name: driver.fullName })}
      fields={[
        {
          name: "kind",
          label: t("operations.field.costKind"),
          type: "select",
          required: true,
          defaultValue: "FUEL",
          options: DRIVER_EXPENSE_KINDS.map((value) => ({
            value,
            label: t(`operations.costKind.${value}`),
          })),
        },
        { name: "amount", label: t("finance.field.amount"), type: "amount", required: true },
        currency,
        {
          name: "date",
          label: t("finance.field.date"),
          type: "date",
          required: true,
          defaultValue: today(),
        },
        { name: "receiptNo", label: t(`${D}.field.receiptNo`) },
        { name: "description", label: t("finance.field.description") },
        channel,
        {
          name: "allowDuplicate",
          label: t(`${D}.field.allowDuplicate`),
          type: "checkbox",
          helperText: t(`${D}.allowDuplicateHelp`),
        },
      ]}
      onClose={onClose}
      onSubmit={(values, flags) =>
        apiRequest("POST", "/shipment/driver-expenses", {
          driverId: driver.id,
          vehicleId: driver.currentVehicleId ?? null,
          kind: values.kind,
          money: { amount: values.amount, currency: values.currency },
          date: values.date,
          receiptNo: values.receiptNo || null,
          description: values.description || null,
          channel: values.channel,
          allowDuplicate: flags.allowDuplicate || undefined,
        })
      }
      onSaved={() => {
        onClose();
        refreshKeys(client);
        void client.invalidateQueries({ queryKey: ["operations"] });
      }}
    />
  );
}
