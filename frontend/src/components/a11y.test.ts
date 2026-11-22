// @vitest-environment node
import { describe, expect, it } from "vitest";
import { visuallyHidden } from "./a11y";

describe("visuallyHidden (P4b-F0)", () => {
  it("1 piksellik kesin ölçü taşır; sx'te %100'e çevrilen sayı (width: 1) kullanmaz", () => {
    expect(visuallyHidden.width).toBe("1px");
    expect(visuallyHidden.height).toBe("1px");
    expect(visuallyHidden.position).toBe("absolute");
    expect(visuallyHidden.overflow).toBe("hidden");
    expect(visuallyHidden.whiteSpace).toBe("nowrap");
  });
});
