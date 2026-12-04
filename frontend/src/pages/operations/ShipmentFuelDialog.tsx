import { useQuery, useQueryClient } from "@tanstack/react-query";
import { apiGet } from "../../api/client";
import { ExpenseDialog } from "../fleet/ExpenseDialog";
import { useVehicleOptions } from "../fleet/maintenance/maintenanceApi";
import type { Shipment } from "./types";

/** Seferin etaplarındaki çekiciler (tekil, sıra korunur). */
export function legVehiclesOf(shipment: Shipment | undefined) {
  return (shipment?.legs ?? [])
    .filter((leg) => leg.vehicleId)
    .map((leg) => ({ id: leg.vehicleId as string, plate: leg.vehiclePlate ?? "" }))
    .filter((v, i, all) => all.findIndex((x) => x.id === v.id) === i);
}

/**
 * DA-22 tek yakıt kaynağı (2026-12-04): sefer "Gider ekle", ofisten sürücü masrafı ve kârlılık
 * "Yakıt ekle" aynı pencereyi açar. Kayıt araç yakıt kaydıdır (litre, ülke, istasyon); sefer
 * verilirse aynı işlemde ona bağlı tek sefer gideri satırı oluşur. Tur mazot kartı, sefer kârı ve
 * araç kârlılığı aynı kaydı görür. Sefer verilirse araç listesi etap araçlarıdır, değilse filo
 * araçları; sürücü verilirse ödeyen "sürücü" varsayılır.
 */
export function ShipmentFuelDialog({
  shipment,
  shipmentId,
  driverId,
  vehicleId,
  onClose,
  onSaved,
}: {
  shipment?: Shipment;
  /** {@code shipment} yoksa sefer bu kimlikle okunur. */
  shipmentId?: string | null;
  driverId?: string;
  vehicleId?: string | null;
  onClose: () => void;
  onSaved?: () => void;
}) {
  const client = useQueryClient();
  const id = shipment?.id ?? shipmentId ?? null;
  const fetched = useQuery({
    queryKey: ["shipment", "detail", id],
    queryFn: () => apiGet<Shipment>(`/shipment/shipments/${id}`),
    enabled: !shipment && id !== null,
  });
  const fleet = useVehicleOptions();
  const current = shipment ?? fetched.data;
  if (id !== null && !current) return null;
  const legVehicles = legVehiclesOf(current);
  const vehicles =
    legVehicles.length > 0
      ? legVehicles
      : (fleet.data ?? [])
          .filter((v) => v.kind !== "TRAILER")
          .map((v) => ({ id: v.id, plate: v.plate }));
  if (legVehicles.length === 0 && !fleet.data) return null;
  const firstLeg = (current?.legs ?? []).find((leg) => leg.vehicleId);
  return (
    <ExpenseDialog
      kind="FUEL"
      vehicles={vehicles}
      initial={{
        vehicleId: vehicleId ?? firstLeg?.vehicleId ?? undefined,
        driverId: driverId ?? firstLeg?.driverId ?? undefined,
        shipmentId: id ?? undefined,
      }}
      onClose={onClose}
      onSaved={() => {
        void client.invalidateQueries({ queryKey: ["shipment"] });
        void client.invalidateQueries({ queryKey: ["fleet"] });
        onClose();
        onSaved?.();
      }}
    />
  );
}
