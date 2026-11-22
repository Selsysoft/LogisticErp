/**
 * Ekranda görünmeyen, ekran okuyucunun okuduğu öğe stili (P4b-F0; `@mui/utils` `visuallyHidden` ile
 * aynı değerler — paket doğrudan bağımlılık olmadığı için burada tutulur). `sx` içinde `width: 1`
 * yazmak MUI'de %100 demektir ve konumlu atası olmayan gizli metin sayfayı yatay taşırır
 * (/operations 1378 px taşması); bu yüzden ölçüler "1px" metnidir. Sayfalarda yerel kopya yazılmaz.
 * Kullanım: `<Box component="span" sx={visuallyHidden}>…</Box>`.
 */
export const visuallyHidden = {
  border: 0,
  clip: "rect(0 0 0 0)",
  height: "1px",
  margin: "-1px",
  overflow: "hidden",
  padding: 0,
  position: "absolute",
  whiteSpace: "nowrap",
  width: "1px",
} as const;
