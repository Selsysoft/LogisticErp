import { Button, Chip, Stack } from "@mui/material";
import { apiDownload } from "../../../api/client";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import {
  completenessStatusDef,
  completenessStatusField,
  missingTypeDef,
  missingTypeField,
} from "../../../components/completeness/completenessFacets";
import { MissingStatusIcon } from "../../../components/completeness/MissingStatusIcon";
import {
  type ClientFacetAccessors,
  useClientFacets,
  useClientPaging,
} from "../../../components/filters/clientFacets";
import { FacetFilterBar, type FacetFilterConfig } from "../../../components/filters/FacetFilterBar";
import { UrlSearchField } from "../../../components/filters/UrlSearchField";
import { PageHeader } from "../../../components/PageHeader";
import { DataTable, formatDate, QueryState, useCan } from "../../finance/common";
import { FleetBox } from "../vehicleForm";
import { type AssetAssignment, useAssignmentList } from "./assetApi";
import { AssignAssetDialog } from "./AssignAssetDialog";
import { CloseAssignmentDialog } from "./CloseAssignmentDialog";
import { DeductionReverseAction, ReverseDeductionDialog } from "./ReverseDeductionDialog";

const S = "assets.assignments";
const SEARCH_KEY = "ara";

const STATUS_COLOR: Record<AssetAssignment["status"], "info" | "success" | "error" | "default"> = {
  ACTIVE: "info",
  RETURNED: "success",
  LOST: "error",
  SCRAPPED: "default",
};

function useAssignmentFilter(): FacetFilterConfig {
  const { t } = useTranslation();
  return {
    cards: [
      { field: "asset", urlKey: "demirbas", apiParam: "assetId", label: t(`${S}.facet.asset`) },
      { field: "status", urlKey: "durum", apiParam: "status", label: t(`${S}.facet.status`) },
      { field: "plate", urlKey: "plaka", apiParam: "vehicleId", label: t(`${S}.facet.plate`) },
      { field: "driver", urlKey: "surucu", apiParam: "driverId", label: t(`${S}.facet.driver`) },
      completenessStatusDef(t),
      missingTypeDef(t),
    ],
    extra: [{ urlKey: SEARCH_KEY, apiParam: "search" }],
  };
}

/**
 * Zimmet listesi (P7-F5, 8.5): aramalı dinamik süzgeç (demirbaş, durum, araç, sürücü, eksik durumu),
 * eksik durum ikonu, "Zimmet ver" ve etkin zimmette "Kapat" (iade/kayıp/hurda + dosya).
 */
export function AssignmentsListPage() {
  const { t } = useTranslation();
  const [params] = useSearchParams();
  const canEdit = useCan("FLEET_EDIT");
  const [assigning, setAssigning] = useState(false);
  const [closing, setClosing] = useState<AssetAssignment | null>(null);
  const [reversing, setReversing] = useState<AssetAssignment | null>(null);
  const assignments = useAssignmentList(params.get(SEARCH_KEY) ?? "");
  const config = useAssignmentFilter();

  const accessors: ClientFacetAccessors<AssetAssignment> = {
    fields: {
      asset: { value: (r) => r.assetName },
      status: {
        value: (r) => r.status,
        label: (v) => t(`assets.assignmentStatus.${v}`),
        options: ["ACTIVE", "RETURNED", "LOST", "SCRAPPED"],
      },
      plate: { value: (r) => r.plate },
      driver: { value: (r) => r.driverName },
      completeness: completenessStatusField<AssetAssignment>((r) => r.missing, t),
      missingCode: missingTypeField<AssetAssignment>((r) => r.missing, t),
    },
  };
  const filter = useClientFacets(
    assignments.data?.content,
    assignments.data?.totalElements,
    config,
    accessors,
  );
  const paging = useClientPaging(filter.rows, params.toString());
  const narrowed =
    !!params.get(SEARCH_KEY) || filter.rows.length !== (assignments.data?.content.length ?? 0);
  const assignButton = canEdit ? (
    <Button variant="contained" onClick={() => setAssigning(true)}>
      {t("assets.assign.title")}
    </Button>
  ) : undefined;

  return (
    <>
      <PageHeader title={t(`${S}.title`)} subtitle={t(`${S}.subtitle`)} module={t("nav.fleet")} />
      <Stack spacing={2}>
        <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
          <UrlSearchField id="zimmet-ara" urlKey={SEARCH_KEY} label={t(`${S}.search`)} />
          {assignButton}
        </Stack>
        <FacetFilterBar id="zimmet-suzgec" config={config} client={filter.state} />
        <FleetBox tone="primary">
          <QueryState isPending={assignments.isPending} error={assignments.error} />
          {assignments.data && (
            <DataTable
              rows={paging.pageRows}
              rowKey={(row) => row.id}
              pagination={paging.pagination}
              empty={
                narrowed
                  ? { title: t(`${S}.emptyFiltered`), description: t(`${S}.emptyFilteredHint`) }
                  : {
                      title: t(`${S}.empty`),
                      description: t(`${S}.emptyHint`),
                      action: assignButton,
                    }
              }
              columns={[
                { id: "asset", header: t(`${S}.col.asset`), render: (r) => r.assetName },
                {
                  id: "target",
                  header: t(`${S}.col.target`),
                  render: (r) => [r.plate, r.driverName].filter(Boolean).join(" · ") || "—",
                },
                {
                  id: "quantity",
                  header: t(`${S}.col.quantity`),
                  align: "right",
                  render: (r) => r.quantity,
                },
                {
                  id: "assignedOn",
                  header: t(`${S}.col.assignedOn`),
                  render: (r) => formatDate(r.assignedOn),
                },
                {
                  id: "closedOn",
                  header: t(`${S}.col.closedOn`),
                  render: (r) => (r.closedOn ? formatDate(r.closedOn) : "—"),
                },
                {
                  id: "status",
                  header: t(`${S}.col.status`),
                  render: (r) => (
                    <Chip
                      size="small"
                      color={STATUS_COLOR[r.status]}
                      label={t(`assets.assignmentStatus.${r.status}`)}
                    />
                  ),
                },
                {
                  id: "completeness",
                  header: t("completeness.column"),
                  render: (r) => <MissingStatusIcon missing={r.missing} />,
                },
                {
                  id: "actions",
                  header: "",
                  render: (r) => (
                    <>
                      <Button
                        size="small"
                        aria-label={t(`${S}.sheetFor`, { name: r.assetName })}
                        onClick={() =>
                          void apiDownload(
                            `/fleet/asset-assignments/${r.id}/pdf`,
                            "zimmet-tutanagi.pdf",
                          )
                        }
                      >
                        {t(`${S}.sheet`)}
                      </Button>
                      {canEdit && r.status === "ACTIVE" && (
                        <Button
                          size="small"
                          aria-label={t(`${S}.closeFor`, { name: r.assetName })}
                          onClick={() => setClosing(r)}
                        >
                          {t(`${S}.close`)}
                        </Button>
                      )}
                      <DeductionReverseAction assignment={r} onReverse={setReversing} />
                    </>
                  ),
                },
              ]}
            />
          )}
        </FleetBox>
      </Stack>
      {assigning && <AssignAssetDialog onClose={() => setAssigning(false)} />}
      {closing && <CloseAssignmentDialog assignment={closing} onClose={() => setClosing(null)} />}
      {reversing && (
        <ReverseDeductionDialog assignment={reversing} onClose={() => setReversing(null)} />
      )}
    </>
  );
}
