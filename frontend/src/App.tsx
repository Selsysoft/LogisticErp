import { lazy, Suspense, useEffect } from "react";
import { useTranslation } from "react-i18next";
import { Navigate, Route, Routes } from "react-router-dom";
import { useAuthStore } from "./auth/authStore";
import { LandingRedirect, RequireAuth, RequirePermission } from "./auth/guards";
import { MODULE_ITEMS } from "./components/AppShell";
import { EmptyState } from "./components/EmptyState";
import { lazyPage, PageLoading } from "./components/lazyPage";
import { ZtoRequirePermission } from "./zto/components/ZtoRequirePermission";
import { CustomsLayout } from "./pages/customs/CustomsLayout";
import { CrmLayout } from "./pages/crm/CrmLayout";
import { FinanceLayout } from "./pages/finance/FinanceLayout";
import { RequireFinanceFeature } from "./pages/finance/financeFeatures";
import { FleetLayout } from "./pages/fleet/FleetLayout";
import { ForgotPasswordPage } from "./pages/ForgotPasswordPage";
import { IntegrationsLayout } from "./pages/integrations/IntegrationsLayout";
import { LoginPage } from "./pages/LoginPage";
import { ModulePage } from "./pages/ModulePage";
import { OperationsLayout } from "./pages/operations/OperationsLayout";
import { ReportsLayout } from "./pages/reports/ReportsLayout";
import { SelfServiceLayout } from "./pages/selfservice/SelfServiceLayout";
import { ShellSwitch } from "./pages/selfservice/ShellSwitch";
import { SetPasswordPage } from "./pages/SetPasswordPage";
import { WarehouseLayout } from "./pages/warehouse/WarehouseLayout";

const ContractsPage = lazyPage(() => import("./pages/crm/ContractsPage"), "ContractsPage");
const TrackingPage = lazyPage(() => import("./pages/TrackingPage"), "TrackingPage");
const CrossingsPage = lazyPage(() => import("./pages/customs/CrossingsPage"), "CrossingsPage");
const DeclarationDetailPage = lazyPage(
  () => import("./pages/customs/DeclarationsPage"),
  "DeclarationDetailPage",
);
const DeclarationsPage = lazyPage(
  () => import("./pages/customs/DeclarationsPage"),
  "DeclarationsPage",
);
const PermitsPage = lazyPage(() => import("./pages/customs/PermitsPage"), "PermitsPage");
const TransitsPage = lazyPage(() => import("./pages/customs/TransitsPage"), "TransitsPage");
const CrmDashboardPage = lazyPage(() => import("./pages/crm/CrmDashboardPage"), "CrmDashboardPage");
const CustomerDetailPage = lazyPage(
  () => import("./pages/crm/CustomersPage"),
  "CustomerDetailPage",
);
const CustomersPage = lazyPage(() => import("./pages/crm/CustomersPage"), "CustomersPage");
const OpportunitiesPage = lazyPage(
  () => import("./pages/crm/OpportunitiesPage"),
  "OpportunitiesPage",
);
const PriceCalculatorPage = lazyPage(
  () => import("./pages/crm/PriceCalculatorPage"),
  "PriceCalculatorPage",
);
const QuoteDetailPage = lazyPage(() => import("./pages/crm/QuotesPage"), "QuoteDetailPage");
const QuotesPage = lazyPage(() => import("./pages/crm/QuotesPage"), "QuotesPage");
const TariffDetailPage = lazyPage(() => import("./pages/crm/TariffsPage"), "TariffDetailPage");
const TariffsPage = lazyPage(() => import("./pages/crm/TariffsPage"), "TariffsPage");
const AccountDetailPage = lazyPage(
  () => import("./pages/finance/AccountsPage"),
  "AccountDetailPage",
);
const AccountsPage = lazyPage(() => import("./pages/finance/AccountsPage"), "AccountsPage");
const DefinitionsPage = lazyPage(
  () => import("./pages/finance/DefinitionsPage"),
  "DefinitionsPage",
);
const FinanceDashboardPage = lazyPage(
  () => import("./pages/finance/FinanceDashboardPage"),
  "FinanceDashboardPage",
);
const FundDetailPage = lazyPage(() => import("./pages/finance/FundsPage"), "FundDetailPage");
const FundsPage = lazyPage(() => import("./pages/finance/FundsPage"), "FundsPage");
const InstrumentsPage = lazyPage(
  () => import("./pages/finance/InstrumentsPage"),
  "InstrumentsPage",
);
const InvoicesPage = lazyPage(() => import("./pages/finance/InvoicesPage"), "InvoicesPage");
const PaymentInstructionsPage = lazyPage(
  () => import("./pages/finance/PaymentInstructionsPage"),
  "PaymentInstructionsPage",
);
const JournalExportPage = lazyPage(
  () => import("./pages/finance/JournalExportPage"),
  "JournalExportPage",
);
const DailyRatesPage = lazyPage(() => import("./pages/finance/DailyRatesPage"), "DailyRatesPage");
const PersonnelPage = lazyPage(() => import("./pages/personnel/PersonnelPage"), "PersonnelPage");
const SalaryPage = lazyPage(() => import("./pages/personnel/SalaryPage"), "SalaryPage");
const PayrollPage = lazyPage(() => import("./pages/personnel/PayrollPage"), "PayrollPage");
const PerDiemPage = lazyPage(() => import("./pages/personnel/PerDiemPage"), "PerDiemPage");
const TimesheetPage = lazyPage(
  () => import("./pages/personnel/timesheet/TimesheetPage"),
  "TimesheetPage",
);
const TripsReportPage = lazyPage(
  () => import("./pages/reports/TripsReportPage"),
  "TripsReportPage",
);
const CustomersReportPage = lazyPage(
  () => import("./pages/reports/CustomersReportPage"),
  "CustomersReportPage",
);
const VehiclesReportPage = lazyPage(
  () => import("./pages/reports/VehiclesReportPage"),
  "VehiclesReportPage",
);
const FuelReportPage = lazyPage(() => import("./pages/reports/FuelReportPage"), "FuelReportPage");
const MaintenanceReportPage = lazyPage(
  () => import("./pages/reports/MaintenanceReportPage"),
  "MaintenanceReportPage",
);
const FinanceExtReportPage = lazyPage(
  () => import("./pages/reports/FinanceExtReportPage"),
  "FinanceExtReportPage",
);
const ManagementReportsPage = lazyPage(
  () => import("./pages/reports/management/ManagementReportsPage"),
  "ManagementReportsPage",
);
const PersonnelReportPage = lazyPage(
  () => import("./pages/reports/PersonnelReportPage"),
  "PersonnelReportPage",
);
const CrmImportPage = lazyPage(() => import("./pages/crm/CrmImportPage"), "CrmImportPage");
const CompletenessReportPage = lazyPage(
  () => import("./pages/reports/CompletenessReportPage"),
  "CompletenessReportPage",
);
const ApprovalsPage = lazyPage(() => import("./pages/finance/ApprovalsPage"), "ApprovalsPage");
const PlansPage = lazyPage(() => import("./pages/finance/PlansPage"), "PlansPage");
const ReportsPage = lazyPage(() => import("./pages/finance/ReportsPage"), "ReportsPage");
const SettlementsPage = lazyPage(
  () => import("./pages/finance/SettlementsPage"),
  "SettlementsPage",
);
const AvailabilityPage = lazyPage(
  () => import("./pages/fleet/AvailabilityPage"),
  "AvailabilityPage",
);
const DriverDetailPage = lazyPage(() => import("./pages/fleet/DriversPage"), "DriverDetailPage");
const DriversPage = lazyPage(() => import("./pages/fleet/DriversPage"), "DriversPage");
const DocumentTypesPage = lazyPage(
  () => import("./pages/fleet/DocumentTypesPage"),
  "DocumentTypesPage",
);
const ExpensesPage = lazyPage(() => import("./pages/fleet/ExpensesPage"), "ExpensesPage");
const FleetDashboardPage = lazyPage(
  () => import("./pages/fleet/FleetDashboardPage"),
  "FleetDashboardPage",
);
const AlertsPage = lazyPage(() => import("./pages/fleet/alerts/AlertsPage"), "AlertsPage");
const ToursPage = lazyPage(() => import("./pages/fleet/tour/ToursPage"), "ToursPage");
const TourDetailPage = lazyPage(
  () => import("./pages/fleet/tour/TourDetailPage"),
  "TourDetailPage",
);
const FixedCostReconciliationPage = lazyPage(
  () => import("./pages/fleet/tour/FixedCostReconciliationPage"),
  "FixedCostReconciliationPage",
);
const FixedCostsPage = lazyPage(
  () => import("./pages/fleet/tour/FixedCostsPage"),
  "FixedCostsPage",
);
const FleetReportsPage = lazyPage(
  () => import("./pages/fleet/FleetReportsPage"),
  "FleetReportsPage",
);
const VehicleDetailPage = lazyPage(
  () => import("./pages/fleet/VehicleDetailPage"),
  "VehicleDetailPage",
);
const VehiclesPage = lazyPage(() => import("./pages/fleet/VehiclesPage"), "VehiclesPage");
const StationsPage = lazyPage(() => import("./pages/fleet/StationsPage"), "StationsPage");
const FleetMapPage = lazyPage(() => import("./pages/fleet/map/FleetMapPage"), "FleetMapPage");
const TrackingProvidersPage = lazyPage(
  () => import("./pages/fleet/trackingProviders/TrackingProvidersPage"),
  "TrackingProvidersPage",
);
const FuelStatementsPage = lazyPage(
  () => import("./pages/fleet/FuelStatementsPage"),
  "FuelStatementsPage",
);
const MaintenancePage = lazyPage(() => import("./pages/fleet/MaintenancePage"), "MaintenancePage");
const TyresPage = lazyPage(() => import("./pages/fleet/TyresPage"), "TyresPage");
const BreakdownsPage = lazyPage(() => import("./pages/fleet/BreakdownsPage"), "BreakdownsPage");
const IncidentsPage = lazyPage(() => import("./pages/fleet/IncidentsPage"), "IncidentsPage");
const FleetAssetsPage = lazyPage(() => import("./pages/fleet/FleetAssetsPage"), "FleetAssetsPage");
const AssignmentsPage = lazyPage(() => import("./pages/fleet/AssignmentsPage"), "AssignmentsPage");
const FleetImportPage = lazyPage(() => import("./pages/fleet/FleetImportPage"), "FleetImportPage");
const DriverExpensesPage = lazyPage(() => import("./pages/driver/DriverApp"), "DriverExpensesPage");
const DriverLayout = lazyPage(() => import("./pages/driver/DriverApp"), "DriverLayout");
const DriverTripsPage = lazyPage(() => import("./pages/driver/DriverApp"), "DriverTripsPage");
const DriverTripPage = lazyPage(() => import("./pages/driver/DriverTripPage"), "DriverTripPage");
const DriverMessagesPage = lazyPage(
  () => import("./pages/driver/DriverMessagesPage"),
  "DriverMessagesPage",
);
const DriverDeskPage = lazyPage(() => import("./pages/chat/DriverDeskPage"), "DriverDeskPage");
const DriverNotificationsPage = lazyPage(
  () => import("./pages/driver/DriverNotificationsPage"),
  "DriverNotificationsPage",
);
const HomePage = lazyPage(() => import("./pages/HomePage"), "HomePage");
const AccountPage = lazyPage(() => import("./pages/identity/AccountPage"), "AccountPage");
// P4b-F3b: sürücü "Hesabım" yalın kabuğu ve sayfaları.
const SelfAdvancesPage = lazyPage(
  () => import("./pages/selfservice/SelfAdvancesPage"),
  "SelfAdvancesPage",
);
const SelfEarningsPage = lazyPage(
  () => import("./pages/selfservice/SelfEarningsPage"),
  "SelfEarningsPage",
);
const SelfAssetsPage = lazyPage(
  () => import("./pages/selfservice/SelfAssetsPage"),
  "SelfAssetsPage",
);
const SelfDocumentsPage = lazyPage(
  () => import("./pages/selfservice/SelfDocumentsPage"),
  "SelfDocumentsPage",
);
const SelfLeavesPage = lazyPage(
  () => import("./pages/selfservice/SelfLeavesPage"),
  "SelfLeavesPage",
);
const SelfSummaryPage = lazyPage(
  () => import("./pages/selfservice/SelfSummaryPage"),
  "SelfSummaryPage",
);
const SelfTripDetailPage = lazyPage(
  () => import("./pages/selfservice/SelfTripsPage"),
  "SelfTripDetailPage",
);
const SelfTripsPage = lazyPage(() => import("./pages/selfservice/SelfTripsPage"), "SelfTripsPage");
const AuditLogPage = lazyPage(() => import("./pages/identity/AuditLogPage"), "AuditLogPage");
const RolesPage = lazyPage(() => import("./pages/identity/RolesPage"), "RolesPage");
const UsersPage = lazyPage(() => import("./pages/identity/UsersPage"), "UsersPage");
const BankPage = lazyPage(() => import("./pages/integrations/BankPage"), "BankPage");
const DistancesPage = lazyPage(() => import("./pages/integrations/DistancesPage"), "DistancesPage");
const EDocumentsPage = lazyPage(
  () => import("./pages/integrations/EDocumentsPage"),
  "EDocumentsPage",
);
const ZtoUyumsoftSettingsPage = lazyPage(
  () => import("./zto/finans/pages/edocuments/UyumsoftSettingsPage"),
  "UyumsoftSettingsPage",
);
const GpsPage = lazyPage(() => import("./pages/integrations/GpsPage"), "GpsPage");
const ImportDetailPage = lazyPage(
  () => import("./pages/integrations/ImportsPage"),
  "ImportDetailPage",
);
const ImportsPage = lazyPage(() => import("./pages/integrations/ImportsPage"), "ImportsPage");
const BulkInvoicePage = lazyPage(
  () => import("./pages/operations/BulkInvoicePage"),
  "BulkInvoicePage",
);
const BoardPage = lazyPage(() => import("./pages/operations/BoardPage"), "BoardPage");
const DriverExpenseReviewPage = lazyPage(
  () => import("./pages/operations/DriverExpenseReviewPage"),
  "DriverExpenseReviewPage",
);
const DriverRequestsPage = lazyPage(
  () => import("./pages/operations/DriverAdvanceRequestsPage"),
  "DriverRequestsPage",
);
const ProfitPage = lazyPage(() => import("./pages/operations/ProfitPage"), "ProfitPage");
const LocationPointsPage = lazyPage(
  () => import("./pages/operations/LocationPointsPage"),
  "LocationPointsPage",
);
const RebillablesPage = lazyPage(
  () => import("./pages/operations/RebillablesPage"),
  "RebillablesPage",
);
const ShipmentDetailPage = lazyPage(
  () => import("./pages/operations/ShipmentDetailPage"),
  "ShipmentDetailPage",
);
const ShipmentsPage = lazyPage(() => import("./pages/operations/ShipmentsPage"), "ShipmentsPage");
const FinanceReportPage = lazyPage(
  () => import("./pages/reports/FinanceReportPage"),
  "FinanceReportPage",
);
const FleetReportPage = lazyPage(
  () => import("./pages/reports/FleetReportPage"),
  "FleetReportPage",
);
const OperationsReportPage = lazyPage(
  () => import("./pages/reports/OperationsReportPage"),
  "OperationsReportPage",
);
const ProfitabilityReportPage = lazyPage(
  () => import("./pages/reports/ProfitabilityReportPage"),
  "ProfitabilityReportPage",
);
const AuditConsolePage = lazyPage(
  () => import("./pages/saas/HealthConsolePage"),
  "AuditConsolePage",
);
const HealthConsolePage = lazyPage(
  () => import("./pages/saas/HealthConsolePage"),
  "HealthConsolePage",
);
const InvoicesConsolePage = lazyPage(
  () => import("./pages/saas/InvoicesConsolePage"),
  "InvoicesConsolePage",
);
const PlansConsolePage = lazyPage(
  () => import("./pages/saas/PlansConsolePage"),
  "PlansConsolePage",
);
const SaasLayout = lazyPage(() => import("./pages/saas/SaasConsole"), "SaasLayout");
const SaasLoginPage = lazyPage(() => import("./pages/saas/SaasConsole"), "SaasLoginPage");
const SubscriptionPage = lazyPage(
  () => import("./pages/saas/SubscriptionPage"),
  "SubscriptionPage",
);
const TenantsConsolePage = lazyPage(
  () => import("./pages/saas/TenantsConsolePage"),
  "TenantsConsolePage",
);
const BillingPage = lazyPage(() => import("./pages/warehouse/BillingPage"), "BillingPage");
const ContractDetailPage = lazyPage(
  () => import("./pages/warehouse/BillingPage"),
  "ContractDetailPage",
);
const CountDetailPage = lazyPage(() => import("./pages/warehouse/CountsPage"), "CountDetailPage");
const CountsPage = lazyPage(() => import("./pages/warehouse/CountsPage"), "CountsPage");
const WarehouseDefinitionsPage = lazyPage(
  () => import("./pages/warehouse/DefinitionsPage"),
  "DefinitionsPage",
);
const MovementsPage = lazyPage(() => import("./pages/warehouse/MovementsPage"), "MovementsPage");
const StockPage = lazyPage(() => import("./pages/warehouse/StockPage"), "StockPage");
const ZtoFinansLayout = lazyPage(() => import("./zto/finans/ZtoFinansLayout"), "ZtoFinansLayout");
const ZtoAllTransactionsPage = lazyPage(
  () => import("./zto/finans/pages/allTransactions/AllTransactionsPage"),
  "AllTransactionsPage",
);
// ZTO cari ekranları (12.1 §5.4).
const ZtoCustomerAccountsPage = lazyPage(
  () => import("./zto/finans/pages/accounts/CustomerAccountsPage"),
  "CustomerAccountsPage",
);
const ZtoAccountFormPage = lazyPage(
  () => import("./zto/finans/pages/accounts/AccountFormPage"),
  "AccountFormPage",
);
const ZtoBankAccountsPage = lazyPage(
  () => import("./zto/finans/pages/accounts/BankAccountsPage"),
  "BankAccountsPage",
);
const ZtoBankAccountFormPage = lazyPage(
  () => import("./zto/finans/pages/accounts/BankAccountFormPage"),
  "BankAccountFormPage",
);
const ZtoAccountTransactionsPage = lazyPage(
  () => import("./zto/finans/pages/transactions/AccountTransactionsPage"),
  "AccountTransactionsPage",
);
const ZtoAccountStatementPage = lazyPage(
  () => import("./zto/finans/pages/transactions/AccountStatementPage"),
  "AccountStatementPage",
);
// Yazdırma rotasının kökü; ZTO CSS paketi yalnız ZTO sayfası açılınca iner (statik içe aktarılmaz).
const ZtoFinansRoot = lazy(() =>
  import("./zto/ZtoFinansRoot").then((module) => ({ default: module.ZtoFinansRoot })),
);
// ZTO tanım ekranları (12.1a §6.6): İş Yerleri, Şubeler, Şirketler.
const ZtoWorkPlacesPage = lazyPage(
  () => import("./zto/finans/pages/definitions/WorkPlacesPage"),
  "WorkPlacesPage",
);
const ZtoWorkPlaceFormPage = lazyPage(
  () => import("./zto/finans/pages/definitions/WorkPlaceFormPage"),
  "WorkPlaceFormPage",
);
const ZtoBranchGroupsPage = lazyPage(
  () => import("./zto/finans/pages/definitions/BranchGroupsPage"),
  "BranchGroupsPage",
);
const ZtoBranchGroupFormPage = lazyPage(
  () => import("./zto/finans/pages/definitions/BranchGroupFormPage"),
  "BranchGroupFormPage",
);
const ZtoCompaniesPage = lazyPage(
  () => import("./zto/finans/pages/definitions/CompaniesPage"),
  "CompaniesPage",
);
const ZtoCompanyFormPage = lazyPage(
  () => import("./zto/finans/pages/definitions/CompanyFormPage"),
  "CompanyFormPage",
);
// ZTO banka / kasa / transfer merkezi ekranları (12.2 §5.3).
const ZtoBanksPage = lazyPage(() => import("./zto/finans/pages/funds/BanksPage"), "BanksPage");
const ZtoCreditsPage = lazyPage(() => import("./zto/finans/pages/funds/BanksPage"), "CreditsPage");
const ZtoTimeDepositsPage = lazyPage(
  () => import("./zto/finans/pages/funds/BanksPage"),
  "TimeDepositsPage",
);
const ZtoBankFormPage = lazyPage(
  () => import("./zto/finans/pages/funds/BankFormPage"),
  "BankFormPage",
);
const ZtoBankDetailPage = lazyPage(
  () => import("./zto/finans/pages/funds/BankDetailPage"),
  "BankDetailPage",
);
const ZtoCashesPage = lazyPage(() => import("./zto/finans/pages/funds/CashesPage"), "CashesPage");
const ZtoCashFormPage = lazyPage(
  () => import("./zto/finans/pages/funds/CashFormPage"),
  "CashFormPage",
);
const ZtoFundTransactionsPage = lazyPage(
  () => import("./zto/finans/pages/fundTransactions/FundTransactionsPage"),
  "FundTransactionsPage",
);
const ZtoFundExtractPage = lazyPage(
  () => import("./zto/finans/pages/fundTransactions/FundExtractPage"),
  "FundExtractPage",
);
const ZtoFundActivityReportPage = lazyPage(
  () => import("./zto/finans/pages/fundTransactions/FundActivityReportPage"),
  "FundActivityReportPage",
);
const ZtoTransferCenterPage = lazyPage(
  () => import("./zto/finans/pages/transferCenter/TransferCenterPage"),
  "TransferCenterPage",
);
const ZtoExchangeBreakReportPage = lazyPage(
  () => import("./zto/finans/pages/transferCenter/ExchangeBreakReportPage"),
  "ExchangeBreakReportPage",
);
// 12.2a ödeme / tahsilat (12.2a_TASARIM §5.3): listeler ve günlük rapor kabuk içinde.
const ZtoPaymentsPage = lazyPage(
  () => import("./zto/finans/pages/settlements/PaymentsPage"),
  "PaymentsPage",
);
const ZtoCollectionsPage = lazyPage(
  () => import("./zto/finans/pages/settlements/CollectionsPage"),
  "CollectionsPage",
);
const ZtoDailySettlementReportPage = lazyPage(
  () => import("./zto/finans/pages/settlements/DailySettlementReportPage"),
  "DailySettlementReportPage",
);
// 12.3 çek / senet (12.3_TASARIM §5.3): listeler, koçanlar, düzenle ve belgeler kabuk içinde; Detaylı
// Çek Raporu kabuk dışında yazdırma sayfası.
const ZtoChecksPage = lazyPage(
  () => import("./zto/finans/pages/instruments/ChecksPage"),
  "ChecksPage",
);
const ZtoBillsPage = lazyPage(
  () => import("./zto/finans/pages/instruments/BillsPage"),
  "BillsPage",
);
const ZtoCheckBooksPage = lazyPage(
  () => import("./zto/finans/pages/instruments/CheckBooksPage"),
  "CheckBooksPage",
);
const ZtoEditInstrumentPage = lazyPage(
  () => import("./zto/finans/pages/instruments/EditInstrumentPage"),
  "EditInstrumentPage",
);
const ZtoCheckDocumentsPage = lazyPage(
  () => import("./zto/finans/pages/instruments/CheckDocumentsPage"),
  "CheckDocumentsPage",
);
const ZtoCheckDetailedReportPage = lazyPage(
  () => import("./zto/finans/pages/instruments/CheckDetailedReportPage"),
  "CheckDetailedReportPage",
);
// 12.7 (§5.3): masraf kalemleri, genel masraf ve sevk nakliye masrafları (adlı dışa aktarım).
const ZtoExpenseItemsPage = lazyPage(
  () => import("./zto/finans/pages/expenses/ExpenseItemsPage"),
  "ExpenseItemsPage",
);
const ZtoExpenseItemFormPage = lazyPage(
  () => import("./zto/finans/pages/expenses/ExpenseItemFormPage"),
  "ExpenseItemFormPage",
);
const ZtoGeneralExpensesPage = lazyPage(
  () => import("./zto/finans/pages/expenses/GeneralExpensesPage"),
  "GeneralExpensesPage",
);
const ZtoGeneralExpensesCalendarPage = lazyPage(
  () => import("./zto/finans/pages/expenses/GeneralExpensesCalendarPage"),
  "GeneralExpensesCalendarPage",
);
const ZtoExpenseItemInvoicesPage = lazyPage(
  () => import("./zto/finans/pages/expenses/ExpenseItemInvoicesPage"),
  "ExpenseItemInvoicesPage",
);
const ZtoGeneralExpenseFormPage = lazyPage(
  () => import("./zto/finans/pages/expenses/GeneralExpenseFormPage"),
  "GeneralExpenseFormPage",
);
const ZtoSubcontractCostsPage = lazyPage(
  () => import("./zto/finans/pages/subcontract/SubcontractCostsPage"),
  "SubcontractCostsPage",
);
const ZtoSubcontractCarrierDetailPage = lazyPage(
  () => import("./zto/finans/pages/subcontract/SubcontractCarrierDetailPage"),
  "SubcontractCarrierDetailPage",
);
// 12.8 (§5.3): finans raporları, kur farkı, nakit akışı, para birimleri.
const ZtoFinanceReportPage = lazyPage(
  () => import("./zto/finans/pages/reports/FinanceReportPage"),
  "FinanceReportPage",
);
const ZtoCustomerAccountReportPage = lazyPage(
  () => import("./zto/finans/pages/reports/CustomerAccountReportPage"),
  "CustomerAccountReportPage",
);
const ZtoBalanceSheetPage = lazyPage(
  () => import("./zto/finans/pages/reports/BalanceSheetPage"),
  "BalanceSheetPage",
);
const ZtoFxDifferenceReportPage = lazyPage(
  () => import("./zto/finans/pages/reports/FxDifferenceReportPage"),
  "FxDifferenceReportPage",
);
const ZtoCashFlowPage = lazyPage(
  () => import("./zto/finans/pages/reports/CashFlowPage"),
  "CashFlowPage",
);
// P6-Z1 / P6-Z3: Ödeme Onay panosu ve Masraf Türleri.
const ZtoPaymentApprovalPage = lazyPage(
  () => import("./zto/finans/pages/paymentApproval/PaymentApprovalPage"),
  "PaymentApprovalPage",
);
const ZtoExpenseTypesPage = lazyPage(
  () => import("./zto/finans/pages/expenseTypes/ExpenseTypesPage"),
  "ExpenseTypesPage",
);
const ZtoExpenseTypeFormPage = lazyPage(
  () => import("./zto/finans/pages/expenseTypes/ExpenseTypeFormPage"),
  "ExpenseTypeFormPage",
);
const ZtoCurrenciesPage = lazyPage(
  () => import("./zto/finans/pages/definitions/CurrenciesPage"),
  "CurrenciesPage",
);
const ZtoCustomerReceivablesPage = lazyPage(
  () => import("./zto/finans/pages/customerReceivables/CustomerReceivablesPage"),
  "CustomerReceivablesPage",
);
// Bileşen vitrini yalnız geliştirme ortamında; üretim paketine girmez.
const ZtoShowcasePage = import.meta.env.DEV
  ? lazyPage(() => import("./zto/finans/pages/ShowcasePage"), "ShowcasePage")
  : null;

export function App() {
  const { t } = useTranslation();
  const bootstrap = useAuthStore((state) => state.bootstrap);

  useEffect(() => {
    void bootstrap();
  }, [bootstrap]);

  return (
    <Suspense fallback={<PageLoading />}>
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        <Route path="/set-password" element={<SetPasswordPage />} />
        <Route path="/saas/login" element={<SaasLoginPage />} />
        <Route path="/track/:tenant/:token" element={<TrackingPage />} />
        <Route path="/saas" element={<SaasLayout />}>
          <Route index element={<TenantsConsolePage />} />
          <Route path="plans" element={<PlansConsolePage />} />
          <Route path="invoices" element={<InvoicesConsolePage />} />
          <Route path="health" element={<HealthConsolePage />} />
          <Route path="audit" element={<AuditConsolePage />} />
        </Route>
        <Route element={<RequireAuth />}>
          <Route
            path="/driver"
            element={
              <RequirePermission permission="DRIVER_APP">
                <DriverLayout />
              </RequirePermission>
            }
          >
            <Route index element={<DriverTripsPage />} />
            <Route path="trips/:id" element={<DriverTripPage />} />
            <Route path="expenses" element={<DriverExpensesPage />} />
            <Route path="notifications" element={<DriverNotificationsPage />} />
            <Route path="messages" element={<DriverMessagesPage />} />
          </Route>
          {/* P4b-F3b: sürücü "Hesabım" — ofis kabuğu dışında yalın kabuk; sürücü-yalnız kullanıcının
              ofis adresleri ShellSwitch ile buraya döner. */}
          <Route
            path="/hesabim"
            element={
              <RequirePermission permission="DRIVER_APP">
                <SelfServiceLayout />
              </RequirePermission>
            }
          >
            <Route index element={<SelfSummaryPage />} />
            <Route path="seferler" element={<SelfTripsPage />} />
            <Route path="seferler/:id" element={<SelfTripDetailPage />} />
            <Route path="avanslar" element={<SelfAdvancesPage />} />
            <Route path="kazanclarim" element={<SelfEarningsPage />} />
            <Route path="zimmetim" element={<SelfAssetsPage />} />
            <Route path="evraklarim" element={<SelfDocumentsPage />} />
            <Route path="izinler" element={<SelfLeavesPage />} />
            <Route path="ayarlar" element={<AccountPage />} />
          </Route>
          {/* Ekstre yazdırma sayfası (ZTO Statement, Layout = null): uygulama kabuğu dışında, yeni sekme. */}
          <Route
            path="/zto-finans-yazdir/cari-ekstre/:id"
            element={
              <RequirePermission permission="FINANCE_VIEW">
                <ZtoFinansRoot className="zto-print zto-page-account-statement">
                  {/* Tembel sayfa kökün içinde askıya alınır; App düzeyindeki Suspense'e çıkarsa kök
                      söküldükçe portal kapsayıcısı (ref → state) sonsuz güncelleme döngüsüne girer. */}
                  <Suspense fallback={null}>
                    <ZtoAccountStatementPage />
                  </Suspense>
                </ZtoFinansRoot>
              </RequirePermission>
            }
          />
          {/* 12.2 yazdırma sayfaları (ZTO BankExtract/CashExtract/ActivityReport): aynı kabuk dışı desen. */}
          <Route
            path="/zto-finans-yazdir/banka-ekstre/:id"
            element={
              <RequirePermission permission="FINANCE_VIEW">
                <ZtoFinansRoot className="zto-print zto-page-fund-extract">
                  <Suspense fallback={null}>
                    <ZtoFundExtractPage kind="BANK" />
                  </Suspense>
                </ZtoFinansRoot>
              </RequirePermission>
            }
          />
          <Route
            path="/zto-finans-yazdir/kasa-ekstre/:id"
            element={
              <RequirePermission permission="FINANCE_VIEW">
                <ZtoFinansRoot className="zto-print zto-page-fund-extract">
                  <Suspense fallback={null}>
                    <ZtoFundExtractPage kind="CASH" />
                  </Suspense>
                </ZtoFinansRoot>
              </RequirePermission>
            }
          />
          <Route
            path="/zto-finans-yazdir/faaliyet-raporu/:id"
            element={
              <RequirePermission permission="FINANCE_VIEW">
                <ZtoFinansRoot className="zto-print zto-page-fund-activity-report">
                  <Suspense fallback={null}>
                    <ZtoFundActivityReportPage />
                  </Suspense>
                </ZtoFinansRoot>
              </RequirePermission>
            }
          />
          {/* 12.3 Detaylı Çek Raporu (ZTO CheckDetailedReport): aynı kabuk dışı yazdırma deseni. */}
          <Route
            path="/zto-finans-yazdir/cek-raporu"
            element={
              <RequirePermission permission="FINANCE_VIEW">
                <ZtoFinansRoot className="zto-print zto-page-check-detailed-report">
                  <Suspense fallback={null}>
                    <ZtoCheckDetailedReportPage />
                  </Suspense>
                </ZtoFinansRoot>
              </RequirePermission>
            }
          />
          <Route element={<ShellSwitch />}>
            <Route path="/" element={<LandingRedirect />} />
            <Route path="/dashboard" element={<HomePage />} />
            <Route path="/driver-desk" element={<DriverDeskPage />} />
            <Route
              path="/finance"
              element={
                <RequirePermission permission="FINANCE_VIEW">
                  <FinanceLayout />
                </RequirePermission>
              }
            >
              <Route index element={<FinanceDashboardPage />} />
              <Route path="accounts" element={<AccountsPage />} />
              <Route path="accounts/:id" element={<AccountDetailPage />} />
              <Route path="funds" element={<FundsPage />} />
              <Route path="funds/:id" element={<FundDetailPage />} />
              <Route path="instruments" element={<InstrumentsPage />} />
              <Route path="settlements" element={<SettlementsPage />} />
              <Route path="invoices" element={<InvoicesPage />} />
              {/* 08 karar 8 → K10: ekran ödeme planlaması bayrağına bağlı (kapalıyken bilgi). */}
              <Route
                path="plans"
                element={
                  <RequireFinanceFeature feature="paymentPlanning">
                    <PlansPage />
                  </RequireFinanceFeature>
                }
              />
              <Route path="daily-rates" element={<DailyRatesPage />} />
              <Route path="approvals" element={<ApprovalsPage />} />
              <Route
                path="payment-instructions"
                element={
                  <RequirePermission permission="FINANCE_APPROVE">
                    <PaymentInstructionsPage />
                  </RequirePermission>
                }
              />
              <Route
                path="journal"
                element={
                  <RequirePermission permission="FINANCE_MANAGE">
                    <JournalExportPage />
                  </RequirePermission>
                }
              />
              <Route path="reports" element={<ReportsPage />} />
              <Route path="definitions" element={<DefinitionsPage />} />
            </Route>
            <Route
              path="/zto-finans"
              element={
                <RequirePermission permission="FINANCE_VIEW">
                  <ZtoFinansLayout />
                </RequirePermission>
              }
            >
              <Route index element={<Navigate to="cari-hareketler" replace />} />
              <Route path="cari-hareketler" element={<ZtoAllTransactionsPage />} />
              <Route path="cari-kartlar" element={<ZtoCustomerAccountsPage />} />
              <Route
                path="odeme-planlari"
                element={
                  <RequireFinanceFeature feature="paymentPlanning">
                    <PlansPage />
                  </RequireFinanceFeature>
                }
              />
              <Route path="krediler" element={<ZtoCreditsPage />} />
              <Route path="vadeli-mevduatlar" element={<ZtoTimeDepositsPage />} />
              <Route
                path="personel"
                element={
                  <ZtoRequirePermission permission="PERSONNEL_VIEW">
                    <PersonnelPage />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="uyumsoft"
                element={
                  <ZtoRequirePermission permission="SHIPMENT_VIEW">
                    <EDocumentsPage />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="uyumsoft/gelen-faturalar"
                element={
                  <ZtoRequirePermission permission="FINANCE_VIEW">
                    <InvoicesPage />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="uyumsoft/ayarlar"
                element={
                  <ZtoRequirePermission permission="COMPANY_MANAGE">
                    <ZtoUyumsoftSettingsPage />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="cari-kartlar/yeni"
                element={
                  <ZtoRequirePermission permission="FINANCE_MANAGE">
                    <ZtoAccountFormPage mode="add" />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="cari-kartlar/:id/duzenle"
                element={
                  <ZtoRequirePermission permission="FINANCE_MANAGE">
                    <ZtoAccountFormPage mode="edit" />
                  </ZtoRequirePermission>
                }
              />
              <Route path="cari-kartlar/:id/hareketler" element={<ZtoAccountTransactionsPage />} />
              <Route path="cari-kartlar/:id/banka-hesaplari" element={<ZtoBankAccountsPage />} />
              <Route
                path="cari-kartlar/:id/banka-hesaplari/yeni"
                element={
                  <ZtoRequirePermission permission="FINANCE_MANAGE">
                    <ZtoBankAccountFormPage mode="add" />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="banka-hesaplari/:bankAccountId/duzenle"
                element={
                  <ZtoRequirePermission permission="FINANCE_MANAGE">
                    <ZtoBankAccountFormPage mode="edit" />
                  </ZtoRequirePermission>
                }
              />
              <Route path="bankalar" element={<ZtoBanksPage />} />
              <Route
                path="bankalar/yeni"
                element={
                  <ZtoRequirePermission permission="FINANCE_MANAGE">
                    <ZtoBankFormPage mode="add" />
                  </ZtoRequirePermission>
                }
              />
              <Route path="bankalar/:id" element={<ZtoBankDetailPage />} />
              <Route
                path="bankalar/:id/duzenle"
                element={
                  <ZtoRequirePermission permission="FINANCE_MANAGE">
                    <ZtoBankFormPage mode="edit" />
                  </ZtoRequirePermission>
                }
              />
              <Route path="kasalar" element={<ZtoCashesPage />} />
              <Route
                path="kasalar/yeni"
                element={
                  <ZtoRequirePermission permission="FINANCE_MANAGE">
                    <ZtoCashFormPage mode="add" />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="kasalar/:id/duzenle"
                element={
                  <ZtoRequirePermission permission="FINANCE_MANAGE">
                    <ZtoCashFormPage mode="edit" />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="banka-hareketleri"
                element={<ZtoFundTransactionsPage key="BANK" kind="BANK" />}
              />
              <Route
                path="kasa-hareketleri"
                element={<ZtoFundTransactionsPage key="CASH" kind="CASH" />}
              />
              <Route path="transfer-merkezi" element={<ZtoTransferCenterPage />} />
              <Route
                path="transfer-merkezi/doviz-bozum-raporu"
                element={<ZtoExchangeBreakReportPage />}
              />
              <Route path="odemeler" element={<ZtoPaymentsPage />} />
              <Route
                path="odemeler/gunluk-rapor"
                element={<ZtoDailySettlementReportPage key="PAYMENT" type="PAYMENT" />}
              />
              <Route path="tahsilatlar" element={<ZtoCollectionsPage />} />
              <Route path="musteri-alacaklari" element={<ZtoCustomerReceivablesPage />} />
              <Route
                path="tahsilatlar/gunluk-rapor"
                element={<ZtoDailySettlementReportPage key="COLLECTION" type="COLLECTION" />}
              />
              <Route path="cekler" element={<ZtoChecksPage />} />
              <Route path="cekler/kocanlar" element={<ZtoCheckBooksPage />} />
              <Route
                path="cekler/:id/duzenle"
                element={
                  <ZtoRequirePermission permission="FINANCE_PAYMENT_CREATE">
                    <ZtoEditInstrumentPage key="CHECK" kind="CHECK" />
                  </ZtoRequirePermission>
                }
              />
              {/* Belgeleri görmek FINANCE_VIEW (kabuk); yükleme/silme düğmeleri sayfada izne bağlı. */}
              <Route path="cekler/:id/belgeler" element={<ZtoCheckDocumentsPage />} />
              <Route path="senetler" element={<ZtoBillsPage />} />
              <Route
                path="senetler/:id/duzenle"
                element={
                  <ZtoRequirePermission permission="FINANCE_PAYMENT_CREATE">
                    <ZtoEditInstrumentPage key="NOTE" kind="NOTE" />
                  </ZtoRequirePermission>
                }
              />
              {/* 12.7 (§5.3): sevk nakliye masrafları SHIPMENT_VIEW; masraf yazımı FINANCE_MANAGE. */}
              <Route
                path="sevk-nakliye-masraflari"
                element={
                  <ZtoRequirePermission permission="SHIPMENT_VIEW">
                    <ZtoSubcontractCostsPage />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="sevk-nakliye-masraflari/firma/:accountId"
                element={
                  <ZtoRequirePermission permission="SHIPMENT_VIEW">
                    <ZtoSubcontractCarrierDetailPage />
                  </ZtoRequirePermission>
                }
              />
              <Route path="genel-masraflar" element={<ZtoGeneralExpensesPage />} />
              <Route path="genel-masraflar/takvim" element={<ZtoGeneralExpensesCalendarPage />} />
              <Route
                path="genel-masraflar/kalem/:itemId"
                element={<ZtoExpenseItemInvoicesPage />}
              />
              <Route
                path="genel-masraflar/yeni"
                element={
                  <ZtoRequirePermission permission="FINANCE_MANAGE">
                    <ZtoGeneralExpenseFormPage />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="genel-masraflar/:id/duzenle"
                element={
                  <ZtoRequirePermission permission="FINANCE_MANAGE">
                    <ZtoGeneralExpenseFormPage />
                  </ZtoRequirePermission>
                }
              />
              {/* 12.8 (§5.3): rapor ekranları FINANCE_VIEW (kabuk da ister; ZTO erişim reddi görünümü). */}
              <Route
                path="finans-raporlari"
                element={
                  <ZtoRequirePermission permission="FINANCE_VIEW">
                    <ZtoFinanceReportPage />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="cari-raporlari"
                element={
                  <ZtoRequirePermission permission="FINANCE_VIEW">
                    <ZtoCustomerAccountReportPage />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="bilanco"
                element={
                  <ZtoRequirePermission permission="FINANCE_VIEW">
                    <ZtoBalanceSheetPage />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="kur-farki-raporu"
                element={
                  <ZtoRequirePermission permission="FINANCE_VIEW">
                    <ZtoFxDifferenceReportPage />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="nakit-akis"
                element={
                  <ZtoRequirePermission permission="FINANCE_VIEW">
                    <ZtoCashFlowPage />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="tanimlar/para-birimleri"
                element={
                  <ZtoRequirePermission permission="FINANCE_VIEW">
                    <ZtoCurrenciesPage />
                  </ZtoRequirePermission>
                }
              />
              {/* P6-Z1: okuma izni FINANCE_APPROVE ya da FINANCE_PAYMENT_CREATE; sayfa kendisi denetler. */}
              <Route path="odeme-onay" element={<ZtoPaymentApprovalPage />} />
              <Route path="tanimlar/masraf-turleri" element={<ZtoExpenseTypesPage />} />
              <Route
                path="tanimlar/masraf-turleri/yeni"
                element={
                  <ZtoRequirePermission permission="FINANCE_MANAGE">
                    <ZtoExpenseTypeFormPage />
                  </ZtoRequirePermission>
                }
              />
              <Route path="tanimlar/masraf-kalemleri" element={<ZtoExpenseItemsPage />} />
              <Route
                path="tanimlar/masraf-kalemleri/yeni"
                element={
                  <ZtoRequirePermission permission="FINANCE_MANAGE">
                    <ZtoExpenseItemFormPage />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="tanimlar/masraf-kalemleri/:id/duzenle"
                element={
                  <ZtoRequirePermission permission="FINANCE_MANAGE">
                    <ZtoExpenseItemFormPage />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="tanimlar/is-yerleri"
                element={
                  <ZtoRequirePermission permission="BRANCH_VIEW">
                    <ZtoWorkPlacesPage />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="tanimlar/is-yerleri/yeni"
                element={
                  <ZtoRequirePermission permission="BRANCH_MANAGE">
                    <ZtoWorkPlaceFormPage mode="add" />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="tanimlar/is-yerleri/:id"
                element={
                  <ZtoRequirePermission permission="BRANCH_MANAGE">
                    <ZtoWorkPlaceFormPage mode="edit" />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="tanimlar/subeler"
                element={
                  <ZtoRequirePermission permission="BRANCH_VIEW">
                    <ZtoBranchGroupsPage />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="tanimlar/subeler/yeni"
                element={
                  <ZtoRequirePermission permission="BRANCH_MANAGE">
                    <ZtoBranchGroupFormPage mode="add" />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="tanimlar/subeler/:id"
                element={
                  <ZtoRequirePermission permission="BRANCH_MANAGE">
                    <ZtoBranchGroupFormPage mode="edit" />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="tanimlar/sirketler"
                element={
                  <ZtoRequirePermission permission="BRANCH_VIEW">
                    <ZtoCompaniesPage />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="tanimlar/sirketler/yeni"
                element={
                  <ZtoRequirePermission permission="COMPANY_MANAGE">
                    <ZtoCompanyFormPage mode="add" />
                  </ZtoRequirePermission>
                }
              />
              <Route
                path="tanimlar/sirketler/:id"
                element={
                  <ZtoRequirePermission permission="COMPANY_MANAGE">
                    <ZtoCompanyFormPage mode="edit" />
                  </ZtoRequirePermission>
                }
              />
              {ZtoShowcasePage && <Route path="vitrin" element={<ZtoShowcasePage />} />}
            </Route>
            <Route
              path="/crm"
              element={
                <RequirePermission permission="CRM_VIEW">
                  <CrmLayout />
                </RequirePermission>
              }
            >
              <Route index element={<CrmDashboardPage />} />
              <Route path="customers" element={<CustomersPage />} />
              <Route path="customers/:id" element={<CustomerDetailPage />} />
              <Route path="opportunities" element={<OpportunitiesPage />} />
              <Route path="quotes" element={<QuotesPage />} />
              <Route path="quotes/:id" element={<QuoteDetailPage />} />
              <Route path="contracts" element={<ContractsPage />} />
              <Route path="tariffs" element={<TariffsPage />} />
              <Route path="tariffs/:id" element={<TariffDetailPage />} />
              <Route path="pricing" element={<PriceCalculatorPage />} />
              <Route
                path="import"
                element={
                  <RequirePermission permission="CRM_EDIT">
                    <CrmImportPage />
                  </RequirePermission>
                }
              />
            </Route>
            <Route
              path="/fleet"
              element={
                <RequirePermission permission="FLEET_VIEW">
                  <FleetLayout />
                </RequirePermission>
              }
            >
              <Route index element={<FleetDashboardPage />} />
              <Route path="alerts" element={<AlertsPage />} />
              <Route path="tours" element={<ToursPage />} />
              <Route
                path="tours/fixed-costs"
                element={
                  <RequirePermission permission="FINANCIAL_VIEW">
                    <FixedCostsPage />
                  </RequirePermission>
                }
              />
              <Route
                path="tours/fixed-cost-reconciliation"
                element={
                  <RequirePermission permission="FINANCIAL_VIEW">
                    <FixedCostReconciliationPage />
                  </RequirePermission>
                }
              />
              <Route path="tours/:id" element={<TourDetailPage />} />
              <Route path="vehicles" element={<VehiclesPage />} />
              <Route
                path="vehicles/import"
                element={
                  <RequirePermission permission="FLEET_EDIT">
                    <FleetImportPage />
                  </RequirePermission>
                }
              />
              <Route path="vehicles/:id" element={<VehicleDetailPage />} />
              <Route path="drivers" element={<DriversPage />} />
              <Route path="drivers/:id" element={<DriverDetailPage />} />
              <Route path="document-types" element={<DocumentTypesPage />} />
              <Route path="expenses" element={<ExpensesPage />} />
              <Route path="availability" element={<AvailabilityPage />} />
              <Route path="stations" element={<StationsPage />} />
              <Route path="tracking-providers" element={<TrackingProvidersPage />} />
              <Route path="map" element={<FleetMapPage />} />
              <Route path="fuel-statements" element={<FuelStatementsPage />} />
              <Route path="maintenance" element={<MaintenancePage />} />
              <Route path="tyres" element={<TyresPage />} />
              <Route path="breakdowns" element={<BreakdownsPage />} />
              <Route path="incidents" element={<IncidentsPage />} />
              <Route path="assets" element={<FleetAssetsPage />} />
              <Route path="assignments" element={<AssignmentsPage />} />
              <Route path="reports" element={<FleetReportsPage />} />
            </Route>
            <Route
              path="/personnel"
              element={
                <RequirePermission permission="PERSONNEL_VIEW">
                  <PersonnelPage />
                </RequirePermission>
              }
            />
            <Route
              path="/personnel/salary"
              element={
                <RequirePermission permission="PAYROLL_VIEW">
                  <SalaryPage />
                </RequirePermission>
              }
            />
            <Route
              path="/personnel/payroll"
              element={
                <RequirePermission permission="PAYROLL_VIEW">
                  <PayrollPage />
                </RequirePermission>
              }
            />
            <Route
              path="/personnel/per-diem"
              element={
                <RequirePermission permission="PAYROLL_VIEW">
                  <PerDiemPage />
                </RequirePermission>
              }
            />
            <Route
              path="/personnel/timesheet"
              element={
                <RequirePermission permission="PERSONNEL_VIEW">
                  <TimesheetPage />
                </RequirePermission>
              }
            />
            <Route
              path="/operations"
              element={
                <RequirePermission permission="SHIPMENT_VIEW">
                  <OperationsLayout />
                </RequirePermission>
              }
            >
              <Route index element={<ShipmentsPage />} />
              {/* Detay adresinin sonu silinince liste açılsın. */}
              <Route path="shipments" element={<Navigate to="/operations" replace />} />
              <Route path="shipments/:id" element={<ShipmentDetailPage />} />
              <Route path="board" element={<BoardPage />} />
              <Route path="profit" element={<ProfitPage />} />
              <Route path="driver-expenses" element={<DriverExpenseReviewPage />} />
              <Route path="driver-requests" element={<DriverRequestsPage />} />
              <Route path="points" element={<LocationPointsPage />} />
              <Route path="rebill" element={<RebillablesPage />} />
              <Route
                path="bulk-invoice"
                element={
                  <RequirePermission permission="SHIPMENT_INVOICE">
                    <BulkInvoicePage />
                  </RequirePermission>
                }
              />
            </Route>
            <Route
              path="/warehouse"
              element={
                <RequirePermission permission="WAREHOUSE_VIEW">
                  <WarehouseLayout />
                </RequirePermission>
              }
            >
              <Route index element={<StockPage />} />
              <Route path="movements" element={<MovementsPage />} />
              <Route path="counts" element={<CountsPage />} />
              <Route path="counts/:id" element={<CountDetailPage />} />
              <Route path="billing" element={<BillingPage />} />
              <Route path="billing/:id" element={<ContractDetailPage />} />
              <Route path="definitions" element={<WarehouseDefinitionsPage />} />
            </Route>
            <Route
              path="/customs"
              element={
                <RequirePermission permission="CUSTOMS_VIEW">
                  <CustomsLayout />
                </RequirePermission>
              }
            >
              <Route index element={<DeclarationsPage />} />
              <Route path="declarations/:id" element={<DeclarationDetailPage />} />
              <Route path="transits" element={<TransitsPage />} />
              <Route path="permits" element={<PermitsPage />} />
              <Route path="crossings" element={<CrossingsPage />} />
            </Route>
            <Route
              path="/integrations"
              element={
                <RequirePermission permission="INTEGRATION_VIEW">
                  <IntegrationsLayout />
                </RequirePermission>
              }
            >
              <Route index element={<EDocumentsPage />} />
              <Route path="imports" element={<ImportsPage />} />
              <Route path="imports/:id" element={<ImportDetailPage />} />
              <Route path="bank" element={<BankPage />} />
              <Route path="gps" element={<GpsPage />} />
              <Route path="distances" element={<DistancesPage />} />
            </Route>
            <Route
              path="/reports"
              element={
                <RequirePermission permission="REPORT_VIEW">
                  <ReportsLayout />
                </RequirePermission>
              }
            >
              <Route index element={<ProfitabilityReportPage />} />
              <Route path="operations" element={<OperationsReportPage />} />
              <Route path="finance" element={<FinanceReportPage />} />
              <Route path="fleet" element={<FleetReportPage />} />
              <Route path="completeness" element={<CompletenessReportPage />} />
              <Route path="trips" element={<TripsReportPage />} />
              <Route path="customers" element={<CustomersReportPage />} />
              <Route path="vehicles" element={<VehiclesReportPage />} />
              <Route path="fuel" element={<FuelReportPage />} />
              <Route path="maintenance" element={<MaintenanceReportPage />} />
              <Route path="finance-ext" element={<FinanceExtReportPage />} />
              <Route path="personnel" element={<PersonnelReportPage />} />
              <Route path="management" element={<ManagementReportsPage />} />
            </Route>
            {MODULE_ITEMS.filter(
              (item) =>
                item.permission &&
                ![
                  "/finance",
                  "/zto-finans",
                  "/crm",
                  "/fleet",
                  "/personnel",
                  "/operations",
                  "/warehouse",
                  "/customs",
                  "/integrations",
                  "/reports",
                  "/driver",
                ].includes(item.path),
            ).map((item) => (
              <Route
                key={item.path}
                path={item.path}
                element={
                  <RequirePermission permission={item.permission!}>
                    <ModulePage label={item.label} />
                  </RequirePermission>
                }
              />
            ))}
            <Route
              path="/users"
              element={
                <RequirePermission permission="USER_VIEW">
                  <UsersPage />
                </RequirePermission>
              }
            />
            <Route
              path="/roles"
              element={
                <RequirePermission permission="ROLE_MANAGE">
                  <RolesPage />
                </RequirePermission>
              }
            />
            <Route
              path="/audit"
              element={
                <RequirePermission permission="AUDIT_VIEW">
                  <AuditLogPage />
                </RequirePermission>
              }
            />
            <Route
              path="/subscription"
              element={
                <RequirePermission permission="SUBSCRIPTION_VIEW">
                  <SubscriptionPage />
                </RequirePermission>
              }
            />
            <Route path="/account" element={<AccountPage />} />
            <Route
              path="*"
              element={
                <EmptyState title={t("notFound.title")} description={t("notFound.description")} />
              }
            />
          </Route>
        </Route>
      </Routes>
    </Suspense>
  );
}
