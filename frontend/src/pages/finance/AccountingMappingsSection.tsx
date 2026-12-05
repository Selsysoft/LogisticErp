import DeleteOutlineIcon from "@mui/icons-material/DeleteOutline";
import EditOutlinedIcon from "@mui/icons-material/EditOutlined";
import {
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  IconButton,
  MenuItem,
  TextField,
  Typography,
} from "@mui/material";
import { type FormEvent, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { ApiError } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import {
  type AccountingMapping,
  expenseKind,
  FIXED_KINDS,
  splitKind,
  useAccountingMappings,
  useCompanyChoice,
  useDeleteMapping,
  useSaveMapping,
} from "./accountingApi";
import { kindLabel } from "./accountingKinds";
import { DataTable, QueryState, SectionHeader, useCan } from "./common";
import { FieldGrid } from "../../components/FieldGrid";

const SEARCH_KEY = "esleme-ara";

/**
 * Muhasebe hesap eşlemesi (DA 13.1): şirket başına kaynak türü → hesap kodu. Sunucu uçları
 * FINANCE_MANAGE ister; yetkisiz kullanıcıya bölüm hiç çizilmez.
 */
export function AccountingMappingsSection() {
  const canManage = useCan("FINANCE_MANAGE");
  if (!canManage) return null;
  return <MappingsBody />;
}

function MappingsBody() {
  const { t } = useTranslation();
  const choice = useCompanyChoice();
  const mappings = useAccountingMappings(choice.companyId);
  const [search] = useSearchParams();
  const term = (search.get(SEARCH_KEY) ?? "").trim().toLocaleLowerCase("tr-TR");
  const [editing, setEditing] = useState<AccountingMapping | "new" | null>(null);
  const [removing, setRemoving] = useState<AccountingMapping | null>(null);
  const label = (kind: string) => kindLabel(t, kind);
  const shown = (mappings.data ?? []).filter(
    (row) =>
      !term ||
      `${row.sourceKind} ${label(row.sourceKind)} ${row.accountCode} ${row.accountName ?? ""}`
        .toLocaleLowerCase("tr-TR")
        .includes(term),
  );

  return (
    <Box id="muhasebe-esleme">
      <SectionHeader title={t("accounting.mappings.title")}>
        {choice.multi && (
          <TextField
            select
            size="small"
            id="esleme-sirket"
            label={t("accounting.mappings.company")}
            value={choice.companyId}
            onChange={(event) => choice.setCompanyId(event.target.value)}
            sx={{ minWidth: 180 }}
          >
            {choice.companies.map((company) => (
              <MenuItem key={company.id} value={company.id}>
                {company.shortName}
              </MenuItem>
            ))}
          </TextField>
        )}
        <UrlSearchField
          id="esleme-ara"
          urlKey={SEARCH_KEY}
          label={t("accounting.mappings.search")}
        />
        <Button variant="contained" onClick={() => setEditing("new")}>
          {t("accounting.mappings.add")}
        </Button>
      </SectionHeader>
      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        {t("accounting.mappings.hint")}
      </Typography>
      <QueryState
        isPending={mappings.isPending && choice.companyId !== ""}
        error={mappings.error}
      />
      {mappings.data && (
        <DataTable
          rows={shown}
          rowKey={(row) => row.id}
          empty={{
            title: t("accounting.mappings.empty"),
            description: t("accounting.mappings.emptyHint"),
          }}
          columns={[
            {
              id: "sourceKind",
              header: t("accounting.mappings.sourceKind"),
              render: (row) => label(row.sourceKind),
            },
            {
              id: "accountCode",
              header: t("accounting.mappings.accountCode"),
              render: (row) => row.accountCode,
            },
            {
              id: "accountName",
              header: t("accounting.mappings.accountName"),
              render: (row) => row.accountName ?? "",
            },
            {
              id: "actions",
              header: "",
              align: "right",
              render: (row) => (
                <>
                  <IconButton
                    size="small"
                    aria-label={t("accounting.mappings.edit", { kind: label(row.sourceKind) })}
                    onClick={() => setEditing(row)}
                  >
                    <EditOutlinedIcon fontSize="small" />
                  </IconButton>
                  <IconButton
                    size="small"
                    aria-label={t("accounting.mappings.remove", { kind: label(row.sourceKind) })}
                    onClick={() => setRemoving(row)}
                  >
                    <DeleteOutlineIcon fontSize="small" />
                  </IconButton>
                </>
              ),
            },
          ]}
        />
      )}
      {editing && (
        <MappingDialog
          companyId={choice.companyId}
          row={editing === "new" ? null : editing}
          onClose={() => setEditing(null)}
        />
      )}
      {removing && (
        <RemoveDialog
          companyId={choice.companyId}
          row={removing}
          onClose={() => setRemoving(null)}
        />
      )}
    </Box>
  );
}

/** Sunucunun 409 MAPPING_EXISTS yanıtını Türkçe ve yönlendirici iletiyle gösterir. */
function SaveError({ error }: { error: unknown }) {
  const { t } = useTranslation();
  if (error instanceof ApiError && error.body.code === "MAPPING_EXISTS") {
    return <ErrorState error={new Error(t("accounting.mappings.MAPPING_EXISTS"))} />;
  }
  return <ErrorState error={error} />;
}

function MappingDialog({
  companyId,
  row,
  onClose,
}: {
  companyId: string;
  row: AccountingMapping | null;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const titleId = useId();
  const save = useSaveMapping(companyId);
  const initial = splitKind(row?.sourceKind ?? "");
  const [kind, setKind] = useState(initial.select);
  const [expenseCode, setExpenseCode] = useState(initial.expenseCode);
  const [accountCode, setAccountCode] = useState(row?.accountCode ?? "");
  const [accountName, setAccountName] = useState(row?.accountName ?? "");
  const [touched, setTouched] = useState(false);
  const isExpense = kind === "EXPENSE";
  const kindMissing = kind === "";
  const codeMissing = accountCode.trim() === "";
  const expenseMissing = isExpense && expenseCode.trim() === "";

  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (kindMissing || codeMissing || expenseMissing) return;
    save.mutate(
      {
        id: row?.id,
        sourceKind: isExpense ? expenseKind(expenseCode) : kind,
        accountCode: accountCode.trim(),
        accountName: accountName.trim() || null,
      },
      { onSuccess: onClose },
    );
  };

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm" aria-labelledby={titleId}>
      <form onSubmit={submit} noValidate>
        <DialogTitle id={titleId}>
          {row ? t("accounting.mappings.editTitle") : t("accounting.mappings.addTitle")}
        </DialogTitle>
        <DialogContent>
          <FieldGrid>
            <TextField
              select
              required
              label={t("accounting.mappings.sourceKind")}
              value={kind}
              onChange={(event) => setKind(event.target.value)}
              error={touched && kindMissing}
              helperText={touched && kindMissing ? t("common.required") : undefined}
            >
              {FIXED_KINDS.map((value) => (
                <MenuItem key={value} value={value}>
                  {t(`accounting.kinds.${value}`)}
                </MenuItem>
              ))}
              <MenuItem value="EXPENSE">{t("accounting.kinds.EXPENSE")}</MenuItem>
            </TextField>
            {isExpense && (
              <TextField
                required
                label={t("accounting.mappings.expenseCode")}
                helperText={
                  touched && expenseMissing
                    ? t("common.required")
                    : t("accounting.mappings.expenseCodeHint")
                }
                error={touched && expenseMissing}
                value={expenseCode}
                onChange={(event) => setExpenseCode(event.target.value)}
                slotProps={{ htmlInput: { spellCheck: false } }}
              />
            )}
            <TextField
              required
              label={t("accounting.mappings.accountCode")}
              value={accountCode}
              onChange={(event) => setAccountCode(event.target.value)}
              error={touched && codeMissing}
              helperText={touched && codeMissing ? t("common.required") : undefined}
              slotProps={{ htmlInput: { maxLength: 30, spellCheck: false } }}
            />
            <TextField
              label={t("accounting.mappings.accountName")}
              value={accountName}
              onChange={(event) => setAccountName(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 150 } }}
            />
            {save.isError && <SaveError error={save.error} />}
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          <Button type="button" onClick={onClose}>
            {t("common.cancel")}
          </Button>
          <Button type="submit" variant="contained" disabled={save.isPending}>
            {t("common.save")}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}

function RemoveDialog({
  companyId,
  row,
  onClose,
}: {
  companyId: string;
  row: AccountingMapping;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const titleId = useId();
  const remove = useDeleteMapping(companyId);
  return (
    <Dialog open onClose={onClose} aria-labelledby={titleId}>
      <DialogTitle id={titleId}>{t("accounting.mappings.deleteTitle")}</DialogTitle>
      <DialogContent>
        <Typography>
          {t("accounting.mappings.deleteText", {
            kind: kindLabel(t, row.sourceKind),
            code: row.accountCode,
          })}
        </Typography>
        {remove.isError && <ErrorState error={remove.error} />}
      </DialogContent>
      <DialogActions>
        <Button type="button" onClick={onClose}>
          {t("common.cancel")}
        </Button>
        <Button
          color="error"
          variant="contained"
          disabled={remove.isPending}
          onClick={() => remove.mutate(row.id, { onSuccess: onClose })}
        >
          {t("common.delete")}
        </Button>
      </DialogActions>
    </Dialog>
  );
}
