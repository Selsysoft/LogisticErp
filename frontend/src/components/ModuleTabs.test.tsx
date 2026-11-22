// @vitest-environment jsdom
import { Tab, Tabs } from "@mui/material";
import { cleanup, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it } from "vitest";
import "../i18n";
import { ModuleTabs } from "./ModuleTabs";

afterEach(cleanup);

function styleText() {
  return Array.from(document.querySelectorAll("style"))
    .map((style) => style.textContent ?? "")
    .join("")
    .replace(/\s+/g, "");
}

const TABS = [
  { path: "/fleet", label: "fleet.tabs.dashboard" },
  { path: "/fleet/vehicles", label: "fleet.tabs.vehicles" },
  { path: "/fleet/drivers", label: "fleet.tabs.drivers" },
];

describe("ModuleTabs (P4b-F0)", () => {
  it("sekmeler bağlantı; seçili sekme işaretli; sekme listesi adlandırılmış", () => {
    render(
      <MemoryRouter>
        <ModuleTabs tabs={TABS} value="/fleet/drivers" label="Filo" />
      </MemoryRouter>,
    );
    const list = screen.getByRole("tablist", { name: "Filo" });
    expect(list).toBeTruthy();
    const drivers = screen.getByRole("tab", { name: "Sürücüler" });
    expect(drivers.getAttribute("href")).toBe("/fleet/drivers");
    expect(drivers.getAttribute("aria-selected")).toBe("true");
    expect(screen.getByRole("tab", { name: "Araçlar" }).getAttribute("aria-selected")).toBe(
      "false",
    );
  });

  it("dar ekranda da kaydırma düğmeleri açık (allowScrollButtonsMobile)", () => {
    // MUI, allowScrollButtonsMobile yoksa kök sınıfa xs'te düğmeleri gizleyen kural ekler.
    const hides = (root: Element) => {
      const cls = Array.from(root.classList).find((name) => name.startsWith("css-"));
      // styleText() boşlukları siler: ".css-x .MuiTabs-scrollButtons" → ".css-x.MuiTabs-scrollButtons".
      return styleText().includes(`.${cls}.MuiTabs-scrollButtons{display:none;}`);
    };
    // Kontrol: prop'suz MUI Tabs bu kuralı üretir.
    const plain = render(
      <Tabs value={false} variant="scrollable" scrollButtons="auto">
        <Tab label="A" />
      </Tabs>,
    );
    expect(hides(plain.container.querySelector(".MuiTabs-root")!)).toBe(true);
    cleanup();
    const ours = render(
      <MemoryRouter>
        <ModuleTabs tabs={TABS} value={false} label="Filo" />
      </MemoryRouter>,
    );
    expect(hides(ours.container.querySelector(".MuiTabs-root")!)).toBe(false);
  });
});
