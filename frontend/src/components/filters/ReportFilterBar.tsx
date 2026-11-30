import BusinessIcon from "@mui/icons-material/Business";
import { Button, Chip, ListSubheader, Menu, MenuItem, Stack, TextField } from "@mui/material";
import { ReactNode, useCallback, useId, useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { useAuthStore } from "../../auth/authStore";
import { activeCompanies, useActiveCompanyId } from "../../auth/companyStore";
import { today as todayIso, useBranches, useMultiCompany } from "../../pages/finance/common";
import { DateField } from "../DateField";
import { defaultPeriod, matchPreset, PERIOD_PRESETS, presetRange } from "./reportPeriod";

/** URL'deki rapor süzgeci (P11-F1, R.2). `set` tek seferde birden çok anahtar yazar (null = sil). */
export interface ReportFilters {
  from: string;
  to: string;
  branchId: string;
  companyId: string;
  basis: string;
  today: string;
  get: (key: string, fallback?: string) => string;
  set: (patch: Record<string, string | null>) => void;
}

/**
 * Rapor süzgeç durumu URL'de (`useSearchParams`, geçmişe yazmaz): `from`/`to` yoksa bu ay,
 * `branchId`/`companyId` kapsam, `basis` tarih tabanı; rapora özel anahtarlar `get`/`set` ile.
 */
export function useReportFilters(
  options: { dateBasis?: string; today?: string } = {},
): ReportFilters {
  const [params, setParams] = useSearchParams();
  const today = options.today ?? todayIso();
  const period = defaultPeriod(today);
  const get = useCallback((key: string, fallback = "") => params.get(key) ?? fallback, [params]);
  const set = useCallback(
    (patch: Record<string, string | null>) =>
      setParams(
        (previous) => {
          const next = new URLSearchParams(previous);
          Object.entries(patch).forEach(([key, value]) => {
            if (value === null) {
              next.delete(key);
            } else {
              next.set(key, value);
            }
          });
          return next;
        },
        { replace: true },
      ),
    [setParams],
  );
  return {
    from: params.get("from") ?? period.from,
    to: params.get("to") ?? period.to,
    branchId: params.get("branchId") ?? "",
    companyId: params.get("companyId") ?? "",
    basis: params.get("basis") ?? options.dateBasis ?? "",
    today,
    get,
    set,
  };
}

/**
 * Ortak rapor süzgeç çubuğu (P11-F1, R.2): dönem çipleri + tarih alanları, isteğe bağlı tarih
 * tabanı, şirket/iş yeri kapsam menüsü ve rapora özel seçimler (`children`). Durum URL'dedir.
 * `scope`: "branch" iş yeri seçimi, "company" ayrıca şirketin tümü (yalnız `companyId` kabul eden
 * raporlar), "none" kapsam yok. ZTO finans ekranlarında kullanılmaz.
 */
export function ReportFilterBar({
  filters,
  period = true,
  scope = "branch",
  dateBases,
  onChange,
  children,
}: {
  filters: ReportFilters;
  period?: boolean;
  scope?: "branch" | "company" | "none";
  dateBases?: readonly string[];
  onChange?: () => void;
  children?: ReactNode;
}) {
  const { t } = useTranslation();
  const write = (patch: Record<string, string | null>) => {
    filters.set(patch);
    onChange?.();
  };
  const preset = matchPreset(filters.from, filters.to, filters.today);
  return (
    <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap", alignItems: "center" }}>
      {period && (
        <>
          <Stack
            direction="row"
            spacing={0.5}
            useFlexGap
            role="group"
            aria-label={t("reports.filterBar.periods")}
            sx={{ flexWrap: "wrap" }}
          >
            {PERIOD_PRESETS.map((value) => (
              <Chip
                key={value}
                label={t(`reports.period.${value}`)}
                color={preset === value ? "primary" : "default"}
                variant={preset === value ? "filled" : "outlined"}
                aria-pressed={preset === value}
                onClick={() => write(presetRange(value, filters.today))}
              />
            ))}
          </Stack>
          {/* P4b-F0: GG.AA.YYYY (tarayıcı dilinden bağımsız), değer ISO. */}
          <DateField
            size="small"
            label={t("finance.field.from")}
            value={filters.from}
            onChange={(value) => write({ from: value })}
          />
          <DateField
            size="small"
            label={t("finance.field.to")}
            value={filters.to}
            onChange={(value) => write({ to: value })}
          />
        </>
      )}
      {dateBases && dateBases.length > 0 && (
        <TextField
          size="small"
          select
          label={t("reports.filterBar.dateBasis")}
          value={dateBases.includes(filters.basis) ? filters.basis : dateBases[0]}
          onChange={(event) => write({ basis: event.target.value })}
          sx={{ minWidth: 160 }}
        >
          {dateBases.map((value) => (
            <MenuItem key={value} value={value}>
              {t(`reports.filterBar.basis.${value}`, { defaultValue: value })}
            </MenuItem>
          ))}
        </TextField>
      )}
      {scope !== "none" && (
        <ScopeMenu
          branchId={filters.branchId}
          companyId={scope === "company" ? filters.companyId : ""}
          allowCompany={scope === "company"}
          onSelect={(patch) => write(patch)}
        />
      )}
      {children}
    </Stack>
  );
}

function ScopeMenu({
  branchId,
  companyId,
  allowCompany,
  onSelect,
}: {
  branchId: string;
  companyId: string;
  allowCompany: boolean;
  onSelect: (patch: { branchId: string | null; companyId: string | null }) => void;
}) {
  const { t } = useTranslation();
  const menuId = useId();
  const [anchor, setAnchor] = useState<HTMLElement | null>(null);
  const branches = useBranches();
  const multiCompany = useMultiCompany();
  const activeCompanyId = useActiveCompanyId();
  const meCompanies = useAuthStore((state) => state.me?.companies);
  const companies = useMemo(() => activeCompanies(meCompanies), [meCompanies]);
  // Rapor süzgeci: aktif şirketin iş yerleri, pasifler dahil (geçmiş kayıtları vardır).
  const visible = useMemo(
    () =>
      (branches.data ?? []).filter(
        (branch) => !activeCompanyId || branch.companyId === activeCompanyId,
      ),
    [branches.data, activeCompanyId],
  );
  const groups = multiCompany
    ? companies
        .filter((company) => !activeCompanyId || company.id === activeCompanyId)
        .map((company) => ({
          id: company.id,
          name: company.shortName,
          branches: visible.filter((branch) => branch.companyId === company.id),
        }))
    : [{ id: "", name: "", branches: visible }];

  const branch = visible.find((item) => item.id === branchId);
  const company = companies.find((item) => item.id === companyId);
  const label = branch
    ? multiCompany && branch.companyName
      ? `${branch.companyName} › ${branch.name}`
      : branch.name
    : company
      ? company.shortName
      : t("reports.field.allBranches");
  const choose = (patch: { branchId: string | null; companyId: string | null }) => {
    setAnchor(null);
    onSelect(patch);
  };

  const items: ReactNode[] = [
    <MenuItem
      key="all"
      selected={!branchId && !companyId}
      onClick={() => choose({ branchId: null, companyId: null })}
    >
      {t("reports.field.allBranches")}
    </MenuItem>,
  ];
  groups.forEach((group) => {
    if (multiCompany) {
      items.push(
        allowCompany ? (
          <MenuItem
            key={`c-${group.id}`}
            selected={!branchId && companyId === group.id}
            onClick={() => choose({ branchId: null, companyId: group.id })}
          >
            {t("reports.filterBar.companyAll", { company: group.name })}
          </MenuItem>
        ) : (
          <ListSubheader key={`c-${group.id}`}>{group.name}</ListSubheader>
        ),
      );
    }
    group.branches.forEach((item) =>
      items.push(
        <MenuItem
          key={item.id}
          selected={item.id === branchId}
          sx={multiCompany ? { pl: 4 } : undefined}
          onClick={() => choose({ branchId: item.id, companyId: null })}
        >
          {item.name}
        </MenuItem>,
      ),
    );
  });

  return (
    <>
      <Button
        variant="outlined"
        startIcon={<BusinessIcon aria-hidden />}
        aria-haspopup="menu"
        aria-expanded={anchor ? "true" : "false"}
        aria-controls={anchor ? menuId : undefined}
        onClick={(event) => setAnchor(event.currentTarget)}
        sx={{ textTransform: "none" }}
      >
        {t("reports.filterBar.scope", { label })}
      </Button>
      <Menu
        id={menuId}
        anchorEl={anchor}
        open={!!anchor}
        onClose={() => setAnchor(null)}
        slotProps={{ list: { "aria-label": t("reports.filterBar.scopeMenu") } }}
      >
        {items}
      </Menu>
    </>
  );
}
