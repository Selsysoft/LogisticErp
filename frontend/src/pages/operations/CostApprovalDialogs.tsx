import { useTranslation } from "react-i18next";
import { ApiError, apiRequest } from "../../api/client";
import { FormDialog, today } from "../finance/common";

/** Sefer gideri onayı (P5-B6 `POST /shipment/costs/{id}/approve`): tarih + vade, cariye borç yazılır. */
export function ApproveCostDialog({
  costId,
  onClose,
  onSaved,
}: {
  costId: string;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  return (
    <FormDialog
      title={t("shipmentMovements.cost.approveTitle")}
      submitLabel={t("shipmentMovements.cost.submitApprove")}
      fields={[
        {
          name: "date",
          label: t("shipmentMovements.cost.date"),
          type: "date",
          required: true,
          defaultValue: today(),
          helperText: t("shipmentMovements.cost.approveHint"),
        },
        {
          name: "dueDate",
          label: t("shipmentMovements.cost.dueDate"),
          type: "date",
          required: true,
          defaultValue: today(),
        },
      ]}
      onClose={onClose}
      onSaved={onSaved}
      onSubmit={async (values) => {
        if (String(values.dueDate) < String(values.date)) {
          throw new ApiError(422, {
            code: "DUE_BEFORE_DATE",
            message: t("shipmentMovements.cost.dueBeforeDate"),
            details: [],
            traceId: "",
          });
        }
        return apiRequest("POST", `/shipment/costs/${costId}/approve`, {
          date: values.date,
          dueDate: values.dueDate,
        });
      }}
    />
  );
}

/**
 * Ters kayıt (POSTED gider) ya da reddetme (OPEN gider): ikisi de `POST /shipment/costs/{id}/reverse`
 * ile tarih + gerekçe gönderir; yalnız başlık ve düğme metni ayrışır.
 */
export function ReverseCostDialog({
  costId,
  reject,
  onClose,
  onSaved,
}: {
  costId: string;
  reject: boolean;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  return (
    <FormDialog
      title={t(
        reject ? "shipmentMovements.cost.rejectTitle" : "shipmentMovements.cost.reverseTitle",
      )}
      submitLabel={t(
        reject ? "shipmentMovements.cost.submitReject" : "shipmentMovements.cost.submitReverse",
      )}
      fields={[
        {
          name: "date",
          label: t("shipmentMovements.cost.date"),
          type: "date",
          required: true,
          defaultValue: today(),
        },
        {
          name: "reason",
          label: t("shipmentMovements.cost.reason"),
          required: true,
        },
      ]}
      onClose={onClose}
      onSaved={onSaved}
      onSubmit={(values) =>
        apiRequest("POST", `/shipment/costs/${costId}/reverse`, {
          date: values.date,
          reason: values.reason,
        })
      }
    />
  );
}
