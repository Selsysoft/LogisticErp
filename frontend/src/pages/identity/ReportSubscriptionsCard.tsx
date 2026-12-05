import DeleteOutlineIcon from "@mui/icons-material/DeleteOutline";
import EditOutlinedIcon from "@mui/icons-material/EditOutlined";
import {
  Alert,
  Button,
  Card,
  CardContent,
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
  Switch,
  TextField,
  Typography,
} from "@mui/material";
import { type FormEvent, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { hasPermission, useAuthStore } from "../../auth/authStore";
import { activeCompanies } from "../../auth/companyStore";
import { EmptyState } from "../../components/EmptyState";
import { ErrorState } from "../../components/ErrorState";
import { useBranches } from "../finance/common";
import {
  type ReportSubscription,
  type ReportSubscriptionRequest,
  type SubscribableReport,
  type SubscriptionFrequency,
  useDeleteSubscription,
  useSaveSubscription,
  useSubscribableReports,
  useSubscriptions,
} from "./reportSubscriptionApi";
import { FieldGrid } from "../../components/FieldGrid";

const FREQUENCIES: SubscriptionFrequency[] = ["DAILY", "WEEKLY", "MONTHLY"];

/** Sunucu REPORT_VIEW ya da FINANCE_VIEW ister; izni olmayana kart hiç çizilmez. */
export function ReportSubscriptionsCard() {
  const me = useAuthStore((state) => state.me);
  if (!hasPermission(me, "REPORT_VIEW") && !hasPermission(me, "FINANCE_VIEW")) return null;
  return <SubscriptionsBody />;
}

function formatWhen(iso: string) {
  const date = new Date(iso);
  return `${date.toLocaleDateString("tr-TR")} ${date.toLocaleTimeString("tr-TR", { hour: "2-digit", minute: "2-digit" })}`;
}

function SubscriptionsBody() {
  const { t } = useTranslation();
  const list = useSubscriptions();
  const reports = useSubscribableReports(true);
  const [term, setTerm] = useState("");
  const [editing, setEditing] = useState<ReportSubscription | "new" | null>(null);
  const [removing, setRemoving] = useState<ReportSubscription | null>(null);
  const needle = term.trim().toLocaleLowerCase("tr-TR");
  const shown = (list.data ?? []).filter(
    (row) => !needle || row.reportTitle.toLocaleLowerCase("tr-TR").includes(needle),
  );

  return (
    <Card>
      <CardContent>
        <Stack spacing={2}>
          <Stack
            direction="row"
            useFlexGap
            sx={{ justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: 1 }}
          >
            <Typography variant="h6" component="h2">
              {t("reportSubscriptions.title")}
            </Typography>
            <Button variant="contained" onClick={() => setEditing("new")}>
              {t("reportSubscriptions.add")}
            </Button>
          </Stack>
          <Typography variant="body2" color="text.secondary">
            {t("reportSubscriptions.hint")}
          </Typography>
          {(list.data?.length ?? 0) > 0 && (
            <TextField
              size="small"
              label={t("reportSubscriptions.search")}
              value={term}
              onChange={(event) => setTerm(event.target.value)}
            />
          )}
          {list.error && <ErrorState error={list.error} />}
          {list.isSuccess && list.data.length === 0 && (
            <EmptyState
              dense
              title={t("reportSubscriptions.empty")}
              description={t("reportSubscriptions.emptyHint")}
            />
          )}
          {shown.map((row) => (
            <SubscriptionRow
              key={row.id}
              row={row}
              onEdit={() => setEditing(row)}
              onRemove={() => setRemoving(row)}
            />
          ))}
        </Stack>
        {editing && (
          <SubscriptionDialog
            row={editing === "new" ? null : editing}
            reports={reports.data ?? []}
            onClose={() => setEditing(null)}
          />
        )}
        {removing && <RemoveDialog row={removing} onClose={() => setRemoving(null)} />}
      </CardContent>
    </Card>
  );
}

function SubscriptionRow({
  row,
  onEdit,
  onRemove,
}: {
  row: ReportSubscription;
  onEdit: () => void;
  onRemove: () => void;
}) {
  const { t } = useTranslation();
  const when =
    row.frequency === "WEEKLY" && row.dayOfWeek
      ? `${t(`reportSubscriptions.days.${row.dayOfWeek}`)}, `
      : row.frequency === "MONTHLY" && row.dayOfMonth
        ? `${t("reportSubscriptions.dayN", { day: row.dayOfMonth })}, `
        : "";
  return (
    <Stack spacing={0.5} sx={{ borderTop: 1, borderColor: "divider", pt: 1 }}>
      <Stack direction="row" sx={{ alignItems: "center", justifyContent: "space-between" }}>
        <Typography sx={{ fontWeight: 600 }}>
          {row.reportTitle}
          {!row.active && (
            <Chip size="small" label={t("reportSubscriptions.inactive")} sx={{ ml: 1 }} />
          )}
        </Typography>
        <span>
          <IconButton
            size="small"
            aria-label={t("reportSubscriptions.edit", { title: row.reportTitle })}
            onClick={onEdit}
          >
            <EditOutlinedIcon fontSize="small" />
          </IconButton>
          <IconButton
            size="small"
            aria-label={t("reportSubscriptions.remove", { title: row.reportTitle })}
            onClick={onRemove}
          >
            <DeleteOutlineIcon fontSize="small" />
          </IconButton>
        </span>
      </Stack>
      <Typography variant="body2" color="text.secondary">
        {t(`reportSubscriptions.frequencies.${row.frequency}`)} · {when}
        {row.hour != null ? t("reportSubscriptions.at", { hour: row.hour }) : ""} ·{" "}
        {row.format.toUpperCase()}
      </Typography>
      <Typography variant="caption" color="text.secondary">
        {row.lastSentAt
          ? t("reportSubscriptions.lastSent", { when: formatWhen(row.lastSentAt) })
          : t("reportSubscriptions.neverSent")}
      </Typography>
      {row.deactivatedReason && (
        <Alert severity="warning">
          {t("reportSubscriptions.deactivated", { reason: row.deactivatedReason })}
        </Alert>
      )}
    </Stack>
  );
}

function inRange(value: string, min: number, max: number) {
  const n = Number(value);
  return value.trim() !== "" && Number.isInteger(n) && n >= min && n <= max;
}

function SubscriptionDialog({
  row,
  reports,
  onClose,
}: {
  row: ReportSubscription | null;
  reports: SubscribableReport[];
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const titleId = useId();
  const save = useSaveSubscription();
  const companies = activeCompanies(useAuthStore((state) => state.me?.companies));
  const branches = useBranches();
  const [reportKey, setReportKey] = useState(row?.reportKey ?? "");
  const [format, setFormat] = useState(row?.format ?? "xlsx");
  const [frequency, setFrequency] = useState<SubscriptionFrequency>(row?.frequency ?? "DAILY");
  const [dayOfWeek, setDayOfWeek] = useState(String(row?.dayOfWeek ?? 1));
  const [dayOfMonth, setDayOfMonth] = useState(String(row?.dayOfMonth ?? 1));
  const [hour, setHour] = useState(String(row?.hour ?? 8));
  const [companyId, setCompanyId] = useState(row?.params?.companyId ?? "");
  const [branchId, setBranchId] = useState(row?.params?.branchId ?? "");
  const [periodDays, setPeriodDays] = useState(
    row?.params?.periodDays != null ? String(row.params.periodDays) : "",
  );
  const [active, setActive] = useState(row?.active ?? true);
  const [touched, setTouched] = useState(false);
  // Düzenlenen rapor yetki değişimiyle listede yoksa başlığı yine seçenek olarak gösterilir.
  const options =
    row && !reports.some((report) => report.key === row.reportKey)
      ? [{ key: row.reportKey, title: row.reportTitle, periodic: true }, ...reports]
      : reports;
  const periodic = options.find((report) => report.key === reportKey)?.periodic ?? false;

  const reportBad = reportKey === "";
  const hourBad = !inRange(hour, 0, 23);
  const weekBad = frequency === "WEEKLY" && !inRange(dayOfWeek, 1, 7);
  const monthBad = frequency === "MONTHLY" && !inRange(dayOfMonth, 1, 31);
  const periodBad = periodic && periodDays.trim() !== "" && !inRange(periodDays, 1, 366);

  const submit = (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (reportBad || hourBad || weekBad || monthBad || periodBad) return;
    const body: ReportSubscriptionRequest = {
      reportKey,
      params: {
        ...(companyId ? { companyId } : {}),
        ...(branchId ? { branchId } : {}),
        ...(periodic && periodDays.trim() ? { periodDays: Number(periodDays) } : {}),
      },
      format,
      frequency,
      ...(frequency === "WEEKLY" ? { dayOfWeek: Number(dayOfWeek) } : {}),
      ...(frequency === "MONTHLY" ? { dayOfMonth: Number(dayOfMonth) } : {}),
      hour: Number(hour),
      active,
    };
    save.mutate({ id: row?.id, body }, { onSuccess: onClose });
  };

  const invalid = t("reportSubscriptions.invalid");

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm" aria-labelledby={titleId}>
      <form onSubmit={submit} noValidate>
        <DialogTitle id={titleId}>
          {row ? t("reportSubscriptions.editTitle") : t("reportSubscriptions.addTitle")}
        </DialogTitle>
        <DialogContent>
          <FieldGrid>
            <TextField
              select
              required
              label={t("reportSubscriptions.report")}
              value={reportKey}
              onChange={(event) => setReportKey(event.target.value)}
              error={touched && reportBad}
              helperText={
                touched && reportBad
                  ? t("reportSubscriptions.required")
                  : options.length === 0
                    ? t("reportSubscriptions.noReports")
                    : undefined
              }
            >
              {options.map((report) => (
                <MenuItem key={report.key} value={report.key}>
                  {report.title}
                </MenuItem>
              ))}
            </TextField>
            <FormControl>
              <FormLabel id={`${titleId}-format`}>{t("reportSubscriptions.format")}</FormLabel>
              <RadioGroup
                row
                aria-labelledby={`${titleId}-format`}
                value={format}
                onChange={(event) => setFormat(event.target.value)}
              >
                <FormControlLabel
                  value="xlsx"
                  control={<Radio />}
                  label={t("reportSubscriptions.formats.xlsx")}
                />
                <FormControlLabel
                  value="pdf"
                  control={<Radio />}
                  label={t("reportSubscriptions.formats.pdf")}
                />
              </RadioGroup>
            </FormControl>
            <FormControl>
              <FormLabel id={`${titleId}-frequency`}>
                {t("reportSubscriptions.frequency")}
              </FormLabel>
              <RadioGroup
                row
                aria-labelledby={`${titleId}-frequency`}
                value={frequency}
                onChange={(event) => setFrequency(event.target.value as SubscriptionFrequency)}
              >
                {FREQUENCIES.map((value) => (
                  <FormControlLabel
                    key={value}
                    value={value}
                    control={<Radio />}
                    label={t(`reportSubscriptions.frequencies.${value}`)}
                  />
                ))}
              </RadioGroup>
            </FormControl>
            {frequency === "WEEKLY" && (
              <TextField
                select
                label={t("reportSubscriptions.dayOfWeek")}
                value={dayOfWeek}
                onChange={(event) => setDayOfWeek(event.target.value)}
              >
                {[1, 2, 3, 4, 5, 6, 7].map((day) => (
                  <MenuItem key={day} value={String(day)}>
                    {t(`reportSubscriptions.days.${day}`)}
                  </MenuItem>
                ))}
              </TextField>
            )}
            {frequency === "MONTHLY" && (
              <TextField
                label={t("reportSubscriptions.dayOfMonth")}
                value={dayOfMonth}
                onChange={(event) => setDayOfMonth(event.target.value)}
                error={touched && monthBad}
                helperText={touched && monthBad ? invalid : undefined}
                slotProps={{ htmlInput: { inputMode: "numeric" } }}
              />
            )}
            <TextField
              label={t("reportSubscriptions.hour")}
              value={hour}
              onChange={(event) => setHour(event.target.value)}
              error={touched && hourBad}
              helperText={touched && hourBad ? invalid : undefined}
              slotProps={{ htmlInput: { inputMode: "numeric" } }}
            />
            {companies.length >= 2 && (
              <TextField
                select
                label={t("reportSubscriptions.company")}
                value={companyId}
                onChange={(event) => setCompanyId(event.target.value)}
              >
                {companies.map((company) => (
                  <MenuItem key={company.id} value={company.id}>
                    {company.shortName}
                  </MenuItem>
                ))}
              </TextField>
            )}
            {(branches.data?.length ?? 0) > 1 && (
              <TextField
                select
                label={t("reportSubscriptions.branch")}
                value={branchId}
                onChange={(event) => setBranchId(event.target.value)}
                slotProps={{ select: { displayEmpty: true } }}
              >
                <MenuItem value="">{t("reportSubscriptions.allBranches")}</MenuItem>
                {(branches.data ?? []).map((branch) => (
                  <MenuItem key={branch.id} value={branch.id}>
                    {branch.name}
                  </MenuItem>
                ))}
              </TextField>
            )}
            {periodic && (
              <TextField
                label={t("reportSubscriptions.periodDays")}
                value={periodDays}
                onChange={(event) => setPeriodDays(event.target.value)}
                error={touched && periodBad}
                helperText={touched && periodBad ? invalid : t("reportSubscriptions.periodHint")}
                slotProps={{ htmlInput: { inputMode: "numeric" } }}
              />
            )}
            <FormControlLabel
              control={
                <Switch checked={active} onChange={(event) => setActive(event.target.checked)} />
              }
              label={t("reportSubscriptions.active")}
            />
            {save.isError && <ErrorState error={save.error} />}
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

function RemoveDialog({ row, onClose }: { row: ReportSubscription; onClose: () => void }) {
  const { t } = useTranslation();
  const titleId = useId();
  const remove = useDeleteSubscription();
  return (
    <Dialog open onClose={onClose} aria-labelledby={titleId}>
      <DialogTitle id={titleId}>{t("reportSubscriptions.deleteTitle")}</DialogTitle>
      <DialogContent>
        <Typography>{t("reportSubscriptions.deleteText", { title: row.reportTitle })}</Typography>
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
