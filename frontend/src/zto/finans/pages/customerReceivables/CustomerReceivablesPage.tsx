import { createColumnHelper } from "@tanstack/react-table";
import { CSSProperties, useEffect, useMemo } from "react";
import { useTranslation } from "react-i18next";
import { Link } from "react-router-dom";
import { useAuthStore } from "../../../../auth/authStore";
import {
  useCustomerReceivables,
  type CustomerReceivableRow,
} from "../../../../pages/finance/customerReceivablesApi";
import { ZtoDataTable, currencySymbol, formatDate, formatN2 } from "../../../components";
import { accountTransactionsPath, collectionsPath } from "../../navItems";
import { useZtoRootClass } from "../../ZtoRootClassContext";
import { EXPENSE_EXPORT_BUTTONS } from "../expenses/GeneralExpensesPage";
import { netClass, rowId, totalRecords, totalsByCurrency } from "./customerReceivablesLogic";

const column = createColumnHelper<CustomerReceivableRow>();

// ZTO AccountCredits/Index.cshtml satır içi stilleri.
const INDUSTRY: CSSProperties = { color: "#007bff" };
const BRANCH: CSSProperties = { color: "#0056b3", textDecoration: "none" };
const WORKPLACE: CSSProperties = { color: "#007bff" };
const HEADER_ROW: CSSProperties = {
  margin: 2,
  display: "flex",
  justifyContent: "space-between",
  flexDirection: "row",
  alignItems: "center",
};
const ALIGN_CENTER: CSSProperties = { alignItems: "center" };
const TITLE: CSSProperties = { margin: 0, alignItems: "center" };
const FOOTER_LINE: CSSProperties = { marginBottom: 3 };

function Money({
  amount,
  currency,
  className,
}: {
  amount: number;
  currency: string;
  className?: string;
}) {
  const symbol = currencySymbol(currency);
  if (amount === 0) return <span className="text-muted">0 {symbol}</span>;
  return (
    <strong className={className}>
      {formatN2(amount)} <span className="currency-symbol">{symbol}</span>
    </strong>
  );
}

/**
 * Müşteri Alacak Hesapları (ZTO Views/AccountCredits/Index.cshtml; P9-Z1, DA 11.31). Müşteri carisi
 * × para birimi özeti `GET /finance/customer-receivables`: kayıt sayısı, toplam alacak, tahsilat, net
 * alacak, ilk/son alacak tarihi; alt satırda para birimi başına toplamlar. ZTO "Detayları Gör" kendi
 * alacak düzenleme sayfasını açar; burada alacak kayıtları defterden düzenlenmez (ters kayıt kuralı),
 * bağlantı carinin hareketlerine (para birimi seçili) gider.
 */
export function CustomerReceivablesPage() {
  useZtoRootClass("zto-page-account-credits");
  const { t } = useTranslation("ztoFinans");
  const k = (key: string) => t(`accounts.receivables.${key}`);
  const fullName = useAuthStore((state) => state.me?.fullName ?? "");
  const query = useCustomerReceivables();
  const rows = useMemo(() => query.data ?? [], [query.data]);
  const totals = useMemo(() => totalsByCurrency(rows), [rows]);

  useEffect(() => {
    document.title = t("accounts.receivables.pageTitle");
  }, [t]);

  const columns = useMemo(() => {
    const h = (key: string) => t(`accounts.receivables.${key}`);
    const money = (row: CustomerReceivableRow, amount: number) =>
      `${formatN2(amount)} ${currencySymbol(row.currency)}`;
    return [
      column.accessor("accountName", {
        id: "customer",
        header: h("customer"),
        meta: {
          searchValue: (_v: string, row: CustomerReceivableRow) =>
            `${row.accountName} ${row.accountCode}`,
        },
        cell: ({ row }) => (
          <>
            <strong>{row.original.accountName}</strong>
            <br />
            <small className="text-muted">
              {h("idLabel")}: {row.original.accountCode}
            </small>
          </>
        ),
      }),
      column.accessor("recordCount", {
        id: "recordCount",
        header: h("recordCount"),
        cell: ({ getValue }) => <span className="badge badge-info">{getValue()}</span>,
      }),
      column.accessor("receivableTotal", {
        id: "receivableTotal",
        header: h("totalAmount"),
        meta: { exportValue: (row: CustomerReceivableRow) => money(row, row.receivableTotal) },
        cell: ({ row }) => (
          <Money amount={row.original.receivableTotal} currency={row.original.currency} />
        ),
      }),
      column.accessor("collectionTotal", {
        id: "collectionTotal",
        header: h("collections"),
        meta: { exportValue: (row: CustomerReceivableRow) => money(row, row.collectionTotal) },
        cell: ({ row }) => (
          <Money
            amount={row.original.collectionTotal}
            currency={row.original.currency}
            className="text-success"
          />
        ),
      }),
      column.accessor("netAmount", {
        id: "netAmount",
        header: h("netAmount"),
        meta: { exportValue: (row: CustomerReceivableRow) => money(row, row.netAmount) },
        cell: ({ row }) => (
          <Money
            amount={row.original.netAmount}
            currency={row.original.currency}
            className={netClass(row.original.netAmount)}
          />
        ),
      }),
      column.accessor((row) => row.firstDate ?? "", {
        id: "firstDate",
        header: h("firstDate"),
        meta: { exportValue: (row: CustomerReceivableRow) => formatDate(row.firstDate) },
        cell: ({ row }) => formatDate(row.original.firstDate),
      }),
      column.accessor((row) => row.lastDate ?? "", {
        id: "lastDate",
        header: h("lastDate"),
        meta: { exportValue: (row: CustomerReceivableRow) => formatDate(row.lastDate) },
        cell: ({ row }) => formatDate(row.original.lastDate),
      }),
      column.display({
        id: "actions",
        header: h("actions"),
        enableSorting: false,
        meta: { searchable: false, exportable: false },
        cell: ({ row }) => (
          <Link
            to={accountTransactionsPath(row.original.accountId, {
              currency: row.original.currency,
            })}
            className="btn btn-info btn-sm"
            aria-label={`${h("details")}: ${row.original.accountName} (${row.original.currency})`}
          >
            <i className="fas fa-eye" aria-hidden="true" /> {h("details")}
          </Link>
        ),
      }),
    ];
  }, [t]);

  const totalCell = (pick: (x: (typeof totals)[number]) => number, cls: (n: number) => string) =>
    totals.length === 0 ? (
      <strong>-</strong>
    ) : (
      totals.map((x) => (
        <div key={x.currency} style={FOOTER_LINE}>
          <strong className={cls(pick(x))}>
            {formatN2(pick(x))} {currencySymbol(x.currency)}
          </strong>
        </div>
      ))
    );

  const footer = (
    <tr>
      <td />
      <td>
        <strong>{totalRecords(rows).toLocaleString("tr-TR")}</strong>
      </td>
      <td className="toplam-alacak">
        {totalCell(
          (x) => x.receivable,
          () => "text-primary",
        )}
      </td>
      <td className="toplam-tahsilat">
        {totalCell(
          (x) => x.collection,
          () => "text-success",
        )}
      </td>
      <td className="net-alacak">{totalCell((x) => x.net, netClass)}</td>
      <td />
      <td />
      <td />
    </tr>
  );

  return (
    <>
      <br />
      <div className="col-md-12">
        <br />
        <div className="row">
          <div className="col-md-7">
            <div className="content">
              <h5>
                <i className="fas fa-credit-card" aria-hidden="true" /> <b>{k("heading")}</b>
              </h5>
              <hr />
            </div>
          </div>
          <div className="col-md-2">
            <div className="mt-2">
              <div className="d-flex justify-content-between align-items-start">
                <div className="me-3 mr-2">
                  <i className="fas fa-industry fa-2x" style={INDUSTRY} aria-hidden="true" />
                </div>
                <div className="text-end flex-grow-1">
                  <span className="d-block mb-1 fw-bold" style={BRANCH}>
                    <i className="fas fa-map-marker-alt me-1" aria-hidden="true" />{" "}
                    {t("common.allBranches")}
                  </span>
                  <small className="d-block fw-bold" style={WORKPLACE}>
                    <i className="fas fa-globe me-1" aria-hidden="true" />{" "}
                    {t("common.allWorkPlaces")}
                  </small>
                </div>
              </div>
              <hr />
            </div>
          </div>
          <div className="col-md-3">
            <div className="welcome">
              <div className="welcome-content">
                {t("common.hello")},{" "}
                <b>
                  {fullName} ({t("common.financeRole")})
                </b>
              </div>
              <div className="welcome-content lower-opacity">{k("welcomeSub")}</div>
            </div>
          </div>
        </div>
        <br />
        <div className="row">
          <div className="col-xl-12">
            <section className="card custom-card account-credits-card">
              <header className="card-header custom-card-header">
                <div style={HEADER_ROW}>
                  <div style={ALIGN_CENTER}>
                    <h6 id="accountCreditsTitle" style={TITLE}>
                      <i className="fas fa-list-ul" aria-hidden="true" /> {k("cardTitle")}
                    </h6>
                  </div>
                  <div>
                    <Link to={collectionsPath()} className="btn btn-info btn-sm">
                      <i className="fas fa-wallet me-1" aria-hidden="true" /> {k("collections")}
                    </Link>
                  </div>
                </div>
              </header>
              <div className="card-body">
                {query.isError && (
                  <div className="alert alert-danger" role="alert">
                    {k("loadFailed")} {query.error.message}
                  </div>
                )}
                <div className="table-responsive">
                  <ZtoDataTable
                    id="dataTable"
                    tableClassName="table table-hover"
                    columns={columns}
                    data={rows}
                    getRowId={rowId}
                    order={[{ id: "customer", desc: false }]}
                    dom={'<"row"<"col-sm-2"l><"col-sm-4"B><"col-sm-6 text-right"f>>rtip'}
                    lengthMenu={[10, 25, 50, 100, -1]}
                    pageLength={50}
                    buttons={EXPENSE_EXPORT_BUTTONS}
                    exportTitle={k("pdfTitle")}
                    processing={query.isPending}
                    emptyText={k("empty")}
                    footer={footer}
                  />
                </div>
              </div>
            </section>
          </div>
        </div>
      </div>
    </>
  );
}
