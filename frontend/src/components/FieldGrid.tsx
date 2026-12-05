import { Box } from "@mui/material";
import type { ReactNode } from "react";

/**
 * Pencere/form alan ızgarası (2026-12-05): doğrudan çocuk olan tek giriş alanları (metin, seçim, tarih,
 * aramalı seçim) sm ve üstünde iki sütunda yan yana, dar ekranda tek sütun. Diğer her çocuk (satır
 * grupları, uyarılar, radyo/onay grupları, çok satırlı metin, ara başlıklar, listeler) tam satır
 * kaplar; böylece mevcut "alan çifti" satırları olduğu gibi kalır. `data-half` / `data-full` ile
 * elle seçilir; `columns={3}` üç sütunlu ızgara içindir.
 */
export function FieldGrid({ children, columns = 2 }: { children: ReactNode; columns?: 2 | 3 }) {
  return (
    <Box
      sx={{
        display: "grid",
        gridTemplateColumns: {
          xs: "minmax(0, 1fr)",
          sm: `repeat(${columns}, minmax(0, 1fr))`,
        },
        columnGap: 1.5,
        rowGap: 1.5,
        alignItems: "start",
        pt: 0.5,
        // Varsayılan: her çocuk tam satır (bilinmeyen bileşen bozulmaz).
        "& > *": { gridColumn: "1 / -1", minWidth: 0 },
        // Tek giriş alanları yarım: metin/seçim/tarih (FormControl) ve aramalı seçim (Autocomplete).
        // Çok satırlı metin ve radyo/onay grubu taşıyan FormControl tam satır kalır.
        "& > .MuiFormControl-root:not(:has(textarea, .MuiFormGroup-root)), & > .MuiAutocomplete-root, & > [data-half]":
          { gridColumn: "auto", width: "100%" },
        "& > [data-full]": { gridColumn: "1 / -1" },
      }}
    >
      {children}
    </Box>
  );
}
