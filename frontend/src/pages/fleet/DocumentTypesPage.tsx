import { Button, Chip, FormControlLabel, Stack, Switch } from "@mui/material";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { apiRequest } from "../../api/client";
import { ErrorState } from "../../components/ErrorState";
import {
  DataTable,
  FieldDef,
  FormDialog,
  QueryState,
  SectionHeader,
  useCan,
  useConfirm,
} from "../finance/common";
import { useDocumentTypes } from "./personnelApi";
import { PersonnelDocumentType } from "./personnelTypes";

const P = "fleet.personnel";

/** Evet/Hayır hücresi: metinli etiket (durum yalnız renkle verilmez). */
function Flag({ value }: { value: boolean }) {
  const { t } = useTranslation();
  return (
    <Chip
      size="small"
      variant="outlined"
      color={value ? "primary" : "default"}
      label={t(value ? `${P}.yes` : `${P}.no`)}
    />
  );
}

/**
 * Personel belge tipi tanımı (DA-2 2.9). Yazma uçları sunucuda FLEET_EDIT + tüm iş yerleri ister;
 * LIMITED kullanıcıda düğmeler görünse de sunucu 403 döner ve hata gösterilir.
 */
export function DocumentTypesPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const [showInactive, setShowInactive] = useState(false);
  const [editing, setEditing] = useState<PersonnelDocumentType | "new" | null>(null);
  const types = useDocumentTypes(!showInactive);
  const { ask, dialog } = useConfirm({
    title: t(`${P}.action.deleteType`),
    confirm: t(`${P}.action.delete`),
    cancel: t("common.cancel"),
  });
  const refresh = () =>
    client.invalidateQueries({ queryKey: ["fleet", "personnel-document-types"] });
  const remove = useMutation({
    mutationFn: (id: string) => apiRequest("DELETE", `/fleet/personnel-document-types/${id}`),
    onSuccess: refresh,
  });

  const current = editing && editing !== "new" ? editing : null;
  const fields: FieldDef[] = [
    ...(editing === "new"
      ? [
          {
            name: "code",
            label: t(`${P}.field.code`),
            required: true,
            helperText: t(`${P}.field.codeHelp`),
          },
        ]
      : []),
    {
      name: "name",
      label: t(`${P}.field.name`),
      required: true,
      defaultValue: current?.name ?? "",
    },
    {
      name: "warningDays",
      label: t(`${P}.field.warningDays`),
      type: "integer",
      required: true,
      defaultValue: String(current?.warningDays ?? 30),
    },
    {
      name: "hasExpiry",
      label: t(`${P}.field.hasExpiry`),
      type: "checkbox",
      defaultValue: current?.hasExpiry ?? true,
    },
    {
      name: "required",
      label: t(`${P}.field.required`),
      type: "checkbox",
      defaultValue: current?.required ?? false,
    },
    {
      name: "driverOnly",
      label: t(`${P}.field.driverOnly`),
      type: "checkbox",
      defaultValue: current?.driverOnly ?? false,
    },
    ...(current
      ? [
          {
            name: "active",
            label: t(`${P}.field.active`),
            type: "checkbox" as const,
            defaultValue: current.active,
          },
        ]
      : []),
  ];

  return (
    <>
      <SectionHeader title={t(`${P}.section.documentTypes`)}>
        <FormControlLabel
          control={
            <Switch
              checked={showInactive}
              onChange={(event) => setShowInactive(event.target.checked)}
            />
          }
          label={t(`${P}.action.showInactive`)}
        />
        {canEdit && (
          <Button variant="contained" onClick={() => setEditing("new")}>
            {t(`${P}.action.newType`)}
          </Button>
        )}
      </SectionHeader>
      {remove.isError && <ErrorState error={remove.error} />}
      <QueryState isPending={types.isPending} error={types.error} />
      {types.data && (
        <DataTable
          rows={types.data}
          rowKey={(row) => row.id}
          columns={[
            { id: "code", header: t(`${P}.field.code`), render: (r) => r.code },
            { id: "name", header: t(`${P}.field.name`), render: (r) => r.name },
            {
              id: "hasExpiry",
              header: t(`${P}.field.hasExpiry`),
              render: (r) => <Flag value={r.hasExpiry} />,
            },
            {
              id: "warningDays",
              header: t(`${P}.field.warningDays`),
              align: "right",
              render: (r) => (r.hasExpiry ? r.warningDays : "—"),
            },
            {
              id: "required",
              header: t(`${P}.field.required`),
              render: (r) => <Flag value={r.required} />,
            },
            {
              id: "driverOnly",
              header: t(`${P}.field.driverOnly`),
              render: (r) => <Flag value={r.driverOnly} />,
            },
            {
              id: "active",
              header: t(`${P}.field.active`),
              render: (r) => <Flag value={r.active} />,
            },
            {
              id: "actions",
              header: "",
              align: "right",
              render: (r) =>
                canEdit && (
                  <Stack direction="row" spacing={1} sx={{ justifyContent: "flex-end" }}>
                    <Button
                      size="small"
                      aria-label={`${r.name} ${t("common.edit")}`}
                      onClick={() => setEditing(r)}
                    >
                      {t("common.edit")}
                    </Button>
                    <Button
                      size="small"
                      color="error"
                      aria-label={`${r.name} ${t(`${P}.action.delete`)}`}
                      onClick={async () => {
                        if (await ask(`${r.name} — ${t(`${P}.action.deleteConfirm`)}`)) {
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
          title={t(editing === "new" ? `${P}.action.newType` : `${P}.action.editType`)}
          fields={fields}
          onClose={() => setEditing(null)}
          onSubmit={(values, flags) => {
            const body = {
              name: values.name,
              hasExpiry: flags.hasExpiry,
              warningDays: Number(values.warningDays),
              required: flags.required,
              driverOnly: flags.driverOnly,
            };
            return editing === "new"
              ? apiRequest("POST", "/fleet/personnel-document-types", {
                  code: values.code.toUpperCase(),
                  ...body,
                })
              : apiRequest("PUT", `/fleet/personnel-document-types/${editing.id}`, {
                  ...body,
                  active: flags.active,
                });
          }}
          onSaved={() => {
            setEditing(null);
            void refresh();
          }}
        />
      )}
      {dialog}
    </>
  );
}
