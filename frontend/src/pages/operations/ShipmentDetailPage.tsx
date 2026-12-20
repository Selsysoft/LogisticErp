import { Alert, Box, Button, Chip, Stack, Tab, Tabs, Typography } from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ReactNode, useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useParams, useSearchParams } from "react-router-dom";
import { apiDownload, apiGet, apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { PageHeader } from "../../components/PageHeader";
import { RecordTrail } from "../../components/RecordTrail";
import { SectionBox } from "../../components/SectionBox";
import { orNull } from "../crm/common";
import { PriceBreakdownTable } from "../crm/PriceBreakdownTable";
import { DataTable, FormDialog, QueryState, SectionHeader, useCan } from "../finance/common";
import { cancelModeOf, CancelShipmentDialog } from "./CancelShipmentDialog";
import { CargoSection } from "./CargoSection";
import { formatDateTime, STATUS_COLORS } from "./common";
import { EtaNotice } from "./EtaNotice";
import { CostsSection, InvoiceSection } from "./FinanceSections";
import { LegsSection } from "./LegsSection";
import { MovementsTab } from "./MovementsTab";
import { ProfitTab } from "./ProfitTab";
import { ShipmentDrawer } from "./ShipmentDrawer";
import { ShipmentFilesSection } from "./ShipmentFilesSection";
import { useShipmentDrawer } from "./shipmentDrawerParams";
import { PodSection } from "./PodSection";
import { DriverCollectionDialog } from "../fleet/DriverCollectionDialog";
import { Shipment, ShipmentDocument, ShipmentEvent } from "./types";
import { TrackingLinkDialog } from "./TrackingLinkDialog";

/** Çıkış ve varış ülkesi farklıysa CMR üç dilli ve Konvansiyon maddeli üretilir. */
function InternationalSection({ shipment }: { shipment: Shipment }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const [editing, setEditing] = useState(false);
  const field = (name: string) => t(`operations.field.${name}`);
  return (
    <Box>
      <SectionHeader title={t("operations.sections.international")}>
        {canDispatch && (
          <Button variant="outlined" onClick={() => setEditing(true)}>
            {t("common.edit")}
          </Button>
        )}
      </SectionHeader>
      {shipment.international ? (
        <Typography variant="body2">
          {shipment.originCountry} → {shipment.destinationCountry}
          {shipment.incoterm ? ` · ${shipment.incoterm}` : ""}
          {shipment.liabilityPolicy
            ? ` · ${field("liabilityPolicy")}: ${shipment.liabilityPolicy}`
            : ""}
        </Typography>
      ) : (
        <Typography variant="body2" color="text.secondary">
          {t("operations.notice.domestic")}
        </Typography>
      )}
      {editing && (
        <FormDialog
          title={t("operations.sections.international")}
          fields={[
            {
              name: "originCountry",
              label: field("originCountry"),
              required: true,
              defaultValue: shipment.originCountry ?? "TR",
              helperText: field("countryHelp"),
            },
            {
              name: "destinationCountry",
              label: field("destinationCountry"),
              required: true,
              defaultValue: shipment.destinationCountry ?? "",
            },
            { name: "incoterm", label: field("incoterm"), defaultValue: shipment.incoterm ?? "" },
            {
              name: "liabilityPolicy",
              label: field("liabilityPolicy"),
              defaultValue: shipment.liabilityPolicy ?? "",
            },
            {
              name: "senderInstructions",
              label: field("senderInstructions"),
              defaultValue: shipment.senderInstructions ?? "",
            },
            {
              name: "attachedDocuments",
              label: field("attachedDocuments"),
              defaultValue: shipment.attachedDocuments ?? "",
            },
          ]}
          onClose={() => setEditing(false)}
          onSubmit={(values) =>
            apiRequest("PUT", `/shipment/shipments/${shipment.id}/international`, {
              originCountry: values.originCountry.toUpperCase(),
              destinationCountry: values.destinationCountry.toUpperCase(),
              incoterm: orNull(values.incoterm),
              liabilityPolicy: orNull(values.liabilityPolicy),
              senderInstructions: orNull(values.senderInstructions),
              attachedDocuments: orNull(values.attachedDocuments),
            })
          }
          onSaved={() => {
            setEditing(false);
            void client.invalidateQueries({ queryKey: ["shipment"] });
          }}
        />
      )}
    </Box>
  );
}

/** Seferin araçlarının GPS'ten gelen son konumu. */
function LocationSection({ shipmentId }: { shipmentId: string }) {
  const { t } = useTranslation();
  const positions = useQuery({
    queryKey: ["shipment", "positions", shipmentId],
    queryFn: () =>
      apiGet<
        {
          vehicleId: string;
          plate: string;
          recordedAt: string;
          latitude: string;
          longitude: string;
          speedKmh: string | null;
        }[]
      >(`/integration/gps/shipments/${shipmentId}`),
  });
  if (!positions.data || positions.data.length === 0) {
    return null;
  }
  return (
    <Box>
      <SectionHeader title={t("operations.sections.location")} />
      {positions.data.map((row) => (
        <Typography key={row.vehicleId} variant="body2">
          {row.plate} · {formatDateTime(row.recordedAt)} · {row.latitude}, {row.longitude}
          {row.speedKmh ? ` · ${row.speedKmh} km/s` : ""}
        </Typography>
      ))}
      <EtaNotice shipmentId={shipmentId} />
    </Box>
  );
}

function DocumentsSection({ shipment }: { shipment: Shipment }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const key = ["shipment", "documents", shipment.id];
  const documents = useQuery({
    queryKey: key,
    queryFn: () => apiGet<ShipmentDocument[]>(`/shipment/shipments/${shipment.id}/documents`),
  });
  const refresh = () => client.invalidateQueries({ queryKey: key });
  const generate = useMutation({
    mutationFn: (type: "CMR" | "WAYBILL") =>
      apiRequest("POST", `/shipment/shipments/${shipment.id}/documents/${type}`),
    onSuccess: refresh,
  });
  const issue = useMutation({
    mutationFn: (id: string) => apiRequest("POST", `/shipment/documents/${id}/issue`),
    onSuccess: refresh,
  });
  const pdf = useMutation({
    mutationFn: (row: ShipmentDocument) =>
      apiDownload(`/shipment/documents/${row.id}/pdf`, `${row.number}.pdf`),
  });
  const error = generate.error ?? issue.error ?? pdf.error;

  return (
    <Box>
      <SectionHeader title={t("operations.sections.documents")}>
        {canDispatch && shipment.status !== "CANCELLED" && (
          <>
            <Button variant="outlined" onClick={() => generate.mutate("CMR")}>
              {t("operations.action.generateCmr")}
            </Button>
            <Button variant="outlined" onClick={() => generate.mutate("WAYBILL")}>
              {t("operations.action.generateWaybill")}
            </Button>
          </>
        )}
      </SectionHeader>
      {error && <ErrorState error={error} />}
      <QueryState isPending={documents.isPending} error={documents.error} />
      <Alert severity="info" sx={{ mb: 2 }}>
        {t("operations.notice.notLegalWaybill")}
      </Alert>
      {documents.data && (
        <DataTable
          rows={documents.data}
          rowKey={(row) => row.id}
          columns={[
            {
              header: t("operations.field.type"),
              render: (r) => t(`operations.documentType.${r.type}`),
            },
            { header: t("finance.field.number"), render: (r) => r.number },
            {
              header: t("finance.field.status"),
              render: (r) => t(`operations.documentStatus.${r.status}`),
            },
            {
              header: t("common.actions"),
              align: "right",
              render: (r) => (
                <>
                  <Button size="small" onClick={() => pdf.mutate(r)}>
                    {t("operations.action.pdf")}
                  </Button>
                  {canDispatch && r.status === "DRAFT" && (
                    <Button size="small" onClick={() => issue.mutate(r.id)}>
                      {t("operations.action.issue")}
                    </Button>
                  )}
                </>
              ),
            },
          ]}
        />
      )}
    </Box>
  );
}

function TimelineSection({ shipmentId }: { shipmentId: string }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const [adding, setAdding] = useState(false);
  const key = ["shipment", "timeline", shipmentId];
  const events = useQuery({
    queryKey: key,
    queryFn: () => apiGet<ShipmentEvent[]>(`/shipment/shipments/${shipmentId}/timeline`),
  });

  return (
    <Box>
      <SectionHeader title={t("operations.sections.timeline")}>
        {canDispatch && (
          <Button variant="outlined" onClick={() => setAdding(true)}>
            {t("operations.action.addEvent")}
          </Button>
        )}
      </SectionHeader>
      <QueryState isPending={events.isPending} error={events.error} />
      {events.data && (
        <DataTable
          rows={events.data}
          rowKey={(row) => row.id}
          columns={[
            { header: t("operations.field.when"), render: (r) => formatDateTime(r.createdAt) },
            {
              header: t("operations.field.type"),
              render: (r) => (
                <Chip
                  size="small"
                  color={r.type === "EXCEPTION" ? "error" : "default"}
                  label={t(`operations.eventType.${r.type}`)}
                />
              ),
            },
            {
              header: t("finance.field.status"),
              render: (r) => (r.toStatus ? t(`operations.status.${r.toStatus}`) : ""),
            },
            { header: t("operations.field.message"), render: (r) => r.message },
            { header: t("operations.field.createdBy"), render: (r) => r.createdBy },
          ]}
        />
      )}
      {adding && (
        <FormDialog
          title={t("operations.action.addEvent")}
          fields={[
            {
              name: "type",
              label: t("operations.field.type"),
              type: "select",
              required: true,
              defaultValue: "EXCEPTION",
              options: ["EXCEPTION", "NOTE"].map((value) => ({
                value,
                label: t(`operations.eventType.${value}`),
              })),
            },
            { name: "message", label: t("operations.field.message"), required: true },
          ]}
          onClose={() => setAdding(false)}
          onSubmit={(values) =>
            apiRequest("POST", `/shipment/shipments/${shipmentId}/events`, values)
          }
          onSaved={() => {
            setAdding(false);
            void client.invalidateQueries({ queryKey: key });
          }}
        />
      )}
    </Box>
  );
}

/** Sağdaki sekmeler; adresteki `bolum` anahtarı (çekmecenin `sekme` anahtarıyla çakışmaz). */
const DETAIL_TABS = ["ilerleyis", "yuk", "gider", "karlilik", "hareketler", "belgeler"] as const;
type DetailTab = (typeof DETAIL_TABS)[number];
const TAB_KEY = "bolum";
const TAB_LABEL: Record<DetailTab, string> = {
  ilerleyis: "operations.detail.tabs.flow",
  yuk: "operations.detail.tabs.cargo",
  gider: "operations.detail.tabs.costs",
  karlilik: "operations.detail.tabs.profit",
  hareketler: "shipmentMovements.tab",
  belgeler: "operations.detail.tabs.documents",
};

function SummaryRow({ label, children }: { label: string; children: ReactNode }) {
  return (
    <Box>
      <Typography component="dt" variant="body2" color="text.secondary">
        {label}
      </Typography>
      <Typography component="dd" variant="body2" sx={{ m: 0, overflowWrap: "anywhere" }}>
        {children}
      </Typography>
    </Box>
  );
}

export function ShipmentDetailPage() {
  const { t } = useTranslation();
  const { id = "" } = useParams();
  const client = useQueryClient();
  const canDispatch = useCan("SHIPMENT_DISPATCH");
  const canInvoice = useCan("SHIPMENT_INVOICE");
  const canFleetEdit = useCan("FLEET_EDIT");
  const canPay = useCan("FINANCE_PAYMENT_CREATE");
  const canCollect = canFleetEdit || canPay || canDispatch;
  const [cancelling, setCancelling] = useState(false);
  const [tracking, setTracking] = useState(false);
  const [collecting, setCollecting] = useState(false);
  const [search, setSearch] = useSearchParams();
  const drawer = useShipmentDrawer();
  const shipment = useQuery({
    queryKey: ["shipment", "detail", id],
    queryFn: () => apiGet<Shipment>(`/shipment/shipments/${id}`),
  });
  const refresh = () => client.invalidateQueries({ queryKey: ["shipment"] });
  const move = useMutation({
    mutationFn: (status: string) =>
      apiRequest("POST", `/shipment/shipments/${id}/status`, { status }),
    onSuccess: refresh,
  });

  if (!shipment.data) {
    return <QueryState isPending={shipment.isPending} error={shipment.error} />;
  }
  const data = shipment.data;
  const driverLeg = data.legs.find((leg) => leg.driverId !== null);
  // DA-1 1.2: sıradaki adım sunucunun kural tablosundan; izin yoksa düğme pasif ve neden yazılı.
  const steps = data.nextSteps ?? [];
  const primary = steps.find((step) => step.primary && step.action === "STATUS");
  // P4-UI2a: fatura yetkisiyle kısmi bedelle iptal, yoksa durum ucundaki yalın iptal.
  const cancelMode = cancelModeOf(steps, canDispatch, canInvoice);
  const requested = search.get(TAB_KEY);
  const tab: DetailTab = DETAIL_TABS.find((value) => value === requested) ?? "ilerleyis";
  const selectTab = (next: DetailTab) =>
    setSearch(
      (current) => {
        const params = new URLSearchParams(current);
        if (next === "ilerleyis") {
          params.delete(TAB_KEY);
        } else {
          params.set(TAB_KEY, next);
        }
        return params;
      },
      { replace: true },
    );

  // P5-F2b (T3): sayfa başlığı + kırıntı; solda özet kutusu, sağda sekmeli kutu (05 §5 detay kalıbı).
  // İlerleyiş sekmesi (varsayılan) seferin yürütüldüğü bölümleri bir arada tutar: atama → teslim
  // kanıtı → fatura → zaman çizelgesi; e2e akışı sekme değiştirmeden ilerler.
  return (
    <>
      <PageHeader
        title={`${data.number} · ${data.accountName}`}
        module={t("nav.operations")}
        trail={[
          { label: t("operations.tabs.shipments"), to: "/operations" },
          { label: data.number },
        ]}
      />
      <Box
        sx={{
          display: "grid",
          gap: 2,
          alignItems: "start",
          gridTemplateColumns: { xs: "minmax(0, 1fr)", lg: "minmax(0, 1fr) minmax(0, 3fr)" },
        }}
      >
        <SectionBox title={t("operations.detail.summary")} tone="primary">
          <Stack spacing={2}>
            <Box>
              <Chip
                color={STATUS_COLORS[data.status]}
                label={t(`operations.status.${data.status}`)}
              />
            </Box>
            {canDispatch && primary && (
              <Stack spacing={0.5}>
                <Button
                  variant="contained"
                  disabled={!primary.allowed || move.isPending}
                  onClick={() => move.mutate(primary.target)}
                >
                  {t(`operations.action.to.${primary.target}`)}
                </Button>
                {!primary.allowed && primary.reason && (
                  <Typography variant="body2" color="text.secondary">
                    {primary.reason}
                  </Typography>
                )}
              </Stack>
            )}
            {move.isError && <ErrorState error={move.error} />}
            <Box component="dl" sx={{ display: "grid", gap: 1.5, m: 0 }}>
              <SummaryRow label={t("operations.detail.customer")}>{data.accountName}</SummaryRow>
              <SummaryRow label={t("operations.detail.route")}>
                {data.origin} → {data.destination}
              </SummaryRow>
              <SummaryRow label={t("operations.detail.period")}>
                {formatDateTime(data.plannedPickup)} – {formatDateTime(data.plannedDelivery)}
              </SummaryRow>
              <SummaryRow label={t("operations.field.shipperName")}>
                {data.shipperName ?? "—"}
              </SummaryRow>
              <SummaryRow label={t("operations.field.consigneeName")}>
                {data.consigneeName ?? "—"}
              </SummaryRow>
            </Box>
            <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
              <Button variant="outlined" onClick={() => drawer.open(id, "genel")}>
                {t("operations.action.edit")}
              </Button>
              <Button variant="outlined" onClick={() => setTracking(true)}>
                {t("tracking.link.open")}
              </Button>
              {driverLeg?.driverId && (
                <>
                  <Button
                    variant="outlined"
                    component={RouterLink}
                    to={`/fleet/drivers/${driverLeg.driverId}`}
                  >
                    {t("fleet.tabs.drivers")}
                  </Button>
                  <Button variant="outlined" component={RouterLink} to="/driver-desk">
                    {t("nav.driverDesk")}
                  </Button>
                </>
              )}
              {canCollect && driverLeg?.driverId && (
                <Button variant="outlined" onClick={() => setCollecting(true)}>
                  {t("fleet.action.collectFromCustomer")}
                </Button>
              )}
              {cancelMode && (
                <Button color="error" onClick={() => setCancelling(true)}>
                  {t("operations.action.cancel")}
                </Button>
              )}
            </Stack>
          </Stack>
        </SectionBox>
        <SectionBox disablePadding>
          <Tabs
            value={tab}
            onChange={(_, next: DetailTab) => selectTab(next)}
            aria-label={t("operations.detail.tabsLabel")}
            variant="scrollable"
            allowScrollButtonsMobile
            sx={{ borderBottom: 1, borderColor: "divider", px: 1 }}
          >
            {DETAIL_TABS.map((value) => (
              <Tab
                key={value}
                value={value}
                id={`sefer-bolum-${value}`}
                aria-controls={`sefer-bolum-panel-${value}`}
                label={t(TAB_LABEL[value])}
              />
            ))}
          </Tabs>
          <Box
            role="tabpanel"
            id={`sefer-bolum-panel-${tab}`}
            aria-labelledby={`sefer-bolum-${tab}`}
            sx={{ p: 2 }}
          >
            <Stack spacing={4}>
              {tab === "ilerleyis" && (
                <>
                  <LegsSection shipment={data} />
                  <LocationSection shipmentId={data.id} />
                  <PodSection shipment={data} />
                  <InvoiceSection shipment={data} />
                  <TimelineSection shipmentId={id} />
                </>
              )}
              {tab === "yuk" && (
                <>
                  <CargoSection shipment={data} />
                  <Box>
                    <SectionHeader title={t("operations.sections.price")} />
                    <PriceBreakdownTable price={data.breakdown} />
                  </Box>
                  <InternationalSection shipment={data} />
                </>
              )}
              {tab === "gider" && <CostsSection shipment={data} />}
              {tab === "karlilik" && <ProfitTab shipment={data} />}
              {tab === "hareketler" && <MovementsTab shipment={data} />}
              {tab === "belgeler" && (
                <>
                  <DocumentsSection shipment={data} />
                  <ShipmentFilesSection shipmentId={id} />
                </>
              )}
            </Stack>
          </Box>
        </SectionBox>
        <RecordTrail
          createdByName={data.createdByName}
          createdAt={data.createdAt}
          updatedByName={data.updatedByName}
          updatedAt={data.updatedAt}
        />
      </Box>
      <ShipmentDrawer />
      {tracking && (
        <TrackingLinkDialog
          shipmentId={id}
          canEdit={canDispatch && data.status !== "CANCELLED"}
          onClose={() => setTracking(false)}
        />
      )}
      {cancelling && cancelMode && (
        <CancelShipmentDialog
          shipment={data}
          mode={cancelMode}
          onClose={() => setCancelling(false)}
        />
      )}
      {collecting && driverLeg?.driverId && (
        <DriverCollectionDialog
          driverId={driverLeg.driverId}
          driverName={driverLeg.driverName ?? ""}
          defaultCustomerId={data.accountId}
          defaultShipmentId={data.id}
          defaultCurrency={data.total.currency}
          onClose={() => setCollecting(false)}
          onSaved={refresh}
        />
      )}
    </>
  );
}
