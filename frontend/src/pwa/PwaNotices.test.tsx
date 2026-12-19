// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it } from "vitest";
import "../i18n";
import type { DeviceInfo } from "./device";
import { PwaNotices } from "./PwaNotices";
import { usePwaUpdate } from "./serviceWorker";

const OK: DeviceInfo = {
  platform: "android",
  version: [13, 0],
  supported: true,
  needsInstall: false,
};

beforeEach(() => {
  localStorage.clear();
  usePwaUpdate.setState({ waiting: null });
});

afterEach(cleanup);

describe("şoför PWA bildirimleri", () => {
  it("uygun cihazda ve güncelleme yokken hiçbir şey göstermez", () => {
    const { container } = render(<PwaNotices device={OK} />);
    expect(container.textContent).toBe("");
  });

  it("bekleyen sürümde Yenile düğmesi çalışan çalışana devretme iletisi yollar", () => {
    const messages: unknown[] = [];
    usePwaUpdate.setState({
      waiting: { postMessage: (m: unknown) => messages.push(m) } as unknown as ServiceWorker,
    });
    render(<PwaNotices device={OK} />);
    fireEvent.click(screen.getByRole("button", { name: "Yenile" }));
    expect(messages).toEqual([{ type: "SKIP_WAITING" }]);
  });

  it("eski sürüm uyarısı gösterir", () => {
    render(<PwaNotices device={{ ...OK, version: [9, 0], supported: false }} />);
    expect(screen.getByText(/desteklenmiyor/)).toBeTruthy();
  });

  it("iOS tarayıcıda ana ekran rehberi gösterir; kapatılınca bir daha gelmez", () => {
    const ios: DeviceInfo = {
      platform: "ios",
      version: [17, 2],
      supported: true,
      needsInstall: true,
    };
    render(<PwaNotices device={ios} />);
    fireEvent.click(screen.getByRole("button", { name: "Anladım" }));
    expect(screen.queryByText(/ana ekrana ekleyin/)).toBeNull();
    cleanup();
    render(<PwaNotices device={ios} />);
    expect(screen.queryByText(/ana ekrana ekleyin/)).toBeNull();
  });
});
