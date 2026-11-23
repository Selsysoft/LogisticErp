import { useDriverLedgerSummary } from "./DriverLedgerTab";
import { formatAmount } from "../../finance/common";

/** Sürücü listesi hücresi: döküm özetinden tek alan (aynı sorgu satır başına bir kez çalışır). */
export function DriverLedgerStat({
  driverId,
  field,
  money,
}: {
  driverId: string;
  field: "totalKm" | "expensePerTripTl";
  money?: boolean;
}) {
  const summary = useDriverLedgerSummary(driverId);
  const value = summary.data?.[field];
  if (value == null) return <>—</>;
  return <>{money ? `${formatAmount(value)} TL` : formatAmount(value)}</>;
}
