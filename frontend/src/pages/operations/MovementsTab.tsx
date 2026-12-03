import {
  Box,
  Button,
  Chip,
  FormControlLabel,
  Stack,
  Switch,
  TextField,
  Tooltip,
  Typography,
} from "@mui/material";
import { keepPreviousData, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
import { newIdempotencyKey } from "../finance/accountApi";
import {
  DataTable,
  formatAmount,
  formatDate,
  FormDialog,
  QueryState,
  today,
  useCan,
  useFunds,
} from "../finance/common";
import {
  MOVEMENT_TYPES,
  MovementType,
  movementsPath,
  pairRows,
  ShipmentMovement,
  ShipmentMovementList,
} from "./movementsApi";
import { Shipment } from "./types";

function CollectionDialog({
  shipmentId,
  onClose,
  onSaved,
}: {
  shipmentId: string;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useTranslation();
  const funds = useFunds();
  // Pencere açıkken çift gönderim aynı anahtarla gider (Idempotency-Key).
  const [key] = useState(newIdempotencyKey);
  const options = (funds.data ?? []).map((fund) => ({
    value: fund.id,
    label: `${fund.name} (${fund.currency})`,
  }));
  return (
    <FormDialog
      title={t("shipmentMovements.collection.title")}
      submitLabel={t("shipmentMovements.collection.submit")}
      fields={[
        {
          name: "fundAccountId",
          label: t("shipmentMovements.collection.fund"),
          type: "select",
          required: true,
          options,
          helperText: options.length === 0 ? t("shipmentMovements.collection.noFund") : undefined,
        },
        {
          name: "date",
          label: t("shipmentMovements.collection.date"),
          type: "date",
          required: true,
          defaultValue: today(),
        },
        {
          name: "amount",
          label: t("shipmentMovements.collection.amount"),
          type: "amount",
          required: true,
        },
        { name: "description", label: t("shipmentMovements.collection.description") },
      ]}
      onClose={onClose}
      onSaved={onSaved}
      onSubmit={(values) => {
        const fund = (funds.data ?? []).find((f) => f.id === values.fundAccountId);
        // Şema `ShipmentCollectionRequest`.
        const body = {
          date: String(values.date),
          method: fund?.kind === "CASH" ? "CASH" : "BANK",
          money: {
            amount: String(values.amount).replace(",", "."),
            currency: fund?.currency ?? "TRY",
          },
          fundAccountId: String(values.fundAccountId),
          description: values.description ? String(values.description) : undefined,
        };
        return apiRequest("POST", `/shipment/shipments/${shipmentId}/collections`, body, {
          "Idempotency-Key": key,
        });
      }}
    />
  );
}

function TypeCell({ movement }: { movement: ShipmentMovement }) {
  const { t } = useTranslation();
  return (
    <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: "wrap", alignItems: "center" }}>
      <span>{t(`shipmentMovements.movements.type.${movement.type}`)}</span>
      {movement.reversal && (
        <Chip size="small" color="warning" label={t("shipmentMovements.movements.reversalOf")} />
      )}
      {movement.pairId && !movement.reversal && (
        <Tooltip title={t("shipmentMovements.movements.pairedHint")}>
          <Chip size="small" variant="outlined" label={t("shipmentMovements.movements.paired")} />
        </Tooltip>
      )}
    </Stack>
  );
}

/**
 * Sefer çekmecesi ve detayındaki "Hareketler" sekmesi (P6-F2, 1.19): faturalar, giderler, taşeron,
 * tahsilat, ödeme ve avanslar tek listede; tür süzgeci, arama, gelir/gider/fark toplamı ve "Tahsilat
 * ekle". Ters kayıt çiftleri yan yana, eşli rozetle.
 */
export function MovementsTab({ shipment }: { shipment: Shipment }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canCollect = useCan("FINANCE_PAYMENT_CREATE");
  const [types, setTypes] = useState<MovementType[]>([]);
  const [q, setQ] = useState("");
  const [adding, setAdding] = useState(false);
  // DA-20b: boş = seferin yurt dışı olup olmamasına göre.
  const [usdChoice, setUsdChoice] = useState<boolean | null>(null);
  const list = useQuery({
    queryKey: ["shipment", "movements", shipment.id, types, q],
    queryFn: () => apiGet<ShipmentMovementList>(movementsPath(shipment.id, types, q)),
    placeholderData: keepPreviousData,
  });
  const toggle = (type: MovementType) =>
    setTypes((current) =>
      current.includes(type) ? current.filter((x) => x !== type) : [...current, type],
    );
  const counts = new Map((list.data?.typeCounts ?? []).map((c) => [c.type, c.count]));
  const visibleTypes = MOVEMENT_TYPES.filter(
    (type) => (counts.get(type) ?? 0) > 0 || types.includes(type),
  );
  const refresh = () => {
    setAdding(false);
    void client.invalidateQueries({ queryKey: ["shipment"] });
    void client.invalidateQueries({ queryKey: ["finance"] });
  };
  const rows = pairRows(list.data?.items ?? []);
  const filtered = types.length > 0 || q.trim() !== "";
  const canAdd = canCollect && shipment.status !== "CANCELLED";
  const usdView = usdChoice ?? list.data?.international === true;
  const financial = list.data?.revenueTl !== null && list.data?.revenueTl !== undefined;
  const usdColumns = usdView
    ? [
        {
          id: "usd",
          header: t("shipmentMovements.movements.column.usd"),
          align: "right" as const,
          render: (m: ShipmentMovement) =>
            m.usdAmount === null || m.usdAmount === undefined ? "" : formatAmount(m.usdAmount),
        },
        {
          id: "usdRate",
          header: t("shipmentMovements.movements.column.usdRate"),
          align: "right" as const,
          render: (m: ShipmentMovement) =>
            m.usdRate === null || m.usdRate === undefined ? "" : String(m.usdRate),
        },
      ]
    : [];

  return (
    <Box>
      <Stack
        direction="row"
        spacing={1}
        useFlexGap
        sx={{ justifyContent: "space-between", alignItems: "center", mb: 2, flexWrap: "wrap" }}
      >
        <Typography variant="h6" component="h2">
          {t("shipmentMovements.movements.title")}
        </Typography>
        {canAdd && (
          <Button variant="contained" onClick={() => setAdding(true)}>
            {t("shipmentMovements.movements.addCollection")}
          </Button>
        )}
      </Stack>
      <TextField
        size="small"
        fullWidth
        type="search"
        label={t("shipmentMovements.movements.search")}
        helperText={t("shipmentMovements.movements.searchPlaceholder")}
        value={q}
        onChange={(event) => setQ(event.target.value)}
        sx={{ mb: 1 }}
      />
      <Stack
        direction="row"
        spacing={1}
        useFlexGap
        role="group"
        aria-label={t("shipmentMovements.movements.typeFilter")}
        sx={{ flexWrap: "wrap", mb: 2 }}
      >
        <Chip
          label={t("shipmentMovements.movements.all")}
          color={types.length === 0 ? "primary" : "default"}
          variant={types.length === 0 ? "filled" : "outlined"}
          onClick={() => setTypes([])}
          aria-pressed={types.length === 0}
        />
        {visibleTypes.map((type) => (
          <Chip
            key={type}
            label={`${t(`shipmentMovements.movements.type.${type}`)} (${counts.get(type) ?? 0})`}
            color={types.includes(type) ? "primary" : "default"}
            variant={types.includes(type) ? "filled" : "outlined"}
            onClick={() => toggle(type)}
            aria-pressed={types.includes(type)}
          />
        ))}
      </Stack>
      {financial && (
        <Tooltip title={t("shipmentMovements.movements.usdViewHint")}>
          <FormControlLabel
            sx={{ mb: 1 }}
            control={
              <Switch checked={usdView} onChange={(event) => setUsdChoice(event.target.checked)} />
            }
            label={t("shipmentMovements.movements.usdView")}
          />
        </Tooltip>
      )}
      <QueryState isPending={list.isPending} error={list.error} />
      {list.data && (
        <DataTable
          rows={rows}
          rowKey={(row) => row.id}
          empty={{
            title: t(
              filtered
                ? "shipmentMovements.movements.emptyFiltered"
                : "shipmentMovements.movements.empty",
            ),
            action:
              !filtered && canAdd ? (
                <Button variant="outlined" onClick={() => setAdding(true)}>
                  {t("shipmentMovements.movements.addCollection")}
                </Button>
              ) : undefined,
          }}
          columns={[
            {
              id: "date",
              header: t("shipmentMovements.movements.column.date"),
              render: (m) => formatDate(m.date),
            },
            {
              id: "type",
              header: t("shipmentMovements.movements.column.type"),
              render: (m) => <TypeCell movement={m} />,
            },
            {
              id: "account",
              header: t("shipmentMovements.movements.column.account"),
              render: (m) => m.accountName ?? "—",
            },
            {
              id: "description",
              header: t("shipmentMovements.movements.column.description"),
              render: (m) => m.description ?? "",
            },
            {
              id: "status",
              header: t("shipmentMovements.movements.column.status"),
              render: (m) => (m.status ? <Chip size="small" label={m.status} /> : null),
            },
            {
              id: "amount",
              header: t("shipmentMovements.movements.column.amount"),
              align: "right",
              render: (m) =>
                m.amount === null ? "" : `${formatAmount(m.amount)} ${m.currency ?? ""}`.trim(),
            },
            {
              id: "tl",
              header: t("shipmentMovements.movements.column.tl"),
              align: "right",
              render: (m) => (m.tlAmount === null ? "" : formatAmount(m.tlAmount)),
            },
            ...usdColumns,
          ]}
        />
      )}
      {list.data && list.data.revenueTl !== null && list.data.revenueTl !== undefined && (
        <Stack direction="row" spacing={3} useFlexGap sx={{ mt: 2, flexWrap: "wrap" }}>
          <Typography variant="body2">
            {t("shipmentMovements.movements.revenue")}: {formatAmount(list.data.revenueTl)}
          </Typography>
          <Typography variant="body2">
            {t("shipmentMovements.movements.cost")}: {formatAmount(list.data.costTl ?? 0)}
          </Typography>
          <Typography variant="subtitle2">
            {t("shipmentMovements.movements.margin")}: {formatAmount(list.data.marginTl ?? 0)}
          </Typography>
        </Stack>
      )}
      {list.data && financial && usdView && (
        <Stack direction="row" spacing={3} useFlexGap sx={{ mt: 1, flexWrap: "wrap" }}>
          <Typography variant="body2">
            {t("shipmentMovements.movements.revenueUsd")}: {formatAmount(list.data.revenueUsd ?? 0)}
          </Typography>
          <Typography variant="body2">
            {t("shipmentMovements.movements.costUsd")}: {formatAmount(list.data.costUsd ?? 0)}
          </Typography>
          <Typography variant="subtitle2">
            {t("shipmentMovements.movements.marginUsd")}: {formatAmount(list.data.marginUsd ?? 0)}
          </Typography>
          {(list.data.usdMissing ?? 0) > 0 && (
            <Typography variant="body2" color="warning.main">
              {t("shipmentMovements.movements.usdMissing", { count: list.data.usdMissing })}
            </Typography>
          )}
        </Stack>
      )}
      {adding && (
        <CollectionDialog
          shipmentId={shipment.id}
          onClose={() => setAdding(false)}
          onSaved={refresh}
        />
      )}
    </Box>
  );
}
