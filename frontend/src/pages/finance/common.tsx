import { zodResolver } from "@hookform/resolvers/zod";
import {
  Backdrop,
  Box,
  Button,
  Checkbox,
  CircularProgress,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControlLabel,
  MenuItem,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableFooter,
  TableHead,
  TablePagination,
  TableRow,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQuery } from "@tanstack/react-query";
import {
  KeyboardEvent,
  MouseEvent,
  MutableRefObject,
  ReactNode,
  useCallback,
  useEffect,
  useId,
  useMemo,
  useRef,
  useState,
} from "react";
import { Control, Controller, useForm, useWatch } from "react-hook-form";
import { useTranslation } from "react-i18next";
import { z } from "zod";
import { ApiError, apiGet } from "../../api/client";
import { SearchSelectField } from "../../components/SearchSelectField";
import { TOKENS } from "../../theme";
import { hasPermission, useAuthStore } from "../../auth/authStore";
import {
  activeCompanies,
  formDefaultCompanyId,
  implicitCompanyId,
  isMultiCompany,
  useActiveCompanyId,
} from "../../auth/companyStore";
import { DateField } from "../../components/DateField";
import { EmptyState } from "../../components/EmptyState";
import { ErrorState } from "../../components/ErrorState";
import { branchOptions } from "./branchOptions";
import { withCompany } from "./companyQuery";
import { Account, Branch, Fund, Money, Page } from "./types";

const AMOUNT_PATTERN = /^\d+([.,]\d{1,4})?$/;
/** İşaretli tutar (12.2 açılış bakiyesi: eksi açılış izinli). */
const SIGNED_AMOUNT_PATTERN = /^-?\d+([.,]\d{1,4})?$/;

export function today() {
  const now = new Date();
  const local = new Date(now.getTime() - now.getTimezoneOffset() * 60000);
  return local.toISOString().slice(0, 10);
}

export function shiftDays(iso: string, days: number) {
  const date = new Date(`${iso}T00:00:00Z`);
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
}

/** Virgüllü girişi API'nin beklediği noktalı biçime çevirir. */
export function normalizeAmount(value: string) {
  return value.trim().replace(",", ".");
}

const amountFormat = new Intl.NumberFormat("tr-TR", {
  minimumFractionDigits: 2,
  maximumFractionDigits: 4,
});

export function formatAmount(value: string | number) {
  return amountFormat.format(Number(value));
}

/**
 * Tutar yoksa "—". Sunucu FINANCIAL_VIEW izni olmayan kullanıcıda tutar alanlarını boş gönderir
 * (P5-B1 FinancialMask); boş tutar ekranı çökertmemeli (Kapı-1 duman e2e, 2026-11-24).
 */
export function formatMoney(money: Money | null | undefined) {
  if (!money) return "—";
  return `${formatAmount(money.amount)} ${money.currency}`;
}

export function formatDate(iso: string) {
  const datePart = iso.includes("T") ? iso.split("T")[0] : iso;
  const [year, month, day] = datePart.split("-");
  return `${day}.${month}.${year}`;
}

export function useCan(permission: string) {
  const me = useAuthStore((state) => state.me);
  return hasPermission(me, permission);
}

export function useBranches() {
  return useQuery({
    queryKey: ["branches"],
    queryFn: () => apiGet<Page<Branch>>("/organization/branches?size=200&sort=name"),
    select: (page) => page.content,
  });
}

/** Kiracıda ≥2 aktif şirket var mı (şirket sütunları ve "Şirket › İş yeri" etiketleri). */
export function useMultiCompany() {
  return useAuthStore((state) => isMultiCompany(state.me?.companies));
}

/** Şirket kimliği → kısa ad (görünür şirketler; bilinmiyorsa "—"). */
export function useCompanyName() {
  const companies = useAuthStore((state) => state.me?.companies);
  return useCallback(
    (id: string | null | undefined) =>
      (id ? companies?.find((company) => company.id === id)?.shortName : undefined) ?? "—",
    [companies],
  );
}

/**
 * Form iş yeri seçenekleri (12.1a §6.13): yalnız aktifler ve aktif şirketinkiler; `optionsFor(keepId)`
 * düzenlenen kaydın iş yerini korur. Ad çözümü için `branches.data` tüm iş yerlerini içerir.
 */
export function useBranchOptions() {
  const branches = useBranches();
  const companyId = useActiveCompanyId();
  const multiCompany = useMultiCompany();
  const optionsFor = useCallback(
    (keepId?: string | null) =>
      branchOptions(branches.data ?? [], { keepId, companyId, multiCompany }),
    [branches.data, companyId, multiCompany],
  );
  return { branches, optionsFor, companyId, multiCompany };
}

/**
 * Belgenin şirketi (teklif, sözleşme, iş yeri): yalnız ≥2 aktif şirkette "Şirket" seçimi; varsayılan
 * aktif şirket, konsolidede varsayılan şirket (12.1a §6.13). Tek şirkette alan yoktur ve gövdeye
 * `companyId` konmaz (`companyIdOf`).
 */
export function useCompanyField(label: string): FieldDef[] {
  const companies = useAuthStore((state) => state.me?.companies);
  const activeCompanyId = useActiveCompanyId();
  if (!isMultiCompany(companies)) {
    return [];
  }
  return [
    {
      name: "companyId",
      label,
      type: "select",
      required: true,
      defaultValue: formDefaultCompanyId(activeCompanyId, companies) ?? "",
      options: activeCompanies(companies).map((company) => ({
        value: company.id,
        label: company.shortName,
      })),
    },
  ];
}

/**
 * `useCompanyField` değerini gövdeye taşır: seçildiyse `{ companyId }`; alan yoksa görünen tek şirket
 * varsayılan değilse onun id'si (`implicitCompanyId`, LIMITED kullanıcı), gerçek tek şirkette `{}`.
 */
export function companyIdOf(values: Record<string, string>): { companyId?: string } {
  const companyId = values.companyId || implicitCompanyId(useAuthStore.getState().me?.companies);
  return companyId ? { companyId } : {};
}

/**
 * MUI cari seçicilerinin listesi. 12.1 (OK-7): personel carileri FINANCE_EMPLOYEE_VIEW olmayan
 * kullanıcıya sunucuda süzülür; seçicide görünmez, eski kayıtlarda adı çözülemeyen satır "—" gösterir
 * (bilinçli; ayrı süzülmeyen seçenek ucu açılmaz).
 */
export function useAccounts() {
  return useQuery({
    queryKey: ["finance", "accounts", "options"],
    queryFn: () => apiGet<Page<Account>>("/finance/accounts?size=200&sort=name"),
    select: (page) => page.content,
  });
}

/**
 * Fon listesi. `companyId` verilirse (aktif şirket) yalnız o şirketin fonları; konsolidede tümü.
 * Seçenek listeleri parametresiz çağırır ve şirkete göre istemcide süzer (`fund.companyId`).
 */
export function useFunds(companyId: string | null = null) {
  return useQuery({
    queryKey: ["finance", "funds", companyId],
    queryFn: () => apiGet<Fund[]>(withCompany("/finance/funds", companyId)),
  });
}

export function useCurrencies() {
  return useQuery({
    queryKey: ["finance", "currencies"],
    queryFn: () => apiGet<{ code: string; name: string }[]>("/finance/currencies"),
  });
}

export interface Option {
  value: string;
  label: string;
  /** Aramalı seçimde etiketin altında gösterilen ek bilgi (ör. eksik belgeler). */
  hint?: string;
  /** Aramalı seçimde grup başlığı (ör. "Uygun", "Uyarı"); aynı gruptakiler art arda gelmeli. */
  group?: string;
  /** Ek bilginin rengi. */
  tone?: "warning" | "error";
  /** Uygun değil: aramalı seçimde varsayılan gizlenir (bkz. `SearchSelectField`). */
  unavailable?: boolean;
}

export interface FieldDef {
  name: string;
  label: string;
  type?:
    "text" | "amount" | "signedAmount" | "date" | "datetime" | "select" | "checkbox" | "integer";
  options?: Option[];
  /** Seçenekler formdaki diğer değerlere bağlıysa (örn. iş yerinin şirketine göre fonlar). */
  optionsFrom?: (values: Record<string, string | boolean>) => Option[];
  required?: boolean;
  helperText?: string;
  defaultValue?: string | boolean;
  /** Alan yalnız bu koşulda görünür (formdaki diğer değerlere bağlı; gizliyken değeri korunur). */
  visibleWhen?: (values: Record<string, string | boolean>) => boolean;
  /** `select` alanı yazarak aranır (ör. plaka); boşluk ve büyük/küçük harf farkı gözetilmez. */
  searchable?: boolean;
  /**
   * Izgaradaki genişlik (2026-12-05): `half` iki sütunlu ızgarada yarım, `full` tam satır.
   * Verilmezse onay kutusu ve uzun metin alanları (açıklama, not, adres, gerekçe) tam, diğerleri yarım.
   */
  span?: "half" | "full";
}

/** Uzun metin taşıyan alan adları: ızgarada tam satır. */
const FULL_WIDTH =
  /^(description|note|notes|address|reason|comment|explanation|text|body|message)$/i;

/** Alanın ızgarada tam satır kaplayıp kaplamadığı (bkz. `FieldDef.span`). */
export function spansFull(field: FieldDef): boolean {
  if (field.span) return field.span === "full";
  return field.type === "checkbox" || FULL_WIDTH.test(field.name);
}

/**
 * Form alanı ızgarası (2026-12-05): ilişkili alanlar yan yana (sm ve üstü 2 sütun), dar ekranda tek
 * sütun. Tam satır öğeler `gridColumn: "1 / -1"` ile yayılır.
 */
export const FIELD_GRID = {
  display: "grid",
  gridTemplateColumns: { xs: "minmax(0, 1fr)", sm: "repeat(2, minmax(0, 1fr))" },
  columnGap: 1.5,
  rowGap: 1.5,
  alignItems: "start",
} as const;
/** Hücredeki form denetimi hücreyi doldurur (ızgara hücresi esnek sütun değildir). */
const FILL = { "& .MuiFormControl-root, & .MuiAutocomplete-root": { width: "100%" } } as const;
export const FULL_ROW = { gridColumn: "1 / -1", minWidth: 0, ...FILL } as const;
export const HALF_CELL = { minWidth: 0, ...FILL } as const;

/** Araç, dorse ve sürücü seçimleri her formda aranır (2026-12-02; ~80 çekici/dorse/şoför). */
const AUTO_SEARCH = /^(vehicle|trailer|driver|tractor)Id$/;

type FormValues = Record<string, string | boolean>;

function schemaFor(
  fields: FieldDef[],
  requiredMessage: string,
  amountMessage: string,
): z.ZodType<FormValues, FormValues> {
  const shape: Record<string, z.ZodType<string | boolean, string | boolean>> = {};
  for (const field of fields) {
    if (field.type === "checkbox") {
      shape[field.name] = z.boolean();
      continue;
    }
    let value: z.ZodType<string, string> = z.string();
    if (field.type === "amount" || field.type === "signedAmount") {
      const pattern = z
        .string()
        .regex(field.type === "amount" ? AMOUNT_PATTERN : SIGNED_AMOUNT_PATTERN, amountMessage);
      value = field.required ? pattern : pattern.or(z.literal(""));
    } else if (field.required) {
      value = z.string().min(1, requiredMessage);
    }
    shape[field.name] = value;
  }
  return z.object(shape);
}

/**
 * `FormDialog.onSubmit` bunu fırlatırsa pencere açık kalır ve hata gösterilmez (örn. kullanıcı onay
 * penceresinde "Vazgeç" dedi; 12.2 §5.13).
 */
export class SubmitCancelled extends Error {
  constructor() {
    super("SUBMIT_CANCELLED");
    this.name = "SubmitCancelled";
  }
}

/** Boş canlı bölge: görünmez ve akış dışı, erişilebilirlik ağacında kalır (Stack boşluğu oluşmaz). */
const HIDDEN_REGION = {
  position: "absolute",
  width: 1,
  height: 1,
  margin: -1,
  padding: 0,
  border: 0,
  overflow: "hidden",
  clipPath: "inset(50%)",
  whiteSpace: "nowrap",
} as const;

/**
 * Form değerlerine bağlı not alanı: yalnız bu bileşen değer değişiminde yeniden çizilir. Sarmalayıcı
 * tek kibar canlı bölgedir (`role="status"`) ve içerik yokken de DOM'da kalır; böylece ilk uyarı
 * eklendiğinde ekran okuyucu duyurur (canlı bölge içerik değişmeden önce var olmalı — F-12.2-R7).
 */
function FormNotice({
  control,
  defaults,
  notice,
}: {
  control: Control<FormValues>;
  defaults: FormValues;
  notice: (values: FormValues) => ReactNode;
}) {
  const watched = useWatch({ control });
  const content = notice({ ...defaults, ...(watched as FormValues) });
  return (
    <div data-testid="form-notice" role="status" style={content ? undefined : HIDDEN_REGION}>
      {content || null}
    </div>
  );
}

/** Tanımdan oluşan form penceresi: finans ekranlarının ortak giriş kalıbı. */
export function FormDialog({
  title,
  fields,
  submitLabel,
  onClose,
  onSubmit,
  onSaved,
  notice,
  onValuesChange,
  applyRef,
  maxWidth = "sm",
  aside,
  below,
  submitDisabled = false,
}: {
  title: string;
  fields: FieldDef[];
  /** Pencere genişliği (yan panelli formlar için `md`). */
  maxWidth?: "sm" | "md" | "lg";
  /** Alanların sağında (dar ekranda altında) gösterilen panel (ör. önerilen araçlar). */
  aside?: ReactNode;
  /** Alanların altında gösterilen ek bölüm (ör. pay düzenleyicisi; 2026-12-03). */
  below?: ReactNode;
  /** Ek bölüm geçersizken gönder düğmesi pasif. */
  submitDisabled?: boolean;
  submitLabel?: string;
  onClose: () => void;
  onSubmit: (values: Record<string, string>, flags: Record<string, boolean>) => Promise<unknown>;
  onSaved: () => void;
  /** Formun altında, gönder düğmesinin üstünde gösterilen değerlere bağlı not (12.2 §5.13). */
  notice?: (values: FormValues) => ReactNode;
  /**
   * Alan değişince çağrılır (açılışta bir kez de ilk değerlerle). Yalnız react-hook-form aboneliğiyle
   * çalışır; çizim gövdesinden çağrılmaz, üstün `setState`'i döngü kurmaz (12.2 §5.13 F8).
   */
  onValuesChange?: (values: FormValues) => void;
  /** Üst bileşenin bir alana değer yazması için (örn. önerilen kuru uygulama); açılışta dolar. */
  applyRef?: MutableRefObject<((name: string, value: string) => void) | null>;
}) {
  const { t } = useTranslation();
  const schema = useMemo(
    () => schemaFor(fields, t("common.required"), t("finance.field.amount")),
    [fields, t],
  );
  const defaults = useMemo(() => {
    const values: FormValues = {};
    fields.forEach((field) => {
      values[field.name] = field.defaultValue ?? (field.type === "checkbox" ? false : "");
    });
    return values;
  }, [fields]);
  const {
    control,
    handleSubmit,
    watch,
    getValues,
    setValue,
    formState: { errors },
  } = useForm<FormValues>({ resolver: zodResolver(schema), defaultValues: defaults });
  // Geri çağrı ref'te: üst bileşenin her çizimde yeni fonksiyon vermesi aboneliği yenilemez.
  const onValuesChangeRef = useRef(onValuesChange);
  onValuesChangeRef.current = onValuesChange;
  const listensValues = Boolean(onValuesChange);
  useEffect(() => {
    if (!listensValues) {
      return;
    }
    const subscription = watch((values) => onValuesChangeRef.current?.(values as FormValues));
    onValuesChangeRef.current?.(getValues());
    return () => subscription.unsubscribe();
  }, [watch, getValues, listensValues]);
  useEffect(() => {
    if (!applyRef) {
      return;
    }
    applyRef.current = (name, value) => setValue(name, value, { shouldDirty: true });
    return () => {
      applyRef.current = null;
    };
  }, [applyRef, setValue]);
  // Yalnız bağımlı seçenekli formlar değerleri izler; diğerlerinde yeniden çizim değişmez.
  const dependent = fields.some((field) => field.optionsFrom || field.visibleWhen);
  const current = dependent ? watch() : defaults;
  // Bağlı alan değişince (örn. iş yeri → fon, şirket → şube grubu, kaynak fon → hedef fon) seçeneklerden
  // düşen eski seçim temizlenir; aksi hâlde görünmeyen değer gönderilir ve sunucu 422 COMPANY_MISMATCH
  // döner. Bağımlılık dizisi bilerek yok: watch() her çizimde yeni nesne döndürür; setValue yalnız
  // uyuşmazlıkta çalışır, temizlenen "" bir sonraki turda uyuşmazlık sayılmaz ve döngü durur.
  useEffect(() => {
    if (!dependent) {
      return;
    }
    for (const field of fields) {
      if (!field.optionsFrom) {
        continue;
      }
      const value = current[field.name];
      if (
        typeof value === "string" &&
        value !== "" &&
        !field.optionsFrom(current).some((option) => option.value === value)
      ) {
        setValue(field.name, "", { shouldDirty: true });
      }
    }
  });

  const save = useMutation({
    mutationFn: (values: FormValues) => {
      const strings: Record<string, string> = {};
      const flags: Record<string, boolean> = {};
      for (const field of fields) {
        const value = values[field.name];
        if (typeof value === "boolean") {
          flags[field.name] = value;
        } else {
          strings[field.name] =
            field.type === "amount" || field.type === "signedAmount"
              ? normalizeAmount(value)
              : value.trim();
        }
      }
      return onSubmit(strings, flags);
    },
    onSuccess: onSaved,
  });
  const failed = save.isError && !(save.error instanceof SubmitCancelled);

  return (
    <Dialog open fullWidth maxWidth={maxWidth} onClose={save.isPending ? undefined : onClose}>
      <form noValidate onSubmit={handleSubmit((values) => save.mutate(values))}>
        <DialogTitle>{title}</DialogTitle>
        <DialogContent>
          <Stack direction={{ xs: "column", md: "row" }} spacing={2} sx={{ pt: 0.5 }}>
            <Box sx={{ ...FIELD_GRID, flex: 1, minWidth: 0 }}>
              {failed && (
                <Box sx={FULL_ROW}>
                  <ErrorState error={save.error} />
                </Box>
              )}
              {fields
                .filter((field) => !field.visibleWhen || field.visibleWhen(current))
                .map((field) => (
                  <Box key={field.name} sx={spansFull(field) ? FULL_ROW : HALF_CELL}>
                    <Controller
                      name={field.name}
                      control={control}
                      render={({ field: input }) =>
                        field.type === "date" ? (
                          // P4b-F0: tarih biçimi tarayıcı dilinden bağımsız GG.AA.YYYY; değer ISO kalır.
                          <DateField
                            label={field.label}
                            required={field.required}
                            value={typeof input.value === "string" ? input.value : ""}
                            onChange={input.onChange}
                            onBlur={input.onBlur}
                            error={!!errors[field.name]}
                            helperText={
                              errors[field.name]
                                ? String(errors[field.name]?.message)
                                : field.helperText
                            }
                          />
                        ) : field.type === "select" &&
                          (field.searchable ?? AUTO_SEARCH.test(field.name)) ? (
                          <SearchSelectField
                            label={field.label}
                            required={field.required}
                            options={
                              (field.optionsFrom ? field.optionsFrom(current) : field.options) ?? []
                            }
                            value={typeof input.value === "string" ? input.value : ""}
                            onChange={input.onChange}
                            error={!!errors[field.name]}
                            helperText={
                              errors[field.name]
                                ? String(errors[field.name]?.message)
                                : field.helperText
                            }
                          />
                        ) : field.type === "checkbox" ? (
                          <FormControlLabel
                            label={field.label}
                            control={
                              <Checkbox
                                checked={input.value === true}
                                onChange={(event) => input.onChange(event.target.checked)}
                              />
                            }
                          />
                        ) : (
                          <TextField
                            label={field.label}
                            select={field.type === "select"}
                            type={field.type === "datetime" ? "datetime-local" : "text"}
                            required={field.required}
                            value={input.value}
                            onChange={input.onChange}
                            error={!!errors[field.name]}
                            helperText={
                              errors[field.name]
                                ? String(errors[field.name]?.message)
                                : field.helperText
                            }
                            slotProps={{
                              inputLabel: field.type === "datetime" ? { shrink: true } : undefined,
                              htmlInput:
                                field.type === "amount" || field.type === "signedAmount"
                                  ? { inputMode: "decimal" }
                                  : undefined,
                            }}
                          >
                            {field.type === "select" &&
                              [
                                ...(field.required ? [] : [{ value: "", label: "—" }]),
                                ...((field.optionsFrom
                                  ? field.optionsFrom(current)
                                  : field.options) ?? []),
                              ].map((option) => (
                                <MenuItem key={option.value} value={option.value}>
                                  {option.label}
                                </MenuItem>
                              ))}
                          </TextField>
                        )
                      }
                    />
                  </Box>
                ))}
              {notice && (
                <Box sx={FULL_ROW}>
                  <FormNotice control={control} defaults={defaults} notice={notice} />
                </Box>
              )}
              {below && <Box sx={FULL_ROW}>{below}</Box>}
            </Box>
            {aside}
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button disabled={save.isPending} onClick={onClose}>
            {t("common.cancel")}
          </Button>
          <Button type="submit" variant="contained" disabled={save.isPending || submitDisabled}>
            {submitLabel ?? t("common.save")}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}

/**
 * Onay penceresi (12.2 §5.13; yalnız ödeme uyarısı kullanır). MUI `Dialog` başlığa `aria-labelledby`
 * ile bağlanır; ilk odak güvenli düğmede ("Vazgeç"), kapanınca odak açan öğeye MUI tarafından döner.
 */
export function ConfirmDialog({
  open,
  title,
  children,
  confirmLabel,
  cancelLabel,
  onConfirm,
  onCancel,
}: {
  open: boolean;
  title: string;
  children: ReactNode;
  confirmLabel: string;
  cancelLabel: string;
  onConfirm: () => void;
  onCancel: () => void;
}) {
  const titleId = useId();
  const bodyId = useId();
  return (
    <Dialog
      open={open}
      onClose={onCancel}
      aria-labelledby={titleId}
      aria-describedby={bodyId}
      maxWidth="xs"
      fullWidth
    >
      <DialogTitle id={titleId}>{title}</DialogTitle>
      <DialogContent id={bodyId}>{children}</DialogContent>
      <DialogActions>
        <Button autoFocus onClick={onCancel}>
          {cancelLabel}
        </Button>
        <Button variant="contained" color="error" onClick={onConfirm}>
          {confirmLabel}
        </Button>
      </DialogActions>
    </Dialog>
  );
}

/**
 * Onay penceresini söz (Promise) olarak açar: `ask(content)` kullanıcı "Tamam" derse true, "Vazgeç"
 * ya da Escape ile false döner. Pencere `dialog` öğesiyle birlikte çizilir.
 */
export function useConfirm(labels: { title: string; confirm: string; cancel: string }) {
  const [content, setContent] = useState<ReactNode | null>(null);
  const resolver = useRef<((ok: boolean) => void) | null>(null);
  const settle = useCallback((ok: boolean) => {
    resolver.current?.(ok);
    resolver.current = null;
    setContent(null);
  }, []);
  const ask = useCallback((next: ReactNode) => {
    resolver.current?.(false);
    setContent(next);
    return new Promise<boolean>((resolve) => {
      resolver.current = resolve;
    });
  }, []);
  // Bileşen kapanırken bekleyen söz "Vazgeç" sayılır (asılı kalmaz).
  useEffect(() => () => resolver.current?.(false), []);
  const dialog = (
    <ConfirmDialog
      open={content !== null}
      title={labels.title}
      confirmLabel={labels.confirm}
      cancelLabel={labels.cancel}
      onConfirm={() => settle(true)}
      onCancel={() => settle(false)}
    >
      {content}
    </ConfirmDialog>
  );
  return { ask, dialog };
}

/**
 * Bilinen finans hata kodları için yerel ileti (`finance.error.<KOD>`); bilinmeyen kodda hata aynen.
 * `ErrorState` iletiyi `message`'tan okuduğu için kopya `ApiError` döner.
 */
export function localizeFinanceError(
  error: unknown,
  translate: (key: string) => string | null,
): unknown {
  if (!(error instanceof ApiError)) {
    return error;
  }
  const message = translate(`finance.error.${error.body.code}`);
  return message ? new ApiError(error.status, { ...error.body, message }) : error;
}

export interface Column<T> {
  /** Kararlı kolon kimliği (DA 05 §5; ileride ızgara ayarı için). Başlıkta `data-column-id` olur. */
  id?: string;
  header: string;
  align?: "left" | "right";
  render: (row: T) => ReactNode;
}

/** Satır içindeki etkileşimli öğeden gelen tıklama/tuş satırı açmaz (düğme, bağlantı, alan). */
const INTERACTIVE = "button, a, input, select, textarea, label, [role='button'], [role='checkbox']";

function fromInteractive(target: EventTarget, row: HTMLElement): boolean {
  const element = target instanceof Element ? target.closest(INTERACTIVE) : null;
  return element !== null && element !== row && row.contains(element);
}

/**
 * Ortak tablo. P4b-F0 ekleri: `empty` boş durumda açıklama + birincil eylem (başlık verilmezse
 * "Kayıt yok."); `onRowClick` satırı tıklanır ve klavyeyle (Enter/Boşluk) açılır kılar — satır
 * içi düğme/bağlantı satırı açmaz; `selectedKey` açık kaydın satırını işaretler (`aria-current`).
 */
export function DataTable<T>({
  rows,
  columns,
  rowKey,
  pagination,
  empty,
  onRowClick,
  selectedKey,
  totals,
}: {
  rows: T[];
  columns: Column<T>[];
  rowKey: (row: T) => string;
  empty?: { title?: string; description?: ReactNode; action?: ReactNode };
  onRowClick?: (row: T) => void;
  selectedKey?: string | null;
  /** Toplam satırı (D27-D): sütun sırasıyla hücreler; sayfalamadan bağımsız toplamı gösterir. */
  totals?: ReactNode[];
  pagination?: {
    count: number;
    page: number;
    size: number;
    onPage: (page: number) => void;
    onSize: (size: number) => void;
  };
}) {
  const { t } = useTranslation();
  if (rows.length === 0) {
    return (
      <EmptyState
        title={empty?.title ?? t("finance.empty")}
        description={empty?.description}
        action={empty?.action}
      />
    );
  }
  return (
    <TableContainer>
      <Table size="small">
        <TableHead>
          <TableRow>
            {columns.map((column, index) => (
              <TableCell key={column.id ?? index} align={column.align} data-column-id={column.id}>
                {column.header}
              </TableCell>
            ))}
          </TableRow>
        </TableHead>
        <TableBody>
          {rows.map((row) => {
            const key = rowKey(row);
            const selected = selectedKey != null && key === selectedKey;
            return (
              <TableRow
                key={key}
                hover
                selected={selected}
                aria-current={selected ? "true" : undefined}
                {...(onRowClick && {
                  tabIndex: 0,
                  sx: { cursor: "pointer" },
                  onClick: (event: MouseEvent<HTMLTableRowElement>) => {
                    if (!fromInteractive(event.target, event.currentTarget)) onRowClick(row);
                  },
                  onKeyDown: (event: KeyboardEvent<HTMLTableRowElement>) => {
                    if (
                      (event.key === "Enter" || event.key === " ") &&
                      event.target === event.currentTarget
                    ) {
                      event.preventDefault();
                      onRowClick(row);
                    }
                  },
                })}
              >
                {columns.map((column, index) => (
                  <TableCell key={column.id ?? index} align={column.align}>
                    {column.render(row)}
                  </TableCell>
                ))}
              </TableRow>
            );
          })}
        </TableBody>
        {totals && (
          <TableFooter>
            <TableRow data-testid="table-totals">
              {columns.map((column, index) => (
                <TableCell key={column.id ?? index} align={column.align} sx={{ fontWeight: 700 }}>
                  {totals[index] ?? ""}
                </TableCell>
              ))}
            </TableRow>
          </TableFooter>
        )}
      </Table>
      {pagination && (
        <TablePagination
          component="div"
          count={pagination.count}
          page={pagination.page}
          rowsPerPage={pagination.size}
          rowsPerPageOptions={[20, 50, 100]}
          onPageChange={(_, next) => pagination.onPage(next)}
          onRowsPerPageChange={(event) => {
            pagination.onSize(Number(event.target.value));
            pagination.onPage(0);
          }}
        />
      )}
    </TableContainer>
  );
}

export function usePaging(initialSize = 20) {
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(initialSize);
  const companyId = useActiveCompanyId();
  const [pagedCompany, setPagedCompany] = useState(companyId);
  if (pagedCompany !== companyId) {
    // Aktif şirket değişince ilk sayfaya dönülür: sorgu anahtarı companyId içerir ve eski sayfa numarası
    // yeni şirkette boş sayfa getirirdi. Çizim sırasında durum düzeltme deseni; eski numarayla istek atmaz.
    setPagedCompany(companyId);
    setPage(0);
  }
  return { page, size, setPage, setSize };
}

/**
 * Liste/sekme başlık çubuğu (2026-12-05): beyaz, derinlikli şerit; solda kalın başlık, sağda aynı
 * yükseklikte (34 px) arama ve düğmeler dikey ortalı.
 */
export function SectionHeader({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <Stack
      direction="row"
      spacing={1}
      useFlexGap
      sx={{
        justifyContent: "space-between",
        alignItems: "center",
        mb: 1.5,
        flexWrap: "wrap",
        px: 1.5,
        py: 1,
        backgroundColor: TOKENS.box.background,
        borderRadius: `${TOKENS.radius}px`,
        borderLeft: `4px solid ${TOKENS.primary.main}`,
        boxShadow: TOKENS.depth.header,
      }}
    >
      <Typography variant="h6" component="h2" sx={{ fontSize: 16, fontWeight: 700 }}>
        {title}
      </Typography>
      <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap", alignItems: "center" }}>
        {children}
      </Stack>
    </Stack>
  );
}

export function QueryState({ isPending, error }: { isPending: boolean; error: unknown }) {
  const { t } = useTranslation();
  if (error) {
    return <ErrorState error={error} />;
  }
  return isPending ? <Typography>{t("common.loading")}</Typography> : null;
}

/** Form seçenekleri yüklenirken veya hata verirken kapanabilir durum. */
export function DialogQueryFallback({
  title,
  isPending,
  error,
  onClose,
}: {
  title: string;
  isPending: boolean;
  error: unknown;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  if (!error) {
    return (
      <Backdrop
        open={isPending}
        onClick={onClose}
        sx={{ zIndex: (theme) => theme.zIndex.modal + 1 }}
      >
        <CircularProgress color="inherit" aria-label={t("common.loading")} />
      </Backdrop>
    );
  }
  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="xs">
      <DialogTitle>{title}</DialogTitle>
      <DialogContent>
        <QueryState isPending={false} error={error} />
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>{t("common.a11y.close")}</Button>
      </DialogActions>
    </Dialog>
  );
}
