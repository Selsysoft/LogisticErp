import {
  Alert,
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControlLabel,
  Radio,
  RadioGroup,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { FormEvent, useId, useState } from "react";
import { useTranslation } from "react-i18next";
import { EmptyState } from "../../components/EmptyState";
import { ErrorState } from "../../components/ErrorState";
import { ContextChatButton } from "../chat/ContextChatButton";
import { formatDate } from "../finance/common";
import { formatDateTime } from "../operations/common";
import {
  newClientId,
  useCreateAssetRequest,
  useMyAssetRequests,
  useMyAssets,
  useReceiveAsset,
} from "./api";
import { formatSelfAmount, Section, SelfError } from "./parts";
import { SelfListFilterBar, SelfListPagination, useSelfListFilter } from "./SelfListControls";
import type { AssetRequestKind, AssetRequestResponse, DriverOwnAsset } from "./types";

const TONE: Record<DriverOwnAsset["status"], "info" | "default" | "error"> = {
  ACTIVE: "info",
  RETURNED: "default",
  LOST: "error",
  SCRAPPED: "default",
};

const KINDS: AssetRequestKind[] = ["RETURN", "DAMAGE", "LOSS"];
const FILE_TYPES = "image/jpeg,image/png,application/pdf";

/** "Teslim aldım": dosya seçilmeden gönderilemez (SFR-F07-001). */
export function ReceiveDialog({ asset, onClose }: { asset: DriverOwnAsset; onClose: () => void }) {
  const { t } = useTranslation();
  const titleId = useId();
  const [file, setFile] = useState<File | null>(null);
  const receive = useReceiveAsset();

  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (!file) return;
    receive.mutate({ id: asset.id, file }, { onSuccess: onClose });
  };

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm" aria-labelledby={titleId}>
      <Box component="form" noValidate onSubmit={submit}>
        <DialogTitle id={titleId}>{t("driverSelf.assets.receiveTitle")}</DialogTitle>
        <DialogContent>
          <Stack spacing={2}>
            <Typography>{asset.assetName}</Typography>
            <Typography variant="body2" color="text.secondary">
              {t("driverSelf.assets.receiveHint")}
            </Typography>
            <Button variant="outlined" component="label">
              {file ? file.name : t("driverSelf.assets.pickFile")}
              <input
                hidden
                type="file"
                accept={FILE_TYPES}
                data-testid="receive-file"
                onChange={(event) => setFile(event.target.files?.[0] ?? null)}
              />
            </Button>
            {receive.error && <ErrorState error={receive.error} />}
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={onClose}>{t("driverSelf.keep")}</Button>
          <Button type="submit" variant="contained" disabled={!file || receive.isPending}>
            {t("driverSelf.assets.receiveConfirm")}
          </Button>
        </DialogActions>
      </Box>
    </Dialog>
  );
}

/** İade/hasar/kayıp talebi (SFR-F07-002): zimmeti değiştirmez; Filo Müdürü karar verir. */
export function RequestDialog({ asset, onClose }: { asset: DriverOwnAsset; onClose: () => void }) {
  const { t } = useTranslation();
  const titleId = useId();
  const [kind, setKind] = useState<AssetRequestKind>("RETURN");
  const [note, setNote] = useState("");
  const [file, setFile] = useState<File | null>(null);
  // Diyalog başına bir anahtar: çift dokunuş aynı talebi döner.
  const [clientId] = useState(newClientId);
  const create = useCreateAssetRequest();

  const submit = (event: FormEvent) => {
    event.preventDefault();
    create.mutate({ id: asset.id, clientId, kind, note, file }, { onSuccess: onClose });
  };

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm" aria-labelledby={titleId}>
      <Box component="form" noValidate onSubmit={submit}>
        <DialogTitle id={titleId}>{t("driverSelf.assets.requestTitle")}</DialogTitle>
        <DialogContent>
          <Stack spacing={2}>
            <Typography>{asset.assetName}</Typography>
            <RadioGroup
              value={kind}
              onChange={(event) => setKind(event.target.value as AssetRequestKind)}
            >
              {KINDS.map((value) => (
                <FormControlLabel
                  key={value}
                  value={value}
                  control={<Radio />}
                  label={t(`driverSelf.assets.kind.${value}`)}
                />
              ))}
            </RadioGroup>
            <TextField
              label={t("driverSelf.assets.note")}
              value={note}
              onChange={(event) => setNote(event.target.value)}
              multiline
              minRows={2}
              slotProps={{ htmlInput: { maxLength: 500 } }}
            />
            <Button variant="outlined" component="label">
              {file ? file.name : t("driverSelf.assets.optionalFile")}
              <input
                hidden
                type="file"
                accept={FILE_TYPES}
                onChange={(event) => setFile(event.target.files?.[0] ?? null)}
              />
            </Button>
            <Typography variant="body2" color="text.secondary">
              {t("driverSelf.assets.requestHint")}
            </Typography>
            {create.error && <ErrorState error={create.error} />}
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={onClose}>{t("driverSelf.keep")}</Button>
          <Button type="submit" variant="contained" disabled={create.isPending}>
            {t("driverSelf.assets.requestSend")}
          </Button>
        </DialogActions>
      </Box>
    </Dialog>
  );
}

/** Talebin şoföre görünen durumu; teklif edilen kesinti onaydan önce gösterilir (SFR-026 a). */
export function RequestLine({ request }: { request: AssetRequestResponse }) {
  const { t } = useTranslation();
  const deduction = request.deduction;
  return (
    <Stack spacing={0.5} sx={{ mt: 1 }}>
      <Typography variant="body2">
        <strong>{t(`driverSelf.assets.kind.${request.kind}`)}</strong> ·{" "}
        {t(`driverSelf.assets.requestStatus.${request.status}`)} ·{" "}
        {formatDateTime(request.createdAt)}
      </Typography>
      {request.note && (
        <Typography variant="body2" color="text.secondary">
          {request.note}
        </Typography>
      )}
      {request.status === "QUOTED" && (
        <Alert severity={deduction ? "warning" : "info"}>
          {deduction
            ? t(
                request.chargeDriver
                  ? "driverSelf.assets.deductionCharged"
                  : "driverSelf.assets.deduction",
                { amount: formatSelfAmount(deduction.amount, deduction.currency) },
              )
            : t("driverSelf.assets.noDeduction")}
        </Alert>
      )}
      {request.decisionNote && request.status !== "QUOTED" && (
        <Typography variant="body2">{request.decisionNote}</Typography>
      )}
      <ContextChatButton
        title={`${t("chat.context")} · ${request.assetName ?? ""}`}
        scope={{ side: "driver", contextType: "ASSET_REQUEST", contextId: request.id }}
      />
    </Stack>
  );
}

/** Hesabım › Zimmetim: üzerinizdeki ve geçmiş zimmetler, teslim onayı ve talepler. */
export function SelfAssetsPage() {
  const { t } = useTranslation();
  const assets = useMyAssets();
  const requests = useMyAssetRequests();
  const [receiving, setReceiving] = useState<DriverOwnAsset | null>(null);
  const [requesting, setRequesting] = useState<DriverOwnAsset | null>(null);
  const rows = assets.data;
  const list = useSelfListFilter(rows, {
    dateOf: (a) => a.assignedOn,
    searchOf: (a) => [a.assetName, a.assetCategory, a.serialNo, a.notes].filter(Boolean).join(" "),
  });
  const requestsOf = (id: string) =>
    (requests.data ?? []).filter((request) => request.assignmentId === id);

  return (
    <Stack spacing={2}>
      <SelfError error={assets.error} />
      {rows && rows.length === 0 && (
        <EmptyState
          dense
          title={t("driverSelf.assets.empty")}
          description={t("driverSelf.assets.emptyHint")}
        />
      )}
      {rows && rows.length > 0 && (
        <SelfListFilterBar
          from={list.from}
          onFromChange={list.setFrom}
          to={list.to}
          onToChange={list.setTo}
          query={list.query}
          onQueryChange={list.setQuery}
          pageSize={list.pageSize}
          onPageSizeChange={list.setPageSize}
          hasFilter={list.hasFilter}
          onClear={list.clear}
        />
      )}
      {list.pageItems.map((asset) => {
        const own = requestsOf(asset.id);
        const open = own.some((r) => r.status === "PENDING" || r.status === "QUOTED");
        return (
          <Section
            key={asset.id}
            title={asset.assetName}
            action={
              <Chip
                size="small"
                color={TONE[asset.status]}
                label={t(`driverSelf.assets.status.${asset.status}`)}
              />
            }
          >
            {asset.assetCategory && <Typography>{asset.assetCategory}</Typography>}
            <Typography variant="body2" color="text.secondary">
              {[
                asset.serialNo && `${t("driverSelf.assets.serial")}: ${asset.serialNo}`,
                `${t("driverSelf.assets.quantity")}: ${asset.quantity}`,
                t("driverSelf.assets.assignedOn", { date: formatDate(asset.assignedOn) }),
                asset.closedOn &&
                  t("driverSelf.assets.closedOn", { date: formatDate(asset.closedOn) }),
              ]
                .filter(Boolean)
                .join(" · ")}
            </Typography>
            {asset.notes && <Typography variant="body2">{asset.notes}</Typography>}
            {asset.receivedAt && (
              <Typography variant="body2" color="success.main">
                {t("driverSelf.assets.received", { at: formatDateTime(asset.receivedAt) })}
              </Typography>
            )}
            {own.map((request) => (
              <RequestLine key={request.id} request={request} />
            ))}
            {asset.status === "ACTIVE" && (
              <Stack direction="row" spacing={1} sx={{ mt: 1 }} flexWrap="wrap">
                {!asset.receivedAt && (
                  <Button variant="contained" onClick={() => setReceiving(asset)}>
                    {t("driverSelf.assets.receive")}
                  </Button>
                )}
                {!open && (
                  <Button onClick={() => setRequesting(asset)}>
                    {t("driverSelf.assets.request")}
                  </Button>
                )}
              </Stack>
            )}
          </Section>
        );
      })}
      {rows && rows.length > 0 && (
        <SelfListPagination
          total={list.total}
          start={list.start}
          end={list.end}
          page={list.page}
          totalPages={list.totalPages}
          onPageChange={list.setPage}
          hasFilter={list.hasFilter}
        />
      )}
      {receiving && <ReceiveDialog asset={receiving} onClose={() => setReceiving(null)} />}
      {requesting && <RequestDialog asset={requesting} onClose={() => setRequesting(null)} />}
    </Stack>
  );
}
