import { Box, Button, Chip, Paper, Stack, Tooltip, Typography } from "@mui/material";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiGet, apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import { orNull } from "../crm/common";
import {
  DataTable,
  FieldDef,
  FormDialog,
  formatDate,
  QueryState,
  SectionHeader,
  useCan,
  useConfirm,
} from "../finance/common";
import { documentTypeNames, useDocumentTypes } from "./personnelApi";
import { DriverDocument, DriverPersonalData } from "./personnelTypes";
import { Driver, DriverAssignment } from "./types";

const P = "fleet.personnel";

/** Eksik zorunlu belge rozeti (2.9): metinli; eksik tiplerin adları ipucunda ve ekran okuyucuda. */
export function MissingDocumentsBadge({ codes }: { codes: string[] }) {
  const { t } = useTranslation();
  const types = useDocumentTypes(false);
  if (codes.length === 0) {
    return (
      <Chip size="small" color="success" variant="outlined" label={t(`${P}.badge.complete`)} />
    );
  }
  const names = documentTypeNames(codes, types.data).join(", ");
  return (
    <Tooltip title={t(`${P}.badge.missingList`, { names })} describeChild>
      <Chip
        size="small"
        color="error"
        tabIndex={0}
        label={t(`${P}.badge.missing`, { count: codes.length })}
      />
    </Tooltip>
  );
}

/** Kişisel bilgiler (2.4, 2.10): yalnız maskeli; düz değer FLEET_EDIT ile istenir ve denetlenir. */
export function PersonalSection({ driver }: { driver: Driver }) {
  const { t } = useTranslation();
  const canEdit = useCan("FLEET_EDIT");
  const reveal = useMutation({
    mutationFn: () => apiGet<DriverPersonalData>(`/fleet/drivers/${driver.id}/personal-data`),
  });
  const rows: [string, string][] = [
    [t(`${P}.field.hireDate`), driver.hireDate ? formatDate(driver.hireDate) : "—"],
    [t(`${P}.field.nationality`), driver.nationality ?? "—"],
    [t(`${P}.field.nationalId`), reveal.data?.nationalId ?? driver.nationalIdMasked ?? "—"],
    [
      t(`${P}.field.address`),
      reveal.data
        ? (reveal.data.address ?? "—")
        : driver.hasAddress
          ? t(`${P}.field.hasAddress`)
          : t(`${P}.field.noAddress`),
    ],
  ];
  return (
    <Box>
      <SectionHeader title={t(`${P}.section.personal`)}>
        {canEdit && !reveal.data && (driver.nationalIdMasked || driver.hasAddress) && (
          <Tooltip title={t(`${P}.action.showPersonalHelp`)} describeChild>
            <Button variant="outlined" onClick={() => reveal.mutate()} disabled={reveal.isPending}>
              {t(`${P}.action.showPersonal`)}
            </Button>
          </Tooltip>
        )}
      </SectionHeader>
      {reveal.isError && <ErrorState error={reveal.error} />}
      <Paper variant="outlined" sx={{ p: 2 }}>
        <Stack component="dl" spacing={1} sx={{ m: 0 }}>
          {rows.map(([label, value]) => (
            <Stack key={label} direction="row" spacing={2}>
              <Typography component="dt" sx={{ minWidth: 160, color: "text.secondary" }}>
                {label}
              </Typography>
              <Typography component="dd" sx={{ m: 0 }}>
                {value}
              </Typography>
            </Stack>
          ))}
        </Stack>
      </Paper>
    </Box>
  );
}

/** Personel belgeleri (2.9): tipe bağlı; süreli tipte bitiş zorunlu, süresizde girilmez. */
export function PersonnelDocumentsSection({ driverId }: { driverId: string }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const types = useDocumentTypes(true);
  const [editing, setEditing] = useState<DriverDocument | "new" | null>(null);
  const { ask, dialog } = useConfirm({
    title: t(`${P}.action.deleteDocument`),
    confirm: t(`${P}.action.delete`),
    cancel: t("common.cancel"),
  });
  const documents = useQuery({
    queryKey: ["fleet", "personnel-documents", driverId],
    queryFn: () => apiGet<DriverDocument[]>(`/fleet/drivers/${driverId}/personnel-documents`),
  });
  const refresh = () => client.invalidateQueries({ queryKey: ["fleet"] });
  const remove = useMutation({
    mutationFn: (id: string) => apiRequest("DELETE", `/fleet/personnel-documents/${id}`),
    onSuccess: refresh,
  });

  const fields: FieldDef[] = [
    ...(editing === "new"
      ? [
          {
            name: "documentTypeId",
            label: t(`${P}.field.documentType`),
            type: "select" as const,
            required: true,
            options: (types.data ?? []).map((type) => ({ value: type.id, label: type.name })),
          },
        ]
      : []),
    {
      name: "number",
      label: t(`${P}.field.number`),
      defaultValue: editing && editing !== "new" ? (editing.number ?? "") : "",
    },
    {
      name: "issuedOn",
      label: t(`${P}.field.issuedOn`),
      type: "date",
      defaultValue: editing && editing !== "new" ? (editing.issuedOn ?? "") : "",
    },
    {
      name: "expiresOn",
      label: t(`${P}.field.expiresOn`),
      type: "date",
      helperText: t(`${P}.field.expiryHelp`),
      defaultValue: editing && editing !== "new" ? (editing.expiresOn ?? "") : "",
    },
    {
      name: "note",
      label: t(`${P}.field.note`),
      defaultValue: editing && editing !== "new" ? (editing.note ?? "") : "",
    },
  ];

  return (
    <Box>
      <SectionHeader title={t(`${P}.section.personnelDocuments`)}>
        {canEdit && (
          <Button variant="outlined" onClick={() => setEditing("new")}>
            {t(`${P}.action.addDocument`)}
          </Button>
        )}
      </SectionHeader>
      {remove.isError && <ErrorState error={remove.error} />}
      <QueryState isPending={documents.isPending} error={documents.error} />
      {documents.data && (
        <DataTable
          rows={documents.data}
          rowKey={(row) => row.id}
          columns={[
            { id: "type", header: t(`${P}.field.documentType`), render: (r) => r.documentTypeName },
            { id: "number", header: t(`${P}.field.number`), render: (r) => r.number },
            {
              id: "issuedOn",
              header: t(`${P}.field.issuedOn`),
              render: (r) => (r.issuedOn ? formatDate(r.issuedOn) : "—"),
            },
            {
              id: "expiresOn",
              header: t(`${P}.field.expiresOn`),
              render: (r) => (r.expiresOn ? formatDate(r.expiresOn) : t(`${P}.noExpiry`)),
            },
            { id: "note", header: t(`${P}.field.note`), render: (r) => r.note },
            {
              id: "actions",
              header: "",
              align: "right",
              render: (r) =>
                canEdit && (
                  <Stack direction="row" spacing={1} sx={{ justifyContent: "flex-end" }}>
                    <Button
                      size="small"
                      aria-label={`${r.documentTypeName} ${t("common.edit")}`}
                      onClick={() => setEditing(r)}
                    >
                      {t("common.edit")}
                    </Button>
                    <Button
                      size="small"
                      color="error"
                      aria-label={`${r.documentTypeName} ${t(`${P}.action.delete`)}`}
                      onClick={async () => {
                        if (
                          await ask(`${r.documentTypeName} — ${t(`${P}.action.deleteConfirm`)}`)
                        ) {
                          remove.mutate(r.id);
                        }
                      }}
                    >
                      {t(`${P}.action.delete`)}
                    </Button>
                  </Stack>
                ),
            },
          ]}
        />
      )}
      {editing && (
        <FormDialog
          title={t(editing === "new" ? `${P}.action.addDocument` : `${P}.action.editDocument`)}
          fields={fields}
          onClose={() => setEditing(null)}
          onSubmit={(values) => {
            const body = {
              documentTypeId: editing === "new" ? values.documentTypeId : editing.documentTypeId,
              number: orNull(values.number),
              issuedOn: orNull(values.issuedOn),
              expiresOn: orNull(values.expiresOn),
              note: orNull(values.note),
            };
            return editing === "new"
              ? apiRequest("POST", `/fleet/drivers/${driverId}/personnel-documents`, body)
              : apiRequest("PUT", `/fleet/personnel-documents/${editing.id}`, body);
          }}
          onSaved={() => {
            setEditing(null);
            void refresh();
          }}
        />
      )}
      {dialog}
    </Box>
  );
}

/** Sürücünün araç eşleme geçmişi (2.1 uçları; yalnız okuma). */
export function VehicleHistorySection({ driverId }: { driverId: string }) {
  const { t } = useTranslation();
  const history = useQuery({
    queryKey: ["fleet", "driver-vehicles", driverId],
    queryFn: () => apiGet<DriverAssignment[]>(`/fleet/drivers/${driverId}/vehicles`),
  });
  return (
    <Box>
      <SectionHeader title={t(`${P}.section.vehicles`)} />
      <QueryState isPending={history.isPending} error={history.error} />
      {history.data && (
        <DataTable
          rows={history.data}
          rowKey={(row) => row.id}
          columns={[
            { id: "vehicle", header: t(`${P}.field.vehicle`), render: (r) => r.vehiclePlate },
            {
              id: "validFrom",
              header: t(`${P}.field.validFrom`),
              render: (r) => formatDate(r.validFrom),
            },
            {
              id: "validTo",
              header: t(`${P}.field.validTo`),
              render: (r) => (r.validTo ? formatDate(r.validTo) : t(`${P}.field.current`)),
            },
            { id: "note", header: t(`${P}.field.note`), render: (r) => r.note },
          ]}
        />
      )}
    </Box>
  );
}
