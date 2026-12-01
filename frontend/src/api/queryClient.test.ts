import { describe, expect, it } from "vitest";
import { ApiError } from "./client";
import { queryClient, shouldRetry } from "./queryClient";

const error = (status: number, code = "X") =>
  new ApiError(status, { code, message: "m", details: [], traceId: null });

describe("queryClient yeniden deneme ilkesi", () => {
  it("4xx ve QUERY_TIMEOUT denenmez", () => {
    expect(shouldRetry(0, error(403))).toBe(false);
    expect(shouldRetry(0, error(404))).toBe(false);
    expect(shouldRetry(0, error(503, "QUERY_TIMEOUT"))).toBe(false);
  });

  it("diğer 5xx ve ağ hatası en çok iki kez denenir", () => {
    expect(shouldRetry(0, error(500))).toBe(true);
    expect(shouldRetry(1, new TypeError("network"))).toBe(true);
    expect(shouldRetry(2, error(500))).toBe(false);
  });

  it("varsayılan sorgu seçeneğine bağlıdır", () => {
    expect(queryClient.getDefaultOptions().queries?.retry).toBe(shouldRetry);
  });
});
