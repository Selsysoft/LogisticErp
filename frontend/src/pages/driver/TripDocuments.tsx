import { Button, List, ListItem, ListItemText, Stack, Typography } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiBlob, apiGet } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";

export type TripDocumentKind = "CMR" | "WAYBILL" | "SIGNATURE" | "DELIVERY_PHOTO";

/** Şema `DriverTripDocument` (`GET /driver/trips/{id}/documents`). */
export interface DriverTripDocument {
  kind: TripDocumentKind;
  /** CMR'da null: PDF ayrı uçtan üretilir. */
  fileId: string | null;
  fileName: string;
  contentType: string;
  createdAt: string | null;
}

export function documentPath(tripId: string, document: DriverTripDocument) {
  return document.kind === "CMR"
    ? `/driver/trips/${tripId}/documents/cmr`
    : `/driver/trips/${tripId}/documents/files/${document.fileId}`;
}

/**
 * Dosyanın kendisini paylaşır (sofor.md SFR-061 a): `navigator.canShare({files})` varsa Web
 * Share, yoksa indirme. Süreli dış bağlantı yok. Dönen değer yapılan işlemdir.
 */
export async function shareOrDownload(
  blob: Blob,
  fileName: string,
  nav: Pick<Navigator, "canShare" | "share"> | undefined = typeof navigator === "undefined"
    ? undefined
    : navigator,
): Promise<"shared" | "downloaded"> {
  const file = new File([blob], fileName, { type: blob.type });
  if (nav?.canShare && nav.share && nav.canShare({ files: [file] })) {
    await nav.share({ files: [file], title: fileName });
    return "shared";
  }
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = fileName;
  link.click();
  URL.revokeObjectURL(url);
  return "downloaded";
}

/** Sefer detayında belgeler (SFR-F09-002): CMR, yüklenen irsaliye, POD imza ve teslim fotoğrafı. */
export function TripDocuments({ tripId }: { tripId: string }) {
  const { t } = useTranslation();
  const [error, setError] = useState<unknown>(null);
  const documents = useQuery({
    queryKey: ["driver-trip-documents", tripId],
    queryFn: () => apiGet<DriverTripDocument[]>(`/driver/trips/${tripId}/documents`),
  });

  const share = async (document: DriverTripDocument) => {
    setError(null);
    try {
      const blob = await apiBlob(documentPath(tripId, document));
      await shareOrDownload(blob, document.fileName);
    } catch (caught) {
      // Kullanıcı paylaşım penceresini kapattıysa hata göstermeyiz.
      if (!(caught instanceof DOMException && caught.name === "AbortError")) setError(caught);
    }
  };

  if (!documents.data || documents.data.length === 0) return null;
  return (
    <Stack spacing={1}>
      <Typography variant="h6" component="h2">
        {t("driver.documents.title")}
      </Typography>
      <List dense disablePadding>
        {documents.data.map((document) => (
          <ListItem
            key={`${document.kind}-${document.fileId ?? "cmr"}`}
            disableGutters
            secondaryAction={
              <Button size="small" onClick={() => void share(document)}>
                {t("driver.documents.share")}
              </Button>
            }
          >
            <ListItemText
              primary={t(`driver.documents.kind.${document.kind}`)}
              secondary={document.fileName}
            />
          </ListItem>
        ))}
      </List>
      {error ? <ErrorState error={error} /> : null}
    </Stack>
  );
}
