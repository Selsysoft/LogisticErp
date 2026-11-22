import CalendarMonthIcon from "@mui/icons-material/CalendarMonth";
import { IconButton, InputAdornment, TextField } from "@mui/material";
import type { SxProps, Theme } from "@mui/material";
import { ReactNode, useId, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { visuallyHidden } from "./a11y";

const DISPLAY = /^(\d{1,2})[./-](\d{1,2})[./-](\d{4})$/;
const DIGITS = /^(\d{2})(\d{2})(\d{4})$/;
const ISO = /^(\d{4})-(\d{2})-(\d{2})$/;

function isoOf(year: number, month: number, day: number): string | null {
  if (month < 1 || month > 12 || day < 1 || year < 1000) return null;
  const date = new Date(Date.UTC(year, month - 1, day));
  if (date.getUTCMonth() !== month - 1 || date.getUTCDate() !== day) return null;
  return `${String(year).padStart(4, "0")}-${String(month).padStart(2, "0")}-${String(day).padStart(2, "0")}`;
}

/**
 * Kullanıcı metnini ISO tarihe (`YYYY-AA-GG`) çevirir; geçersizse `null`. Kabul edilen biçimler:
 * `GG.AA.YYYY` (ayraç `.`, `/` ya da `-`; tek haneli gün/ay olur), 8 rakam `GGAAYYYY` ve yapıştırılan
 * ISO `YYYY-AA-GG`. Takvimde olmayan gün (31.11, 29.02.2027) reddedilir.
 */
export function parseDisplayDate(text: string): string | null {
  const value = text.trim();
  const iso = ISO.exec(value);
  if (iso) return isoOf(Number(iso[1]), Number(iso[2]), Number(iso[3]));
  const match = DISPLAY.exec(value) ?? DIGITS.exec(value);
  if (!match) return null;
  return isoOf(Number(match[3]), Number(match[2]), Number(match[1]));
}

/** ISO tarihi `GG.AA.YYYY` gösterir; boş ya da bozuk değer boş metin olur. */
export function formatDisplayDate(iso: string): string {
  const match = ISO.exec(iso ?? "");
  return match ? `${match[3]}.${match[2]}.${match[1]}` : "";
}

export interface DateFieldProps {
  label: string;
  /** ISO tarih (`YYYY-AA-GG`) ya da boş. */
  value: string;
  /** Geçerli tarihte ISO, silinince ya da geçersiz bırakılınca "" ile çağrılır. */
  onChange: (iso: string) => void;
  id?: string;
  name?: string;
  required?: boolean;
  disabled?: boolean;
  /** Dışarıdan gelen hata (form doğrulaması); kendi biçim hatası ayrıca gösterilir. */
  error?: boolean;
  helperText?: ReactNode;
  size?: "small" | "medium";
  fullWidth?: boolean;
  /** ISO alt/üst sınır (dahil). */
  min?: string;
  max?: string;
  onBlur?: () => void;
  sx?: SxProps<Theme>;
}

/**
 * Bağımlılıksız tarih alanı (P4b-F0): görünen biçim tarayıcı dilinden bağımsız `GG.AA.YYYY`, değer
 * ISO. Takvim düğmesi gizli yerel `<input type="date">` seçicisini `showPicker()` ile açar (destek
 * yoksa metin alanına odaklanır). Yazarken yalnız geçerli tarih bildirilir; alandan çıkıldığında
 * geçersiz metin "" bildirir ve alan hatalı görünür (dokunulmamış alan kırmızı başlamaz).
 */
export function DateField({
  label,
  value,
  onChange,
  id,
  name,
  required,
  disabled,
  error,
  helperText,
  size,
  fullWidth,
  min,
  max,
  onBlur,
  sx,
}: DateFieldProps) {
  const { t } = useTranslation();
  const generatedId = useId();
  const inputId = id ?? `tarih-${generatedId.replace(/:/g, "")}`;
  const labelId = `${inputId}-label`;
  const textRef = useRef<HTMLInputElement>(null);
  const nativeRef = useRef<HTMLInputElement>(null);
  const [text, setText] = useState(() => formatDisplayDate(value));
  const [invalid, setInvalid] = useState<"format" | "min" | "max" | null>(null);
  const [showInvalid, setShowInvalid] = useState(false);
  // Son bildirilen değer: dışarıdan gelen değer bundan farklıysa metin yeniden biçimlenir.
  const [emitted, setEmitted] = useState(value);
  if (value !== emitted) {
    setEmitted(value);
    setText(formatDisplayDate(value));
    setInvalid(null);
    setShowInvalid(false);
  }

  const check = (raw: string): { iso: string; problem: "format" | "min" | "max" | null } => {
    if (raw.trim() === "") return { iso: "", problem: null };
    const iso = parseDisplayDate(raw);
    if (!iso) return { iso: "", problem: "format" };
    if (min && iso < min) return { iso: "", problem: "min" };
    if (max && iso > max) return { iso: "", problem: "max" };
    return { iso, problem: null };
  };

  const emit = (iso: string) => {
    setEmitted(iso);
    if (iso !== value) onChange(iso);
  };

  const handleText = (raw: string) => {
    setText(raw);
    const { iso, problem } = check(raw);
    setInvalid(problem);
    if (problem === null) {
      setShowInvalid(false);
      emit(iso);
    }
  };

  const handleBlur = () => {
    const { iso, problem } = check(text);
    if (problem !== null) {
      setShowInvalid(true);
      emit("");
    } else if (iso) {
      setText(formatDisplayDate(iso));
    }
    onBlur?.();
  };

  const openPicker = () => {
    const native = nativeRef.current as (HTMLInputElement & { showPicker?: () => void }) | null;
    if (native && typeof native.showPicker === "function") {
      try {
        native.showPicker();
        return;
      } catch {
        // Kullanıcı etkileşimi dışında ya da desteklenmeyen tarayıcıda açılamaz: metin alanına dön.
      }
    }
    textRef.current?.focus();
  };

  const ownError = showInvalid && invalid !== null;
  const ownMessage = !ownError
    ? null
    : invalid === "min"
      ? t("common.date.beforeMin", { min: formatDisplayDate(min ?? "") })
      : invalid === "max"
        ? t("common.date.afterMax", { max: formatDisplayDate(max ?? "") })
        : t("common.date.invalid");

  return (
    <TextField
      id={inputId}
      name={name}
      label={label}
      value={text}
      required={required}
      disabled={disabled}
      size={size}
      fullWidth={fullWidth}
      sx={sx}
      error={Boolean(error) || ownError}
      helperText={ownMessage ?? helperText}
      onChange={(event) => handleText(event.target.value)}
      onBlur={handleBlur}
      placeholder={t("common.date.placeholder")}
      slotProps={{
        inputLabel: { shrink: true },
        htmlInput: {
          ref: textRef,
          inputMode: "numeric",
          autoComplete: "off",
          spellCheck: false,
          maxLength: 10,
        },
        input: {
          endAdornment: (
            <InputAdornment position="end">
              <IconButton
                edge="end"
                size="small"
                disabled={disabled}
                // Ad alanın etiketini içermez: getByLabelText/getByLabel("<etiket>") metin alanını
                // bulmaya devam eder; hangi alanın takvimi olduğu açıklamadan (describedby) okunur.
                aria-label={t("common.date.openPicker")}
                aria-describedby={labelId}
                onClick={openPicker}
              >
                <CalendarMonthIcon fontSize="small" />
              </IconButton>
              <input
                ref={nativeRef}
                type="date"
                tabIndex={-1}
                aria-hidden="true"
                value={parseDisplayDate(text) ?? value}
                min={min}
                max={max}
                onChange={(event) => {
                  const iso = event.target.value;
                  setText(formatDisplayDate(iso));
                  setInvalid(null);
                  setShowInvalid(false);
                  emit(iso);
                }}
                style={{ ...visuallyHidden, bottom: 0, right: 0 }}
              />
            </InputAdornment>
          ),
        },
      }}
    />
  );
}
