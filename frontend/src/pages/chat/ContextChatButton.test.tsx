// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import "../../i18n";
import { ContextChatButton } from "./ContextChatButton";

vi.mock("./ChatThread", () => ({
  ChatThread: () => <div data-testid="chat-thread-mock">Sohbet içeriği</div>,
}));

describe("ContextChatButton", () => {
  afterEach(() => {
    cleanup();
  });

  it("görünür kapatma düğmesiyle kapanır, dışarı tıklayınca kapanmaz", () => {
    render(
      <ContextChatButton
        scope={{ side: "driver", contextType: "DRIVER_DOCUMENT", contextId: "doc-1" }}
        title="Mesajlar · SRC"
      />,
    );

    fireEvent.click(screen.getByRole("button", { name: "Mesajlar" }));
    expect(screen.getByRole("dialog", { name: "Mesajlar · SRC" })).toBeTruthy();
    expect(screen.getByTestId("chat-thread-mock")).toBeTruthy();

    const backdrop = document.querySelector(".MuiBackdrop-root");
    expect(backdrop).toBeTruthy();
    fireEvent.click(backdrop!);
    expect(screen.getByRole("dialog", { name: "Mesajlar · SRC" })).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Kapat" }));
    expect(screen.queryByRole("dialog", { name: "Mesajlar · SRC" })).toBeNull();
  });
});
