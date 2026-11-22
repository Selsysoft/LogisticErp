// @vitest-environment jsdom
import { Button } from "@mui/material";
import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { TOKENS } from "../theme";
import { SectionBox } from "./SectionBox";

afterEach(cleanup);

function styleText() {
  return Array.from(document.querySelectorAll("style"))
    .map((style) => style.textContent ?? "")
    .join("")
    .replace(/\s+/g, "")
    .toLowerCase();
}

describe("SectionBox (P5-F2a)", () => {
  it("başlıklı bölüm: başlık bölümün erişilebilir adı, eylem ve içerik çizilir", () => {
    render(
      <SectionBox title="Seferler" actions={<Button>Ekle</Button>}>
        <p>içerik</p>
      </SectionBox>,
    );
    const region = screen.getByRole("region", { name: "Seferler" });
    expect(region.tagName).toBe("SECTION");
    expect(screen.getByRole("heading", { level: 2, name: "Seferler" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Ekle" })).toBeTruthy();
    expect(screen.getByText("içerik")).toBeTruthy();
  });

  it("verilen başlık kimliğini kullanır (tablo aria-labelledby için)", () => {
    render(
      <SectionBox title="Araçlar" titleId="arac-baslik">
        x
      </SectionBox>,
    );
    expect(screen.getByRole("heading", { name: "Araçlar" }).id).toBe("arac-baslik");
  });

  it("başlıksız bölüm başlık çizmez", () => {
    render(<SectionBox>yalın</SectionBox>);
    expect(screen.queryByRole("heading")).toBeNull();
    expect(screen.getByText("yalın")).toBeTruthy();
  });

  it.each([
    ["default", TOKENS.box.topLine.default],
    ["primary", TOKENS.box.topLine.primary],
    ["success", TOKENS.box.topLine.success],
    ["warning", TOKENS.box.topLine.warning],
    ["danger", TOKENS.box.topLine.error],
    ["info", TOKENS.box.topLine.info],
  ] as const)("%s tonu üst çizgide tema belirtecini kullanır", (tone, color) => {
    render(
      <SectionBox title="Kutu" tone={tone}>
        x
      </SectionBox>,
    );
    expect(styleText()).toContain(
      `border-top:${TOKENS.box.topLineWidth}pxsolid${color}`.toLowerCase(),
    );
  });
});
