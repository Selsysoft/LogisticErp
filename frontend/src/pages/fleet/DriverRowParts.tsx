import EventBusyIcon from "@mui/icons-material/EventBusy";
import MoreVertIcon from "@mui/icons-material/MoreVert";
import PaymentsIcon from "@mui/icons-material/Payments";
import ReceiptLongIcon from "@mui/icons-material/ReceiptLong";
import WarningAmberIcon from "@mui/icons-material/WarningAmber";
import { Badge, Box, Chip, IconButton, Menu, MenuItem, Stack, Tooltip } from "@mui/material";
import { ReactNode, SyntheticEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { useCan } from "../finance/common";
import {
  AdvancePayDialog,
  AdvanceRequestDialog,
  DriverExpenseDialog,
  DriverPaymentDialog,
  LeaveRequestDialog,
} from "./driverDialogs";
import { AlertBadge } from "./alerts/AlertParts";
import { pendingCounts } from "./driverList";
import { documentTypeNames, useDocumentTypes } from "./personnelApi";
import { Driver } from "./types";
import { DriverTab } from "./fleetDrawerParams";

const D = "fleet.driverOps";

const ACTIVITY_COLORS = {
  ON_TRIP: "info",
  AVAILABLE: "success",
  ON_LEAVE: "warning",
} as const;

/** Bugünkü durum etiketi (metinli; ayrılmış sürücüde kayıt durumu). */
export function DriverActivityChip({ driver }: { driver: Driver }) {
  const { t } = useTranslation();
  if (!driver.activity) {
    return (
      <Chip size="small" variant="outlined" label={t(`fleet.driverStatus.${driver.status}`)} />
    );
  }
  return (
    <Chip
      size="small"
      color={ACTIVITY_COLORS[driver.activity]}
      variant="outlined"
      label={t(`${D}.activity.${driver.activity}`)}
    />
  );
}

function Signal({ label, count, icon }: { label: string; count?: number; icon: ReactNode }) {
  return (
    <Tooltip title={label} describeChild>
      <Box
        component="span"
        role="img"
        aria-label={label}
        tabIndex={0}
        sx={{ display: "inline-flex", color: "text.secondary" }}
      >
        {count !== undefined ? (
          <Badge badgeContent={count} color="primary" max={99}>
            {icon}
          </Badge>
        ) : (
          icon
        )}
      </Box>
    </Tooltip>
  );
}

/**
 * Talep simgeleri (karar 7): bekleyen avans talebi, masraf onayı, izin talebi ve belge uyarısı.
 * Her simge metinli ad taşır (ekran okuyucu ve ipucu); talep yoksa simge çizilmez.
 */
export function DriverSignals({
  driver,
  documentIssues = [],
}: {
  driver: Driver;
  documentIssues?: readonly string[];
}) {
  const { t } = useTranslation();
  const types = useDocumentTypes(false);
  const counts = pendingCounts(driver);
  const personnel = documentTypeNames(driver.missingDocumentTypes ?? [], types.data);
  const compliance = documentIssues.map((issue) => {
    const [kind, code] = issue.split(":");
    return `${t(`fleet.docType.${code}`, { defaultValue: code })} (${t(`fleet.issue.${kind}`)})`;
  });
  const documents = [...personnel, ...compliance];
  return (
    <Stack direction="row" spacing={1.5} sx={{ alignItems: "center", minHeight: 24 }}>
      {counts.advance > 0 && (
        <Signal
          count={counts.advance}
          label={t(`${D}.signal.advance`, { count: counts.advance })}
          icon={<PaymentsIcon fontSize="small" />}
        />
      )}
      {counts.expense > 0 && (
        <Signal
          count={counts.expense}
          label={t(`${D}.signal.expense`, { count: counts.expense })}
          icon={<ReceiptLongIcon fontSize="small" />}
        />
      )}
      {counts.leave > 0 && (
        <Signal
          count={counts.leave}
          label={t(`${D}.signal.leave`, { count: counts.leave })}
          icon={<EventBusyIcon fontSize="small" />}
        />
      )}
      {driver.worstSeverity && (driver.alertCount ?? 0) > 0 && (
        <AlertBadge
          severity={driver.worstSeverity}
          count={driver.alertCount ?? 0}
          name={driver.fullName}
          detail={documents.join(", ")}
        />
      )}
      {documents.length > 0 && !driver.worstSeverity && (
        <Signal
          label={t(`${D}.signal.documents`, { names: documents.join(", ") })}
          icon={<WarningAmberIcon fontSize="small" color="error" />}
        />
      )}
    </Stack>
  );
}

type DialogKind = "advancePay" | "advanceRequest" | "expense" | "payment" | "leave";

/**
 * Satır sonu ⋮ menüsü (karar 8). Öğeler izne göre görünür; sekme açan öğeler (belge, ekstre, eşleme)
 * sürücü çekmecesini ilgili sekmede açar, diğerleri yerinde diyalog açar.
 */
export function DriverRowMenu({
  driver,
  onOpenTab,
}: {
  driver: Driver;
  onOpenTab: (tab: DriverTab) => void;
}) {
  const { t } = useTranslation();
  const [anchor, setAnchor] = useState<HTMLElement | null>(null);
  const [dialog, setDialog] = useState<DialogKind | null>(null);
  const canEdit = useCan("FLEET_EDIT");
  const canPay = useCan("FINANCE_PAYMENT_CREATE");
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const canFinance = useCan("FINANCE_VIEW");
  const canEmployees = useCan("FINANCE_EMPLOYEE_VIEW");
  const canStatement = canFinance && canEmployees;
  const left = driver.status === "LEFT";

  const items: { key: string; label: string; show: boolean; run: () => void }[] = [
    {
      key: "advancePay",
      label: t(`${D}.menu.advancePay`),
      show: canPay && !left,
      run: () => setDialog("advancePay"),
    },
    {
      key: "advanceRequest",
      label: t(`${D}.menu.advanceRequest`),
      show: canEdit && !left,
      run: () => setDialog("advanceRequest"),
    },
    {
      key: "expense",
      label: t(`${D}.menu.expense`),
      show: canDispatch,
      run: () => setDialog("expense"),
    },
    {
      key: "payment",
      label: t(`${D}.menu.payment`),
      show: canPay,
      run: () => setDialog("payment"),
    },
    {
      key: "documents",
      label: t(`${D}.menu.documents`),
      show: canEdit,
      run: () => onOpenTab("belgeler"),
    },
    {
      key: "leave",
      label: t(`${D}.menu.leave`),
      show: canEdit && !left,
      run: () => setDialog("leave"),
    },
    {
      key: "statement",
      label: t(`${D}.menu.statement`),
      show: canStatement,
      run: () => onOpenTab("ekstre"),
    },
    {
      key: "assignment",
      label: t(`${D}.menu.assignment`),
      show: true,
      run: () => onOpenTab("esleme"),
    },
  ];
  const visible = items.filter((item) => item.show);
  const close = () => setDialog(null);

  // Menü ve diyaloglar portalda çizilir ama React olayları satıra kabarcıklanır; satır açılmasın.
  const stop = (event: SyntheticEvent) => event.stopPropagation();
  return (
    <Box component="span" onClick={stop} onKeyDown={stop}>
      <IconButton
        size="small"
        aria-label={t(`${D}.menu.label`, { name: driver.fullName })}
        aria-haspopup="menu"
        onClick={(event) => setAnchor(event.currentTarget)}
      >
        <MoreVertIcon fontSize="small" />
      </IconButton>
      <Menu anchorEl={anchor} open={!!anchor} onClose={() => setAnchor(null)}>
        {visible.map((item) => (
          <MenuItem
            key={item.key}
            onClick={() => {
              setAnchor(null);
              item.run();
            }}
          >
            {item.label}
          </MenuItem>
        ))}
      </Menu>
      {dialog === "advancePay" && <AdvancePayDialog driver={driver} onClose={close} />}
      {dialog === "advanceRequest" && <AdvanceRequestDialog driver={driver} onClose={close} />}
      {dialog === "expense" && <DriverExpenseDialog driver={driver} onClose={close} />}
      {dialog === "payment" && <DriverPaymentDialog driver={driver} onClose={close} />}
      {dialog === "leave" && <LeaveRequestDialog driver={driver} onClose={close} />}
    </Box>
  );
}
