// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter, useLocation } from "react-router-dom";
import { afterEach, describe, expect, it } from "vitest";
import "../../i18n";
import { ClientFacetAccessors, useClientFacets, useClientPaging } from "./clientFacets";
import { FacetFilterBar, FacetFilterConfig } from "./FacetFilterBar";
import { openFacet } from "./facetTestUtils";

interface Row {
  id: string;
  kind: string;
  owner: string;
}

const OWNERS = Array.from({ length: 12 }, (_, i) => `Sahip ${String(i + 1).padStart(2, "0")}`);
const ROWS: Row[] = OWNERS.flatMap((owner, i) => [
  { id: `${i}a`, kind: "A", owner },
  ...(i < 3 ? [{ id: `${i}b`, kind: "B", owner }] : []),
]);

const CONFIG: FacetFilterConfig = {
  chips: { field: "kind", urlKey: "tur", apiParam: "kind", label: "Tür" },
  cards: [{ field: "owner", urlKey: "sahip", apiParam: "owner", label: "Sahip" }],
};
const ACCESSORS: ClientFacetAccessors<Row> = {
  fields: { kind: { value: (r) => r.kind }, owner: { value: (r) => r.owner } },
};

let search = "";
function Harness({ total }: { total: number }) {
  search = useLocation().search;
  const filter = useClientFacets(ROWS, total, CONFIG, ACCESSORS);
  const paging = useClientPaging(filter.rows, filter.filterKey, 5);
  return (
    <>
      <FacetFilterBar id="t" config={CONFIG} client={filter.state} />
      <output data-testid="ozet">
        {filter.rows.length}|{paging.pagination.page}|{paging.pageRows.length}
      </output>
      <button type="button" onClick={() => paging.pagination.onPage(2)}>
        sayfa3
      </button>
    </>
  );
}

function renderHarness(entry = "/liste", total = ROWS.length) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[entry]}>
        <Harness total={total} />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

afterEach(() => {
  cleanup();
  search = "";
});

describe("FacetFilterBar istemci modu", { timeout: 30_000 }, () => {
  it("adetler istemcide; çip seçimi adrese yazılır ve diğer kartın adetlerini daraltır", async () => {
    renderHarness();
    const chips = screen.getByRole("group", { name: "Tür" });
    expect(within(chips).getByRole("button", { name: "A 12" })).toBeTruthy();
    openFacet("Sahip");
    expect(screen.getByRole("checkbox", { name: "Sahip 01 (2)" })).toBeTruthy();
    expect(screen.getByTestId("ozet").textContent).toBe("15|0|5");

    fireEvent.click(within(chips).getByRole("button", { name: "B 3" }));
    await waitFor(() => expect(search).toBe("?tur=B"));
    expect(screen.getByTestId("ozet").textContent).toBe("3|0|3");
    // Kaskad: sahip kartı yalnız B'li satırları sayar; tür çipi kendi seçimini yok sayar.
    expect(screen.getByRole("checkbox", { name: "Sahip 01 (1)" })).toBeTruthy();
    expect(screen.queryByRole("checkbox", { name: /Sahip 04/ })).toBeNull();
    expect(within(chips).getByRole("button", { name: "A 12" })).toBeTruthy();
  });

  it("adresteki süzgeç ilk çizimde uygulanır; süzgeç değişince sayfa başa döner", async () => {
    renderHarness("/liste?sahip=Sahip%2001&sahip=Sahip%2002");
    expect(screen.getByTestId("ozet").textContent).toBe("4|0|4");
    openFacet("Sahip");
    expect(screen.getByRole("checkbox", { name: "Sahip 01 (2)" })).toHaveProperty("checked", true);

    fireEvent.click(screen.getByRole("button", { name: "Temizle" }));
    await waitFor(() => expect(search).toBe(""));
    fireEvent.click(screen.getByRole("button", { name: "sayfa3" }));
    expect(screen.getByTestId("ozet").textContent).toBe("15|2|5");
    fireEvent.click(
      within(screen.getByRole("group", { name: "Tür" })).getByRole("button", {
        name: "A 12",
      }),
    );
    await waitFor(() => expect(search).toBe("?tur=A"));
    expect(screen.getByTestId("ozet").textContent).toBe("12|0|5");
  });

  it("değer çoksa kart içi arama istemcide süzer, seçili değer görünür kalır", async () => {
    renderHarness("/liste?sahip=Sahip%2001");
    openFacet("Sahip");
    const box = screen.getByLabelText("Sahip içinde ara");
    fireEvent.change(box, { target: { value: "sahip 1" } });
    // Gecikmesiz: istek yok, değerler hemen süzülür.
    expect(screen.getByRole("checkbox", { name: "Sahip 10 (1)" })).toBeTruthy();
    expect(screen.getByRole("checkbox", { name: "Sahip 12 (1)" })).toBeTruthy();
    expect(screen.queryByRole("checkbox", { name: /Sahip 05/ })).toBeNull();
    expect(screen.getByRole("checkbox", { name: "Sahip 01 (2)" })).toHaveProperty("checked", true);
    fireEvent.change(box, { target: { value: "yok" } });
    expect(screen.queryByText("Değer yok")).toBeNull();
    expect(screen.getAllByRole("checkbox")).toHaveLength(1);
  });

  it("toplam yüklenenden fazlaysa kısmi liste uyarısı görünür", () => {
    renderHarness("/liste", 450);
    expect(screen.getByTestId("t-kismi").textContent).toContain("200 kaydı aşıyor");
  });

  it("liste tamsa uyarı yok", () => {
    renderHarness();
    expect(screen.queryByTestId("t-kismi")).toBeNull();
  });
});
