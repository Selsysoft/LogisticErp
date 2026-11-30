/** `GET /personnel/{id}/employments` satırı (P11-B3). */
export interface PersonnelEmployment {
  id: string;
  personnelId: string;
  companyId: string;
  companyName: string;
  branchId: string;
  branchName: string;
  department: string | null;
  startDate: string;
  endDate: string | null;
  exitReason: string | null;
}

export interface PersonnelDashboardMoney {
  currency: string;
  amount: string | number;
}

/** `GET /personnel/dashboard`; mali alanlar PAYROLL_VIEW yoksa null. */
export interface PersonnelDashboard {
  asOf: string;
  active: number;
  left: number;
  onLeave: number;
  onTrip: number;
  available: number;
  openAdvance: PersonnelDashboardMoney[] | null;
  openDebt: PersonnelDashboardMoney[] | null;
  lastPayment: {
    personnelName: string;
    paymentDate: string;
    amount: string | number;
    currency: string;
  } | null;
}
