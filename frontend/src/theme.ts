import { alpha, createTheme } from "@mui/material";
import type { ChipProps } from "@mui/material";
import { trTR } from "@mui/material/locale";

/**
 * Tasarım tokenları (DA-T, 05 §5). Renk ve ölçü yalnız burada tanımlanır; sayfalar
 * `theme.palette.*` / `theme.spacing` ya da bu nesne üzerinden okur. Gradyan yok.
 */
export const TOKENS = {
  primary: { main: "#007bff", hover: "#0069d9", dark: "#0062cc" },
  success: "#218838",
  warning: "#ffc107",
  /** Uyarı zemini üzerindeki koyu yazı. */
  warningText: "#1f2937",
  /**
   * Beyaz zeminde uyarı yazısı ve kenarı (çerçeveli/metin düğme, çerçeveli etiket): #ffc107
   * beyazda ~1,6:1 kalır; bu ton ≥ 4,5:1 (05 §6).
   */
  warningDark: "#856404",
  error: "#dc3545",
  info: "#117a8b",
  /** Üst çubuk: beyaz yazı yalnız 600 kalınlıkta (05 §6); odak halkası beyaz (#007bff'de ~4:1). */
  topBar: {
    background: "#007bff",
    text: "#ffffff",
    fontWeight: 600,
    height: 56,
    focusRing: "#ffffff",
  },
  logoBox: { background: "#0062cc" },
  sideMenu: {
    background: "#1e293b",
    sectionBackground: "#0f172a",
    sectionText: "#94a3b8",
    link: "#cbd5e1",
    activeText: "#ffffff",
    activeStripe: "#007bff",
    activeStripeWidth: 3,
    width: 240,
    railWidth: 56,
  },
  content: { background: "#ecf0f5", padding: 16 },
  box: {
    background: "#ffffff",
    /** 2026-12-05 katmanlı derinlik: ince kenar + yakın gölge + yumuşak alt gölge (gradyan yok). */
    shadow:
      "0 0 0 1px rgba(15,23,42,.06), 0 1px 2px rgba(15,23,42,.10), 0 3px 8px -2px rgba(15,23,42,.08)",
    topLineWidth: 3,
    topLine: {
      default: "#cbd5e1",
      primary: "#007bff",
      success: "#28a745",
      warning: "#ffc107",
      error: "#dc3545",
      info: "#17a2b8",
    },
  },
  divider: "#e2e8f0",
  /** Pencere kabuğu (2026-12-02): bantlar, köşe, gölge, perde. */
  dialog: {
    radius: 8,
    shadow: "0 10px 30px rgba(15,23,42,.18)",
    band: "#f8fafc",
    backdrop: "rgba(15,23,42,.45)",
  },
  /** Tablo başlığı: veriden ayrışan kalın, büyük harf, koyu yazı; alt kenar vurgulu. */
  tableHead: { background: "#eef2f7", text: "#334155", border: "#cbd5e1" },
  /**
   * 2026-12-05 dokunsal derinlik (3D): düğme ve araç çubuğu denetimleri. Gölge katmanları: üst iç
   * ışık, alt iç kenar (bevel), dış yakın gölge; basılınca iç gölge + 1 px aşağı. Gradyan yok.
   */
  depth: {
    raised:
      "inset 0 1px 0 rgba(255,255,255,.22), inset 0 -2px 0 rgba(0,0,0,.18), 0 1px 2px rgba(15,23,42,.28)",
    raisedHover:
      "inset 0 1px 0 rgba(255,255,255,.22), inset 0 -2px 0 rgba(0,0,0,.22), 0 3px 6px rgba(15,23,42,.24)",
    pressed: "inset 0 2px 4px rgba(0,0,0,.28)",
    outlined: "inset 0 -1px 0 #d5dde7, 0 1px 1px rgba(15,23,42,.08)",
    outlinedHover: "inset 0 -1px 0 #c3ccd8, 0 2px 4px rgba(15,23,42,.10)",
    outlinedPressed: "inset 0 1px 3px rgba(15,23,42,.18)",
    outlinedBorder: "#b8c2cf",
    header: "0 0 0 1px rgba(15,23,42,.06), 0 2px 4px rgba(15,23,42,.08)",
  },
  /** Etiket (başlık) ↔ değer ayrımı: etiket küçük, kalın, koyu gri; değer koyu, orta kalın. */
  label: { color: "#475569", size: 12, weight: 700 },
  /**
   * Liste süzgeç paneli: ZTO finans `.erp-filter-card`, `.filter-label`, `.filter-field` ile aynı
   * değerler (zto/styles/pages/scoped/banks.css). Etiket #64748b açık zeminde ≥ 4,5:1.
   */
  filterPanel: {
    background: "#f8fafc",
    border: "#e2e8f0",
    radius: 8,
    shadow: "0 1px 3px rgba(0, 0, 0, 0.03)",
    label: "#64748b",
    fieldBackground: "#ffffff",
    fieldBorder: "#cbd5e0",
    fieldRadius: 5,
    fontSize: 12,
    labelSize: 11,
  },
  text: { primary: "#1e293b", secondary: "#4b5563" },
  /** Form denetimi kenarı: beyaz zeminde ≥ 3:1 (05 §6). */
  inputBorder: "#767676",
  focusRing: "#0062cc",
  font: {
    family: "'Open Sans', 'Segoe UI', Arial, sans-serif",
    size: 14,
    pageTitle: 20,
    boxTitle: 16,
    metricMin: 24,
    metricMax: 28,
  },
  radius: 4,
  /** Tüm düğme boyları, geçiş düğmesi ve küçük giriş alanı aynı yükseklik (araç çubuğu hizası). */
  controlHeight: 34,
  /** Sürücü uygulaması (PWA) dokunma hedefi: 04 tablosu, 48–56 px korunur. */
  touchTarget: 48,
  rowHeight: 34,
  rowHeightDense: 30,
  chipHeight: 22,
} as const;

/** Özet kutusu/kart etiketi (başlık): küçük, kalın, koyu gri — değerden ayrışır. */
export const LABEL_SX = {
  fontSize: TOKENS.label.size,
  fontWeight: TOKENS.label.weight,
  color: TOKENS.label.color,
  letterSpacing: ".01em",
} as const;

/** Özet kutusu/kart değeri: kalın, tablo rakamları hizalı. */
export const VALUE_SX = { fontWeight: 700, fontVariantNumeric: "tabular-nums" } as const;

type StatusColor = "primary" | "secondary" | "success" | "warning" | "error" | "info";

/** Durum etiketi: pastel zemin + koyu yazı (her zaman metinli; renk tek başına anlam taşımaz). */
export const STATUS_CHIP: Record<StatusColor | "default", { background: string; color: string }> = {
  default: { background: "#e2e8f0", color: "#334155" },
  primary: { background: "#dbeafe", color: "#004a99" },
  secondary: { background: "#ede9fe", color: "#5b21b6" },
  success: { background: "#d4edda", color: "#155724" },
  warning: { background: "#fff3cd", color: "#664d03" },
  error: { background: "#f8d7da", color: "#842029" },
  info: { background: "#d1ecf1", color: "#0c5460" },
};

/**
 * Tıklanabilir dolu etiket (süzgeç / dönem çipi) renkleri: hover, odak ve basılı durumlarda MUI'nin
 * koyu `palette.*.dark` zeminini ezerek tüm tonlarda ≥ 5,9:1 kontrastı korur.
 */
export const STATUS_CHIP_INTERACTIVE: Record<
  StatusColor | "default",
  {
    background: string;
    color: string;
    hoverBackground: string;
    hoverColor: string;
    activeBackground: string;
    activeColor: string;
  }
> = {
  default: {
    background: "#e2e8f0",
    color: "#334155",
    hoverBackground: "#cbd5e1",
    hoverColor: "#1e293b",
    activeBackground: "#b8c4d4",
    activeColor: "#0f172a",
  },
  primary: {
    background: TOKENS.primary.dark,
    color: "#ffffff",
    hoverBackground: "#0052ab",
    hoverColor: "#ffffff",
    activeBackground: "#00438c",
    activeColor: "#ffffff",
  },
  secondary: {
    background: "#ede9fe",
    color: "#5b21b6",
    hoverBackground: "#ddd6fe",
    hoverColor: "#4c1d95",
    activeBackground: "#c4b5fd",
    activeColor: "#3b0764",
  },
  success: {
    background: "#d4edda",
    color: "#155724",
    hoverBackground: "#bee5c8",
    hoverColor: "#0f441b",
    activeBackground: "#a3d9b1",
    activeColor: "#0b3314",
  },
  warning: {
    background: "#fff3cd",
    color: "#664d03",
    hoverBackground: "#ffe69c",
    hoverColor: "#523e02",
    activeBackground: "#ffda6a",
    activeColor: "#3d2e02",
  },
  error: {
    background: "#f8d7da",
    color: "#842029",
    hoverBackground: "#f1aeb5",
    hoverColor: "#6a1a21",
    activeBackground: "#ea868f",
    activeColor: "#58151c",
  },
  info: {
    background: "#d1ecf1",
    color: "#0c5460",
    hoverBackground: "#b6e0e8",
    hoverColor: "#093f48",
    activeBackground: "#9bd3de",
    activeColor: "#062c33",
  },
};

/**
 * Eski adlarla dışa aktarılan marka renkleri: sayfalar (T2/T3'e kadar) bunu okumaya devam eder.
 * Değerler yeni tokenlara eşlenir; `gradient`/`backdrop` artık düz renk (gradyan yok).
 */
export const BRAND = {
  light: "#3395ff",
  main: TOKENS.primary.main,
  dark: TOKENS.primary.dark,
  ink: TOKENS.text.primary,
  soft: "#e7f1ff",
  softBorder: "#cfe2ff",
  gradient: TOKENS.primary.main,
  backdrop: TOKENS.primary.main,
};

const focusOutline = {
  outline: `2px solid ${TOKENS.focusRing}`,
  outlineOffset: 2,
} as const;

export const theme = createTheme(
  {
    palette: {
      primary: {
        main: TOKENS.primary.main,
        light: BRAND.light,
        dark: TOKENS.primary.dark,
        contrastText: "#ffffff",
      },
      success: { main: TOKENS.success, contrastText: "#ffffff" },
      warning: {
        main: TOKENS.warning,
        dark: TOKENS.warningDark,
        contrastText: TOKENS.warningText,
      },
      error: { main: TOKENS.error, contrastText: "#ffffff" },
      info: { main: TOKENS.info, contrastText: "#ffffff" },
      background: { default: TOKENS.content.background, paper: TOKENS.box.background },
      text: { primary: TOKENS.text.primary, secondary: TOKENS.text.secondary },
      divider: TOKENS.divider,
    },
    shape: { borderRadius: TOKENS.radius },
    typography: {
      fontFamily: TOKENS.font.family,
      fontSize: TOKENS.font.size,
      fontWeightRegular: 400,
      fontWeightMedium: 600,
      fontWeightBold: 700,
      body1: { fontSize: TOKENS.font.size },
      body2: { fontSize: 13 },
      h4: { fontSize: TOKENS.font.pageTitle, fontWeight: 700 },
      h5: { fontSize: TOKENS.font.pageTitle, fontWeight: 700 },
      h6: { fontSize: TOKENS.font.boxTitle, fontWeight: 700 },
      subtitle1: { fontSize: TOKENS.font.size, fontWeight: 700 },
      subtitle2: { fontSize: 13, fontWeight: 700 },
      button: { fontWeight: 600, textTransform: "none", fontSize: TOKENS.font.size },
    },
    components: {
      MuiCssBaseline: {
        styleOverrides: {
          body: { fontSize: TOKENS.font.size },
          ":focus-visible": focusOutline,
          // Etiket ↔ değer (dt/dd, 2026-12-05): MUI Typography ile kurulan tanım listelerinde etiket
          // kalın ve küçük, değer koyu; ZTO ekranları (Typography kullanmaz) etkilenmez.
          "dt.MuiTypography-root": {
            color: TOKENS.label.color,
            fontSize: TOKENS.label.size,
            fontWeight: TOKENS.label.weight,
            letterSpacing: ".01em",
          },
          "dd.MuiTypography-root, dt.MuiTypography-root + dd": {
            color: TOKENS.text.primary,
            fontWeight: 600,
          },
          // Forced-colors'da gölge kaybolur: kutu ayrımı kenarla korunur (05 §6).
          "@media (forced-colors: active)": {
            ".MuiPaper-root, .MuiCard-root": { border: "1px solid CanvasText" },
          },
        },
      },
      MuiButtonBase: {
        // 2026-12-02 (MUI görünümünden uzaklaşma): dalga efekti yok; odak halkası `outline` ile kalır.
        defaultProps: { disableRipple: true },
        styleOverrides: { root: { "&.Mui-focusVisible": focusOutline } },
      },
      MuiButton: {
        defaultProps: { disableElevation: true },
        styleOverrides: {
          // 2026-12-05: boy farkı yok — küçük/orta/büyük düğme aynı yükseklik ve iç boşluk; araç
          // çubuğunda arama kutusu, geçiş düğmesi ve düğmeler aynı hizada (34 px).
          root: {
            minHeight: TOKENS.controlHeight,
            paddingTop: 0,
            paddingBottom: 0,
            paddingLeft: 14,
            paddingRight: 14,
            borderRadius: TOKENS.radius,
            fontWeight: 600,
            lineHeight: 1.2,
            textTransform: "none",
            backgroundImage: "none",
            transition: "box-shadow .12s ease, background-color .12s ease, transform .06s ease",
            "&.Mui-disabled": { boxShadow: "none" },
          },
          sizeSmall: { minHeight: TOKENS.controlHeight, paddingLeft: 12, paddingRight: 12 },
          sizeLarge: { minHeight: TOKENS.controlHeight },
          contained: {
            boxShadow: TOKENS.depth.raised,
            "&:hover": { boxShadow: TOKENS.depth.raisedHover },
            "&:active": { boxShadow: TOKENS.depth.pressed, transform: "translateY(1px)" },
          },
          outlined: {
            backgroundColor: "#ffffff",
            borderColor: TOKENS.depth.outlinedBorder,
            boxShadow: TOKENS.depth.outlined,
            "&:hover": { boxShadow: TOKENS.depth.outlinedHover, backgroundColor: "#f5f9ff" },
            "&:active": { boxShadow: TOKENS.depth.outlinedPressed, transform: "translateY(1px)" },
          },
          text: { "&:active": { transform: "translateY(1px)" } },
          containedPrimary: {
            backgroundColor: TOKENS.primary.main,
            "&:hover": { backgroundColor: TOKENS.primary.hover },
            "&:active": { backgroundColor: TOKENS.primary.dark },
          },
          // #007bff beyazda ~4:1 (normal metin < 4,5:1): metin ve çerçeveli düğmede yazı koyu ton.
          // Dolu düğme ve üst çubuk #007bff kalır (beyaz 600 yazı, kısa etiket; 05 §6).
          textPrimary: { color: TOKENS.primary.dark },
          outlinedPrimary: { color: TOKENS.primary.dark, borderColor: TOKENS.primary.dark },
          // Beyaz zeminde #ffc107 yazı/kenar okunmaz: koyu uyarı tonu.
          textWarning: { color: TOKENS.warningDark },
          outlinedWarning: { color: TOKENS.warningDark, borderColor: TOKENS.warningDark },
          // Dolu uyarı düğmesinde hover/active koyu kahveye (#856404) dönünce koyu yazı okunmazdı.
          containedWarning: {
            color: TOKENS.warningText,
            "&:hover": { backgroundColor: "#e0a800", color: TOKENS.warningText },
            "&:active": { backgroundColor: "#d39e00", color: TOKENS.warningText },
          },
        },
      },
      MuiLink: {
        styleOverrides: {
          // Bağlantı yazısı da açık zeminde koyu birincil (≥ 4,5:1); color="inherit" vb. dokunulmaz.
          root: ({ ownerState }: { ownerState: { color?: unknown } }) =>
            ownerState.color === "primary"
              ? {
                  color: TOKENS.primary.dark,
                  "--Link-underlineColor": alpha(TOKENS.primary.dark, 0.4),
                }
              : {},
        },
      },
      MuiTypography: {
        variants: [{ props: { color: "primary" }, style: { color: TOKENS.primary.dark } }],
      },
      MuiIconButton: {
        styleOverrides: { root: { borderRadius: TOKENS.radius } },
      },
      // Geçiş düğmesi (ör. "Sorunluları öne getir"): çerçeveli düğmeyle aynı boy ve derinlik.
      MuiToggleButton: {
        styleOverrides: {
          root: {
            minHeight: TOKENS.controlHeight,
            paddingTop: 0,
            paddingBottom: 0,
            paddingLeft: 12,
            paddingRight: 12,
            borderRadius: TOKENS.radius,
            borderColor: TOKENS.depth.outlinedBorder,
            backgroundColor: "#ffffff",
            color: TOKENS.text.primary,
            fontWeight: 600,
            fontSize: TOKENS.font.size,
            lineHeight: 1.2,
            textTransform: "none",
            boxShadow: TOKENS.depth.outlined,
            "&:hover": { backgroundColor: "#f5f9ff" },
            "&.Mui-selected, &.Mui-selected:hover, &.Mui-selected:focus, &.Mui-selected.Mui-focusVisible":
              {
                backgroundColor: STATUS_CHIP.primary.background,
                color: STATUS_CHIP.primary.color,
                borderColor: TOKENS.primary.dark,
                boxShadow: TOKENS.depth.outlinedPressed,
              },
          },
          sizeSmall: { minHeight: TOKENS.controlHeight },
        },
      },
      MuiToggleButtonGroup: {
        styleOverrides: { root: { boxShadow: TOKENS.depth.outlined, borderRadius: TOKENS.radius } },
      },
      MuiAppBar: {
        defaultProps: { elevation: 0 },
        styleOverrides: {
          root: { backgroundImage: "none", boxShadow: "none" },
          colorPrimary: {
            backgroundColor: TOKENS.topBar.background,
            color: TOKENS.topBar.text,
            // Genel odak halkası (#0062cc) mavi çubukta görünmez (~1,5:1): beyaz halka.
            "& :focus-visible, & .Mui-focusVisible": {
              outline: `2px solid ${TOKENS.topBar.focusRing}`,
              outlineOffset: 2,
            },
          },
        },
      },
      MuiPaper: {
        styleOverrides: {
          root: { backgroundImage: "none" },
          rounded: { borderRadius: TOKENS.radius },
          elevation1: { boxShadow: TOKENS.box.shadow },
        },
      },
      MuiCard: {
        styleOverrides: { root: { borderRadius: TOKENS.radius, boxShadow: TOKENS.box.shadow } },
      },
      MuiTableCell: {
        styleOverrides: {
          root: { borderBottomColor: TOKENS.divider },
          // Başlık veriden ayrışır: kalın, küçük büyük harf, koyu gri, vurgulu alt kenar.
          head: {
            fontWeight: 700,
            fontSize: 12,
            letterSpacing: ".03em",
            textTransform: "uppercase",
            color: TOKENS.tableHead.text,
            backgroundColor: TOKENS.tableHead.background,
            borderBottom: `2px solid ${TOKENS.tableHead.border}`,
            paddingTop: 7,
            paddingBottom: 7,
            lineHeight: 1.25,
          },
          // Satırdaki bağlantı (plaka, sefer no, cari) kritik bilgidir: kalın.
          body: {
            height: TOKENS.rowHeight,
            paddingTop: 4,
            paddingBottom: 4,
            "& a, & .MuiLink-root": { fontWeight: 600 },
          },
          sizeSmall: { height: TOKENS.rowHeightDense, paddingTop: 3, paddingBottom: 3 },
        },
      },
      // Satır üzerine gelince hafif mavi zemin: yoğun listede satır takibi.
      MuiTableRow: {
        styleOverrides: {
          root: { "&.MuiTableRow-hover:hover": { backgroundColor: "#f3f8ff" } },
        },
      },
      MuiTabs: {
        styleOverrides: {
          root: { minHeight: 40, borderBottom: `1px solid ${TOKENS.divider}` },
          indicator: { height: 3, backgroundColor: TOKENS.primary.main },
        },
      },
      MuiTab: {
        styleOverrides: {
          root: {
            minHeight: 40,
            textTransform: "none",
            fontWeight: 600,
            color: TOKENS.text.secondary,
            "&.Mui-selected": { color: TOKENS.primary.dark },
          },
        },
      },
      MuiChip: {
        styleOverrides: {
          root: ({ ownerState }: { ownerState: ChipProps }) => {
            const key = (ownerState.color ?? "default") as keyof typeof STATUS_CHIP;
            const tone = STATUS_CHIP[key];
            const interactive = STATUS_CHIP_INTERACTIVE[key];
            const base = {
              height: TOKENS.chipHeight,
              borderRadius: TOKENS.radius,
              fontSize: 12,
              fontWeight: 600,
              transition: "background-color .12s ease, border-color .12s ease, color .12s ease",
            };
            if (!tone || !interactive) return base;
            if (ownerState.variant === "outlined") {
              const isDefault = !ownerState.color || ownerState.color === "default";
              const interactiveOutlined = {
                "&.MuiChip-clickable": {
                  backgroundColor: "#ffffff",
                  borderColor: isDefault ? TOKENS.depth.outlinedBorder : tone.color,
                  "&:hover, &:focus, &.Mui-focusVisible": {
                    backgroundColor: isDefault ? "#eff6ff" : tone.background,
                    borderColor: isDefault ? TOKENS.primary.dark : tone.color,
                    color: isDefault ? TOKENS.primary.dark : tone.color,
                  },
                  "&:active": {
                    backgroundColor: isDefault ? "#dbeafe" : interactive.hoverBackground,
                    borderColor: isDefault ? TOKENS.primary.dark : tone.color,
                    color: isDefault ? "#003d80" : interactive.hoverColor,
                  },
                },
                "&.MuiChip-deletable.Mui-focusVisible": {
                  backgroundColor: isDefault ? "#eff6ff" : tone.background,
                },
              };
              // Çerçeveli etikette yazı ve kenar palet ana rengi yerine koyu ton (warning ~1,6:1).
              if (isDefault) return { ...base, ...interactiveOutlined };
              return {
                ...base,
                color: tone.color,
                borderColor: tone.color,
                ...interactiveOutlined,
              };
            }
            return {
              ...base,
              backgroundColor: tone.background,
              color: tone.color,
              "&.MuiChip-clickable": {
                backgroundColor: interactive.background,
                color: interactive.color,
                "&:hover, &:focus, &.Mui-focusVisible": {
                  backgroundColor: interactive.hoverBackground,
                  color: interactive.hoverColor,
                },
                "&:active": {
                  backgroundColor: interactive.activeBackground,
                  color: interactive.activeColor,
                },
                "& .MuiChip-deleteIcon": {
                  color: "inherit",
                  opacity: 0.78,
                  "&:hover, &:active": { color: "inherit", opacity: 1 },
                },
              },
              "&.MuiChip-deletable.Mui-focusVisible": {
                background: interactive.hoverBackground,
                color: interactive.hoverColor,
              },
            };
          },
          label: { paddingLeft: 8, paddingRight: 8 },
        },
      },
      MuiAlert: {
        styleOverrides: {
          root: { borderRadius: TOKENS.radius, fontSize: TOKENS.font.size },
          standardSuccess: { color: STATUS_CHIP.success.color },
          standardWarning: { color: STATUS_CHIP.warning.color },
          standardError: { color: STATUS_CHIP.error.color },
          standardInfo: { color: STATUS_CHIP.info.color },
        },
      },
      // 2026-12-02 (MUI görünümünden uzaklaşma): bantlı başlık ve alt bant, 8 px köşe, koyu perde;
      // pencere içindeki alanlarda etiket kutunun üstünde (yüzen etiket yok). Etiket/`htmlFor` bağı
      // değişmez, erişilebilir adlar aynı kalır. Liste süzgeçleri (pencere dışı) etkilenmez.
      MuiDialog: {
        styleOverrides: {
          paper: {
            borderRadius: TOKENS.dialog.radius,
            boxShadow: TOKENS.dialog.shadow,
            overflow: "hidden",
            // Pencere içeriği <form> ile sarılıysa form esnek sütun olur: başlık ve düğmeler sabit,
            // yalnız içerik kayar (2026-12-03: yeni seferde Kaydet ekran dışında kalıyordu).
            "& > form": {
              display: "flex",
              flexDirection: "column",
              flex: "1 1 auto",
              minHeight: 0,
              overflow: "hidden",
            },
            "& .MuiFormControl-root > .MuiInputLabel-root": {
              position: "static",
              transform: "none",
              fontSize: TOKENS.label.size,
              fontWeight: TOKENS.label.weight,
              color: TOKENS.label.color,
              marginBottom: 3,
              maxWidth: "100%",
              whiteSpace: "normal",
            },
            "& .MuiFormControl-root > .MuiInputLabel-root.Mui-error": { color: TOKENS.error },
            "& .MuiOutlinedInput-notchedOutline legend": { maxWidth: 0 },
            "& label[data-shrink=false] + .MuiInputBase-formControl .MuiInputBase-input::placeholder":
              { opacity: "0.6 !important" },
          },
        },
      },
      MuiBackdrop: {
        styleOverrides: {
          root: { "&:not(.MuiBackdrop-invisible)": { backgroundColor: TOKENS.dialog.backdrop } },
        },
      },
      MuiDialogTitle: {
        styleOverrides: {
          root: {
            fontSize: TOKENS.font.boxTitle,
            fontWeight: 700,
            padding: "11px 20px",
            backgroundColor: TOKENS.dialog.band,
            borderBottom: `1px solid ${TOKENS.divider}`,
            boxShadow: "inset 0 -1px 0 #ffffff",
          },
        },
      },
      MuiDialogContent: {
        styleOverrides: {
          root: { padding: "14px 20px", ".MuiDialogTitle-root + &": { paddingTop: 16 } },
        },
      },
      MuiDialogActions: {
        styleOverrides: {
          root: {
            padding: "10px 20px",
            backgroundColor: TOKENS.dialog.band,
            borderTop: `1px solid ${TOKENS.divider}`,
          },
        },
      },
      MuiAutocomplete: {
        defaultProps: { autoHighlight: true },
        styleOverrides: {
          paper: {
            border: `1px solid ${TOKENS.divider}`,
            borderRadius: TOKENS.dialog.radius,
            boxShadow: "0 10px 30px rgba(15,23,42,.12)",
          },
          groupLabel: {
            fontSize: 11,
            fontWeight: 700,
            letterSpacing: ".04em",
            textTransform: "uppercase",
            color: TOKENS.filterPanel.label,
            backgroundColor: TOKENS.dialog.band,
            lineHeight: "28px",
          },
          option: { minHeight: 33 },
        },
      },
      MuiTextField: { defaultProps: { size: "small" } },
      // Radyo/onay grubu başlığı: alan etiketiyle aynı (kalın, küçük).
      MuiFormLabel: {
        styleOverrides: {
          root: {
            "&.MuiFormLabel-root:not(.MuiInputLabel-root)": {
              fontSize: TOKENS.label.size,
              fontWeight: TOKENS.label.weight,
              color: TOKENS.label.color,
            },
          },
        },
      },
      MuiFormControl: { defaultProps: { size: "small" } },
      MuiOutlinedInput: {
        styleOverrides: {
          root: {
            borderRadius: TOKENS.radius,
            "&:hover .MuiOutlinedInput-notchedOutline": { borderColor: TOKENS.text.primary },
            "&.Mui-focused .MuiOutlinedInput-notchedOutline": {
              borderColor: TOKENS.primary.main,
            },
          },
          notchedOutline: { borderColor: TOKENS.inputBorder },
          inputSizeSmall: { paddingTop: 7, paddingBottom: 7 },
        },
      },
      MuiListItemButton: {
        styleOverrides: {
          root: {
            borderRadius: TOKENS.radius,
            "&.Mui-selected": {
              backgroundColor: alpha(TOKENS.primary.main, 0.08),
              "&:hover": { backgroundColor: alpha(TOKENS.primary.main, 0.12) },
            },
          },
        },
      },
    },
  },
  trTR,
);

/**
 * Sürücü uygulaması (PWA) teması: ana temadan türetilir, yalnız ölçüler değişir. Ana temanın sıkı
 * masaüstü ölçüleri (36 px düğme, `size="small"` alan) telefonda dokunma hedefini küçültürdü; burada
 * alanlar `medium`, düğme/ikon düğmesi en az 48 px (04 tablosu: sürücü 48–56 px).
 */
export const driverTheme = createTheme(theme, {
  components: {
    MuiTextField: { defaultProps: { size: "medium" } },
    MuiFormControl: { defaultProps: { size: "medium" } },
    MuiButton: {
      styleOverrides: {
        root: { minHeight: TOKENS.touchTarget },
        sizeSmall: { minHeight: TOKENS.touchTarget },
      },
    },
    MuiIconButton: {
      styleOverrides: { root: { minWidth: TOKENS.touchTarget, minHeight: TOKENS.touchTarget } },
    },
    MuiFormControlLabel: { styleOverrides: { root: { minHeight: TOKENS.touchTarget } } },
  },
});
