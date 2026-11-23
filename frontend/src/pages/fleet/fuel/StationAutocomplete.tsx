import { Autocomplete, TextField } from "@mui/material";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { FuelStation, stationLabel, useStationSearch } from "./fuelApi";

/**
 * İstasyon seçici: yazdıkça sunucuda aranır (ad, marka, il, ilçe); uzun listede `Autocomplete`
 * (05 §6). Seçili istasyon listede olmasa da seçenek olarak tutulur.
 */
export function StationAutocomplete({
  value,
  onChange,
  label,
  error,
  helperText,
  required,
  id,
}: {
  value: FuelStation | null;
  onChange: (station: FuelStation | null) => void;
  label: string;
  error?: boolean;
  helperText?: string;
  required?: boolean;
  id?: string;
}) {
  const { t } = useTranslation();
  const [input, setInput] = useState(value ? stationLabel(value) : "");
  const [query, setQuery] = useState("");
  const results = useStationSearch(query);
  const options = results.data?.content ?? [];
  const merged = value && !options.some((o) => o.id === value.id) ? [value, ...options] : options;
  return (
    <Autocomplete
      id={id}
      options={merged}
      value={value}
      onChange={(_, next) => onChange(next)}
      inputValue={input}
      onInputChange={(_, next, reason) => {
        setInput(next);
        // Seçimin yazdığı etiket arama olmaz; yalnız kullanıcının yazdığı metin sunucuda aranır.
        if (reason === "input") setQuery(next);
        else if (reason === "clear") setQuery("");
      }}
      getOptionLabel={stationLabel}
      isOptionEqualToValue={(a, b) => a.id === b.id}
      filterOptions={(all) => all}
      loading={results.isFetching}
      noOptionsText={t("fuel.statements.noStations")}
      renderInput={(params) => (
        <TextField
          {...params}
          label={label}
          required={required}
          error={error}
          helperText={helperText ?? t("fuel.statements.stationSearchHint")}
        />
      )}
    />
  );
}
