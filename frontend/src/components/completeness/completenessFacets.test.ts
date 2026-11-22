import { describe, expect, it } from "vitest";
import i18n from "../../i18n";
import { computeClientFacets } from "../filters/clientFacets";
import type { FacetFilterConfig } from "../filters/FacetFilterBar";
import {
  COMPLETENESS_STATUS,
  completenessStatusDef,
  completenessStatusField,
  missingCodeLabel,
  missingTypeDef,
  missingTypeField,
} from "./completenessFacets";
import type { MissingItem } from "./MissingStatusIcon";

const t = i18n.t.bind(i18n);

interface Row {
  id: number;
  missing?: MissingItem[] | null;
}

const ROWS: Row[] = [
  { id: 1, missing: [{ code: "POD_MISSING", severity: "CRITICAL" }] },
  {
    id: 2,
    missing: [
      { code: "POD_MISSING", severity: "WARNING" },
      { code: "ZZ_UNKNOWN", severity: "WARNING" },
    ],
  },
  { id: 3, missing: [] },
  { id: 4, missing: null },
];

describe("completenessFacets (P5-F2a)", () => {
  it("Durum ve Eksik türü tanımları FacetFilterBar alanı; etiketler Türkçe, anahtarlar değiştirilebilir", () => {
    expect(completenessStatusDef(t)).toEqual({
      field: "completeness",
      urlKey: "eksik",
      apiParam: "completeness",
      label: "Durum",
    });
    expect(completenessStatusDef(t, { urlKey: "durum" }).urlKey).toBe("durum");
    expect(missingTypeDef(t)).toEqual({
      field: "missingCode",
      urlKey: "eksikTuru",
      apiParam: "missingCode",
      label: "Eksik türü",
      searchable: true,
    });
    expect(missingTypeDef(t, { apiParam: "code" }).apiParam).toBe("code");
  });

  it("istemci modunda Eksik var / Tam ve eksik türü sayımı ile süzgeç", () => {
    const config: FacetFilterConfig = {
      chips: completenessStatusDef(t),
      cards: [missingTypeDef(t)],
    };
    const accessors = {
      fields: {
        completeness: completenessStatusField<Row>((row) => row.missing, t),
        missingCode: missingTypeField<Row>((row) => row.missing, t),
      },
    };
    const all = computeClientFacets(ROWS, config, accessors, new URLSearchParams());
    expect(all.facets[0].values).toEqual([
      { value: COMPLETENESS_STATUS.MISSING, label: "Eksik var", count: 2 },
      { value: COMPLETENESS_STATUS.COMPLETE, label: "Tam", count: 2 },
    ]);
    expect(all.facets[1].values).toEqual([
      { value: "POD_MISSING", label: "Teslim belgesi yok", count: 2 },
      { value: "ZZ_UNKNOWN", label: "ZZ_UNKNOWN", count: 1 },
    ]);

    const complete = computeClientFacets(
      ROWS,
      config,
      accessors,
      new URLSearchParams("eksik=COMPLETE"),
    );
    expect(complete.rows.map((r) => r.id)).toEqual([3, 4]);

    const byType = computeClientFacets(
      ROWS,
      config,
      accessors,
      new URLSearchParams("eksikTuru=ZZ_UNKNOWN"),
    );
    expect(byType.rows.map((r) => r.id)).toEqual([2]);
  });

  it("kod etiketi: bilinen kod Türkçe, bilinmeyen kod kendisi", () => {
    expect(missingCodeLabel(t, "POD_MISSING")).toBe("Teslim belgesi yok");
    expect(missingCodeLabel(t, "NOPE")).toBe("NOPE");
  });
});
