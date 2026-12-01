import { Alert, Box, Button, Typography } from "@mui/material";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { ChangeEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest, apiUpload } from "../../api/client";
import { orNull } from "../crm/common";
import { FormDialog, QueryState, SectionHeader, useCan } from "../finance/common";
import { formatDateTime, localDateTime, toInstant } from "./common";
import { DeliveryIssueChip } from "./DeliveryIssueChip";
import { UploadDialog } from "./ShipmentFilesSection";
import { Pod, Shipment } from "./types";

const quantityFormat = new Intl.NumberFormat("tr-TR", { maximumFractionDigits: 3 });
const formatQuantity = (value: number | null | undefined) =>
  value === null || value === undefined ? "—" : quantityFormat.format(value);

/** Form metnini sayıya çevirir (virgül ya da nokta); boş metin null. */
const toNumber = (value: unknown) => {
  const text = typeof value === "string" ? value.trim().replace(",", ".") : "";
  return text === "" ? null : Number(text);
};

/** Yük miktarı: sunucunun teslim özeti varsa o, yoksa yük kalemlerinin miktar toplamı (yoksa null). */
function loadQuantityOf(shipment: Shipment): number | null {
  const fromSummary = shipment.delivery?.loadQuantity;
  if (fromSummary !== null && fromSummary !== undefined) return fromSummary;
  const quantities = (shipment.cargo ?? []).map((item) => item.quantity);
  return quantities.some((quantity) => quantity !== null && quantity !== undefined)
    ? quantities.reduce<number>((sum, quantity) => sum + (quantity ?? 0), 0)
    : null;
}

/**
 * Teslim kanıtı (POD): sefer ayrıntı sayfasında ve sefer çekmecesinin "Teslim" sekmesinde (D-16) aynı
 * bileşen. Kayıt "Teslim edildi" adımını açar; adım listesi sefer yanıtından yenilenir. Teslim belgesi
 * (imzalı irsaliye vb.) İSTEĞE BAĞLIDIR (P5-F4, 1.12): yüklenmezse teslim yine tamamlanır ve sefer
 * "Teslim belgesi yok" uyarısını (sarı eksik ikonu) taşır; belge sonradan Belgeler sekmesinden eklenir.
 * P16 (1.33): teslim edilen/eksik miktar, kantar ağırlığı ve hasar bilgisi; teslimden sonra da girilir.
 */
export function PodSection({ shipment }: { shipment: Shipment }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const [editing, setEditing] = useState(false);
  const [document, setDocument] = useState<File | null>(null);
  const [uploadFailed, setUploadFailed] = useState(false);
  const [photoOpen, setPhotoOpen] = useState(false);
  const loadQuantity = loadQuantityOf(shipment);
  const pod = useQuery({
    queryKey: ["shipment", "pod", shipment.id],
    queryFn: async () =>
      (await apiGet<Pod | undefined>(`/shipment/shipments/${shipment.id}/pod`)) ?? null,
  });
  // Teslimden sonra da girilir: eksik/hasar bildirimi geç gelebilir.
  const allowed =
    shipment.status === "LOADED" ||
    shipment.status === "IN_TRANSIT" ||
    shipment.status === "DELIVERED";

  return (
    <Box>
      <SectionHeader title={t("operations.sections.pod")}>
        {canDispatch && pod.data && (
          <Button variant="outlined" onClick={() => setPhotoOpen(true)}>
            {t("operations.delivery.addPhoto")}
          </Button>
        )}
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
        <Box>
          <Typography variant="body2">
            {pod.data.recipientName} · {formatDateTime(pod.data.deliveredAt)}
            {pod.data.note ? ` · ${pod.data.note}` : ""}
          </Typography>
          <Box sx={{ display: "flex", flexWrap: "wrap", alignItems: "center", gap: 1, mt: 0.5 }}>
            <DeliveryIssueChip issue={pod.data.deliveryIssue} />
            {(pod.data.deliveredQuantity != null || pod.data.missingQuantity != null) && (
              <Typography variant="body2" data-testid="delivery-summary">
                {t("operations.delivery.summary", {
                  load: formatQuantity(loadQuantity),
                  delivered: formatQuantity(pod.data.deliveredQuantity),
                  missing: formatQuantity(pod.data.missingQuantity),
                })}
              </Typography>
            )}
            {pod.data.deliveredWeightKg != null && (
              <Typography variant="body2">
                {t("operations.delivery.weight", {
                  kg: formatQuantity(pod.data.deliveredWeightKg),
                })}
              </Typography>
            )}
          </Box>
          {pod.data.damageNote && (
            <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5 }}>
              {pod.data.damageNote}
            </Typography>
          )}
        </Box>
      )}
      {photoOpen && (
        <UploadDialog
          shipmentId={shipment.id}
          presetTypeCode="DAMAGE_PHOTO"
          onClose={() => setPhotoOpen(false)}
          onSaved={() => {
            setPhotoOpen(false);
            void client.invalidateQueries({ queryKey: ["shipment"] });
          }}
        />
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
            {
              name: "deliveredQuantity",
              label: t("operations.delivery.deliveredQuantity"),
              type: "amount",
              defaultValue: pod.data?.deliveredQuantity?.toString() ?? "",
            },
            {
              name: "missingQuantity",
              label: t("operations.delivery.missingQuantity"),
              type: "amount",
              defaultValue: pod.data?.missingQuantity?.toString() ?? "",
            },
            {
              name: "deliveredWeightKg",
              label: t("operations.delivery.deliveredWeightKg"),
              type: "amount",
              defaultValue: pod.data?.deliveredWeightKg?.toString() ?? "",
            },
            {
              name: "damaged",
              label: t("operations.delivery.damaged"),
              type: "checkbox",
              defaultValue: pod.data?.damaged ?? false,
            },
            {
              name: "damageNote",
              label: t("operations.delivery.damageNote"),
              visibleWhen: (values) => values.damaged === true,
              defaultValue: pod.data?.damageNote ?? "",
            },
          ]}
          onClose={() => {
            setEditing(false);
            setDocument(null);
          }}
          notice={(values) => (
            <Box>
              {loadQuantity !== null && (
                <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
                  {t("operations.delivery.loadQuantity", {
                    quantity: formatQuantity(loadQuantity),
                  })}
                </Typography>
              )}
              {loadQuantity !== null && (toNumber(values.missingQuantity) ?? 0) > loadQuantity && (
                <Alert severity="warning" sx={{ mb: 1 }}>
                  {t("operations.delivery.missingExceeds", {
                    quantity: formatQuantity(loadQuantity),
                  })}
                </Alert>
              )}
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
          onSubmit={async (values, flags) => {
            const damaged = flags.damaged === true;
            await apiRequest("POST", `/shipment/shipments/${shipment.id}/pod`, {
              recipientName: values.recipientName,
              deliveredAt: toInstant(values.deliveredAt),
              note: orNull(values.note),
              deliveredQuantity: toNumber(values.deliveredQuantity),
              missingQuantity: toNumber(values.missingQuantity),
              deliveredWeightKg: toNumber(values.deliveredWeightKg),
              // Her zaman gönderilir: kapalıysa önceki hasar işareti de kalkar.
              damaged,
              damageNote: damaged ? orNull(values.damageNote) : null,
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
