import { createColumnHelper } from "@tanstack/react-table";
import { CSSProperties, useMemo } from "react";
import { useTranslation } from "react-i18next";
import { Link } from "react-router-dom";
import { useCan } from "../../../../pages/finance/common";
import type { ExpenseType } from "../../../../pages/finance/types";
import { ZtoDataTable } from "../../../components";
import { ZTO_FINANS_BASE } from "../../navItems";
import { useZtoRootClass } from "../../ZtoRootClassContext";
import { EXPENSE_TYPES_SLUG, useExpenseTypes } from "./expenseTypesLogic";

const column = createColumnHelper<ExpenseType>();
const HEADER_ROW: CSSProperties = {
  margin: 2,
  display: "flex",
  justifyContent: "space-between",
  flexDirection: "row",
  alignItems: "center",
};
const ALIGN: CSSProperties = { alignItems: "center" };
const TITLE: CSSProperties = { margin: 0, alignItems: "center" };

/**
 * Masraf Türleri listesi (ZTO Views/ExpenseTypes/Index.cshtml). Sunucu yalnız listeleme ve ekleme
 * sunar: düzenleme, pasife alma ve silme düğmesi çizilmez (kullanılan türün silinmemesi böylece
 * garantidir). "Yeni Kayıt" FINANCE_MANAGE ister.
 */
export function ExpenseTypesPage() {
  useZtoRootClass("zto-page-expense-types");
  const { t } = useTranslation("ztoFinans");
  const k = (key: string) => t(`expenseTypes.list.${key}`);
  const canManage = useCan("FINANCE_MANAGE");
  const types = useExpenseTypes();
  const rows = useMemo(() => types.data ?? [], [types.data]);

  const columns = useMemo(
    () => [
      column.accessor("name", { id: "name", header: t("expenseTypes.list.name") }),
      column.accessor("code", { id: "key", header: t("expenseTypes.list.key") }),
    ],
    [t],
  );

  return (
    <>
      <br />
      <div className="row">
        <div className="col-xl-12">
          <section className="card custom-card">
            <header className="card-header custom-card-header">
              <div style={HEADER_ROW}>
                <div style={ALIGN}>
                  <h5 style={TITLE}>
                    {k("title")} &nbsp;
                    <i className="fas fa-tags" aria-hidden="true" />
                  </h5>
                </div>
                {canManage && (
                  <Link
                    to={`${ZTO_FINANS_BASE}/${EXPENSE_TYPES_SLUG}/yeni`}
                    className="btn btn-primary"
                  >
                    <i className="fas fa-plus" aria-hidden="true" /> {k("newRecord")}
                  </Link>
                )}
              </div>
            </header>
            <div className="card-body">
              {types.isError && (
                <div className="alert alert-danger" role="alert">
                  {types.error.message}
                </div>
              )}
              {!types.isPending && !types.isError && rows.length === 0 && (
                <p className="text-muted" role="status">
                  {k("empty")}
                  {canManage && (
                    <>
                      {" "}
                      <Link to={`${ZTO_FINANS_BASE}/${EXPENSE_TYPES_SLUG}/yeni`}>
                        {k("emptyAdd")}
                      </Link>
                    </>
                  )}
                </p>
              )}
              <div className="table-responsive">
                <ZtoDataTable
                  id="dataTable"
                  tableClassName="table table-hover"
                  columns={columns}
                  data={rows}
                  order={[{ id: "name", desc: false }]}
                  getRowId={(row) => row.id}
                  processing={types.isPending}
                />
              </div>
            </div>
          </section>
        </div>
      </div>
    </>
  );
}
