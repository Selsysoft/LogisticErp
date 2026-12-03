import DeleteOutlineIcon from "@mui/icons-material/DeleteOutline";
import EditOutlinedIcon from "@mui/icons-material/EditOutlined";
import {
  Box,
  Button,
  Chip,
  FormControlLabel,
  IconButton,
  Stack,
  Switch,
  Typography,
  useMediaQuery,
  useTheme,
} from "@mui/material";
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
import { INTL_COUNTRIES, PersonnelDocumentType } from "./personnelTypes";
import { Column } from "../finance/common";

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
 *
 * Liste ilkesi muafiyeti (Paket 13): belge türü tanımları küçük, sınırlı bir tanım listesidir
 * (birkaç düzine); aramalı süzgeç yerine "pasifleri göster" anahtarı yeterlidir.
 */
export function DocumentTypesPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  // P4b-F2: dar ekranda evet/hayır kolonları tek "Özellikler" hücresinde, eylemler simge düğmesi.
  const narrow = useMediaQuery(useTheme().breakpoints.down("sm"));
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
    {
      name: "requiredInternational",
      label: t(`${P}.field.requiredInternational`),
      type: "checkbox",
      defaultValue: current?.requiredInternational ?? false,
      helperText: t(`${P}.field.requiredInternationalHelp`),
    },
    // "Bu belge şu ülkelere uygun" (2026-12-03): hiçbiri seçilmezse tüm yurt dışı seferler.
    ...INTL_COUNTRIES.map((code) => ({
      name: `country_${code}`,
      label: t(`${P}.country.${code}`),
      type: "checkbox" as const,
      defaultValue: (current?.internationalCountries ?? "").split(",").includes(code),
      visibleWhen: (values: Record<string, string | boolean>) =>
        values.requiredInternational === true,
    })),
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

  const internationalOf = (r: PersonnelDocumentType) =>
    `${t(`${P}.field.requiredInternational`)}: ${
      r.internationalCountries
        ? r.internationalCountries.split(",").join(", ")
        : t(`${P}.field.allCountries`)
    }`;
  const editLabel = (r: PersonnelDocumentType) => `${r.name} ${t("common.edit")}`;
  const deleteLabel = (r: PersonnelDocumentType) => `${r.name} ${t(`${P}.action.delete`)}`;
  const confirmDelete = async (r: PersonnelDocumentType) => {
    if (await ask(`${r.name} — ${t(`${P}.action.deleteConfirm`)}`)) {
      remove.mutate(r.id);
    }
  };
  const flagsOf = (r: PersonnelDocumentType) =>
    [
      r.hasExpiry ? `${t(`${P}.field.hasExpiry`)} · ${r.warningDays}` : null,
      r.required ? t(`${P}.field.required`) : null,
      r.driverOnly ? t(`${P}.field.driverOnly`) : null,
      r.requiredInternational ? internationalOf(r) : null,
      r.active ? null : t("fleet.overview.passive"),
    ].filter((flag): flag is string => flag !== null);
  const narrowColumns: Column<PersonnelDocumentType>[] = [
    {
      id: "name",
      header: t(`${P}.field.name`),
      render: (r) => (
        <Box>
          <Typography variant="body2">{r.name}</Typography>
          <Typography variant="caption" color="text.secondary">
            {r.code}
          </Typography>
        </Box>
      ),
    },
    {
      id: "flags",
      header: t("fleet.overview.properties"),
      render: (r) => (
        <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: "wrap" }}>
          {flagsOf(r).map((flag) => (
            <Chip key={flag} size="small" variant="outlined" label={flag} />
          ))}
        </Stack>
      ),
    },
    {
      id: "actions",
      header: "",
      align: "right",
      render: (r) =>
        canEdit && (
          <Stack direction="row" sx={{ justifyContent: "flex-end" }}>
            <IconButton size="small" aria-label={editLabel(r)} onClick={() => setEditing(r)}>
              <EditOutlinedIcon fontSize="small" />
            </IconButton>
            <IconButton
              size="small"
              color="error"
              aria-label={deleteLabel(r)}
              onClick={() => void confirmDelete(r)}
            >
              <DeleteOutlineIcon fontSize="small" />
            </IconButton>
          </Stack>
        ),
    },
  ];
  const wideColumns: Column<PersonnelDocumentType>[] = [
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
      id: "international",
      header: t(`${P}.field.international`),
      render: (r) =>
        r.requiredInternational
          ? r.internationalCountries
            ? r.internationalCountries.split(",").join(", ")
            : t(`${P}.field.allCountries`)
          : "—",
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
          columns={narrow ? narrowColumns : wideColumns}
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
              requiredInternational: flags.requiredInternational,
              internationalCountries: flags.requiredInternational
                ? INTL_COUNTRIES.filter((code) => flags[`country_${code}`]).join(",") || null
                : null,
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
