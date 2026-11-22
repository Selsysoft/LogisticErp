// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { useState } from "react";
import { afterEach, describe, expect, it, vi } from "vitest";
import "../i18n";
import { DateField, formatDisplayDate, parseDisplayDate } from "./DateField";

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe("parseDisplayDate / formatDisplayDate", () => {
  it.each([
    ["22.11.2026", "2026-11-22"],
    ["2.3.2026", "2026-03-02"],
    ["22/11/2026", "2026-11-22"],
    ["22-11-2026", "2026-11-22"],
    ["22112026", "2026-11-22"],
    ["2026-11-22", "2026-11-22"],
    [" 29.02.2028 ", "2028-02-29"],
  ])("%s → %s", (text, iso) => {
    expect(parseDisplayDate(text)).toBe(iso);
  });

  it.each(["31.11.2026", "29.02.2027", "00.01.2026", "1.13.2026", "22.11.26", "abc", "2026-02-30"])(
    "geçersiz: %s",
    (text) => {
      expect(parseDisplayDate(text)).toBeNull();
    },
  );

  it("ISO değeri GG.AA.YYYY gösterir; boş/geçersiz boş kalır", () => {
    expect(formatDisplayDate("2026-11-22")).toBe("22.11.2026");
    expect(formatDisplayDate("")).toBe("");
    expect(formatDisplayDate("bozuk")).toBe("");
  });
});

function Harness({
  initial = "",
  onValue,
  min,
}: {
  initial?: string;
  onValue?: (v: string) => void;
  min?: string;
}) {
  const [value, setValue] = useState(initial);
  return (
    <>
      <DateField
        label="Vade"
        value={value}
        min={min}
        onChange={(next) => {
          setValue(next);
          onValue?.(next);
        }}
      />
      <output data-testid="deger">{value}</output>
    </>
  );
}

describe("DateField (P4b-F0)", () => {
  it("ISO değeri 22.11.2026 olarak gösterir", () => {
    render(<Harness initial="2026-11-22" />);
    const input = screen.getByLabelText("Vade") as HTMLInputElement;
    expect(input.value).toBe("22.11.2026");
    expect(input.getAttribute("placeholder")).toBe("GG.AA.YYYY");
    expect(input.getAttribute("inputmode")).toBe("numeric");
  });

  it("GG.AA.YYYY yazımı ISO olarak bildirir; ISO yapıştırma da kabul edilir", () => {
    const onValue = vi.fn();
    render(<Harness onValue={onValue} />);
    const input = screen.getByLabelText("Vade") as HTMLInputElement;
    fireEvent.change(input, { target: { value: "05.01.2027" } });
    expect(screen.getByTestId("deger").textContent).toBe("2027-01-05");
    fireEvent.change(input, { target: { value: "2027-02-01" } });
    expect(screen.getByTestId("deger").textContent).toBe("2027-02-01");
    fireEvent.blur(input);
    expect(input.value).toBe("01.02.2027");
  });

  it("geçersiz girişi reddeder: değer boşalır, alan hatalı ve ipucu görünür", () => {
    render(<Harness initial="2026-11-22" />);
    const input = screen.getByLabelText("Vade") as HTMLInputElement;
    fireEvent.change(input, { target: { value: "31.11.2026" } });
    // Yazarken hata gösterilmez, değer değişmez.
    expect(input.getAttribute("aria-invalid")).toBe("false");
    fireEvent.blur(input);
    expect(screen.getByTestId("deger").textContent).toBe("");
    expect(input.getAttribute("aria-invalid")).toBe("true");
    expect(input.value).toBe("31.11.2026");
    expect(screen.getByText(/Geçerli bir tarih girin/)).toBeTruthy();
    // Düzeltilince hata kalkar.
    fireEvent.change(input, { target: { value: "30.11.2026" } });
    expect(input.getAttribute("aria-invalid")).toBe("false");
    expect(screen.getByTestId("deger").textContent).toBe("2026-11-30");
  });

  it("alt sınırdan önceki tarih geçersiz sayılır", () => {
    render(<Harness min="2026-11-01" />);
    const input = screen.getByLabelText("Vade") as HTMLInputElement;
    fireEvent.change(input, { target: { value: "31.10.2026" } });
    fireEvent.blur(input);
    expect(screen.getByTestId("deger").textContent).toBe("");
    expect(input.getAttribute("aria-invalid")).toBe("true");
  });

  it("silinince boş değer bildirir", () => {
    render(<Harness initial="2026-11-22" />);
    const input = screen.getByLabelText("Vade") as HTMLInputElement;
    fireEvent.change(input, { target: { value: "" } });
    expect(screen.getByTestId("deger").textContent).toBe("");
  });

  it("dışarıdan değişen değer metne yansır", () => {
    const { rerender } = render(<DateField label="Vade" value="2026-01-01" onChange={() => {}} />);
    rerender(<DateField label="Vade" value="2026-12-31" onChange={() => {}} />);
    expect((screen.getByLabelText("Vade") as HTMLInputElement).value).toBe("31.12.2026");
  });

  it("takvim düğmesi gizli yerel seçiciyi açar; seçim ISO olarak bildirilir", () => {
    const showPicker = vi.fn();
    Object.defineProperty(HTMLInputElement.prototype, "showPicker", {
      configurable: true,
      value: showPicker,
    });
    render(<Harness />);
    const button = screen.getByRole("button", { name: "Takvimi aç" });
    // Hangi alanın takvimi olduğu açıklamada (etiket metni); ad etiketle çakışmaz.
    expect(button.getAttribute("aria-describedby")).toBe(
      `${screen.getByLabelText("Vade").id}-label`,
    );
    expect(document.getElementById(button.getAttribute("aria-describedby")!)?.textContent).toBe(
      "Vade",
    );
    fireEvent.click(button);
    expect(showPicker).toHaveBeenCalledTimes(1);
    const native = document.querySelector('input[type="date"]') as HTMLInputElement;
    expect(native.getAttribute("aria-hidden")).toBe("true");
    expect(native.tabIndex).toBe(-1);
    fireEvent.change(native, { target: { value: "2026-11-22" } });
    expect(screen.getByTestId("deger").textContent).toBe("2026-11-22");
    expect((screen.getByLabelText("Vade") as HTMLInputElement).value).toBe("22.11.2026");
    delete (HTMLInputElement.prototype as unknown as Record<string, unknown>).showPicker;
  });

  it("showPicker yoksa (eski tarayıcı) hata vermez, metin alanına odaklanır", () => {
    render(<Harness />);
    fireEvent.click(screen.getByRole("button", { name: "Takvimi aç" }));
    expect(document.activeElement).toBe(screen.getByLabelText("Vade"));
  });
});
