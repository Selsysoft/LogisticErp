import { Button, Link, Stack, TextField } from "@mui/material";
import { keepPreviousData, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link as RouterLink, useParams } from "react-router-dom";
import { apiGet, apiRequest } from "../../api/client";
import { FilesSection } from "../crm/FilesSection";
import {
  DataTable,
  FieldDef,
  FormDialog,
  QueryState,
  SectionHeader,
  today,
  useBranchOptions,
  useCan,
  usePaging,
} from "../finance/common";
import { companyOfBranch, fundsOfCompany } from "../finance/branchOptions";
import { Page } from "../finance/types";
import { BlocksSection, DocumentsSection } from "./ResourceSections";
import { Driver, FleetOptions } from "./types";
import { DriverUserSection } from "./DriverUserSection";
import { driverPayload, driverSearchTerm } from "./driverForm";
import {
  MissingDocumentsBadge,
  PersonalSection,
  PersonnelDocumentsSection,
  VehicleHistorySection,
} from "./DriverSections";

const P = "fleet.personnel";

const STATUSES = ["ACTIVE", "ON_LEAVE", "LEFT"];

function useDriverFields(driver?: Driver): FieldDef[] {
  const { t } = useTranslation();
  const { optionsFor } = useBranchOptions();
  const fields: FieldDef[] = [
    {
      name: "fullName",
      label: t("crm.field.fullName"),
      required: true,
      defaultValue: driver?.fullName ?? "",
    },
    { name: "phone", label: t("crm.field.phone"), defaultValue: driver?.phone ?? "" },
    {
      name: "licenseClass",
      label: t("fleet.field.licenseClass"),
      defaultValue: driver?.licenseClass ?? "",
    },
    {
      name: "status",
      label: t("finance.field.status"),
      type: "select",
      required: true,
      defaultValue: driver?.status ?? "ACTIVE",
      options: STATUSES.map((value) => ({ value, label: t(`fleet.driverStatus.${value}`) })),
    },
    {
      // 2.4: iş yeri zorunlu (sunucu @NotNull; şubesiz sürücü kapsam dışı kalırdı).
      name: "branchId",
      label: t("finance.field.branch"),
      type: "select",
      required: true,
      helperText: t(`${P}.field.branchHelp`),
      defaultValue: driver?.branchId ?? "",
      options: optionsFor(driver?.branchId),
    },
    {
      name: "hireDate",
      label: t(`${P}.field.hireDate`),
      type: "date",
      defaultValue: driver?.hireDate ?? "",
    },
    {
      name: "nationality",
      label: t(`${P}.field.nationality`),
      helperText: t(`${P}.field.nationalityHelp`),
      defaultValue: driver ? (driver.nationality ?? "") : "TR",
    },
    {
      // 2.10: düz değer forma gelmez; düzenlemede boş = kayıtlı değer korunur.
      name: "nationalId",
      label: t(`${P}.field.nationalId`),
      helperText: driver?.nationalIdMasked
        ? `${driver.nationalIdMasked} · ${t(`${P}.field.nationalIdKeepHelp`)}`
        : t(`${P}.field.nationalIdHelp`),
    },
    ...(driver?.nationalIdMasked
      ? [
          {
            name: "clearNationalId",
            label: t(`${P}.field.clearNationalId`),
            type: "checkbox" as const,
          },
        ]
      : []),
    {
      name: "address",
      label: t(`${P}.field.address`),
      helperText: driver?.hasAddress ? t(`${P}.field.addressKeepHelp`) : undefined,
    },
    ...(driver?.hasAddress
      ? [{ name: "clearAddress", label: t(`${P}.field.clearAddress`), type: "checkbox" as const }]
      : []),
  ];
  return driver
    ? fields
    : [{ name: "code", label: t("finance.field.code"), required: true }, ...fields];
}

export function DriversPage() {
  const { t } = useTranslation();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const paging = usePaging();
  const [search, setSearch] = useState("");
  const [adding, setAdding] = useState(false);
  const fields = useDriverFields();

  const drivers = useQuery({
    queryKey: ["fleet", "drivers", search, paging.page, paging.size],
    queryFn: () =>
      apiGet<Page<Driver>>(
        `/fleet/drivers?page=${paging.page}&size=${paging.size}&sort=fullName&search=${encodeURIComponent(driverSearchTerm(search))}`,
      ),
    placeholderData: keepPreviousData,
  });

  return (
    <>
      <SectionHeader title={t("fleet.tabs.drivers")}>
        <TextField
          size="small"
          label={t("finance.field.search")}
          helperText={t(`${P}.field.searchHelp`)}
          slotProps={{ htmlInput: { spellCheck: false } }}
          value={search}
          onChange={(event) => {
            setSearch(event.target.value);
            paging.setPage(0);
          }}
        />
        {canEdit && (
          <Button variant="contained" onClick={() => setAdding(true)}>
            {t("fleet.action.newDriver")}
          </Button>
        )}
      </SectionHeader>
      <QueryState isPending={drivers.isPending} error={drivers.error} />
      {drivers.data && (
        <DataTable
          rows={drivers.data.content}
          rowKey={(row) => row.id}
          columns={[
            { id: "code", header: t("finance.field.code"), render: (r) => r.code },
            {
              id: "fullName",
              header: t("crm.field.fullName"),
              render: (r) => (
                <Link component={RouterLink} to={`/fleet/drivers/${r.id}`}>
                  {r.fullName}
                </Link>
              ),
            },
            { id: "phone", header: t("crm.field.phone"), render: (r) => r.phone },
            // 2.10: listede yalnız maskeli değer.
            {
              id: "nationalId",
              header: t(`${P}.field.nationalId`),
              render: (r) => r.nationalIdMasked ?? "—",
            },
            {
              id: "licenseClass",
              header: t("fleet.field.licenseClass"),
              render: (r) => r.licenseClass,
            },
            {
              id: "status",
              header: t("finance.field.status"),
              render: (r) => t(`fleet.driverStatus.${r.status}`),
            },
            {
              id: "documents",
              header: t(`${P}.field.documents`),
              render: (r) => <MissingDocumentsBadge codes={r.missingDocumentTypes ?? []} />,
            },
          ]}
          pagination={{
            count: drivers.data.totalElements,
            page: paging.page,
            size: paging.size,
            onPage: paging.setPage,
            onSize: paging.setSize,
          }}
        />
      )}
      {adding && (
        <FormDialog
          title={t("fleet.action.newDriver")}
          fields={fields}
          onClose={() => setAdding(false)}
          onSubmit={(values, flags) =>
            apiRequest("POST", "/fleet/drivers", {
              code: values.code,
              ...driverPayload(values, flags),
            })
          }
          onSaved={() => {
            setAdding(false);
            void client.invalidateQueries({ queryKey: ["fleet"] });
          }}
        />
      )}
    </>
  );
}

function AdvanceDialog({ driverId, onClose }: { driverId: string; onClose: () => void }) {
  const { t } = useTranslation();
  const client = useQueryClient();
  const [idempotencyKey] = useState(() => crypto.randomUUID());
  const { branches, optionsFor } = useBranchOptions();
  const options = useQuery({
    queryKey: ["fleet", "options"],
    queryFn: () => apiGet<FleetOptions>("/fleet/options"),
  });
  if (!branches.data || !options.data) {
    return null;
  }
  const funds = options.data.funds;
  return (
    <FormDialog
      title={t("fleet.action.giveAdvance")}
      fields={[
        {
          name: "branchId",
          label: t("finance.field.branch"),
          type: "select",
          required: true,
          options: optionsFor(),
        },
        {
          name: "fundAccountId",
          label: t("fleet.field.fund"),
          type: "select",
          required: true,
          // Yalnız seçili iş yerinin şirketinin fonları (12.1a §6.13 deseni).
          optionsFrom: (values) =>
            fundsOfCompany(
              funds,
              companyOfBranch(branches.data, String(values.branchId ?? "")),
            ).map((fund) => ({ value: fund.id, label: fund.label })),
        },
        { name: "amount", label: t("finance.field.amount"), type: "amount", required: true },
        {
          name: "date",
          label: t("finance.field.date"),
          type: "date",
          required: true,
          defaultValue: today(),
        },
        { name: "description", label: t("finance.field.description") },
      ]}
      onClose={onClose}
      onSubmit={(values) =>
        apiRequest(
          "POST",
          `/fleet/drivers/${driverId}/advances`,
          {
            branchId: values.branchId,
            fundAccountId: values.fundAccountId,
            money: {
              amount: values.amount,
              currency: funds.find((fund) => fund.id === values.fundAccountId)?.currency,
            },
            date: values.date,
            description: values.description || null,
          },
          { "Idempotency-Key": idempotencyKey },
        )
      }
      onSaved={() => {
        onClose();
        void client.invalidateQueries({ queryKey: ["finance"] });
      }}
    />
  );
}

export function DriverDetailPage() {
  const { t } = useTranslation();
  const { id = "" } = useParams();
  const client = useQueryClient();
  const canEdit = useCan("FLEET_EDIT");
  const [editing, setEditing] = useState(false);

  const driver = useQuery({
    queryKey: ["fleet", "drivers", "detail", id],
    queryFn: () => apiGet<Driver>(`/fleet/drivers/${id}`),
  });
  const fields = useDriverFields(driver.data);
  const [advancing, setAdvancing] = useState(false);

  return (
    <Stack spacing={4}>
      <QueryState isPending={driver.isPending} error={driver.error} />
      {driver.data && (
        <SectionHeader
          title={`${driver.data.code} · ${driver.data.fullName} · ${t(`fleet.driverStatus.${driver.data.status}`)}`}
        >
          <MissingDocumentsBadge codes={driver.data.missingDocumentTypes ?? []} />
          {canEdit && (
            <Button variant="outlined" onClick={() => setAdvancing(true)}>
              {t("fleet.action.giveAdvance")}
            </Button>
          )}
          {canEdit && (
            <Button variant="outlined" onClick={() => setEditing(true)}>
              {t("common.edit")}
            </Button>
          )}
        </SectionHeader>
      )}
      {driver.data && <PersonalSection driver={driver.data} />}
      {id && <DriverUserSection driverId={id} />}
      {advancing && <AdvanceDialog driverId={id} onClose={() => setAdvancing(false)} />}
      {id && <PersonnelDocumentsSection driverId={id} />}
      <DocumentsSection subject="DRIVER" id={id} />
      {id && <VehicleHistorySection driverId={id} />}
      <BlocksSection subject="DRIVER" id={id} />
      {id && <FilesSection ownerType="DRIVER" ownerId={id} editPermission="FLEET_EDIT" />}
      {editing && driver.data && (
        <FormDialog
          title={t("common.edit")}
          fields={fields}
          onClose={() => setEditing(false)}
          onSubmit={(values, flags) =>
            apiRequest("PUT", `/fleet/drivers/${id}`, driverPayload(values, flags))
          }
          onSaved={() => {
            setEditing(false);
            void client.invalidateQueries({ queryKey: ["fleet"] });
          }}
        />
      )}
    </Stack>
  );
}
