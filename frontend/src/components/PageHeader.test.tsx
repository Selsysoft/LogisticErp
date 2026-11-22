// @vitest-environment jsdom
import { Button } from "@mui/material";
import { cleanup, render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it } from "vitest";
import "../i18n";
import { PageHeader } from "./PageHeader";

afterEach(cleanup);

describe("PageHeader (P5-F2a)", () => {
  it("h1 başlık, alt başlık ve eylem çizer; kırıntısız sayfada gezinme yok", () => {
    render(
      <MemoryRouter>
        <PageHeader title="Seferler" subtitle="Tüm seferler" actions={<Button>Yeni</Button>} />
      </MemoryRouter>,
    );
    expect(screen.getByRole("heading", { level: 1, name: "Seferler" })).toBeTruthy();
    expect(screen.getByText("Tüm seferler")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Yeni" })).toBeTruthy();
    expect(screen.queryByRole("navigation")).toBeNull();
  });

  it("kırıntıda modül adı düz metin, ara adım bağlantı, son adım geçerli sayfa", () => {
    render(
      <MemoryRouter>
        <PageHeader
          title="34 ABC 123"
          module="Filo"
          trail={[{ label: "Araçlar", to: "/fleet/vehicles" }, { label: "34 ABC 123" }]}
        />
      </MemoryRouter>,
    );
    const nav = screen.getByRole("navigation", { name: "Kırıntı yolu" });
    const scope = within(nav);
    expect(scope.getByText("Filo").closest("a")).toBeNull();
    expect(scope.getByRole("link", { name: "Araçlar" }).getAttribute("href")).toBe(
      "/fleet/vehicles",
    );
    expect(scope.getAllByRole("link")).toHaveLength(1);
    expect(scope.getByText("34 ABC 123").getAttribute("aria-current")).toBe("page");
    expect(scope.getByText("Filo").getAttribute("aria-current")).toBeNull();
  });

  it("yalnız modül adı varsa o geçerli sayfadır", () => {
    render(
      <MemoryRouter>
        <PageHeader title="Raporlar" module="Raporlar" />
      </MemoryRouter>,
    );
    const nav = screen.getByRole("navigation", { name: "Kırıntı yolu" });
    expect(within(nav).getByText("Raporlar").getAttribute("aria-current")).toBe("page");
    expect(within(nav).queryAllByRole("link")).toHaveLength(0);
  });
});
