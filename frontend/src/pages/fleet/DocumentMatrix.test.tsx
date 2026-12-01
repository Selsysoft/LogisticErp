// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, configure, fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";

configure({ asyncUtilTimeout: 5000 });

const downloads: string[] = [];
const calls: string[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiDownload: async (path: string, name: string) => {
      downloads.push(`${path}|${name}`);
    },
    apiGet: async (path: string) => {
      calls.push(path);
      if (path === "/fleet/settings") {
        return {
          requiredVehicleDocuments: ["INSPECTION", "KASKO"],
          requiredTrailerDocuments: ["INSPECTION", "CMR_INSURANCE"],
        };
      }
      return {
        rows: [
          row("v1", "34 AAA 01", "INSPECTION", 12),
          row("v1", "34 AAA 01", "KASKO", 200),
          row("v2", "34 BBB 02", "INSPECTION", -5),
          row("v3", "34 CCC 03", "INSPECTION", 90),
          row("v3", "34 CCC 03", "KASKO", 90),
          row("v3", "34 CCC 03", "EXHAUST", 400),
          row("v5", "34 EEE 05", "INSPECTION", 300),
        ],
        // Hiç belgesi olmayan araç: sunucu includeEmpty=true ile ayrıca verir.
        emptySubjects: [{ subjectType: "VEHICLE", subjectId: "v4", label: "34 DDD 04" }],
        // Paket 15 K3: dorse kendi zorunlu kümesine (muayene + CMR) bakar.
        trailerIds: ["v5"],
      };
    },
  };
});

function row(subjectId: string, subjectLabel: string, docType: string, daysLeft: number) {
  return { subjectId, subjectLabel, docType, expiresOn: "2027-01-01", daysLeft };
}

import "../../i18n";
import { DocumentMatrix } from "./DocumentMatrix";

afterEach(() => {
  cleanup();
  downloads.length = 0;
  calls.length = 0;
});

function renderMatrix() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <DocumentMatrix />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe("Araç belge takip çizelgesi (P11-F2)", { timeout: 30_000 }, () => {
  it("kalan gün, süresi geçmiş ve eksik zorunlu belge hücrelerini gösterir", async () => {
    renderMatrix();
    expect(await screen.findByText("34 AAA 01")).toBeTruthy();
    expect(screen.getByLabelText("Muayene: 12 gün kaldı")).toBeTruthy();
    expect(screen.getByLabelText("Muayene: 5 gün geçti")).toBeTruthy();
    // 34 BBB 02'nin zorunlu kaskosu yok; belgesiz 34 DDD 04'ün iki zorunlu belgesi de yok.
    // Dorse 34 EEE 05'in kaskosu zorunlu değil, CMR'si yok.
    expect(screen.getAllByText("Yok").length).toBe(4);
    expect(
      calls.some((path) => path.startsWith("/reports/document-calendar?subjectType=VEHICLE")),
    ).toBe(true);
    expect(calls.some((path) => path.includes("includeEmpty=true"))).toBe(true);
  });

  it("hiç belgesi olmayan araç satırı zorunlu belgeler için Yok hücreleriyle görünür", async () => {
    renderMatrix();
    const link = await screen.findByText("34 DDD 04");
    const cells = link.closest("tr")!.querySelectorAll("td");
    expect(link.closest("tr")!.textContent).toContain("Yok");
    // Muayene ve Kasko zorunlu: iki hücre "Yok"; diğer türler "—".
    expect(Array.from(cells).filter((cell) => cell.textContent === "Yok").length).toBe(2);
    fireEvent.click(screen.getByRole("checkbox", { name: "Yalnız sorunlu araçlar" }));
    expect(screen.getByText("34 DDD 04")).toBeTruthy();
  });

  it("dorse kendi zorunlu kümesine bakar: CMR yoksa Yok, kasko eksik sayılmaz", async () => {
    renderMatrix();
    const label = await screen.findByText("34 EEE 05");
    const cells = Array.from(label.closest("tr")!.querySelectorAll("td"));
    expect(cells.filter((cell) => cell.textContent === "Yok").length).toBe(1);
    expect(screen.getByRole("columnheader", { name: "CMR sigortası" })).toBeTruthy();
  });

  it("arama ve yalnız sorunlu araç süzgeci satırları daraltır", async () => {
    renderMatrix();
    await screen.findByText("34 CCC 03");
    fireEvent.click(screen.getByRole("checkbox", { name: "Yalnız sorunlu araçlar" }));
    expect(screen.queryByText("34 CCC 03")).toBeNull();
    expect(screen.getByText("34 BBB 02")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Araç ara"), { target: { value: "zzz" } });
    expect(await screen.findByText("Süzgece uyan araç yok.")).toBeTruthy();
  });

  it("Excel düğmesi sunucu dışa aktarımını araç süzgeciyle çağırır", async () => {
    renderMatrix();
    await screen.findByText("34 AAA 01");
    fireEvent.click(screen.getByRole("button", { name: "Excel indir" }));
    await vi.waitFor(() => expect(downloads.length).toBe(1));
    expect(downloads[0]).toContain("/reports/document-calendar/export?");
    expect(downloads[0]).toContain("subjectType=VEHICLE");
    expect(downloads[0]).toContain("format=XLSX");
    expect(downloads[0]).toContain("arac-belge-takibi.xlsx");
    expect(downloads[0]).toContain("includeEmpty=true");
    expect(downloads[0]).not.toContain("onlyIssues");
  });

  it("yalnız sorunlular seçiliyse dışa aktarım onlyIssues=true taşır", async () => {
    renderMatrix();
    await screen.findByText("34 AAA 01");
    fireEvent.click(screen.getByRole("checkbox", { name: "Yalnız sorunlu araçlar" }));
    fireEvent.click(screen.getByRole("button", { name: "Excel indir" }));
    await vi.waitFor(() => expect(downloads.length).toBe(1));
    expect(downloads[0]).toContain("onlyIssues=true");
    expect(downloads[0]).toContain("includeEmpty=true");
  });
});
