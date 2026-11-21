// @vitest-environment node
import { describe, expect, it } from "vitest";
import { ClientFacetAccessors, computeClientFacets, matchesTerm } from "./clientFacets";
import type { FacetFilterConfig } from "./FacetFilterBar";

interface Row {
  id: string;
  status: string;
  owner: string | null;
  tags: string[];
  date: string;
  text: string;
}

const ROWS: Row[] = [
  { id: "1", status: "OPEN", owner: "o1", tags: ["a"], date: "2026-01-05", text: "Çiçek" },
  { id: "2", status: "OPEN", owner: "o2", tags: ["a", "b"], date: "2026-02-10", text: "İzmir" },
  { id: "3", status: "CLOSED", owner: "o1", tags: [], date: "2026-03-01", text: "Bursa" },
  { id: "4", status: "CLOSED", owner: null, tags: ["b"], date: "2026-03-20", text: "ızgara" },
];

const CONFIG: FacetFilterConfig = {
  chips: { field: "status", urlKey: "durum", apiParam: "status", label: "Durum" },
  cards: [
    { field: "owner", urlKey: "sahip", apiParam: "owner", label: "Sahip" },
    { field: "tag", urlKey: "etiket", apiParam: "tag", label: "Etiket" },
  ],
  dateRange: {
    label: "Tarih",
    fromKey: "bas",
    toKey: "son",
    fromParam: "from",
    toParam: "to",
    fromLabel: "Başlangıç",
    toLabel: "Bitiş",
  },
  extra: [{ urlKey: "ara", apiParam: "search" }],
};

const ACCESSORS: ClientFacetAccessors<Row> = {
  fields: {
    status: { value: (r) => r.status, options: ["OPEN", "CLOSED", "DRAFT"] },
    owner: { value: (r) => r.owner, label: (v) => (v === "o1" ? "Ayşe" : "Mehmet") },
    tag: { value: (r) => r.tags },
  },
  date: (r) => r.date,
  text: { urlKey: "ara", of: (r) => r.text },
};

const run = (query: string) =>
  computeClientFacets(ROWS, CONFIG, ACCESSORS, new URLSearchParams(query));
const counts = (query: string, field: string) =>
  Object.fromEntries(
    run(query)
      .facets.find((f) => f.field === field)!
      .values.map((v) => [v.value, v.count]),
  );

describe("computeClientFacets", () => {
  it("süzgeçsiz: tüm satırlar, adetler ve sabit seçenekler (0 adet dahil, verilen sırada)", () => {
    const result = run("");
    expect(result.rows.map((r) => r.id)).toEqual(["1", "2", "3", "4"]);
    const status = result.facets.find((f) => f.field === "status")!;
    expect(status.values).toEqual([
      { value: "OPEN", label: "OPEN", count: 2 },
      { value: "CLOSED", label: "CLOSED", count: 2 },
      { value: "DRAFT", label: "DRAFT", count: 0 },
    ]);
    expect(status.truncated).toBe(false);
    // Boş değer (null sahip) sayılmaz; etiket okuyucu uygulanır; çok değerli alan her değeri sayar.
    expect(result.facets.find((f) => f.field === "owner")!.values).toEqual([
      { value: "o1", label: "Ayşe", count: 2 },
      { value: "o2", label: "Mehmet", count: 1 },
    ]);
    expect(counts("", "tag")).toEqual({ a: 2, b: 2 });
  });

  it("kaskad: alanın adedi kendi seçimi hariç diğer süzgeçlerle sayılır", () => {
    const result = run("durum=OPEN");
    expect(result.rows.map((r) => r.id)).toEqual(["1", "2"]);
    // Durum kendi seçimini yok sayar: CLOSED seçilebilir kalır.
    expect(counts("durum=OPEN", "status")).toEqual({ OPEN: 2, CLOSED: 2, DRAFT: 0 });
    // Diğer alanlar durum süzgecinden geçen satırlarla sayılır.
    expect(counts("durum=OPEN", "owner")).toEqual({ o1: 1, o2: 1 });
    expect(counts("durum=OPEN&sahip=o1", "status")).toEqual({ OPEN: 1, CLOSED: 1, DRAFT: 0 });
  });

  it("aynı alanda çoklu değer VEYA, alanlar arası VE", () => {
    expect(run("etiket=a&etiket=b").rows.map((r) => r.id)).toEqual(["1", "2", "4"]);
    expect(run("etiket=b&durum=CLOSED").rows.map((r) => r.id)).toEqual(["4"]);
  });

  it("tarih aralığı uçları dahil süzer; tarihsiz satır aralık seçiliyken düşer", () => {
    expect(run("bas=2026-02-10&son=2026-03-01").rows.map((r) => r.id)).toEqual(["2", "3"]);
    expect(run("son=2026-01-31").rows.map((r) => r.id)).toEqual(["1"]);
    const undated = computeClientFacets(
      [{ ...ROWS[0], date: "" }],
      CONFIG,
      ACCESSORS,
      new URLSearchParams("bas=2026-01-01"),
    );
    expect(undated.rows).toEqual([]);
  });

  it("serbest metin Türkçe büyük/küçük harf duyarsız; boş değerler süzgeç sayılmaz", () => {
    expect(run("ara=izmir").rows.map((r) => r.id)).toEqual(["2"]);
    expect(run("ara=IZGARA").rows.map((r) => r.id)).toEqual(["4"]);
    expect(run("ara=&durum=").rows).toHaveLength(4);
  });

  it("okuyucusu olmayan alan süzmez ve faset üretmez", () => {
    const result = computeClientFacets(
      ROWS,
      CONFIG,
      { fields: { status: ACCESSORS.fields.status } },
      new URLSearchParams("sahip=o1&ara=x&bas=2027-01-01"),
    );
    expect(result.rows).toHaveLength(4);
    expect(result.facets.map((f) => f.field)).toEqual(["status"]);
  });

  it("seçeneksiz değerler adede, eşitlikte etikete göre sıralanır; elenmiş 0 adet gizlenir", () => {
    expect(
      run("")
        .facets.find((f) => f.field === "tag")!
        .values.map((v) => v.value),
    ).toEqual(["a", "b"]);
    expect(counts("durum=CLOSED", "owner")).toEqual({ o1: 1 });
  });
});

describe("matchesTerm", () => {
  it("Türkçe harflerle içerme arar; boş terim her şeyi eşler", () => {
    expect(matchesTerm("İSTANBUL Lojistik", "istanbul")).toBe(true);
    expect(matchesTerm("Işık Nakliyat", "ışık")).toBe(true);
    expect(matchesTerm("Ankara", "izmir")).toBe(false);
    expect(matchesTerm("Ankara", "  ")).toBe(true);
  });
});
