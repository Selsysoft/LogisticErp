import { describe, expect, it } from "vitest";
import type { QueuedOp } from "./offlineQueue";
import { effectiveStatus } from "./offlineQueue";
import { allowedSteps, lastQueuedStep, undoAvailable } from "./tripSteps";
import type { TripSteps } from "./types";

function op(
  kind: QueuedOp["kind"],
  fields: Record<string, string> = {},
  failure: string | null = null,
): QueuedOp {
  return {
    clientId: Math.random().toString(),
    owner: "o",
    kind,
    tripId: "t1",
    label: "",
    fields,
    files: {},
    createdAt: 0,
    failure,
  };
}

const SERVER: TripSteps = {
  phase: "START",
  allowed: ["ARRIVED_PICKUP"],
  undoKind: null,
  undoUntil: null,
};

describe("sefer adımları görünümü (sofor.md §11)", () => {
  it("bekleyen işlem yokken sunucunun sıradaki adımı", () => {
    expect(allowedSteps(SERVER, "t1", [])).toEqual(["ARRIVED_PICKUP"]);
  });

  it("çevrimdışı bekleyen adım sıradaki adımı cihazda ilerletir; başarısız işlem sayılmaz", () => {
    const ops = [op("EVENT", { kind: "ARRIVED_PICKUP" }), op("EVENT", { kind: "BREAK" })];
    expect(lastQueuedStep("t1", ops)).toBe("ARRIVED_PICKUP");
    expect(allowedSteps(SERVER, "t1", ops)).toEqual(["LOADED"]);
    expect(allowedSteps(SERVER, "t1", [op("POD")])).toEqual(["FINISHED"]);
    expect(allowedSteps(SERVER, "t1", [op("EVENT", { kind: "LOADED" }, "hata")])).toEqual([
      "ARRIVED_PICKUP",
    ]);
  });

  it("geri alma süre içinde ve bekleyen işlem yokken sunulur", () => {
    const steps: TripSteps = {
      ...SERVER,
      undoKind: "ARRIVED_PICKUP",
      undoUntil: "2026-12-19T10:10:00Z",
    };
    const before = Date.parse("2026-12-19T10:05:00Z");
    expect(undoAvailable(steps, "t1", [], before)).toBe(true);
    expect(undoAvailable(steps, "t1", [], Date.parse("2026-12-19T10:10:01Z"))).toBe(false);
    expect(undoAvailable(steps, "t1", [op("EVENT", { kind: "BREAK" })], before)).toBe(false);
    expect(undoAvailable(undefined, "t1", [], before)).toBe(false);
  });

  it("bekleyen müşteriye varış yüklenmiş seferi yolda gösterir", () => {
    expect(effectiveStatus("LOADED", "t1", [op("EVENT", { kind: "ARRIVED_DELIVERY" })])).toBe(
      "IN_TRANSIT",
    );
  });
});
