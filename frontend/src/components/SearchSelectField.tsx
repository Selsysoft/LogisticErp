import {
  Autocomplete,
  Box,
  FormControlLabel,
  Switch,
  SxProps,
  TextField,
  Theme,
  Typography,
} from "@mui/material";
import { ReactNode, useState } from "react";
import { useTranslation } from "react-i18next";

/** Aramalı seçimin seçeneği. */
export interface SearchOption {
  value: string;
  label: string;
  /** Etiketin altında gösterilen ek bilgi (ör. eksik belgeler, "seferde"). */
  hint?: string;
  /** Grup başlığı (ör. "Uygun", "Uyarı"); aynı gruptakiler art arda gelmeli. */
  group?: string;
  /** Ek bilginin rengi. */
  tone?: "warning" | "error";
  /**
   * Uygun değil (seferde, izinde, belgesi eksik…): varsayılan gizlenir, "Uygun olmayanları da göster"
   * anahtarıyla görünür. Seçili değer her zaman görünür kalır.
   */
  unavailable?: boolean;
}

/** Aramada boşluk ve harf büyüklüğü yok sayılır ("33 akd" → "33AKD145"). */
export function searchKey(text: string) {
  return text.replace(/\s+/g, "").toLocaleUpperCase("tr-TR");
}

/**
 * Yazarak aranan seçim kutusu (2026-12-02): çekici, dorse, sürücü gibi uzun listeler için `TextField
 * select` yerine. Değer seçeneğin `value`'su, boş seçim "". Rol `combobox`, erişilebilir ad etiket.
 * `unavailable` seçenekler varsayılan gizlenir; sayıları ve anahtar listenin altında görünür.
 */
export function SearchSelectField({
  id,
  label,
  required,
  options,
  value,
  onChange,
  error,
  helperText,
  disabled,
  fullWidth = true,
  placeholder,
  sx,
}: {
  sx?: SxProps<Theme>;
  id?: string;
  label: string;
  required?: boolean;
  options: SearchOption[];
  value: string;
  onChange: (value: string) => void;
  error?: boolean;
  helperText?: ReactNode;
  disabled?: boolean;
  fullWidth?: boolean;
  placeholder?: string;
}) {
  const { t } = useTranslation();
  const [showAll, setShowAll] = useState(false);
  const selected = options.find((option) => option.value === value) ?? null;
  const hiddenCount = options.filter((o) => o.unavailable && o.value !== value).length;
  const visible =
    showAll || hiddenCount === 0
      ? options
      : options.filter((o) => !o.unavailable || o.value === value);
  const toneColor = (option: SearchOption) =>
    option.tone === "error"
      ? "error.main"
      : option.tone === "warning"
        ? "warning.dark"
        : "text.secondary";
  return (
    <Box
      sx={[
        { width: fullWidth ? "100%" : undefined, minWidth: 0 },
        ...(Array.isArray(sx) ? sx : [sx]),
      ]}
    >
      <Autocomplete
        id={id}
        options={visible}
        value={selected}
        disabled={disabled}
        fullWidth={fullWidth}
        noOptionsText={t("common.searchSelect.noOption")}
        onChange={(_, option) => onChange(option?.value ?? "")}
        getOptionLabel={(option) => option.label}
        isOptionEqualToValue={(option, other) => option.value === other.value}
        groupBy={visible.some((o) => o.group) ? (option) => option.group ?? "" : undefined}
        filterOptions={(list, state) => {
          const query = searchKey(state.inputValue);
          return query === ""
            ? list
            : list.filter((o) => searchKey(`${o.label} ${o.hint ?? ""}`).includes(query));
        }}
        renderOption={({ key, ...props }, option) => (
          <Box component="li" key={key} {...props}>
            <Box sx={{ display: "flex", flexDirection: "column", minWidth: 0 }}>
              <span>{option.label}</span>
              {option.hint && (
                <Typography variant="caption" sx={{ color: toneColor(option) }}>
                  {option.hint}
                </Typography>
              )}
            </Box>
          </Box>
        )}
        renderInput={(params) => (
          <TextField
            {...params}
            label={label}
            required={required}
            error={error}
            placeholder={placeholder ?? t("common.searchSelect.placeholder")}
            helperText={helperText ?? selected?.hint}
          />
        )}
      />
      {hiddenCount > 0 && (
        <FormControlLabel
          sx={{
            mt: 0.5,
            "& .MuiFormControlLabel-label": { fontSize: 12, color: "text.secondary" },
          }}
          control={
            <Switch
              size="small"
              checked={showAll}
              onChange={(event) => setShowAll(event.target.checked)}
            />
          }
          label={t("common.searchSelect.showUnavailable", { count: hiddenCount })}
        />
      )}
    </Box>
  );
}
