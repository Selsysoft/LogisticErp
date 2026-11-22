import type { MissingItem } from "../../components/completeness/MissingStatusIcon";

export type PersonnelStatus = "ACTIVE" | "LEFT";
export const PERSONNEL_STATUSES: readonly PersonnelStatus[] = ["ACTIVE", "LEFT"];

/** `GET /personnel` satırı; T.C. no ve IBAN yalnız maskeli gelir. */
export interface PersonnelRow {
  id: string;
  fullName: string;
  position: string | null;
  companyId: string;
  companyName: string;
  branchId: string;
  branchName: string;
  hireDate: string | null;
  exitDate: string | null;
  status: PersonnelStatus;
  nationalIdMasked: string | null;
  ibanMasked: string | null;
  hasAddress: boolean;
  userId: string | null;
  driverId: string | null;
  driver: boolean;
  accountId: string | null;
  missing: MissingItem[] | null;
}

export interface PersonnelPersonalData {
  id: string;
  nationalId: string | null;
  iban: string | null;
  address: string | null;
}

export interface FromDriversResult {
  created: number;
  existing: number;
  skippedDriverCodes: string[];
}
