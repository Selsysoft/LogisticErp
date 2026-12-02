import CloseIcon from "@mui/icons-material/Close";
import {
  Alert,
  Box,
  Button,
  Drawer,
  IconButton,
  MenuItem,
  Stack,
  Tab,
  Tabs,
  TextField,
  Typography,
} from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FormEvent, KeyboardEvent, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
import { DateField } from "../../components/DateField";
import { ErrorState } from "../../components/ErrorState";
import { SIDE_DRAWER_PAPER_OFFSET } from "../../components/sideDrawer";
import { useBranches, useCan } from "../finance/common";
import { EmploymentPanel } from "./EmploymentPanel";
import { StandingDeductionPanel } from "./StandingDeductionPanel";
import { PERSONNEL_STATUSES, PersonnelPersonalData, PersonnelRow, PersonnelStatus } from "./types";

export const NEW_CARD = "new";
const TITLE_ID = "personel-cekmece-baslik";
type CardTab = "card" | "employment" | "standing";

interface FormState {
  fullName: string;
  position: string;
  branchId: string;
  hireDate: string;
  exitDate: string;
  status: PersonnelStatus;
  nationalId: string;
  iban: string;
  /** null = dokunulmadı (sunucuda değişmez). */
  address: string | null;
}

function initial(row: PersonnelRow | null): FormState {
  return {
    fullName: row?.fullName ?? "",
    position: row?.position ?? "",
    branchId: row?.branchId ?? "",
    hireDate: row?.hireDate ?? "",
    exitDate: row?.exitDate ?? "",
    status: row?.status ?? "ACTIVE",
    nationalId: row?.nationalIdMasked ?? "",
    iban: row?.ibanMasked ?? "",
    address: row ? null : "",
  };
}

function blankToNull(value: string) {
  return value.trim() === "" ? null : value.trim();
}

/** Kart formu: düzenleme izni yoksa alanlar salt okunur, T.C. no ve IBAN maskeli kalır. */
function PersonnelForm({
  row,
  onClose,
  onSaved,
}: {
  row: PersonnelRow | null;
  onClose: () => void;
  onSaved: (row: PersonnelRow) => void;
}) {
  const { t } = useTranslation();
  const canEdit = useCan("PERSONNEL_EDIT");
  const branches = useBranches();
  const [form, setForm] = useState<FormState>(() => initial(row));
  const [touched, setTouched] = useState<Record<string, boolean>>({});
  const [revealed, setRevealed] = useState(false);
  const [revealError, setRevealError] = useState(false);
  const nameRef = useRef<HTMLInputElement>(null);
  const branchRef = useRef<HTMLInputElement>(null);
  const set = <K extends keyof FormState>(key: K, value: FormState[K]) =>
    setForm((previous) => ({ ...previous, [key]: value }));
  const blur = (key: string) => setTouched((previous) => ({ ...previous, [key]: true }));
  const nameError = touched.fullName && form.fullName.trim() === "";
  const branchError = touched.branchId && form.branchId === "";
  const readOnly = !canEdit;

  const reveal = useMutation({
    mutationFn: () => apiGet<PersonnelPersonalData>(`/personnel/${row!.id}/personal-data`),
    onSuccess: (data) => {
      setRevealError(false);
      setRevealed(true);
      setForm((previous) => ({
        ...previous,
        nationalId: data.nationalId ?? "",
        iban: data.iban ?? "",
        address: data.address ?? "",
      }));
    },
    onError: () => setRevealError(true),
  });

  const save = useMutation({
    mutationFn: () => {
      const common = {
        fullName: form.fullName.trim(),
        position: blankToNull(form.position),
        branchId: form.branchId,
        hireDate: form.hireDate || null,
        nationalId: row ? form.nationalId : blankToNull(form.nationalId),
        iban: row ? form.iban : blankToNull(form.iban),
        address: row ? form.address : blankToNull(form.address ?? ""),
      };
      return row
        ? apiRequest<PersonnelRow>("PUT", `/personnel/${row.id}`, {
            ...common,
            exitDate: form.exitDate || null,
            status: form.status,
          })
        : apiRequest<PersonnelRow>("POST", "/personnel", common);
    },
    onSuccess: onSaved,
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched({ fullName: true, branchId: true });
    if (form.fullName.trim() === "") {
      nameRef.current?.focus();
      return;
    }
    if (form.branchId === "") {
      branchRef.current?.focus();
      return;
    }
    save.mutate();
  };

  const field = (name: string) => t(`personnelCard.field.${name}`);
  const revealButton = (name: "nationalId" | "iban") =>
    row && canEdit && !revealed ? (
      <Button
        type="button"
        size="small"
        loading={reveal.isPending}
        onClick={() => reveal.mutate()}
        aria-label={t("personnelCard.card.revealLabel", { field: field(name) })}
      >
        {t("personnelCard.card.reveal")}
      </Button>
    ) : null;

  return (
    <Box component="form" onSubmit={submit} noValidate sx={{ mt: 2 }}>
      <Stack spacing={2}>
        {readOnly && <Alert severity="info">{t("personnelCard.card.readOnly")}</Alert>}
        {revealed && (
          <Alert severity="warning" role="status">
            {t("personnelCard.card.revealed")}
          </Alert>
        )}
        {revealError && <Alert severity="error">{t("personnelCard.card.revealFailed")}</Alert>}
        {save.isError && <ErrorState error={save.error} />}
        <TextField
          id="personel-ad"
          label={field("fullName")}
          value={form.fullName}
          required
          inputRef={nameRef}
          error={!!nameError}
          helperText={nameError ? field("required") : undefined}
          onChange={(event) => set("fullName", event.target.value)}
          onBlur={() => blur("fullName")}
          slotProps={{ input: { readOnly } }}
        />
        <TextField
          id="personel-gorev"
          label={field("position")}
          value={form.position}
          onChange={(event) => set("position", event.target.value)}
          slotProps={{ input: { readOnly } }}
        />
        <TextField
          select
          id="personel-isyeri"
          label={field("branch")}
          value={form.branchId}
          required
          inputRef={branchRef}
          error={!!branchError}
          helperText={branchError ? field("required") : undefined}
          onChange={(event) => set("branchId", event.target.value)}
          onBlur={() => blur("branchId")}
          disabled={readOnly}
        >
          {(branches.data ?? []).map((branch) => (
            <MenuItem key={branch.id} value={branch.id}>
              {branch.companyName} › {branch.name}
            </MenuItem>
          ))}
        </TextField>
        <DateField
          id="personel-giris"
          label={field("hireDate")}
          value={form.hireDate}
          onChange={(value) => set("hireDate", value)}
          disabled={readOnly}
          fullWidth
        />
        {row && (
          <>
            <TextField
              select
              id="personel-durum"
              label={field("status")}
              value={form.status}
              onChange={(event) => set("status", event.target.value as PersonnelStatus)}
              disabled={readOnly}
            >
              {PERSONNEL_STATUSES.map((status) => (
                <MenuItem key={status} value={status}>
                  {t(`personnelCard.status.${status}`)}
                </MenuItem>
              ))}
            </TextField>
            <DateField
              id="personel-cikis"
              label={field("exitDate")}
              value={form.exitDate}
              onChange={(value) => set("exitDate", value)}
              disabled={readOnly}
              fullWidth
            />
          </>
        )}
        <Stack direction="row" spacing={1} sx={{ alignItems: "flex-start" }}>
          <TextField
            id="personel-tc"
            label={field("nationalId")}
            value={form.nationalId}
            fullWidth
            onChange={(event) => set("nationalId", event.target.value)}
            slotProps={{
              input: { readOnly },
              htmlInput: { inputMode: "numeric", spellCheck: false, autoComplete: "off" },
            }}
          />
          {revealButton("nationalId")}
        </Stack>
        <Stack direction="row" spacing={1} sx={{ alignItems: "flex-start" }}>
          <TextField
            id="personel-iban"
            label={field("iban")}
            value={form.iban}
            fullWidth
            onChange={(event) => set("iban", event.target.value)}
            slotProps={{
              input: { readOnly },
              htmlInput: { spellCheck: false, autoComplete: "off" },
            }}
          />
          {revealButton("iban")}
        </Stack>
        <TextField
          id="personel-adres"
          label={field("address")}
          value={form.address ?? ""}
          multiline
          minRows={2}
          helperText={row?.hasAddress && form.address === null ? field("addressSaved") : undefined}
          onChange={(event) => set("address", event.target.value)}
          slotProps={{ input: { readOnly } }}
        />
        <Stack direction="row" spacing={1} sx={{ justifyContent: "flex-end" }}>
          <Button type="button" onClick={onClose}>
            {t("personnelCard.card.cancel")}
          </Button>
          {canEdit && (
            <Button type="submit" variant="contained" loading={save.isPending}>
              {t("personnelCard.card.save")}
            </Button>
          )}
        </Stack>
      </Stack>
    </Box>
  );
}

/** Personel kartı sağ çekmecesi (kalıcı). `target`: kayıt kimliği, NEW_CARD (yeni kart) ya da null. */
export function PersonnelDrawer({
  target,
  onClose,
  onSaved,
}: {
  target: string | null;
  onClose: () => void;
  onSaved: (row: PersonnelRow) => void;
}) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const isNew = target === NEW_CARD;
  const detail = useQuery({
    queryKey: ["personnel", "detail", target],
    queryFn: () => apiGet<PersonnelRow>(`/personnel/${target}`),
    enabled: !!target && !isNew,
  });
  const ready = isNew || !!detail.data;
  const [tab, setTab] = useState<CardTab>("card");
  const [lastTarget, setLastTarget] = useState(target);
  if (lastTarget !== target) {
    setLastTarget(target);
    setTab("card");
  }
  return (
    <Drawer
      anchor="right"
      variant="persistent"
      open={!!target}
      slotProps={{
        paper: {
          sx: { width: { xs: "100%", md: 520 }, p: 2, boxShadow: 8, ...SIDE_DRAWER_PAPER_OFFSET },
          role: "region",
          "aria-labelledby": TITLE_ID,
          onKeyDown: (event: KeyboardEvent) => {
            if (event.key === "Escape") onClose();
          },
        },
      }}
    >
      {target && (
        <Box>
          <Stack direction="row" sx={{ alignItems: "center", justifyContent: "space-between" }}>
            <Typography id={TITLE_ID} variant="h6" component="h2">
              {isNew ? t("personnelCard.card.newTitle") : (detail.data?.fullName ?? "")}
            </Typography>
            <IconButton aria-label={t("personnelCard.card.close")} onClick={onClose}>
              <CloseIcon />
            </IconButton>
          </Stack>
          {detail.isError && <ErrorState error={detail.error} />}
          {ready && !isNew && (
            <Tabs
              value={tab}
              onChange={(_event, value: CardTab) => setTab(value)}
              aria-label={t("personnelCard.card.tabsLabel")}
              variant="scrollable"
              allowScrollButtonsMobile
              sx={{ mt: 1 }}
            >
              <Tab value="card" label={t("personnelCard.card.tabCard")} />
              <Tab value="employment" label={t("personnelCard.card.tabEmployment")} />
              <Tab value="standing" label={t("payroll.standing.tab")} />
            </Tabs>
          )}
          {ready && !isNew && tab === "employment" && <EmploymentPanel personnelId={target} />}
          {ready && !isNew && tab === "standing" && <StandingDeductionPanel personnelId={target} />}
          {ready && tab === "card" && (
            <PersonnelForm
              key={target}
              row={isNew ? null : (detail.data ?? null)}
              onClose={onClose}
              onSaved={(row) => {
                void client.invalidateQueries({ queryKey: ["personnel"] });
                onSaved(row);
              }}
            />
          )}
        </Box>
      )}
    </Drawer>
  );
}
