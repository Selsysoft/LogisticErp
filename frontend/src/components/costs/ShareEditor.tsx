import DeleteOutlineIcon from "@mui/icons-material/DeleteOutline";
import {
  Alert,
  Box,
  Button,
  FormControl,
  FormControlLabel,
  FormHelperText,
  FormLabel,
  IconButton,
  MenuItem,
  Paper,
  Radio,
  RadioGroup,
  Stack,
  TextField,
  ToggleButton,
  ToggleButtonGroup,
  Typography,
} from "@mui/material";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { formatAmount } from "../../pages/finance/common";
import { evaluateShares, newDraft, type ShareEvaluation } from "./shareMath";
import {
  SHARE_PARTIES,
  type CarrierMode,
  type ShareDraft,
  type ShareOptions,
  type ShareParty,
} from "./types";

const S = "costs.share";

/**
 * Ortak pay düzenleyicisi (P4b-F4, 4b kararı 1–2): satır başına taraf (müşteri, taşeron, sürücü,
 * bize ait), cari/sürücü, tutar ya da yüzde; en çok bir satır boş kalıp kalan tutarı alır. Kalan
 * göstergesi canlı bölgede (`role="status"`) okunur. Taşeron payında "bakiyeden düş / ayrı satır"
 * sorusu varsayılansız ve zorunludur; bakiyeden düşmede düşülecek taşeron gideri seçilir.
 * Faturaya eklenmiş (INVOICED) müşteri payı salt okunurdur; taşeron payı düzenlenebilir.
 */
export function ShareEditor({
  idPrefix,
  total,
  currency,
  rows,
  onChange,
  options,
  hasShipment,
  evaluation = evaluateShares(total, rows, { hasShipment }),
}: {
  idPrefix: string;
  total: number;
  currency: string;
  rows: ShareDraft[];
  onChange: (rows: ShareDraft[]) => void;
  options: ShareOptions;
  hasShipment: boolean;
  evaluation?: ShareEvaluation;
}) {
  const { t } = useTranslation();
  // Dokunulmamış satır kırmızı başlamaz (DA 05 §6 form kuralı).
  const [touched, setTouched] = useState<Set<string>>(() => new Set());
  const update = (key: string, patch: Partial<ShareDraft>) => {
    setTouched((current) => new Set(current).add(key));
    onChange(rows.map((row) => (row.key === key ? { ...row, ...patch } : row)));
  };
  const money = (value: number) => `${formatAmount(value)} ${currency}`;
  const errorOf = (row: ShareDraft) =>
    touched.has(row.key) && evaluation.errors[row.key]
      ? t(`${S}.error.${evaluation.errors[row.key]}`)
      : null;
  const anyRowError = Object.keys(evaluation.errors).length > 0;

  return (
    <Stack spacing={1.5} role="group" aria-labelledby={`${idPrefix}-baslik`}>
      <Typography id={`${idPrefix}-baslik`} variant="subtitle2" component="h3">
        {t(`${S}.rows`)}
      </Typography>
      {rows.length === 0 && (
        <Typography variant="body2" color="text.secondary">
          {t(`${S}.noShares`)}
        </Typography>
      )}
      {rows.map((row, index) => {
        const id = `${idPrefix}-${index + 1}`;
        // Yalnız faturadaki müşteri payı kilitli; taşeron payı hep INVOICED görünür (yansıtma
        // faturası kayıtta kesilir) ama değişikliği sunucu ters kayıt + yeni faturayla kabul eder.
        const locked = row.party === "CUSTOMER" && row.status === "INVOICED";
        const reissues = row.party === "SUBCONTRACTOR" && row.status === "INVOICED";
        const error = errorOf(row);
        const amount = evaluation.amounts[index];
        const offsets = options.offsetCosts.filter(
          (cost) => cost.accountId === row.accountId && cost.currency === currency,
        );
        return (
          <Paper key={row.key} variant="outlined" sx={{ p: 1.5 }} data-testid="pay-satiri">
            <Stack spacing={1.5}>
              <Stack
                direction={{ xs: "column", sm: "row" }}
                spacing={1.5}
                useFlexGap
                sx={{ alignItems: { sm: "flex-start" }, flexWrap: "wrap" }}
              >
                <TextField
                  id={`${id}-taraf`}
                  select
                  size="small"
                  label={t(`${S}.party`)}
                  value={row.party}
                  disabled={locked}
                  onChange={(event) =>
                    update(row.key, {
                      party: event.target.value as ShareParty,
                      accountId: "",
                      driverId: "",
                      carrierMode: "",
                      offsetCostId: "",
                    })
                  }
                  sx={{ minWidth: 150 }}
                >
                  {SHARE_PARTIES.map((party) => (
                    <MenuItem key={party} value={party}>
                      {t(`costs.party.${party}`)}
                    </MenuItem>
                  ))}
                </TextField>
                {(row.party === "CUSTOMER" || row.party === "SUBCONTRACTOR") && (
                  <TextField
                    id={`${id}-cari`}
                    select
                    size="small"
                    required={row.party === "SUBCONTRACTOR" || !hasShipment}
                    label={t(row.party === "CUSTOMER" ? `${S}.customer` : `${S}.carrier`)}
                    value={row.accountId}
                    disabled={locked}
                    onChange={(event) =>
                      update(row.key, { accountId: event.target.value, offsetCostId: "" })
                    }
                    error={error !== null && evaluation.errors[row.key] === "accountRequired"}
                    sx={{ minWidth: 220, flex: 1 }}
                  >
                    {row.party === "CUSTOMER" && hasShipment && (
                      <MenuItem value="">{t(`${S}.customerDefault`)}</MenuItem>
                    )}
                    {(row.party === "CUSTOMER" ? options.customers : options.carriers).map(
                      (option) => (
                        <MenuItem key={option.id} value={option.id}>
                          {option.label}
                        </MenuItem>
                      ),
                    )}
                  </TextField>
                )}
                {row.party === "DRIVER" && (
                  <TextField
                    id={`${id}-surucu`}
                    select
                    required
                    size="small"
                    label={t(`${S}.driver`)}
                    value={row.driverId}
                    onChange={(event) => update(row.key, { driverId: event.target.value })}
                    error={error !== null && evaluation.errors[row.key] === "driverRequired"}
                    sx={{ minWidth: 220, flex: 1 }}
                  >
                    {options.drivers.map((option) => (
                      <MenuItem key={option.id} value={option.id}>
                        {option.label}
                      </MenuItem>
                    ))}
                  </TextField>
                )}
                <ToggleButtonGroup
                  exclusive
                  size="small"
                  value={row.basis}
                  disabled={locked}
                  aria-label={t(`${S}.basis`)}
                  onChange={(_, basis) => basis && update(row.key, { basis })}
                >
                  <ToggleButton value="AMOUNT">{t(`${S}.basisAmount`)}</ToggleButton>
                  <ToggleButton value="PERCENT">{t(`${S}.basisPercent`)}</ToggleButton>
                </ToggleButtonGroup>
                <TextField
                  id={`${id}-deger`}
                  size="small"
                  label={
                    row.basis === "PERCENT" ? t(`${S}.percent`) : t(`${S}.amount`, { currency })
                  }
                  value={row.value}
                  disabled={locked}
                  onChange={(event) => update(row.key, { value: event.target.value })}
                  error={error !== null && evaluation.errors[row.key] === "valueInvalid"}
                  helperText={
                    amount !== null && amount !== undefined
                      ? t(`${S}.computed`, { amount: money(amount) })
                      : row.value.trim() === ""
                        ? t(`${S}.remainder`)
                        : " "
                  }
                  slotProps={{ htmlInput: { inputMode: "decimal" } }}
                  sx={{ width: { xs: "100%", sm: 180 } }}
                />
                <IconButton
                  aria-label={t(`${S}.remove`, { n: index + 1 })}
                  disabled={locked}
                  onClick={() => onChange(rows.filter((item) => item.key !== row.key))}
                  sx={{ alignSelf: { xs: "flex-end", sm: "center" } }}
                >
                  <DeleteOutlineIcon aria-hidden />
                </IconButton>
              </Stack>
              {row.party === "SUBCONTRACTOR" && (
                <CarrierModeQuestion
                  id={id}
                  value={row.carrierMode}
                  offsetCostId={row.offsetCostId}
                  offsets={offsets}
                  showError={touched.has(row.key)}
                  error={evaluation.errors[row.key]}
                  onChange={(patch) => update(row.key, patch)}
                />
              )}
              {locked && (
                <Typography variant="caption" color="text.secondary">
                  {t(`${S}.invoicedLocked`)}
                </Typography>
              )}
              {reissues && (
                <Typography variant="caption" color="text.secondary">
                  {t(`${S}.carrierReissue`)}
                </Typography>
              )}
              {error && <FormHelperText error>{error}</FormHelperText>}
            </Stack>
          </Paper>
        );
      })}
      <Box>
        <Button
          variant="outlined"
          size="small"
          onClick={() => onChange([...rows, newDraft(rows.length === 0 ? "CUSTOMER" : "OURS")])}
        >
          {t(`${S}.add`)}
        </Button>
      </Box>
      <Alert
        severity={evaluation.valid ? "success" : "warning"}
        role="status"
        data-testid="pay-kalan"
      >
        {t(`${S}.summary`, {
          total: money(total),
          allocated: money(rows.length === 0 ? total : evaluation.allocated),
          remaining: money(evaluation.remaining),
        })}
        {evaluation.sumError && <div>{t(`${S}.sumError.${evaluation.sumError}`)}</div>}
        {!evaluation.sumError && anyRowError && <div>{t(`${S}.incomplete`)}</div>}
      </Alert>
    </Stack>
  );
}

/** Taşeron payının mahsup sorusu (4b kararı 2): varsayılan yok, cevap zorunlu. */
function CarrierModeQuestion({
  id,
  value,
  offsetCostId,
  offsets,
  showError,
  error,
  onChange,
}: {
  id: string;
  value: CarrierMode | "";
  offsetCostId: string;
  offsets: ShareOptions["offsetCosts"];
  showError: boolean;
  error: string | undefined;
  onChange: (patch: Partial<ShareDraft>) => void;
}) {
  const { t } = useTranslation();
  const labelId = `${id}-kip-baslik`;
  return (
    <FormControl
      required
      error={showError && (error === "carrierModeRequired" || error === "offsetRequired")}
    >
      <FormLabel id={labelId}>{t(`${S}.carrierQuestion`)}</FormLabel>
      <RadioGroup
        aria-labelledby={labelId}
        row
        value={value}
        onChange={(event) =>
          onChange({ carrierMode: event.target.value as CarrierMode, offsetCostId: "" })
        }
      >
        <FormControlLabel
          value="DEDUCT"
          control={<Radio />}
          disabled={offsets.length === 0}
          label={t(`${S}.carrierMode.DEDUCT`)}
        />
        <FormControlLabel
          value="SEPARATE"
          control={<Radio />}
          label={t(`${S}.carrierMode.SEPARATE`)}
        />
      </RadioGroup>
      <FormHelperText>
        {offsets.length === 0 ? t(`${S}.noOffsetCost`) : t(`${S}.carrierHelp`)}
      </FormHelperText>
      {value === "DEDUCT" && (
        <TextField
          id={`${id}-dusulecek`}
          select
          required
          size="small"
          label={t(`${S}.offsetCost`)}
          value={offsetCostId}
          onChange={(event) => onChange({ offsetCostId: event.target.value })}
          sx={{ mt: 1, maxWidth: 420 }}
        >
          {offsets.map((cost) => (
            <MenuItem key={cost.id} value={cost.id}>
              {cost.label}
            </MenuItem>
          ))}
        </TextField>
      )}
    </FormControl>
  );
}
