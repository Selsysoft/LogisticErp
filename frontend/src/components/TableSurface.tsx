import { Stack, Table, TableContainer } from "@mui/material";
import type { ReactNode } from "react";

/**
 * Tablo yüzeyi (P5-F2a, T3; 05 §6 Tablo): kaydırılan `TableContainer` `role="region"` +
 * `aria-labelledby` + `tabIndex={0}` (klavyeyle yatay kaydırma), tablo aynı başlıkla adlanır.
 * Uzun tabloda `stickyHeader` + `maxHeight`. Çocuklar `TableHead`/`TableBody`'dir.
 * P11-F1: isteğe bağlı `toolbar` kaydırılan alanın üstünde (sütun menüsü, Excel aktarımı) durur.
 */
export function TableSurface({
  labelledBy,
  stickyHeader = false,
  maxHeight,
  size,
  toolbar,
  children,
}: {
  /** Kutu ya da sayfa başlığının kimliği. */
  labelledBy: string;
  stickyHeader?: boolean;
  /** Sabit başlıkla dikey kaydırma yüksekliği (px ya da CSS değeri). */
  maxHeight?: number | string;
  size?: "small" | "medium";
  /** Tablonun üstündeki araç çubuğu (P11-F1); verilmezse yalnız tablo çizilir. */
  toolbar?: ReactNode;
  children: ReactNode;
}) {
  const table = (
    <TableContainer
      role="region"
      aria-labelledby={labelledBy}
      tabIndex={0}
      sx={maxHeight === undefined ? undefined : { maxHeight }}
    >
      <Table aria-labelledby={labelledBy} stickyHeader={stickyHeader} size={size}>
        {children}
      </Table>
    </TableContainer>
  );
  if (!toolbar) {
    return table;
  }
  return (
    <>
      <Stack
        direction="row"
        spacing={1}
        useFlexGap
        sx={{ flexWrap: "wrap", justifyContent: "flex-end", px: 2, py: 1 }}
      >
        {toolbar}
      </Stack>
      {table}
    </>
  );
}
