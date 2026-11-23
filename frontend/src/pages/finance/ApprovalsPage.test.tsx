// @vitest-environment jsdom
import { cleanup, render, screen } from "@testing-library/react";
import { MemoryRouter, Route, Routes, useLocation } from "react-router-dom";
import { afterEach, describe, expect, it } from "vitest";
import "../../i18n";
import { ApprovalsPage } from "./ApprovalsPage";

afterEach(cleanup);

function Where() {
  const location = useLocation();
  return <p>{location.pathname}</p>;
}

describe("ApprovalsPage", () => {
  it("boş iskelet yerine gerçek onay kutusuna (ZTO Ödeme Onay) yönlendirir", async () => {
    render(
      <MemoryRouter initialEntries={["/finance/approvals"]}>
        <Routes>
          <Route path="/finance/approvals" element={<ApprovalsPage />} />
          <Route path="*" element={<Where />} />
        </Routes>
      </MemoryRouter>,
    );
    expect(await screen.findByText("/zto-finans/odeme-onay")).toBeTruthy();
    expect(screen.queryByText("Onay bekleyen kayıt yok.")).toBeNull();
  });
});
