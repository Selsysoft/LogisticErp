import type { QueuedOp } from "./offlineQueue";
import type { StepKind, TripSteps } from "./types";

/**
 * Sefer adımları (sofor.md §11): sunucu sıradaki adımları verir; cihazda bekleyen (henüz
 * gönderilmemiş) adım varsa sıradaki adım cihazda ilerletilir, böylece çevrimdışı da doğru düğme
 * görünür. Sıra sunucuda zorunludur; burası yalnız görünüm.
 */
const NEXT: Record<StepKind, StepKind[]> = {
  ARRIVED_PICKUP: ["LOADED"],
  LOADED: ["ARRIVED_DELIVERY"],
  ARRIVED_DELIVERY: ["DELIVERED"],
  DELIVERED: ["FINISHED"],
  FINISHED: [],
};

const STEP_KINDS = new Set<string>(Object.keys(NEXT));

/** Bekleyen işlemlerden bu seferin son adımı (teslim tutanağı = DELIVERED). */
export function lastQueuedStep(tripId: string, ops: QueuedOp[]): StepKind | null {
  let last: StepKind | null = null;
  for (const op of ops) {
    if (op.tripId !== tripId || op.failure) continue;
    if (op.kind === "POD") last = "DELIVERED";
    else if (op.kind === "EVENT" && STEP_KINDS.has(op.fields.kind))
      last = op.fields.kind as StepKind;
  }
  return last;
}

export function allowedSteps(steps: TripSteps | undefined, tripId: string, ops: QueuedOp[]) {
  const queued = lastQueuedStep(tripId, ops);
  if (queued) return NEXT[queued];
  return (steps?.allowed ?? []) as StepKind[];
}

/** Geri alma yalnız bekleyen işlem yokken ve süre dolmamışken sunulur (çevrimiçi işlem). */
export function undoAvailable(
  steps: TripSteps | undefined,
  tripId: string,
  ops: QueuedOp[],
  now: number,
): boolean {
  if (!steps?.undoKind || !steps.undoUntil) return false;
  if (ops.some((op) => op.tripId === tripId && !op.failure)) return false;
  return new Date(steps.undoUntil).getTime() > now;
}
