import { zodResolver } from "@hookform/resolvers/zod";
import MoreVertIcon from "@mui/icons-material/MoreVert";
import {
  Alert,
  Box,
  Button,
  Checkbox,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogContentText,
  DialogTitle,
  FormControl,
  FormControlLabel,
  FormGroup,
  FormHelperText,
  FormLabel,
  IconButton,
  ListItemText,
  Menu,
  MenuItem,
  Stack,
  Switch,
  Tab,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TablePagination,
  TableRow,
  Tabs,
  TextField,
  Tooltip,
  Typography,
} from "@mui/material";
import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Controller, useForm } from "react-hook-form";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { z } from "zod";
import { apiGet, apiRequest } from "../../api/client";
import { hasPermission, useAuthStore } from "../../auth/authStore";
import { EmptyState } from "../../components/EmptyState";
import { ErrorState } from "../../components/ErrorState";
import {
  CLIENT_LIMIT,
  ClientFacetAccessors,
  useClientFacets,
  useClientPaging,
} from "../../components/filters/clientFacets";
import { FacetFilterBar, FacetFilterConfig } from "../../components/filters/FacetFilterBar";
import { UrlSearchField } from "../../components/filters/UrlSearchField";
import { filterUrlKeys } from "../finance/listEmpty";
import { Page, Role, User } from "./types";
import { UserBranchScopeTab } from "./UserBranchScopeTab";
import { UserPasswordDialog } from "./UserPasswordDialog";
import { FieldGrid } from "../../components/FieldGrid";

type Editing = { mode: "invite" } | { mode: "edit"; user: User } | null;

/** Sunucudaki `Role.OWNER_CODE`; patronun şifresini yalnız patron tanımlar (DA 3.14). */
const OWNER_ROLE_CODE = "PATRON";
const STATUSES = ["ACTIVE", "INVITED", "DISABLED"] as const;
const SEARCH_KEY = "ara";

/** Dar ekranda (xs) gizlenen sütun (P4b-F5; iş yeri yetkisi kartta ve düzenlemede görünür). */
const WIDE_ONLY = { display: { xs: "none", sm: "table-cell" } } as const;
/** İşlemler sütunu yatay kaydırmada sağda sabit kalır. */
const STICKY_ACTIONS = {
  position: "sticky",
  right: 0,
  bgcolor: "background.paper",
  whiteSpace: "nowrap",
} as const;

const isOwner = (user: User) => user.roles.some((role) => role.code === OWNER_ROLE_CODE);

/**
 * Satır işlemlerinin pasiflik nedeni (çeviri anahtarı; null = kullanılabilir). Sunucu aynı kuralları
 * ayrıca denetler; burada yalnız menü öğesi pasifleşir ve nedeni yazılır.
 */
function userActionRules(user: User, meId: string | undefined, actorIsOwner: boolean) {
  const self = user.id === meId;
  let password: string | null = null;
  if (self) password = "users.reason.selfPassword";
  else if (user.status === "DISABLED") password = "users.reason.disabledUser";
  else if (isOwner(user) && !actorIsOwner) password = "users.reason.ownerOnly";
  return {
    password,
    toggle: self && user.status !== "DISABLED" ? "users.reason.selfDisable" : null,
    remove: self ? "users.reason.selfDelete" : null,
  };
}

/** Kullanıcı listesi süzgeci (P4-UI3, istemci modu): durum, rol, iş yeri yetkisi; arama istemcide. */
function useUserFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    chips: {
      field: "status",
      urlKey: "durum",
      apiParam: "status",
      label: t("users.filter.status"),
    },
    cards: [
      { field: "role", urlKey: "rol", apiParam: "role", label: t("users.filter.role") },
      { field: "scope", urlKey: "isyeri", apiParam: "scope", label: t("users.filter.scope") },
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

export function UsersPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const me = useAuthStore((state) => state.me);
  const canManage = hasPermission(me, "USER_MANAGE");
  const [editing, setEditing] = useState<Editing>(null);
  const [deleting, setDeleting] = useState<User | null>(null);
  const [passwordFor, setPasswordFor] = useState<User | null>(null);
  const [toggling, setToggling] = useState<User | null>(null);
  const [menu, setMenu] = useState<{ anchor: HTMLElement; user: User } | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  // Liste tek istekte (en çok 200) gelir; süzgeç, adetler ve arama istemcide (liste kalıbı).
  const users = useQuery({
    queryKey: ["users", "all"],
    queryFn: () => apiGet<Page<User>>(`/identity/users?page=0&size=${CLIENT_LIMIT}&sort=email`),
    placeholderData: keepPreviousData,
  });
  const roles = useQuery({
    queryKey: ["roles"],
    queryFn: () => apiGet<Role[]>("/identity/roles"),
  });

  const config = useUserFilter();
  const accessors: ClientFacetAccessors<User> = {
    fields: {
      status: {
        value: (u) => u.status,
        label: (v) => t(`users.statusValues.${v}`),
        options: STATUSES,
      },
      role: { value: (u) => u.roles.map((role) => role.name) },
      scope: {
        value: (u) => u.branchScope,
        label: (v) => (v === "LIMITED" ? t("users.scopeLimitedShort") : t("users.scopeAllShort")),
        options: ["ALL", "LIMITED"],
      },
    },
    text: { urlKey: SEARCH_KEY, of: (u) => `${u.fullName} ${u.email}` },
  };
  const filter = useClientFacets(users.data?.content, users.data?.totalElements, config, accessors);
  const [, setSearch] = useSearchParams();
  const clearFilters = () =>
    setSearch((previous) => {
      const next = new URLSearchParams(previous);
      filterUrlKeys(config).forEach((key) => next.delete(key));
      return next;
    });
  const noMatch = users.isSuccess && users.data.totalElements > 0 && filter.rows.length === 0;
  const paging = useClientPaging(filter.rows, filter.filterKey);
  const actorIsOwner = (users.data?.content ?? []).some(
    (user) => user.id === me?.id && isOwner(user),
  );

  const refresh = () => client.invalidateQueries({ queryKey: ["users"] });

  const resend = useMutation({
    mutationFn: (id: string) => apiRequest("POST", `/identity/users/${id}/resend-invite`),
    onSuccess: () => setNotice(t("users.resent")),
  });
  const remove = useMutation({
    mutationFn: (id: string) => apiRequest("DELETE", `/identity/users/${id}`),
    onSuccess: () => {
      setDeleting(null);
      void refresh();
    },
  });
  // Devre dışı/etkin: mevcut güncelleme ucu; sunucu oturumları düşürür ve denetim olayı yazar.
  const toggle = useMutation({
    mutationFn: (user: User) =>
      apiRequest("PUT", `/identity/users/${user.id}`, {
        fullName: user.fullName,
        roleIds: user.roles.map((role) => role.id),
        enabled: user.status === "DISABLED",
      }),
    onSuccess: (_, user) => {
      setToggling(null);
      setNotice(t(user.status === "DISABLED" ? "users.enabledDone" : "users.disabledDone"));
      void refresh();
    },
  });

  const menuRules = menu ? userActionRules(menu.user, me?.id, actorIsOwner) : null;
  const pick = (action: (user: User) => void) => () => {
    if (menu) action(menu.user);
    setMenu(null);
  };
  const enabling = toggling?.status === "DISABLED";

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
        <Typography variant="h5" component="h1">
          {t("users.title")}
        </Typography>
        <Stack direction="row" useFlexGap sx={{ alignItems: "center", flexWrap: "wrap", gap: 1 }}>
          <UrlSearchField id="kullanici-ara" urlKey={SEARCH_KEY} label={t("users.filter.search")} />
          {canManage && (
            <Button variant="contained" onClick={() => setEditing({ mode: "invite" })}>
              {t("users.invite")}
            </Button>
          )}
        </Stack>
      </Stack>
      {notice && (
        <Alert severity="success" onClose={() => setNotice(null)} sx={{ mb: 2 }}>
          {notice}
        </Alert>
      )}
      <FacetFilterBar id="kullanici-suzgec" config={config} client={filter.state} />
      {users.isError && <ErrorState error={users.error} />}
      {resend.isError && <ErrorState error={resend.error} />}
      {users.isSuccess && users.data.totalElements === 0 && <EmptyState title={t("users.empty")} />}
      {users.isPending && <Typography>{t("common.loading")}</Typography>}
      {noMatch && (
        <EmptyState
          title={t("users.noMatch")}
          action={
            <Button variant="outlined" onClick={clearFilters}>
              {t("users.clearFilters")}
            </Button>
          }
        />
      )}
      {users.isSuccess && users.data.totalElements > 0 && !noMatch && (
        <TableContainer>
          <Table size="small" sx={{ "& th": { whiteSpace: "nowrap" } }}>
            <TableHead>
              <TableRow>
                <TableCell>{t("users.fullName")}</TableCell>
                <TableCell>{t("users.email")}</TableCell>
                <TableCell>{t("users.roles")}</TableCell>
                <TableCell>{t("users.status")}</TableCell>
                <TableCell sx={WIDE_ONLY}>{t("users.scopeColumn")}</TableCell>
                {canManage && (
                  <TableCell align="right" sx={STICKY_ACTIONS}>
                    {t("common.actions")}
                  </TableCell>
                )}
              </TableRow>
            </TableHead>
            <TableBody>
              {paging.pageRows.map((user) => (
                <TableRow key={user.id}>
                  <TableCell>{user.fullName}</TableCell>
                  <TableCell sx={{ overflowWrap: "anywhere" }}>
                    {user.email}
                    {user.mailIssue && (
                      <Tooltip
                        title={[t("users.mailIssueHint"), user.mailIssue.detail]
                          .filter(Boolean)
                          .join(" ")}
                      >
                        <Chip
                          label={t(`users.mailIssue.${user.mailIssue.type}`)}
                          color="warning"
                          size="small"
                          sx={{ ml: 1 }}
                        />
                      </Tooltip>
                    )}
                  </TableCell>
                  <TableCell>
                    <Box sx={{ display: "flex", flexWrap: "wrap", gap: 0.5 }}>
                      {user.roles.map((role) => (
                        <Chip key={role.id} label={role.name} size="small" />
                      ))}
                    </Box>
                  </TableCell>
                  <TableCell>
                    {t(`users.statusValues.${user.status}`)}
                    {user.mustChangePassword && (
                      <Chip
                        label={t("users.mustChange")}
                        color="info"
                        size="small"
                        sx={{ ml: 1 }}
                      />
                    )}
                  </TableCell>
                  <TableCell sx={WIDE_ONLY}>
                    {user.branchScope === "LIMITED"
                      ? t("users.scopeLimitedShort")
                      : t("users.scopeAllShort")}
                  </TableCell>
                  {canManage && (
                    <TableCell align="right" sx={STICKY_ACTIONS}>
                      {user.status === "INVITED" && (
                        <Button size="small" onClick={() => resend.mutate(user.id)}>
                          {t("users.resend")}
                        </Button>
                      )}
                      <Button size="small" onClick={() => setEditing({ mode: "edit", user })}>
                        {t("common.edit")}
                      </Button>
                      <IconButton
                        size="small"
                        aria-label={t("users.moreActions")}
                        aria-haspopup="menu"
                        onClick={(event) => setMenu({ anchor: event.currentTarget, user })}
                      >
                        <MoreVertIcon fontSize="small" />
                      </IconButton>
                    </TableCell>
                  )}
                </TableRow>
              ))}
            </TableBody>
          </Table>
          <TablePagination
            component="div"
            count={paging.pagination.count}
            page={paging.pagination.page}
            rowsPerPage={paging.pagination.size}
            rowsPerPageOptions={[20, 50, 100]}
            onPageChange={(_, next) => paging.pagination.onPage(next)}
            onRowsPerPageChange={(event) => paging.pagination.onSize(Number(event.target.value))}
          />
        </TableContainer>
      )}

      <Menu anchorEl={menu?.anchor} open={!!menu} onClose={() => setMenu(null)}>
        {menu &&
          menuRules && [
            <MenuItem key="password" disabled={!!menuRules.password} onClick={pick(setPasswordFor)}>
              <ListItemText
                primary={t("users.setPassword")}
                secondary={menuRules.password ? t(menuRules.password) : undefined}
              />
            </MenuItem>,
            <MenuItem key="toggle" disabled={!!menuRules.toggle} onClick={pick(setToggling)}>
              <ListItemText
                primary={t(menu.user.status === "DISABLED" ? "users.enable" : "users.disable")}
                secondary={menuRules.toggle ? t(menuRules.toggle) : undefined}
              />
            </MenuItem>,
            <MenuItem key="delete" disabled={!!menuRules.remove} onClick={pick(setDeleting)}>
              <ListItemText
                primary={t("common.delete")}
                secondary={menuRules.remove ? t(menuRules.remove) : undefined}
              />
            </MenuItem>,
          ]}
      </Menu>

      {editing && (
        <UserDialog
          key={editing.mode === "edit" ? editing.user.id : "invite"}
          editing={editing}
          roles={roles.data ?? []}
          canManageScope={canManage}
          isSelf={editing.mode === "edit" && editing.user.id === me?.id}
          onClose={() => setEditing(null)}
          onSaved={(message) => {
            setEditing(null);
            setNotice(message);
            void refresh();
          }}
        />
      )}

      {passwordFor && (
        <UserPasswordDialog
          user={passwordFor}
          onClose={() => setPasswordFor(null)}
          onSaved={() => {
            setPasswordFor(null);
            setNotice(t("users.passwordSet"));
            void refresh();
          }}
        />
      )}

      <Dialog open={!!toggling} onClose={() => setToggling(null)}>
        <DialogTitle>{t(enabling ? "users.enableTitle" : "users.disableTitle")}</DialogTitle>
        <DialogContent>
          <DialogContentText>
            {t(enabling ? "users.enableBody" : "users.disableBody", { email: toggling?.email })}
          </DialogContentText>
          {toggle.isError && <ErrorState error={toggle.error} />}
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setToggling(null)}>{t("common.cancel")}</Button>
          <Button
            color={enabling ? "primary" : "error"}
            variant="contained"
            disabled={toggle.isPending}
            onClick={() => toggling && toggle.mutate(toggling)}
          >
            {t(enabling ? "users.enable" : "users.disable")}
          </Button>
        </DialogActions>
      </Dialog>

      <Dialog open={!!deleting} onClose={() => setDeleting(null)}>
        <DialogTitle>{t("users.deleteTitle")}</DialogTitle>
        <DialogContent>
          <DialogContentText>{t("users.deleteBody", { email: deleting?.email })}</DialogContentText>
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

function UserDialog({
  editing,
  roles,
  canManageScope,
  isSelf,
  onClose,
  onSaved,
}: {
  editing: NonNullable<Editing>;
  roles: Role[];
  canManageScope: boolean;
  /** Kendi hesabında "Hesap etkin" pasif: sunucu 422 SELF_DISABLE_NOT_ALLOWED döner (DA 3.14). */
  isSelf: boolean;
  onClose: () => void;
  onSaved: (message: string | null) => void;
}) {
  const { t } = useTranslation();
  const user = editing.mode === "edit" ? editing.user : null;
  // Düzenlemede iki sekme (12.1a §6.13); her sekme kendi düğmelerini çizer, ekranda tek "Kaydet".
  const [tab, setTab] = useState<"general" | "branchScope">("general");
  const showTabs = !!user && canManageScope;

  const schema = z.object({
    email: user ? z.string() : z.string().email(t("common.invalidEmail")),
    fullName: z.string().min(1, t("common.required")),
    roleIds: z.array(z.string()).min(1, t("users.selectRole")),
    enabled: z.boolean(),
    userCode: z.string().regex(/^[A-Za-z0-9._-]{0,30}$/, t("users.userCodeInvalid")),
    mobilePhone: z.string().max(30, t("users.mobilePhoneInvalid")),
  });
  type FormValues = z.infer<typeof schema>;

  const {
    register,
    control,
    handleSubmit,
    formState: { errors },
  } = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      email: user?.email ?? "",
      fullName: user?.fullName ?? "",
      roleIds: user?.roles.map((role) => role.id) ?? [],
      enabled: user ? user.status !== "DISABLED" : true,
      userCode: user?.userCode ?? "",
      mobilePhone: user?.mobilePhone ?? "",
    },
  });

  const save = useMutation({
    mutationFn: (values: FormValues) =>
      user
        ? apiRequest("PUT", `/identity/users/${user.id}`, {
            fullName: values.fullName,
            roleIds: values.roleIds,
            enabled: values.enabled,
            userCode: values.userCode.trim(),
            mobilePhone: values.mobilePhone.trim(),
          })
        : apiRequest("POST", "/identity/users", {
            email: values.email,
            fullName: values.fullName,
            roleIds: values.roleIds,
            userCode: values.userCode.trim() || null,
            mobilePhone: values.mobilePhone.trim() || null,
          }),
    onSuccess: () => onSaved(user ? null : t("users.invited")),
  });

  return (
    <Dialog open fullWidth maxWidth="sm" onClose={onClose}>
      <DialogTitle>{user ? t("users.edit") : t("users.invite")}</DialogTitle>
      {showTabs && (
        <Tabs
          value={tab}
          onChange={(_, next: "general" | "branchScope") => setTab(next)}
          sx={{ px: 3, borderBottom: 1, borderColor: "divider" }}
        >
          <Tab value="general" label={t("users.tabGeneral")} />
          <Tab value="branchScope" label={t("users.tabBranchScope")} />
        </Tabs>
      )}
      {showTabs && tab === "branchScope" && user ? (
        <UserBranchScopeTab userId={user.id} onClose={onClose} />
      ) : (
        <form noValidate onSubmit={handleSubmit((values) => save.mutate(values))}>
          <DialogContent>
            <FieldGrid>
              {save.isError && <ErrorState error={save.error} />}
              <TextField
                label={t("users.email")}
                type="email"
                disabled={!!user}
                error={!!errors.email}
                helperText={errors.email?.message}
                {...register("email")}
              />
              <TextField
                label={t("users.fullName")}
                error={!!errors.fullName}
                helperText={errors.fullName?.message}
                {...register("fullName")}
              />
              <TextField
                label={t("users.userCode")}
                helperText={errors.userCode?.message ?? t("users.userCodeHint")}
                error={!!errors.userCode}
                slotProps={{ htmlInput: { spellCheck: false, autoCapitalize: "characters" } }}
                {...register("userCode")}
              />
              <TextField
                label={t("users.mobilePhone")}
                type="tel"
                helperText={errors.mobilePhone?.message}
                error={!!errors.mobilePhone}
                {...register("mobilePhone")}
              />
              <Controller
                name="roleIds"
                control={control}
                render={({ field }) => (
                  <FormControl error={!!errors.roleIds} component="fieldset">
                    <FormLabel component="legend">{t("users.roles")}</FormLabel>
                    <FormGroup>
                      {roles.map((role) => (
                        <FormControlLabel
                          key={role.id}
                          label={role.name}
                          control={
                            <Checkbox
                              checked={field.value.includes(role.id)}
                              onChange={(event) =>
                                field.onChange(
                                  event.target.checked
                                    ? [...field.value, role.id]
                                    : field.value.filter((id) => id !== role.id),
                                )
                              }
                            />
                          }
                        />
                      ))}
                    </FormGroup>
                    {errors.roleIds && <FormHelperText>{errors.roleIds.message}</FormHelperText>}
                  </FormControl>
                )}
              />
              {user && (
                <Controller
                  name="enabled"
                  control={control}
                  render={({ field }) => (
                    <Box>
                      <FormControlLabel
                        label={t("users.enabled")}
                        disabled={isSelf && field.value}
                        control={
                          <Switch
                            checked={field.value}
                            onChange={(event) => field.onChange(event.target.checked)}
                          />
                        }
                      />
                      {isSelf && field.value && (
                        <FormHelperText>{t("users.reason.selfDisable")}</FormHelperText>
                      )}
                    </Box>
                  )}
                />
              )}
            </FieldGrid>
          </DialogContent>
          <DialogActions>
            <Button onClick={onClose}>{t("common.cancel")}</Button>
            <Button type="submit" variant="contained" disabled={save.isPending}>
              {t("common.save")}
            </Button>
          </DialogActions>
        </form>
      )}
    </Dialog>
  );
}
