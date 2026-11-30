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
  /** Bu izin yoksa sütun gösterilmez (ör. PAYROLL_VIEW; sunucu değeri zaten boş gönderir). */
  permission?: string;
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
  | { type: "weeks" }
  /** P11-F1 (R.2): tarih tabanı; ortak süzgeç çubuğunda, URL'de ve sorguda `basis`. */
  | { type: "dateBasis"; options: string[] };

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
  /** Sunucu dışa aktarımı yoksa boş; yalnız ızgaranın kendi dışa aktarımı kalır. */
  exportPath?: string;
  /** Sunucu dışa aktarımı PDF da üretir (finans analiz raporları). */
  exportPdf?: boolean;
  exportParams?: Record<string, string>;
  /**
   * D27-D: uç `companyId` ve çoklu `branchIds` kabul eder; ortak çubukta şirket kapsamı açılır
   * (tek şirketli kiracıda seçim gizli) ve kapsam `branchIds` olarak gönderilir.
   */
  company?: boolean;
  /** Satır başına açılır ayrıntı: satırdaki `field` dizisi (ör. R.88 `samples`) bu sütunlarla. */
  detail?: { field: string; columns: ExtColumn[] };
}

export const col = (
  id: string,
  kind: ExtKind,
  extra: Partial<ExtColumn> & { field?: string } = {},
): ExtColumn => ({ id, field: extra.field ?? id, kind, ...extra });

export const MONEY = { financial: true, total: true } as const;
