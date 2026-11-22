// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import "../../i18n";
import { TOKENS } from "../../theme";
import { MissingStatusIcon } from "./MissingStatusIcon";

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

function styleText() {
  return Array.from(document.querySelectorAll("style"))
    .map((style) => style.textContent ?? "")
    .join("")
    .replace(/\s+/g, "")
    .toLowerCase();
}

describe("MissingStatusIcon (P5-F2a)", () => {
  it("boş ya da verilmemiş listede hiçbir şey çizmez", () => {
    const { container } = render(<MissingStatusIcon missing={[]} />);
    expect(container.innerHTML).toBe("");
    const second = render(<MissingStatusIcon missing={null} />);
    expect(second.container.innerHTML).toBe("");
  });

  it("aria-label eksik sayısını ve Türkçe listeyi okur; bilinmeyen kod kendisiyle görünür", () => {
    render(
      <MissingStatusIcon
        missing={[
          { code: "POD_MISSING", severity: "WARNING" },
          { code: "XYZ_UNKNOWN", severity: "WARNING" },
        ]}
      />,
    );
    const icon = screen.getByRole("img", {
      name: "2 eksik bilgi: Teslim belgesi yok, XYZ_UNKNOWN",
    });
    expect(icon.getAttribute("tabindex")).toBe("0");
  });

  it("kritik eksik varsa kırmızı, kritikler listede önce", () => {
    render(
      <MissingStatusIcon
        missing={[
          { code: "XYZ_UNKNOWN", severity: "WARNING" },
          { code: "POD_MISSING", severity: "CRITICAL" },
        ]}
      />,
    );
    const icon = screen.getByRole("img", {
      name: "2 eksik bilgi: Teslim belgesi yok, XYZ_UNKNOWN",
    });
    expect(icon.getAttribute("data-severity")).toBe("CRITICAL");
    expect(styleText()).toContain(`color:${TOKENS.error}`.toLowerCase());
  });

  it("yalnız uyarıda sarı ton (beyaz zeminde ≥ 3:1 koyu sarı) kullanılır", () => {
    render(<MissingStatusIcon missing={[{ code: "POD_MISSING", severity: "WARNING" }]} />);
    const icon = screen.getByRole("img", { name: "1 eksik bilgi: Teslim belgesi yok" });
    expect(icon.getAttribute("data-severity")).toBe("WARNING");
    expect(styleText()).toContain(`color:${TOKENS.warningDark}`.toLowerCase());
  });

  it("klavye odağında tooltip açılır, eksikleri önem derecesiyle listeler ve ikonu betimler", async () => {
    render(
      <MissingStatusIcon
        missing={[
          { code: "ABC", severity: "WARNING" },
          { code: "POD_MISSING", severity: "CRITICAL" },
        ]}
      />,
    );
    const icon = screen.getByRole("img", { name: /^2 eksik bilgi/ });
    // jsdom `:focus-visible` desteklemez; MUI Tooltip klavye odağını bu seçiciyle anlar.
    const matches = Element.prototype.matches;
    vi.spyOn(Element.prototype, "matches").mockImplementation(function (
      this: Element,
      selector: string,
    ) {
      return selector === ":focus-visible" ? this === icon : matches.call(this, selector);
    });
    await act(async () => {
      icon.focus();
      fireEvent.focus(icon);
    });
    const tooltip = await screen.findByRole("tooltip");
    const items = Array.from(tooltip.querySelectorAll("li")).map((li) => li.textContent);
    expect(items).toEqual(["Teslim belgesi yok (Kritik)", "ABC (Uyarı)"]);
    expect(icon.getAttribute("aria-describedby")).toBeTruthy();
  });
});
