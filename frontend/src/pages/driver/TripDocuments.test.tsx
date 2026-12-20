// @vitest-environment jsdom
import { describe, expect, it, vi } from "vitest";
import { documentPath, shareOrDownload, type DriverTripDocument } from "./TripDocuments";

const pdf = new Blob(["%PDF"], { type: "application/pdf" });

describe("shareOrDownload", () => {
  it("Web Share dosya destekliyorsa dosyanın kendisini paylaşır", async () => {
    const share = vi.fn(async () => undefined);
    const nav = { canShare: vi.fn(() => true), share };
    expect(await shareOrDownload(pdf, "cmr.pdf", nav)).toBe("shared");
    const data = (share.mock.calls[0] as unknown as [ShareData])[0];
    expect(data.files?.[0].name).toBe("cmr.pdf");
  });

  it("desteklenmezse indirir; bağlantı üretmez", async () => {
    URL.createObjectURL = vi.fn(() => "blob:x");
    URL.revokeObjectURL = vi.fn();
    const click = vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => {});
    const share = vi.fn();
    const nav = { canShare: vi.fn(() => false), share };
    expect(await shareOrDownload(pdf, "cmr.pdf", nav)).toBe("downloaded");
    expect(share).not.toHaveBeenCalled();
    expect(click).toHaveBeenCalledTimes(1);
    expect(await shareOrDownload(pdf, "cmr.pdf", undefined)).toBe("downloaded");
  });
});

describe("documentPath", () => {
  it("CMR PDF ucundan, diğerleri yalnız izinli dosya ucundan açılır", () => {
    const cmr: DriverTripDocument = {
      kind: "CMR",
      fileId: null,
      fileName: "CMR-1.pdf",
      contentType: "application/pdf",
      createdAt: null,
    };
    expect(documentPath("t1", cmr)).toBe("/driver/trips/t1/documents/cmr");
    expect(documentPath("t1", { ...cmr, kind: "SIGNATURE", fileId: "f9" })).toBe(
      "/driver/trips/t1/documents/files/f9",
    );
  });
});
