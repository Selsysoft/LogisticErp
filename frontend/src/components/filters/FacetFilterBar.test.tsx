// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter, useLocation, useNavigate } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../i18n";
import { FacetFilterBar, FacetFilterConfig, filterApiParams } from "./FacetFilterBar";
import { Facet } from "./FacetFilterCard";
import { facetOption } from "./facetTestUtils";

const CONFIG: FacetFilterConfig = {
  chips: { field: "kind", urlKey: "tur", apiParam: "kind", label: "Tür" },
  cards: [
    { field: "owner", urlKey: "sahip", apiParam: "ownerId", label: "Sahip", searchable: true },
  ],
  dateRange: {
    label: "Tarih",
    fromKey: "bas",
    toKey: "son",
    fromParam: "from",
    toParam: "to",
    fromLabel: "Başlangıç",
    toLabel: "Bitiş",
  },
  extra: [{ urlKey: "ara", apiParam: "search" }],
  resetKeys: ["sayfa"],
};

const requests: string[] = [];
const fetchFacets = vi.fn(async (params: URLSearchParams): Promise<Facet[]> => {
  requests.push(params.toString());
  return [
    {
      field: "kind",
      truncated: false,
      values: [
        { value: "A", label: "Birinci", count: 3 },
        { value: "B", label: "İkinci", count: 0 },
      ],
    },
    { field: "owner", truncated: false, values: [{ value: "o1", label: "Ayşe", count: 2 }] },
  ];
});

let search = "";
function Probe() {
  search = useLocation().search;
  const navigate = useNavigate();
  return (
    <button type="button" onClick={() => navigate(-1)}>
      geri
    </button>
  );
}

function renderBar(entry = "/liste") {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[entry]}>
        <FacetFilterBar id="t" config={CONFIG} queryKey={["t"]} fetchFacets={fetchFacets} />
        <Probe />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  requests.length = 0;
  search = "";
});
afterEach(cleanup);

describe("filterApiParams", () => {
  it("adres anahtarlarını uç parametrelerine çevirir, boşları atlar, çoklu değeri korur", () => {
    const params = filterApiParams(
      new URLSearchParams("tur=A&tur=B&sahip=o1&bas=2026-01-01&ara=&sayfa=3&yabanci=1"),
      CONFIG,
    );
    expect(params.toString()).toBe("kind=A&kind=B&ownerId=o1&from=2026-01-01");
  });
});

describe("FacetFilterBar", { timeout: 30_000 }, () => {
  it("çip seçimi adrese yazılır, sayfa sıfırlanır; geri tuşu önceki süzgece döner", async () => {
    renderBar("/liste?sayfa=2");
    const chips = await screen.findByRole("group", { name: "Tür" });
    fireEvent.click(await within(chips).findByRole("button", { name: "Birinci 3" }));
    await waitFor(() => expect(search).toBe("?tur=A"));
    await waitFor(() => expect(requests).toContain("kind=A"));
    expect(
      within(chips).getByRole("button", { name: "Birinci 3" }).getAttribute("aria-pressed"),
    ).toBe("true");
    // Adet 0 olan değer de gösterilir.
    expect(within(chips).getByRole("button", { name: "İkinci 0" })).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "geri" }));
    await waitFor(() => expect(search).toBe("?sayfa=2"));
    expect(
      within(chips).getByRole("button", { name: "Birinci 3" }).getAttribute("aria-pressed"),
    ).toBe("false");
  });

  it("kart seçimi ve tarih özetlenir; özet çipi tek süzgeci, Temizle hepsini kaldırır", async () => {
    renderBar("/liste?ara=x");
    fireEvent.click(await facetOption("Ayşe (2)"));
    fireEvent.change(screen.getByLabelText("Başlangıç"), { target: { value: "2026-11-01" } });
    await waitFor(() => expect(search).toBe("?ara=x&sahip=o1&bas=2026-11-01"));

    const summary = screen.getByRole("group", { name: "Etkin süzgeçler" });
    expect(within(summary).getByText("Sahip: Ayşe")).toBeTruthy();
    expect(within(summary).getByText("Arama: x")).toBeTruthy();
    fireEvent.click(within(summary).getByRole("button", { name: "Sahip: Ayşe süzgecini kaldır" }));
    await waitFor(() => expect(search).toBe("?ara=x&bas=2026-11-01"));

    fireEvent.click(within(summary).getByRole("button", { name: "Temizle" }));
    await waitFor(() => expect(search).toBe(""));
    expect(screen.queryByRole("group", { name: "Etkin süzgeçler" })).toBeNull();
  });

  it("kökte data-testid ve id; tarih özeti GG.AA.YYYY (P4b-F0)", async () => {
    renderBar("/liste?bas=2026-11-01");
    const root = screen.getByTestId("facet-filter-bar");
    expect(root.id).toBe("t");
    const summary = await screen.findByRole("group", { name: "Etkin süzgeçler" });
    expect(within(summary).getByText("Başlangıç: 01.11.2026")).toBeTruthy();
    expect((screen.getByLabelText("Başlangıç") as HTMLInputElement).value).toBe("01.11.2026");
  });

  it("değeri ve seçimi olmayan kart çizilmez; seçili değer varsa kart kalır (P4b-F0)", async () => {
    fetchFacets.mockImplementationOnce(async () => [
      { field: "kind", truncated: false, values: [] },
      { field: "owner", truncated: false, values: [] },
    ]);
    renderBar("/liste");
    await waitFor(() => expect(fetchFacets).toHaveBeenCalled());
    await waitFor(() => expect(screen.queryByRole("region", { name: /^Sahip/ })).toBeNull());
    cleanup();
    fetchFacets.mockImplementationOnce(async () => [
      { field: "owner", truncated: false, values: [] },
    ]);
    renderBar("/liste?sahip=o9");
    expect(await screen.findByRole("region", { name: "Sahip (1)" })).toBeTruthy();
  });
});

describe("FacetFilterBar dar ekran (P4b-F0)", { timeout: 30_000 }, () => {
  beforeEach(() => {
    vi.stubGlobal("matchMedia", (query: string) => ({
      // Yalnız "sm altı" sorgusu eşleşir.
      matches: query.includes("max-width"),
      media: query,
      onchange: null,
      addListener: () => undefined,
      removeListener: () => undefined,
      addEventListener: () => undefined,
      removeEventListener: () => undefined,
      dispatchEvent: () => false,
    }));
  });
  afterEach(() => vi.unstubAllGlobals());

  it("kartlar 'Süzgeçler (n)' düğmesiyle açılır; çipler ve etkin süzgeçler hep görünür", async () => {
    renderBar("/liste?sahip=o1");
    const toggle = await screen.findByRole("button", { name: "Süzgeçler (1)" });
    expect(toggle.getAttribute("aria-expanded")).toBe("false");
    const panel = document.getElementById(toggle.getAttribute("aria-controls") ?? "");
    expect(panel).not.toBeNull();
    // Kapalıyken kart kutuları erişilebilirlik ağacında yok.
    expect(screen.queryByRole("region", { name: /^Sahip/ })).toBeNull();
    expect(await screen.findByRole("group", { name: "Tür" })).toBeTruthy();
    expect(screen.getByRole("group", { name: "Etkin süzgeçler" })).toBeTruthy();
    fireEvent.click(toggle);
    expect(toggle.getAttribute("aria-expanded")).toBe("true");
    expect(await screen.findByRole("region", { name: "Sahip (1)" })).toBeTruthy();
  });
});
