import { zodResolver } from "@hookform/resolvers/zod";
import {
  Box,
  Button,
  Checkbox,
  Dialog,
  DialogActions,
  DialogContent,
  DialogContentText,
  DialogTitle,
  MenuItem,
  Snackbar,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { z } from "zod";
import { apiGet, apiRequest } from "../../api/client";
import { useAuthStore } from "../../auth/authStore";
import { MODULE_ITEMS } from "../../components/AppShell";
import { EmptyState } from "../../components/EmptyState";
import { ErrorState } from "../../components/ErrorState";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import { PermissionInfo, Role } from "./types";
import { FieldGrid } from "../../components/FieldGrid";

const SEARCH_KEY = "ara";

/** Maaş izinleri (P5-B1): yalnız firma sahibi (PATRON) verebilir; sunucu 403 PROTECTED_PERMISSION döner. */
export const PROTECTED_PERMISSIONS: readonly string[] = ["PAYROLL_VIEW", "PAYROLL_MANAGE"];
const OWNER_ROLE = "PATRON";

/**
 * İzinleri modüle göre gruplar (sunucu sırası korunur) ve aramaya göre süzer; arama izin adında,
 * kodunda ve modül adında Türkçe büyük/küçük harf duyarsızdır. Boş grup çıkmaz.
 */
export function groupPermissions(
  permissions: readonly PermissionInfo[],
  labelOf: (permission: PermissionInfo) => string,
  moduleLabel: (module: string) => string,
  term: string,
): { module: string; permissions: PermissionInfo[] }[] {
  // Türkçe metin tr-TR ile, izin kodu (İngilizce, ör. FINANCE_VIEW) dil bağımsız küçültülür.
  const needle = term.trim();
  const trNeedle = needle.toLocaleLowerCase("tr-TR");
  const codeNeedle = needle.toLowerCase();
  const groups: { module: string; permissions: PermissionInfo[] }[] = [];
  for (const permission of permissions) {
    const text = `${labelOf(permission)} ${moduleLabel(permission.module)}`.toLocaleLowerCase(
      "tr-TR",
    );
    const matches =
      !needle || text.includes(trNeedle) || permission.code.toLowerCase().includes(codeNeedle);
    if (!matches) continue;
    let group = groups.find((item) => item.module === permission.module);
    if (!group) {
      group = { module: permission.module, permissions: [] };
      groups.push(group);
    }
    group.permissions.push(permission);
  }
  return groups;
}

/**
 * Satırlar izinler (modül başlıklarıyla gruplu), sütunlar roller. Kilitli olmayan rollerde değişiklik
 * hemen kaydedilir ve kısa bildirim çıkar. P4b-F5: izin sütunu yatay kaydırmada yapışkan, arama adreste.
 */
/** Yatay kaydırmada izin adı görünür kalsın (zemin, altından kayan hücreleri örter). */
const STICKY_COLUMN = {
  position: "sticky",
  left: 0,
  zIndex: 1,
  bgcolor: "background.paper",
  borderRight: 1,
  borderRightColor: "divider",
} as const;

export function RolesPage() {
  const { t, i18n } = useTranslation();
  const client = useQueryClient();
  const reloadMe = useAuthStore((state) => state.reloadMe);
  const isOwner = useAuthStore((state) => state.me?.roles.includes(OWNER_ROLE) ?? false);
  const [adding, setAdding] = useState(false);
  const [deleting, setDeleting] = useState<Role | null>(null);
  const [saved, setSaved] = useState(false);
  const [search] = useSearchParams();

  const roles = useQuery({ queryKey: ["roles"], queryFn: () => apiGet<Role[]>("/identity/roles") });
  const permissions = useQuery({
    queryKey: ["permissions"],
    queryFn: () => apiGet<PermissionInfo[]>("/identity/permissions"),
  });

  const moduleLabel = (module: string) =>
    i18n.exists(`roles.module.${module}`) ? t(`roles.module.${module}`) : module;
  const groups = groupPermissions(
    permissions.data ?? [],
    (permission) => t(`permissions.${permission.code}`),
    moduleLabel,
    search.get(SEARCH_KEY) ?? "",
  );

  const refresh = () => {
    void client.invalidateQueries({ queryKey: ["roles"] });
    void reloadMe();
  };

  const toggle = useMutation({
    mutationFn: ({ role, permission, on }: { role: Role; permission: string; on: boolean }) =>
      apiRequest("PUT", `/identity/roles/${role.id}`, {
        code: role.code,
        name: role.name,
        priority: role.priority,
        landingPath: role.landingPath,
        permissions: on
          ? [...role.permissions, permission]
          : role.permissions.filter((code) => code !== permission),
      }),
    onSuccess: () => {
      setSaved(true);
      refresh();
    },
  });
  const remove = useMutation({
    mutationFn: (id: string) => apiRequest("DELETE", `/identity/roles/${id}`),
    onSuccess: () => {
      setDeleting(null);
      refresh();
    },
  });

  return (
    <>
      <Stack
        direction="row"
        useFlexGap
        sx={{
          justifyContent: "space-between",
          alignItems: "center",
          flexWrap: "wrap",
          gap: 1,
          mb: 2,
        }}
      >
        <Typography id="roller-baslik" variant="h5" component="h1">
          {t("roles.title")}
        </Typography>
        <Stack direction="row" useFlexGap sx={{ alignItems: "center", flexWrap: "wrap", gap: 1 }}>
          <UrlSearchField id="izin-ara" urlKey={SEARCH_KEY} label={t("roles.search")} />
          <Button variant="contained" onClick={() => setAdding(true)}>
            {t("roles.add")}
          </Button>
        </Stack>
      </Stack>
      {roles.isError && <ErrorState error={roles.error} />}
      {permissions.isError && <ErrorState error={permissions.error} />}
      {toggle.isError && <ErrorState error={toggle.error} />}
      {(roles.isPending || permissions.isPending) && <Typography>{t("common.loading")}</Typography>}
      {roles.isSuccess && permissions.isSuccess && groups.length === 0 && (
        <EmptyState title={t("roles.noMatch")} dense />
      )}
      {roles.isSuccess && permissions.isSuccess && groups.length > 0 && (
        <TableContainer
          role="region"
          aria-labelledby="roller-baslik"
          tabIndex={0}
          sx={{ maxHeight: "calc(100vh - 200px)" }}
        >
          <Table size="small" stickyHeader aria-labelledby="roller-baslik">
            <TableHead>
              <TableRow>
                <TableCell sx={{ ...STICKY_COLUMN, zIndex: 3, minWidth: { xs: 140, sm: 200 } }}>
                  {t("roles.permission")}
                </TableCell>
                {roles.data.map((role) => (
                  <TableCell key={role.id} align="center" sx={{ minWidth: 110 }}>
                    <div>{role.name}</div>
                    {role.locked ? (
                      <Typography variant="caption" color="text.secondary">
                        {t("roles.locked")}
                      </Typography>
                    ) : (
                      <Button size="small" color="error" onClick={() => setDeleting(role)}>
                        {t("common.delete")}
                      </Button>
                    )}
                  </TableCell>
                ))}
              </TableRow>
            </TableHead>
            <TableBody>
              {groups.map((group) => [
                <TableRow key={`modul-${group.module}`}>
                  <TableCell
                    component="th"
                    scope="colgroup"
                    colSpan={roles.data.length + 1}
                    sx={{ bgcolor: "action.hover", fontWeight: 600, py: 0.75 }}
                  >
                    <Box component="span" sx={{ position: "sticky", left: 16 }}>
                      {moduleLabel(group.module)}
                    </Box>
                  </TableCell>
                </TableRow>,
                ...group.permissions.map((permission) => (
                  <TableRow key={permission.code} hover>
                    <TableCell component="th" scope="row" sx={STICKY_COLUMN}>
                      {t(`permissions.${permission.code}`)}
                      {!isOwner && PROTECTED_PERMISSIONS.includes(permission.code) && (
                        <Typography
                          id={`koruma-${permission.code}`}
                          variant="caption"
                          color="text.secondary"
                          component="div"
                        >
                          {t("roles.protectedHint")}
                        </Typography>
                      )}
                    </TableCell>
                    {roles.data.map((role) => (
                      <TableCell key={role.id} align="center">
                        <Checkbox
                          size="small"
                          checked={role.permissions.includes(permission.code)}
                          disabled={
                            role.locked ||
                            toggle.isPending ||
                            (!isOwner && PROTECTED_PERMISSIONS.includes(permission.code))
                          }
                          slotProps={{
                            input: {
                              "aria-label": `${role.name}: ${t(`permissions.${permission.code}`)}`,
                              "aria-describedby":
                                !isOwner && PROTECTED_PERMISSIONS.includes(permission.code)
                                  ? `koruma-${permission.code}`
                                  : undefined,
                            },
                          }}
                          onChange={(event) =>
                            toggle.mutate({
                              role,
                              permission: permission.code,
                              on: event.target.checked,
                            })
                          }
                        />
                      </TableCell>
                    ))}
                  </TableRow>
                )),
              ])}
            </TableBody>
          </Table>
        </TableContainer>
      )}

      <Snackbar
        open={saved}
        autoHideDuration={3000}
        onClose={() => setSaved(false)}
        message={t("roles.saved")}
        ContentProps={{ role: "status" }}
      />

      {adding && (
        <AddRoleDialog
          onClose={() => setAdding(false)}
          onSaved={() => {
            setAdding(false);
            refresh();
          }}
        />
      )}

      <Dialog open={!!deleting} onClose={() => setDeleting(null)}>
        <DialogTitle>{t("roles.deleteTitle")}</DialogTitle>
        <DialogContent>
          <DialogContentText>{t("roles.deleteBody", { name: deleting?.name })}</DialogContentText>
          {remove.isError && <ErrorState error={remove.error} />}
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setDeleting(null)}>{t("common.cancel")}</Button>
          <Button
            color="error"
            disabled={remove.isPending}
            onClick={() => deleting && remove.mutate(deleting.id)}
          >
            {t("common.delete")}
          </Button>
        </DialogActions>
      </Dialog>
    </>
  );
}

function AddRoleDialog({ onClose, onSaved }: { onClose: () => void; onSaved: () => void }) {
  const { t } = useTranslation();

  const schema = z.object({
    code: z.string().regex(/^[A-Z][A-Z0-9_]{1,48}$/, t("roles.codeHint")),
    name: z.string().min(1, t("common.required")),
    priority: z.coerce.number().int(),
    landingPath: z.string().min(1, t("common.required")),
  });
  // priority girdide metindir, doğrulamadan sonra sayıdır.
  type FormInput = z.input<typeof schema>;
  type FormValues = z.output<typeof schema>;

  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<FormInput, unknown, FormValues>({
    resolver: zodResolver(schema),
    defaultValues: { code: "", name: "", priority: 5, landingPath: "/dashboard" },
  });

  const save = useMutation({
    mutationFn: (values: FormValues) =>
      apiRequest("POST", "/identity/roles", { ...values, permissions: [] }),
    onSuccess: onSaved,
  });

  return (
    <Dialog open fullWidth maxWidth="xs" onClose={onClose}>
      <form noValidate onSubmit={handleSubmit((values) => save.mutate(values))}>
        <DialogTitle>{t("roles.add")}</DialogTitle>
        <DialogContent>
          <FieldGrid>
            {save.isError && <ErrorState error={save.error} />}
            <TextField
              label={t("roles.code")}
              error={!!errors.code}
              helperText={errors.code?.message ?? t("roles.codeHint")}
              {...register("code")}
            />
            <TextField
              label={t("roles.name")}
              error={!!errors.name}
              helperText={errors.name?.message}
              {...register("name")}
            />
            <TextField
              label={t("roles.priority")}
              type="number"
              error={!!errors.priority}
              helperText={errors.priority?.message ?? t("roles.priorityHint")}
              {...register("priority")}
            />
            <TextField
              select
              label={t("roles.landingPath")}
              defaultValue="/dashboard"
              {...register("landingPath")}
            >
              {MODULE_ITEMS.map((item) => (
                <MenuItem key={item.path} value={item.path}>
                  {t(item.label)}
                </MenuItem>
              ))}
            </TextField>
          </FieldGrid>
        </DialogContent>
        <DialogActions>
          <Button onClick={onClose}>{t("common.cancel")}</Button>
          <Button type="submit" variant="contained" disabled={save.isPending}>
            {t("common.save")}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}
