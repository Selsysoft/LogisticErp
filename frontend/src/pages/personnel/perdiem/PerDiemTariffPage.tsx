import {
  Alert,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogContentText,
  DialogTitle,
  MenuItem,
  Paper,
  Snackbar,
  Stack,
  TextField,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../../api/client";
import { formatDisplayDate } from "../../../components/DateField";
import { ErrorState } from "../../../components/ErrorState";
import { PageHeader } from "../../../components/PageHeader";
import {
  DataTable,
  formatAmount,
  FormDialog,
  QueryState,
  today,
  useCan,
} from "../../finance/common";
import {
  PER_DIEM_CURRENCIES,
  PerDiemTariff,
  TARIFFS_KEY,
  TariffKind,
  TariffScope,
} from "./perDiemApi";

const KINDS: TariffKind[] = ["DAILY", "TRIP"];
const SCOPES: TariffScope[] = ["DOMESTIC", "ABROAD"];

/**
 * Harcırah tarifesi (P8-F3, 9.2): tür (gün/sefer) x kapsam (yurt içi/dışı) x tutar x para birimi x
 * geçerlilik. Liste istemcide aranır ve süzülür (kayıt sayısı azdır); yazma PAYROLL_MANAGE ister.
 */
export function PerDiemTariffPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canManage = useCan("PAYROLL_MANAGE");
  const [search, setSearch] = useState("");
  const [kind, setKind] = useState("");
  const [scope, setScope] = useState("");
  const [editing, setEditing] = useState<PerDiemTariff | "new" | null>(null);
  const [removing, setRemoving] = useState<PerDiemTariff | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const list = useQuery({
    queryKey: TARIFFS_KEY,
    queryFn: () => apiGet<PerDiemTariff[]>("/personnel/per-diem-tariffs"),
  });
  const remove = useMutation({
    mutationFn: (row: PerDiemTariff) =>
      apiRequest<void>("DELETE", `/personnel/per-diem-tariffs/${row.id}`),
    onSuccess: () => {
      setRemoving(null);
      setNotice(t("perDiem.deleted"));
      void client.invalidateQueries({ queryKey: TARIFFS_KEY });
    },
  });

  const needle = search.trim().toLocaleLowerCase("tr");
  const rows = (list.data ?? []).filter((row) => {
    if (kind && row.kind !== kind) return false;
    if (scope && row.scope !== scope) return false;
    if (!needle) return true;
    const haystack = [
      t(`perDiem.kind.${row.kind}`),
      t(`perDiem.scope.${row.scope}`),
      row.currency,
      row.note ?? "",
    ]
      .join(" ")
      .toLocaleLowerCase("tr");
    return haystack.includes(needle);
  });
  const filtered = needle !== "" || kind !== "" || scope !== "";

  const edited = editing && editing !== "new" ? editing : null;
  const addButton = canManage ? (
    <Button variant="contained" onClick={() => setEditing("new")}>
      {t("perDiem.add")}
    </Button>
  ) : undefined;
  const rowName = (r: PerDiemTariff) =>
    `${t(`perDiem.kind.${r.kind}`)} ${t(`perDiem.scope.${r.scope}`)} ${r.currency}`;

  return (
    <>
      <PageHeader
        title={t("perDiem.title")}
        subtitle={t("perDiem.subtitle")}
        module={t("nav.personnel")}
        actions={addButton}
      />
      <Stack spacing={2}>
        <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
          <TextField
            id="harcirah-ara"
            size="small"
            label={t("perDiem.search")}
            helperText={t("perDiem.searchHint")}
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            sx={{ minWidth: { sm: 280 } }}
          />
          <TextField
            id="harcirah-tur"
            select
            size="small"
            label={t("perDiem.filters.kind")}
            value={kind}
            onChange={(event) => setKind(event.target.value)}
            sx={{ minWidth: 160 }}
          >
            <MenuItem value="">{t("perDiem.filters.all")}</MenuItem>
            {KINDS.map((value) => (
              <MenuItem key={value} value={value}>
                {t(`perDiem.kind.${value}`)}
              </MenuItem>
            ))}
          </TextField>
          <TextField
            id="harcirah-kapsam"
            select
            size="small"
            label={t("perDiem.filters.scope")}
            value={scope}
            onChange={(event) => setScope(event.target.value)}
            sx={{ minWidth: 160 }}
          >
            <MenuItem value="">{t("perDiem.filters.all")}</MenuItem>
            {SCOPES.map((value) => (
              <MenuItem key={value} value={value}>
                {t(`perDiem.scope.${value}`)}
              </MenuItem>
            ))}
          </TextField>
        </Stack>
        {!canManage && <Alert severity="info">{t("perDiem.readOnly")}</Alert>}
        <Paper sx={{ p: 0 }}>
          <QueryState isPending={list.isPending} error={list.error} />
          {list.data && (
            <DataTable
              rows={rows}
              rowKey={(row) => row.id}
              empty={{
                title: filtered ? t("perDiem.emptyFiltered") : t("perDiem.empty"),
                description: filtered ? undefined : t("perDiem.emptyHint"),
                action: filtered ? undefined : addButton,
              }}
              columns={[
                {
                  id: "kind",
                  header: t("perDiem.columns.kind"),
                  render: (r) => t(`perDiem.kind.${r.kind}`),
                },
                {
                  id: "scope",
                  header: t("perDiem.columns.scope"),
                  render: (r) => t(`perDiem.scope.${r.scope}`),
                },
                {
                  id: "amount",
                  header: t("perDiem.columns.amount"),
                  align: "right",
                  render: (r) => `${formatAmount(r.amount)} ${r.currency}`,
                },
                {
                  id: "validity",
                  header: t("perDiem.columns.validity"),
                  render: (r) =>
                    `${formatDisplayDate(r.validFrom)} – ${
                      r.validTo ? formatDisplayDate(r.validTo) : t("perDiem.openEnd")
                    }`,
                },
                { id: "note", header: t("perDiem.columns.note"), render: (r) => r.note ?? "—" },
                ...(canManage
                  ? [
                      {
                        id: "actions",
                        header: t("perDiem.columns.actions"),
                        render: (r: PerDiemTariff) => (
                          <Stack direction="row" spacing={1}>
                            <Button
                              size="small"
                              aria-label={`${t("perDiem.edit")} — ${rowName(r)}`}
                              onClick={() => setEditing(r)}
                            >
                              {t("perDiem.edit")}
                            </Button>
                            <Button
                              size="small"
                              color="error"
                              aria-label={`${t("perDiem.delete")} — ${rowName(r)}`}
                              onClick={() => setRemoving(r)}
                            >
                              {t("perDiem.delete")}
                            </Button>
                          </Stack>
                        ),
                      },
                    ]
                  : []),
              ]}
            />
          )}
        </Paper>
      </Stack>
      {editing && (
        <FormDialog
          title={edited ? t("perDiem.edit") : t("perDiem.add")}
          fields={[
            {
              name: "kind",
              label: t("perDiem.field.kind"),
              type: "select",
              required: true,
              options: KINDS.map((value) => ({ value, label: t(`perDiem.kind.${value}`) })),
              defaultValue: edited?.kind ?? "DAILY",
            },
            {
              name: "scope",
              label: t("perDiem.field.scope"),
              type: "select",
              required: true,
              options: SCOPES.map((value) => ({ value, label: t(`perDiem.scope.${value}`) })),
              defaultValue: edited?.scope ?? "DOMESTIC",
            },
            {
              name: "amount",
              label: t("perDiem.field.amount"),
              type: "amount",
              required: true,
              defaultValue: edited ? String(edited.amount).replace(".", ",") : "",
            },
            {
              name: "currency",
              label: t("perDiem.field.currency"),
              type: "select",
              required: true,
              options: PER_DIEM_CURRENCIES.map((value) => ({ value, label: value })),
              defaultValue: edited?.currency ?? "TRY",
            },
            {
              name: "validFrom",
              label: t("perDiem.field.validFrom"),
              type: "date",
              required: true,
              defaultValue: edited?.validFrom ?? today(),
            },
            {
              name: "validTo",
              label: t("perDiem.field.validTo"),
              type: "date",
              defaultValue: edited?.validTo ?? "",
            },
            { name: "note", label: t("perDiem.field.note"), defaultValue: edited?.note ?? "" },
          ]}
          onClose={() => setEditing(null)}
          onSubmit={(values) => {
            const body = {
              kind: values.kind,
              scope: values.scope,
              amount: Number(values.amount),
              currency: values.currency,
              validFrom: values.validFrom,
              validTo: values.validTo || null,
              note: values.note || null,
              companyId: edited?.companyId ?? null,
            };
            return edited
              ? apiRequest("PUT", `/personnel/per-diem-tariffs/${edited.id}`, body)
              : apiRequest("POST", "/personnel/per-diem-tariffs", body);
          }}
          onSaved={() => {
            setEditing(null);
            setNotice(t("perDiem.saved"));
            void client.invalidateQueries({ queryKey: TARIFFS_KEY });
          }}
        />
      )}
      <Dialog
        open={removing !== null}
        onClose={() => setRemoving(null)}
        aria-labelledby="harcirah-sil-baslik"
      >
        <DialogTitle id="harcirah-sil-baslik">{t("perDiem.deleteTitle")}</DialogTitle>
        <DialogContent>
          <DialogContentText>{t("perDiem.deleteText")}</DialogContentText>
          {remove.error && <ErrorState error={remove.error} />}
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={() => setRemoving(null)}>
            {t("common.cancel")}
          </Button>
          <Button
            type="button"
            color="error"
            variant="contained"
            disabled={remove.isPending}
            onClick={() => removing && remove.mutate(removing)}
          >
            {t("perDiem.delete")}
          </Button>
        </DialogActions>
      </Dialog>
      <Snackbar
        open={notice !== null}
        autoHideDuration={4000}
        onClose={() => setNotice(null)}
        message={notice ?? ""}
      />
    </>
  );
}
