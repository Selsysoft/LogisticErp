import CloseIcon from "@mui/icons-material/Close";
import {
  Alert,
  Autocomplete,
  Box,
  Button,
  Checkbox,
  Drawer,
  FormControlLabel,
  IconButton,
  MenuItem,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { FormEvent, KeyboardEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiRequest } from "../../../api/client";
import { ErrorState } from "../../../components/ErrorState";
import { SIDE_DRAWER_PAPER_OFFSET } from "../../../components/sideDrawer";
import { normalizeAmount, useAccounts, useCan } from "../../finance/common";
import { FUEL_COUNTRIES } from "../personnelTypes";
import { FuelStation } from "./fuelApi";

const S = "fuel.stations";

/** `?istasyon=<id>` ya da `yeni` (yeni kayıt) adres parametresi. */
export const STATION_PARAM = "istasyon";
export const NEW_STATION = "yeni";

function StationForm({
  station,
  onSaved,
}: {
  station: FuelStation | null;
  onSaved: (saved: FuelStation) => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const accounts = useAccounts();
  const [name, setName] = useState(station?.name ?? "");
  const [brand, setBrand] = useState(station?.brand ?? "");
  const [city, setCity] = useState(station?.city ?? "");
  const [district, setDistrict] = useState(station?.district ?? "");
  const [accountId, setAccountId] = useState<string | null>(station?.accountId ?? null);
  const [discount, setDiscount] = useState(
    station?.discountRate != null ? String(station.discountRate) : "",
  );
  const [note, setNote] = useState(station?.agreementNote ?? "");
  const [active, setActive] = useState(station?.active ?? true);
  const [country, setCountry] = useState(station?.country ?? "TR");
  const [touched, setTouched] = useState(false);

  const discountNumber = discount.trim() === "" ? null : Number(normalizeAmount(discount));
  const discountInvalid =
    discountNumber !== null &&
    (Number.isNaN(discountNumber) || discountNumber < 0 || discountNumber > 100);
  const nameInvalid = name.trim() === "";

  const accountList = accounts.data ?? [];
  const accountValue =
    accountList.find((a) => a.id === accountId) ??
    (accountId ? { id: accountId, name: station?.accountName ?? "—", code: "" } : null);

  const save = useMutation({
    mutationFn: () => {
      const payload = {
        name: name.trim(),
        brand: brand.trim() || null,
        city: city.trim() || null,
        district: district.trim() || null,
        accountId,
        discountRate: discountNumber,
        agreementNote: note.trim() || null,
        active,
        country,
      };
      return station
        ? apiRequest<FuelStation>("PUT", `/fleet/fuel-stations/${station.id}`, payload)
        : apiRequest<FuelStation>("POST", "/fleet/fuel-stations", payload);
    },
    onSuccess: (saved) => {
      void client.invalidateQueries({ queryKey: ["fleet", "fuel-stations"] });
      onSaved(saved);
    },
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (nameInvalid || discountInvalid) return;
    save.mutate();
  };

  return (
    <Box component="form" noValidate onSubmit={submit}>
      <Stack spacing={2}>
        {save.isError && <ErrorState error={save.error} />}
        {save.isSuccess && <Alert severity="success">{t(`${S}.saved`)}</Alert>}
        <TextField
          label={t(`${S}.field.name`)}
          required
          value={name}
          onChange={(event) => setName(event.target.value)}
          error={touched && nameInvalid}
          helperText={touched && nameInvalid ? t(`${S}.nameRequired`) : undefined}
          slotProps={{ htmlInput: { maxLength: 150 } }}
        />
        <TextField
          label={t(`${S}.field.brand`)}
          value={brand}
          onChange={(event) => setBrand(event.target.value)}
          slotProps={{ htmlInput: { maxLength: 60 } }}
        />
        <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
          <TextField
            label={t(`${S}.field.city`)}
            value={city}
            fullWidth
            onChange={(event) => setCity(event.target.value)}
            slotProps={{ htmlInput: { maxLength: 60 } }}
          />
          <TextField
            label={t(`${S}.field.district`)}
            value={district}
            fullWidth
            onChange={(event) => setDistrict(event.target.value)}
            slotProps={{ htmlInput: { maxLength: 60 } }}
          />
        </Stack>
        <TextField
          select
          label={t(`${S}.field.country`)}
          value={country}
          onChange={(event) => setCountry(event.target.value)}
        >
          {FUEL_COUNTRIES.map((code) => (
            <MenuItem key={code} value={code}>
              {t(`fleet.personnel.country.${code}`)}
            </MenuItem>
          ))}
        </TextField>
        <Autocomplete
          options={accountList}
          value={accountValue as (typeof accountList)[number] | null}
          onChange={(_, next) => setAccountId(next?.id ?? null)}
          getOptionLabel={(option) => option.name}
          isOptionEqualToValue={(a, b) => a.id === b.id}
          renderInput={(params) => <TextField {...params} label={t(`${S}.field.account`)} />}
        />
        <TextField
          label={t(`${S}.field.discountRate`)}
          value={discount}
          onChange={(event) => setDiscount(event.target.value)}
          error={discountInvalid}
          helperText={discountInvalid ? t(`${S}.discountInvalid`) : undefined}
          slotProps={{ htmlInput: { inputMode: "decimal" } }}
        />
        <TextField
          label={t(`${S}.field.agreementNote`)}
          value={note}
          multiline
          minRows={2}
          onChange={(event) => setNote(event.target.value)}
          slotProps={{ htmlInput: { maxLength: 500 } }}
        />
        <FormControlLabel
          label={t(`${S}.field.active`)}
          control={
            <Checkbox checked={active} onChange={(event) => setActive(event.target.checked)} />
          }
        />
        {canEdit && (
          <Box>
            <Button type="submit" variant="contained" disabled={save.isPending}>
              {t(`${S}.save`)}
            </Button>
          </Box>
        )}
      </Stack>
    </Box>
  );
}

/** İstasyon kartı: sağ kalıcı çekmece (liste etkin kalır). `id` = istasyon kimliği ya da `yeni`. */
export function StationDrawer({
  id,
  stations,
  onClose,
  onSelect,
}: {
  id: string | null;
  stations: FuelStation[];
  onClose: () => void;
  onSelect: (id: string) => void;
}) {
  const { t } = useTranslation();
  const creating = id === NEW_STATION;
  const station = id && !creating ? (stations.find((s) => s.id === id) ?? null) : null;
  return (
    <Drawer
      anchor="right"
      variant="persistent"
      open={!!id}
      slotProps={{
        paper: {
          sx: { width: { xs: "100%", md: 460 }, p: 2, boxShadow: 8, ...SIDE_DRAWER_PAPER_OFFSET },
          role: "region",
          "aria-labelledby": "istasyon-cekmece-baslik",
          onKeyDown: (event: KeyboardEvent) => {
            if (event.key === "Escape") onClose();
          },
        },
      }}
    >
      {id && (
        <Box>
          <Stack
            direction="row"
            sx={{ alignItems: "center", justifyContent: "space-between", mb: 2 }}
          >
            <Typography id="istasyon-cekmece-baslik" variant="h6" component="h2">
              {creating ? t(`${S}.newTitle`) : (station?.name ?? t(`${S}.cardTitle`))}
            </Typography>
            <IconButton aria-label={t(`${S}.close`)} onClick={onClose}>
              <CloseIcon />
            </IconButton>
          </Stack>
          {(creating || station) && (
            <StationForm
              key={id}
              station={station}
              onSaved={(saved) => {
                if (creating) onSelect(saved.id);
              }}
            />
          )}
        </Box>
      )}
    </Drawer>
  );
}
