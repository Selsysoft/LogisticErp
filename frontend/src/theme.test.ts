import type { ChipProps } from "@mui/material";
import { describe, expect, it } from "vitest";
import { BRAND, STATUS_CHIP, STATUS_CHIP_INTERACTIVE, TOKENS, driverTheme, theme } from "./theme";

type Styles = Record<string, unknown>;
const overrides = (name: string) =>
  (theme.components as Record<string, { styleOverrides?: Styles; defaultProps?: Styles }>)[name];

describe("tasarım tokenları (05 §5)", () => {
  it("palet tokenları", () => {
    expect(theme.palette.primary.main).toBe("#007bff");
    expect(theme.palette.primary.dark).toBe("#0062cc");
    expect(TOKENS.primary.hover).toBe("#0069d9");
    expect(theme.palette.success.main).toBe("#218838");
    expect(theme.palette.warning.main).toBe("#ffc107");
    expect(theme.palette.warning.contrastText).toBe(TOKENS.warningText);
    expect(theme.palette.error.main).toBe("#dc3545");
    expect(theme.palette.info.main).toBe("#117a8b");
    expect(theme.palette.background.default).toBe("#ecf0f5");
    expect(theme.palette.background.paper).toBe("#ffffff");
    expect(theme.palette.divider).toBe("#e2e8f0");
  });

  it("kabuk ve kutu tokenları", () => {
    expect(TOKENS.topBar).toMatchObject({ background: "#007bff", height: 56, fontWeight: 600 });
    expect(TOKENS.logoBox.background).toBe("#0062cc");
    expect(TOKENS.sideMenu).toMatchObject({
      background: "#1e293b",
      sectionBackground: "#0f172a",
      sectionText: "#94a3b8",
      link: "#cbd5e1",
      activeStripe: "#007bff",
      activeStripeWidth: 3,
      width: 240,
      railWidth: 56,
    });
    expect(TOKENS.content.padding).toBe(16);
    expect(TOKENS.box.shadow).toMatch(/^0 0 0 1px /);
    expect(TOKENS.box.topLine).toEqual({
      default: "#cbd5e1",
      primary: "#007bff",
      success: "#28a745",
      warning: "#ffc107",
      error: "#dc3545",
      info: "#17a2b8",
    });
    expect(TOKENS.tableHead).toEqual({ background: "#eef2f7", text: "#334155", border: "#cbd5e1" });
  });

  it("yazı ve ölçüler", () => {
    expect(theme.typography.fontFamily).toMatch(/^'Open Sans'/);
    expect(theme.typography.fontSize).toBe(14);
    expect(TOKENS.font.pageTitle).toBe(20);
    expect(TOKENS.font.boxTitle).toBe(16);
    expect(theme.shape.borderRadius).toBe(4);
    expect(TOKENS.controlHeight).toBe(34);
    expect(TOKENS.rowHeight).toBe(34);
    expect(TOKENS.rowHeightDense).toBe(30);
    expect(TOKENS.chipHeight).toBe(22);
  });

  it("gradyan yok: tema ve eski marka adları düz renk", () => {
    expect(JSON.stringify(theme.components)).not.toMatch(/gradient/);
    expect(BRAND.gradient).not.toMatch(/gradient/);
    expect(BRAND.backdrop).not.toMatch(/gradient/);
    expect(BRAND.main).toBe(TOKENS.primary.main);
  });
});

describe("bileşen ayarları", () => {
  it("Button: tüm boylar 34 px, 600, köşe 4; dolu ve çerçeveli düğme dokunsal derinlikli", () => {
    const button = overrides("MuiButton");
    expect(button?.defaultProps).toMatchObject({ disableElevation: true });
    expect(button?.styleOverrides?.root).toMatchObject({
      minHeight: 34,
      fontWeight: 600,
      borderRadius: 4,
    });
    expect(button?.styleOverrides?.sizeSmall).toMatchObject({ minHeight: 34 });
    expect(button?.styleOverrides?.contained).toMatchObject({ boxShadow: TOKENS.depth.raised });
    expect(button?.styleOverrides?.outlined).toMatchObject({ boxShadow: TOKENS.depth.outlined });
    expect(overrides("MuiToggleButton")?.styleOverrides?.root).toMatchObject({ minHeight: 34 });
    expect(button?.styleOverrides?.containedPrimary).toMatchObject({
      backgroundColor: "#007bff",
      "&:hover": { backgroundColor: "#0069d9" },
    });
  });

  it("Paper/Card gölgesi kutu tokenı", () => {
    expect(overrides("MuiPaper")?.styleOverrides?.elevation1).toEqual({
      boxShadow: TOKENS.box.shadow,
    });
    expect(overrides("MuiCard")?.styleOverrides?.root).toMatchObject({
      boxShadow: TOKENS.box.shadow,
    });
  });

  it("TableCell: başlık zemini ve satır yüksekliği", () => {
    const cell = overrides("MuiTableCell")?.styleOverrides;
    expect(cell?.head).toMatchObject({
      backgroundColor: "#eef2f7",
      color: "#334155",
      fontWeight: 700,
    });
    expect(cell?.body).toMatchObject({ height: 34 });
    expect(cell?.sizeSmall).toMatchObject({ height: 30 });
  });

  it("Chip: 22 px, dolu renkte pastel zemin + koyu yazı, çerçeveli olduğu gibi", () => {
    const root = overrides("MuiChip")?.styleOverrides?.root as (a: {
      ownerState: ChipProps;
    }) => Styles;
    expect(root({ ownerState: { color: "success" } })).toMatchObject({
      height: 22,
      backgroundColor: STATUS_CHIP.success.background,
      color: STATUS_CHIP.success.color,
    });
    expect(root({ ownerState: {} })).toMatchObject({
      backgroundColor: STATUS_CHIP.default.background,
    });
    expect(root({ ownerState: { color: "error", variant: "outlined" } })).not.toHaveProperty(
      "backgroundColor",
    );
    expect(root({ ownerState: { color: "warning", variant: "outlined" } })).toMatchObject({
      color: STATUS_CHIP.warning.color,
      borderColor: STATUS_CHIP.warning.color,
    });
    expect(root({ ownerState: { variant: "outlined" } })).not.toHaveProperty("color");
  });

  it("OutlinedInput kenarı ≥ 3:1 (#767676)", () => {
    expect(overrides("MuiOutlinedInput")?.styleOverrides?.notchedOutline).toEqual({
      borderColor: "#767676",
    });
  });

  it("odak çerçevesi ve forced-colors kenar yedeği", () => {
    const base = overrides("MuiCssBaseline")?.styleOverrides as Styles;
    expect(base[":focus-visible"]).toMatchObject({ outline: "2px solid #0062cc" });
    expect(base["@media (forced-colors: active)"]).toBeDefined();
  });

  it("Tabs, Alert, Dialog ayarlı", () => {
    expect(overrides("MuiTabs")?.styleOverrides?.indicator).toMatchObject({ height: 3 });
    expect(overrides("MuiTab")?.styleOverrides?.root).toMatchObject({ textTransform: "none" });
    expect(overrides("MuiAlert")?.styleOverrides?.root).toMatchObject({ borderRadius: 4 });
    expect(overrides("MuiDialog")?.styleOverrides?.paper).toMatchObject({ borderRadius: 8 });
    expect(overrides("MuiButtonBase")?.defaultProps).toMatchObject({ disableRipple: true });
  });
});

describe("kontrast", () => {
  const lum = (hex: string) => {
    const c = [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255);
    const [r, g, b] = c.map((v) => (v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4));
    return 0.2126 * r + 0.7152 * g + 0.0722 * b;
  };
  const ratio = (a: string, b: string) => {
    const [x, y] = [lum(a), lum(b)].sort((m, n) => n - m);
    return (x + 0.05) / (y + 0.05);
  };

  it("ikincil yazı içerik zemininde ve beyazda ≥ 4,5:1", () => {
    expect(ratio(TOKENS.text.secondary, "#ffffff")).toBeGreaterThanOrEqual(4.5);
    expect(ratio(TOKENS.text.secondary, TOKENS.content.background)).toBeGreaterThanOrEqual(4.5);
    expect(ratio(TOKENS.tableHead.text, TOKENS.tableHead.background)).toBeGreaterThanOrEqual(4.5);
  });

  it("durum etiketleri ≥ 4,5:1, giriş kenarı ≥ 3:1", () => {
    for (const tone of Object.values(STATUS_CHIP)) {
      expect(ratio(tone.color, tone.background)).toBeGreaterThanOrEqual(4.5);
    }
    expect(ratio(TOKENS.inputBorder, "#ffffff")).toBeGreaterThanOrEqual(3);
    expect(ratio(TOKENS.focusRing, "#ffffff")).toBeGreaterThanOrEqual(3);
  });

  it("tıklanabilir etiket durumları (normal/hover/basılı) tüm tonlarda ≥ 4,5:1", () => {
    for (const tone of Object.values(STATUS_CHIP_INTERACTIVE)) {
      expect(ratio(tone.color, tone.background)).toBeGreaterThanOrEqual(4.5);
      expect(ratio(tone.hoverColor, tone.hoverBackground)).toBeGreaterThanOrEqual(4.5);
      expect(ratio(tone.activeColor, tone.activeBackground)).toBeGreaterThanOrEqual(4.5);
    }
    const root = overrides("MuiChip")?.styleOverrides?.root as (a: {
      ownerState: ChipProps;
    }) => Styles;
    const clickablePrimary = root({ ownerState: { color: "primary" } })[
      "&.MuiChip-clickable"
    ] as Styles;
    expect(clickablePrimary).toMatchObject({
      backgroundColor: STATUS_CHIP_INTERACTIVE.primary.background,
      color: "#ffffff",
      "&:hover, &:focus, &.Mui-focusVisible": {
        backgroundColor: STATUS_CHIP_INTERACTIVE.primary.hoverBackground,
        color: "#ffffff",
      },
    });
  });

  it("birincil renk metin olarak koyu ton (#0062cc ≥ 4,5:1); dolu düğme #007bff kalır", () => {
    // #007bff beyazda 4,5:1'in altında: metin, bağlantı, metin/çerçeveli düğme yazısı koyu ton.
    expect(ratio(TOKENS.primary.main, "#ffffff")).toBeLessThan(4.5);
    expect(ratio(TOKENS.primary.dark, "#ffffff")).toBeGreaterThanOrEqual(4.5);
    expect(ratio(TOKENS.primary.dark, TOKENS.content.background)).toBeGreaterThanOrEqual(4.5);
    const button = overrides("MuiButton")?.styleOverrides;
    expect(button?.textPrimary).toEqual({ color: TOKENS.primary.dark });
    expect(button?.outlinedPrimary).toEqual({
      color: TOKENS.primary.dark,
      borderColor: TOKENS.primary.dark,
    });
    expect(button?.containedPrimary).toMatchObject({ backgroundColor: TOKENS.primary.main });
    const link = overrides("MuiLink")?.styleOverrides?.root as (a: {
      ownerState: { color?: string };
    }) => Styles;
    expect(link({ ownerState: { color: "primary" } })).toMatchObject({
      color: TOKENS.primary.dark,
    });
    expect(link({ ownerState: { color: "inherit" } })).toEqual({});
    const typography = (
      theme.components as Record<string, { variants?: Array<{ props: Styles; style: Styles }> }>
    ).MuiTypography;
    expect(typography?.variants).toContainEqual({
      props: { color: "primary" },
      style: { color: TOKENS.primary.dark },
    });
    expect(TOKENS.topBar.background).toBe(TOKENS.primary.main);
  });

  it("uyarı yazısı/kenarı beyazda ≥ 4,5:1; üst çubuk odak halkası ≥ 3:1", () => {
    expect(theme.palette.warning.dark).toBe(TOKENS.warningDark);
    expect(ratio(TOKENS.warningDark, "#ffffff")).toBeGreaterThanOrEqual(4.5);
    const button = overrides("MuiButton")?.styleOverrides;
    expect(button?.textWarning).toEqual({ color: TOKENS.warningDark });
    expect(button?.outlinedWarning).toMatchObject({ borderColor: TOKENS.warningDark });
    expect(ratio(TOKENS.topBar.focusRing, TOKENS.topBar.background)).toBeGreaterThanOrEqual(3);
    const bar = overrides("MuiAppBar")?.styleOverrides?.colorPrimary as Styles;
    expect(bar["& :focus-visible, & .Mui-focusVisible"]).toMatchObject({
      outline: "2px solid #ffffff",
    });
  });
});

describe("sürücü teması (PWA dokunma hedefi)", () => {
  type Components = Record<string, { styleOverrides?: Styles; defaultProps?: Styles }>;
  const driver = (name: string) => (driverTheme.components as Components)[name];

  it("ana temadan türer: palet aynı, alanlar medium, düğme ≥ 48 px", () => {
    expect(driverTheme.palette.primary.main).toBe(theme.palette.primary.main);
    expect(TOKENS.touchTarget).toBeGreaterThanOrEqual(48);
    expect(driver("MuiTextField")?.defaultProps).toMatchObject({ size: "medium" });
    expect(driver("MuiFormControl")?.defaultProps).toMatchObject({ size: "medium" });
    expect(driver("MuiButton")?.styleOverrides?.root).toMatchObject({
      minHeight: 48,
      fontWeight: 600,
    });
    expect(driver("MuiButton")?.styleOverrides?.sizeSmall).toMatchObject({ minHeight: 48 });
    expect(driver("MuiIconButton")?.styleOverrides?.root).toMatchObject({
      minWidth: 48,
      minHeight: 48,
    });
    // Ana tema değişmedi.
    expect(overrides("MuiTextField")?.defaultProps).toMatchObject({ size: "small" });
    expect(overrides("MuiButton")?.styleOverrides?.root).toMatchObject({ minHeight: 34 });
  });
});
