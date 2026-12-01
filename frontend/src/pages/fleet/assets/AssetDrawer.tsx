import CloseIcon from "@mui/icons-material/Close";
import { Box, Button, Chip, Drawer, IconButton, Stack, Typography } from "@mui/material";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { KeyboardEvent, useState } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { apiRequest } from "../../../api/client";
import { ErrorState } from "../../../components/ErrorState";
import { SIDE_DRAWER_PAPER_OFFSET } from "../../../components/sideDrawer";
import {
  DataTable,
  formatDate,
  formatMoney,
  QueryState,
  useCan,
  useConfirm,
} from "../../finance/common";
import { AssetDialog } from "./AssetDialog";
import {
  type AssetAssignment,
  isSerial,
  useAsset,
  useAssetAssignments,
  type FleetAsset,
} from "./assetApi";
import { AssignAssetDialog } from "./AssignAssetDialog";
import { CloseAssignmentDialog } from "./CloseAssignmentDialog";
import { DeductionReverseAction, ReverseDeductionDialog } from "./ReverseDeductionDialog";

export const ASSET_PARAM = "demirbas";

/** Demirbaş çekmecesi adres kancası: `?demirbas=<id>`. */
export function useAssetDrawer() {
  const [search, setSearch] = useSearchParams();
  const id = search.get(ASSET_PARAM);
  const write = (next: string | null) =>
    setSearch((previous) => {
      const params = new URLSearchParams(previous);
      if (next) params.set(ASSET_PARAM, next);
      else params.delete(ASSET_PARAM);
      return params;
    });
  return { id, open: (next: string) => write(next), close: () => write(null) };
}

const S = "assets.card";

function StockSummary({ asset }: { asset: FleetAsset }) {
  const { t } = useTranslation();
  return (
    <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
      <Chip
        size="small"
        label={`${t("assets.stock.total")}: ${asset.quantity}`}
        variant="outlined"
      />
      <Chip
        size="small"
        label={`${t("assets.stock.assigned")}: ${asset.assignedQuantity}`}
        color={asset.assignedQuantity > 0 ? "info" : "default"}
      />
      <Chip
        size="small"
        label={`${t("assets.stock.available")}: ${asset.availableQuantity}`}
        color={asset.availableQuantity > 0 ? "success" : "warning"}
      />
    </Stack>
  );
}

function AssetCard({ asset }: { asset: FleetAsset }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const assignments = useAssetAssignments(asset.id);
  const [editing, setEditing] = useState(false);
  const [assigning, setAssigning] = useState(false);
  const [closing, setClosing] = useState<AssetAssignment | null>(null);
  const [reversing, setReversing] = useState<AssetAssignment | null>(null);
  const confirm = useConfirm({
    title: t(`${S}.deactivateTitle`),
    confirm: t(`${S}.deactivate`),
    cancel: t("common.cancel"),
  });
  const deactivate = useMutation({
    mutationFn: () => apiRequest("POST", `/fleet/assets/${asset.id}/deactivate`, {}),
    onSuccess: () => client.invalidateQueries({ queryKey: ["fleet"] }),
  });
  const askDeactivate = async () => {
    if (await confirm.ask(t(`${S}.deactivateBody`, { name: asset.name }))) deactivate.mutate();
  };
  const active = asset.status === "ACTIVE";
  const rows = assignments.data ?? [];
  const target = (row: AssetAssignment) =>
    [row.plate, row.driverName].filter(Boolean).join(" · ") || "—";

  return (
    <Stack spacing={2}>
      <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap", alignItems: "center" }}>
        <Chip
          size="small"
          color={active ? "success" : "default"}
          label={t(`assets.status.${asset.status}`)}
        />
        <Typography variant="body2" color="text.secondary">
          {asset.category}
          {asset.code ? ` · ${asset.code}` : ""}
        </Typography>
      </Stack>
      <StockSummary asset={asset} />
      {isSerial(asset) && (
        <Typography variant="body2" color="text.secondary">
          {t("assets.list.serial", { serialNo: asset.serialNo })} · {t(`${S}.serialInfo`)}
        </Typography>
      )}
      {asset.value && <Typography variant="body2">{formatMoney(asset.value)}</Typography>}
      {asset.endDate && (
        <Typography variant="body2">
          {t(`${S}.endDate`)}: {formatDate(asset.endDate)}
        </Typography>
      )}
      {asset.notes && <Typography variant="body2">{asset.notes}</Typography>}
      {canEdit && (
        <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
          <Button
            variant="contained"
            disabled={!active || asset.availableQuantity === 0}
            onClick={() => setAssigning(true)}
          >
            {t("assets.list.assign")}
          </Button>
          <Button variant="outlined" onClick={() => setEditing(true)}>
            {t(`${S}.edit`)}
          </Button>
          {active && (
            <Button
              variant="outlined"
              color="error"
              onClick={() => void askDeactivate()}
              loading={deactivate.isPending}
            >
              {t(`${S}.deactivate`)}
            </Button>
          )}
        </Stack>
      )}
      {deactivate.isError && <ErrorState error={deactivate.error} />}
      <Box>
        <Typography id="demirbas-zimmetler" variant="subtitle2" component="h3" sx={{ mb: 1 }}>
          {t(`${S}.assignments`)}
        </Typography>
        <QueryState isPending={assignments.isPending} error={assignments.error} />
        {assignments.data && (
          <DataTable
            rows={rows}
            rowKey={(row) => row.id}
            empty={{ title: t(`${S}.noAssignments`) }}
            columns={[
              { id: "target", header: t("assets.assignments.col.target"), render: target },
              {
                id: "quantity",
                header: t("assets.assignments.col.quantity"),
                align: "right",
                render: (row) => row.quantity,
              },
              {
                id: "assignedOn",
                header: t("assets.assignments.col.assignedOn"),
                render: (row) => formatDate(row.assignedOn),
              },
              {
                id: "status",
                header: t("assets.assignments.col.status"),
                render: (row) => t(`assets.assignmentStatus.${row.status}`),
              },
              {
                id: "actions",
                header: "",
                render: (row) => (
                  <>
                    {canEdit && row.status === "ACTIVE" && (
                      <Button
                        size="small"
                        aria-label={t("assets.assignments.closeFor", { name: target(row) })}
                        onClick={() => setClosing(row)}
                      >
                        {t("assets.assignments.close")}
                      </Button>
                    )}
                    <DeductionReverseAction assignment={row} onReverse={setReversing} />
                  </>
                ),
              },
            ]}
          />
        )}
      </Box>
      {editing && (
        <AssetDialog
          asset={asset}
          onClose={() => setEditing(false)}
          onSaved={() => setEditing(false)}
        />
      )}
      {assigning && <AssignAssetDialog asset={asset} onClose={() => setAssigning(false)} />}
      {closing && <CloseAssignmentDialog assignment={closing} onClose={() => setClosing(null)} />}
      {reversing && (
        <ReverseDeductionDialog assignment={reversing} onClose={() => setReversing(null)} />
      )}
      {confirm.dialog}
    </Stack>
  );
}

/** Demirbaş listesinin sağ çekmecesi (kalıcı, modal değil): stok özeti, zimmetler ve eylemler. */
export function AssetDrawer() {
  const { t } = useTranslation();
  const { id, close } = useAssetDrawer();
  const asset = useAsset(id);
  return (
    <Drawer
      anchor="right"
      variant="persistent"
      open={!!id}
      slotProps={{
        paper: {
          sx: { width: { xs: "100%", md: 560 }, p: 2, boxShadow: 8, ...SIDE_DRAWER_PAPER_OFFSET },
          role: "region",
          "aria-labelledby": "demirbas-cekmece-baslik",
          onKeyDown: (event: KeyboardEvent) => {
            if (event.key === "Escape") close();
          },
        },
      }}
    >
      {id && (
        <Box>
          <Stack
            direction="row"
            sx={{ alignItems: "center", justifyContent: "space-between", mb: 1 }}
          >
            <Typography id="demirbas-cekmece-baslik" variant="h6" component="h2">
              {asset.data?.name ?? t(`${S}.title`)}
            </Typography>
            <IconButton aria-label={t(`${S}.close`)} onClick={close}>
              <CloseIcon />
            </IconButton>
          </Stack>
          <QueryState isPending={asset.isPending} error={asset.error} />
          {asset.data && <AssetCard key={asset.data.id} asset={asset.data} />}
        </Box>
      )}
    </Drawer>
  );
}
