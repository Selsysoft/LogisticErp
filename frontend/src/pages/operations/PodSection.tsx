import { Alert, Box, Button, Typography } from "@mui/material";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { ChangeEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest, apiUpload } from "../../api/client";
import { orNull } from "../crm/common";
import { FormDialog, QueryState, SectionHeader, useCan } from "../finance/common";
import { formatDateTime, localDateTime, toInstant } from "./common";
import { Pod, Shipment } from "./types";

/**
 * Teslim kanıtı (POD): sefer ayrıntı sayfasında ve sefer çekmecesinin "Teslim" sekmesinde (D-16) aynı
 * bileşen. Kayıt "Teslim edildi" adımını açar; adım listesi sefer yanıtından yenilenir. Teslim belgesi
 * (imzalı irsaliye vb.) İSTEĞE BAĞLIDIR (P5-F4, 1.12): yüklenmezse teslim yine tamamlanır ve sefer
 * "Teslim belgesi yok" uyarısını (sarı eksik ikonu) taşır; belge sonradan Belgeler sekmesinden eklenir.
 */
export function PodSection({ shipment }: { shipment: Shipment }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const [editing, setEditing] = useState(false);
  const [document, setDocument] = useState<File | null>(null);
  const [uploadFailed, setUploadFailed] = useState(false);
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
      {uploadFailed && (
        <Alert severity="warning" role="alert" sx={{ mb: 1 }}>
          {t("completeness.pod.uploadFailed")}
        </Alert>
      )}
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
          onClose={() => {
            setEditing(false);
            setDocument(null);
          }}
          notice={() => (
            <Box>
              <Button variant="outlined" component="label" size="small">
                {t("completeness.pod.chooseDocument")}
                <input
                  hidden
                  type="file"
                  accept=".pdf,.png,.jpg,.jpeg"
                  onChange={(event: ChangeEvent<HTMLInputElement>) =>
                    setDocument(event.target.files?.[0] ?? null)
                  }
                />
              </Button>
              <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5 }}>
                {document ? document.name : t("completeness.pod.documentHint")}
              </Typography>
            </Box>
          )}
          onSubmit={async (values) => {
            await apiRequest("POST", `/shipment/shipments/${shipment.id}/pod`, {
              recipientName: values.recipientName,
              deliveredAt: toInstant(values.deliveredAt),
              note: orNull(values.note),
            });
            // Belge isteğe bağlı: yükleme başarısız olsa da teslim kaydı geçerlidir (uyarı gösterilir).
            if (document) {
              const form = new FormData();
              form.append("file", document);
              try {
                await apiUpload(`/files?ownerType=SHIPMENT&ownerId=${shipment.id}`, form);
                setUploadFailed(false);
              } catch {
                setUploadFailed(true);
              }
            }
          }}
          onSaved={() => {
            setEditing(false);
            setDocument(null);
            // Teslim kanıtı sonraki adımı (Teslim edildi) açar; nextSteps sefer yanıtından gelir.
            void client.invalidateQueries({ queryKey: ["shipment"] });
          }}
        />
      )}
    </Box>
  );
}
