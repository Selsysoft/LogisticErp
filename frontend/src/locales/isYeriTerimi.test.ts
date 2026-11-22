// @vitest-environment node
/**
 * 4.3-T: MUI ekranlarında iş yeri kaydı "İş Yeri" diye anılır; "Şube" yalnız üst gruplama (şube grubu)
 * ve banka şubesi anlamında kalır. ztoFinans metinleri bu denetimin dışındadır.
 */
import { describe, expect, it } from "vitest";
import tr from "./tr";

type Tree = { readonly [key: string]: string | Tree };

function flatten(tree: Tree, prefix = ""): Array<[string, string]> {
  return Object.entries(tree).flatMap(([key, value]) =>
    typeof value === "string"
      ? [[prefix + key, value] as [string, string]]
      : flatten(value, `${prefix}${key}.`),
  );
}

/** İzinli istisnalar: anahtar → neden. */
const ALLOWED: Record<string, string> = {
  "audit.targetType.BRANCH_GROUP": "şube grubu (üst gruplama)",
  "audit.events.BRANCH_GROUP_CREATED": "şube grubu",
  "audit.events.BRANCH_GROUP_UPDATED": "şube grubu",
  "audit.events.BRANCH_GROUP_ACTIVATED": "şube grubu",
  "audit.events.BRANCH_GROUP_DEACTIVATED": "şube grubu",
  "finance.field.bankBranchName": "banka şubesi",
  "finance.definitions.branchGroup": "şube grubu",
  "permissions.BRANCH_VIEW": "izin adı (şube = üst gruplama ya da iş yeri; ayrı karar)",
  "permissions.BRANCH_MANAGE": "izin adı (ayrı karar)",
};

describe("iş yeri terimi", () => {
  it("ztoFinans dışı metinlerde iş yeri kaydı 'Şube' diye anılmaz", () => {
    const hits = flatten(tr.translation as unknown as Tree)
      .filter(([, value]) => /şube/i.test(value))
      .map(([key]) => key)
      .filter((key) => !(key in ALLOWED));
    expect(hits).toEqual([]);
  });
});
