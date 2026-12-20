import {
  Button,
  Checkbox,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControlLabel,
  IconButton,
  MenuItem,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Tooltip,
  Typography,
} from "@mui/material";
import DeleteOutlineIcon from "@mui/icons-material/DeleteOutline";
import EditOutlinedIcon from "@mui/icons-material/EditOutlined";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FormEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { ALL_EXPENSE_KINDS } from "./ExpenseDialog";

export interface FleetExpenseItem {
  id: string;
  name: string;
  expenseKind: string;
  assetTracked: boolean;
  assetCategory: string | null;
  active: boolean;
}

export function useFleetExpenseItems(activeOnly = false) {
  return useQuery({
    queryKey: ["fleet", "expense-items", activeOnly ? "active" : "all"],
    queryFn: () =>
      apiGet<FleetExpenseItem[]>(
        `/fleet/expense-items?activeOnly=${activeOnly ? "true" : "false"}`,
      ),
  });
}

/**
 * Tanımlı araç masraf kalemleri yönetimi ("Zimmetli ürün" bayrağıyla).
 * Eklenen kalemler "Gider ekle" menüsünde görünür; zimmetli ürünler araca otomatik zimmetlenir.
 */
export function FleetExpenseItemsDialog({ onClose }: { onClose: () => void }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const list = useFleetExpenseItems(false);
  const [editingId, setEditingId] = useState<string | null>(null);
  const [name, setName] = useState("");
  const [expenseKind, setExpenseKind] = useState("EQUIPMENT");
  const [assetTracked, setAssetTracked] = useState(true);
  const [assetCategory, setAssetCategory] = useState("Araç ekipmanı");

  const resetForm = () => {
    setEditingId(null);
    setName("");
    setExpenseKind("EQUIPMENT");
    setAssetTracked(true);
    setAssetCategory("Araç ekipmanı");
  };

  const invalidate = () => client.invalidateQueries({ queryKey: ["fleet", "expense-items"] });

  const save = useMutation({
    mutationFn: () => {
      const body = {
        name: name.trim(),
        expenseKind,
        assetTracked,
        assetCategory: assetTracked && assetCategory.trim() ? assetCategory.trim() : null,
        active: true,
      };
      return editingId
        ? apiRequest("PUT", `/fleet/expense-items/${editingId}`, body)
        : apiRequest("POST", "/fleet/expense-items", body);
    },
    onSuccess: () => {
      void invalidate();
      resetForm();
    },
  });

  const remove = useMutation({
    mutationFn: (id: string) => apiRequest("DELETE", `/fleet/expense-items/${id}`),
    onSuccess: () => void invalidate(),
  });

  const onSubmit = (event: FormEvent) => {
    event.preventDefault();
    if (!name.trim()) return;
    save.mutate();
  };

  const startEdit = (item: FleetExpenseItem) => {
    setEditingId(item.id);
    setName(item.name);
    setExpenseKind(item.expenseKind);
    setAssetTracked(item.assetTracked);
    setAssetCategory(item.assetCategory ?? "Araç ekipmanı");
  };

  return (
    <Dialog open onClose={onClose} maxWidth="md" fullWidth>
      <DialogTitle>{t("costs.expenseItems.title")}</DialogTitle>
      <DialogContent dividers>
        <Stack spacing={2.5}>
          <Typography variant="body2" color="text.secondary">
            {t("costs.expenseItems.help")}
          </Typography>
          <form onSubmit={onSubmit}>
            <Stack spacing={1.5}>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                <TextField
                  size="small"
                  required
                  fullWidth
                  label={t("costs.expenseItems.name")}
                  placeholder={t("costs.expenseItems.namePlaceholder")}
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                />
                <TextField
                  size="small"
                  select
                  label={t("fleet.field.kind")}
                  value={expenseKind}
                  onChange={(e) => setExpenseKind(e.target.value)}
                  sx={{ minWidth: 200 }}
                >
                  {ALL_EXPENSE_KINDS.map((k) => (
                    <MenuItem key={k} value={k}>
                      {t(`costs.expenseKind.${k}`)}
                    </MenuItem>
                  ))}
                </TextField>
              </Stack>
              <Stack
                direction={{ xs: "column", sm: "row" }}
                spacing={1.5}
                alignItems={{ sm: "center" }}
              >
                <FormControlLabel
                  control={
                    <Checkbox
                      checked={assetTracked}
                      onChange={(e) => setAssetTracked(e.target.checked)}
                    />
                  }
                  label={t("costs.expenseItems.assetTracked")}
                />
                {assetTracked && (
                  <TextField
                    size="small"
                    label={t("costs.expense.assetCategory")}
                    value={assetCategory}
                    onChange={(e) => setAssetCategory(e.target.value)}
                    sx={{ flex: 1 }}
                  />
                )}
                <Stack direction="row" spacing={1}>
                  {editingId && (
                    <Button variant="text" onClick={resetForm}>
                      {t("common.cancel")}
                    </Button>
                  )}
                  <Button
                    type="submit"
                    variant="contained"
                    disabled={save.isPending || !name.trim()}
                  >
                    {editingId ? t("common.save") : t("costs.expenseItems.add")}
                  </Button>
                </Stack>
              </Stack>
              {save.error && <ErrorState error={save.error} />}
            </Stack>
          </form>

          {list.error && <ErrorState error={list.error} />}
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>{t("costs.expenseItems.name")}</TableCell>
                <TableCell>{t("fleet.field.kind")}</TableCell>
                <TableCell>{t("costs.expenseItems.assetTrackedCol")}</TableCell>
                <TableCell>{t("costs.expense.assetCategory")}</TableCell>
                <TableCell align="right" />
              </TableRow>
            </TableHead>
            <TableBody>
              {(list.data ?? []).map((item) => (
                <TableRow key={item.id}>
                  <TableCell>{item.name}</TableCell>
                  <TableCell>
                    {t(`costs.expenseKind.${item.expenseKind}`, { defaultValue: item.expenseKind })}
                  </TableCell>
                  <TableCell>
                    {item.assetTracked ? (
                      <Chip
                        size="small"
                        color="info"
                        variant="outlined"
                        label={t("costs.expenseItems.assetTrackedBadge")}
                      />
                    ) : (
                      "—"
                    )}
                  </TableCell>
                  <TableCell>{item.assetCategory ?? "—"}</TableCell>
                  <TableCell align="right">
                    <Tooltip title={t("common.edit")}>
                      <IconButton
                        size="small"
                        aria-label={t("common.edit")}
                        onClick={() => startEdit(item)}
                      >
                        <EditOutlinedIcon fontSize="small" />
                      </IconButton>
                    </Tooltip>
                    <Tooltip title={t("common.delete")}>
                      <IconButton
                        size="small"
                        aria-label={t("common.delete")}
                        disabled={remove.isPending}
                        onClick={() => remove.mutate(item.id)}
                      >
                        <DeleteOutlineIcon fontSize="small" />
                      </IconButton>
                    </Tooltip>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>{t("common.a11y.close")}</Button>
      </DialogActions>
    </Dialog>
  );
}
