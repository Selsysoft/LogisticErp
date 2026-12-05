import {
  Alert,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  TextField,
} from "@mui/material";
import { useMutation, useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { ErrorState } from "../../components/ErrorState";
import { QueryState } from "../finance/common";
import { adminGet, adminRequest } from "./adminApi";
import { LimitedResource, Plan, TenantLimits, TenantOverview } from "./types";
import { FieldGrid } from "../../components/FieldGrid";

type LimitField = Exclude<keyof TenantLimits, "tenantId">;

/** Form alanı ↔ kaynak (etiket `saas.resource.*`). */
export const LIMIT_FIELDS: ReadonlyArray<{ field: LimitField; resource: LimitedResource }> = [
  { field: "maxUsers", resource: "USERS" },
  { field: "maxVehicles", resource: "VEHICLES" },
  { field: "maxShipmentsMonth", resource: "SHIPMENTS_MONTH" },
  { field: "maxCompanies", resource: "COMPANIES" },
  { field: "maxBranches", resource: "BRANCHES" },
  { field: "maxDriverSeats", resource: "DRIVER_SEATS" },
];

/** Boş alan null (planın değeri); dolu alan ≥ 1 tam sayı olmalı. Hatalı alan `undefined` döner. */
export function parseLimit(raw: string): number | null | undefined {
  const value = raw.trim();
  if (value === "") return null;
  return /^\d+$/.test(value) && Number(value) >= 1 ? Number(value) : undefined;
}

/**
 * DA 3.15: kiracıya özel sınırlar. Dolu değer planınkini ezer; boş bırakılan alan planın değerine
 * döner. Planın değeri her alanın altında gösterilir.
 */
export function TenantLimitsDialog({
  tenant,
  plan,
  onClose,
  onSaved,
}: {
  tenant: TenantOverview;
  /** Kiracının planı; plansız kiracıda null. */
  plan: Plan | null;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const current = useQuery({
    queryKey: ["saas", "tenants", tenant.id, "limits"],
    queryFn: () => adminGet<TenantLimits>(`/tenants/${tenant.id}/limits`),
  });

  return (
    <Dialog open fullWidth maxWidth="xs" onClose={onClose}>
      <DialogTitle>{t("saas.limits.title", { name: tenant.name })}</DialogTitle>
      {!current.data && (
        <DialogContent>
          <QueryState isPending={current.isPending} error={current.error} />
        </DialogContent>
      )}
      {current.data && (
        <LimitsForm
          key={tenant.id}
          tenant={tenant}
          plan={plan}
          initial={current.data}
          onClose={onClose}
          onSaved={onSaved}
        />
      )}
    </Dialog>
  );
}

function LimitsForm({
  tenant,
  plan,
  initial,
  onClose,
  onSaved,
}: {
  tenant: TenantOverview;
  plan: Plan | null;
  initial: TenantLimits;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const [values, setValues] = useState<Record<LimitField, string>>(
    () =>
      Object.fromEntries(
        LIMIT_FIELDS.map(({ field }) => [
          field,
          initial[field] === null ? "" : String(initial[field]),
        ]),
      ) as Record<LimitField, string>,
  );
  const parsed = Object.fromEntries(
    LIMIT_FIELDS.map(({ field }) => [field, parseLimit(values[field])]),
  ) as Record<LimitField, number | null | undefined>;
  const invalid = LIMIT_FIELDS.some(({ field }) => parsed[field] === undefined);

  const save = useMutation({
    mutationFn: () => adminRequest<TenantLimits>("PUT", `/tenants/${tenant.id}/limits`, parsed),
    onSuccess: onSaved,
  });

  const planHint = (field: LimitField) => {
    if (!plan) return t("saas.limits.noPlan");
    const value = plan[field];
    return value === null ? t("saas.limits.planUnlimited") : t("saas.limits.planValue", { value });
  };

  return (
    <form
      noValidate
      onSubmit={(event) => {
        event.preventDefault();
        if (!invalid) save.mutate();
      }}
    >
      <DialogContent>
        <FieldGrid>
          <Alert severity="info">{t("saas.limits.info")}</Alert>
          {save.isError && <ErrorState error={save.error} />}
          {LIMIT_FIELDS.map(({ field, resource }) => {
            const error = parsed[field] === undefined;
            return (
              <TextField
                key={field}
                name={field}
                label={t(`saas.resource.${resource}`)}
                value={values[field]}
                error={error}
                helperText={error ? t("saas.limits.min") : planHint(field)}
                slotProps={{ htmlInput: { inputMode: "numeric" } }}
                onChange={(event) => setValues({ ...values, [field]: event.target.value })}
              />
            );
          })}
        </FieldGrid>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>{t("common.cancel")}</Button>
        <Button type="submit" variant="contained" disabled={invalid || save.isPending}>
          {t("common.save")}
        </Button>
      </DialogActions>
    </form>
  );
}
