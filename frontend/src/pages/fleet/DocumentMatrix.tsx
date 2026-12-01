import {
  Alert,
  Box,
  Chip,
  FormControlLabel,
  Paper,
  Stack,
  Switch,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { apiGet } from "../../api/client";
import { QueryState, SectionHeader, today } from "../finance/common";
import { ExportButtons } from "../../components/ExportButtons";
import { DOCUMENT_WARN_DAYS, VEHICLE_DOC_TYPES } from "./ResourceSections";
import { FleetSettings } from "./types";

interface CalendarRow {
  subjectId: string;
  subjectLabel: string;
  docType: string;
  expiresOn: string;
  daysLeft: number;
}

/** Takvimde hiç satırı olmayan araç (sunucu `includeEmpty=true`): "Yok" hücreleriyle görünür. */
interface EmptySubject {
  subjectId: string;
  label: string;
}

interface Calendar {
  rows: CalendarRow[];
  emptySubjects?: EmptySubject[];
  /** Paket 15 K3: listelenen dorseler; dorsenin zorunlu belge kümesi ayrıdır. */
  trailerIds?: string[];
}

/** Takvim ucu `to` boşsa yalnız 60 günü getirir; çizelge tüm geçerli belgeleri ister. */
const HORIZON_DAYS = 3650;

function horizon() {
  const date = new Date(`${today()}T00:00:00Z`);
  date.setUTCDate(date.getUTCDate() + HORIZON_DAYS);
  return date.toISOString().slice(0, 10);
}

type Cell = { kind: "missing" } | { kind: "none" } | { kind: "doc"; days: number };

/**
 * Araç belge takip çizelgesi (P11-F2, 7.12): satır araç, sütun belge türü, hücre kalan gün. Renkler
 * tema belirteçlerinden (success/warning/error); zorunlu olup belgesi olmayan hücre "Yok" (kırmızı).
 * Veri belge takvimi ucundan gelir (araç başına tür başına en geç bitişli belge).
 */
export function DocumentMatrix() {
  const { t } = useTranslation();
  const [search, setSearch] = useState("");
  const [onlyIssues, setOnlyIssues] = useState(false);
  const to = horizon();
  const calendar = useQuery({
    queryKey: ["fleet", "document-matrix", to],
    queryFn: () =>
      apiGet<Calendar>(`/reports/document-calendar?subjectType=VEHICLE&to=${to}&includeEmpty=true`),
  });
  const settings = useQuery({
    queryKey: ["fleet", "settings"],
    queryFn: () => apiGet<FleetSettings>("/fleet/settings"),
  });
  const required = new Set(settings.data?.requiredVehicleDocuments ?? []);
  const requiredTrailer = new Set(settings.data?.requiredTrailerDocuments ?? []);
  const trailers = new Set(calendar.data?.trailerIds ?? []);

  const byVehicle = new Map<string, { label: string; cells: Map<string, number> }>();
  (calendar.data?.rows ?? []).forEach((row) => {
    const entry = byVehicle.get(row.subjectId) ?? { label: row.subjectLabel, cells: new Map() };
    entry.cells.set(row.docType, row.daysLeft);
    byVehicle.set(row.subjectId, entry);
  });
  // Hiç belgesi olmayan araç da satırdır: zorunlu belgeler "Yok" görünür.
  (calendar.data?.emptySubjects ?? []).forEach((subject) => {
    if (!byVehicle.has(subject.subjectId)) {
      byVehicle.set(subject.subjectId, { label: subject.label, cells: new Map() });
    }
  });

  const cellOf = (id: string, cells: Map<string, number>, type: string): Cell => {
    const days = cells.get(type);
    if (days !== undefined) return { kind: "doc", days };
    const requiredSet = trailers.has(id) ? requiredTrailer : required;
    return { kind: requiredSet.has(type) ? "missing" : "none" };
  };
  const problem = (cell: Cell) =>
    cell.kind === "missing" || (cell.kind === "doc" && cell.days <= DOCUMENT_WARN_DAYS);

  const needle = search.trim().toLocaleLowerCase("tr");
  const rows = [...byVehicle.entries()]
    .map(([id, entry]) => ({
      id,
      label: entry.label,
      cells: VEHICLE_DOC_TYPES.map((type) => cellOf(id, entry.cells, type)),
    }))
    .filter((row) => !needle || row.label.toLocaleLowerCase("tr").includes(needle))
    .filter((row) => !onlyIssues || row.cells.some(problem))
    .sort((a, b) => a.label.localeCompare(b.label, "tr"));

  const renderCell = (cell: Cell, type: string) => {
    if (cell.kind === "none") {
      return (
        <Typography component="span" color="text.disabled">
          —
        </Typography>
      );
    }
    if (cell.kind === "missing") {
      return <Chip size="small" color="error" label={t("fleet.docMatrix.missing")} />;
    }
    const color = cell.days < 0 ? "error" : cell.days <= DOCUMENT_WARN_DAYS ? "warning" : "success";
    const label =
      cell.days < 0
        ? t("fleet.docMatrix.expired", { count: Math.abs(cell.days) })
        : t("fleet.docMatrix.left", { count: cell.days });
    return (
      <Chip
        size="small"
        color={color}
        label={label}
        aria-label={`${t(`fleet.docType.${type}`)}: ${label}`}
      />
    );
  };

  return (
    <Box>
      <SectionHeader title={t("fleet.docMatrix.title")}>
        <ExportButtons
          path="/reports/document-calendar/export"
          params={{
            subjectType: "VEHICLE",
            to,
            search: search.trim() || undefined,
            includeEmpty: "true",
            onlyIssues: onlyIssues ? "true" : undefined,
          }}
          fileBase="arac-belge-takibi"
          labelPrefix="fleet.docMatrix"
        />
      </SectionHeader>
      <Stack
        direction="row"
        spacing={2}
        useFlexGap
        sx={{ flexWrap: "wrap", alignItems: "center", mb: 2 }}
      >
        <TextField
          size="small"
          label={t("fleet.docMatrix.search")}
          value={search}
          onChange={(event) => setSearch(event.target.value)}
        />
        <FormControlLabel
          control={
            <Switch
              checked={onlyIssues}
              onChange={(event) => setOnlyIssues(event.target.checked)}
            />
          }
          label={t("fleet.docMatrix.onlyIssues")}
        />
      </Stack>
      <QueryState isPending={calendar.isPending} error={calendar.error} />
      {calendar.data && (
        <>
          <Typography variant="caption" color="text.secondary" component="p" sx={{ mb: 1 }}>
            {t("fleet.docMatrix.legend", { days: DOCUMENT_WARN_DAYS })}
          </Typography>
          {rows.length === 0 ? (
            <Alert severity="info">
              {t(byVehicle.size === 0 ? "fleet.docMatrix.empty" : "fleet.docMatrix.emptyFiltered")}
            </Alert>
          ) : (
            <TableContainer component={Paper} variant="outlined">
              <Table size="small" aria-label={t("fleet.docMatrix.tableLabel")}>
                <TableHead>
                  <TableRow>
                    <TableCell>{t("fleet.docMatrix.vehicle")}</TableCell>
                    {VEHICLE_DOC_TYPES.map((type) => (
                      <TableCell key={type}>
                        {t(`fleet.docType.${type}`)}
                        {required.has(type) ? ` (${t("fleet.docMatrix.required")})` : ""}
                      </TableCell>
                    ))}
                  </TableRow>
                </TableHead>
                <TableBody>
                  {rows.map((row) => (
                    <TableRow key={row.id} hover>
                      <TableCell component="th" scope="row">
                        <RouterLink to={`/fleet/vehicles/${row.id}`}>{row.label}</RouterLink>
                      </TableCell>
                      {row.cells.map((cell, index) => (
                        <TableCell key={VEHICLE_DOC_TYPES[index]}>
                          {renderCell(cell, VEHICLE_DOC_TYPES[index])}
                        </TableCell>
                      ))}
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TableContainer>
          )}
        </>
      )}
    </Box>
  );
}
