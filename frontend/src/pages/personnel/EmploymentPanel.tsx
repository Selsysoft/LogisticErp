import {
  Alert,
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  MenuItem,
  Stack,
  TextField,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useId, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
import { DateField } from "../../components/DateField";
import { ErrorState } from "../../components/ErrorState";
import { DataTable, QueryState, useBranches, useCan } from "../finance/common";
import { PersonnelEmployment } from "./types.employment";
import { FieldGrid } from "../../components/FieldGrid";

interface FormState {
  branchId: string;
  department: string;
  startDate: string;
  endDate: string;
  exitReason: string;
}

const EMPTY: FormState = {
  branchId: "",
  department: "",
  startDate: "",
  endDate: "",
  exitReason: "",
};

function formOf(row: PersonnelEmployment | null): FormState {
  return row
    ? {
        branchId: row.branchId,
        department: row.department ?? "",
        startDate: row.startDate,
        endDate: row.endDate ?? "",
        exitReason: row.exitReason ?? "",
      }
    : EMPTY;
}

const orNull = (value: string) => (value.trim() === "" ? null : value.trim());
const dateText = (iso: string | null) =>
  iso ? new Intl.DateTimeFormat("tr-TR").format(new Date(iso)) : "—";

function EmploymentDialog({
  personnelId,
  row,
  onClose,
}: {
  personnelId: string;
  row: PersonnelEmployment | null;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const branches = useBranches();
  const titleId = useId();
  const [form, setForm] = useState<FormState>(() => formOf(row));
  const [touched, setTouched] = useState(false);
  const branchRef = useRef<HTMLInputElement>(null);
  const set = <K extends keyof FormState>(key: K, value: FormState[K]) =>
    setForm((previous) => ({ ...previous, [key]: value }));
  const rangeError = form.endDate !== "" && form.startDate !== "" && form.endDate < form.startDate;
  const branchError = touched && form.branchId === "";
  const startError = touched && form.startDate === "";

  const save = useMutation({
    mutationFn: () => {
      const body = {
        branchId: form.branchId,
        department: orNull(form.department),
        startDate: form.startDate,
        endDate: form.endDate || null,
        exitReason: form.endDate ? orNull(form.exitReason) : null,
      };
      return row
        ? apiRequest<PersonnelEmployment>("PUT", `/personnel/employments/${row.id}`, body)
        : apiRequest<PersonnelEmployment>("POST", `/personnel/${personnelId}/employments`, body);
    },
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ["personnel", "employments", personnelId] });
      onClose();
    },
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (form.branchId === "") {
      branchRef.current?.focus();
      return;
    }
    if (form.startDate === "" || rangeError) return;
    save.mutate();
  };

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm" aria-labelledby={titleId}>
      <Box component="form" onSubmit={submit} noValidate>
        <DialogTitle id={titleId}>
          {t(row ? "personnelCard.employment.editTitle" : "personnelCard.employment.newTitle")}
        </DialogTitle>
        <DialogContent>
          <FieldGrid>
            {save.isError && <ErrorState error={save.error} />}
            <TextField
              select
              id="istihdam-isyeri"
              label={t("personnelCard.employment.branch")}
              value={form.branchId}
              required
              inputRef={branchRef}
              error={branchError}
              helperText={branchError ? t("personnelCard.field.required") : undefined}
              onChange={(event) => set("branchId", event.target.value)}
            >
              {(branches.data ?? []).map((branch) => (
                <MenuItem key={branch.id} value={branch.id}>
                  {branch.companyName} › {branch.name}
                </MenuItem>
              ))}
            </TextField>
            <TextField
              id="istihdam-bolum"
              label={t("personnelCard.employment.department")}
              value={form.department}
              onChange={(event) => set("department", event.target.value)}
              slotProps={{ htmlInput: { maxLength: 100 } }}
            />
            <DateField
              id="istihdam-baslangic"
              label={t("personnelCard.employment.startDate")}
              value={form.startDate}
              onChange={(value) => set("startDate", value)}
              required
              error={startError}
              fullWidth
            />
            <DateField
              id="istihdam-bitis"
              label={t("personnelCard.employment.endDate")}
              value={form.endDate}
              onChange={(value) => set("endDate", value)}
              error={rangeError}
              helperText={
                rangeError
                  ? t("personnelCard.employment.rangeError")
                  : t("personnelCard.employment.endHint")
              }
              fullWidth
            />
            {form.endDate !== "" && (
              <TextField
                id="istihdam-neden"
                label={t("personnelCard.employment.exitReason")}
                value={form.exitReason}
                onChange={(event) => set("exitReason", event.target.value)}
                slotProps={{ htmlInput: { maxLength: 200 } }}
              />
            )}
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("personnelCard.card.cancel")}
          </Button>
          <Button type="submit" variant="contained" loading={save.isPending}>
            {t("personnelCard.card.save")}
          </Button>
        </DialogActions>
      </Box>
    </Dialog>
  );
}

/** Personel kartı "İstihdam dönemleri" sekmesi (P11-F5, 9.13): liste, ekle, düzenle. */
export function EmploymentPanel({ personnelId }: { personnelId: string }) {
  const { t } = useTranslation();
  const canEdit = useCan("PERSONNEL_EDIT");
  const [editing, setEditing] = useState<PersonnelEmployment | "new" | null>(null);
  const list = useQuery({
    queryKey: ["personnel", "employments", personnelId],
    queryFn: () => apiGet<PersonnelEmployment[]>(`/personnel/${personnelId}/employments`),
  });
  const addButton = canEdit ? (
    <Button variant="contained" onClick={() => setEditing("new")}>
      {t("personnelCard.employment.add")}
    </Button>
  ) : undefined;
  return (
    <Stack spacing={2} sx={{ mt: 2 }}>
      {canEdit && <Box sx={{ alignSelf: "flex-end" }}>{addButton}</Box>}
      <QueryState isPending={list.isPending} error={list.error} />
      {list.data && (
        <DataTable
          rows={list.data}
          rowKey={(row) => row.id}
          empty={{
            title: t("personnelCard.employment.empty"),
            description: t("personnelCard.employment.emptyHint"),
          }}
          columns={[
            {
              id: "company",
              header: t("personnelCard.employment.company"),
              render: (r) => r.companyName,
            },
            {
              id: "branch",
              header: t("personnelCard.employment.branch"),
              render: (r) => r.branchName,
            },
            {
              id: "department",
              header: t("personnelCard.employment.department"),
              render: (r) => r.department ?? "—",
            },
            {
              id: "startDate",
              header: t("personnelCard.employment.startDate"),
              render: (r) => dateText(r.startDate),
            },
            {
              id: "endDate",
              header: t("personnelCard.employment.endDate"),
              render: (r) =>
                r.endDate ? dateText(r.endDate) : t("personnelCard.employment.ongoing"),
            },
            {
              id: "exitReason",
              header: t("personnelCard.employment.exitReason"),
              render: (r) => r.exitReason ?? "—",
            },
            {
              id: "actions",
              header: "",
              render: (r) =>
                canEdit ? (
                  <Button
                    size="small"
                    aria-label={t("personnelCard.employment.editLabel", {
                      branch: r.branchName,
                      date: dateText(r.startDate),
                    })}
                    onClick={() => setEditing(r)}
                  >
                    {t("personnelCard.employment.edit")}
                  </Button>
                ) : null,
            },
          ]}
        />
      )}
      {!canEdit && <Alert severity="info">{t("personnelCard.card.readOnly")}</Alert>}
      {editing && (
        <EmploymentDialog
          personnelId={personnelId}
          row={editing === "new" ? null : editing}
          onClose={() => setEditing(null)}
        />
      )}
    </Stack>
  );
}
