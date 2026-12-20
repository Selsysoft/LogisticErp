// @vitest-environment jsdom
import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import "../../i18n";
import { BalanceAmount } from "./parts";

afterEach(cleanup);

describe("BalanceAmount", () => {
  it("dövizli bakiyede finans carisiyle aynı TL karşılığını gösterir", () => {
    render(<BalanceAmount line={{ currency: "EUR", amount: 100, tlAmount: 3500 }} />);

    expect(screen.getByText(/TL karşılığı/)).toBeTruthy();
    expect(screen.getByText(/TL karşılığı/).getAttribute("title")).toContain("işlem günü");
  });

  it("TL bakiyede ve eski yanıtta TL karşılığı satırı yok", () => {
    render(<BalanceAmount line={{ currency: "TRY", amount: 100, tlAmount: 100 }} />);
    render(<BalanceAmount line={{ currency: "USD", amount: 5 }} />);

    expect(screen.queryByText(/TL karşılığı/)).toBeNull();
  });
});
