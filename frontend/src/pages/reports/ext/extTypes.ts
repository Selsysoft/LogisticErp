/** Araç, yakıt, bakım ve finans (ek) rapor sekmelerinin (P8-F6) ortak rapor tanımı. */
export type ExtKind = "text" | "int" | "money" | "decimal" | "date" | "enum";

export interface ExtColumn {
  /** Kararlı sütun kimliği (05 §5); başlık anahtarı `reportsExt.fleetExt.col.<id>`. */
  id: string;
  /** Satırdaki alan; iç içe alan noktayla yazılır (`money.amount`). */
  field: string;
  kind: ExtKind;
  /** `enum` sütununda etiket önekı: `reportsExt.fleetExt.enum.<enumPrefix>.<değer>`. */
  enumPrefix?: string;
  /** FINANCIAL_VIEW yoksa sütun gösterilmez (sunucu değeri zaten boş gönderir). */
  financial?: boolean;
  /** Toplam satırında toplanır; `currencyField` varsa yalnız tek para biriminde. */
  total?: boolean;
  /** Para birimi karışsa da toplanır (TL karşılığı sütunları). */
  totalAlways?: boolean;
}

export type ExtFilter =
  | { type: "period"; branch?: boolean }
  | { type: "branch" }
  | { type: "date"; param: string }
  | { type: "vehicle"; required?: boolean }
  | { type: "station" }
  | { type: "select"; param: string; options: string[]; defaultValue?: string }
  | { type: "weeks" };

export interface ExtReportDef {
  /** `reportsExt.fleetExt.report.<id>` başlık anahtarı ve seçici değeri. */
  id: string;
  /** API yolu (`/api/v1` öneksiz). */
  path: string;
  /** Satırların yanıttaki yolu; yanıtın kendisi dizi ise boş. */
  rowsPath: string;
  /** REPORT_VIEW'e ek olarak gereken izinler (sunucudakiyle aynı). */
  permissions: string[];
  /** Sunucu bu rapor için REPORT_VIEW da ister mi (finans raporları istemez). */
  reportView?: boolean;
  filters: ExtFilter[];
  columns: ExtColumn[];
  /** Satırdaki para birimi alanı: karışık para biriminde toplamlar boş kalır. */
  currencyField?: string;
  /** Sabit dışa aktarım parametreleri (rapor türü vb.). */
  exportPath: string;
  exportParams?: Record<string, string>;
}

export const col = (
  id: string,
  kind: ExtKind,
  extra: Partial<ExtColumn> & { field?: string } = {},
): ExtColumn => ({ id, field: extra.field ?? id, kind, ...extra });

export const MONEY = { financial: true, total: true } as const;
