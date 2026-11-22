// @vitest-environment jsdom
import { TableBody, TableCell, TableHead, TableRow } from "@mui/material";
import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { TableSurface } from "./TableSurface";

afterEach(cleanup);

function rows() {
  return (
    <>
      <TableHead>
        <TableRow>
          <TableCell>Plaka</TableCell>
        </TableRow>
      </TableHead>
      <TableBody>
        <TableRow>
          <TableCell>34 ABC 123</TableCell>
        </TableRow>
      </TableBody>
    </>
  );
}

describe("TableSurface (P5-F2a)", () => {
  it("kaydırılan kap: region + aria-labelledby + tabIndex 0; tablo aynı başlıkla adlanır", () => {
    render(
      <>
        <h2 id="t-baslik">Araçlar</h2>
        <TableSurface labelledBy="t-baslik">{rows()}</TableSurface>
      </>,
    );
    const region = screen.getByRole("region", { name: "Araçlar" });
    expect(region.getAttribute("tabindex")).toBe("0");
    const table = screen.getByRole("table", { name: "Araçlar" });
    expect(region.contains(table)).toBe(true);
    expect(table.className).not.toContain("MuiTable-stickyHeader");
  });

  it("stickyHeader seçeneği başlığı sabitler, sıkı boyut geçer", () => {
    render(
      <>
        <h2 id="t2">Seferler</h2>
        <TableSurface labelledBy="t2" stickyHeader maxHeight={400} size="small">
          {rows()}
        </TableSurface>
      </>,
    );
    const table = screen.getByRole("table", { name: "Seferler" });
    expect(table.className).toContain("MuiTable-stickyHeader");
    expect(screen.getByText("34 ABC 123").className).toContain("MuiTableCell-sizeSmall");
  });
});
