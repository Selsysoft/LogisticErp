import { Button, Link, Stack } from "@mui/material";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink } from "react-router-dom";
import { QueryState, SectionHeader, useCan } from "../../finance/common";
import { Driver } from "../types";
import { DriverDeductionsSection } from "./DriverDeductionsSection";
import { useDriverAdvanceRequests, useDriverLeaveRequests, useRequestAccess } from "./requestApi";
import {
  AdvancePayDialog,
  AdvanceRequestDialog,
  DriverPaymentDialog,
  LeaveRequestDialog,
} from "./RequestDialogs";
import { AdvanceRequestTable, LeaveRequestTable } from "./RequestTables";

const R = "fleet.requests";

/**
 * Sürücü çekmecesi "Avanslar" sekmesi (P4b-F3a): sürücünün tüm avans talepleri (ödenenler dahil),
 * durum, ret nedeni, kanal; eylemler izne göre. Üstte talep kaydet (FLEET_EDIT), avans öde ve
 * maaş/prim/harcırah ödemesi (FINANCE_PAYMENT_CREATE).
 */
export function DriverAdvancesTab({ driver }: { driver: Driver }) {
  const { t } = useTranslation();
  const access = useRequestAccess();
  const canFinance = useCan("FINANCE_VIEW");
  const canEmployees = useCan("FINANCE_EMPLOYEE_VIEW");
  const canStatement = canFinance && canEmployees;
  const [dialog, setDialog] = useState<"request" | "pay" | "payment" | null>(null);
  const requests = useDriverAdvanceRequests(driver.id);
  const active = driver.status !== "LEFT";
  const requestButton =
    access.fleetEdit && active ? (
      <Button variant="contained" onClick={() => setDialog("request")}>
        {t("fleet.driverOps.menu.advanceRequest")}
      </Button>
    ) : undefined;
  const close = () => setDialog(null);
  return (
    <Stack spacing={1}>
      <SectionHeader title={t(`${R}.advancesTitle`)}>
        {requestButton}
        {access.pay && active && (
          <Button variant="outlined" onClick={() => setDialog("pay")}>
            {t("fleet.driverOps.menu.advancePay")}
          </Button>
        )}
        {access.pay && (
          <Button variant="outlined" onClick={() => setDialog("payment")}>
            {t("fleet.driverOps.menu.payment")}
          </Button>
        )}
      </SectionHeader>
      <QueryState isPending={requests.isPending} error={requests.error} />
      {requests.data && (
        <AdvanceRequestTable
          rows={requests.data}
          access={access}
          empty={{
            title: t(`${R}.noAdvances`),
            description: t(`${R}.noAdvancesHelp`),
            action: requestButton,
          }}
        />
      )}
      {canStatement && (
        <Link
          component={RouterLink}
          to={`/fleet/drivers?surucu=${driver.id}&sekme=ekstre`}
          variant="body2"
        >
          {t(`${R}.statementLink`)}
        </Link>
      )}
      <DriverDeductionsSection driver={driver} />
      {dialog === "request" && <AdvanceRequestDialog driver={driver} onClose={close} />}
      {dialog === "pay" && <AdvancePayDialog driver={driver} onClose={close} />}
      {dialog === "payment" && <DriverPaymentDialog driver={driver} onClose={close} />}
    </Stack>
  );
}

/** Sürücü çekmecesi "İzinler" sekmesi (P4b-F3a): izin talepleri, onay/ret (FLEET_EDIT). */
export function DriverLeavesTab({ driver }: { driver: Driver }) {
  const { t } = useTranslation();
  const access = useRequestAccess();
  const [adding, setAdding] = useState(false);
  const leaves = useDriverLeaveRequests(driver.id);
  const addButton =
    access.fleetEdit && driver.status !== "LEFT" ? (
      <Button variant="contained" onClick={() => setAdding(true)}>
        {t("fleet.driverOps.menu.leave")}
      </Button>
    ) : undefined;
  return (
    <Stack spacing={1}>
      <SectionHeader title={t(`${R}.leavesTitle`)}>{addButton}</SectionHeader>
      <QueryState isPending={leaves.isPending} error={leaves.error} />
      {leaves.data && (
        <LeaveRequestTable
          rows={leaves.data}
          access={access}
          empty={{
            title: t(`${R}.noLeaves`),
            description: t(`${R}.noLeavesHelp`),
            action: addButton,
          }}
        />
      )}
      {adding && <LeaveRequestDialog driver={driver} onClose={() => setAdding(false)} />}
    </Stack>
  );
}
