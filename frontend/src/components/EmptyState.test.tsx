// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Button } from "@mui/material";
import { afterEach, describe, expect, it, vi } from "vitest";
import { EmptyState } from "./EmptyState";

afterEach(cleanup);

describe("EmptyState (P4b-F0)", () => {
  it("başlık, açıklama ve birincil eylemi çizer", () => {
    const onAdd = vi.fn();
    render(
      <EmptyState
        title="Henüz depo yok"
        description="İlk depoyu ekleyerek başlayın."
        action={<Button onClick={onAdd}>Depo ekle</Button>}
      />,
    );
    expect(screen.getByText("Henüz depo yok")).toBeTruthy();
    expect(screen.getByText("İlk depoyu ekleyerek başlayın.")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Depo ekle" }));
    expect(onAdd).toHaveBeenCalledTimes(1);
  });

  it("dense kipte daha az dikey boşluk; eylemsiz de çizilir", () => {
    const { container } = render(<EmptyState title="Kayıt yok." dense />);
    const root = container.firstElementChild as HTMLElement;
    expect(getComputedStyle(root).paddingTop).toBe("24px");
    expect(screen.queryByRole("button")).toBeNull();
    cleanup();
    const wide = render(<EmptyState title="Kayıt yok." />);
    expect(getComputedStyle(wide.container.firstElementChild as HTMLElement).paddingTop).toBe(
      "48px",
    );
  });
});
