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
    shadow: "0 1px 2px rgba(15,23,42,.12)",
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
  tableHead: { background: "#f8fafc", text: "#475569" },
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
  controlHeight: 36,
  /** Sürücü uygulaması (PWA) dokunma hedefi: 04 tablosu, 48–56 px korunur. */
  touchTarget: 48,
  rowHeight: 37,
  rowHeightDense: 33,
  chipHeight: 22,
} as const;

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
      fontWeightBold: 600,
      body1: { fontSize: TOKENS.font.size },
      body2: { fontSize: 13 },
      h4: { fontSize: TOKENS.font.pageTitle, fontWeight: 600 },
      h5: { fontSize: TOKENS.font.pageTitle, fontWeight: 600 },
      h6: { fontSize: TOKENS.font.boxTitle, fontWeight: 600 },
      subtitle1: { fontSize: TOKENS.font.size, fontWeight: 600 },
      button: { fontWeight: 600, textTransform: "none", fontSize: TOKENS.font.size },
    },
    components: {
      MuiCssBaseline: {
        styleOverrides: {
          body: { fontSize: TOKENS.font.size },
          ":focus-visible": focusOutline,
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
          root: {
            minHeight: TOKENS.controlHeight,
            borderRadius: TOKENS.radius,
            fontWeight: 600,
            textTransform: "none",
            backgroundImage: "none",
          },
          sizeSmall: { minHeight: 30 },
          contained: { boxShadow: "none", "&:hover": { boxShadow: "none" } },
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
          head: {
            fontWeight: 600,
            color: TOKENS.tableHead.text,
            backgroundColor: TOKENS.tableHead.background,
          },
          body: { height: TOKENS.rowHeight, paddingTop: 6, paddingBottom: 6 },
          sizeSmall: { height: TOKENS.rowHeightDense, paddingTop: 4, paddingBottom: 4 },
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
            const tone = STATUS_CHIP[(ownerState.color ?? "default") as keyof typeof STATUS_CHIP];
            const base = {
              height: TOKENS.chipHeight,
              borderRadius: TOKENS.radius,
              fontSize: 12,
              fontWeight: 600,
            };
            if (!tone) return base;
            if (ownerState.variant === "outlined") {
              // Çerçeveli etikette yazı ve kenar palet ana rengi yerine koyu ton (warning ~1,6:1).
              if (!ownerState.color || ownerState.color === "default") return base;
              return { ...base, color: tone.color, borderColor: tone.color };
            }
            return { ...base, backgroundColor: tone.background, color: tone.color };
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
              fontSize: 13,
              fontWeight: 600,
              color: TOKENS.text.primary,
              marginBottom: 4,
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
            padding: "14px 24px",
            backgroundColor: TOKENS.dialog.band,
            borderBottom: `1px solid ${TOKENS.divider}`,
          },
        },
      },
      MuiDialogContent: {
        styleOverrides: {
          root: { ".MuiDialogTitle-root + &": { paddingTop: 20 } },
        },
      },
      MuiDialogActions: {
        styleOverrides: {
          root: {
            padding: "12px 24px",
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
