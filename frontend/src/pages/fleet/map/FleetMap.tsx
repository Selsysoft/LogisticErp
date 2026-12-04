import "leaflet/dist/leaflet.css";
import { Link } from "@mui/material";
import { LatLngBoundsExpression } from "leaflet";
import { useEffect } from "react";
import { useTranslation } from "react-i18next";
import { CircleMarker, MapContainer, Popup, TileLayer, Tooltip, useMap } from "react-leaflet";
import { Link as RouterLink } from "react-router-dom";
import { formatDateTime } from "../../operations/common";
import { VehiclePosition } from "../../integrations/types";
import {
  DEFAULT_CENTER,
  DEFAULT_ZOOM,
  SIGNAL_COLOR,
  TILE_ATTRIBUTION,
  TILE_URL,
  signalAge,
} from "./mapConfig";

const M = "fleetMap";

/** İlk yüklemede ve seçilen araç değişince görünümü konumlara sığdırır. */
function FitBounds({ positions, focus }: { positions: VehiclePosition[]; focus: string | null }) {
  const map = useMap();
  const key = positions.map((p) => p.vehicleId).join(",");
  useEffect(() => {
    const target = focus ? positions.filter((p) => p.vehicleId === focus) : positions;
    if (target.length === 1) {
      map.setView([target[0].latitude, target[0].longitude], Math.max(map.getZoom(), 11));
    } else if (target.length > 1) {
      const bounds: LatLngBoundsExpression = target.map((p) => [p.latitude, p.longitude]);
      map.fitBounds(bounds, { padding: [32, 32], maxZoom: 12 });
    }
    // Yalnız araç kümesi ya da odak değişince; 60 sn'lik yenilemede görünüm kaymaz.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key, focus, map]);
  return null;
}

/**
 * Araçların son konumu (DA-21b): işaret rengi son sinyal yaşı (yeşil ≤30 dk, turuncu ≤2 sa, gri
 * daha eski). Açılır kutuda plaka, zaman, hız, adres ve sefer bağlantısı.
 */
export function FleetMap({
  positions,
  focus,
  height = 520,
}: {
  positions: VehiclePosition[];
  focus?: string | null;
  height?: number | string;
}) {
  const { t } = useTranslation();
  return (
    <MapContainer
      center={DEFAULT_CENTER}
      zoom={DEFAULT_ZOOM}
      style={{ height, width: "100%", borderRadius: 8 }}
      scrollWheelZoom
    >
      <TileLayer url={TILE_URL} attribution={TILE_ATTRIBUTION} />
      <FitBounds positions={positions} focus={focus ?? null} />
      {positions.map((p) => {
        const age = signalAge(p.recordedAt);
        const selected = focus === p.vehicleId;
        return (
          <CircleMarker
            key={p.vehicleId}
            center={[p.latitude, p.longitude]}
            radius={selected ? 11 : 8}
            pathOptions={{
              color: "#ffffff",
              weight: 2,
              fillColor: SIGNAL_COLOR[age],
              fillOpacity: 0.95,
            }}
          >
            <Tooltip direction="top" offset={[0, -8]}>
              {p.plate}
            </Tooltip>
            <Popup>
              <strong>{p.plate}</strong>
              <br />
              {formatDateTime(p.recordedAt)} · {t(`${M}.age.${age}`)}
              {p.speedKmh != null && (
                <>
                  <br />
                  {t(`${M}.speed`, { value: Math.round(p.speedKmh) })}
                </>
              )}
              {p.address && (
                <>
                  <br />
                  {p.address}
                </>
              )}
              {p.shipmentId && (
                <>
                  <br />
                  <Link component={RouterLink} to={`/operations/shipments/${p.shipmentId}`}>
                    {t(`${M}.shipment`, { number: p.shipmentNumber ?? "" })}
                  </Link>
                </>
              )}
            </Popup>
          </CircleMarker>
        );
      })}
    </MapContainer>
  );
}
