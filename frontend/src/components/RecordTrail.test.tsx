// @vitest-environment jsdom
import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import "../i18n";
import { RecordTrail } from "./RecordTrail";

afterEach(cleanup);

describe("RecordTrail", () => {
  it("oluşturan, son güncelleyen ve zamanları tek satırda yazar", () => {
    render(
      <RecordTrail
        createdByName="Ayşe Kaya"
        createdAt="2026-11-01T10:00:00Z"
        updatedByName="Mehmet Demir"
        updatedAt="2026-11-02T12:30:00Z"
      />,
    );
    const line = screen.getByRole("note", { name: "Kayıt izi" });
    expect(line.textContent).toContain("Oluşturan Ayşe Kaya");
    expect(line.textContent).toContain("Son güncelleyen Mehmet Demir");
    expect(line.textContent).toMatch(/01\.11\.2026/);
    expect(line.textContent).toMatch(/02\.11\.2026/);
  });

  it("hiç güncellenmemişse yalnız oluşturanı gösterir", () => {
    render(<RecordTrail createdByName="Ayşe Kaya" createdAt="2026-11-01T10:00:00Z" />);
    const line = screen.getByRole("note");
    expect(line.textContent).toContain("Oluşturan Ayşe Kaya");
    expect(line.textContent).not.toContain("Son güncelleyen");
  });

  it("ad yoksa kimse yazılmaz, hiçbir bilgi yoksa hiçbir şey çizilmez", () => {
    const { container, rerender } = render(<RecordTrail createdAt="2026-11-01T10:00:00Z" />);
    expect(screen.getByRole("note").textContent).toContain("Oluşturan —");
    rerender(<RecordTrail />);
    expect(container.innerHTML).toBe("");
  });
});
