import { Box, Button, Typography } from "@mui/material";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
import { orNull } from "../crm/common";
import { FormDialog, QueryState, SectionHeader, useCan } from "../finance/common";
import { formatDateTime, localDateTime, toInstant } from "./common";
import { Pod, Shipment } from "./types";

/**
 * Teslim kanıtı (POD): sefer ayrıntı sayfasında ve sefer çekmecesinin "Teslim" sekmesinde (D-16) aynı
 * bileşen. Kayıt "Teslim edildi" adımını açar; adım listesi sefer yanıtından yenilenir.
 */
export function PodSection({ shipment }: { shipment: Shipment }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const [editing, setEditing] = useState(false);
  const pod = useQuery({
    queryKey: ["shipment", "pod", shipment.id],
    queryFn: async () =>
      (await apiGet<Pod | undefined>(`/shipment/shipments/${shipment.id}/pod`)) ?? null,
  });
  const allowed = shipment.status === "LOADED" || shipment.status === "IN_TRANSIT";

  return (
    <Box>
      <SectionHeader title={t("operations.sections.pod")}>
        {canDispatch && allowed && (
          <Button variant="outlined" onClick={() => setEditing(true)}>
            {t("operations.action.savePod")}
          </Button>
        )}
      </SectionHeader>
      <QueryState isPending={pod.isPending} error={pod.error} />
      {pod.data && (
        <Typography variant="body2">
          {pod.data.recipientName} · {formatDateTime(pod.data.deliveredAt)}
          {pod.data.note ? ` · ${pod.data.note}` : ""}
        </Typography>
      )}
      {editing && (
        <FormDialog
          title={t("operations.action.savePod")}
          fields={[
            {
              name: "recipientName",
              label: t("operations.field.recipientName"),
              required: true,
              defaultValue: pod.data?.recipientName ?? "",
            },
            {
              name: "deliveredAt",
              label: t("operations.field.deliveredAt"),
              type: "datetime",
              required: true,
              defaultValue: localDateTime(),
            },
            { name: "note", label: t("operations.field.note") },
          ]}
          onClose={() => setEditing(false)}
          onSubmit={(values) =>
            apiRequest("POST", `/shipment/shipments/${shipment.id}/pod`, {
              recipientName: values.recipientName,
              deliveredAt: toInstant(values.deliveredAt),
              note: orNull(values.note),
            })
          }
          onSaved={() => {
            setEditing(false);
            // Teslim kanıtı sonraki adımı (Teslim edildi) açar; nextSteps sefer yanıtından gelir.
            void client.invalidateQueries({ queryKey: ["shipment"] });
          }}
        />
      )}
    </Box>
  );
}
