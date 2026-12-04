import { Button, Chip, Stack } from "@mui/material";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";
import { PageHeader } from "../../../components/PageHeader";
import { DataTable, QueryState, useCan } from "../../finance/common";
import { formatDateTime } from "../../operations/common";
import { FleetBox } from "../vehicleForm";
import { NEW_PROVIDER, PROVIDER_PARAM, TrackingProviderDrawer } from "./TrackingProviderDrawer";
import { useTrackingProviders } from "./trackingProviderApi";

const P = "trackingProviders";

/**
 * Araç takip sağlayıcıları (DA-21a; 2026-12-03 kararı 2): Arvento kullanıcı adı ve PIN'leri burada
 * girilir, araç kartında sağlayıcı + cihaz no seçilen araçların konumu otomatik çekilir.
 */
export function TrackingProvidersPage() {
  const { t } = useTranslation();
  const canEdit = useCan("FLEET_EDIT");
  const [params, setParams] = useSearchParams();
  const providers = useTrackingProviders();
  const drawerId = params.get(PROVIDER_PARAM);

  const writeDrawer = (id: string | null) =>
    setParams((previous) => {
      const next = new URLSearchParams(previous);
      if (id) next.set(PROVIDER_PARAM, id);
      else next.delete(PROVIDER_PARAM);
      return next;
    });
  const addButton = canEdit ? (
    <Button variant="contained" onClick={() => writeDrawer(NEW_PROVIDER)}>
      {t(`${P}.add`)}
    </Button>
  ) : undefined;

  return (
    <>
      <PageHeader title={t(`${P}.title`)} subtitle={t(`${P}.subtitle`)} module={t("nav.fleet")} />
      <Stack spacing={2}>
        {addButton && <Stack direction="row">{addButton}</Stack>}
        <FleetBox tone="primary">
          <QueryState isPending={providers.isPending} error={providers.error} />
          {providers.data && (
            <DataTable
              rows={providers.data}
              rowKey={(row) => row.id}
              onRowClick={(row) => writeDrawer(row.id)}
              selectedKey={drawerId}
              empty={{
                title: t(`${P}.empty`),
                description: t(`${P}.emptyHint`),
                action: addButton,
              }}
              columns={[
                {
                  id: "name",
                  header: t(`${P}.col.name`),
                  render: (r) => (
                    <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                      <span>{r.name}</span>
                      {!r.enabled && <Chip size="small" label={t(`${P}.inactive`)} />}
                    </Stack>
                  ),
                },
                { id: "kind", header: t(`${P}.col.kind`), render: (r) => t(`${P}.kind.${r.kind}`) },
                {
                  id: "vehicles",
                  header: t(`${P}.col.vehicles`),
                  align: "right",
                  render: (r) => `${r.vehicleCount} (${r.vehiclesWithDevice})`,
                },
                {
                  id: "polling",
                  header: t(`${P}.col.polling`),
                  render: (r) =>
                    r.pollingEnabled
                      ? t(`${P}.everyMinutes`, { count: r.pollMinutes })
                      : t(`${P}.off`),
                },
                {
                  id: "lastPoll",
                  header: t(`${P}.col.lastPoll`),
                  render: (r) =>
                    r.lastPolledAt ? formatDateTime(r.lastPolledAt) : t(`${P}.never`),
                },
                {
                  id: "status",
                  header: t(`${P}.col.status`),
                  render: (r) =>
                    r.lastStatus ? (
                      <Chip
                        size="small"
                        color={r.lastStatus === "OK" ? "success" : "error"}
                        label={t(`${P}.status.${r.lastStatus}`)}
                        title={r.lastMessage ?? undefined}
                      />
                    ) : (
                      ""
                    ),
                },
              ]}
            />
          )}
        </FleetBox>
      </Stack>
      <TrackingProviderDrawer
        id={drawerId}
        providers={providers.data ?? []}
        onClose={() => writeDrawer(null)}
        onSelect={(id) => writeDrawer(id)}
      />
    </>
  );
}
