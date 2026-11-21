// @vitest-environment node
import { describe, expect, it } from "vitest";
import { accountApiParams } from "../../pages/finance/AccountsPage";
import { listQuery, mergeParams } from "./hybridList";

describe("karma liste yardımcıları", () => {
  it("listQuery sayfa, boyut ve sıralamayı öne koyar; virgülü kodlamaz", () => {
    expect(listQuery(new URLSearchParams(), 0, 200, "expenseDate,desc")).toBe(
      "page=0&size=200&sort=expenseDate,desc",
    );
    expect(listQuery(new URLSearchParams("kind=FUEL&kind=TIRE"), 2, 50)).toBe(
      "page=2&size=50&kind=FUEL&kind=TIRE",
    );
  });

  it("mergeParams aynı anahtarın tüm değerlerini değiştirir, diğerlerini korur", () => {
    const merged = mergeParams(
      new URLSearchParams("search=&types=A"),
      new URLSearchParams("types=B&types=C"),
    );
    expect(merged.toString()).toBe("search=&types=B&types=C");
  });

  it("accountApiParams durum kartını active parametresine çevirir", () => {
    expect(accountApiParams(new URLSearchParams("active=passive")).get("active")).toBe("false");
    expect(accountApiParams(new URLSearchParams("active=active&types=X")).toString()).toBe(
      "types=X&active=true",
    );
    expect(
      accountApiParams(new URLSearchParams("active=active&active=passive")).has("active"),
    ).toBe(false);
  });
});
