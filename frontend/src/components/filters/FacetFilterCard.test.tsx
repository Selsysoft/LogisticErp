// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import "../../i18n";
import { Facet, FacetFilterCard, FacetValue } from "./FacetFilterCard";
import { openFacet } from "./facetTestUtils";

const values = (n: number): FacetValue[] =>
  Array.from({ length: n }, (_, i) => ({ value: `id${i}`, label: `Değer ${i}`, count: i + 1 }));

function renderCard(facet: Facet, props: Partial<Parameters<typeof FacetFilterCard>[0]> = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const onToggle = vi.fn();
  render(
    <QueryClientProvider client={client}>
      <FacetFilterCard
        id="kart"
        title="Plaka"
        facet={facet}
        selected={[]}
        onToggle={onToggle}
        labelOf={(value) => `etiket-${value}`}
        searchKey={["test"]}
        {...props}
      />
    </QueryClientProvider>,
  );
  return { onToggle };
}

afterEach(cleanup);

describe("FacetFilterCard", () => {
  it("değerleri adetle listeler, seçim onToggle'a gider; az değerde arama yok", () => {
    const search = vi.fn();
    const { onToggle } = renderCard(
      { field: "plate", values: values(3), truncated: false },
      { search },
    );
    expect(screen.getByRole("region", { name: "Plaka" })).toBeTruthy();
    openFacet("Plaka");
    expect(screen.queryByLabelText("Plaka içinde ara")).toBeNull();
    fireEvent.click(screen.getByRole("checkbox", { name: "Değer 1 (2)" }));
    expect(onToggle).toHaveBeenCalledWith("id1", true);
  });

  it("8'den çok değerde arama açılır ve sunucu sonucunu gösterir", async () => {
    const search = vi.fn(async (q: string) => [{ value: "x", label: `${q}-bulundu`, count: 7 }]);
    renderCard({ field: "plate", values: values(9), truncated: false }, { search });
    openFacet("Plaka");
    fireEvent.change(screen.getByLabelText("Plaka içinde ara"), { target: { value: "34" } });
    // Arama gecikmeli (SEARCH_DELAY_MS) + sorgu; tam koşuda 1 sn'lik varsayılan bekleme yetmiyor.
    expect(
      await screen.findByRole("checkbox", { name: "34-bulundu (7)" }, { timeout: 5000 }),
    ).toBeTruthy();
    expect(search).toHaveBeenCalledWith("34");
    expect(screen.queryByRole("checkbox", { name: "Değer 0 (1)" })).toBeNull();
  });

  it("sunucu listeyi kestiyse az değerde de arama açılır ve uyarı görünür", () => {
    renderCard({ field: "plate", values: values(2), truncated: true }, { search: vi.fn() });
    openFacet("Plaka");
    expect(screen.getByLabelText("Plaka içinde ara")).toBeTruthy();
    expect(screen.getByText(/İlk 50 değer/)).toBeTruthy();
  });

  it("listede olmayan seçili değer önbellek etiketiyle kalır ve kaldırılabilir", async () => {
    const { onToggle } = renderCard(
      { field: "plate", values: values(2), truncated: false },
      { selected: ["gizli"] },
    );
    openFacet("Plaka");
    const box = screen.getByRole("checkbox", { name: "etiket-gizli" }) as HTMLInputElement;
    expect(box.checked).toBe(true);
    fireEvent.click(box);
    await waitFor(() => expect(onToggle).toHaveBeenCalledWith("gizli", false));
    expect(screen.getByRole("heading", { name: "Plaka (1)" })).toBeTruthy();
  });
});
