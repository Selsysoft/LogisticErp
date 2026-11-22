import { Table, TableContainer } from "@mui/material";
import type { ReactNode } from "react";

/**
 * Tablo yüzeyi (P5-F2a, T3; 05 §6 Tablo): kaydırılan `TableContainer` `role="region"` +
 * `aria-labelledby` + `tabIndex={0}` (klavyeyle yatay kaydırma), tablo aynı başlıkla adlanır.
 * Uzun tabloda `stickyHeader` + `maxHeight`. Çocuklar `TableHead`/`TableBody`'dir.
 */
export function TableSurface({
  labelledBy,
  stickyHeader = false,
  maxHeight,
  size,
  children,
}: {
  /** Kutu ya da sayfa başlığının kimliği. */
  labelledBy: string;
  stickyHeader?: boolean;
  /** Sabit başlıkla dikey kaydırma yüksekliği (px ya da CSS değeri). */
  maxHeight?: number | string;
  size?: "small" | "medium";
  children: ReactNode;
}) {
  return (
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
}
