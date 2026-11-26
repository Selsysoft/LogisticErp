import { Chip, Stack, Typography } from "@mui/material";
import { useTranslation } from "react-i18next";
import { EmptyState } from "../../components/EmptyState";
import { formatDate } from "../finance/common";
import { useMyAssets } from "./api";
import { Section, SelfError } from "./parts";
import type { DriverOwnAsset } from "./types";

const TONE: Record<DriverOwnAsset["status"], "info" | "default" | "error"> = {
  ACTIVE: "info",
  RETURNED: "default",
  LOST: "error",
  SCRAPPED: "default",
};

/** Hesabım › Zimmetim: üzerinizdeki ve geçmiş zimmetler. */
export function SelfAssetsPage() {
  const { t } = useTranslation();
  const assets = useMyAssets();
  const rows = assets.data;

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
      {rows?.map((asset) => (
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
        </Section>
      ))}
    </Stack>
  );
}
