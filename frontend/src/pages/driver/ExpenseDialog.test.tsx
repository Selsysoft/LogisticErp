// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import "../../i18n";
import { ExpenseDialog } from "./ExpenseDialog";
import type { MyExpense } from "./types";

const enqueue = vi.fn(async () => undefined);
const shrink = vi.fn(async (file: Blob) => file);

vi.mock("./driverQueue", () => ({
  useDriverQueue: (select: (s: { enqueue: typeof enqueue }) => unknown) => select({ enqueue }),
  shrinkImage: (file: Blob) => shrink(file),
}));

afterEach(() => {
  cleanup();
  enqueue.mockClear();
  shrink.mockClear();
});

function images(count: number) {
  return Array.from(
    { length: count },
    (_, i) => new File(["x"], `f${i}.jpg`, { type: "image/jpeg" }),
  );
}

describe("ExpenseDialog", () => {
  it("PDF'i küçültmeden olduğu gibi kuyruğa koyar", async () => {
    render(<ExpenseDialog tripId="t1" onClose={() => undefined} />);
    const input = screen.getByTestId("expense-images") as HTMLInputElement;
    expect(input.accept).toContain("application/pdf");
    fireEvent.change(screen.getByRole("textbox", { name: /^Tutar/ }), { target: { value: "50" } });
    const pdf = new File(["%PDF-1.4"], "fatura.pdf", { type: "application/pdf" });
    fireEvent.change(input, { target: { files: [pdf, ...images(1)] } });

    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(enqueue).toHaveBeenCalledTimes(1));
    const call = (enqueue.mock.calls[0] as unknown as [{ files: Record<string, Blob> }])[0];
    expect(call.files.receipt).toBe(pdf);
    expect(shrink).toHaveBeenCalledTimes(1);
  });

  it("en çok 6 dosya alır ve hepsini kuyruğa aynı alanla koyar", async () => {
    render(<ExpenseDialog tripId="t1" onClose={() => undefined} />);
    fireEvent.change(screen.getByRole("textbox", { name: /^Tutar/ }), { target: { value: "120" } });
    fireEvent.change(screen.getByTestId("expense-images"), { target: { files: images(7) } });

    expect(screen.getByText("En çok 6 dosya eklenebilir.")).toBeTruthy();
    expect(screen.getByText("Fiş dosyaları (6/6)")).toBeTruthy();
    expect(screen.queryByTestId("expense-images")).toBeNull();

    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(enqueue).toHaveBeenCalledTimes(1));
    const call = (enqueue.mock.calls[0] as unknown as [{ files: Record<string, Blob> }])[0];
    expect(Object.keys(call.files)).toEqual([
      "receipt",
      "receipt#2",
      "receipt#3",
      "receipt#4",
      "receipt#5",
      "receipt#6",
    ]);
  });

  it("reddedilen masrafı alanlarıyla açar ve yeniden gönderim olarak kuyruğa koyar", async () => {
    const rejected: MyExpense = {
      id: "e1",
      shipmentId: "t1",
      kind: "TOLL",
      money: { amount: "99", currency: "EUR" },
      date: "2026-12-01",
      description: "Köprü",
      status: "REJECTED",
      reviewNote: "Fiş okunmuyor",
      resubmitted: false,
    };
    render(<ExpenseDialog tripId="t1" resubmit={rejected} onClose={() => undefined} />);

    expect(screen.getByText("Masrafı yeniden gönder")).toBeTruthy();
    expect(screen.getByText("Fiş okunmuyor")).toBeTruthy();
    expect((screen.getByRole("textbox", { name: /^Tutar/ }) as HTMLInputElement).value).toBe("99");

    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(enqueue).toHaveBeenCalledTimes(1));
    const call = (enqueue.mock.calls[0] as unknown as [{ fields: Record<string, string> }])[0];
    expect(call.fields).toMatchObject({
      resubmitOf: "e1",
      kind: "TOLL",
      currency: "EUR",
      description: "Köprü",
    });
  });
});
