import { Box, Typography } from "@mui/material";
import type { ReactNode } from "react";

/**
 * Boş durum (P4b-F0): başlık, isteğe bağlı açıklama ve birincil eylem (ör. "Depo ekle" düğmesi).
 * `dense` tablo/kutu içinde daha az dikey boşluk bırakır.
 */
export function EmptyState({
  title,
  description,
  action,
  dense = false,
}: {
  title: string;
  description?: ReactNode;
  action?: ReactNode;
  dense?: boolean;
}) {
  return (
    <Box sx={{ py: dense ? 3 : 6, px: 2, textAlign: "center" }}>
      <Typography variant="h6">{title}</Typography>
      {description && <Typography color="text.secondary">{description}</Typography>}
      {action && <Box sx={{ mt: 2, display: "flex", justifyContent: "center" }}>{action}</Box>}
    </Box>
  );
}
