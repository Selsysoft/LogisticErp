import {
  Box,
  Chip,
  List,
  ListItemButton,
  ListItemText,
  Paper,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { apiGet } from "../../../api/client";
import { PageHeader } from "../../../components/PageHeader";
import { QueryState } from "../../finance/common";
import { VehiclePosition } from "../../integrations/types";
import { formatDateTime } from "../../operations/common";
import { FleetMap } from "./FleetMap";
import { SIGNAL_COLOR, SignalAge, signalAge } from "./mapConfig";

const M = "fleetMap";
const FOCUS = "arac";
const AGES: SignalAge[] = ["fresh", "recent", "stale"];
export const POSITIONS_KEY = ["integration", "gps", "positions"] as const;

/**
 * Filo haritası (DA-21b, 10.7): araçların son konumu OpenStreetMap üzerinde, 60 sn'de bir
 * yenilenir. Solda plakayla aranan araç listesi; seçilen araç haritada ortalanır (`?arac=`).
 */
export function FleetMapPage() {
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const [search, setSearch] = useState("");
  const [ages, setAges] = useState<SignalAge[]>([]);
  const focus = params.get(FOCUS);
  const positions = useQuery({
    queryKey: POSITIONS_KEY,
    queryFn: () => apiGet<VehiclePosition[]>("/integration/gps/positions"),
    refetchInterval: 60_000,
  });

  const needle = search.trim().toLocaleUpperCase("tr-TR").replace(/\s+/g, "");
  const rows = (positions.data ?? [])
    .filter(
      (p) =>
        needle === "" ||
        `${p.plate}${p.shipmentNumber ?? ""}`
          .toLocaleUpperCase("tr-TR")
          .replace(/\s+/g, "")
          .includes(needle),
    )
    .filter((p) => ages.length === 0 || ages.includes(signalAge(p.recordedAt)))
    .sort((a, b) => a.plate.localeCompare(b.plate, "tr"));
  const counts = AGES.map(
    (age) => (positions.data ?? []).filter((p) => signalAge(p.recordedAt) === age).length,
  );
  const select = (id: string) =>
    setParams((previous) => {
      const next = new URLSearchParams(previous);
      if (next.get(FOCUS) === id) next.delete(FOCUS);
      else next.set(FOCUS, id);
      return next;
    });
  const toggleAge = (age: SignalAge) =>
    setAges((current) =>
      current.includes(age) ? current.filter((a) => a !== age) : [...current, age],
    );

  return (
    <>
      <PageHeader title={t(`${M}.title`)} subtitle={t(`${M}.subtitle`)} module={t("nav.fleet")} />
      <QueryState isPending={positions.isPending} error={positions.error} />
      {positions.data && (
        <Stack direction={{ xs: "column", md: "row" }} spacing={2} sx={{ alignItems: "stretch" }}>
          <Paper variant="outlined" sx={{ width: { md: 300 }, flexShrink: 0, p: 1.5 }}>
            <Stack spacing={1.5}>
              <TextField
                size="small"
                label={t(`${M}.search`)}
                value={search}
                onChange={(event) => setSearch(event.target.value)}
              />
              <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: "wrap" }}>
                {AGES.map((age, i) => (
                  <Chip
                    key={age}
                    size="small"
                    label={`${t(`${M}.age.${age}`)} (${counts[i]})`}
                    variant={ages.includes(age) ? "filled" : "outlined"}
                    onClick={() => toggleAge(age)}
                    sx={{
                      borderColor: SIGNAL_COLOR[age],
                      ...(ages.includes(age) && { bgcolor: SIGNAL_COLOR[age], color: "#fff" }),
                    }}
                  />
                ))}
              </Stack>
              {rows.length === 0 ? (
                <Typography variant="body2" color="text.secondary">
                  {positions.data.length === 0 ? t(`${M}.empty`) : t(`${M}.emptyFiltered`)}
                </Typography>
              ) : (
                <List dense disablePadding sx={{ maxHeight: 460, overflowY: "auto" }}>
                  {rows.map((p) => (
                    <ListItemButton
                      key={p.vehicleId}
                      selected={focus === p.vehicleId}
                      onClick={() => select(p.vehicleId)}
                    >
                      <Box
                        component="span"
                        aria-hidden
                        sx={{
                          width: 10,
                          height: 10,
                          borderRadius: "50%",
                          mr: 1.5,
                          flexShrink: 0,
                          bgcolor: SIGNAL_COLOR[signalAge(p.recordedAt)],
                        }}
                      />
                      <ListItemText
                        primary={p.plate}
                        secondary={[
                          formatDateTime(p.recordedAt),
                          p.speedKmh != null ? `${Math.round(p.speedKmh)} km/sa` : null,
                          p.shipmentNumber,
                        ]
                          .filter(Boolean)
                          .join(" · ")}
                      />
                    </ListItemButton>
                  ))}
                </List>
              )}
            </Stack>
          </Paper>
          <Box sx={{ flex: 1, minWidth: 0 }} data-testid="filo-haritasi">
            <FleetMap positions={rows} focus={focus} />
          </Box>
        </Stack>
      )}
    </>
  );
}
