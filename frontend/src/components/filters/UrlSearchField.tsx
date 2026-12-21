import SearchIcon from "@mui/icons-material/Search";
import { InputAdornment, TextField } from "@mui/material";
import { useSearchParams } from "react-router-dom";

/**
 * Adrese bağlı serbest arama alanı (P4-UI1a): değer `urlKey` anahtarında tutulur, böylece bağlantı
 * paylaşılabilir ve süzgeç çubuğunun "Temizle"si aramayı da siler. Her tuş geçmişe yeni kayıt açmaz.
 */
export function UrlSearchField({
  id,
  urlKey,
  label,
  helperText,
  placeholder,
  title,
}: {
  id: string;
  urlKey: string;
  label: string;
  /** İsteğe bağlı alt açıklama (ör. sürücü aramasında T.C. no ipucu). */
  helperText?: string;
  /** Başlık çubuklarında hizayı bozmadan ipucu göstermek için yer tutucu. */
  placeholder?: string;
  /** Üzerine gelindiğinde tam arama ipucu. */
  title?: string;
}) {
  const [search, setSearch] = useSearchParams();
  return (
    <TextField
      id={id}
      size="small"
      label={label}
      placeholder={placeholder}
      helperText={helperText}
      value={search.get(urlKey) ?? ""}
      onChange={(event) => {
        const value = event.target.value;
        setSearch(
          (previous) => {
            const next = new URLSearchParams(previous);
            if (value) next.set(urlKey, value);
            else next.delete(urlKey);
            return next;
          },
          { replace: true },
        );
      }}
      inputProps={{ spellCheck: false, title }}
      InputProps={{
        startAdornment: (
          <InputAdornment position="start">
            <SearchIcon fontSize="small" sx={{ color: "text.secondary" }} />
          </InputAdornment>
        ),
      }}
      sx={{ minWidth: placeholder ? { xs: "100%", sm: 260 } : 220 }}
    />
  );
}
