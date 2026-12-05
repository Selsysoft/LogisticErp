import DeleteOutlineIcon from "@mui/icons-material/DeleteOutline";
import {
  Alert,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControl,
  FormControlLabel,
  FormLabel,
  IconButton,
  MenuItem,
  Radio,
  RadioGroup,
  Stack,
  TextField,
} from "@mui/material";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { SearchSelectField } from "../../../components/SearchSelectField";
import { Link as RouterLink, useSearchParams } from "react-router-dom";
import { apiRequest } from "../../../api/client";
import { activeCompanies } from "../../../auth/companyStore";
import { useAuthStore } from "../../../auth/authStore";
import { DateField } from "../../../components/DateField";
import { ErrorState } from "../../../components/ErrorState";
import { PageHeader } from "../../../components/PageHeader";
import {
  type ClientFacetAccessors,
  useClientFacets,
  useClientPaging,
} from "../../../components/filters/clientFacets";
import { FacetFilterBar, type FacetFilterConfig } from "../../../components/filters/FacetFilterBar";
import { UrlSearchField } from "../../../components/filters/UrlSearchField";
import {
  DataTable,
  formatDate,
  normalizeAmount,
  QueryState,
  today,
  useCan,
  useConfirm,
  useCurrencies,
  useMultiCompany,
} from "../../finance/common";
import { useDriverOptions } from "../vehicleApi";
import { useVehicleOptions } from "../maintenance/maintenanceApi";
import { FleetBox } from "../vehicleForm";
import {
  FIXED_COST_RECONCILIATION_ROUTE,
  FIXED_COSTS_KEY,
  FIXED_COSTS_PATH,
  money,
  numberOrNull,
  useFixedCosts,
} from "./tourApi";
import {
  FIXED_COST_KINDS,
  FIXED_COST_PERIODS,
  FIXED_COST_SCOPES,
  type FixedCost,
} from "./tourTypes";
import { FieldGrid } from "../../../components/FieldGrid";

const S = "tours.fixedCost";
const SEARCH_KEY = "ara";

/**
 * Sabit gider tanımı (K12; 14 §5.6): kapsam araç / sürücü / kiracı geneli; tür; tutar + para birimi;
 * dönem YIL / AY / TUR; geçerlilik. Tur payı aylık karşılıktır (yıllık ÷ 12, aylık aynen, tur başı).
 */
export function FixedCostDialog({ cost, onClose }: { cost?: FixedCost; onClose: () => void }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const vehicles = useVehicleOptions();
  const drivers = useDriverOptions(true);
  const currencies = useCurrencies();
  const multiCompany = useMultiCompany();
  const companies = activeCompanies(useAuthStore((state) => state.me?.companies));
  const [scope, setScope] = useState<FixedCost["scope"]>(cost?.scope ?? "VEHICLE");
  const [vehicleId, setVehicleId] = useState(cost?.vehicleId ?? "");
  const [driverId, setDriverId] = useState(cost?.driverId ?? "");
  const [companyId, setCompanyId] = useState(cost?.companyId ?? "");
  const [kind, setKind] = useState<string>(cost?.kind ?? "");
  const [label, setLabel] = useState(cost?.label ?? "");
  const [amount, setAmount] = useState(
    cost?.amount != null ? String(cost.amount).replace(".", ",") : "",
  );
  const [currency, setCurrency] = useState(cost?.currency ?? "USD");
  const [period, setPeriod] = useState<FixedCost["period"]>(cost?.period ?? "MONTH");
  const [validFrom, setValidFrom] = useState(cost?.validFrom ?? today());
  const [validTo, setValidTo] = useState(cost?.validTo ?? "");
  const [touched, setTouched] = useState(false);
  const value = numberOrNull(amount);
  const errors = {
    vehicle: scope === "VEHICLE" && vehicleId === "",
    driver: scope === "DRIVER" && driverId === "",
    kind: kind === "",
    label: label.trim() === "",
    amount: value === null || value <= 0,
    validFrom: validFrom === "",
    validTo: validTo !== "" && validFrom !== "" && validTo < validFrom,
  };
  const invalid = Object.values(errors).some(Boolean);

  const save = useMutation({
    mutationFn: () => {
      const body = {
        scope,
        vehicleId: scope === "VEHICLE" ? vehicleId : null,
        driverId: scope === "DRIVER" ? driverId : null,
        companyId: companyId === "" ? null : companyId,
        kind,
        label: label.trim(),
        money: { amount: normalizeAmount(amount), currency },
        period,
        validFrom,
        validTo: validTo === "" ? null : validTo,
      };
      return cost
        ? apiRequest("PUT", `${FIXED_COSTS_PATH}/${cost.id}`, body)
        : apiRequest("POST", FIXED_COSTS_PATH, body);
    },
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: FIXED_COSTS_KEY });
      void client.invalidateQueries({ queryKey: ["fleet", "tours"] });
      onClose();
    },
  });
  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (invalid) {
      const order: [boolean, string][] = [
        [errors.vehicle, "sabit-arac"],
        [errors.driver, "sabit-surucu"],
        [errors.kind, "sabit-tur"],
        [errors.label, "sabit-etiket"],
        [errors.amount, "sabit-tutar"],
        [errors.validFrom, "sabit-baslangic"],
        [errors.validTo, "sabit-bitis"],
      ];
      const first = order.find(([bad]) => bad);
      if (first) document.getElementById(first[1])?.focus();
      return;
    }
    save.mutate();
  };
  const req = t("tours.form.required");
  const codes = (currencies.data ?? [{ code: "USD", name: "USD" }]).map((c) => c.code);
  return (
    <Dialog open fullWidth maxWidth="sm" onClose={onClose} aria-labelledby="sabit-baslik">
      <form noValidate onSubmit={submit}>
        <DialogTitle id="sabit-baslik">
          {cost ? t(`${S}.editTitle`) : t(`${S}.createTitle`)}
        </DialogTitle>
        <DialogContent>
          <FieldGrid>
            {save.isError && <ErrorState error={save.error} />}
            <FormControl>
              <FormLabel id="sabit-kapsam">{t(`${S}.scope`)}</FormLabel>
              <RadioGroup
                row
                aria-labelledby="sabit-kapsam"
                value={scope}
                onChange={(event) => setScope(event.target.value as FixedCost["scope"])}
              >
                {FIXED_COST_SCOPES.map((s) => (
                  <FormControlLabel
                    key={s}
                    value={s}
                    control={<Radio />}
                    label={t(`${S}.scopeLabel.${s}`)}
                  />
                ))}
              </RadioGroup>
            </FormControl>
            {scope === "VEHICLE" && (
              <SearchSelectField
                id="sabit-arac"
                label={t(`${S}.vehicle`)}
                required
                value={vehicleId}
                onChange={(value) => setVehicleId(value)}
                error={touched && errors.vehicle}
                helperText={touched && errors.vehicle ? req : undefined}
                options={(vehicles.data ?? []).map((v) => ({ value: v.id, label: v.plate }))}
              />
            )}
            {scope === "DRIVER" && (
              <SearchSelectField
                id="sabit-surucu"
                label={t(`${S}.driver`)}
                required
                value={driverId}
                onChange={(value) => setDriverId(value)}
                error={touched && errors.driver}
                helperText={touched && errors.driver ? req : undefined}
                options={(drivers.data ?? []).map((d) => ({ value: d.id, label: d.fullName }))}
              />
            )}
            {multiCompany && (
              <TextField
                id="sabit-sirket"
                select
                label={t(`${S}.company`)}
                value={companyId}
                onChange={(event) => setCompanyId(event.target.value)}
              >
                <MenuItem value="">{t(`${S}.allCompanies`)}</MenuItem>
                {companies.map((c) => (
                  <MenuItem key={c.id} value={c.id}>
                    {c.shortName}
                  </MenuItem>
                ))}
              </TextField>
            )}
            <TextField
              id="sabit-tur"
              select
              required
              label={t(`${S}.kind`)}
              value={kind}
              onChange={(event) => {
                const next = event.target.value;
                if (label.trim() === "") setLabel(t(`${S}.kindLabel.${next}`));
                setKind(next);
              }}
              error={touched && errors.kind}
              helperText={touched && errors.kind ? req : undefined}
            >
              {FIXED_COST_KINDS.map((k) => (
                <MenuItem key={k} value={k}>
                  {t(`${S}.kindLabel.${k}`)}
                </MenuItem>
              ))}
            </TextField>
            <TextField
              id="sabit-etiket"
              required
              label={t(`${S}.label`)}
              value={label}
              onChange={(event) => setLabel(event.target.value)}
              error={touched && errors.label}
              helperText={touched && errors.label ? req : undefined}
              slotProps={{ htmlInput: { maxLength: 200 } }}
            />
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                id="sabit-tutar"
                required
                fullWidth
                label={t(`${S}.amount`)}
                value={amount}
                onChange={(event) => setAmount(event.target.value)}
                error={touched && errors.amount}
                helperText={touched && errors.amount ? t(`${S}.amountInvalid`) : undefined}
                slotProps={{ htmlInput: { inputMode: "decimal" } }}
              />
              <TextField
                id="sabit-para"
                select
                fullWidth
                label={t(`${S}.currency`)}
                value={currency}
                onChange={(event) => setCurrency(event.target.value)}
              >
                {codes.map((code) => (
                  <MenuItem key={code} value={code}>
                    {code}
                  </MenuItem>
                ))}
              </TextField>
            </Stack>
            <FormControl>
              <FormLabel id="sabit-donem">{t(`${S}.period`)}</FormLabel>
              <RadioGroup
                row
                aria-labelledby="sabit-donem"
                value={period}
                onChange={(event) => setPeriod(event.target.value as FixedCost["period"])}
              >
                {FIXED_COST_PERIODS.map((p) => (
                  <FormControlLabel
                    key={p}
                    value={p}
                    control={<Radio />}
                    label={t(`${S}.periodLabel.${p}`)}
                  />
                ))}
              </RadioGroup>
            </FormControl>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <DateField
                id="sabit-baslangic"
                label={t(`${S}.validFrom`)}
                required
                fullWidth
                value={validFrom}
                onChange={setValidFrom}
                error={touched && errors.validFrom}
                helperText={touched && errors.validFrom ? req : undefined}
              />
              <DateField
                id="sabit-bitis"
                label={t(`${S}.validTo`)}
                fullWidth
                value={validTo}
                onChange={setValidTo}
                error={touched && errors.validTo}
                helperText={touched && errors.validTo ? t(`${S}.validToBefore`) : undefined}
              />
            </Stack>
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("common.cancel")}
          </Button>
          <Button type="submit" variant="contained" loading={save.isPending}>
            {t("common.save")}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}

function useFixedCostFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    cards: [
      { field: "scope", urlKey: "kapsam", apiParam: "scope", label: t(`${S}.scope`) },
      { field: "kind", urlKey: "tur", apiParam: "kind", label: t(`${S}.kind`) },
      { field: "period", urlKey: "donem", apiParam: "period", label: t(`${S}.period`) },
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

/** Sabit gider tanımları listesi (FINANCIAL_VIEW): aramalı süzgeç, boş durum + ekleme. */
export function FixedCostsPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const [params] = useSearchParams();
  const [editing, setEditing] = useState<FixedCost | "new" | null>(null);
  const list = useFixedCosts(params.get(SEARCH_KEY) ?? "");
  const config = useFixedCostFilter();
  const confirm = useConfirm({
    title: t(`${S}.title`),
    confirm: t("common.delete"),
    cancel: t("common.cancel"),
  });
  const remove = useMutation({
    mutationFn: (id: string) => apiRequest("DELETE", `${FIXED_COSTS_PATH}/${id}`),
    onSuccess: () => void client.invalidateQueries({ queryKey: FIXED_COSTS_KEY }),
  });
  const accessors: ClientFacetAccessors<FixedCost> = {
    fields: {
      scope: {
        value: (r) => r.scope,
        label: (v) => t(`${S}.scopeLabel.${v}`),
        options: FIXED_COST_SCOPES,
      },
      kind: { value: (r) => r.kind, label: (v) => t(`${S}.kindLabel.${v}`) },
      period: {
        value: (r) => r.period,
        label: (v) => t(`${S}.periodLabel.${v}`),
        options: FIXED_COST_PERIODS,
      },
    },
  };
  const filter = useClientFacets(list.data, list.data?.length, config, accessors);
  const paging = useClientPaging(filter.rows, params.toString());
  const narrowed = [...params.keys()].length > 0;
  const addButton = canEdit ? (
    <Button variant="contained" onClick={() => setEditing("new")}>
      {t(`${S}.add`)}
    </Button>
  ) : undefined;
  const subjectOf = (r: FixedCost) =>
    r.scope === "VEHICLE"
      ? (r.vehiclePlate ?? "—")
      : r.scope === "DRIVER"
        ? (r.driverName ?? "—")
        : t(`${S}.tenant`);

  return (
    <>
      <PageHeader
        title={t(`${S}.title`)}
        subtitle={t(`${S}.subtitle`)}
        module={t("nav.fleet")}
        trail={[{ label: t("tours.tab"), to: "/fleet/tours" }, { label: t(`${S}.title`) }]}
        actions={
          <Button component={RouterLink} to={FIXED_COST_RECONCILIATION_ROUTE} variant="outlined">
            {t("tours.reconciliation.link")}
          </Button>
        }
      />
      <Stack spacing={2}>
        <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
          <UrlSearchField id="sabit-ara" urlKey={SEARCH_KEY} label={t(`${S}.search`)} />
          {addButton}
        </Stack>
        <FacetFilterBar id="sabit-suzgec" config={config} client={filter.state} />
        <Alert severity="info">{t(`${S}.policyNote`)}</Alert>
        {remove.isError && <ErrorState error={remove.error} />}
        <FleetBox>
          <QueryState isPending={list.isPending} error={list.error} />
          {list.data && (
            <DataTable
              rows={paging.pageRows}
              rowKey={(row) => row.id}
              onRowClick={
                canEdit
                  ? (row) => {
                      if (row.source !== "POLICY") setEditing(row);
                    }
                  : undefined
              }
              pagination={paging.pagination}
              empty={
                narrowed
                  ? { title: t(`${S}.emptyFiltered`) }
                  : { title: t(`${S}.empty`), description: t(`${S}.emptyHint`), action: addButton }
              }
              columns={[
                {
                  id: "label",
                  header: t(`${S}.label`),
                  render: (r) =>
                    r.source === "POLICY" ? (
                      <>
                        {r.label}{" "}
                        <Chip size="small" variant="outlined" label={t(`${S}.fromPolicy`)} />
                      </>
                    ) : (
                      r.label
                    ),
                },
                {
                  id: "kind",
                  header: t(`${S}.kind`),
                  render: (r) => t(`${S}.kindLabel.${r.kind}`),
                },
                { id: "subject", header: t(`${S}.subject`), render: subjectOf },
                {
                  id: "amount",
                  header: t(`${S}.amount`),
                  align: "right",
                  render: (r) => money(r.amount, r.currency),
                },
                {
                  id: "period",
                  header: t(`${S}.period`),
                  render: (r) => t(`${S}.periodLabel.${r.period}`),
                },
                {
                  id: "valid",
                  header: t(`${S}.validFrom`),
                  render: (r) =>
                    `${formatDate(r.validFrom)}${r.validTo ? ` – ${formatDate(r.validTo)}` : ""}`,
                },
                ...(canEdit
                  ? [
                      {
                        id: "actions",
                        header: "",
                        render: (r: FixedCost) =>
                          r.source === "POLICY" ? null : (
                            <IconButton
                              size="small"
                              aria-label={t(`${S}.delete`, { label: r.label })}
                              onClick={async () => {
                                if (await confirm.ask(t(`${S}.deleteConfirm`))) remove.mutate(r.id);
                              }}
                            >
                              <DeleteOutlineIcon fontSize="small" aria-hidden />
                            </IconButton>
                          ),
                      },
                    ]
                  : []),
              ]}
            />
          )}
        </FleetBox>
      </Stack>
      {editing && (
        <FixedCostDialog
          cost={editing === "new" ? undefined : editing}
          onClose={() => setEditing(null)}
        />
      )}
      {confirm.dialog}
    </>
  );
}
